package nl.timon.autopilot;

/** Digging a row on foot with the ordinary keys: forward and sprint held, the
 *  crosshair a fixed bit down in front of the feet. Pure numbers, so it can be
 *  tested without the game. */
final class Row {
    private Row(){}
    /** Looking down this far hits a block at foot height from about 0.7 to
     *  1.9 blocks ahead: close enough to walk on without a stop. */
    static final float PITCH=40;
    /** Speed gained per tick while sprinting, and what is left after a tick
     *  on ordinary ground. */
    static final double PUSH=.1274, SLIP=.546;
    /** How far the player still slides without keys at this speed. */
    static double slide(double speed){return speed/(1-SLIP);}
    /** Hold forward for one more tick to end up near a point this far ahead? */
    static boolean push(double left,double speed){return left>slide(speed+PUSH)-.14;}
    /** Degrees to turn towards the middle of the row when this far beside it. */
    static double back(double beside){return Math.toDegrees(Math.atan2(beside,1.5));}
}
