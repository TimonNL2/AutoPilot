package nl.timon.autopilot;

import java.util.*;
import java.util.function.ToIntFunction;

/** Serpentine order from the nearest corner, in lanes of up to three rows:
 *  the player walks the middle row and clears both sides on the way. */
record Strip(int x,int z,int width,int depth,boolean fromEast,boolean fromSouth) {
    static final int LANE=3;
    static Strip near(int x,int z,int width,int depth,int startX,int startZ){
        return new Strip(x,z,width,depth,2L*(startX-x)>width-1,2L*(startZ-z)>depth-1);
    }
    int index(int px,int pz){
        int a=px-x,b=pz-z;
        if(fromEast)a=width-1-a;
        if(fromSouth)b=depth-1-b;
        int n=Math.max(width,depth),rows=Math.min(width,depth),row=width>=depth?b:a,col=width>=depth?a:b;
        int lane=row/LANE,wide=Math.min(LANE,rows-lane*LANE),side=row%LANE;
        int along=(lane&1)==0?col:n-1-col;
        return lane*LANE*n+along*wide+((along&1)==0?side:wide-1-side);
    }
    /** The middle row of a lane, where the player walks. */
    boolean middle(int px,int pz){
        int a=fromEast?width-1-(px-x):px-x,b=fromSouth?depth-1-(pz-z):pz-z;
        int rows=Math.min(width,depth),row=width>=depth?b:a,lane=row/LANE;
        return row%LANE==Math.min(LANE,rows-lane*LANE)/2;
    }
    /** The first n cells in strip order. */
    <T> List<T> front(Collection<T> cells,ToIntFunction<T> xOf,ToIntFunction<T> zOf,int n){
        return cells.stream().sorted(Comparator.comparingInt((T c)->index(xOf.applyAsInt(c),zOf.applyAsInt(c)))).limit(n).toList();
    }
}
