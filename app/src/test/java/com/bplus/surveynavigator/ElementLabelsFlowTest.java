package com.bplus.surveynavigator;

import android.app.Dialog;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ElementLabelsFlowTest {
    private static final String XML="<kml><Document>"
        +"<Placemark><name>North parcel</name><Polygon><outerBoundaryIs><LinearRing><coordinates>46.7000,24.7010 46.7024,24.7010 46.7024,24.7027 46.7000,24.7027 46.7000,24.7010</coordinates></LinearRing></outerBoundaryIs>"
        +"<innerBoundaryIs><LinearRing><coordinates>46.7008,24.7016 46.7017,24.7016 46.7017,24.7021 46.7008,24.7021 46.7008,24.7016</coordinates></LinearRing></innerBoundaryIs></Polygon></Placemark>"
        +"<Placemark><name>Access line</name><LineString><coordinates>46.6997,24.6997 46.7014,24.7001 46.7029,24.6995</coordinates></LineString></Placemark>"
        +"<Placemark><name>1,487.260 m²</name><ExtendedData><Data name=\"code\"><value>BM</value></Data></ExtendedData><Point><coordinates>46.7000,24.7007,62.7</coordinates></Point></Placemark></Document></kml>";

    @Test public void crowdedProjectNamesUseTheFixedMidpoint() throws Exception {
        setup("en");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();View root=a.getWindow().getDecorView();settle(root);
            a.map.getController().setZoom(17);a.map.getController().setCenter(new GeoPoint(24.7,46.7));shot(root,null,null);
            var projection=a.map.getProjection();
            GeoPoint center=new GeoPoint(24.7,46.7);
            Point origin=projection.toPixels(center,null);
            double lonPerPixel=.002/(projection.toPixels(new GeoPoint(24.7,46.701),null).x-projection.toPixels(new GeoPoint(24.7,46.699),null).x);
            double latPerPixel=.002/(projection.toPixels(new GeoPoint(24.699,46.7),null).y-projection.toPixels(new GeoPoint(24.701,46.7),null).y);
            int x=origin.x,y=origin.y;
            Store.SLine line=new Store.SLine();line.crs="GEO";line.layer="route";line.sourceName="Service road";line.colorRgb=0x90ed74;
            for(int offset:new int[]{-420,-140,420}){
                line.pts.add(new double[]{46.7,24.7-offset*latPerPixel});
            }
            a.store.lines.add(line);a.refreshAll();
            ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PROJECT,ElementLabelChoices.Group.LINES,ElementLabelMode.NAME);
            ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PROJECT,ElementLabelChoices.Group.POINTS,ElementLabelChoices.Point.NAME);
            shot(root,null,null);assertEquals(List.of("Service road"),a.displayedElementLabels());assertTrue(a.displayedLineLeaderTips().isEmpty());
            for(int j=0;j<2;j++)for(int k=0;k<=2;k++){
                Store.SPoint point=new Store.SPoint();point.crs="GEO";point.name=""+(384+j*4+k);point.e=46.7+k*52*lonPerPixel;point.n=24.7-(j==0?-88:89)*latPerPixel;a.store.points.add(point);
            }
            a.refreshAll();idle(); // allow the existing first-point fit, then return to the original test camera
            a.map.getController().setZoom(17);a.map.getController().setCenter(center);
            String before=a.store.csv();
            shot(root,null,"072-project-midpoint-leader");assertEquals(17,a.map.getZoomLevelDouble(),.01);
            assertEquals(List.of("Service road"),a.displayedElementLabels());
            Point tip=a.displayedLineLeaderTips().get(0);assertEquals(x,tip.x,2);assertEquals(y,tip.y,2);
            // Never cover a point exactly on the midpoint and do not slide the arrow to a different point.
            Store.SPoint blocker=new Store.SPoint();blocker.crs="GEO";blocker.name="390";
            blocker.e=46.7;blocker.n=24.7;a.store.points.add(blocker);a.refreshAll();shot(root,null,null);
            assertTrue(a.displayedLineLeaderTips().isEmpty());assertTrue(a.displayedElementLabels().isEmpty());
            a.store.points.remove(blocker);a.refreshAll();assertEquals(before,a.store.csv());assertEquals(1,a.store.lines.size());
            StringBuilder doc=new StringBuilder("<kml><Document><Placemark><name>Service road</name><LineString><coordinates>");
            for(double[] v:line.pts)doc.append(v[0]).append(',').append(v[1]).append(' ');
            doc.append("</coordinates></LineString></Placemark>");
            for(Store.SPoint point:a.store.points)doc.append("<Placemark><name>").append(point.name)
                    .append("</name><Point><coordinates>").append(point.e).append(',').append(point.n).append("</coordinates></Point></Placemark>");
            doc.append("</Document></kml>");
            ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PREVIEW,ElementLabelChoices.Group.LINES,ElementLabelMode.NAME);
            ElementLabelChoices.save(a.store.prefs,ElementLabelMode.PREVIEW,ElementLabelChoices.Group.POINTS,ElementLabelChoices.Point.NAME);
            KmzViewLibrary lib=new KmzViewLibrary(a.getNoBackupFilesDir());
            String key=lib.save("Synthetic service road.kml",KmzGeometry.read(doc.toString())).info.key;
            File saved=new File(a.getNoBackupFilesDir(),"kmz-views-v1/"+key+".view");byte[] savedBefore=Files.readAllBytes(saved.toPath());
            KmzViewerUi viewer=new KmzViewerUi(a);Method open=KmzViewerUi.class.getDeclaredMethod("open",KmzViewLibrary.Scene.class);
            open.setAccessible(true);open.invoke(viewer,lib.read(key));
            View view=ShadowDialog.getLatestDialog().getWindow().getDecorView();settle(view);
            KmzPreviewMap kmz=view.findViewWithTag("kmz-survey-map");
            kmz.getController().setZoom(17);kmz.getController().setCenter(center);shot(view,null,"072-preview-midpoint-leader");
            assertTrue(kmz.displayedLabels().contains("Service road"));
            Point aim=kmz.getProjection().toPixels(center,null);
            Point end=kmz.displayedLineLeaderTips().get(0);assertEquals(aim.x,end.x,2);assertEquals(aim.y,end.y,2);
            viewer.close();assertEquals(before,a.store.csv());assertArrayEquals(savedBefore,Files.readAllBytes(saved.toPath()));
        }
    }
    @Test public void midpointLeaderRouteAvoidsOccupiedCellsAndLeavesNormalLabelsAlone(){
        setup("en");var context=RuntimeEnvironment.getApplication();Ui ui=new Ui(context,new Store(context));
        KmzPointLabels labels=new KmzPointLabels(ui);
        var geom=new ElementLabelGeometry(new GeoPoint(0.,0.),Double.NaN,80,false);
        Bitmap b=Bitmap.createBitmap(900,850,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);
        int color=0xff84ccff;
        labels.start(900,850,List.of());labels.drawFeature(c,"Access line",450,425,geom,null,color);
        assertEquals(List.of("Access line"),labels.names()); assertTrue(labels.leaderTips().isEmpty());
        labels.start(900,850,List.of(new Rect(385,300,515,403),new Rect(385,467,515,560),new Rect(480,405,570,445)));
        labels.drawFeature(c,"Access line",450,425,geom,null,color);
        assertEquals(labels.names()+" "+labels.boxes(),List.of(new Point(450,425)),labels.leaderTips());assertTrue(labels.boxes().get(0).right<450);
        assertEquals(0,b.getPixel(505,425));
        labels.start(900,850,List.of(new Rect(440,415,460,435),new Rect(385,300,515,403),new Rect(385,467,515,560)));
        labels.drawFeature(c,"Access line",450,425,geom,null,color);assertTrue(labels.names().isEmpty());
        b.recycle();
    }
    @Test public void projectMenuAboveFilesAndDisplayOnlyModes()throws Exception{
        setup("ar");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();View root=a.getWindow().getDecorView();
            Store.SLine polygon=new Store.SLine();polygon.crs="GEO";polygon.closed=true;polygon.layer="NOT_A_NAME";polygon.sourceName="القطعة الشمالية";
            polygon.pts.addAll(List.of(new double[]{46.7001,24.7010},new double[]{46.7024,24.7010},new double[]{46.7023,24.7027},new double[]{46.7001,24.7026}));
            Store.SLine line=new Store.SLine();line.crs="GEO";line.layer="route";line.sourceName="طريق الخدمة";
            line.pts.addAll(List.of(new double[]{46.6997,24.6997},new double[]{46.7014,24.7001},new double[]{46.7029,24.6995}));
            Store.SPoint sp=new Store.SPoint();sp.crs="GEO";sp.name="101";sp.hasZ=true;sp.z=642.75;sp.code="BM";sp.e=46.7003;sp.n=24.7007;
            a.store.points.add(sp);a.store.lines.add(polygon);a.store.lines.add(line);a.refreshAll();
            settle(root);a.map.getController().setZoom(17);a.map.getController().setCenter(new GeoPoint(24.7011,46.7012));settle(root);
            String before=a.store.csv();int linesBefore=a.store.lines.size();
            View labels=root.findViewWithTag("map-element-labels"),files=root.findViewWithTag("map-view-files");
            assertTrue(labels.isShown());int[] lx=new int[2],fx=new int[2];labels.getLocationInWindow(lx);files.getLocationInWindow(fx);
            assertEquals(lx[0],fx[0]);assertTrue(lx[1]+labels.getHeight()<fx[1]);
            choose(labels,a.elementLabelMenu,ElementLabelChoices.Group.POLYGONS,ElementLabelMode.NAME_AREA);shot(root,null,null);
            assertEquals(a.displayedElementLabels().toString(),1,a.displayedElementLabels().size());
            assertTrue(a.displayedElementLabels().get(0).startsWith("القطعة الشمالية\n"));
            assertTrue(a.displayedElementLabels().get(0).endsWith("متر مربع"));assertFalse(a.displayedElementLabels().get(0).contains("NOT_A_NAME"));
            labels.performClick();idle();assertTrue(a.elementLabelMenu.bounds.top>=a.mapHeaderBottom());shot(root,a.elementLabelMenu,"project-menu");
            expand(a.elementLabelMenu,ElementLabelChoices.Group.POINTS);shot(root,a.elementLabelMenu,"project-points-menu");
            assertCentered(a.elementLabelMenu,"POINTS",3,"٣");
            pick(a.elementLabelMenu,ElementLabelChoices.Group.POINTS,ElementLabelChoices.Point.NAME_Z);
            assertEquals(List.of("101","642.75"),ElementLabelChoices.read(a.store.prefs,ElementLabelMode.PROJECT).points.parts(sp,a.store.prefs));
            sp.hasZ=false;assertEquals(List.of("101"),ElementLabelChoices.Point.NAME_Z.parts(sp,a.store.prefs));sp.hasZ=true;
            expand(a.elementLabelMenu,ElementLabelChoices.Group.POINTS);
            assertNull(a.elementLabelMenu.popup.getContentView().findViewWithTag("element-option-LINES-AREA"));
            pick(a.elementLabelMenu,ElementLabelChoices.Group.POINTS,ElementLabelChoices.Point.NAME_Z_CODE);
            set(a.elementLabelMenu,ElementLabelChoices.Group.LINES,ElementLabelMode.NAME);
            a.elementLabelMenu.close();idle();shot(root,null,"project-import-name");
            assertTrue(a.displayedElementLabels().contains("طريق الخدمة"));
            choose(labels,a.elementLabelMenu,ElementLabelChoices.Group.LINES,ElementLabelMode.NAME_LENGTH);
            shot(root,null,"project-name-length");
            assertTrue(a.displayedElementLabels().toString(),a.displayedElementLabels().stream().anyMatch(x->x.startsWith("طريق الخدمة\n")&&x.endsWith(" م")));
            assertTrue(labels.performClick());idle();expand(a.elementLabelMenu,ElementLabelChoices.Group.LINES);
            View linesPanel=a.elementLabelMenu.submenu.getContentView();
            assertNull(linesPanel.findViewWithTag("element-option-LINES-AREA"));assertNull(linesPanel.findViewWithTag("element-submenu-POINTS"));
            assertCentered(a.elementLabelMenu,"LINES",3,"٣");
            assertTrue(linesPanel.findViewWithTag("element-option-LINES-NAME_LENGTH").isSelected());
            shot(root,a.elementLabelMenu,"project-lines-floating");
            var main=a.elementLabelMenu.popup;a.elementLabelMenu.submenu.dismiss();idle();
            assertSame(main,a.elementLabelMenu.popup);assertNull(a.elementLabelMenu.submenu);
            Rect fixed=new Rect(a.elementLabelMenu.mainBounds);
            expand(a.elementLabelMenu,ElementLabelChoices.Group.POLYGONS);
            assertSame(main,a.elementLabelMenu.popup);assertEquals(fixed,a.elementLabelMenu.mainBounds);
            a.elementLabelMenu.submenu.dismiss();idle();assertEquals(fixed,a.elementLabelMenu.bounds);
            shot(root,a.elementLabelMenu,"project-lines-closed");a.elementLabelMenu.close();idle();
            choose(labels,a.elementLabelMenu,ElementLabelChoices.Group.LINES,ElementLabelMode.LENGTH);
            choose(labels,a.elementLabelMenu,ElementLabelChoices.Group.POLYGONS,ElementLabelMode.LENGTH);shot(root,null,"project-length");
            assertEquals(a.displayedElementLabels().toString(),2,a.displayedElementLabels().size());
            assertTrue(a.displayedElementLabels().stream().anyMatch(x->x.startsWith("المحيط:")));
            a.store.hidden.add("route");shot(root,null,null);assertEquals(1,a.displayedElementLabels().size());a.store.hidden.remove("route");
            choose(labels,a.elementLabelMenu,ElementLabelChoices.Group.LINES,ElementLabelMode.HIDE);
            choose(labels,a.elementLabelMenu,ElementLabelChoices.Group.POLYGONS,ElementLabelMode.HIDE);shot(root,null,null);assertTrue(a.displayedElementLabels().isEmpty());
            assertEquals(ElementLabelChoices.Point.NAME_Z_CODE,ElementLabelChoices.read(a.store.prefs,ElementLabelMode.PROJECT).points);
            assertEquals(ElementLabelChoices.Point.NAME,ElementLabelChoices.read(a.store.prefs,ElementLabelMode.PREVIEW).points);
            assertEquals(before,a.store.csv());assertEquals(linesBefore,a.store.lines.size());
        }
    }
    @Test public void viewOnlyMeasuresRealGeometryAndKeepsSourceNameAndCache()throws Exception{
        setup("en");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();settle(a.getWindow().getDecorView());
            KmzViewLibrary lib=new KmzViewLibrary(a.getNoBackupFilesDir());
            String key=lib.save("sample-labels.kmz",KmzGeometry.read(XML)).info.key;
            File data=new File(a.getNoBackupFilesDir(),"kmz-views-v1/"+key+".view");byte[] before=Files.readAllBytes(data.toPath());
            String project=a.store.csv();KmzViewLibrary.Scene scene=lib.read(key);
            KmzViewerUi viewer=new KmzViewerUi(a);Method open=KmzViewerUi.class.getDeclaredMethod("open",KmzViewLibrary.Scene.class);open.setAccessible(true);open.invoke(viewer,scene);
            Dialog dialog=ShadowDialog.getLatestDialog();View root=dialog.getWindow().getDecorView();settle(root);
            KmzPreviewMap map=root.findViewWithTag("kmz-survey-map");map.reset();idle();shot(root,null,null);
            assertEquals(List.of("1,487.260 m²"),map.displayedLabels());
            View button=root.findViewWithTag("kmz-element-labels");assertTrue(button.isShown());
            int[] b=new int[2], z=new int[2];button.getLocationInWindow(b);root.findViewWithTag("kmz-zoom-out").getLocationInWindow(z);assertTrue(b[0]>z[0]);
            button.performClick();idle();shot(root,viewer.previewLabels,"preview-menu");
            set(viewer.previewLabels,ElementLabelChoices.Group.POLYGONS,ElementLabelMode.NAME_AREA);
            set(viewer.previewLabels,ElementLabelChoices.Group.LINES,ElementLabelMode.NAME);
            set(viewer.previewLabels,ElementLabelChoices.Group.POINTS,ElementLabelChoices.Point.NAME_Z_CODE);
            viewer.previewLabels.close();idle();shot(root,null,"preview-name-area");
            String polygonName=map.displayedLabels().stream().filter(x->x.startsWith("North parcel\n")).findFirst().orElseThrow(()->new AssertionError(map.displayedLabels().toString()));
            assertEquals(String.format(Locale.US,"North parcel\n%,.2f m²",scene.features.get(0).area),polygonName);
            assertTrue(map.displayedLabels().contains("Access line"));assertTrue(map.displayedLabels().toString(),map.displayedLabels().contains("1,487.260 m²\n62.70\nBM"));noOverlap(map);
            choose(button,viewer.previewLabels,ElementLabelChoices.Group.POINTS,ElementLabelChoices.Point.NAME_Z);shot(root,null,"preview-name-elevation");
            assertTrue(map.displayedLabels().toString(),map.displayedLabels().contains("1,487.260 m²\n62.70"));
            choose(button,viewer.previewLabels,ElementLabelChoices.Group.POLYGONS,ElementLabelMode.LENGTH);
            choose(button,viewer.previewLabels,ElementLabelChoices.Group.LINES,ElementLabelMode.NAME_LENGTH);shot(root,null,"preview-name-length");
            assertTrue(map.displayedLabels().toString(),map.displayedLabels().contains(String.format(Locale.US,"Access line\n%,.2f m",scene.features.get(1).length)));
            assertTrue(button.performClick());idle();expand(viewer.previewLabels,ElementLabelChoices.Group.LINES);
            assertCentered(viewer.previewLabels,"LINES",3,"3");
            shot(root,viewer.previewLabels,"preview-lines-numbered");viewer.previewLabels.close();idle();
            choose(button,viewer.previewLabels,ElementLabelChoices.Group.LINES,ElementLabelMode.LENGTH);shot(root,null,"preview-length");
            assertTrue(map.displayedLabels().toString(),map.displayedLabels().contains(String.format(Locale.US,"%,.2f m perimeter",scene.features.get(0).length)));
            assertTrue(map.displayedLabels().toString(),map.displayedLabels().contains(String.format(Locale.US,"%,.2f m",scene.features.get(1).length)));
            choose(button,viewer.previewLabels,ElementLabelChoices.Group.LINES,ElementLabelMode.HIDE);shot(root,null,null);
            assertFalse(map.displayedLabels().contains("Access line"));assertEquals(2,map.displayedLabels().size());
            assertFalse(a.store.prefs.contains(ElementLabelMode.PROJECT));assertArrayEquals(before,Files.readAllBytes(data.toPath()));assertEquals(project,a.store.csv());
            viewer.close();idle();open.invoke(viewer,scene);assertEquals(ElementLabelMode.HIDE,ElementLabelChoices.read(a.store.prefs,ElementLabelMode.PREVIEW).lines);viewer.close();
        }
    }
    @Test @Config(qualifiers="w320dp-h580dp-xxhdpi") public void compactLargeTextMenuStaysInsideMapAndReachesHide(){
        setup("en");RuntimeEnvironment.setFontScale(1.65f);
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();View root=a.getWindow().getDecorView();
            Store.SPoint marker=new Store.SPoint();marker.crs="GEO";marker.e=46.7;marker.n=24.7;marker.name="12";a.store.points.add(marker);a.refreshAll();settle(root,960,1740);
            View button=root.findViewWithTag("map-element-labels");
            assertTrue("label tile bounds="+button.getTop()+","+button.getHeight()+"; rail top="+a.cad.undoRedoBox.getTop()+"; header bottom="+a.mapHeaderBottom(),button.isShown());
            assertTrue(button.performClick());idle();ElementLabelMenu menu=a.elementLabelMenu;assertNotNull(menu.popup);
            assertTrue(menu.bounds.top>=a.mapHeaderBottom());assertTrue(menu.bounds.bottom<a.cad.bar.getTop());
            assertTrue(menu.bounds.left>=0 && menu.bounds.right<=960);
            expand(menu,ElementLabelChoices.Group.POLYGONS);
            assertTrue(menu.submenuBounds.top>=a.mapHeaderBottom());assertTrue(menu.submenuBounds.bottom<a.cad.bar.getTop());
            View panel=layoutPopup(menu.submenu);
            android.widget.ScrollView scroll=(android.widget.ScrollView)((ViewGroup)panel).getChildAt(0);
            if(scroll.canScrollVertically(1)){scroll.scrollTo(0,scroll.getChildAt(0).getHeight());assertTrue(scroll.getScrollY()>0);}
            View hide=panel.findViewWithTag("element-option-POLYGONS-HIDE");android.graphics.Rect box=new Rect();hide.getDrawingRect(box);scroll.offsetDescendantRectToMyCoords(hide,box);
            assertTrue(box.bottom-scroll.getScrollY()<=scroll.getHeight());
            pick(menu,ElementLabelChoices.Group.POLYGONS,ElementLabelMode.HIDE);assertNotNull(menu.popup);
        }
    }
    @Test public void invalidPolygonIsNotGivenAnAreaAndAnchorAvoidsAHole(){
        List<double[]> outer=List.of(new double[]{0,0},new double[]{0,1},new double[]{1,1},new double[]{1,0});
        List<double[]> hole=List.of(new double[]{.4,.4},new double[]{.4,.6},new double[]{.6,.6},new double[]{.6,.4});
        GeoPoint p=ElementLabelGeometry.interior(outer,List.of(hole));assertNotNull(p);assertFalse(p.getLatitude()>.4&&p.getLatitude()<.6&&p.getLongitude()>.4&&p.getLongitude()<.6);
        List<double[]> bow=List.of(outer.get(0),outer.get(2),outer.get(1),outer.get(3));assertNull(ElementLabelGeometry.interior(bow,List.of()));
    }
    private static void noOverlap(KmzPreviewMap map){List<Rect> boxes=map.displayedLabelBounds();for(int i=0;i<boxes.size();i++)for(int j=i+1;j<boxes.size();j++)assertFalse(Rect.intersects(boxes.get(i),boxes.get(j)));}
    private static void setup(String lang){RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang",lang).putString("map","nomap").putString("theme","dark").putBoolean("grid",false).commit();}
    private static void choose(View button,ElementLabelMenu menu,ElementLabelChoices.Group group,Enum<?> mode){assertTrue(button.performClick());idle();set(menu,group,mode);menu.close();idle();}
    private static void set(ElementLabelMenu menu,ElementLabelChoices.Group group,Enum<?> mode){expand(menu,group);pick(menu,group,mode);}
    private static View layoutPopup(android.widget.PopupWindow popup){
        assertNotNull(popup);View view=popup.getContentView();int w=popup.getWidth(),h=popup.getHeight();
        view.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));view.layout(0,0,w,h);return view;
    }
    private static void expand(ElementLabelMenu menu,ElementLabelChoices.Group group){
        Rect before=new Rect(menu.mainBounds);var parent=menu.popup;View view=layoutPopup(parent);
        android.widget.ScrollView scroll=(android.widget.ScrollView)((ViewGroup)view).getChildAt(0);
        View selector=view.findViewWithTag("element-group-"+group.name());assertNotNull(selector);
        if(selector.getBottom()>scroll.getScrollY()+scroll.getHeight())scroll.scrollTo(0,selector.getBottom()-scroll.getHeight());
        assertTrue(selector.performClick());idle();assertNotNull(menu.submenu);assertSame(parent,menu.popup);assertEquals(before,menu.mainBounds);
        assertTrue(menu.bounds.contains(menu.mainBounds));assertTrue(menu.bounds.contains(menu.submenuBounds));
        assertTrue(menu.submenu.getContentView().findViewWithTag("element-submenu-"+group.name())!=null);
    }
    private static void pick(ElementLabelMenu menu,ElementLabelChoices.Group group,Enum<?> mode){
        var parent=menu.popup;Rect fixed=new Rect(menu.mainBounds);assertNotNull(menu.submenu);
        assertTrue(menu.submenu.getContentView().findViewWithTag("element-option-"+group.name()+"-"+mode.name()).performClick());idle();
        assertSame(parent,menu.popup);assertNull(menu.submenu);assertEquals(fixed,menu.bounds);
    }
    private static void assertCentered(ElementLabelMenu menu,String group,int index,String digit){
        View badge=layoutPopup(menu.submenu).findViewWithTag("element-rank-"+group+"-"+index);assertNotNull(badge);
        View row=(View)badge.getParent();assertTrue(row.getContentDescription().toString().startsWith(digit+". "));
        int w=badge.getWidth(),h=badge.getHeight();assertEquals(w,h);
        Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);badge.draw(new Canvas(bitmap));
        int l=w,t=h,r=-1,b=-1;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int px=bitmap.getPixel(x,y);
            if(Color.red(px)>100&&Color.green(px)>150&&Color.blue(px)>210){l=Math.min(l,x);t=Math.min(t,y);r=Math.max(r,x);b=Math.max(b,y);}
        }
        bitmap.recycle();assertTrue(r>=l&&b>=t);
        assertEquals((w-1)/2f,(l+r)/2f,1.5f);assertEquals((h-1)/2f,(t+b)/2f,1.5f);
    }
    private static void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
    private static void settle(View v){settle(v,1080,2280);}
    private static void settle(View v,int w,int h){for(int i=0;i<4;i++){v.forceLayout();v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();idle();}}
    private static void shot(View root,ElementLabelMenu menu,String name)throws Exception{
        settle(root);Bitmap b=Bitmap.createBitmap(1080,2280,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);root.draw(c);
        if(menu!=null){ drawPopup(c,menu.popup);if(menu.submenu!=null)drawPopup(c,menu.submenu); }
        String dir=System.getenv("BPLUS_LABEL_PROOF_DIR");if(dir!=null&&name!=null)try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));}
        b.recycle();
    }    private static void drawPopup(Canvas c,android.widget.PopupWindow popup){
        View pane=layoutPopup(popup);View wr=pane.getRootView();WindowManager.LayoutParams w=(WindowManager.LayoutParams)wr.getLayoutParams();
        assertTrue(w.x>=0);assertTrue(w.y>=0);assertTrue(w.x+popup.getWidth()<=1080);assertTrue(w.y+popup.getHeight()<=2280);
        c.save();c.translate(w.x,w.y);pane.draw(c);c.restore();
    }

}
