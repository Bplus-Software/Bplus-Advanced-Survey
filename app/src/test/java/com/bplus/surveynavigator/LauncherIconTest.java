package com.bplus.surveynavigator;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.VectorDrawable;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LauncherIconTest {
    @Test @Config(sdk = 33, qualifiers = "xxxhdpi")
    public void adaptiveIconHasSeparateGlobeBackgroundAndOriginalForeground() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        ApplicationInfo info = context.getApplicationInfo();
        Drawable launcher = context.getDrawable(info.icon);
        assertTrue(launcher instanceof AdaptiveIconDrawable);
        AdaptiveIconDrawable icon = (AdaptiveIconDrawable) launcher;
        assertTrue(icon.getBackground() instanceof VectorDrawable);
        assertTrue(icon.getForeground() instanceof BitmapDrawable);

        final int size = 248;
        Bitmap bg = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        icon.getBackground().setBounds(0, 0, size, size);
        icon.getBackground().draw(new Canvas(bg));
        assertTrue(Math.abs(Color.red(bg.getPixel(10, 10)) - 76) <= 1);
        int globeRed = 0;
        for (int y = 49; y <= 55; y++) {
            globeRed = Math.max(globeRed, Color.red(bg.getPixel(size / 2, y)));
        }
        assertTrue("the globe ring must be visible but faint: red=" + globeRed,
                globeRed >= 92 && globeRed <= 101);

        Bitmap mask = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        icon.setBounds(0, 0, size, size);
        icon.draw(new Canvas(mask));
        assertEquals(0, Color.alpha(mask.getPixel(0, 0)));
        assertEquals(255, Color.alpha(mask.getPixel(size / 2, size / 2)));
        String proof = System.getenv("BPLUS_ICON_PROOF_DIR");
        if (proof != null) {
            try (FileOutputStream out = new FileOutputStream(new File(proof, "adaptive-launcher.png"))) {
                assertTrue(mask.compress(Bitmap.CompressFormat.PNG, 100, out));
            }
        }
    }
}
