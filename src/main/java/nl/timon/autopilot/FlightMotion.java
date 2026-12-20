package nl.timon.autopilot;

/** Altitude control in blocks per client tick. Every adjustment goes through
 * ordinary player movement and collision detection. */
final class FlightMotion {
    private static final double STEP = 0.05;
    private double lastY, descent, settleAt;
    private int levelTicks;
    private boolean tracking, settling;

    void reset() {
        tracking=settling=false;
        descent=levelTicks=0;
    }

    double next(double y, double desired, boolean supported, boolean roomAbove, boolean roomBelow) {
        if(supported) { reset(); return desired; }
        double change=tracking ? y-lastY : 0;
        tracking=true;
        lastY=y;
        if(change>0.001) descent=0;
        else descent-=change;
        if(change<=-0.04) levelTicks=0;
        else levelTicks++;

        // Recover the measured height, even if a ceiling shortened the last step.
        if(settling) {
            settling=false;
            double back=settleAt-y;
            if(Math.abs(desired)<.07 && Math.abs(back)<=STEP+1e-6
                    && (back<0 ? roomBelow : roomAbove)) return back;
        }
        // Break up sustained descents before touching a floor.
        if(descent>=1.8 && roomAbove) return STEP;
        if(levelTicks<18 || !roomBelow || desired<=-0.04) return desired;
        levelTicks=0;
        if(Math.abs(desired)<0.001) {
            settling=true;
            settleAt=y;
            if(roomAbove) return STEP;
        }
        return -STEP;
    }
}
