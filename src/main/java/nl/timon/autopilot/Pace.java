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
    /** Take the next block of the line? Only when the player has walked up to
     *  it, and with no more than a few breaks the server has yet to answer. */
    static boolean next(double away,int unanswered){return away<=2.2 && unanswered<3;}
    /** The server confirmed a block. */
    void confirmed(){if(wait>0)wait--;}
}
