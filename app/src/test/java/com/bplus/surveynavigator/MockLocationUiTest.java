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
    private static final String OUT="/tmp/survey-mock-renders";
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
    @After public void cleanup(){if(c!=null)c.pause().stop().destroy();MockLocationService.state=MockLocationService.State.OFF;MockLocationService.route=null;MockLocationService.current=null;MockLocationService.endedNs=0; MockLocationService.generation=0;}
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
        shot(a.openSheet.getWindow().getDecorView(),lang+"-active");
    }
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
    private static Location fix(boolean mock,long ns){Location l=new Location("gps");l.setMock(mock);l.setLatitude(24.8);l.setLongitude(46.8);l.setElapsedRealtimeNanos(ns);l.setTime(System.currentTimeMillis());l.setAccuracy(3);return l;}
}
