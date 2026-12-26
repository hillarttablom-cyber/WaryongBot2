package com.screenalarm.app;

/** Latch one alarm for an episode, ignoring intermittent blinking. */
final class PresenceGate {
    private final int hitsRequired;
    private final long absentMs;
    private boolean latched;
    private long lastSeen;
    private int hits;
    PresenceGate(int hitsRequired,long absentMs) {
        this.hitsRequired=hitsRequired; this.absentMs=absentMs;
    }
    boolean update(boolean visible,long now) {
        if(visible){
            lastSeen=now;
            if(latched) return false;
            hits++;
            if(hits>=hitsRequired) { latched=true; return true; }
            return false;
        }
        hits=0;
        if(latched && now-lastSeen>=absentMs) latched=false;
        return false;
    }
    void reset() { latched=false; hits=0; lastSeen=0; }
}
