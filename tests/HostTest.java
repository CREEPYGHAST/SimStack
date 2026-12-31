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
        int requestedBlur, appliedBlur;

        // Model the two separate states in HyperOS 4 StatusBarIconAnimHelper.
        // Radius changes are cached even when the rendering call is skipped.
        void blur(int radius) {
            if (requestedBlur == radius) return;
            requestedBlur = radius;
            if (width > 0 && height > 0) appliedBlur = radius;
        }

        void measureSlot() {
            width = lp.width < 0 ? 60 : lp.width;
            group.width = box.width = Math.min(width, 60);
        }

        Sim(int sub, int level, String name) {
            subId=sub;
            satellite.vis=type.vis=8;
            bars.tag=id("stat_sys_signal_"+level);
            text.label=name;
        }
    }

    static void layout(StackHost host, int mode, Sim a, Sim b) throws Exception {
        try {
            host.beforeMeasure(mode);
            a.measureSlot();
            b.measureSlot();
        } finally {
            host.restoreWidths();
        }
        host.onPreDraw();
    }

    static void handover(UiBindings ui) throws Exception {
        MiuiStatusIconContainer h = new MiuiStatusIconContainer();
        StackModule owner = new StackModule();
        StackHost host = new StackHost(h,owner,ui);
        Sim a = h.add(new Sim(3,4,"5G"),1);
        Sim b = h.add(new Sim(7,2,"4G"),2);
        owner.dataId = b.subId;
        // SIM 1 is still animating when the two native slots first merge on Wi-Fi.
        a.blur(30);
        layout(host, STATUS, a, b);
        a.blur(0);
        owner.dataId = a.subId;
        layout(host, STATUS, a, b);
        a.blur(0);
        check(a.requestedBlur == 0 && a.appliedBlur == 0,
                "SIM 2 -> SIM 1: requested blur " + a.requestedBlur + ", rendered blur " + a.appliedBlur);
        check(a.box.layers.isEmpty() && b.box.layers.isEmpty() && a.layers.isEmpty() && b.layers.isEmpty(),
                "neither native blur target contains the stacked drawable");
        check(h.layers.size() == 1 && a.clip == null && b.clip.width() == 0, "Wi-Fi handover");
        var layer = h.layers.iterator().next();
        for (int i = 0; i < 12; i++) {
            Sim old = i % 2 == 0 ? a : b, next = old == a ? b : a;
            old.blur(30);
            owner.dataId = next.subId;
            host.onPreDraw();
            host.onPreDraw();
            check(h.requests == i+1 && h.layers.contains(layer) && next.clip.width() == 0,
                    "handover between measure and draw keeps one frame and requests one layout");
            layout(host, STATUS, a, b);
            old.blur(0);
            check(old.appliedBlur == 0 && old.width == 1 && old.clip.width() == 0,
                    "blur reset can reach the collapsed SIM");
            check(next.width == 60 && next.clip == null && next.appliedBlur == 0
                    && h.layers.contains(layer), "same host layer follows the new data SIM");
            Canvas frame = draw(h);
            check(frame.strings.isEmpty() && frame.bars.size() == 8
                    && (frame.bars.get(6) == -1) == (next == a)
                    && (frame.bars.get(7) == -1) == (next == b), "upper and lower levels follow data SIM");
        }
        // A native transition can leave nonzero blur on a visible SIM. Only its
        // position, scale and opacity should reach the common overlay.
        a.blur(30);
        a.type.vis = 0;
        h.width = 300;
        layout(host, STATUS, a, b);
        Canvas start = draw(h);
        a.left = 2;
        a.top = 1;
        a.matrix.setScale(.5f,.5f);
        a.matrix.postTranslate(110,4);
        a.group.left = 8;
        a.group.top = 6;
        a.group.scrollX = 2;
        a.box.matrix.postTranslate(4,2);
        a.alpha = a.box.alpha = .5f;
        host.onPreDraw();
        Canvas moved = draw(h);
        check(a.appliedBlur == 30 && a.layers.isEmpty() && a.box.layers.isEmpty(),
                "the native blur belongs to SystemUI alone");
        check(moved.transform.isIdentity(), "canvas restored");
        check(moved.bars.get(0) == 0x40ffffff, "combined opacity follows the native chain");
        check(Math.abs(moved.rects.get(0)[0] - (117 + start.rects.get(0)[0]*.5f)) < .01f
                && Math.abs(moved.rects.get(0)[1] - (9 + start.rects.get(0)[1]*.5f)) < .01f,
                "root and signal transforms in host coordinates");
        check(Math.abs(moved.layout.get(0)[0] - (117 + start.layout.get(0)[0]*.5f)) < .01f,
                "text follows signal");
        int redraws = layer.invalidations;
        host.onPreDraw();
        check(layer.invalidations == redraws, "unchanged transform has no redraw cost");
        a.matrix.postTranslate(10,0);
        host.onPreDraw();
        check(layer.invalidations == redraws + 1 && Math.abs(draw(h).rects.get(0)[0]
                - moved.rects.get(0)[0] - 10) < .01f, "translation alone invalidates");
        a.blur(0);
        // SystemUI may replace and reorder a SIM view instead of reusing it.
        h.children.remove(a);
        a.parent = null;
        Sim replacement = h.add(new Sim(3,1,"5G"),1);
        replacement.type.vis = 0;
        h.direction = 1;
        layout(host, STATUS, replacement, b);
        check(a.bars.clip == null && a.type.clip == null && replacement.bars.clip.width() == 0,
                "rebind restores the retired view and selects by subscription");
        check(draw(h).strings.equals(java.util.List.of("5G")) && b.clip.width() == 0,
                "one label remains after reordering");
        owner.dataId = b.subId;
        b.type.vis = 0;
        layout(host, STATUS, replacement, b);
        check(draw(h).strings.equals(java.util.List.of("4G")) && replacement.type.clip == null,
                "mobile data handover switches RAT and restores old clip");
        layout(host, mode(6,true,false,false), replacement, b);
        check(h.layers.isEmpty() && replacement.clip == null && b.bars.clip == null && b.type.clip == null
                && replacement.width == 60 && b.width == 60, "native control center restores both SIMs");
        owner.dataId = replacement.subId;
        layout(host, mode(6,true,false,false), replacement, b);
        check(h.layers.isEmpty() && h.observer.listener == null, "switch while control center is native");
        layout(host, mode(0,true,false,false), replacement, b);
        check(draw(h).strings.equals(java.util.List.of("5G")), "status bar follows data SIM on return");
        host.onViewDetachedFromWindow(h);
        check(h.layers.isEmpty() && b.clip == null && replacement.type.clip == null, "detach after handover");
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
        handover(ui);
        StackModule owner=new StackModule();
        StackHost host=new StackHost(h,owner,ui);
        Sim a=h.add(new Sim(3,4,"5G"),1);
        Sim b=h.add(new Sim(7,2,"4G"),2);
        Rect clip = new Rect(); clip.r=55;clip.b=60;
        b.setClipBounds(clip);
        host.beforeMeasure(STATUS);
        check(b.lp.width==1 && a.lp.width==-2,"secondary stays measurable");
        host.restoreWidths();
        check(b.lp.width==-2 && a.lp.width==-2,"width restore");
        host.onPreDraw();
        Canvas c=draw(h);
        check(c.bars.size()==8 && c.bars.stream().filter(i->i==-1).count()==6,"two levels");
        check(a.bars.clip.width()==0 && b.clip.width()==0,"only native drawings clipped");
        check(c.strings.isEmpty(),"no hidden type text when on Wi-Fi");
        int inv=h.layers.iterator().next().invalidations;
        for(int i=0;i<80;i++)host.onPreDraw();
        check(h.requests==0 && inv==h.layers.iterator().next().invalidations,"idle pre-draw stable");
        b.bars.tag=id("stat_sys_signal_1_no_voice");
        host.onPreDraw();
        check(draw(h).bars.stream().filter(i->i==-1).count()==5,"signal change without a layout");
        a.text.tint=0xbf000000;
        host.onPreDraw();
        check(draw(h).bars.get(0)==0xbf000000,"tint update");
        a.type.vis=0;
        host.beforeMeasure(STATUS);host.restoreWidths();host.onPreDraw();
        check(a.type.clip!=null && draw(h).strings.equals(java.util.List.of("5G")),"compact data type");
        owner.dataId=7;
        host.beforeMeasure(STATUS);
        check(a.lp.width==1 && b.lp.width==-2,"data SIM switch");
        host.restoreWidths();host.onPreDraw();
        check(a.box.layers.isEmpty() && b.box.layers.isEmpty() && h.layers.size()==1 && a.type.clip==null,"layer stays on host");
        check(b.clip.equals(clip),"old nonempty clip restored");
        host.beforeMeasure(CONTROL);
        check(b.lp.width>60 && a.lp.width==1,"reserve one width for two labels");
        b.width=b.lp.width;
        host.restoreWidths();host.onPreDraw();
        check(draw(h).strings.equals(java.util.List.of("4G","5G")),"panel label order");
        check(b.layers.isEmpty() && b.group.clip!=null,"panel uses the unblurred host overlay");
        b.bars.tag=id("stat_sys_signal_null");host.onPreDraw();
        check(draw(h).lines==2,"no service glyph");
        a.satellite.vis=0;
        host.beforeMeasure(CONTROL);host.restoreWidths();host.onPreDraw();
        check(a.clip==null && b.group.clip==null && h.layers.isEmpty(),"satellite restores native");
        a.satellite.vis=8;
        b.bars.tag=id("unexpected");
        host.beforeMeasure(STATUS);host.restoreWidths();host.onPreDraw();
        check(a.clip==null && h.layers.isEmpty(),"unknown resource stays native");
        b.bars.tag=id("stat_sys_signal_2");
        host.onPreDraw();host.onPreDraw();
        check(h.requests==1,"one request when binding becomes ready");
        host.beforeMeasure(STATUS);host.restoreWidths();host.onPreDraw();
        check(!h.layers.isEmpty(),"reactivated");
        owner.airplane=true;
        host.beforeMeasure(STATUS);host.restoreWidths();
        check(h.observer.listener==null && a.clip==null && h.layers.isEmpty(),"airplane cleanup");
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
        check(h.layers.isEmpty() && a.clip==null && h.observer.listener==null,"single SIM cleanup");
        h.children.add(b);
        host.beforeMeasure(STATUS);host.restoreWidths();host.onPreDraw();
        host.beforeMeasure(NATIVE);host.restoreWidths();
        check(h.observer.listener==null && a.clip==null && h.layers.isEmpty(),"switch off");
        host.beforeMeasure(STATUS);host.restoreWidths();host.onPreDraw();
        host.onViewDetachedFromWindow(h);
        check(h.observer.listener==null && owner.detached && a.clip==null && h.layers.isEmpty(),"detach");
        System.out.println("PASS "+count+" host checks");
    }
}
