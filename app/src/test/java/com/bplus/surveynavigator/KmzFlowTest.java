package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.database.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class KmzFlowTest {
    public static final class Source extends ContentProvider {
        File data; String displayName="site-42.KMZ";
        public boolean onCreate(){return true;}
        public String getType(Uri u){return "application/octet-stream";}
        public Cursor query(Uri u,String[] p,String s,String[] v,String o){
            MatrixCursor c=new MatrixCursor(new String[]{"_display_name"}); c.addRow(new Object[]{displayName});return c;
        }
        public ParcelFileDescriptor openFile(Uri u,String m)throws FileNotFoundException{return ParcelFileDescriptor.open(data,ParcelFileDescriptor.MODE_READ_ONLY);}
        public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
        public Uri insert(Uri u,ContentValues c){throw new UnsupportedOperationException();}
        public int update(Uri u,ContentValues c,String s,String[] a){throw new UnsupportedOperationException();}
    }
    private static final Uri OPAQUE=Uri.parse("content://kmz-fixture/document/42");
    private static void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
    private static TextView find(View root,String s){
        if(root instanceof TextView&&((TextView)root).getText().toString().contains(s))return (TextView)root;
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){
            TextView v=find(((ViewGroup)root).getChildAt(i),s);if(v!=null)return v;
        }return null;
    }
    private static String contents(View root){
        if(root instanceof TextView)return ((TextView)root).getText().toString();
        StringBuilder out=new StringBuilder();
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++)out.append(contents(((ViewGroup)root).getChildAt(i))).append('|');
        return out.toString();
    }
    private static View await(String text) throws Exception {
        for(int i=0;i<180;i++){
            idle();Dialog dlg=ShadowDialog.getLatestDialog();
            if(dlg!=null&&dlg.isShowing()){
                View root=dlg.getWindow().getDecorView();if(find(root,text)!=null)return root;
            }Thread.sleep(20);
        }
        Dialog dlg=ShadowDialog.getLatestDialog();
        throw new AssertionError("Missing UI: "+text+"; latest="+(dlg==null ? "none" : contents(dlg.getWindow().getDecorView())));
    }
    static void shot(View root,String name)throws Exception{
        String dir=System.getenv("BPLUS_KMZ_PROOF_DIR");
        int w=1080,h=2280;
        for(int i=0;i<3;i++){
            root.forceLayout();root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
            root.layout(0,0,w,h);root.getViewTreeObserver().dispatchOnPreDraw();idle();
        }
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));
        if(dir!=null)try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));}b.recycle();
    }
    private static void tap(View v) {
        assertNotNull(v);while(!v.isClickable()&&v.getParent() instanceof View)v=(View)v.getParent();assertTrue(v.performClick());idle();
    }
    private static boolean ourApp(Intent i){
        PackageManager pm=RuntimeEnvironment.getApplication().getPackageManager();
        return pm.queryIntentActivities(i,PackageManager.MATCH_DEFAULT_ONLY).stream().anyMatch(r->"com.bplus.advancedsurvey".equals(r.activityInfo.packageName));
    }
    @Test public void resolverRegistersSpecificViewAndShareButNotGenericArchives(){
        assertTrue(ourApp(new Intent(Intent.ACTION_VIEW).setDataAndType(OPAQUE,KmzImport.MIME)));
        assertTrue(ourApp(new Intent(Intent.ACTION_SEND).setType(KmzImport.MIME).putExtra(Intent.EXTRA_STREAM,OPAQUE)));
        assertTrue(ourApp(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://kmz-fixture/site.42.KMZ"),"application/zip")));
        assertFalse(ourApp(new Intent(Intent.ACTION_VIEW).setDataAndType(OPAQUE,"application/zip")));
        assertFalse(ourApp(new Intent(Intent.ACTION_SEND).setType("application/zip")));
    }
    @Test public void hybridStyleUsesRealSurveyMapPipelineWithoutTheProjectOverlay() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","en").putString("theme","dark").putString("map","nomap").commit();
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();var originalZoom=a.map.getZoomLevelDouble();var originalCenter=a.map.getMapCenter();
            a.store.prefs.edit().putString("map","hybrid").commit(); // main map stays offline; exercise preview style separately
            byte[] source=KmzImportTest.archive("doc.kml",KmzImportTest.KML);Source provider=new Source();
            provider.data=new File(a.getCacheDir(),"synthetic-hybrid.kmz");Files.write(provider.data.toPath(),source);
            ProviderInfo info=new ProviderInfo();info.authority=OPAQUE.getAuthority();provider.attachInfo(a,info);
            ShadowContentResolver.registerProviderInternal(info.authority,provider);
            Shadows.shadowOf(a.getContentResolver()).registerInputStreamSupplier(OPAQUE,()->new ByteArrayInputStream(source));
            a.onNewIntent(new Intent(Intent.ACTION_VIEW).setDataAndType(OPAQUE,KmzImport.MIME));
            View rv=await("Open KMZ");tap(find(rv,"View only"));View root=await("Close view");
            KmzPreviewMap kmz=root.findViewWithTag("kmz-survey-map");assertNotNull(kmz);assertNotSame(a.map,kmz);
            assertEquals("EsriWorldImagery",kmz.getTileProvider().getTileSource().name());
            assertTrue(kmz.getOverlayManager().getTilesOverlay().isEnabled());
            assertEquals(3,kmz.getOverlays().size()); // basemap labels, file geometry, foreground GPS marker
            assertFalse(kmz.getOverlays().contains(a.map.getOverlays().get(0)));
            // A local, deterministic tile image for visual testing. Never fetch a test location from a map provider.
            Bitmap tile=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);Canvas background=new Canvas(tile);background.drawColor(0xff36453b);
            Paint paint=new Paint();paint.setColor(0xff687460);paint.setStrokeWidth(4);
            for(int x=0;x<256;x+=64)background.drawLine(x,0,x,256,paint);
            for(int y=0;y<256;y+=64)background.drawLine(0,y,256,y,paint);
            org.osmdroid.tileprovider.MapTileProviderBase real=kmz.getTileProvider();
            kmz.setTileProvider(new org.osmdroid.tileprovider.MapTileProviderBase(MainActivity.surveyBaseTileSource("hybrid")){
                public android.graphics.drawable.Drawable getMapTile(long index){return new android.graphics.drawable.BitmapDrawable(a.getResources(),tile);}
                public int getMinimumZoomLevel(){return 0;}public int getMaximumZoomLevel(){return 22;}
                public org.osmdroid.tileprovider.modules.IFilesystemCache getTileWriter(){return null;}public long getQueueSize(){return 0;}
            });real.detach();kmz.getOverlays().remove(0).onDetach(kmz);
            shot(root,"en-hybrid-fixture");
            android.graphics.Point xy=kmz.getProjection().toPixels(new org.osmdroid.util.GeoPoint(24.7,46.7),null);
            MotionEvent tap=MotionEvent.obtain(0,0,MotionEvent.ACTION_UP,xy.x,xy.y,0);
            try{assertTrue(kmz.getOverlays().get(0).onSingleTapConfirmed(tap,kmz));}finally{tap.recycle();}
            assertNotNull(find(root,"BM-42"));shot(root,"en-hybrid-fixture-selected");
            tap(find(root,"Close view"));assertEquals(originalZoom,a.map.getZoomLevelDouble(),0);assertEquals(originalCenter.getLatitude(),a.map.getMapCenter().getLatitude(),0);
            assertEquals(originalCenter.getLongitude(),a.map.getMapCenter().getLongitude(),0);
        }
    }
    @Test public void propertiesTapTargetsAndSavedData() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","ar").putString("theme","dark").putString("map","nomap").commit();
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();Importer.Result input=KmzGeometry.read(KmzPropertiesTest.FIXTURE);
            KmzViewLibrary library=new KmzViewLibrary(a.getNoBackupFilesDir());String key=library.save("fixture.kmz",input).info.key;
            KmzViewLibrary.Scene scene=library.read(key);
            assertEquals("1,487.260 m²",scene.features.get(0).source.name);
            assertEquals("REF",scene.features.get(0).source.fields.get(0).value);
            assertTrue(Double.isFinite(scene.features.get(2).area));
            assertEquals("  raw  ",scene.features.get(1).source.fields.get(0).value);
            String project=a.store.csv();
            KmzViewerUi viewer=new KmzViewerUi(a);Method open=KmzViewerUi.class.getDeclaredMethod("open",KmzViewLibrary.Scene.class);open.setAccessible(true);open.invoke(viewer,scene);
            View root=await("إغلاق العرض");shot(root,"ar-geometry-overview");
            KmzPreviewMap map=root.findViewWithTag("kmz-survey-map");
            tapCoordinate(map,.002,.002);assertNotNull(find(root,"خصائص النقطة"));assertNotNull(find(root,"1,487.260 m²"));assertNotNull(find(root,"0.0 m"));
            shot(root,"ar-properties-point");
            KmzPropertiesCard card=root.findViewWithTag("kmz-properties-card");assertEquals(View.VISIBLE,card.getVisibility());
            clickDescription(card,"إغلاق الخصائص");assertEquals(View.GONE,card.getVisibility());
            tapCoordinate(map,.0005,.003);assertNotNull(find(root,"خصائص الخط"));assertNotNull(find(root,"111.32 m"));assertNull(find(root,"المساحة الأفقية"));
            shot(root,"ar-properties-line");clickDescription(card,"إغلاق الخصائص");
            tapCoordinate(map,.003,.0005);assertNotNull(find(root,"خصائص الحدّ"));assertNotNull(find(root,"1,450 m²"));assertNotNull(find(root,"المساحة الأفقية"));
            shot(root,"ar-properties-polygon");clickDescription(card,"إغلاق الخصائص");
            tapCoordinate(map,.003,.003);assertEquals(View.GONE,card.getVisibility()); // within the hole, away from its edges
            assertEquals(project,a.store.csv());viewer.close();
        }
    }
    @Test public void closedLineAreaAndCrowdedNamesOnMap() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","ar").putString("theme","dark").putString("map","nomap").commit();
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();String xml="<kml><Document><Placemark><name>Closed sample</name><LineString><coordinates>0,0 .004,0 .004,.004 0,.004 0,0</coordinates></LineString></Placemark>"
                +"<Placemark><name>Open sample</name><LineString><coordinates>.001,.001 .002,.001</coordinates></LineString></Placemark>";
            for(int i=0;i<4;i++)xml+="<Placemark><name>Marker-"+i+"</name><Point><coordinates>"+(.002+ (i%2)*.00016)+","+(.002+(i/2)*.00010)+"</coordinates></Point></Placemark>";
            KmzViewLibrary library=new KmzViewLibrary(a.getNoBackupFilesDir());
            String key=library.save("synthetic.kmz",KmzGeometry.read(xml+"</Document></kml>")).info.key;
            KmzViewLibrary.Scene scene=library.read(key);String project=a.store.csv();
            assertTrue(scene.features.get(0).closedLine);assertTrue(Double.isFinite(scene.features.get(0).area));
            assertFalse(scene.features.get(1).closedLine);assertTrue(Double.isNaN(scene.features.get(1).area));
            KmzViewerUi viewer=new KmzViewerUi(a);Method open=KmzViewerUi.class.getDeclaredMethod("open",KmzViewLibrary.Scene.class);open.setAccessible(true);open.invoke(viewer,scene);
            View root=await("إغلاق العرض");shot(root,"ar-062-crowded");KmzPreviewMap map=root.findViewWithTag("kmz-survey-map");
            int crowded=map.displayedLabels().size();assertTrue(map.displayedLabels().toString(),crowded>0&&crowded<4);assertDisjoint(map);
            tapCoordinate(map,.004,.002);assertNotNull(find(root,"خصائص الخط المغلق"));assertNotNull(find(root,"المساحة الأفقية"));assertNotNull(find(root,"المحيط الأفقي"));shot(root,"ar-062-closed-line");
            KmzPropertiesCard card=root.findViewWithTag("kmz-properties-card");clickDescription(card,"إغلاق الخصائص");
            tapCoordinate(map,.001,.0015);assertNotNull(find(root,"الطول الأفقي"));assertNull(find(card,"المساحة الأفقية"));shot(root,"ar-062-open-line");clickDescription(card,"إغلاق الخصائص");
            map.getController().setCenter(new org.osmdroid.util.GeoPoint(.00205,.00208));map.changeZoom(8f);shot(root,"ar-062-zoomed");
            assertEquals(map.displayedLabels().toString(),4,map.displayedLabels().size());assertDisjoint(map);
            assertEquals(project,a.store.csv());viewer.close();
        }
    }
    private static void assertDisjoint(KmzPreviewMap map){
        var boxes=map.displayedLabelBounds();
        for(int i=0;i<boxes.size();i++)for(int j=i+1;j<boxes.size();j++)assertFalse(Rect.intersects(boxes.get(i),boxes.get(j)));
    }
    private static void clickDescription(View v,String desc){
        if(desc.contentEquals(v.getContentDescription()==null?"":v.getContentDescription())){tap(v);return;}
        if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++)clickDescription(group.getChildAt(i),desc);}
    }
    private static void tapCoordinate(KmzPreviewMap map,double lat,double lon){
        if(map.getWidth()==0){
            View root=map.getRootView();root.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2232,View.MeasureSpec.EXACTLY));
            root.layout(0,0,1080,2232);map.reset();idle();
        }
        Point xy=map.getProjection().toPixels(new org.osmdroid.util.GeoPoint(lat,lon),null);
        MotionEvent event=MotionEvent.obtain(0,0,MotionEvent.ACTION_UP,xy.x,xy.y,0);
        try{map.getOverlays().get(0).onSingleTapConfirmed(event,map);}finally{event.recycle();}
    }
    @Test public void independentReadersKeepMinimalCopiesAndUnsafeNamesCannotDeleteAnything() throws Exception {
        File root=RuntimeEnvironment.getApplication().getNoBackupFilesDir();
        KmzViewLibrary first=new KmzViewLibrary(root);
        Importer.Result r=Importer.parseKml(KmzImportTest.KML);
        String key=first.save("site.kmz",r).info.key;
        assertEquals(key,first.save("site.kmz",r).info.key);
        KmzViewLibrary second=new KmzViewLibrary(root);
        assertEquals(1,second.list().size());KmzViewLibrary.Scene data=second.read(key);
        assertEquals("site.kmz",data.info.name);assertEquals(46.7,data.points.get(0).e,0);assertFalse(data.points.get(0).hz);
        assertTrue(data.lines.get(0).closed);assertThrows(IOException.class,()->second.remove("../projects/example.json"));
        first.remove(key);assertTrue(second.list().isEmpty());assertThrows(IOException.class,()->second.read(key));
    }
    @Test public void externalOpenShareAndPickerUseSameGeometryReview()throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","ar").putString("theme","light").putString("map","nomap").commit();
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get(); byte[] source=KmzImportTest.archive("doc.kml",KmzImportTest.KML,"asset.png","inactive");
            Source provider=new Source();provider.data=new File(a.getCacheDir(),"original.kmz");Files.write(provider.data.toPath(),source);
            ProviderInfo info=new ProviderInfo();info.authority=OPAQUE.getAuthority();provider.attachInfo(a,info);
            ShadowContentResolver.registerProviderInternal(info.authority,provider);
            Shadows.shadowOf(a.getContentResolver()).registerInputStreamSupplier(OPAQUE,()->new ByteArrayInputStream(source));
            int p=a.store.points.size(),l=a.store.lines.size();
            Intent open=new Intent(Intent.ACTION_VIEW).setDataAndType(OPAQUE,KmzImport.MIME).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.onNewIntent(open);
            View review=await("فتح KMZ");assertNotNull(find(review,"site-42.KMZ"));assertNotNull(find(review,"WGS 84"));
            shot(review,"ar-external-open");assertEquals(p,a.store.points.size());assertEquals(l,a.store.lines.size());
            assertTrue(find(review,"إلغاء").performClick()); idle(); assertEquals(p,a.store.points.size());
            a.onNewIntent(new Intent(Intent.ACTION_SEND).setType(KmzImport.MIME).putExtra(Intent.EXTRA_STREAM,OPAQUE));
            review=await("فتح KMZ");assertTrue(find(review,"إلغاء").performClick());idle();
            Method picker=MainActivity.class.getDeclaredMethod("pickFile");picker.setAccessible(true);picker.invoke(a);
            ShadowActivity.IntentForResult req=Shadows.shadowOf(a).getNextStartedActivityForResult();assertEquals(Intent.ACTION_OPEN_DOCUMENT,req.intent.getAction());
            a.onActivityResult(req.requestCode,Activity.RESULT_OK,new Intent().setData(OPAQUE));
            review=await("فتح KMZ");assertTrue(find(review,"استيراد إلى المشروع الحالي").performClick());idle();
            assertEquals(p+1,a.store.points.size());assertEquals(l+1,a.store.lines.size());
            Store.SPoint point=a.store.points.get(p);assertEquals("BM-42",point.name);assertEquals(620,point.z,0);assertTrue(point.hasZ);
            assertEquals(Crs.geo().key,point.crs);assertTrue(a.store.lines.get(l).closed);assertEquals("Boundary",a.store.lines.get(l).sourceName);assertArrayEquals(source,Files.readAllBytes(provider.data.toPath()));
            assertTrue(a.store.save());Store reloaded=new Store(a);assertEquals(p+1,reloaded.points.size());assertEquals(l+1,reloaded.lines.size());assertEquals("Boundary",reloaded.lines.get(l).sourceName);
            String originalProject=a.store.csv();byte[] originalProjectFile=Files.readAllBytes(new File(new File(a.getFilesDir(),"projects"),a.store.currentId()+".json").toPath());
            a.onNewIntent(new Intent(Intent.ACTION_VIEW).setDataAndType(OPAQUE,KmzImport.MIME));
            review=await("فتح KMZ");assertTrue(find(review,"عرض فقط").performClick());idle();
            View map=await("إغلاق العرض");assertNotNull(find(map,"site-42.KMZ"));
            KmzPreviewMap geoMap=map.findViewWithTag("kmz-survey-map");assertNotNull(geoMap);assertNotSame(a.map,geoMap);
            assertFalse(geoMap.getOverlayManager().getTilesOverlay().isEnabled());
            assertNull(find(map,"BM-42"));shot(map,"ar-view-only");assertTrue(geoMap.displayedLabels().contains("BM-42"));
            assertEquals(originalProject,a.store.csv());assertTrue(find(map,"إغلاق العرض").performClick());idle();
            assertArrayEquals(originalProjectFile,Files.readAllBytes(new File(new File(a.getFilesDir(),"projects"),a.store.currentId()+".json").toPath()));
            assertArrayEquals(source,Files.readAllBytes(provider.data.toPath()));
            KmzViewLibrary library=new KmzViewLibrary(a.getNoBackupFilesDir());
            assertEquals(1,library.list().size());assertEquals(1,library.list().get(0).points);assertEquals(1,library.list().get(0).lines);
            // Revoking provider access must not affect the in-app list or its portable offline geometry.
            Shadows.shadowOf(a.getContentResolver()).registerInputStreamSupplier(OPAQUE,()->{throw new SecurityException("expired grant");});
            View shortcut=a.getWindow().getDecorView().findViewWithTag("map-view-files");tap(shortcut);
            View list=await("اختيار ملف للعرض");assertNotNull(find(list,"site-42.KMZ"));shot(list,"ar-view-library");tap(find(list,"site-42.KMZ"));
            map=await("إغلاق العرض");assertNotNull(find(map,"site-42.KMZ"));tap(find(map,"إغلاق العرض"));
            tap(shortcut);list=await("اختيار ملف للعرض");tap(find(list,"⋯"));
            View confirm=await("إزالة من القائمة");tap(find(confirm,"إزالة من القائمة"));
            await("لا توجد معاينات محفوظة بعد");assertTrue(library.list().isEmpty());
            assertArrayEquals(source,Files.readAllBytes(provider.data.toPath()));assertEquals(originalProject,a.store.csv());
            assertArrayEquals(originalProjectFile,Files.readAllBytes(new File(new File(a.getFilesDir(),"projects"),a.store.currentId()+".json").toPath()));
            // Choosing a file from the library goes directly to view-only, never to an import confirmation.
            list=await("اختيار ملف للعرض");tap(find(list,"اختيار ملف للعرض"));
            ShadowActivity.IntentForResult viewPicker=Shadows.shadowOf(a).getNextStartedActivityForResult();
            assertEquals(Intent.ACTION_OPEN_DOCUMENT,viewPicker.intent.getAction());assertNotEquals(req.requestCode,viewPicker.requestCode);
            assertEquals(0,viewPicker.intent.getFlags() & (Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION));
            Shadows.shadowOf(a.getContentResolver()).registerInputStreamSupplier(OPAQUE,()->new ByteArrayInputStream(source));
            a.onActivityResult(viewPicker.requestCode,Activity.RESULT_OK,new Intent().setData(OPAQUE));
            map=await("إغلاق العرض");tap(find(map,"إغلاق العرض"));
            assertEquals(1,library.list().size());assertEquals(originalProject,a.store.csv());
        }
    }
    @Test public void fitAndPreviewFollowOperateOnSeparateCameras() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","en").putString("theme","dark").putString("map","nomap").putBoolean("autoCountry",false).commit();
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION);
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=ctl.get();View main=a.getWindow().getDecorView();
            Store.SPoint anchor=new Store.SPoint();anchor.e=2;anchor.n=1;anchor.crs=Crs.geo().key;anchor.name="Anchor";a.store.points.add(anchor);a.refreshAll();shot(main,"en-main-before");
            View mainFit=main.findViewWithTag("map-fit-work");assertFalse("startup auto-center does not claim a manual fit",mainFit.isSelected());tap(mainFit);shot(main,"en-main-fit-framed");assertTrue("main framed",mainFit.isSelected());
            a.map.getController().setCenter(new org.osmdroid.util.GeoPoint(1.02,2.02));shot(main,"en-main-fit-away");assertFalse("main away",mainFit.isSelected());
            var originalCenter=a.map.getMapCenter();double originalZoom=a.map.getZoomLevelDouble();
            String csv=a.store.csv();
            Importer.Result scene=KmzGeometry.read("<kml><Placemark><LineString><coordinates>2.000,1.000 2.003,1.000 2.003,1.002 2.000,1.000</coordinates></LineString></Placemark></kml>");
            KmzViewerUi viewer = new KmzViewerUi(a);var field=MainActivity.class.getDeclaredField("kmzViewer");field.setAccessible(true);field.set(a,viewer);
            viewer.saveAndOpen("sample-follow.kmz",scene);View root=await("Close view");shot(root,"en-preview-initial");
            KmzPreviewMap map=root.findViewWithTag("kmz-survey-map");View fit=root.findViewWithTag("kmz-fit-file"),locate=root.findViewWithTag("kmz-locate-follow"),plus=root.findViewWithTag("kmz-zoom-in");
            View minus=root.findViewWithTag("kmz-zoom-out");
            assertTrue("left column: locate, fit, zoom in, zoom out",locate.getTop()<fit.getTop() && fit.getTop()<plus.getTop() && plus.getTop()<minus.getTop());
            assertEquals(locate.getWidth(), fit.getWidth()); assertEquals(locate.getHeight(), fit.getHeight());
            tap(fit);shot(root,"en-preview-fit-framed");assertTrue("preview framed",fit.isSelected());
            tap(locate);assertTrue("one tap starts normal follow",locate.isSelected());
            a.onLocationChanged(fix(1.0008,2.0021));shot(root,"071-en-preview-normal");assertEquals(19,map.getZoomLevelDouble(),0.01);
            assertEquals(1.0008,map.getMapCenter().getLatitude(),.00003);assertFalse(fit.isSelected());
            assertTrue(locate.performLongClick()); assertEquals("Follow locked",locate.getStateDescription().toString());
            a.onLocationChanged(fix(1.0011,2.002));shot(root,"071-en-preview-locked");
            assertEquals(1.0011,map.getMapCenter().getLatitude(),.00003);
            tap(plus); assertTrue("zoom preserves lock",locate.isSelected()); double zoom=map.getZoomLevelDouble();
            for (int i=0;i<6;i++) {
                float x=450,y=700;
                mapEvent(map,MotionEvent.ACTION_DOWN,x,y,0);
                mapEvent(map,MotionEvent.ACTION_MOVE,x+70,y-60,40);
                double movingLat=map.getMapCenter().getLatitude();
                double target=1.0015+i*.0004;
                a.onLocationChanged(fix(target,2.0023));
                assertEquals("fix cannot steal a drag",movingLat,map.getMapCenter().getLatitude(),.00003);
                mapEvent(map,i%2==0?MotionEvent.ACTION_UP:MotionEvent.ACTION_CANCEL,x+70,y-60,50);
                assertTrue(locate.isSelected()); assertEquals(target,map.getMapCenter().getLatitude(),.00003);
                assertEquals(zoom,map.getZoomLevelDouble(),.01);
            }
            tap(fit); assertTrue("Fit does not unlock",locate.isSelected()); assertTrue(fit.isSelected());
            a.onLocationChanged(fix(1.007,2.007)); assertTrue("Fit remains visible through a new GPS event",fit.isSelected());
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(3100,java.util.concurrent.TimeUnit.MILLISECONDS);
            a.onLocationChanged(fix(1.007,2.007)); assertEquals(1.007,map.getMapCenter().getLatitude(),.00003);
            root.getViewTreeObserver().dispatchOnPreDraw();assertFalse(fit.isSelected());
            tap(locate);assertFalse("ordinary tap unlocks and stops",locate.isSelected());
            tap(locate);assertTrue("ordinary tap starts normal follow again",locate.isSelected());
            mapEvent(map,MotionEvent.ACTION_DOWN,450,700,0);mapEvent(map,MotionEvent.ACTION_MOVE,560,700,40);mapEvent(map,MotionEvent.ACTION_UP,560,700,50);
            assertFalse("drag stops normal follow",locate.isSelected());
            tap(fit);shot(root,"071-en-preview-off");assertTrue(fit.isSelected());assertFalse(locate.isSelected());
            tap(find(root,"Close view"));assertFalse(viewer.isOpen());
            assertEquals(originalCenter.getLatitude(),a.map.getMapCenter().getLatitude(),.00003);
            assertEquals(originalZoom,a.map.getZoomLevelDouble(),0.01);assertFalse(a.following());assertEquals(csv,a.store.csv());
            assertEquals(1,new KmzViewLibrary(a.getNoBackupFilesDir()).list().size());
        }
    }
    static void mapEvent(org.osmdroid.views.MapView map,int action,float x,float y,long delta) {
        long now=SystemClock.uptimeMillis(); MotionEvent e=MotionEvent.obtain(now,now+delta,action,x,y,0);
        try {map.dispatchTouchEvent(e);} finally {e.recycle();}
    }
    static android.location.Location fix(double lat,double lon) {
        var loc=new android.location.Location(android.location.LocationManager.GPS_PROVIDER);loc.setLatitude(lat);loc.setLongitude(lon);loc.setAccuracy(4);
        loc.setTime(System.currentTimeMillis());loc.setElapsedRealtimeNanos(android.os.SystemClock.elapsedRealtimeNanos());return loc;
    }
    @Test public void plainKmlImportsLiteralAndUnnamedLinesIntoCurrentProject() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","ar").putString("map","nomap").commit();
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=ctl.get();int start=a.store.lines.size();String active=a.store.currentId();
            String doc="<k:kml xmlns:k='http://www.opengis.net/kml/2.2'><k:Document>"
                +"<k:Placemark><k:MultiGeometry><k:LineString><k:coordinates>46.7,24.7 46.701,24.701</k:coordinates></k:LineString>"
                +"<k:LineString><k:coordinates>46.7,24.702 46.701,24.703</k:coordinates></k:LineString></k:MultiGeometry><k:name><![CDATA[طريق & 007]]></k:name></k:Placemark>"
                +"<k:Placemark><k:LineString><k:coordinates>46.7,24.704 46.701,24.705</k:coordinates></k:LineString></k:Placemark></k:Document></k:kml>";
            byte[] source=doc.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            Source provider=new Source();provider.data=new File(a.getCacheDir(),"names.kml");provider.displayName="names.kml";
            Files.write(provider.data.toPath(),source);ProviderInfo info=new ProviderInfo();info.authority=OPAQUE.getAuthority();provider.attachInfo(a,info);
            ShadowContentResolver.registerProviderInternal(info.authority,provider);
            Shadows.shadowOf(a.getContentResolver()).registerInputStreamSupplier(OPAQUE,()->new ByteArrayInputStream(source));
            a.onNewIntent(new Intent(Intent.ACTION_VIEW).setDataAndType(OPAQUE,KmzImport.KML_MIME));
            tap(find(await("فتح KML"),"استيراد إلى المشروع الحالي"));await("تم الاستيراد");
            assertEquals(active,a.store.currentId());assertEquals(start+3,a.store.lines.size());
            assertEquals("طريق & 007",a.store.lines.get(start).sourceName);assertEquals("طريق & 007",a.store.lines.get(start+1).sourceName);
            assertEquals("",a.store.lines.get(start+2).sourceName);assertTrue(a.store.save());
            Store fresh=new Store(a);assertEquals("طريق & 007",fresh.lines.get(start).sourceName);assertEquals("",fresh.lines.get(start+2).sourceName);
            assertArrayEquals(source,Files.readAllBytes(provider.data.toPath()));
        }
    }
    @Test public void geographicOpenSavesSeparateNamedProjectForBothFormats() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","ar").putString("theme","dark").putString("map","nomap").commit();
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=ctl.get();String current=a.store.currentId();int count=a.store.projects().size();
            File activeFile=new File(new File(a.getFilesDir(),"projects"),current+".json");byte[] activeBytes=Files.readAllBytes(activeFile.toPath());
            Store.SPoint p=new Store.SPoint();p.name="Unsaved guard";p.e=3;p.n=2;p.crs=Crs.geo().key;a.store.pushUndo();a.store.points.add(p);a.store.edited();
            String active=a.store.csv();assertTrue(a.store.dirty);assertTrue(a.store.canUndo());
            Source provider=new Source();provider.data=new File(a.getCacheDir(),"geo-open-fixture");
            ProviderInfo info=new ProviderInfo();info.authority=OPAQUE.getAuthority();provider.attachInfo(a,info);ShadowContentResolver.registerProviderInternal(info.authority,provider);
            for(boolean kmz:new boolean[]{true,false}) {
                provider.displayName=kmz?"site-42.KMZ":"site-42.kml";
                String title=kmz?"فتح KMZ":"فتح KML";
                byte[] source=kmz?KmzImportTest.archive("doc.kml",KmzImportTest.KML):KmzImportTest.KML.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                Files.write(provider.data.toPath(),source);Shadows.shadowOf(a.getContentResolver()).registerInputStreamSupplier(OPAQUE,()->new ByteArrayInputStream(source));
                String mime=kmz?KmzImport.MIME:KmzImport.KML_MIME;
                if (kmz) a.onNewIntent(new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,OPAQUE));
                else { Method picker=MainActivity.class.getDeclaredMethod("pickFile");picker.setAccessible(true);picker.invoke(a);
                    var req=Shadows.shadowOf(a).getNextStartedActivityForResult();a.onActivityResult(req.requestCode,Activity.RESULT_OK,new Intent().setDataAndType(OPAQUE,mime)); }
                View review=await(title);shot(review,kmz?"ar-kmz-new-project-action":"ar-kml-new-project-action");
                View add=find(review,"استيراد إلى المشروع الحالي"),newProject=find(review,"حفظ في مشروع جديد");assertNotNull(add);assertNotNull(newProject);
                if(!kmz)assertNull(find(review,"عرض فقط"));tap(newProject);
                View form=await("حفظ المشروع");android.widget.EditText edit=(android.widget.EditText)find(form,"site-42");assertNotNull(edit);assertEquals("site-42",edit.getText().toString());
                shot(form,"ar-new-project-name");
                if(kmz) {tap(find(form,"إلغاء"));assertEquals(count,a.store.projects().size());a.onNewIntent(new Intent(Intent.ACTION_VIEW).setDataAndType(OPAQUE,mime));tap(find(await(title),"حفظ في مشروع جديد"));form=await("حفظ المشروع");edit=(android.widget.EditText)find(form,"site-42");}
                edit.setText("Separate sample");tap(find(form,"حفظ المشروع"));
                final int total=++count;
                for(int j=0;j<100 && a.store.projects().size()!=total;j++){Thread.sleep(20);idle();}
                idle();assertEquals(total,a.store.projects().size());assertArrayEquals(source,Files.readAllBytes(provider.data.toPath()));
                assertEquals(current,a.store.currentId());assertEquals(active,a.store.csv());assertTrue(a.store.dirty);assertTrue(a.store.canUndo());assertArrayEquals(activeBytes,Files.readAllBytes(activeFile.toPath()));
            }
            Importer.Result bad=new Importer.Result();bad.geographic=true;bad.points.add(new Importer.Pt("bad",181,0,0));
            assertThrows(IOException.class,()->a.store.saveNewGeographicProject("Invalid",bad));assertEquals(count,a.store.projects().size());
            var separate=a.store.projects();assertEquals(2,separate.stream().filter(proj->proj.name.equals("Separate sample")).count());
            for(Store.Proj proj:separate) if(proj.name.equals("Separate sample")) {
                var json=new org.json.JSONObject(new String(Files.readAllBytes(new File(activeFile.getParentFile(),proj.id+".json").toPath()),java.nio.charset.StandardCharsets.UTF_8));
                assertEquals("GEO",json.getString("crs"));assertEquals("BM-42",json.getJSONArray("points").getJSONObject(0).getString("name"));
                assertTrue(json.getJSONArray("lines").getJSONObject(0).getBoolean("closed"));assertEquals("Boundary",json.getJSONArray("lines").getJSONObject(0).getString("sourceName"));
            }
            var valid=KmzGeometry.read(KmzImportTest.KML);
            File projects=activeFile.getParentFile(), backup=new File(projects.getParentFile(), "projects-test-backup");
            assertTrue(projects.renameTo(backup));
            try {
                assertTrue(projects.createNewFile());
                assertThrows(IOException.class,()->a.store.saveNewGeographicProject("Failed write",valid));
            } finally { assertTrue(projects.delete()); assertTrue(backup.renameTo(projects)); }
            assertEquals(count,a.store.projects().size());assertArrayEquals(activeBytes,Files.readAllBytes(activeFile.toPath()));
            assertTrue(a.store.dirty); assertEquals(current,a.store.currentId());
            var target=separate.stream().filter(proj->proj.name.equals("Separate sample")).findFirst().get();
            assertTrue(a.store.switchTo(target.id));assertEquals("BM-42",a.store.points.get(0).name);assertTrue(a.store.lines.get(0).closed);assertEquals("GEO",a.store.crsKey());
            assertTrue(a.store.switchTo(current));assertEquals(active,a.store.csv());
        }
    }

    @Test public void bothVisibleMapsKeepScreenOnWithoutFollowing() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
                .putString("lang","ar").putString("theme","dark").putString("map","nomap").commit();
        try (ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=ctl.get(); View main=a.getWindow().getDecorView();
            assertTrue(a.map.isShown()); assertTrue(a.map.getKeepScreenOn()); assertFalse(a.following());
            Store.SLine sample=new Store.SLine();sample.crs=Crs.geo().key;sample.closed=true;sample.colorRgb=0x4c88c8;
            sample.pts.add(new double[]{.001,.001});sample.pts.add(new double[]{.003,.001});sample.pts.add(new double[]{.003,.003});sample.pts.add(new double[]{.001,.003});
            a.store.lines.add(sample);a.refreshAll();shot(main,"ar-main-awake");
            Method tab=MainActivity.class.getDeclaredMethod("showTab", int.class);tab.setAccessible(true);
            tab.invoke(a,2);idle();assertFalse("Tools must not leave the main map visible",a.map.isShown());
            tab.invoke(a,3);idle();assertFalse("Settings must not leave the main map visible",a.map.isShown());
            tab.invoke(a,1);idle();assertFalse("Points must not leave the main map visible",a.map.isShown());
            tab.invoke(a,0);idle();assertTrue(a.map.isShown());assertTrue(a.map.getKeepScreenOn());
            Importer.Result scene=KmzGeometry.read(KmzImportTest.KML);
            KmzViewerUi viewer=new KmzViewerUi(a);viewer.saveAndOpen("sample-awake.kmz",scene);
            View preview=await("إغلاق العرض");KmzPreviewMap map=preview.findViewWithTag("kmz-survey-map");
            assertTrue(map.isShown());assertTrue(map.getKeepScreenOn());
            assertFalse(preview.findViewWithTag("kmz-locate-follow").isSelected());
            shot(preview,"ar-preview-awake");
            tap(find(preview,"إغلاق العرض"));assertFalse(viewer.isOpen());assertFalse("closed dialog view must not be active",map.isShown());
            tab.invoke(a,2);idle();assertFalse(a.map.isShown());
        }
    }

}
