package com.bplus.surveynavigator;

import android.view.WindowManager;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.robolectric.Shadows.shadowOf;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
public class FollowScreenOnTest {
    private MainActivity a;
    private boolean kept(){return (a.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)!=0;}
    @Before public void setup(){
        android.app.Application app=RuntimeEnvironment.getApplication();
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION);
        app.getSharedPreferences("sn",0).edit().clear().putString("lang","en").putString("theme","light").putString("map","nomap").commit();
        a=Robolectric.buildActivity(MainActivity.class).setup().get();
    }
    @Test public void screenStaysOnOnlyWhileFollowTracks(){
        assertFalse(kept());
        a.toggleFollow();assertTrue(a.following());assertTrue(kept());
        a.pauseFollow();assertFalse(a.following());assertFalse(kept());
        a.locateMeForTest();assertTrue(a.following());assertTrue(kept());
        a.toggleFollow();assertFalse(a.following());assertFalse(kept());
    }
}
