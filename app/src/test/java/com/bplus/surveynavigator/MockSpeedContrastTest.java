package com.bplus.surveynavigator;

import android.app.AppOpsManager;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.robolectric.Shadows.shadowOf;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MockSpeedContrastTest {
    private static final String OUT="/tmp/survey-speed-renders";
    private org.robolectric.android.controller.ActivityController<MainActivity> c;
    private MainActivity a;
    private void prepare(boolean ar){
        Application app=RuntimeEnvironment.getApplication();
        app.getSharedPreferences("sn",0).edit().clear().putString("theme","dark").putString("map","nomap").putString("lang",ar?"ar":"en").putBoolean("autoCountry",false).commit();
        app.getSharedPreferences("mock_test_recovery",0).edit().clear().commit();
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION,android.Manifest.permission.POST_NOTIFICATIONS);
        shadowOf(app.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_MOCK_LOCATION,android.os.Process.myUid(),app.getPackageName(),AppOpsManager.MODE_ALLOWED);
        c=Robolectric.buildActivity(MainActivity.class).setup();a=c.get();
    }
    @After public void cleanup(){if(c!=null)c.pause().stop().destroy();MockLocationService.state=MockLocationService.State.OFF;MockLocationService.route=null;MockLocationService.current=null;MockLocationService.endedNs=0;MockLocationService.generation=0;MockLocationService.fusedActive=false;MockLocationService.fusedAcceptedMs=-1;MockLocationService.lastSentMs=-1;MockLocationService.startedMs=0;}
    private static Object field(Object o,String n)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
    private static void set(Object o,String n,Object v)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);f.set(o,v);}
    private static void call(Object o,String n)throws Exception{Method m=o.getClass().getDeclaredMethod(n);m.setAccessible(true);m.invoke(o);}
    private static MockRoute.Point p(double lat,double lon){return new MockRoute.Point(lat,lon);}
    private void shot(View v,String name)throws Exception{
        File dir=new File(OUT);assertTrue(dir.exists()||dir.mkdirs());
        int w=960,max=2400;
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(max,View.MeasureSpec.AT_MOST));
        int h=v.getMeasuredHeight();assertTrue(h>0);
        v.layout(0,0,w,h);Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(b);canvas.drawColor(0xff12171c);v.draw(canvas);
        try(FileOutputStream o=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,o);}
    }
    @Test public void diagnosticsSheetRender()throws Exception{
        prepare(true);
        MockRoute r=MockRoute.moving(Arrays.asList(p(24.700,46.700),p(24.704,46.704),p(24.708,46.709)),20);
        MockLocationService.state=MockLocationService.State.ACTIVE;MockLocationService.route=r;
        MockLocationService.startedMs=android.os.SystemClock.elapsedRealtime()-65_000;
        MockLocationService.current=r.at(65_000);
        long nowMs=android.os.SystemClock.elapsedRealtime();
        MockLocationService.lastSentMs=nowMs;
        MockLocationService.maxSentGapMs=61_000;MockLocationService.maxAcceptGapMs=800;
        MockLocationService.fusedActive=true;MockLocationService.fusedAcceptedMs=nowMs;
        MockLocationUi ui=(MockLocationUi)field(a,"mockUi");ui.open();
        set(ui,"shown",MockLocationService.State.ACTIVE);
        call(ui,"update");
        android.widget.TextView status=(android.widget.TextView)field(ui,"status");
        String txt=status.getText().toString();
        assertTrue(txt,txt.contains("أطول فاصل"));assertTrue(txt,txt.contains("أطول انتظار"));
        shot(a.openSheet.getWindow().getDecorView(),"ar-dark-active-diagnostics");
    }
    @Test public void sentIndicatorShownWhileActive()throws Exception{
        prepare(false);MockLocationUi ui=(MockLocationUi)field(a,"mockUi");ui.open();
        MockLocationService.state=MockLocationService.State.ACTIVE;
        MockLocationService.route=MockRoute.fixed(p(24.5,46.1));
        MockLocationService.startedMs=android.os.SystemClock.elapsedRealtime();
        MockLocationService.lastSentMs=android.os.SystemClock.elapsedRealtime();
        set(ui,"shown",MockLocationService.State.ACTIVE);
        call(ui,"update");
        android.widget.TextView status=(android.widget.TextView)field(ui,"status");
        assertTrue(status.getText().toString().contains("Sent a test fix"));
    }
    @Test public void arabicDarkRouteSheet()throws Exception{render(true);}
    @Test public void englishDarkRouteSheet()throws Exception{render(false);}
    private void render(boolean ar)throws Exception{
        prepare(ar);String lang=ar?"ar":"en";MockLocationUi ui=(MockLocationUi)field(a,"mockUi");
        ui.open();shot(a.openSheet.getWindow().getDecorView(),lang+"-dark-fixed");
        set(ui,"moving",true);
        ((java.util.List<MockRoute.Point>)field(ui,"points")).addAll(Arrays.asList(p(24.700,46.700),p(24.704,46.704),p(24.708,46.709)));
        call(ui,"render");
        android.widget.EditText speed=(android.widget.EditText)field(ui,"speed");
        assertEquals(a.ui.text,speed.getCurrentTextColor());
        assertEquals(a.ui.sub,speed.getHintTextColors().getDefaultColor());
        assertNotNull(speed.getBackground());
        shot(a.openSheet.getWindow().getDecorView(),lang+"-dark-empty-speed");
        set(ui,"speedText","20");speed.setText("20");
        android.widget.Button finish=(android.widget.Button)field(ui,"finish");finish.performClick();
        call(ui,"render");
        shot(a.openSheet.getWindow().getDecorView(),lang+"-dark-route");
    }
}
