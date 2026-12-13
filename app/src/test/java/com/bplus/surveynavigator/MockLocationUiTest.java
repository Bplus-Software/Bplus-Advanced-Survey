package com.bplus.surveynavigator;

import android.app.*;
import android.content.Context;
import android.graphics.*;
import android.location.Location;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.*;
import java.time.Duration;
import java.util.Arrays;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w320dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MockLocationUiTest {
    private static final String OUT=System.getProperty("survey.mock.renders","/tmp/survey-cadence-renders");
    private org.robolectric.android.controller.ActivityController<MainActivity> c;
    private MainActivity a;
    private void prepare(boolean ar,boolean opt){
        Application app=RuntimeEnvironment.getApplication();
        app.getSharedPreferences("sn",0).edit().clear().putString("theme","light").putString("map","nomap").putString("lang",ar?"ar":"en").putBoolean("autoCountry",false).commit();
        app.getSharedPreferences("mock_test_recovery",0).edit().clear().commit();
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION,android.Manifest.permission.POST_NOTIFICATIONS);
        shadowOf(app.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_MOCK_LOCATION,android.os.Process.myUid(),app.getPackageName(),opt?AppOpsManager.MODE_ALLOWED:AppOpsManager.MODE_IGNORED);
        c=Robolectric.buildActivity(MainActivity.class).setup();a=c.get();
    }
    @After public void cleanup(){if(c!=null)c.pause().stop().destroy();MockLocationService.state=MockLocationService.State.OFF;MockLocationService.route=null;MockLocationService.current=null;MockLocationService.endedNs=0; MockLocationService.generation=0; MockLocationService.fusedActive=false; MockLocationService.fusedAcceptedMs=-1;}
    private static void shot(View v,String name) throws Exception {
        File dir=new File(OUT); assertTrue(dir.exists()||dir.mkdirs());
        int w=960,max=2400;
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(max,View.MeasureSpec.AT_MOST));
        int h=v.getMeasuredHeight(); assertTrue(h>0);
        v.layout(0,0,w,h); Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(b);canvas.drawColor(0xfff2f4f7);v.draw(canvas);
        try(OutputStream o=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,o);}
    }
    private static Object field(Object o,String n)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
    private static void set(Object o,String n,Object v)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);f.set(o,v);}
    private static void call(Object o,String n)throws Exception{Method m=o.getClass().getDeclaredMethod(n);m.setAccessible(true);m.invoke(o);}
    private static MockRoute.Point p(double lat,double lon){return new MockRoute.Point(lat,lon);}
    @Test public void renderArabic() throws Exception{render(true);}
    @Test public void renderEnglish() throws Exception{render(false);}
    @SuppressWarnings("unchecked") private void render(boolean ar)throws Exception{
        prepare(ar,true);String lang=ar?"ar":"en";MockLocationUi ui=(MockLocationUi)field(a,"mockUi");
        ui.open();shot(a.openSheet.getWindow().getDecorView(),lang+"-fixed");
        set(ui,"moving",true);set(ui,"speedText","18");
        ((java.util.List<MockRoute.Point>)field(ui,"points")).addAll(Arrays.asList(p(24.700,46.700),p(24.704,46.704),p(24.708,46.709)));
        call(ui,"render"); assertFalse(((Button)field(ui,"start")).isEnabled());
        ((Button)field(ui,"finish")).performClick(); assertTrue(((Button)field(ui,"start")).isEnabled());
        shot(a.openSheet.getWindow().getDecorView(),lang+"-route");
        ((Button)field(ui,"undo")).performClick();assertFalse(((Button)field(ui,"start")).isEnabled());
        MockLocationService.route=MockRoute.moving(Arrays.asList(p(24.700,46.700),p(24.704,46.704),p(24.708,46.709)),18);
        MockLocationService.state=MockLocationService.State.ACTIVE;MockLocationService.startedMs=SystemClock.elapsedRealtime()-100_000;MockLocationService.current=MockLocationService.route.at(100_000);
        call(ui,"render");
        String active=((TextView)field(ui,"status")).getText().toString();java.util.Locale loc=ar?new java.util.Locale("ar"):java.util.Locale.US;
        assertTrue(active,active.contains(String.format(loc,"%d",(MockLocationService.route.stopMs-100_000+999)/1000)));
        assertFalse(active,active.contains(String.format(loc,"%d",(MockLocationService.route.stopMs+999)/1000)));
        org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
        MockLocationService.fusedActive=true;MockLocationService.fusedAcceptedMs=SystemClock.elapsedRealtime()-600;
        call(ui,"update");assertTrue(((TextView)field(ui,"status")).getText().toString().contains(ar?"قبلها جوجل":"Google accepted"));
        shot(a.openSheet.getWindow().getDecorView(),lang+"-active");
    }
    private int dp(float size){return Math.round(size*a.getResources().getDisplayMetrics().density);}
    private void layoutPhone(View v,int width,int height){
        v.measure(View.MeasureSpec.makeMeasureSpec(dp(width),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(dp(height),View.MeasureSpec.AT_MOST));
        v.layout(0,0,v.getMeasuredWidth(),v.getMeasuredHeight());
    }
    private static void capture(View v,String name)throws Exception{
        File dir=new File(OUT);assertTrue(dir.exists()||dir.mkdirs());
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(b);canvas.drawColor(0xfff2f4f7);v.draw(canvas);
        try(OutputStream o=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,o);}
    }
    private static void bringIntoView(ScrollView scroll,View v){
        int top=0;
        for(View at=v;at!=scroll;at=(View)at.getParent())top+=at.getTop();
        int bottom=top+v.getHeight();
        scroll.scrollTo(0,Math.max(0,bottom-scroll.getHeight()+dpFor(scroll,16)));
        int offset=scroll.getScrollY();
        assertTrue("child="+v+" top="+top+" bottom="+bottom+" scroll offset="+offset+" height="+scroll.getHeight(),
                top>=offset && bottom<=offset+scroll.getHeight());
    }
    private static int dpFor(View view,int v){return Math.round(v*view.getResources().getDisplayMetrics().density);}
    @Test public void tallerSetupMapKeepsRouteAndStartReachableOnShortArabicSheet()throws Exception{
        prepare(true,true);
        a.store.prefs.edit().putString("map","street").commit();a.applyStyle();
        MockLocationUi ui=(MockLocationUi)field(a,"mockUi");set(ui,"moving",true);set(ui,"speedText","18");ui.open();
        @SuppressWarnings("unchecked") java.util.List<MockRoute.Point> points=(java.util.List<MockRoute.Point>)field(ui,"points");
        points.addAll(Arrays.asList(p(24.700,46.700),p(24.704,46.704),p(24.708,46.709)));
        call(ui,"render");View decor=a.openSheet.getWindow().getDecorView();layoutPhone(decor,320,600);
        View map=(View)field(ui,"preview");ScrollView scroll=(ScrollView)((View)field(ui,"body")).getParent();
        assertEquals(dp(240),map.getHeight());assertTrue(((LinearLayout.LayoutParams)map.getLayoutParams()).getMarginEnd()>=dp(12));
        capture(decor,"new-taller-before-scroll"); bringIntoView(scroll,map);capture(decor,"new-taller-route");
        Button finish=(Button)field(ui,"finish"),start=(Button)field(ui,"start");
        assertFalse(start.isEnabled());bringIntoView(scroll,finish);assertTrue(finish.performClick());assertTrue(start.isEnabled());
        bringIntoView(scroll,start);assertTrue(start.getHeight()>=dp(44));
        bringIntoView(scroll,(View)field(ui,"explain"));capture(decor,"new-taller-controls");
        ((Button)field(ui,"undo")).performClick();assertFalse(start.isEnabled());
        set(ui,"moving",false);set(ui,"pickFixed",true);call(ui,"render");layoutPhone(decor,320,600);
        assertEquals(dp(240),((View)field(ui,"preview")).getHeight());bringIntoView(scroll,(View)field(ui,"start"));
        MockLocationService.route=MockRoute.fixed(p(24.7,46.7));MockLocationService.state=MockLocationService.State.ACTIVE;
        call(ui,"render");layoutPhone(decor,320,600);assertEquals(dp(160),((View)field(ui,"preview")).getHeight());
    }
    private void pointCloseGeometry(boolean ar)throws Exception{
        prepare(ar,true);
        View card=(View)field(a,"emptyCard");layoutPhone(card,290,600);
        View close=card.findViewWithTag("emptyPointCardClose");LinearLayout header=(LinearLayout)close.getParent();View title=header.getChildAt(0);
        assertEquals(dp(44),close.getWidth());assertEquals(dp(44),close.getHeight());
        assertEquals(title.getTop()+title.getBottom(),close.getTop()+close.getBottom(),2);
        assertTrue(ar?close.getRight()<=title.getLeft():title.getRight()<=close.getLeft());
        capture(card,ar?"new-point-ar":"new-point-en");
        String id=a.store.currentId();long t=SystemClock.uptimeMillis();
        MotionEvent down=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,dp(3),dp(3),0), up=MotionEvent.obtain(t,t+40,MotionEvent.ACTION_UP,dp(3),dp(3),0);
        assertTrue(close.dispatchTouchEvent(down));assertTrue(close.dispatchTouchEvent(up));down.recycle();up.recycle();ShadowLooper.idleMainLooper();
        assertFalse(a.emptyCardShown());assertEquals(id,a.store.currentId());assertTrue(a.store.points.isEmpty());
    }
    @Test public void pointCloseArabicNarrow()throws Exception{pointCloseGeometry(true);}
    @Test public void pointCloseEnglishNarrow()throws Exception{pointCloseGeometry(false);}
    @Test public void mockCannotMarkReachedAndOldRealFixCannotResumeFieldUse()throws Exception{
        prepare(false,false);SystemClock.setCurrentTimeMillis(1_000_000); org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
        Store.SPoint first=new Store.SPoint();first.name="A";first.e=46.7;first.n=24.7;first.crs="WGS84";a.store.points.add(first);a.selected=0;
        long old=SystemClock.elapsedRealtimeNanos();a.onLocationChanged(fix(false,old));assertNotNull(field(a,"loc"));
        a.onLocationChanged(fix(true,old));assertNull(field(a,"loc"));
        call(a,"donePoint");assertFalse(first.reached);
        a.onLocationChanged(fix(false,old));assertNull(field(a,"loc"));
         org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofSeconds(1));a.onLocationChanged(fix(false,SystemClock.elapsedRealtimeNanos()));assertNotNull(field(a,"loc"));
    }
    @Test public void recoveryWaitSurvivesActivityRestart() throws Exception {
        prepare(false,false);
        long old=SystemClock.elapsedRealtimeNanos();
        a.getSharedPreferences("mock_test_recovery",0).edit().putBoolean("fresh_fix_needed",true).commit();
        c.pause().stop().destroy(); org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
        c=Robolectric.buildActivity(MainActivity.class).setup();a=c.get();
        a.onLocationChanged(fix(false,old));assertNull(field(a,"loc"));
        org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofSeconds(1));
        a.onLocationChanged(fix(false,SystemClock.elapsedRealtimeNanos()));assertNotNull(field(a,"loc"));
        assertFalse(MockLocationService.awaitsFresh(a));
    }
    @Test public void optInGatesStartAndAppNeverEnablesMockSettings()throws Exception{
        prepare(false,false);MockLocationUi ui=(MockLocationUi)field(a,"mockUi");
        set(ui,"latText","24.7");set(ui,"lonText","46.7");ui.open();assertFalse(((Button)field(ui,"start")).isEnabled());
        MockLocationService.begin(a,MockRoute.fixed(p(24.7,46.7)),false);assertEquals(MockLocationService.State.OFF,MockLocationService.state);
    }
    @Test public void notificationDisabledBlocksStart(){
        prepare(false,true);shadowOf(a.getSystemService(NotificationManager.class)).setNotificationsEnabled(false);
        MockLocationService.begin(a,MockRoute.fixed(p(24.7,46.7)),false);assertEquals(MockLocationService.State.OFF,MockLocationService.state);
    }
    @Test public void startsAtMainSatelliteLayerAndDeepZoomOffline()throws Exception{
        prepare(false,true);a.store.prefs.edit().putString("map","sat").commit();a.applyStyle();
        org.osmdroid.util.GeoPoint center=new org.osmdroid.util.GeoPoint(24.71,46.72);
        a.map.getController().setCenter(center);a.map.getController().setZoom(21.0);
        MockLocationUi ui=(MockLocationUi)field(a,"mockUi");set(ui,"moving",true);ui.open();
        org.osmdroid.views.MapView picker=(org.osmdroid.views.MapView)field(ui,"preview");
        assertNotSame(a.map.getTileProvider(),picker.getTileProvider());
        assertEquals(a.map.getTileProvider().getTileSource().name(),picker.getTileProvider().getTileSource().name());
        assertFalse(picker.getTileProvider().useDataConnection());
        assertEquals(a.map.getZoomLevelDouble(),picker.getZoomLevelDouble(),0.01);
        assertNotNull(field(ui,"loadMap"));
        shot(a.openSheet.getWindow().getDecorView(),"en-satellite-setup");
        a.openSheet.dismiss();assertTrue(a.map.getTileProvider().useDataConnection());
    }
    @Test public void oneDeveloperCardOffersAboutPhoneFallback()throws Exception{
        prepare(true,false);MockLocationUi ui=(MockLocationUi)field(a,"mockUi"); ui.open();
        View decor=a.openSheet.getWindow().getDecorView();
        shot(decor,"ar-settings-initial");decor.findViewWithTag("mockDeveloperOther").performClick();
        assertTrue(((Button)decor.findViewWithTag("mockDeveloperPrimary")).getText().toString().contains("حول الهاتف"));
        shot(decor,"ar-settings-fallback");assertTrue(decor.findViewWithTag("mockDeveloperOther").getHeight()>=dp(44));assertNull(decor.findViewWithTag("emptyPointCardClose"));
        assertFalse(((Button)field(ui,"start")).isEnabled());
    }
    @Test public void closingThePointCardOnlyDismissesItForThisProjectVisit()throws Exception{
        prepare(false,false); assertTrue(a.emptyCardShown());
        View close=a.findViewById(android.R.id.content).findViewWithTag("emptyPointCardClose"); assertNotNull(close);
        shot((View)field(a,"emptyCard"),"en-point-card");
        String original=a.store.currentId();close.performClick();a.updateEmptyCard();assertFalse(a.emptyCardShown());assertEquals(original,a.store.currentId());
        assertTrue(a.store.points.isEmpty());assertTrue(a.store.lines.isEmpty());assertTrue(a.store.texts.isEmpty());
        assertNotNull(a.store.create("Other", "WGS84"));call(a,"afterProjectChange");assertTrue(a.emptyCardShown());
    }
    @Test public void explicitBatchOnlyEnumeratesViewportAndHandlesDateLine(){
        var b=new org.osmdroid.util.BoundingBox(10,-179,9,179);
        var out=MockMapLoad.visible(b,6,0,19);assertFalse(out.isEmpty());
        for(long id:out){assertEquals(6,org.osmdroid.util.MapTileIndex.getZoom(id));int x=org.osmdroid.util.MapTileIndex.getX(id);assertTrue(x==0 || x==63);}
        assertTrue(MockMapLoad.visible(new org.osmdroid.util.BoundingBox(50,80,-50,-80),19,0,19).isEmpty());
    }
    @Test public void existingProjectDataRemainsByteIdenticalThroughOpeningAndClosingTool()throws Exception{
        prepare(false,false);
        Store.SPoint q=new Store.SPoint();q.name="Prior release sample";q.e=46.72;q.n=24.71;q.z=628;q.hasZ=true;q.crs="WGS84";a.store.points.add(q);assertTrue(a.store.save());
        String id=a.store.currentId();File saved=new File(new File(a.getFilesDir(),"projects"),id+".json");byte[] before=java.nio.file.Files.readAllBytes(saved.toPath());
        MockLocationUi ui=(MockLocationUi)field(a,"mockUi");ui.open();a.openSheet.dismiss();
        assertArrayEquals(before,java.nio.file.Files.readAllBytes(saved.toPath()));
        Store reopened=new Store(a);assertEquals(id,reopened.currentId());assertEquals(q.name,reopened.points.get(0).name);assertEquals(q.z,reopened.points.get(0).z,0);
    }
    @Test public void activeHybridNeverOffersNetworkLoading()throws Exception{
        prepare(false,true);a.store.prefs.edit().putString("map","hybrid").commit();a.applyStyle();
        MockLocationService.state=MockLocationService.State.ACTIVE;MockLocationService.route=MockRoute.fixed(p(24.7,46.7));MockLocationService.current=MockLocationService.route.at(0);
        MockLocationUi ui=(MockLocationUi)field(a,"mockUi");ui.open();assertNull(field(ui,"loadMap"));assertNotNull(field(ui,"labels"));
        var view=(org.osmdroid.views.MapView)field(ui,"preview");assertFalse(view.getTileProvider().useDataConnection());
    }
    private static Location fix(boolean mock,long ns){Location l=new Location("gps");l.setMock(mock);l.setLatitude(24.8);l.setLongitude(46.8);l.setElapsedRealtimeNanos(ns);l.setTime(System.currentTimeMillis());l.setAccuracy(3);return l;}
}
