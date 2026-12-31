"""JDK host simulation. Uses the shipped StackHost, bindings, policy and draw code.
Minimal fake framework classes below are compiled in a temporary directory only.
They cannot simulate Xiaomi animations, Android Canvas or ART injection.
"""
import pathlib, sys, subprocess, tempfile
here = pathlib.Path(__file__).resolve().parent
pkg = "io.github.creepyghast.simstack"
src = here.parent / "app/src/main/java" / pkg.replace(".", "/")
stubs = {
"android.graphics.Rect": """public class Rect {
 public int l,t,r,b;
 public int width(){return r-l;} public int height(){return b-t;}
 public float exactCenterY(){return (b+t)/2f;}
 public void copy(Rect a){l=a.l;t=a.t;r=a.r;b=a.b;}
 public boolean equals(Object o){return o instanceof Rect x && l==x.l && r==x.r && t==x.t && b==x.b;}
}""",
"android.graphics.Typeface": """public class Typeface {
 public static Typeface DEFAULT = new Typeface();
 int weight;
 java.awt.Font font=new java.awt.Font("SansSerif",java.awt.Font.BOLD,12);
 public static Typeface create(Typeface f,int w,boolean i){Typeface t=new Typeface();t.weight=w;return t;}
 public static class Builder {
   int weight;
   public Builder(String file){}
   public Builder setFontVariationSettings(String s){weight=Integer.parseInt(s.substring(s.lastIndexOf(' ')+1));return this;}
   public Typeface build(){
     Typeface t=create(DEFAULT,weight,false);
     String path=System.getenv("SIMSTACK_TEST_FACE");
     if(path!=null)try{t.font=java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT,new java.io.File(path));}
     catch(Exception e){throw new AssertionError(e);}
     return t;
   }
 }
}""",
"android.graphics.Paint": """public class Paint {
 public static final int ANTI_ALIAS_FLAG=1, SUBPIXEL_TEXT_FLAG=128;
 public enum Cap {ROUND}
 float size, line; int color;
 Typeface face=Typeface.DEFAULT;
 public Paint(int flags){} public void setTypeface(Typeface f){face=f;}
 public void setTextSize(float f){size=f;} public void setColor(int c){color=c;}
 public void setStrokeCap(Cap c){} public void setStrokeWidth(float f){line=f;}
 java.awt.Font font(){return face.font.deriveFont(size);}
 java.awt.font.FontRenderContext ctx(){return new java.awt.font.FontRenderContext(null,true,true);}
 public float measureText(String s){return (float)font().getStringBounds(s, ctx()).getWidth();}
 public void getTextBounds(String s,int i,int j,Rect r){
   java.awt.Rectangle b=font().createGlyphVector(ctx(), s).getPixelBounds(ctx(),0,0);
   r.t=b.y;r.b=b.y+b.height;
 }
}""",
"android.graphics.Color": "public class Color {public static int alpha(int c){return c>>>24;}}",
"android.graphics.PixelFormat": "public class PixelFormat {public static final int TRANSLUCENT=-3;}",
"android.graphics.ColorFilter": "public class ColorFilter {}",
"android.graphics.Matrix": """import java.awt.geom.AffineTransform;
public class Matrix {
 final AffineTransform value = new AffineTransform();
 public void reset(){value.setToIdentity();}
 public void set(Matrix m){value.setTransform(m.value);}
 public boolean isIdentity(){return value.isIdentity();}
 public boolean equals(Object obj){return obj instanceof Matrix other && value.equals(other.value);}
 public void postConcat(Matrix m){value.preConcatenate(m.value);}
 public void postTranslate(float dx,float dy){value.preConcatenate(AffineTransform.getTranslateInstance(dx,dy));}
 public void setScale(float sx,float sy){value.setToScale(sx,sy);}
}""",
"android.graphics.Canvas": """public class Canvas {
 public java.awt.Graphics2D g;
 public Matrix transform = new Matrix();
 private final java.util.List<Matrix> saved=new java.util.ArrayList<>();
 public int save(){Matrix m=new Matrix();m.set(transform);saved.add(m);return saved.size();}
 public void concat(Matrix m){transform.value.concatenate(m.value);}
 public void restoreToCount(int n){while(saved.size()>=n)transform=saved.remove(saved.size()-1);}
 public java.util.List<Integer> bars=new java.util.ArrayList<>();
 public java.util.List<String> strings=new java.util.ArrayList<>();
 public java.util.List<float[]> layout=new java.util.ArrayList<>();
 public java.util.List<float[]> rects=new java.util.ArrayList<>();
 public int lines;
 public void drawRoundRect(float x,float y,float r,float b,float a,float h,Paint p){
    bars.add(p.color);
    float[] points={x,y,r,b};transform.value.transform(points,0,points,0,2);rects.add(points);
    if(g!=null){g.setColor(new java.awt.Color(p.color,true));g.fill(new java.awt.geom.RoundRectangle2D.Float(x,y,r-x,b-y,2*a,2*h));}
 }
 public void drawText(String s,float x,float y,Paint p){
    strings.add(s);
    Rect r=new Rect();p.getTextBounds(s,0,s.length(),r);
    float[] points={x,y+r.t,x+p.measureText(s),y+r.b,p.size,p.face.weight};
    transform.value.transform(points,0,points,0,2);layout.add(points);
    if(g!=null){g.setFont(p.font());g.setColor(new java.awt.Color(p.color,true));g.drawString(s,x,y);}
 }
 public void drawLine(float x,float y,float r,float b,Paint p){
    lines++;
    if(g!=null){g.setColor(new java.awt.Color(p.color,true));g.setStroke(new java.awt.BasicStroke(p.line,1,1));g.draw(new java.awt.geom.Line2D.Float(x,y,r,b));}
 }
}""",
"android.graphics.drawable.Drawable": """import android.graphics.*;
public abstract class Drawable {
 Rect bounds=new Rect();public int invalidations;
 public Rect getBounds(){return bounds;}
 public void setBounds(int l,int t,int r,int b){bounds.l=l;bounds.r=r;bounds.t=t;bounds.b=b;}
 public void invalidateSelf(){invalidations++;}
 public abstract void draw(Canvas c);public abstract void setAlpha(int a);
 public abstract void setColorFilter(ColorFilter c); public abstract int getOpacity();
}""",
"android.content.res.Resources": """public class Resources {
 public static int id(String name){return name.hashCode();}
 public int getIdentifier(String name,String type,String pkg){return type.equals("layout")?0:id(name);}
 public int getDimensionPixelSize(int id){return 60;}
}""",
"android.content.res.ColorStateList": "public class ColorStateList {public int getDefaultColor(){return 0xff55aaff;}}",
"android.view.ViewTreeObserver": """public class ViewTreeObserver {
 public interface OnPreDrawListener {boolean onPreDraw();}
 public OnPreDrawListener listener;
 public boolean isAlive(){return true;}
 public void addOnPreDrawListener(OnPreDrawListener c){if(listener!=null)throw new AssertionError();listener=c;}
 public void removeOnPreDrawListener(OnPreDrawListener c){if(listener!=c)throw new AssertionError();listener=null;}
}""",
"android.view.View": """import android.graphics.*;import android.content.res.Resources;
public class View {
 public static final int VISIBLE=0, LAYOUT_DIRECTION_RTL=1;
 public interface OnAttachStateChangeListener{void onViewAttachedToWindow(View v);void onViewDetachedFromWindow(View v);}
 public int id, vis, width=60, height=60; public Object tag; public Rect clip;
 public ViewGroup parent; public OnAttachStateChangeListener attachment;
 public final ViewGroup.LayoutParams lp=new ViewGroup.LayoutParams();
 public final ViewTreeObserver observer=new ViewTreeObserver();
 public int requests, left, top, scrollX, scrollY, direction;
 public float alpha=1f;
 public final Matrix matrix=new Matrix();
 public void requestLayout(){requests++;}
 public Object getParent(){return parent;}
 public int getLayoutDirection(){return direction;}public int getVisibility(){return vis;}
 public boolean isShown(){return vis==0;}
 public int getWidth(){return width;}public int getHeight(){return height;}
 public int getLeft(){return left;}public int getTop(){return top;}
 public int getScrollX(){return scrollX;}public int getScrollY(){return scrollY;}
 public Matrix getMatrix(){return matrix;}
 public float getX(){return left;}public float getY(){return top;}public float getAlpha(){return alpha;}
 public Object getTag(){return tag;}
 public boolean getClipBounds(Rect out){if(clip==null)return false;out.copy(clip);return true;}
 public void setClipBounds(Rect r){clip=null;if(r!=null){clip=new Rect();clip.copy(r);}}
 public ViewGroup.LayoutParams getLayoutParams(){return lp;}
 public void addOnAttachStateChangeListener(OnAttachStateChangeListener a){attachment=a;}
 public void removeOnAttachStateChangeListener(OnAttachStateChangeListener a){attachment=null;}
 public ViewTreeObserver getViewTreeObserver(){return observer;}
 public Resources getResources(){return new Resources();}
}""",
"android.view.ViewGroup": """import java.util.*;import android.graphics.drawable.Drawable;
public class ViewGroup extends View {
 public static class LayoutParams {public int width=-2;}
 public List<View> children=new ArrayList<>();
 public Set<Drawable> layers=new HashSet<>();
 public Set<Drawable> getOverlay(){return layers;}
 public int getChildCount(){return children.size();}public View getChildAt(int i){return children.get(i);}
 public <T extends View>T add(T v,int id){children.add(v);v.id=id;v.parent=this;return v;}
 @SuppressWarnings("unchecked") public <T extends View>T findViewById(int id){
   for(View c:children){if(c.id==id)return (T)c;if(c instanceof ViewGroup g){T r=g.findViewById(id);if(r!=null)return r;}}
   return null;
 }
 public <T extends View>T requireViewById(int id){return Objects.requireNonNull(findViewById(id));}
}""",
"android.widget.TextView": """public class TextView extends android.view.View {
 public String label=""; public int tint=-1;public CharSequence getText(){return label;}
 public int getCurrentTextColor(){return tint;}
}""",
"android.widget.ImageView": """public class ImageView extends android.view.View {
 public Object getDrawable(){return this;}
 public android.content.res.ColorStateList getImageTintList(){return null;}
}""",
"com.android.systemui.statusbar.StatusIconDisplayable":"""public interface StatusIconDisplayable {
 boolean isIconVisible();boolean getRemoveFlag();default boolean isIconBlocked(){return false;}
}""",
"com.android.systemui.statusbar.views.MiuiStatusIconContainer":"""public class MiuiStatusIconContainer extends android.view.ViewGroup {
 public int _layoutFrom;
 public java.util.List<String> ignoredSlots=new java.util.ArrayList<>();
 public void onMeasure(int w,int h){}
}""",
"com.android.systemui.statusbar.pipeline.mobile.ui.view.ModernStatusBarMobileView":"""public class ModernStatusBarMobileView
 extends android.view.ViewGroup implements com.android.systemui.statusbar.StatusIconDisplayable {
 public int subId,iconVisibleState;
 public boolean visible=true;public boolean isIconVisible(){return visible;}public boolean getRemoveFlag(){return false;}
}""",
pkg+".StackModule":"""class StackModule {
 int dataId=3;boolean airplane;boolean detached;
 void stop(Throwable e){throw new AssertionError(e);}
 void detached(android.view.ViewGroup v){detached=true;}
}"""
}
with tempfile.TemporaryDirectory() as tmp:
    root = pathlib.Path(tmp)
    files = []
    for name, code in stubs.items():
        space, cls = name.rsplit(".",1)
        path = root / (cls + ".java")
        path.write_text("package " + space + ";\n" + code, encoding="utf-8")
        files.append(path)
    files += [src/(name+".java") for name in ("StackRules","StackGlyph","StackLayer","StackHost","UiBindings")]
    files += [here/"RulesTest.java", here/"HostTest.java"]
    subprocess.run(["javac","-encoding","UTF-8","-d",tmp,*map(str,files)],check=True)
    for name in ("RulesTest","HostTest"):
        subprocess.run(["java","-Djava.awt.headless=true","-cp",tmp,pkg+"."+name],check=True)
    if "--preview" in sys.argv:
        subprocess.run(["javac","-cp",tmp,"-encoding","UTF-8","-d",tmp,str(here/"Render.java")],check=True)
        subprocess.run(["java","-Djava.awt.headless=true","-cp",tmp,pkg+".Render"],check=True)
