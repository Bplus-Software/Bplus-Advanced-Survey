// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.*;
import android.text.TextPaint;
import android.view.*;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.*;
import org.osmdroid.views.overlay.*;
import java.util.*;

/** The normal Survey basemap in an isolated viewport, with file geometry only. */
final class KmzPreviewMap extends FollowMapView {
    interface Selection { void changed(KmzFeature feature,int tapY); }
    enum Measure { OFF, LENGTH, AREA }
    private final Ui ui;
    private final FileGeometry geometry;
    private final CadPreviewData drawing;
    private MainActivity.MapOverlay nativeDrawing;
    private final int pointSize;
    private final boolean pointLabelBg,pointLabelVertical;
    private boolean hideDrawingText;
    void drawingTextHidden(boolean hide){if(hideDrawingText!=hide){hideDrawingText=hide;invalidate();}}
    private final ArrayList<GeoPoint> fit=new ArrayList<>();
    private final String sourceStyle;
    private boolean detached;
    private FitCameraIcon fitIcon;
    private GeoPoint gps;
    private List<Rect> labelObstacles=Collections.emptyList();
    private ElementLabelChoices labelChoices;
    private final java.util.Map<KmzFeature,Double> measuredLength=new IdentityHashMap<>(),measuredArea=new IdentityHashMap<>();
    private Measure measureMode=Measure.OFF;
    private Runnable measureSync;
    private final TextPaint measureInk=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint measureFill=new Paint(Paint.ANTI_ALIAS_FLAG),measureBorder=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int elevationPlaces,cadPointRadius;
    void labelChoices(ElementLabelChoices choices){
        labelChoices=choices;
        if(nativeDrawing!=null)nativeDrawing.hideReadOnlyPoints=!choices.points.pointsVisible();
        if(!choices.points.pointsVisible()&&geometry.selected!=null&&geometry.selected.type==KmzFeature.Type.POINT&&!geometry.annotationAnchors[geometry.selected.start]){
            clearSelection(); if(geometry.selection!=null)geometry.selection.changed(null,0);
        }
        geometry.pointLabels();invalidate();
    }

    KmzPreviewMap(MainActivity a,KmzViewLibrary.Scene scene,Selection selection,CadPreviewData drawing){
        super(a,a.approxProvider(MainActivity.surveyBaseTileSource(a.store.mapStyle()),!"nomap".equals(a.store.mapStyle())));
        ui=a.ui;
        measureInk.setFakeBoldText(true);measureInk.setTextSize(13*ui.ctx.getResources().getDisplayMetrics().scaledDensity);
        measureInk.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));measureInk.setTextAlign(Paint.Align.CENTER);labelChoices=ElementLabelChoices.read(a.store.prefs,ElementLabelMode.PREVIEW);elevationPlaces=NumberDisplay.places(a.store.prefs.getInt(NumberDisplay.ELEVATION,2),2);sourceStyle=a.store.mapStyle();
        this.drawing=drawing;pointSize=PtMarker.size(a.store.prefs);cadPointRadius=(int)PtMarker.radius(pointSize)+4;
        pointLabelBg=a.store.prefs.getBoolean("labelBg",true);pointLabelVertical=MapLabels.vertical(a.store.prefs);
        setTag(drawing==null?"kmz-survey-map":drawing.mapTag);setMultiTouchControls(true);
        // Scoped to this dialog map, independent of location and auto-follow.
        setKeepScreenOn(true);
        getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        setTilesScaleFactor(Math.max(1f,getResources().getDisplayMetrics().density/2f));setMaxZoomLevel(22.0);setMinZoomLevel(4.0);
        setBackgroundColor(ui.dark?0xff23272d:0xfff7f8f9);
        if("nomap".equals(sourceStyle))getOverlayManager().getTilesOverlay().setEnabled(false);
        else if("hybrid".equals(sourceStyle)){
            TilesOverlay layer=new TilesOverlay(a.approxProvider(MainActivity.surveyLabelTileSource()),a);
            layer.setLoadingBackgroundColor(Color.TRANSPARENT);layer.setLoadingLineColor(Color.TRANSPARENT);getOverlays().add(layer);
        }
        geometry=new FileGeometry(scene,selection);
        if(drawing!=null){
            nativeDrawing=a.new MapOverlay(drawing.drawing,true);nativeDrawing.hideReadOnlyPoints=!labelChoices.points.pointsVisible();
            nativeDrawing.rebuild();getOverlays().add(nativeDrawing);
            for(double[] p:drawing.insertAnchors)vertex(p[1],p[0]);
        }
        getOverlays().add(geometry);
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
        if(!fit.isEmpty()){getController().setZoom(17.0);getController().setCenter(fit.get(0));}   // never park at the whole-country zoom: if the first fit is missed the file would open on all of Saudi (Basem, Dec 28)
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
    Measure measureMode(){return measureMode;}
    void measureMode(Measure mode){measureMode=mode;invalidate();if(measureSync!=null)measureSync.run();}
    void measureSync(Runnable sync){measureSync=sync;}
    interface SpotPress{void pressed(double lat,double lon);}
    private SpotPress spotPress;
    private GeoPoint spot;
    void spotPress(SpotPress press){spotPress=press;}
    void spot(GeoPoint point){spot=point;invalidate();}
    void clearMeasurements(){measuredLength.clear();measuredArea.clear();invalidate();}
    List<String> displayedMeasurements(){
        ArrayList<String> out=new ArrayList<>();
        for(double v:measuredLength.values())out.add(measureText(v,"m"));
        for(double v:measuredArea.values())out.add(measureText(v,"m²"));
        return out;
    }
    static String measureText(double value,String unit){return String.format(java.util.Locale.US,"%,.2f %s",value,unit);}
    void changeZoom(float factor){getController().setZoom(Math.max(2.0,Math.min(22.0,getZoomLevelDouble()+Math.log(factor)/Math.log(2))));}
    void reset(){
        if(detached||fit.isEmpty())return;
        if(getWidth()<=0||getHeight()<=0){post(this::reset);return;}   // the first layout can arrive before the view has a size: try again instead of leaving the country view
        BoundingBox box=BoundingBox.fromGeoPoints(fit);
        if(box.getLatNorth()-box.getLatSouth()<.00000001&&Math.abs(box.getLonEast()-box.getLonWest())<.00000001){
            getController().setZoom(18.0);getController().setCenter(fit.get(0));
        }else zoomToBoundingBox(box,false,ui.dp(62),20.0,null);
        if (fitIcon != null) fitIcon.capture();
        invalidate();
    }
    void fitIcon(FitCameraIcon icon) { fitIcon = icon; }
    void gps(GeoPoint p) { gps = p; invalidate(); }
    boolean hasGeometryToFit() { return !fit.isEmpty() && getWidth()>0 && getHeight()>0; }
    @Override public void onDetach(){if(!detached){detached=true;super.onDetach();}}
    private GeoPoint vertex(double x,double y){
        GeoPoint p=new GeoPoint(Math.max(-85.05112878,Math.min(85.05112878,y)),x);fit.add(p);return p;
    }
    void labelObstacles(List<Rect> obstacles){if(!obstacles.equals(labelObstacles)){labelObstacles=obstacles;invalidate();}}
    List<Point> displayedLineLeaderTips(){return geometry.labels.leaderTips();}
    List<String> displayedLabels(){return geometry.labels.names();}
    List<Rect> displayedLabelBounds(){return geometry.labels.boxes();}
    void clearSelection(){geometry.selected=null;geometry.hitOrder=Collections.emptyList();invalidate();}
    private final class FileGeometry extends Overlay {
        private final ArrayList<GeoPoint> points=new ArrayList<>();
        private final String[] pointNames;
        private final boolean[] annotationAnchors;
        private final Map<KmzFeature,Rect> annotationHits=new IdentityHashMap<>();
        private final int[] xs,ys;
        private final KmzPointLabels labels;
        private final LineNameZoom lineNameZoom=new LineNameZoom();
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
            annotationAnchors=new boolean[xs.length];
            if(drawing!=null)for(KmzFeature f:drawing.annotations.keySet())annotationAnchors[f.start]=true;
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
            for(KmzFeature f:features)if(f.type==KmzFeature.Type.POINT&&!annotationAnchors[f.start])
                pointNames[f.start]=labelChoices.points.preview(f.source,f.altitude,elevationPlaces);
        }
        @Override public void draw(Canvas canvas,Projection projection){
            if(spot!=null){Point q=new Point();projection.toPixels(spot,q);SpotCard.marker(canvas,q.x,q.y,ui);}
            paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStyle(Paint.Style.STROKE);
            if(drawing==null)for(int i=0;i<lines.size();i++)drawLine(canvas,projection,i,false);
            if(selected!=null&&selected.type!=KmzFeature.Type.POINT)for(int i=selected.start;i<selected.start+selected.count;i++)drawLine(canvas,projection,i,true);
            paint.setStyle(Paint.Style.FILL);
            boolean rotated=getMapOrientation()!=0;
            labels.start(getWidth(),getHeight(),labelObstacles);annotationHits.clear();
            for(int i=0;i<points.size();i++){
                projection.toPixels(points.get(i),px);
                boolean hit=selected!=null&&selected.type==KmzFeature.Type.POINT&&i==selected.start;
                if(labelChoices.points.pointsVisible()&&!annotationAnchors[i]&&(drawing==null||hit)){
                    float radius=PtMarker.radius(pointSize)+(hit?4:0);
                    paint.setColor(hit?Color.WHITE:0xFF142B40);canvas.drawCircle(px.x,px.y,radius,paint);
                    paint.setColor(0xFF6CB9FA);canvas.drawCircle(px.x,px.y,radius*.62f,paint);
                }
                if(rotated)projection.rotateAndScalePoint(px.x,px.y,px);
                xs[i]=px.x;ys[i]=px.y;
                if(labelChoices.points.pointsVisible()&&!annotationAnchors[i])labels.marker(px.x,px.y,hit?cadPointRadius+4:cadPointRadius);
            }
            if(rotated){canvas.save();canvas.concat(projection.getInvertedScaleRotateCanvasMatrix());}
            if(labelChoices.points.labelsVisible()){
                int priority=selected!=null&&selected.type==KmzFeature.Type.POINT?selected.start:-1;
                if(priority>=0)labels.drawProjectPoint(canvas,pointNames[priority],xs[priority],ys[priority],pointLabelBg,pointLabelVertical,cadPointRadius+4);
                for(int i=0;i<pointNames.length;i++)if(i!=priority)labels.drawProjectPoint(canvas,pointNames[i],xs[i],ys[i],pointLabelBg,pointLabelVertical,cadPointRadius);
            }
            boolean showLineNames=lineNameZoom.update(getZoomLevelDouble());
            if(labelChoices.hasShapes()){
                if(selected!=null)drawFeatureLabel(canvas,projection,selected,rotated,showLineNames);
                for(KmzFeature f:features)if(f!=selected)drawFeatureLabel(canvas,projection,f,rotated,showLineNames);
            }
            if(drawing!=null&&!hideDrawingText&&getZoomLevelDouble()>=16){
                for(KmzFeature f:features){
                    String raw=drawing.annotations.get(f);if(raw==null)continue;
                    int x=xs[f.start],y=ys[f.start];if(x<0||y<0||x>=getWidth()||y>=getHeight())continue;
                    Rect box=labels.drawAnnotation(canvas,KmzPointLabels.shortName(raw),x,y);
                    if(box!=null)annotationHits.put(f,box);
                }
            }
            if(rotated)canvas.restore();
            drawMeasurements(canvas,projection,rotated);
        }
        private void drawMeasurements(Canvas canvas,Projection projection,boolean rotated){
            for(Map.Entry<KmzFeature,Double> entry:measuredLength.entrySet())drawMeasure(canvas,projection,rotated,entry.getKey(),entry.getValue(),false);
            for(Map.Entry<KmzFeature,Double> entry:measuredArea.entrySet())drawMeasure(canvas,projection,rotated,entry.getKey(),entry.getValue(),true);
        }
        private void drawMeasure(Canvas canvas,Projection projection,boolean rotated,KmzFeature feature,double value,boolean area){
            if(feature.start<0||feature.start>=lines.size())return;
            Point anchor=area?centroid(projection,feature):midpoint(projection,feature);
            if(anchor==null)return;
            if(rotated)projection.rotateAndScalePoint(anchor.x,anchor.y,anchor);
            int x=anchor.x,y=area?anchor.y:anchor.y+ui.dp(18);
            String label=measureText(value,area?"m²":"m");
            float textWidth=measureInk.measureText(label);
            float halfW=textWidth/2f+ui.dp(7);int halfH=ui.dp(11);
            x=Math.max((int)halfW+ui.dp(3),Math.min(getWidth()-(int)halfW-ui.dp(3),x));
            y=Math.max(halfH+ui.dp(3),Math.min(getHeight()-halfH-ui.dp(3),y));
            RectF box=new RectF(x-halfW,y-halfH,x+halfW,y+halfH);
            measureFill.setColor(ui.dark?0xF21B2733:0xFFE9F2FC);
            canvas.drawRoundRect(box,ui.dp(8),ui.dp(8),measureFill);
            measureBorder.setStyle(Paint.Style.STROKE);measureBorder.setStrokeWidth(ui.dp(1.4f));measureBorder.setColor(ui.primaryInk);
            canvas.drawRoundRect(box,ui.dp(8),ui.dp(8),measureBorder);
            measureInk.setColor(ui.dark?0xFFACD6F5:0xFF2F6FA8);
            Paint.FontMetrics fm=measureInk.getFontMetrics();
            canvas.drawText(label,x,y-(fm.ascent+fm.descent)/2f,measureInk);
        }
        private Point midpoint(Projection projection,KmzFeature feature){
            List<GeoPoint> pts=lines.get(feature.start);
            if(pts.isEmpty())return null;
            Point a=new Point(),b=new Point();double[] segment=new double[Math.max(0,pts.size()-1)];double total=0;
            for(int i=1;i<pts.size();i++){
                projection.toPixels(pts.get(i-1),a);projection.toPixels(pts.get(i),b);
                segment[i-1]=Math.hypot(b.x-a.x,b.y-a.y);total+=segment[i-1];
            }
            if(total<=0){projection.toPixels(pts.get(0),a);return a;}
            double half=total/2,walked=0;
            for(int i=1;i<pts.size();i++){
                if(walked+segment[i-1]>=half){
                    double t=segment[i-1]==0?0:(half-walked)/segment[i-1];
                    projection.toPixels(pts.get(i-1),a);projection.toPixels(pts.get(i),b);
                    return new Point((int)Math.round(a.x+(b.x-a.x)*t),(int)Math.round(a.y+(b.y-a.y)*t));
                }
                walked+=segment[i-1];
            }
            projection.toPixels(pts.get(pts.size()-1),a);return a;
        }
        private Point centroid(Projection projection,KmzFeature feature){
            List<GeoPoint> ring=lines.get(feature.start);
            Point a=new Point(),b=new Point();double crossSum=0,xSum=0,ySum=0;
            for(int i=0;i<ring.size()-1;i++){
                projection.toPixels(ring.get(i),a);projection.toPixels(ring.get(i+1),b);
                double cross=(double)a.x*b.y-(double)b.x*a.y;crossSum+=cross;xSum+=(a.x+b.x)*cross;ySum+=(a.y+b.y)*cross;
            }
            if(Math.abs(crossSum)<1e-6){projection.toPixels(ring.get(0),a);return a;}
            double area=crossSum/2;
            return new Point((int)Math.round(xSum/(6*area)),(int)Math.round(ySum/(6*area)));
        }
        private void record(KmzFeature feature){
            if(feature==null)return;
            if(measureMode==Measure.LENGTH){
                if(feature.type!=KmzFeature.Type.POINT&&Double.isFinite(feature.length))measuredLength.put(feature,feature.length);
            }else if(measureMode==Measure.AREA){
                if(Double.isFinite(feature.area))measuredArea.put(feature,feature.area);
            }
        }
        private void drawFeatureLabel(Canvas canvas,Projection projection,KmzFeature f,boolean rotated,boolean showLineNames){
            if(f.type==KmzFeature.Type.POINT||f.source==null||drawing!=null&&drawing.blocks.contains(f))return; // older caches have no exact names or validated measurements
            boolean polygon=f.type==KmzFeature.Type.POLYGON||f.type==KmzFeature.Type.OUTLINE;
            ElementLabelMode labelMode=labelChoices.shape(polygon);
            if(!polygon&&!showLineNames)labelMode=labelMode.withoutName();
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
            if(rotated)projection.rotateAndScalePoint(px.x,px.y,px);
            if(px.x<0||px.y<0||px.x>=getWidth()||px.y>=getHeight())return;
            String content=labelMode.text(ui,f.source.name,polygon?g.area:Double.NaN,g.length,polygon,drawing!=null&&drawing.sampled.contains(f));
            Integer leaderColor=!polygon&&!g.perimeter&&labelMode.names()&&f.source.name!=null&&!f.source.name.trim().isEmpty()
                    ? (f==selected?0xffffd381:0xff84ccff) : null;
            labels.drawFeature(canvas,content,px.x,px.y,g,projection,leaderColor,rotated);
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
        @Override public boolean onLongPress(MotionEvent event,MapView map){
            if(spotPress==null)return false;
            GeoPoint point=(GeoPoint)map.getProjection().fromPixels((int)event.getX(),(int)event.getY());
            spot(point);spotPress.pressed(point.getLatitude(),point.getLongitude());
            return true;
        }
        @Override public boolean onSingleTapConfirmed(MotionEvent event,MapView map){
            double x=event.getX(),y=event.getY(),r=ui.dp(20),limit=r*r;
            Projection projection=map.getProjection();
            Point screen=new Point((int)x,(int)y);
            if(getMapOrientation()!=0)projection.rotateAndScalePoint(screen.x,screen.y,screen);
            List<KmzFeature> candidates=new ArrayList<>();Map<KmzFeature,Double> scores=new IdentityHashMap<>();
            for(KmzFeature f:features){
                double distance=Double.POSITIVE_INFINITY;
                if(f.type==KmzFeature.Type.POINT){
                    if(annotationAnchors[f.start]){
                        Rect hit=annotationHits.get(f);
                        if(!hideDrawingText&&getZoomLevelDouble()>=16&&hit!=null&&hit.contains(screen.x,screen.y))distance=-limit-2;
                    }else if(labelChoices.points.pointsVisible()){
                        projection.toPixels(points.get(f.start),px);distance=segmentDistance(x,y,px.x,px.y,px.x,px.y);
                        if(distance<=limit)distance-=limit+1; // point markers before nearby edges
                    }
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
            record(selected);
            if(selection!=null)selection.changed(selected,screen.y);map.invalidate();return selected!=null;
        }
    }
}
