package nl.timon.autopilot;

import com.google.gson.Gson;
import java.nio.file.*;
import java.util.*;

/** Paths the player travels by hand, remembered as a small graph per
 *  dimension. Points lie a few blocks apart; a new point within SNAP blocks
 *  of a known one joins it, so routes flown more often merge into one.
 *  Pure integer math, so it can be tested without the game. */
final class Routes {
    static final int STEP=3, SNAP=2, JOIN=128, MAX=150_000;
    private static final Gson JSON=new Gson();
    // manual: recorded on purpose. Older files were learned automatically
    // and could contain dead ends, so those are not loaded.
    private record Store(Map<String,Graph> dims,boolean manual) {}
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
    /** Bumped on every change, so the dashboard only reloads the map when needed. */
    int version;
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
        last=n;lastPos=new int[]{x,y,z};dirty=true;version++;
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
        // Judge every separate route on its own: join it at its point nearest
        // to the start, leave it at its point nearest to the goal. Take the
        // one with the shortest way outside a recorded route.
        double leave=Math.max(96,straight/2),bestAway=Double.MAX_VALUE;
        int a=-1,b=-1;
        var seen=new boolean[g.nodes.size()];
        for(int i=0;i<seen.length;i++){
            if(seen[i])continue;
            int from=i,to=i;double df=Double.MAX_VALUE,dt=Double.MAX_VALUE;
            var next=new ArrayDeque<Integer>();next.add(i);seen[i]=true;
            while(!next.isEmpty()){
                int n=next.poll();var p=g.nodes.get(n);
                double s=Math.sqrt(d2(p,start[0],start[1],start[2])),t=Math.sqrt(d2(p,goal[0],goal[1],goal[2]));
                if(s<df){df=s;from=n;}
                if(t<dt){dt=t;to=n;}
                for(int m:g.links.getOrDefault(n,Set.of()))if(!seen[m]){seen[m]=true;next.add(m);}
            }
            if(from==to || df>JOIN || df>=straight || dt>leave || dt>straight-16)continue;
            if(df+dt<bestAway){bestAway=df+dt;a=from;b=to;}
        }
        if(a<0)return null;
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
        if(!cost.containsKey(b) || cost.get(b)>straight*4+64)return null;
        var out=new ArrayList<int[]>();
        for(Integer n=b;n!=null;n=prev.get(n))out.add(g.nodes.get(n));
        Collections.reverse(out);
        return out;
    }
    private static double dist(Graph g,int a,int b){var p=g.nodes.get(a);return Math.sqrt(d2(p,g.nodes.get(b)[0],g.nodes.get(b)[1],g.nodes.get(b)[2]));}

    boolean has(String d){var g=dims.get(d);return g!=null && !g.nodes.isEmpty();}
    /** Furthest of the next points that can be flown to in one line while
     *  every point in between stays within tol blocks of that line. */
    static int reach(double x,double y,double z,List<int[]> next,double tol){
        int best=0;
        for(int i=1;i<next.size();i++){
            var e=next.get(i);double ex=e[0]-x,ey=e[1]-y,ez=e[2]-z,l=ex*ex+ey*ey+ez*ez;
            for(int k=0;k<i;k++){
                var p=next.get(k);double px=p[0]-x,py=p[1]-y,pz=p[2]-z;
                double t=l<1e-9?0:Math.max(0,Math.min(1,(px*ex+py*ey+pz*ez)/l));
                double a=px-t*ex,b=py-t*ey,c=pz-t*ez;
                if(a*a+b*b+c*c>tol*tol)return best;
            }
            best=i;
        }
        return best;
    }
    int points(){int n=0;for(var g:dims.values())n+=g.nodes.size();return n;}
    void clear(){dims.clear();pause();dirty=true;version++;save();}

    /** All routes as flat arrays per dimension: n=[x,y,z,...], e=[a,b,...]. */
    Map<String,Map<String,int[]>> export(){
        var out=new HashMap<String,Map<String,int[]>>();
        dims.forEach((d,g)->{
            var n=new int[g.nodes.size()*3];
            for(int i=0;i<g.nodes.size();i++){var p=g.nodes.get(i);n[i*3]=p[0];n[i*3+1]=p[1];n[i*3+2]=p[2];}
            var e=new int[g.edges.size()*2];
            for(int i=0;i<g.edges.size();i++){e[i*2]=g.edges.get(i)[0];e[i*2+1]=g.edges.get(i)[1];}
            out.put(d,Map.of("n",n,"e",e));
        });
        return out;
    }
    /** Remove every point inside the x/z rectangle. */
    int erase(String d,int x1,int z1,int x2,int z2){
        var g=dims.get(d);if(g==null)return 0;
        var dead=new HashSet<Integer>();
        for(int i=0;i<g.nodes.size();i++){var p=g.nodes.get(i);
            if(p[0]>=Math.min(x1,x2) && p[0]<=Math.max(x1,x2) && p[2]>=Math.min(z1,z2) && p[2]<=Math.max(z1,z2))dead.add(i);}
        return remove(d,g,dead);
    }
    /** Remove the whole connected route nearest to x/z (within 16 blocks). */
    int eraseRoute(String d,int x,int z){
        var g=dims.get(d);if(g==null)return 0;
        int best=-1;long bd=16L*16+1;
        for(int i=0;i<g.nodes.size();i++){var p=g.nodes.get(i);long a=p[0]-x,c=p[2]-z;if(a*a+c*c<bd){bd=a*a+c*c;best=i;}}
        if(best<0)return 0;
        var dead=new HashSet<Integer>();var next=new ArrayDeque<Integer>();next.add(best);dead.add(best);
        while(!next.isEmpty())for(int m:g.links.getOrDefault(next.poll(),Set.of()))if(dead.add(m))next.add(m);
        return remove(d,g,dead);
    }
    private int remove(String d,Graph g,Set<Integer> dead){
        if(dead.isEmpty())return 0;
        var map=new int[g.nodes.size()];var keep=new Graph();
        for(int i=0;i<g.nodes.size();i++){if(dead.contains(i)){map[i]=-1;continue;}map[i]=keep.nodes.size();keep.nodes.add(g.nodes.get(i));}
        for(var e:g.edges)if(map[e[0]]>=0 && map[e[1]]>=0)keep.edges.add(new int[]{map[e[0]],map[e[1]]});
        keep.build();
        if(keep.nodes.isEmpty())dims.remove(d);else dims.put(d,keep);
        pause();dirty=true;version++;save();
        return dead.size();
    }

    void open(Path profile){
        save();dims.clear();pause();dirty=false;
        file=profile==null?null:profile.resolveSibling(profile.getFileName().toString().replace(".json","-routes.json"));
        if(file==null || !Files.isRegularFile(file))return;
        try{
            var s=JSON.fromJson(Files.readString(file),Store.class);
            if(s!=null && s.manual() && s.dims()!=null)s.dims().forEach((d,g)->{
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
            Files.writeString(tmp,JSON.toJson(new Store(dims,true)));
            Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);
            dirty=false;
        }catch(Exception ex){AutoPilot.LOG.warn("Routes niet opgeslagen",ex);}
    }
}
