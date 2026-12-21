package nl.timon.autopilot;

/** How far to trust the client's own prediction while mining. Normally the
 *  next block starts right away. When the server puts a block back, wait for
 *  its answer on every block for a while, longer after each new refusal. */
final class Pace {
    static final int FIRST=16, MOST=1024;
    private int wait,next=FIRST;
    boolean careful(){return wait>0;}
    /** A block came back. True when this starts a careful period. */
    boolean refused(){
        if(wait>0)return false;
        wait=next;next=Math.min(MOST,next*4);
        return true;
    }
    /** The server confirmed a block. */
    void confirmed(){if(wait>0)wait--;}
}
