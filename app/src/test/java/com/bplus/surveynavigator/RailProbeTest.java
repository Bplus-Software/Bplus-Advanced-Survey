package com.bplus.surveynavigator;

import android.view.View;
import android.widget.FrameLayout;
import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class RailProbeTest {
    // Regression: the movable button rail must default to the right side, fully on screen (1.0.5).
    @Test public void probe() throws Exception {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.idleMainLooper();
        View v = a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, 1080, 2280);
        ShadowLooper.idleMainLooper();
        java.lang.reflect.Field ff = MainActivity.class.getDeclaredField("mapNormalFabs"); ff.setAccessible(true);
        View fabs = (View) ff.get(a);
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) fabs.getLayoutParams();
        int pw = ((View) fabs.getParent()).getWidth();
        assertTrue("rail width measured in px (" + fabs.getWidth() + ")", fabs.getWidth() > 60);
        assertTrue("rail fully on screen: right=" + fabs.getRight() + " parent=" + pw, fabs.getRight() <= pw && fabs.getLeft() >= 0);
        assertTrue("rail defaults to the right side: left=" + fabs.getLeft() + " parent=" + pw, fabs.getLeft() > pw / 2);
    }
}
