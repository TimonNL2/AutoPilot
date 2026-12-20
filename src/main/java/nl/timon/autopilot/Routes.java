package nl.timon.autopilot;

import com.google.gson.Gson;
import java.nio.file.*;
import java.util.*;

/** Paths the player travels by hand, remembered as a small graph per
 *  dimension. Points lie a few blocks apart; a new point within SNAP blocks
 *  of a known one joins it, so routes flown more often merge into one.
 *  Pure integer math, so it can be tested without the game. */
final class Routes {
    static final int STEP=4, SNAP=3, MAX=150_000;
    private static final Gson JSON=new Gson();
    private record Store(Map<String,Graph> dims) {}
    static final class Graph {
        final List<int[]> nodes=new ArrayList<>();
        final List<int[]> edges=new ArrayList<>();
        transient Map<Long,List<Integer>> grid;
        transient Map<Integer,Set<Integer>> links;
        void build(){
            grid=new HashMap<>();links=new HashMap<>();
            for(int i=0;i<nodes.size();i++)cell(nodes.get(i)).add(i);
            for(var e:edges)link(e[0],e[1],false);
        }
        private List<Integer> cell(int[] p){return grid.computeIfAbsent(key(p[0]>>3,p[1]>>3,p[2]>>3),k->new ArrayList<>());}
        private static long key(int x,int y,int z){return ((long)x&0x3FFFFF)<<42 | ((long)y&0xFFFFF)<<22 | ((long)z&0x3FFFFF);}
        void link(int a,int b,boolean store){
            if(a==b)return;
            if(links.computeIfAbsent(a,k->new HashSet<>()).add(b) && store)edges.add(new int[]{a,b});
            links.computeIfAbsent(b,k->new HashSet<>()).add(a);
        }
        /** Closest node within r blocks, or -1. */
        int near(int x,int y,int z,int r){
            int best=-1;long bd=(long)r*r+1;
            for(int gx=(x-r)>>3;gx<=(x+r)>>3;gx++)for(int gy=(y-r)>>3;gy<=(y+r)>>3;gy++)for(int gz=(z-r)>>3;gz<=(z+r)>>3;gz++){
                var list=grid.get(key(gx,gy,gz));if(list==null)continue;
                for(int i:list){var p=nodes.get(i);long d=d2(p,x,y,z);if(d<bd){bd=d;best=i;}}
            }
            return best;
        }
        int add(int x,int y,int z){
            int i=nodes.size();var p=new int[]{x,y,z};nodes.add(p);cell(p).add(i);return i;
        }
    }
    private final Map<String,Graph> dims=new HashMap<>();
    private Path file;
    private boolean dirty;
    private String dim;
    private int last=-1;
    private int[] lastPos;

    static long d2(int[] p,int x,int y,int z){long a=p[0]-x,b=p[1]-y,c=p[2]-z;return a*a+b*b+c*c;}
    private Graph graph(String d){return dims.computeIfAbsent(d,k->{var g=new Graph();g.build();return g;});}

    /** Feed the player's feet every tick while the player moves by hand. */
    void record(String d,int x,int y,int z){
        if(!d.equals(dim) || lastPos!=null && d2(lastPos,x,y,z)>32*32){dim=d;last=-1;lastPos=null;}
        if(lastPos!=null && d2(lastPos,x,y,z)<STEP*STEP)return;
        var g=graph(d);
        if(g.nodes.size()>=MAX)return;
        int n=g.near(x,y,z,SNAP);
        if(n<0)n=g.add(x,y,z);
        if(last>=0 && last!=n)g.link(last,n,true);
        last=n;lastPos=new int[]{x,y,z};dirty=true;
    }
    /** The bot or a teleport moved the player: do not join that to a route. */
    void pause(){last=-1;lastPos=null;}

    /** A known route from near start to near the goal, as points, or null
     *  when no remembered route helps. */
    List<int[]> find(String d,int[] start,int[] goal){
        var g=dims.get(d);
        if(g==null || g.nodes.isEmpty())return null;
        double straight=Math.sqrt(d2(start,goal[0],goal[1],goal[2]));
        if(straight<48)return null;
        int a=g.near(start[0],start[1],start[2],24);
        int b=g.near(goal[0],goal[1],goal[2],(int)Math.min(64,straight/3));
        if(a<0 || b<0 || a==b)return null;
        // A* over the remembered graph.
        var cost=new HashMap<Integer,Double>();var prev=new HashMap<Integer,Integer>();
        var open=new PriorityQueue<double[]>(Comparator.comparingDouble(e->e[1]));
        cost.put(a,0.0);open.add(new double[]{a,dist(g,a,b)});
        int budget=200_000;
        while(!open.isEmpty() && budget-->0){
            var e=open.poll();int n=(int)e[0];
            if(n==b)break;
            double c=cost.get(n);
            if(e[1]-dist(g,n,b)>c+1e-6)continue;
            for(int m:g.links.getOrDefault(n,Set.of())){
                double nc=c+dist(g,n,m);
                if(nc<cost.getOrDefault(m,Double.MAX_VALUE)){cost.put(m,nc);prev.put(m,n);open.add(new double[]{m,nc+dist(g,m,b)});}
            }
        }
        if(!cost.containsKey(b) || cost.get(b)>straight*3)return null;
        var out=new ArrayList<int[]>();
        for(Integer n=b;n!=null;n=prev.get(n))out.add(g.nodes.get(n));
        Collections.reverse(out);
        return out;
    }
    private static double dist(Graph g,int a,int b){var p=g.nodes.get(a);return Math.sqrt(d2(p,g.nodes.get(b)[0],g.nodes.get(b)[1],g.nodes.get(b)[2]));}

    int points(){int n=0;for(var g:dims.values())n+=g.nodes.size();return n;}
    void clear(){dims.clear();pause();dirty=true;save();}

    void open(Path profile){
        save();dims.clear();pause();dirty=false;
        file=profile==null?null:profile.resolveSibling(profile.getFileName().toString().replace(".json","-routes.json"));
        if(file==null || !Files.isRegularFile(file))return;
        try{
            var s=JSON.fromJson(Files.readString(file),Store.class);
            if(s!=null && s.dims()!=null)s.dims().forEach((d,g)->{
                if(d==null || g==null || g.nodes.size()>MAX)return;
                for(var p:g.nodes)if(p==null || p.length!=3)return;
                for(var e:g.edges)if(e==null || e.length!=2 || e[0]<0 || e[1]<0 || e[0]>=g.nodes.size() || e[1]>=g.nodes.size())return;
                g.build();dims.put(d,g);
            });
        }catch(Exception e){AutoPilot.LOG.warn("Routes niet ingelezen",e);}
    }
    void save(){
        if(!dirty || file==null)return;
        try{
            Files.createDirectories(file.getParent());
            Path tmp=file.resolveSibling(file.getFileName()+".tmp");
            Files.writeString(tmp,JSON.toJson(new Store(dims)));
            Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);
            dirty=false;
        }catch(Exception ex){AutoPilot.LOG.warn("Routes niet opgeslagen",ex);}
    }
}
