package io.github.creepyghast.simstack;

import android.graphics.Canvas;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Illustrate the real glyph paths using the test Java2D adapter, not a device capture. */
public class Render {
    static void center(Graphics2D g, String text, int x, int y, int size, boolean bold, int color) {
        g.setColor(new Color(color));
        g.setFont(new Font("Microsoft YaHei", bold ? Font.BOLD : Font.PLAIN, size));
        g.drawString(text, x - g.getFontMetrics().stringWidth(text)/2, y);
    }

    public static void main(String[] args) throws Exception {
        BufferedImage image=new BufferedImage(1200,484,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setColor(new Color(0xeff4f3));g.fillRect(0,0,1200,484);
        Canvas c=new Canvas();c.g=g;
        for(int i=0;i<2;i++){
            boolean panel=i==1;
            int mid=310+580*i;
            g.setColor(new Color(panel ? 0x182526 : 0xffffff));g.fillRoundRect(mid-272,34,544,350,38,38);
            center(g,panel ? "控制中心" : "状态栏",mid,107,34,true,panel?0xf0f7f6:0x1a2929);
            StackGlyph glyph=new StackGlyph();
            int w=glyph.measure(190,"5G",panel ? "4G" : "",panel);
            glyph.draw(c,mid-w*.5f,136,w,4,2,panel?0xffffffff:0xbf000000,panel?0x66ffffff:0x4c000000,false);
        }
        center(g,"模拟预览    ·    上排为默认数据卡，下排为另一张卡",600,447,27,false,0x425c58);
        g.dispose();
        ImageIO.write(image,"png",new File("SimStack-preview.png"));
    }
}
