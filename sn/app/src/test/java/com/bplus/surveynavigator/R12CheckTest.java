package com.bplus.surveynavigator;
import static org.junit.Assert.*;
import android.graphics.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
@RunWith(RobolectricTestRunner.class) @Config(sdk = 33) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class R12CheckTest {
    @Test public void tickIsCentredInBox() {
        CheckBoxView v = new CheckBoxView(RuntimeEnvironment.getApplication(), 0xFF3366CC, 0xFF888888, Color.WHITE, 10, 4);
        v.setChecked(true); v.measure(android.view.View.MeasureSpec.makeMeasureSpec(88, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(88, android.view.View.MeasureSpec.EXACTLY)); v.layout(0, 0, 88, 88);
        Bitmap b = Bitmap.createBitmap(88, 88, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        int x0 = 99, x1 = -1, y0 = 99, y1 = -1;
        for (int y = 8; y < 80; y++) for (int x = 8; x < 80; x++) { int c = b.getPixel(x, y); if (Color.red(c) > 200 && Color.green(c) > 200) { x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y); } }
        assertTrue(x1 > 0);
        assertEquals(44.0, (x0 + x1) / 2.0, 2.0); assertEquals(44.0, (y0 + y1) / 2.0, 2.0);
    }
}
