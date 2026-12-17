// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.*;

/** Local-metre TIN and cell-centre volumes. No Android, network, project or persistence dependencies. */
final class Earthwork {
    static final int MAX_POINTS=8000, MAX_CELLS=600000;
    static final double DEFAULT_CELL=1;
    static final class Point {
        final double x,y,z;
        Point(double x,double y,double z){this.x=x;this.y=y;this.z=z;}
    }
    static final class Problem extends IllegalArgumentException {
        final String code;
        Problem(String code){super(code);this.code=code;}
    }
    static final class Result {
        final int nx,ny;
        final double cell;
        final float[] diff; // NaN marks unsupported samples. Used for the preview only, never for totals.
        int used,cutCells,fillCells;
        double cut,fill;
        Result(int nx,int ny,double cell){this.nx=nx;this.ny=ny;this.cell=cell;diff=new float[nx*ny];Arrays.fill(diff,Float.NaN);}
        double area(){return used*cell*cell;}
        double cutArea(){return cutCells*cell*cell;}
        double fillArea(){return fillCells*cell*cell;}
    }
    private static final class Triangle {
        final int[] id;
        final Point a,b,c;
        final double cx,cy,r,den;
        Triangle(int i,int j,int k,List<Point> p) {
            id=new int[]{i,j,k}; a=p.get(i);b=p.get(j);c=p.get(k);
            double bx=b.x-a.x,by=b.y-a.y,dx=c.x-a.x,dy=c.y-a.y;
            den=bx*dy-by*dx;
            double u=bx*bx+by*by,v=dx*dx+dy*dy;
            cx=a.x+(u*dy-v*by)/(2*den);cy=a.y+(bx*v-dx*u)/(2*den);
            r=Math.hypot(cx-a.x,cy-a.y);
        }
        double height(double x,double y) {
            double ex=x-a.x,ey=y-a.y;
            double u=(ex*(c.y-a.y)-ey*(c.x-a.x))/den;
            double v=((b.x-a.x)*ey-(b.y-a.y)*ex)/den;
            if (u< -1e-9 || v< -1e-9 || u+v>1+1e-9) return Double.NaN;
            return a.z+u*(b.z-a.z)+v*(c.z-a.z);
        }
        boolean valid(){return den!=0 && Double.isFinite(r);}
    }
    private static final Comparator<Point> ORDER=Comparator.comparingDouble((Point p)->p.x).thenComparingDouble(p->p.y);
    private static List<Point> prep(List<Point> input,double ox,double oy){
        List<Point> q=new ArrayList<>(input.size());
        for(Point p:input){
            if(!Double.isFinite(p.x)||!Double.isFinite(p.y)||!Double.isFinite(p.z))continue;
            q.add(new Point(p.x-ox+0.0,p.y-oy+0.0,p.z));
        }
        q.sort(ORDER);
        List<Point> out=new ArrayList<>();
        for(Point p:q){
            if(!out.isEmpty()){
                Point prev=out.get(out.size()-1);
                if(p.x==prev.x && p.y==prev.y){if(p.z!=prev.z)throw new Problem("duplicate");continue;}
            }
            out.add(p);
        }
        if(out.size()>MAX_POINTS)throw new Problem("limit");
        if(out.size()<3)throw new Problem("points");
        return out;
    }
    private static void edge(Map<Long,Integer> boundary,int a,int b){
        long key=((long)Math.min(a,b)<<32)|(Math.max(a,b)&0xffffffffL);
        boundary.merge(key,1,Integer::sum);
    }
    private static void checkCancel(){if(Thread.currentThread().isInterrupted())throw new Problem("cancelled");}
    private static final class Tin {
        final double minX,minY,maxX,maxY,bw;
        final int nx,ny;
        final ArrayList<Triangle>[] bins;
        @SuppressWarnings("unchecked") Tin(List<Point> p){
            int size=p.size();
            minX=p.get(0).x; maxX=p.get(size-1).x;
            double lo=Double.POSITIVE_INFINITY,hi=Double.NEGATIVE_INFINITY;
            for(Point a:p){lo=Math.min(lo,a.y);hi=Math.max(hi,a.y);}
            minY=lo;maxY=hi;
            double span=Math.max(maxX-minX,maxY-minY);
            if(!(span>0)||!Double.isFinite(span))throw new Problem("points");
            double spanX=maxX-minX,spanY=maxY-minY;
            double mx=minX+spanX*.5,my=minY+spanY*.5,s=span*128;
            if(!Double.isFinite(s))throw new Problem("points");
            p.add(new Point(mx-s,my-s,0));p.add(new Point(mx+s,my-s,0));p.add(new Point(mx,my+s,0));
            List<Triangle> open=new ArrayList<>(), done=new ArrayList<>();
            open.add(new Triangle(size,size+1,size+2,p));
            for(int i=0;i<size;i++){
                if((i&31)==0)checkCancel();
                Point point=p.get(i); Map<Long,Integer> edges=new TreeMap<>();
                for(int j=open.size()-1;j>=0;j--){
                    Triangle t=open.get(j);
                    double x=point.x-t.cx, y=point.y-t.cy;
                    double tol=Math.max(Math.ulp(t.r)*16,t.r*1e-12);
                    if(x>t.r+tol){done.add(t);}
                    else if(x*x+y*y<=(t.r+tol)*(t.r+tol)){
                        edge(edges,t.id[0],t.id[1]);edge(edges,t.id[1],t.id[2]);edge(edges,t.id[2],t.id[0]);
                    } else continue;
                    int last=open.size()-1;open.set(j,open.get(last));open.remove(last);
                }
                for(Map.Entry<Long,Integer> e:edges.entrySet()) if(e.getValue()==1){
                    int a=(int)(e.getKey()>>>32),b=(int)(long)e.getKey();
                    Triangle t=new Triangle(a,b,i,p);if(t.valid())open.add(t);
                }
            }
            done.addAll(open); done.removeIf(t->t.id[0]>=size||t.id[1]>=size||t.id[2]>=size);
            if(done.isEmpty())throw new Problem("points");
            bw=Math.max(span/96,Math.sqrt(spanX*spanY/Math.max(1,done.size()/4.0)));
            nx=(int)(spanX/bw)+1;ny=(int)(spanY/bw)+1;
            bins=(ArrayList<Triangle>[])new ArrayList<?>[nx*ny];
            for(Triangle t:done){
                int x0=ix(Math.min(t.a.x,Math.min(t.b.x,t.c.x))),x1=ix(Math.max(t.a.x,Math.max(t.b.x,t.c.x)));
                int y0=iy(Math.min(t.a.y,Math.min(t.b.y,t.c.y))),y1=iy(Math.max(t.a.y,Math.max(t.b.y,t.c.y)));
                for(int j=y0;j<=y1;j++)for(int i=x0;i<=x1;i++){
                    int b=j*nx+i;if(bins[b]==null)bins[b]=new ArrayList<>();bins[b].add(t);
                }
            }
        }
        int ix(double x){return (int)Math.floor((x-minX)/bw);}
        int iy(double y){return (int)Math.floor((y-minY)/bw);}
        double height(double x,double y){
            if(x<minX||x>maxX||y<minY||y>maxY)return Double.NaN;
            int i=ix(x),j=iy(y);if(i<0||i>=nx||j<0||j>=ny)return Double.NaN;
            ArrayList<Triangle> found=bins[j*nx+i];if(found==null)return Double.NaN;
            for(Triangle t:found){double z=t.height(x,y);if(Double.isFinite(z))return z;}
            return Double.NaN;
        }
    }
    static Result compute(List<Point> base,List<Point> comp,double cell){
        return compute(base,null,comp,null,cell);
    }
    /** A typed level uses only the other TIN's footprint; two levels alone have no area. */
    static Result compute(List<Point> base,Double baseLevel,List<Point> comp,Double compLevel,double cell){
        if(!(cell>0)||!Double.isFinite(cell))throw new Problem("cell");
        if(baseLevel!=null&&compLevel!=null)throw new Problem("footprint");
        if((baseLevel!=null&&!Double.isFinite(baseLevel))||(compLevel!=null&&!Double.isFinite(compLevel)))throw new Problem("level");
        double ox=Double.POSITIVE_INFINITY,oy=Double.POSITIVE_INFINITY;
        for(List<Point> set:Arrays.asList(baseLevel==null?base:Collections.<Point>emptyList(),compLevel==null?comp:Collections.<Point>emptyList()))
            for(Point p:set)if(Double.isFinite(p.x)&&Double.isFinite(p.y)&&Double.isFinite(p.z)){ox=Math.min(ox,p.x);oy=Math.min(oy,p.y);}
        Tin a=baseLevel==null?new Tin(prep(base,ox,oy)):null, b=compLevel==null?new Tin(prep(comp,ox,oy)):null;
        Tin f=a==null?b:a;
        double x=a!=null&&b!=null?Math.max(a.minX,b.minX):f.minX, y=a!=null&&b!=null?Math.max(a.minY,b.minY):f.minY;
        double w=(a!=null&&b!=null?Math.min(a.maxX,b.maxX):f.maxX)-x,h=(a!=null&&b!=null?Math.min(a.maxY,b.maxY):f.maxY)-y;
        if(!(w>0 && h>0))throw new Problem("overlap");
        while(Math.max(1,Math.ceil(w/cell))*Math.max(1,Math.ceil(h/cell))>MAX_CELLS){
            cell*=1.5;if(!Double.isFinite(cell)||cell*cell==Double.POSITIVE_INFINITY)throw new Problem("cell");
        }
        int nx=Math.max(1,(int)Math.ceil(w/cell-1e-9)),ny=Math.max(1,(int)Math.ceil(h/cell-1e-9));
        Result r=new Result(nx,ny,cell);double area=cell*cell;
        if(!(area>0)||!Double.isFinite(area))throw new Problem("cell");
        for(int j=0;j<ny;j++){
            checkCancel();double sy=y+(j+.5)*cell;
            for(int i=0;i<nx;i++){
                double sx=x+(i+.5)*cell;
                double p=a==null?baseLevel:a.height(sx,sy),q=b==null?compLevel:b.height(sx,sy);
                if(!Double.isFinite(p)||!Double.isFinite(q))continue;
                double d=p-q;
                if(Math.abs(d)<=1e-10)d=0;
                if(!Double.isFinite(d)||Math.abs(d)>Float.MAX_VALUE)throw new Problem("data");
                r.diff[j*nx+i]=(float)d;r.used++;
                if(d>0){r.cut+=d*area;r.cutCells++;}else if(d<0){r.fill-=d*area;r.fillCells++;}
            }
        }
        if(!Double.isFinite(r.cut)||!Double.isFinite(r.fill))throw new Problem("data");
        if(r.used==0)throw new Problem("coverage");
        return r;
    }
}
