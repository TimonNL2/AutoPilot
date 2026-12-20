package nl.timon.autopilot;

/** Distances in blocks. Speeds are per game tick. */
final class Steering {
    private Steering(){}
    static double limit(int speed){
        return switch(speed){case 1 -> .285; case 3 -> .54; default -> .42;};
    }
    static double step(double remaining,double previous,double limit){
        if(remaining<=0)return 0;
        // Accelerate gently and brake only at a real corner or destination.
        return Math.min(remaining,Math.min(previous+.10,Math.min(limit,Math.sqrt(.26*remaining))));
    }
    static double pace(double distance,int mode){
        double max=switch(mode){case 1->.185; case 3->.285; default->.255;};
        return Math.max(0,Math.min(distance*.52,Math.min(max,.04+.102*distance)));
    }
    static float turn(float yaw,float goal,float max){
        float delta=(goal-yaw)%360;
        if(delta>180)delta-=360;
        if(delta< -180)delta+=360;
        return yaw+Math.max(-max,Math.min(max,delta));
    }
}
