// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;
import static com.bplus.surveynavigator.KmzFlowTest.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MapFollowFlowTest {
    @Test public void normalAndLockedUseTheRealMapTouchStream() throws Exception {
        var context=RuntimeEnvironment.getApplication();
        Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION);
        context.getSharedPreferences("sn",0).edit().clear().putString("lang","ar").putString("theme","dark")
                .putString("map","nomap").putBoolean("grid",false).putBoolean("autoCountry",false).commit();
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=ctl.get(); View root=a.getWindow().getDecorView();
            Store.SLine line=new Store.SLine();line.crs=Crs.geo().key;line.layer=""; line.colorRgb=0x4c88c8;line.closed=true;
            line.pts.add(new double[]{2.0004,1.0000});line.pts.add(new double[]{2.0009,1.0000});
            line.pts.add(new double[]{2.0010,1.0006});line.pts.add(new double[]{2.0003,1.0006});
            a.store.lines.add(line);a.refreshAll();String original=a.store.csv();
            shot(root,"071-ar-main-start");
            assertTrue(a.locFab.performClick()); assertEquals("التتبع مفعّل",a.locFab.getStateDescription().toString());
            assertTrue(a.following()); // no fix yet, leaves camera alone
            a.onLocationChanged(fix(1.0005,2.0005));
            assertEquals(19,a.map.getZoomLevelDouble(),.01);
            assertEquals(1.0005,a.map.getMapCenter().getLatitude(),.00002);
            shot(root,"071-ar-main-normal");
            // An ordinary tap on the map leaves follow enabled; a drag must move it and stop follow.
            mapEvent(a.map,MotionEvent.ACTION_DOWN,550,1000,0);
            mapEvent(a.map,MotionEvent.ACTION_UP,550,1000,50);
            assertTrue(a.following());
            double before=a.map.getMapCenter().getLongitude();
            mapEvent(a.map,MotionEvent.ACTION_DOWN,550,1000,0);
            mapEvent(a.map,MotionEvent.ACTION_MOVE,420,975,90);
            assertFalse(a.following()); assertNotEquals(before,a.map.getMapCenter().getLongitude(),.00002);
            mapEvent(a.map,MotionEvent.ACTION_UP,420,975,130);
            double panned=a.map.getMapCenter().getLongitude();
            a.onLocationChanged(fix(1.0005,2.0005));
            assertEquals("normal drag cannot snap back on new GPS",panned,a.map.getMapCenter().getLongitude(),.00002);
            shot(root,"071-ar-main-off");
            assertTrue(a.locFab.performLongClick());assertTrue(a.locFab.performLongClick());
            assertEquals("التتبع مقفل",a.locFab.getStateDescription().toString());
            assertFalse(a.map.isFlingEnabled());
            for(int i=0;i<8;i++) {
                mapEvent(a.map,MotionEvent.ACTION_DOWN,550,1000,0);
                double centered=a.map.getMapCenter().getLongitude();
                mapEvent(a.map,MotionEvent.ACTION_MOVE,420,975,80);
                double during=a.map.getMapCenter().getLongitude();
                assertNotEquals("locked map still pans under the finger",centered,during,.00002);
                double target=2.0005+(i+1)*.000013;
                a.onLocationChanged(fix(1.0005,target));a.onLocationChanged(fix(1.0005,target+.000007));
                assertFalse(a.followWantsRecenter());assertFalse(a.map.isAnimating());
                assertEquals(during,a.map.getMapCenter().getLongitude(),.00002);
                mapEvent(a.map,i%2==0?MotionEvent.ACTION_UP:MotionEvent.ACTION_CANCEL,420,975,120);
                assertTrue(a.followWantsRecenter());
                assertEquals(target+.000007,a.map.getMapCenter().getLongitude(),.00002);
                assertTrue(a.following());
            }
            shot(root,"071-ar-main-locked");
            double initialZoom=a.map.getZoomLevelDouble();
            long t=SystemClock.uptimeMillis();
            mapEvent(a.map,MotionEvent.ACTION_DOWN,450,1000,0);
            pinch(a,MotionEvent.ACTION_POINTER_DOWN|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),t+12,450,550);
            for(int i=1;i<=8;i++) pinch(a,MotionEvent.ACTION_MOVE,t+24+i*15,450-i*15,550+i*15);
            a.onLocationChanged(fix(1.0008,2.0008));assertFalse(a.followWantsRecenter());
            pinch(a,MotionEvent.ACTION_POINTER_UP|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),t+180,330,670);
            mapEvent(a.map,MotionEvent.ACTION_UP,330,1000,185);
            assertNotEquals(initialZoom,a.map.getZoomLevelDouble(),.3);
            assertEquals(2.0008,a.map.getMapCenter().getLongitude(),.00002);
            assertTrue(a.following());
            a.fitToWork();assertTrue(a.following());assertFalse(a.followWantsRecenter());
            double framed=a.map.getMapCenter().getLongitude();
            a.onLocationChanged(fix(1.003,2.003));assertEquals(framed,a.map.getMapCenter().getLongitude(),.00002);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(3100,TimeUnit.MILLISECONDS);
            a.onLocationChanged(fix(1.003,2.003));assertEquals(2.003,a.map.getMapCenter().getLongitude(),.00002);
            assertTrue(a.locFab.performClick());assertFalse(a.following());assertTrue(a.map.isFlingEnabled());
            a.onLocationChanged(fix(1.004,2.004));assertEquals(2.003,a.map.getMapCenter().getLongitude(),.00002);
            assertEquals(original,a.store.csv());
        }
    }
    private static void pinch(MainActivity a,int action,long t,float x,float x2) {
        MotionEvent ev=Gesture23Test.pinchEv(action,t,x,1000,x2,1000);
        try {a.map.dispatchTouchEvent(ev);} finally {ev.recycle();}
    }
}
