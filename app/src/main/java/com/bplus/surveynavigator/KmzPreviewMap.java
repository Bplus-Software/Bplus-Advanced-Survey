// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.*;
import android.view.*;
import java.util.ArrayList;
import java.util.List;

/** Offline, north-up preview of the file only. It has no project/tile/location access. */
final class KmzPreviewMap extends View {
    private final Ui ui;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Path> paths=new ArrayList<>();
    private final List<Boolean> closed=new ArrayList<>();
    private final List<float[]> pins=new ArrayList<>();
    private final List<String> names=new ArrayList<>();
    private final RectF bounds=new RectF();
    private final ScaleGestureDetector pinch;
    private final GestureDetector drag;
    private float zoom=1,panX,panY;
    private double referenceLon,referenceLat,longitudeScale;
    private boolean hasBounds;

    KmzPreviewMap(MainActivity a,KmzViewLibrary.Scene scene) {
        super(a);ui=a.ui;
        double sx=0,sy=0,lat=0;int n=0;
        for(Importer.Pt p:scene.points){sx+=Math.cos(Math.toRadians(p.e));sy+=Math.sin(Math.toRadians(p.e));lat+=p.n;n++;}
        for(Importer.Line l:scene.lines)for(double[] p:l.pts){sx+=Math.cos(Math.toRadians(p[0]));sy+=Math.sin(Math.toRadians(p[0]));lat+=p[1];n++;}
        referenceLon=Math.toDegrees(Math.atan2(sy,sx));referenceLat=lat/Math.max(1,n);
        longitudeScale=Math.max(.025,Math.cos(Math.toRadians(referenceLat)));
        for(Importer.Pt p:scene.points){pins.add(project(p.e,p.n));names.add(p.name);}
        for(Importer.Line l:scene.lines){
            Path path=new Path();boolean start=true;
            for(double[] p:l.pts){float[] q=project(p[0],p[1]);if(start){path.moveTo(q[0],q[1]);start=false;}else path.lineTo(q[0],q[1]);}
            if(l.closed)path.close();paths.add(path);closed.add(l.closed);
        }
        setContentDescription(ui.t("Offline map preview of this file", "معاينة خريطة الملف بدون اتصال"));
        pinch=new ScaleGestureDetector(a,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){zoomBy(d.getScaleFactor(),d.getFocusX(),d.getFocusY());return true;}
        });
        drag=new GestureDetector(a,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy){
                if(!pinch.isInProgress()&&b.getPointerCount()==1){panX-=dx;panY-=dy;invalidate();}return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e){zoomBy(1.6f,e.getX(),e.getY());return true;}
        });
    }
    private float[] project(double lon,double lat) {
        double delta=lon-referenceLon;
        if(delta>180)delta-=360;if(delta< -180)delta+=360;
        float x=(float)(delta*longitudeScale),y=(float)(referenceLat-lat);
        if(!hasBounds){bounds.set(x,y,x,y);hasBounds=true;}
        else bounds.set(Math.min(x,bounds.left),Math.min(y,bounds.top),Math.max(x,bounds.right),Math.max(y,bounds.bottom));
        return new float[]{x,y};
    }
    @Override public boolean onTouchEvent(MotionEvent e){pinch.onTouchEvent(e);drag.onTouchEvent(e);return true;}
    void changeZoom(float factor){zoomBy(factor,getWidth()/2f,getHeight()/2f);}
    void reset(){zoom=1;panX=0;panY=0;invalidate();}
    private void zoomBy(float f,float x,float y){
        float next=Math.max(.5f,Math.min(64,zoom*f)),ratio=next/zoom;
        float cx=getWidth()/2f,cy=getHeight()/2f;panX+=((cx+panX)-x)*(ratio-1);panY+=((cy+panY)-y)*(ratio-1);
        zoom=next;invalidate();
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);int w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
        canvas.drawColor(ui.chip);paint.setColor(ui.line);paint.setStrokeWidth(ui.dp(1));paint.setStyle(Paint.Style.STROKE);
        int grid=ui.dp(34);for(int x=0;x<w;x+=grid)canvas.drawLine(x,0,x,h,paint);for(int y=0;y<h;y+=grid)canvas.drawLine(0,y,w,y,paint);
        float scale=Math.min(w*.70f/Math.max(.00001f,bounds.width()),h*.70f/Math.max(.00001f,bounds.height()))*zoom;
        float x0=w/2f+panX-bounds.centerX()*scale,y0=h/2f+panY-bounds.centerY()*scale;
        canvas.save();canvas.translate(x0,y0);canvas.scale(scale,scale);paint.setStrokeJoin(Paint.Join.ROUND);
        for(int i=0;i<paths.size();i++){
            if(closed.get(i)){paint.setColor(ui.primary);paint.setAlpha(36);paint.setStyle(Paint.Style.FILL);canvas.drawPath(paths.get(i),paint);}
            paint.setColor(ui.primary);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(ui.dp(2)/scale);canvas.drawPath(paths.get(i),paint);
        }
        canvas.restore();paint.setStyle(Paint.Style.FILL);paint.setTextSize(ui.dp(12));
        for(int i=0;i<pins.size();i++){
            float[] p=pins.get(i);float x=x0+p[0]*scale,y=y0+p[1]*scale;if(x<0||x>w||y<0||y>h)continue;
            paint.setColor(ui.card);canvas.drawCircle(x,y,ui.dp(5),paint);paint.setColor(ui.primary);canvas.drawCircle(x,y,ui.dp(3),paint);
            if(pins.size()<=50&&!names.get(i).isEmpty()){
                float tx=x+ui.dp(8),ty=y-ui.dp(6);String name=names.get(i);
                paint.setColor(ui.card);
                canvas.drawRoundRect(tx-ui.dp(3),ty-ui.dp(13),tx+paint.measureText(name)+ui.dp(3),ty+ui.dp(3),ui.dp(4),ui.dp(4),paint);
                paint.setColor(ui.text);canvas.drawText(name,tx,ty,paint);
            }
        }
    }
}
