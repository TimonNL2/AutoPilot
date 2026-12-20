package nl.timon.autopilot;

/** A box uses a chest and two shells. The last chest is for mixed overflow.
 * Compare material costs and a return trip to the nearest usable bench. */
final class DepotPlan {
    enum Part { BOX, BENCH, CHEST, SHELL, PLANK, LOG, NONE }
    record Stock(int boxes,int benches,int chests,int shells,int planks,int logs){
        int wood(){return planks+logs*4;}
    }
    record Choice(int boxes,boolean overflow,boolean localBench,int makeBoxes,int makeChests,int planksNeeded){
        boolean crafting(){return makeBoxes+makeChests>0;}
        int size(){return boxes+(overflow?1:0);}
    }
    static Choice plan(Stock s,int wanted,int spaces,int steps){
        for(int n=Math.min(Math.min(spaces,wanted),s.boxes+s.shells/2);n>=0;n--){
            int make=Math.max(0,n-s.boxes);
            for(int extra=spaces>n?1:0;extra>=0;extra--){
                int chests=Math.max(0,make+extra-s.chests);
                boolean work=make+chests>0;
                int bench=s.benches>0?0:4;
                // Four planks are worth about 24 blocks of travel. If wood is
                // tight, prefer an existing bench even if it is further away.
                boolean local=work && (steps<0 || 2*steps>(bench==0?6:24) && s.wood()>=8*chests+bench);
                int boards=8*chests+(local?bench:0);
                if(boards<=s.wood())return new Choice(n,extra==1,local,make,chests,boards);
            }
        }
        return new Choice(0,false,false,0,0,0);
    }
    static int estimate(java.util.Collection<Integer> groups,int limit){
        int n=0;
        for(int count:groups)n+=(count+1727)/1728;
        return Math.min(limit,Math.max(1,n));
    }
    static int need(Part kind,Stock s,int wanted,int steps){
        int make=Math.max(0,wanted-s.boxes);
        int chests=Math.max(0,make+1-s.chests);
        boolean bench=steps<0 && (chests>0 || make>0) && s.benches==0;
        int wood=Math.max(0,8*chests+(bench?4:0)-s.wood());
        return switch(kind){
            case BOX -> Math.max(0,make-s.shells/2);
            case BENCH -> bench && wood>0?1:0;
            case CHEST -> chests;
            case SHELL -> Math.max(0,2*make-s.shells);
            case PLANK -> wood;
            case LOG -> (wood+3)/4;
            default -> 0;
        };
    }
}
