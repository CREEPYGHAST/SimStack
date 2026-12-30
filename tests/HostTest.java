package io.github.creepyghast.simstack;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import com.android.systemui.statusbar.views.MiuiStatusIconContainer;
import com.android.systemui.statusbar.pipeline.mobile.ui.view.ModernStatusBarMobileView;
import static android.content.res.Resources.id;
import static io.github.creepyghast.simstack.StackRules.*;

public final class HostTest {
    static int count;
    static void check(boolean ok, String msg) {
        if (!ok) throw new AssertionError(msg);
        count++;
    }
    static class Sim extends ModernStatusBarMobileView {
        ViewGroup group = add(new ViewGroup(),id("mobile_group"));
        ViewGroup box = group.add(new ViewGroup(),id("mobile_signal_container"));
        ImageView bars = box.add(new ImageView(),id("mobile_signal"));
        ImageView type = box.add(new ImageView(),id("mobile_type"));
        ImageView satellite = box.add(new ImageView(),id("mobile_satellite"));
        TextView text = group.add(new TextView(),id("mobile_type_single"));
        Sim(int sub, int level, String name) {
            subId=sub;
            satellite.vis=type.vis=8;
            bars.tag=id("stat_sys_signal_"+level);
            text.label=name;
        }
    }

    static Canvas draw(ViewGroup parent) {
        check(parent.layers.size()==1,"single layer");
        Canvas c=new Canvas();
        parent.layers.iterator().next().draw(c);
        return c;
    }

    static void geometry() {
        StackGlyph glyph = new StackGlyph();
        for (int side : new int[]{40, 55, 60, 66, 80}) {
            for (boolean rtl : new boolean[]{false, true}) {
                for (String label : new String[]{"5G","4G","5G+","5G++","LTE+"}) {
                    Canvas c = new Canvas();
                    int w = glyph.measure(side,label,"",false);
                    glyph.draw(c,0,0,w,4,4,-1,0,rtl);
                    boolean clear = true;
                    for (float[] t : c.layout) {
                        clear &= t[0]>=-.05f && t[2]<=w+.05f && t[1]>0;
                        for (float[] bar : c.rects) {
                            if (t[0]<bar[2] && t[2]>bar[0] && t[3]>=bar[1]) clear=false;
                        }
                    }
                    check(clear,"network label overlaps bars or escapes bounds: "+label+" side="+side+" rtl="+rtl);
                    if (label.equals("5G")) {
                        float[] labelBox=c.layout.get(0);
                        float center=(labelBox[0]+labelBox[2])*.5f;
                        float dx=rtl ? side-center : center-(w-side);
                        check(dx>=.025f*side && dx<=.055f*side,"anchor over the first bar");
                        check(Math.abs(labelBox[4]-.375f*side)<.01f && labelBox[5]>=700,"larger, heavy text");
                        if(side==60 && !rtl) System.out.println("Status 5G at 60 px, center relative to signal = "+dx);
                    }
                }
            }
        }
        // A control center with no text for SIM 2 must still use the two-row layout.
        Canvas panel = new Canvas();
        int width = glyph.measure(60,"5G","",true);
        glyph.draw(panel,0,0,width,4,2,-1,0,false);
        float[] t=panel.layout.get(0);
        check(t[2]<panel.rects.get(0)[0] && t[4]==18 && t[5]==650,"unchanged control center");
        Canvas noService = new Canvas();
        width=glyph.measure(60,"5G","",false);
        glyph.draw(noService,0,0,width,NO_SERVICE,2,-1,0,false);
        check(noService.strings.isEmpty() && noService.lines==2,"avoid no-service cross");
    }

    public static void main(String[] args) throws Exception {
        geometry();
        UiBindings ui=new UiBindings(HostTest.class.getClassLoader());
        MiuiStatusIconContainer h=new MiuiStatusIconContainer();
        ui.loadResources(h.getResources());
        StackModule owner=new StackModule();
        StackHost host=new StackHost(h,owner,ui);
        Sim a=h.add(new Sim(3,4,"5G"),1);
        Sim b=h.add(new Sim(7,2,"4G"),2);
        Rect clip = new Rect(); clip.r=55;clip.b=60;
        b.setClipBounds(clip);
        host.beforeMeasure(STATUS);
        check(b.lp.width==0 && a.lp.width==-2,"secondary width collapsed");
        host.restoreWidths();
        check(b.lp.width==-2 && a.lp.width==-2,"width restore");
        host.onPreDraw();
        Canvas c=draw(a.box);
        check(c.bars.size()==8 && c.bars.stream().filter(i->i==-1).count()==6,"two levels");
        check(a.bars.clip.width()==0 && b.clip.width()==0,"only native drawings clipped");
        check(c.strings.isEmpty(),"no hidden type text when on Wi-Fi");
        int inv=a.box.layers.iterator().next().invalidations;
        for(int i=0;i<80;i++)host.onPreDraw();
        check(h.requests==0 && inv==a.box.layers.iterator().next().invalidations,"idle pre-draw stable");
        b.bars.tag=id("stat_sys_signal_1_no_voice");
        host.onPreDraw();
        check(draw(a.box).bars.stream().filter(i->i==-1).count()==5,"signal change without a layout");
        a.text.tint=0xbf000000;
        host.onPreDraw();
        check(draw(a.box).bars.get(0)==0xbf000000,"tint update");
        a.type.vis=0;
        host.beforeMeasure(STATUS);host.restoreWidths();host.onPreDraw();
        check(a.type.clip!=null && draw(a.box).strings.equals(java.util.List.of("5G")),"compact data type");
        owner.dataId=7;
        host.beforeMeasure(STATUS);
        check(a.lp.width==0 && b.lp.width==-2,"data SIM switch");
        host.restoreWidths();host.onPreDraw();
        check(a.box.layers.isEmpty() && b.box.layers.size()==1 && a.type.clip==null,"layer migrated");
        check(b.clip.equals(clip),"old nonempty clip restored");
        host.beforeMeasure(CONTROL);
        check(b.lp.width>60 && a.lp.width==0,"reserve one width for two labels");
        b.width=b.lp.width;
        host.restoreWidths();host.onPreDraw();
        check(draw(b).strings.equals(java.util.List.of("4G","5G")),"panel label order");
        check(b.box.layers.isEmpty() && b.group.clip!=null,"panel owns root overlay");
        b.bars.tag=id("stat_sys_signal_null");host.onPreDraw();
        check(draw(b).lines==2,"no service glyph");
        a.satellite.vis=0;
        host.beforeMeasure(CONTROL);host.restoreWidths();host.onPreDraw();
        check(a.clip==null && b.group.clip==null && b.layers.isEmpty(),"satellite restores native");
        a.satellite.vis=8;
        b.bars.tag=id("unexpected");
        host.beforeMeasure(STATUS);host.restoreWidths();host.onPreDraw();
        check(a.clip==null && b.box.layers.isEmpty(),"unknown resource stays native");
        b.bars.tag=id("stat_sys_signal_2");
        host.onPreDraw();host.onPreDraw();
        check(h.requests==1,"one request when binding becomes ready");
        host.beforeMeasure(STATUS);host.restoreWidths();host.onPreDraw();
        check(!b.box.layers.isEmpty(),"reactivated");
        owner.airplane=true;
        host.beforeMeasure(STATUS);host.restoreWidths();
        check(h.observer.listener==null && a.clip==null && b.box.layers.isEmpty(),"airplane cleanup");
        owner.airplane=false;
        h.ignoredSlots.add("mobile");
        host.beforeMeasure(STATUS);host.restoreWidths();
        check(h.observer.listener==null,"ignored slot");
        h.ignoredSlots.clear();
        b.visible=false;
        host.beforeMeasure(STATUS);host.restoreWidths();
        check(h.observer.listener==null,"hidden SIM");
        b.visible=true;
        host.beforeMeasure(STATUS);host.restoreWidths();host.onPreDraw();
        h.children.remove(b);
        host.beforeMeasure(STATUS);host.restoreWidths();
        check(b.box.layers.isEmpty() && a.clip==null && h.observer.listener==null,"single SIM cleanup");
        h.children.add(b);
        host.beforeMeasure(STATUS);host.restoreWidths();host.onPreDraw();
        host.beforeMeasure(NATIVE);host.restoreWidths();
        check(h.observer.listener==null && a.clip==null && b.box.layers.isEmpty(),"switch off");
        host.beforeMeasure(STATUS);host.restoreWidths();host.onPreDraw();
        host.onViewDetachedFromWindow(h);
        check(h.observer.listener==null && owner.detached && a.clip==null && b.box.layers.isEmpty(),"detach");
        System.out.println("PASS "+count+" host checks");
    }
}
