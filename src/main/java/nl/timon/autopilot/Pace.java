package nl.timon.autopilot;

/** Tempo while mining a line. The bot digs like a player who holds the
 *  button and keeps walking: it does not wait for the server on every block.
 *  When the server really puts blocks back, the breaks get a little more time
 *  in between, and that extra time disappears again when all goes well. */
final class Pace {
    static final int FAST=2, SLOW=8, GOOD=24;
    /** Is a break final? 1: the server says the block is gone. -1: it is still
     *  there after waiting long enough. 0: keep waiting, and keep walking. */
    static int verdict(int age,boolean gone,boolean solid){
        return gone ? 1 : age>=(solid?20:40) ? -1 : 0;
    }
    private int gap=FAST,good;
    private boolean told;
    int gap(){return gap;}
    /** A block came back. Several at once count as one. True when it slows down. */
    boolean refused(){
        good=0;
        if(told || gap>=SLOW)return false;
        told=true;gap=Math.min(SLOW,gap+2);
        return true;
    }
    /** The server confirmed a block. */
    void confirmed(){
        told=false;
        if(++good>=GOOD){good=0;gap=Math.max(FAST,gap-1);}
    }
    /** Take the next block of the line? Only when it is close in front of the
     *  player, and not while many breaks are still unanswered. */
    static boolean next(double away,int unanswered){return away<=2.2 && unanswered<3;}
}
