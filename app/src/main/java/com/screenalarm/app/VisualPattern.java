package com.screenalarm.app;

import java.util.Locale;

/** Color samples only; there is no image persistence and no input automation. */
final class VisualPattern {
    static final int N = 12;
    interface PixelSource {
        int width();
        int height();
        int rgb(int x, int y);
    }
    final int screenW, screenH, x, y, w, h;
    final int[] colors;
    VisualPattern(int sw, int sh, int x, int y, int w, int h, int[] colors) {
        this.screenW=sw; this.screenH=sh; this.x=x; this.y=y; this.w=w; this.h=h;
        this.colors=colors.clone();
    }
    static VisualPattern learn(PixelSource f, int x, int y, int w, int h) {
        if (w<12 || h<12 || x<0 || y<0 || x+w>f.width() || y+h>f.height())
            throw new IllegalArgumentException("Alan geçersiz");
        int[] c=new int[N*N];
        for (int j=0;j<N;j++) for (int i=0;i<N;i++)
            c[j*N+i]=f.rgb(x+offset(i,w),y+offset(j,h)) & 0xffffff;
        return new VisualPattern(f.width(), f.height(), x,y,w,h,c);
    }
    private static int offset(int i,int size) { return (int)((i+0.5)*size/N); }
    private static int diff(int a,int b) {
        return Math.abs((a>>16&255)-(b>>16&255))+Math.abs((a>>8&255)-(b>>8&255))+Math.abs((a&255)-(b&255));
    }
    boolean correctSize(PixelSource f) { return f.width()==screenW && f.height()==screenH; }
    boolean at(PixelSource f,int px,int py,int threshold) {
        if (!correctSize(f) || px<0 || py<0 || px+w>screenW || py+h>screenH) return false;
        int total=0, limit=threshold*3*N*N;
        for (int j=0;j<N;j++) for (int i=0;i<N;i++) {
            total += diff(colors[j*N+i],f.rgb(px+offset(i,w),py+offset(j,h)));
            if(total>limit) return false;
        }
        return true;
    }
    boolean fixed(PixelSource f,int threshold) {
        if(!correctSize(f)) return false;
        if(at(f,x,y,threshold)) return true;
        for(int dy=-6;dy<=6;dy+=3) for(int dx=-6;dx<=6;dx+=3)
            if(at(f,x+dx,y+dy,threshold)) return true;
        return false;
    }
    boolean vertical(PixelSource f,int threshold) {
        if(!correctSize(f)) return false;
        if(fixed(f,threshold)) return true;
        // Search only the selected column, with limited horizontal drift.
        int minY=Math.max(0,y-screenH/3), maxY=Math.min(screenH-h,y+screenH/3);
        int minX=Math.max(0,x-6), maxX=Math.min(screenW-w,x+6);
        for (int py=minY;py<=maxY;py+=2)
            for(int px=minX;px<=maxX;px+=3)
                if(at(f,px,py,threshold)) return true;
        return false;
    }
    String encode() {
        StringBuilder s=new StringBuilder();
        s.append(screenW).append(',').append(screenH).append(',').append(x).append(',').append(y)
            .append(',').append(w).append(',').append(h);
        for(int c:colors) s.append(',').append(String.format(Locale.ROOT,"%06x",c));
        return s.toString();
    }
    static VisualPattern decode(String s) {
        if(s==null || s.isEmpty()) return null;
        try {
            String[] a=s.split(",");
            if(a.length!=6+N*N) return null;
            int sw=Integer.parseInt(a[0]),sh=Integer.parseInt(a[1]),x=Integer.parseInt(a[2]),
                y=Integer.parseInt(a[3]),w=Integer.parseInt(a[4]),h=Integer.parseInt(a[5]);
            if(sw<=0||sh<=0||w<12||h<12||x<0||y<0||x+w>sw||y+h>sh) return null;
            int[] c=new int[N*N];
            for(int i=0;i<c.length;i++) c[i]=Integer.parseInt(a[6+i],16);
            return new VisualPattern(sw,sh,x,y,w,h,c);
        } catch(RuntimeException e) { return null; }
    }
}
