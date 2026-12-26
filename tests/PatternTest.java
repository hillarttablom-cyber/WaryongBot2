package com.screenalarm.app;
public class PatternTest {
    public static void main(String[] args) {
        VisualPattern.PixelSource f=new VisualPattern.PixelSource(){
            public int width(){return 100;} public int height(){return 100;}
            public int rgb(int x,int y){return (x>=20&&x<40&&y>=30&&y<50)?((x+y)%2==0?0xffffff:0x000000):0x445566;}
        };
        VisualPattern p=VisualPattern.learn(f,20,30,20,20);
        VisualPattern q=VisualPattern.decode(p.encode());
        if(q==null||!q.fixed(f,10)||q.at(f,0,0,10))throw new AssertionError("Template");
        PresenceGate gate=new PresenceGate(2,5000);
        if(gate.update(true,0)||!gate.update(true,350)||gate.update(false,800)||gate.update(true,1100))throw new AssertionError("Latch");
        gate.update(false,6200);
        if(gate.update(true,6500)||!gate.update(true,6850))throw new AssertionError("Rearm");
        System.out.println("Pattern and detection-latch tests passed.");
    }
}
