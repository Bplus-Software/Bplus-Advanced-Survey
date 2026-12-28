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
    public void adaptiveIconIsHisArtworkOnItsOwnGradient() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        ApplicationInfo info = context.getApplicationInfo();
        Drawable launcher = context.getDrawable(info.icon);
        assertTrue(launcher instanceof AdaptiveIconDrawable);
        AdaptiveIconDrawable icon = (AdaptiveIconDrawable) launcher;
        // his artwork ships as bitmaps: the gradient field behind, his tile in front
        assertTrue(icon.getBackground() instanceof BitmapDrawable);
        assertTrue(icon.getForeground() instanceof BitmapDrawable);

        final int size = 248;
        // the layer he approved: his full-bleed artwork as the background, the foreground empty
        Bitmap bg = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        icon.getBackground().setBounds(0, 0, size, size);
        icon.getBackground().draw(new Canvas(bg));
        int top = bg.getPixel(size / 2, size / 8), bottom = bg.getPixel(size / 2, size * 7 / 8);
        assertTrue("the field is his teal at the top: " + Integer.toHexString(top), Color.green(top) > Color.red(top));
        assertTrue("the field is his blue at the bottom: " + Integer.toHexString(bottom), Color.blue(bottom) > Color.red(bottom));
        assertEquals("the layer is opaque to the corners", 255, Color.alpha(bg.getPixel(2, 2)));
        Bitmap fg = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        icon.getForeground().setBounds(0, 0, size, size);
        icon.getForeground().draw(new Canvas(fg));
        assertEquals("the foreground carries nothing", 0, Color.alpha(fg.getPixel(size / 2, size / 2)));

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
