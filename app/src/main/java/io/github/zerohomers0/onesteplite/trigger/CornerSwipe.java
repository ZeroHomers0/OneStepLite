package io.github.zerohomers0.onesteplite;

/** Pure recognizer. False means no authority to cancel the original pointer stream. */
final class CornerSwipe {
    private boolean candidate;
    private boolean fromBottom;
    private int pointer, width, height, rotation, sign, sweepPx, maxVerticalDriftPx;
    private float x, y;
    private long time;
    void down(int pointer, int count, float x, float y, long time,
            int width, int height, int rotation, int regionPx, int sweepPx,
            int maxVerticalDriftPx) {
        reset();
        fromBottom = false;
        if (count != 1 || width < 640 || height <= 0 || !Float.isFinite(x) || !Float.isFinite(y) || x < 0 || x >= width
                || y < 0 || y >= regionPx) return;
        if (x < regionPx) sign = 1;
        else if (x >= width - regionPx) sign = -1;
        else return;
        this.pointer = pointer; this.x = x; this.y = y; this.time = time;
        this.width = width; this.height = height; this.rotation = rotation;
        this.sweepPx = sweepPx;
        this.maxVerticalDriftPx = maxVerticalDriftPx;
        candidate = true;
    }

    void downFromBottom(int pointer, int count, float x, float y, long time, int width,
            int height, int rotation, int regionPx, int distancePx, int reverseSlopPx) {
        down(pointer,count,x,height-y,time,width,height,rotation,regionPx,distancePx,reverseSlopPx);
        if (candidate) {
            this.y = y;
            fromBottom = true;
        }
    }
    boolean move(int pointer, int count, float x, float y, long time,
            int width, int height, int rotation) {
        if (!candidate) return false;
        if (pointer != this.pointer || count != 1 || width != this.width
                || height != this.height || rotation != this.rotation
                || time < this.time || time - this.time > 500) {
            reset();
            return false;
        }
        int sweep = this.sweepPx > 0 ? this.sweepPx : Math.round(58f * (this.width / 1080f));
        int maxVerticalDrift = this.maxVerticalDriftPx > 0 ? this.maxVerticalDriftPx
                : Math.round(24f * (this.width / 1080f));
        float inward = (x - this.x) * sign;
        if (fromBottom) {
            float upward = this.y - y;
            float larger = Math.max(inward,upward);
            if (!Float.isFinite(x) || !Float.isFinite(y) || x < 0 || x >= width || y < 0 || y > height
                    || inward < -maxVerticalDrift || upward < -maxVerticalDrift
                    || (larger >= sweep && Math.min(inward,upward) < larger / 6f)) {
                reset();
                return false;
            }
            if (inward < sweep || upward < sweep || inward > 2.75f * upward
                    || upward > 1.88f * inward) return false;
            reset();
            return true;
        }
        float verticalDrift = Math.abs(y - this.y);
        if (verticalDrift > maxVerticalDrift) {
            reset();
            return false;
        }
        if (inward < sweep) return false;
        reset();
        return true;
    }
    void reset() { candidate = false; }
    boolean active() { return candidate; }
    /** 起始角：1=左角，-1=右角（用于决定打开一步时主区在哪边）。 */
    int sign() { return sign; }
}
