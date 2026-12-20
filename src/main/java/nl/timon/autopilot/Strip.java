package nl.timon.autopilot;

import java.util.*;
import java.util.function.ToIntFunction;

/** Serpentine order from the nearest corner. No per-block path cache. */
record Strip(int x,int z,int width,int depth,boolean fromEast,boolean fromSouth) {
    static Strip near(int x,int z,int width,int depth,int startX,int startZ){
        return new Strip(x,z,width,depth,2L*(startX-x)>width-1,2L*(startZ-z)>depth-1);
    }
    int index(int px,int pz){
        int a=px-x,b=pz-z;
        if(fromEast)a=width-1-a;
        if(fromSouth)b=depth-1-b;
        int n=Math.max(width,depth),row=width>=depth?b:a,col=width>=depth?a:b;
        return row*n+((row&1)==0?col:n-1-col);
    }
    /** The first n cells in strip order. */
    <T> List<T> front(Collection<T> cells,ToIntFunction<T> xOf,ToIntFunction<T> zOf,int n){
        return cells.stream().sorted(Comparator.comparingInt((T c)->index(xOf.applyAsInt(c),zOf.applyAsInt(c)))).limit(n).toList();
    }
}
