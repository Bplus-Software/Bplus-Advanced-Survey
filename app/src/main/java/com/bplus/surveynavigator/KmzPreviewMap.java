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
    interface Selection { void changed(KmzFeature feature,int tapY); }
    private final Ui ui;
    private final FileGeometry geometry;
    private final ArrayList<GeoPoint> fit=new ArrayList<>();
    private final String sourceStyle;
    private boolean detached;
    private FitCameraIcon fitIcon;
    private GeoPoint gps;
    private Runnable onPanOrPinch = () -> {};
    private float firstX, firstY;
    private boolean touchInProgress;
    private List<Rect> labelObstacles=Collections.emptyList();
    private ElementLabelChoices labelChoices;
    private final int elevationPlaces;
    void labelChoices(ElementLabelChoices choices){labelChoices=choices;geometry.pointLabels();invalidate();}

    KmzPreviewMap(MainActivity a,KmzViewLibrary.Scene scene,Selection selection){
        super(a,a.approxProvider(MainActivity.surveyBaseTileSource(a.store.mapStyle()),!"nomap".equals(a.store.mapStyle())));
        ui=a.ui;labelChoices=ElementLabelChoices.read(a.store.prefs,ElementLabelMode.PREVIEW);elevationPlaces=NumberDisplay.places(a.store.prefs.getInt(NumberDisplay.ELEVATION,2),2);sourceStyle=a.store.mapStyle();
        setTag("kmz-survey-map");setMultiTouchControls(true);
        // Scoped to this dialog map, independent of location and auto-follow.
        setKeepScreenOn(true);
        getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        setTilesScaleFactor(Math.max(1f,getResources().getDisplayMetrics().density/2f));setMaxZoomLevel(22.0);
        setBackgroundColor(ui.dark?0xff23272d:0xfff7f8f9);
        if("nomap".equals(sourceStyle))getOverlayManager().getTilesOverlay().setEnabled(false);
        else if("hybrid".equals(sourceStyle)){
            TilesOverlay layer=new TilesOverlay(a.approxProvider(MainActivity.surveyLabelTileSource()),a);
            layer.setLoadingBackgroundColor(Color.TRANSPARENT);layer.setLoadingLineColor(Color.TRANSPARENT);getOverlays().add(layer);
        }
        geometry=new FileGeometry(scene,selection);getOverlays().add(geometry);
        getOverlays().add(new Overlay() {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            final Point xy = new Point();
            @Override public void draw(Canvas canvas, Projection pr) {
                if (gps == null) return;
                pr.toPixels(gps, xy);
                paint.setColor(0x504C88C8); canvas.drawCircle(xy.x, xy.y, ui.dp(13), paint);
                paint.setColor(Color.WHITE); canvas.drawCircle(xy.x, xy.y, ui.dp(6), paint);
                paint.setColor(0xFF4C88C8); canvas.drawCircle(xy.x, xy.y, ui.dp(4), paint);
            }
        });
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
        }else zoomToBoundingBox(box,false,ui.dp(62),20.0,null);
        if (fitIcon != null) fitIcon.capture();
        invalidate();
    }
    void fitIcon(FitCameraIcon icon) { fitIcon = icon; }
    void onManualCamera(Runnable action) { onPanOrPinch = action; }
    void gps(GeoPoint p) { gps = p; invalidate(); }
    boolean isTouchInProgress() { return touchInProgress; }
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                firstX = event.getX(); firstY = event.getY(); touchInProgress = true;
                getController().stopAnimation(false); break;
            case MotionEvent.ACTION_POINTER_DOWN: onPanOrPinch.run(); break;
            case MotionEvent.ACTION_MOVE:
                if (Math.hypot(event.getX()-firstX, event.getY()-firstY) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) onPanOrPinch.run();
                break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: touchInProgress = false; break;
            default: break;
        }
        return super.dispatchTouchEvent(event);
    }
    @Override public void onDetach(){if(!detached){detached=true;super.onDetach();}}
    private GeoPoint vertex(double x,double y){
        GeoPoint p=new GeoPoint(Math.max(-85.05112878,Math.min(85.05112878,y)),x);fit.add(p);return p;
    }
    void labelObstacles(List<Rect> obstacles){if(!obstacles.equals(labelObstacles)){labelObstacles=obstacles;invalidate();}}
    List<String> displayedLabels(){return geometry.labels.names();}
    List<Rect> displayedLabelBounds(){return geometry.labels.boxes();}
    void clearSelection(){geometry.selected=null;geometry.hitOrder=Collections.emptyList();invalidate();}
    private final class FileGeometry extends Overlay {
        private final ArrayList<GeoPoint> points=new ArrayList<>();
        private final String[] pointNames;
        private final int[] xs,ys;
        private final KmzPointLabels labels;
        private final ArrayList<List<GeoPoint>> lines=new ArrayList<>();
        private final ArrayList<Boolean> closed=new ArrayList<>();
        private final List<KmzFeature> features;
        private final Map<KmzFeature,ElementLabelGeometry> labelGeometry=new IdentityHashMap<>();
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Point px=new Point();
        private final Path path=new Path();
        private final Selection selection;
        private KmzFeature selected;
        private List<KmzFeature> hitOrder=Collections.emptyList();
        FileGeometry(KmzViewLibrary.Scene scene,Selection selection){
            this.selection=selection;labels=new KmzPointLabels(ui);
            xs=new int[scene.points.size()];ys=new int[xs.length];pointNames=new String[xs.length];Arrays.fill(pointNames,"");
            for(Importer.Pt p:scene.points)points.add(vertex(p.e,p.n));
            for(Importer.Line line:scene.lines){
                ArrayList<GeoPoint> coords=new ArrayList<>();for(double[] p:line.pts)coords.add(vertex(p[0],p[1]));
                lines.add(coords);closed.add(line.closed&&(scene.info.legacy||KmzFeature.ringClosed(line.pts)));
            }
            if(!scene.features.isEmpty()){
                features=scene.features;
                pointLabels();
                return;
            }
            features=new ArrayList<>();
            // Older caches have no exact source strings or ring grouping. Never infer either.
            for(int i=0;i<points.size();i++)features.add(new KmzFeature(KmzFeature.Type.POINT,null,i,1,false,Double.NaN,""));
            for(int i=0;i<lines.size();i++)features.add(new KmzFeature(closed.get(i)?KmzFeature.Type.OUTLINE:KmzFeature.Type.LINE,null,i,1,false,Double.NaN,""));
        }
        void pointLabels(){
            for(KmzFeature f:features)if(f.type==KmzFeature.Type.POINT)
                pointNames[f.start]=labelChoices.points.preview(f.source,f.altitude,elevationPlaces);
        }
        @Override public void draw(Canvas canvas,Projection projection){
            paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStyle(Paint.Style.STROKE);
            for(int i=0;i<lines.size();i++)drawLine(canvas,projection,i,false);
            if(selected!=null&&selected.type!=KmzFeature.Type.POINT)for(int i=selected.start;i<selected.start+selected.count;i++)drawLine(canvas,projection,i,true);
            paint.setStyle(Paint.Style.FILL);
            labels.start(getWidth(),getHeight(),labelObstacles);
            for(int i=0;i<points.size();i++){
                projection.toPixels(points.get(i),px);
                xs[i]=px.x;ys[i]=px.y;labels.marker(px.x,px.y);
                boolean hit=selected!=null&&selected.type==KmzFeature.Type.POINT&&i==selected.start;
                paint.setColor(hit?Color.WHITE:0xFF142B40);canvas.drawCircle(px.x,px.y,ui.dp(hit?7:5),paint);
                paint.setColor(0xFF6CB9FA);canvas.drawCircle(px.x,px.y,ui.dp(3),paint);
            }
            if(labelChoices.points!=ElementLabelChoices.Point.HIDE){
                int priority=selected!=null&&selected.type==KmzFeature.Type.POINT?selected.start:-1;
                if(priority>=0)labels.draw(canvas,pointNames[priority],xs[priority],ys[priority]);
                for(int i=0;i<pointNames.length;i++)if(i!=priority)labels.draw(canvas,pointNames[i],xs[i],ys[i]);
            }
            if(labelChoices.hasShapes()){
                if(selected!=null)drawFeatureLabel(canvas,projection,selected);
                for(KmzFeature f:features)if(f!=selected)drawFeatureLabel(canvas,projection,f);
            }
        }
        private void drawFeatureLabel(Canvas canvas,Projection projection,KmzFeature f){
            if(f.type==KmzFeature.Type.POINT||f.source==null)return; // older caches have no exact names or validated measurements
            boolean polygon=f.type==KmzFeature.Type.POLYGON||f.type==KmzFeature.Type.OUTLINE;
            ElementLabelMode labelMode=labelChoices.shape(polygon);
            if(labelMode==ElementLabelMode.HIDE)return;
            if((labelMode==ElementLabelMode.AREA&&!Double.isFinite(f.area))||(labelMode==ElementLabelMode.LENGTH&&!Double.isFinite(f.length)))return;
            if((f.source.name==null||f.source.name.trim().isEmpty())&&labelMode==ElementLabelMode.NAME)return;
            ElementLabelGeometry g=labelGeometry.get(f);
            if(g==null){
                if(!featureNear(projection,lines.get(f.start)))return;
                g=ElementLabelGeometry.preview(f,lines);labelGeometry.put(f,g);
            }
            if(g.onShape==null)return;
            projection.toPixels(g.onShape,px);
            if(px.x<0||px.y<0||px.x>=getWidth()||px.y>=getHeight())return;
            String content=labelMode.text(ui,f.source.name,polygon?g.area:Double.NaN,g.length,polygon);
            labels.drawFeature(canvas,content,px.x,px.y,g,projection);
        }
        private boolean featureNear(Projection projection,List<GeoPoint> pts){
            int minX=Integer.MAX_VALUE,maxX=Integer.MIN_VALUE,minY=Integer.MAX_VALUE,maxY=Integer.MIN_VALUE;
            for(GeoPoint p:pts){projection.toPixels(p,px);minX=Math.min(minX,px.x);maxX=Math.max(maxX,px.x);minY=Math.min(minY,px.y);maxY=Math.max(maxY,px.y);}
            return maxX>=0&&maxY>=0&&minX<=getWidth()&&minY<=getHeight();
        }
        private void drawLine(Canvas canvas,Projection projection,int i,boolean hit){
            path.rewind();boolean first=true;
            for(GeoPoint p:lines.get(i)){projection.toPixels(p,px);if(first){path.moveTo(px.x,px.y);first=false;}else path.lineTo(px.x,px.y);}
            if(closed.get(i))path.close();
            paint.setColor(0xB5233852);paint.setStrokeWidth(ui.dp(hit?5:4));canvas.drawPath(path,paint);
            paint.setColor(hit?0xFFFFD381:0xFF84CCFF);paint.setStrokeWidth(ui.dp(2));canvas.drawPath(path,paint);
        }
        private double segmentDistance(double x,double y,double ax,double ay,double bx,double by){
            double dx=bx-ax,dy=by-ay,n=dx*dx+dy*dy;
            double t=n==0?0:Math.max(0,Math.min(1,((x-ax)*dx+(y-ay)*dy)/n));
            dx=x-ax-t*dx;dy=y-ay-t*dy;return dx*dx+dy*dy;
        }
        private boolean crosses(double x,double y,double ax,double ay,double bx,double by){
            return ((ay>y)!=(by>y))&&x<(bx-ax)*(y-ay)/(by-ay)+ax;
        }
        @Override public boolean onSingleTapConfirmed(MotionEvent event,MapView map){
            double x=event.getX(),y=event.getY(),r=ui.dp(20),limit=r*r;
            Projection projection=map.getProjection();
            List<KmzFeature> candidates=new ArrayList<>();Map<KmzFeature,Double> scores=new IdentityHashMap<>();
            for(KmzFeature f:features){
                double distance=Double.POSITIVE_INFINITY;
                if(f.type==KmzFeature.Type.POINT){
                    projection.toPixels(points.get(f.start),px);distance=segmentDistance(x,y,px.x,px.y,px.x,px.y);
                    if(distance<=limit)distance-=limit+1; // point markers before nearby edges
                }else{
                    boolean inOuter=false,inHole=false;
                    for(int i=f.start;i<f.start+f.count;i++){
                        List<GeoPoint> path=lines.get(i);projection.toPixels(path.get(0),px);
                        double ax=px.x,ay=px.y,fx=ax,fy=ay;boolean inside=false;
                        for(int j=1;j<path.size();j++){
                            projection.toPixels(path.get(j),px);double bx=px.x,by=px.y;
                            distance=Math.min(distance,segmentDistance(x,y,ax,ay,bx,by));inside^=crosses(x,y,ax,ay,bx,by);ax=bx;ay=by;
                        }
                        if(closed.get(i)){
                            distance=Math.min(distance,segmentDistance(x,y,ax,ay,fx,fy));inside^=crosses(x,y,ax,ay,fx,fy);
                            if(i==f.start)inOuter=inside;else inHole|=inside;
                        }
                    }
                    if(distance>limit&&f.type==KmzFeature.Type.POLYGON&&Double.isFinite(f.area)&&inOuter&&!inHole)distance=limit;
                }
                if(distance<=limit){candidates.add(f);scores.put(f,distance);}
            }
            candidates.sort(Comparator.comparingDouble(scores::get));
            // Repeated taps cycle overlapping features instead of permanently masking one.
            int old=candidates.equals(hitOrder)?candidates.indexOf(selected):-1;
            selected=candidates.isEmpty()?null:candidates.get((old+1)%candidates.size());hitOrder=candidates;
            if(selection!=null)selection.changed(selected,(int)y);map.invalidate();return selected!=null;
        }
    }
}
