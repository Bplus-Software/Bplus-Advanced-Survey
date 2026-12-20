// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.*;
import android.view.*;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.*;
import org.osmdroid.views.overlay.*;
import java.util.*;

/** The normal Survey basemap in an isolated viewport, with file geometry only. */
final class KmzPreviewMap extends MapView {
    interface Selection { void changed(String pointName); }
    private final Ui ui;
    private final FileGeometry geometry;
    private final ArrayList<GeoPoint> fit=new ArrayList<>();
    private final String sourceStyle;
    private boolean detached;

    KmzPreviewMap(MainActivity a,KmzViewLibrary.Scene scene,Selection selection){
        super(a,a.approxProvider(MainActivity.surveyBaseTileSource(a.store.mapStyle()),!"nomap".equals(a.store.mapStyle())));
        ui=a.ui;sourceStyle=a.store.mapStyle();
        setTag("kmz-survey-map");setMultiTouchControls(true);
        getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        setTilesScaleFactor(Math.max(1f,getResources().getDisplayMetrics().density/2f));setMaxZoomLevel(22.0);
        setBackgroundColor(ui.dark?0xff23272d:0xfff7f8f9);
        if("nomap".equals(sourceStyle))getOverlayManager().getTilesOverlay().setEnabled(false);
        else if("hybrid".equals(sourceStyle)){
            TilesOverlay layer=new TilesOverlay(a.approxProvider(MainActivity.surveyLabelTileSource()),a);
            layer.setLoadingBackgroundColor(Color.TRANSPARENT);layer.setLoadingLineColor(Color.TRANSPARENT);getOverlays().add(layer);
        }
        geometry=new FileGeometry(scene,selection);getOverlays().add(geometry);
        setContentDescription(ui.t("Survey map with view-only geometry","خريطة Survey مع عناصر العرض فقط"));
        if(!fit.isEmpty()){getController().setZoom(5.0);getController().setCenter(fit.get(0));}
        addOnFirstLayoutListener((view,l,t,r,b)->reset());
    }
    String sourceLabel(){
        switch(sourceStyle){
            case "nomap":return ui.t("No map selected","لم تُختر خريطة أساس");
            case "sat":return ui.t("Satellite · Esri","قمر صناعي · Esri");
            case "hybrid":return ui.t("Hybrid · Esri","هجينة · Esri");
            default:return ui.t("Streets · © OpenStreetMap contributors","الشوارع · © مساهمو OpenStreetMap");
        }
    }
    void changeZoom(float factor){getController().setZoom(Math.max(2.0,Math.min(22.0,getZoomLevelDouble()+Math.log(factor)/Math.log(2))));}
    void reset(){
        if(detached||fit.isEmpty()||getWidth()<=0||getHeight()<=0)return;
        BoundingBox box=BoundingBox.fromGeoPoints(fit);
        if(box.getLatNorth()-box.getLatSouth()<.00000001&&Math.abs(box.getLonEast()-box.getLonWest())<.00000001){
            getController().setZoom(18.0);getController().setCenter(fit.get(0));
        }else zoomToBoundingBox(box,false,ui.dp(24),20.0,null);
        invalidate();
    }
    @Override public void onDetach(){if(!detached){detached=true;super.onDetach();}}
    private GeoPoint vertex(double x,double y){
        GeoPoint p=new GeoPoint(Math.max(-85.05112878,Math.min(85.05112878,y)),x);fit.add(p);return p;
    }
    private final class FileGeometry extends Overlay {
        private final ArrayList<GeoPoint> points=new ArrayList<>();
        private final ArrayList<String> names=new ArrayList<>();
        private final ArrayList<List<GeoPoint>> lines=new ArrayList<>();
        private final ArrayList<Boolean> closed=new ArrayList<>();
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Point px=new Point();
        private final Path path=new Path();
        private final Selection selection;
        private int selected=-1;
        FileGeometry(KmzViewLibrary.Scene scene,Selection selection){
            this.selection=selection;
            for(Importer.Pt p:scene.points){points.add(vertex(p.e,p.n));names.add(p.name);}
            for(Importer.Line line:scene.lines){
                ArrayList<GeoPoint> coords=new ArrayList<>();for(double[] p:line.pts)coords.add(vertex(p[0],p[1]));
                lines.add(coords);closed.add(line.closed);
            }
        }
        @Override public void draw(Canvas canvas,Projection projection){
            paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStyle(Paint.Style.STROKE);
            for(int i=0;i<lines.size();i++){
                List<GeoPoint> line=lines.get(i);path.rewind();boolean first=true;
                for(GeoPoint p:line){projection.toPixels(p,px);if(first){path.moveTo(px.x,px.y);first=false;}else path.lineTo(px.x,px.y);}
                if(closed.get(i))path.close();
                // Outline-only: an inner ring must never be filled as a solid parcel.
                paint.setColor(0xB5233852);paint.setStrokeWidth(ui.dp(4));canvas.drawPath(path,paint);
                paint.setColor(0xFF84CCFF);paint.setStrokeWidth(ui.dp(2));canvas.drawPath(path,paint);
            }
            paint.setStyle(Paint.Style.FILL);
            for(int i=0;i<points.size();i++){
                projection.toPixels(points.get(i),px);
                paint.setColor(i==selected?Color.WHITE:0xFF142B40);canvas.drawCircle(px.x,px.y,ui.dp(i==selected?7:5),paint);
                paint.setColor(0xFF6CB9FA);canvas.drawCircle(px.x,px.y,ui.dp(3),paint);
            }
        }
        @Override public boolean onSingleTapConfirmed(MotionEvent event,MapView map){
            int closest=-1;double max=ui.dp(22),best=max*max;Projection projection=map.getProjection();
            for(int i=0;i<points.size();i++){
                projection.toPixels(points.get(i),px);double dx=px.x-event.getX(),dy=px.y-event.getY(),d=dx*dx+dy*dy;
                if(d<=best){closest=i;best=d;}
            }
            selected=closest;if(selection!=null)selection.changed(selected<0?null:names.get(selected));map.invalidate();
            return closest>=0;
        }
    }
}
