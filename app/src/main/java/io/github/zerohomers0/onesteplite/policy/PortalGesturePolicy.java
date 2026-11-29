package io.github.zerohomers0.onesteplite;

/** Bounds every source handoff to one live pointer and one workspace snapshot. */
final class PortalGesturePolicy {
    static final long OFFER_MS=1200,MAX_HOLD_MS=15_000;
    static final long PREFERRED_SOURCE_WAIT_MS=120;
    static final int REGION=0,VIEW_TEXT=1,PORTAL_TEXT=2,SYSTEM_TEXT=3;
    static final int VIEW_SELECTION=4,VIEW_IMAGE=5,PORTAL_IMAGE=6,SYSTEM_IMAGE=7;
    private PortalGesturePolicy(){}
    static boolean live(boolean active,boolean attached,int pointers,long down,long now) {
        return active && attached && pointers>=1 && pointers<=2 && down>0 && now>=down && now-down<=MAX_HOLD_MS;
    }
    static boolean offer(long expected,long actual,long issued,long now) {
        return expected>0 && expected==actual && issued>0 && now>=issued && now-issued<=OFFER_MS;
    }
    static boolean replaces(int current,int incoming,boolean duplicateText) {
        return incoming>current || incoming==current && incoming>=PORTAL_TEXT && incoming<=SYSTEM_TEXT && !duplicateText;
    }
    static boolean sameTouch(float[] touch,float x,float y,int tolerance) {
        return touch!=null && touch.length==2 && distance(touch[0],touch[1],x,y)<=tolerance;
    }
    static double distance(float x,float y,float originX,float originY) {
        return Math.hypot(x-originX,y-originY);
    }
}
