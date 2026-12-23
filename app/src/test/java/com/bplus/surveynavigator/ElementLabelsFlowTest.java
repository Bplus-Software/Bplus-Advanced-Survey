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
            // Keep the name without covering a point exactly on the midpoint.
            Store.SPoint blocker=new Store.SPoint();blocker.crs="GEO";blocker.name="390";
            blocker.e=46.7;blocker.n=24.7;a.store.points.add(blocker);a.refreshAll();shot(root,null,null);
            assertEquals(List.of("Service road"),a.displayedElementLabels());
            Point clipped=a.displayedLineLeaderTips().get(0);
            assertTrue(Math.hypot(clipped.x-x,clipped.y-y)>15);
            assertTrue(Math.hypot(clipped.x-x,clipped.y-y)<45);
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
        b.eraseColor(Color.TRANSPARENT);
        labels.start(900,850,List.of(new Rect(385,300,515,403),new Rect(385,467,515,560)));
        labels.marker(450,425,17);
        labels.drawFeature(c,"Access line",450,425,geom,null,color);
        assertEquals(List.of("Access line"),labels.names());
        Point clipped=labels.leaderTips().get(0);
        assertTrue(Math.hypot(clipped.x-450,clipped.y-425)<45);
        for(int py=408;py<=442;py++)for(int px=433;px<=467;px++)assertEquals(0,b.getPixel(px,py));
        labels.start(900,850,List.of(new Rect(440,415,460,435),new Rect(385,300,515,403),new Rect(385,467,515,560)));
        labels.drawFeature(c,"Access line",450,425,geom,null,color);assertTrue(labels.names().isEmpty());
        b.recycle();
    }
    @Test public void denseShortLeadersAtSameZoomOnProjectAndViewOnly() throws Exception{
        setup("ar");
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();View root=a.getWindow().getDecorView();settle(root);
            a.store.prefs.edit().putBoolean("ptColorAuto",false).putInt("ptColor",0xffdd792e).apply();
            double zoom=17.; GeoPoint center=new GeoPoint(24.7,46.7);
            a.map.getController().setZoom(zoom);a.map.getController().setCenter(center);shot(root,null,null);
            var pr=a.map.getProjection();Point o=pr.toPixels(center,null);
            int x1=o.x-180,y1=o.y-95,x2=o.x+190,y2=o.y+190;
            GeoPoint m1=new GeoPoint(pr.fromPixels(x1,y1)),m2=new GeoPoint(pr.fromPixels(x2,y2));
            String[] names={"شارع النخيل","الممر"};
            int[][][] vertices={{{x1,y1-415},{x1,y1},{x1,y1+415}},{{x2,y2-397},{x2,y2},{x2,y2+397}},
                {{o.x-385,o.y-420},{o.x-285,o.y-285},{o.x-198,o.y-200},{o.x+25,o.y+30},{o.x+192,o.y+72},{o.x+355,o.y+114}},
                {{o.x-390,o.y-147},{o.x-262,o.y+7},{o.x-135,o.y+170},{o.x-58,o.y+302},{o.x+154,o.y+468},{o.x+374,o.y+556}},
                {{o.x-384,o.y+268},{o.x-169,o.y+332},{o.x+36,o.y+417},{o.x+174,o.y+492},{o.x+350,o.y+654}},
                {{o.x-359,o.y-490},{o.x-75,o.y-461},{o.x+77,o.y-376},{o.x+187,o.y-323},{o.x+350,o.y-267}}};
            StringBuilder doc=new StringBuilder("<kml><Document>");
            for(int i0=0;i0<vertices.length;i0++){
                Store.SLine line=new Store.SLine();line.crs="GEO";line.layer="qa";line.colorRgb=0x91d275;
                if(i0<2)line.sourceName=names[i0];
                doc.append("<Placemark><name>").append(line.sourceName).append("</name><LineString><coordinates>");
                for(int[] xy:vertices[i0]){
                    var geo=pr.fromPixels(xy[0],xy[1]);line.pts.add(new double[]{geo.getLongitude(),geo.getLatitude()});
                    doc.append(geo.getLongitude()).append(',').append(geo.getLatitude()).append(' ');
                }
                doc.append("</coordinates></LineString></Placemark>");a.store.lines.add(line);
            }
            List<Point> markers=new ArrayList<>(List.of(new Point(x1,y1),new Point(x1,y1-55),new Point(x1,y1+56),
                new Point(x2,y2-55),new Point(x2,y2+56)));
            Random deterministic=new Random(198);
            for(int[][] path:vertices)for(int j=1;j<path.length;j++){
                int[] p=path[j-1],q=path[j];int steps=Math.max(1,(int)(Math.hypot(q[0]-p[0],q[1]-p[1])/18));
                for(int k=0;k<steps;k++){
                    int x=p[0]+(q[0]-p[0])*k/steps+deterministic.nextInt(23)-11;
                    int y=p[1]+(q[1]-p[1])*k/steps+deterministic.nextInt(17)-8;
                    // Two narrow pockets, not a blank map: leave blockers immediately above and below both midpoints.
                    if((Math.abs(x-x1)<208&&Math.abs(y-y1)<39)||(Math.abs(x-x2)<142&&Math.abs(y-y2)<39))continue;
                    markers.add(new Point(x,y));
                }
            }
            assertTrue("dense fixture: "+markers.size(),markers.size()>=198);
            for(int i0=0;i0<markers.size();i0++){
                Point xy=markers.get(i0);var geo=pr.fromPixels(xy.x,xy.y);Store.SPoint p=new Store.SPoint();
                p.name="QA"+i0;p.crs="GEO";p.n=geo.getLatitude();p.e=geo.getLongitude();a.store.points.add(p);
                doc.append("<Placemark><name>").append(p.name).append("</name><Point><coordinates>")
                    .append(p.e).append(',').append(p.n).append("</coordinates></Point></Placemark>");
            }
            doc.append("</Document></kml>");
            for(String mode:new String[]{ElementLabelMode.PROJECT,ElementLabelMode.PREVIEW}){
                ElementLabelChoices.save(a.store.prefs,mode,ElementLabelChoices.Group.LINES,ElementLabelMode.NAME);
                ElementLabelChoices.save(a.store.prefs,mode,ElementLabelChoices.Group.POINTS,ElementLabelChoices.Point.HIDE);
            }
            String data=a.store.csv();a.refreshAll();idle();a.map.getController().setZoom(zoom);a.map.getController().setCenter(center);
            shot(root,null,"073-project-dense-short-leaders");assertEquals(zoom,a.map.getZoomLevelDouble(),.01);
            assertEquals(List.of(names),a.displayedElementLabels());
            assertDenseTips(a.map.getProjection().toPixels(m1,null),a.map.getProjection().toPixels(m2,null),a.displayedLineLeaderTips());
            KmzViewLibrary lib=new KmzViewLibrary(a.getNoBackupFilesDir());
            String key=lib.save("اختبار داخلي.kml",KmzGeometry.read(doc.toString())).info.key;
            File file=new File(a.getNoBackupFilesDir(),"kmz-views-v1/"+key+".view");byte[] saved=Files.readAllBytes(file.toPath());
            KmzViewerUi viewer=new KmzViewerUi(a);Method open=KmzViewerUi.class.getDeclaredMethod("open",KmzViewLibrary.Scene.class);
            open.setAccessible(true);open.invoke(viewer,lib.read(key));
            View preview=ShadowDialog.getLatestDialog().getWindow().getDecorView();settle(preview);
            KmzPreviewMap kmz=preview.findViewWithTag("kmz-survey-map");kmz.getController().setZoom(zoom);kmz.getController().setCenter(center);
            shot(preview,null,"073-view-only-dense-short-leaders");assertEquals(zoom,kmz.getZoomLevelDouble(),.01);
            assertEquals(List.of(names),kmz.displayedLabels());
            assertDenseTips(kmz.getProjection().toPixels(m1,null),kmz.getProjection().toPixels(m2,null),kmz.displayedLineLeaderTips());
            viewer.close();assertEquals(data,a.store.csv());assertEquals(vertices.length,a.store.lines.size());
            assertArrayEquals(saved,Files.readAllBytes(file.toPath()));
        }
    }
    private static void assertDenseTips(Point a,Point b,List<Point> tips){
        assertEquals(tips.toString(),2,tips.size());
        Point near=tips.get(0),exact=tips.get(1);
        double gap=Math.hypot(near.x-a.x,near.y-a.y);
        assertTrue("blocked midpoint="+a+", tip="+near,gap>18&&gap<46);
        assertEquals(b.x,exact.x,2);assertEquals(b.y,exact.y,2);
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
