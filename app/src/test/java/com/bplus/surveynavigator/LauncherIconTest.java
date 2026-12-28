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
    public void adaptiveIconIsTheApprovedYellowArtwork() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        ApplicationInfo info = context.getApplicationInfo();
        Drawable launcher = context.getDrawable(info.icon);
        assertTrue(launcher instanceof AdaptiveIconDrawable);
        AdaptiveIconDrawable icon = (AdaptiveIconDrawable) launcher;
        // the approved set ships a bitmap field and his artwork as a bitmap, not a vector globe
        assertTrue(icon.getBackground() instanceof BitmapDrawable);
        assertTrue(icon.getForeground() instanceof BitmapDrawable);

        final int size = 248;
        Bitmap bg = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        icon.getBackground().setBounds(0, 0, size, size);
        icon.getBackground().draw(new Canvas(bg));
        int centre = bg.getPixel(size / 2, size / 2);
        assertTrue("the field is his tile's yellow: " + Integer.toHexString(centre),
                Color.red(centre) >= 225 && Color.green(centre) >= 175 && Color.blue(centre) <= 90);
        // no pale rim and no flat panel edge anywhere along the middle row
        int prev = Color.red(bg.getPixel(4, size / 2));
        for (int x = 8; x < size - 4; x += 4) {
            int now = Color.red(bg.getPixel(x, size / 2));
            assertTrue("the field stays one surface: " + prev + " -> " + now, Math.abs(now - prev) <= 12);
            prev = now;
        }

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
