// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.*;

/** Cell mesh of the same sampled values counted by Earthwork; empty cells stay empty. */
final class EarthworkMesh extends View {
    private static final class Face {
        final int a,b,c,d;
        final float z;
        final int color;
        float depth;
        Face(int a,int b,int c,int d,float z,int color){this.a=a;this.b=b;this.c=c;this.d=d;this.z=z;this.color=color;}
    }
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final ArrayList<Face> faces=new ArrayList<>();
    private final Earthwork.Result r;
    private final boolean rotate,dark;
    private final float zMax;
    private float angle=.57f,pitch=.55f,lastX,lastY,downX,downY;
    EarthworkMesh(Context c,Ui ui,Earthwork.Result result,boolean rotate){
        this(c,ui,result,rotate,ui.dark);
    }
    EarthworkMesh(Context c,Ui ui,Earthwork.Result result,boolean rotate,boolean dark){
        super(c);r=result;this.rotate=rotate;this.dark=dark;
        float max=0;for(float z:r.diff)if(Float.isFinite(z))max=Math.max(max,Math.abs(z));zMax=max;
        // Compress uniform full blocks; recursively split around the boundary and sign changes.
        // The outline and sign never borrow data from empty or oppositely signed cells.
        int stride=1;while(Math.ceil((double)r.nx/stride)*Math.ceil((double)r.ny/stride)>950)stride*=2;
        for(int j=0;j<r.ny;j+=stride)for(int i=0;i<r.nx;i+=stride)tile(i,j,Math.min(r.nx,i+stride),Math.min(r.ny,j+stride));
        setContentDescription(ui.t("3D preview of the calculated overlap","معاينة ثلاثية الأبعاد للتداخل المحسوب"));
    }
    private void tile(int a,int b,int c,int d){
        int sign=3,n=0;double sum=0;float min=Float.POSITIVE_INFINITY,max=Float.NEGATIVE_INFINITY;
        outer:for(int y=b;y<d;y++)for(int x=a;x<c;x++){
            float z=r.diff[y*r.nx+x];int s=Float.isFinite(z)?z>0?1:z<0?-1:0:2;
            if(sign!=3&&s!=sign){sign=4;break outer;}
            sign=s;if(s!=2){sum+=z;n++;min=Math.min(min,z);max=Math.max(max,z);}
        }
        if(sign==2||sign==3)return;
        int w=c-a,h=d-b;
        // Preview complexity is capped. When at the cap, omit unresolved blocks instead of painting the wrong sign or filling a gap.
        if(faces.size()>=16000)return;
        if(sign==4||(w*h>1&&zMax>0&&max-min>.12*zMax)){
            if(w>=h&&w>1){int m=(a+c)/2;tile(a,b,m,d);tile(m,b,c,d);}
            else if(h>1){int m=(b+d)/2;tile(a,b,c,m);tile(a,m,c,d);}
            return;
        }
        float z=(float)(sum/Math.max(1,n));float frac=zMax==0?0:Math.min(1,Math.abs(z)/zMax);
        int color=sign>0?blend(0xfff7dbc9,0xffc96935,.42f+frac*.56f):sign<0?blend(0xffdaeaf7,0xff367bb1,.40f+frac*.58f):0xffacbac8;
        faces.add(new Face(a,b,c,d,z,color));
    }
    private static int blend(int a,int b,float t){return Color.rgb((int)(Color.red(a)+(Color.red(b)-Color.red(a))*t),(int)(Color.green(a)+(Color.green(b)-Color.green(a))*t),(int)(Color.blue(a)+(Color.blue(b)-Color.blue(a))*t));}
    private float ca,sa,sp,cp,scale,cx,cy,w,h,amp;
    private float rx(float x,float y){return x*ca-y*sa;}
    private float ry(float x,float y){return x*sa+y*ca;}
    private void pt(float x,float y,float z,boolean first){float xx=cx+rx(x-w/2,y-h/2)*scale,yy=cy+(ry(x-w/2,y-h/2)*sp-z*amp*cp)*scale;if(first)path.moveTo(xx,yy);else path.lineTo(xx,yy);}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        canvas.drawColor(dark?0xff202c37:0xfff4f7fa);
        ca=(float)Math.cos(angle);sa=(float)Math.sin(angle);sp=(float)Math.sin(pitch);cp=(float)Math.cos(pitch);w=r.nx;h=r.ny;
        float wx=Math.abs(ca)*w+Math.abs(sa)*h,wy=Math.abs(sa)*w+Math.abs(ca)*h;
        amp=zMax==0?0:.21f*Math.max(w,h)/zMax;
        scale=Math.min(getWidth()*.88f/Math.max(1,wx),getHeight()*.79f/Math.max(1,wy*sp+.42f*Math.max(w,h)*cp));cx=getWidth()/2f;cy=getHeight()/2f;
        path.reset();pt(0,0,0,true);pt(w,0,0,false);pt(w,h,0,false);pt(0,h,0,false);path.close();
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor(dark?0xff627587:0xffc5d1dc);p.setPathEffect(new DashPathEffect(new float[]{5,5},0));canvas.drawPath(path,p);p.setPathEffect(null);
        for(Face f:faces)f.depth=ry((f.a+f.c-w)/2,(f.b+f.d-h)/2)*cp+f.z*amp*sp;
        faces.sort(Comparator.comparingDouble(x->x.depth));
        boolean lines=faces.size()<=1300;
        for(Face f:faces){path.reset();pt(f.a,f.b,f.z,true);pt(f.c,f.b,f.z,false);pt(f.c,f.d,f.z,false);pt(f.a,f.d,f.z,false);path.close();
            p.setStyle(Paint.Style.FILL);p.setColor(f.color);canvas.drawPath(path,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(lines?.85f:.5f);p.setColor(lines?0x87ffffff:f.color);canvas.drawPath(path,p);}
    }
    @Override public boolean onTouchEvent(android.view.MotionEvent event){
        if(!rotate)return super.onTouchEvent(event);
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:downX=lastX=event.getX();downY=lastY=event.getY();getParent().requestDisallowInterceptTouchEvent(true);return true;
            case MotionEvent.ACTION_MOVE:float x=event.getX(),y=event.getY();angle+=(x-lastX)*.01f;pitch=Math.max(.18f,Math.min(1.40f,pitch+(y-lastY)*.005f));lastX=x;lastY=y;invalidate();return true;
            case MotionEvent.ACTION_CANCEL:getParent().requestDisallowInterceptTouchEvent(false);return true;
            case MotionEvent.ACTION_UP:getParent().requestDisallowInterceptTouchEvent(false);if(Math.hypot(event.getX()-downX,event.getY()-downY)<8)performClick();return true;
            default:return true;
        }
    }
    @Override public boolean performClick(){return super.performClick();}
}
