// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.*;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.io.File;
import java.io.FileOutputStream;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class IconSheetTest {
    @Test public void sheet() throws Exception {
        android.content.Context c = org.robolectric.RuntimeEnvironment.getApplication();
        String[] names = {"map","list","set","image","layers","search","loc","plus","save","imp","sel","pin","line","poly","ruler","undo","redo","magnet","text","edit","copy","rot","scale","eye","eyeoff","vert","trash","nav","globe","lang","moon","info","upd","folder","more","draw","tools"};
        int cell = 220, cols = 6, rows = (names.length + cols - 1) / cols;
        Bitmap b = Bitmap.createBitmap(cell * cols, cell * rows, Bitmap.Config.ARGB_8888); Canvas cv = new Canvas(b); cv.drawColor(0xFF1B232B);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG); tp.setColor(0xFFE8EDF3); tp.setTextSize(26); tp.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < names.length; i++) {
            Icon ic = new Icon(c, names[i], 0xFF4C88C8); ic.measure(View.MeasureSpec.makeMeasureSpec(120, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(120, View.MeasureSpec.EXACTLY)); ic.layout(0, 0, 120, 120);
            cv.save(); cv.translate((i % cols) * cell + 50, (i / cols) * cell + 30); ic.draw(cv); cv.restore();
            cv.drawText(names[i], (i % cols) * cell + cell / 2, (i / cols) * cell + 190, tp);
        }
        try (FileOutputStream o = new FileOutputStream(new File("/tmp/icons.png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
}
