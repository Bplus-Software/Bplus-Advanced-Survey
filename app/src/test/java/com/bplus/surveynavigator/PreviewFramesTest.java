// Survey Navigator - GPLv3-or-later. See LICENSE.
// Throwaway preview harness for the frames sent to Basem. It changes no app code.
package com.bplus.surveynavigator;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.widget.TextView;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.Shadows;
import org.robolectric.shadows.ShadowLooper;

import java.io.File;
import java.io.FileOutputStream;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PreviewFramesTest {
    private MainActivity a;
    private static final String DIR = "/tmp/preview";

    private void start(String crs, boolean simple) {
        Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear()
                .putString("lang", "ar").putString("theme", "dark").putString("map", "nomap").putString("crs", crs)
                .putBoolean("simpleMode", simple).commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }

    private void layout() {
        View root = a.getWindow().getDecorView();
        int w = a.getResources().getDisplayMetrics().widthPixels, h = a.getResources().getDisplayMetrics().heightPixels;
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        for (int i = 0; i < 4; i++) {
            root.forceLayout();
            root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            root.layout(0, 0, w, h);
            root.getViewTreeObserver().dispatchOnPreDraw();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        }
    }

    private void save(Bitmap b, String name) {
        try {
            File d = new File(DIR);
            d.mkdirs();
            try (FileOutputStream f = new FileOutputStream(new File(d, name))) {
                b.compress(Bitmap.CompressFormat.PNG, 100, f);
            }
        } catch (Exception e) { throw new RuntimeException(e); }
    }

    private Bitmap screen() {
        View root = a.getWindow().getDecorView();
        Bitmap b = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        return b;
    }

    /** The long-press location card in a lat/lon project: UTM first, then WGS 84, each on one copyable line. */
    @Test public void locationCard() {
        start("GEO", false);
        a.map.getController().setZoom(18.0);
        a.map.getController().setCenter(new GeoPoint(21.3912858, 39.2879797));
        layout();
        a.cad.openSpotCard(a.map.getWidth() / 2f, a.map.getHeight() / 2f);
        layout();
        Bitmap full = screen();
        save(full, "location-card.png");
        // the card alone, cropped and enlarged
        View card = a.cad.cardWrap;
        int[] loc = new int[2];
        card.getLocationInWindow(loc);
        int x = Math.max(0, loc[0] - 12), y = Math.max(0, loc[1] - 12);
        int w = Math.min(full.getWidth() - x, card.getWidth() + 24), h = Math.min(full.getHeight() - y, card.getHeight() + 24);
        Bitmap crop = Bitmap.createBitmap(full, x, y, w, h);
        save(Bitmap.createScaledBitmap(crop, w * 2, h * 2, true), "location-card-zoom.png");
    }

    /** The line card in Simple mode, the way it looks with a KML line selected (dividers restored). */
    @Test public void lineCardSimple() {
        start("GEO", true);
        Store.SLine l = new Store.SLine();
        l.crs = "GEO"; l.layer = "KML"; l.sourceName = "عدي بن عمرو";
        l.pts.add(new double[]{21.3912, 39.2879}); l.pts.add(new double[]{21.3916, 39.2884}); l.pts.add(new double[]{21.3919, 39.2881});
        a.store.lines.add(l);
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.refreshCard();
        layout();
        Bitmap full = screen();
        save(full, "line-card-simple.png");
        View card = a.cad.cardWrap;
        int[] loc = new int[2];
        card.getLocationInWindow(loc);
        int x = Math.max(0, loc[0] - 12), y = Math.max(0, loc[1] - 12);
        int w = Math.min(full.getWidth() - x, card.getWidth() + 24), h = Math.min(full.getHeight() - y, card.getHeight() + 24);
        Bitmap crop = Bitmap.createBitmap(full, x, y, w, h);
        save(Bitmap.createScaledBitmap(crop, w * 2, h * 2, true), "line-card-simple-zoom.png");
    }

    /** Four professional marker styles on the same spot, numbered, for him to pick. */
    @Test public void markerOptions() {
        int tile = 520, pad = 40;
        Bitmap sheet = Bitmap.createBitmap(tile * 2 + pad * 3, tile * 2 + pad * 3 + 90, Bitmap.Config.ARGB_8888);
        Canvas sc = new Canvas(sheet);
        sc.drawColor(0xFFEDF1F6);
        Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
        label.setColor(0xFF1B3247);
        label.setTextSize(38);
        label.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        for (int i = 0; i < 4; i++) {
            int cx = pad + (i % 2) * (tile + pad);
            int cy = pad + 70 + (i / 2) * (tile + pad);
            Bitmap t = Bitmap.createBitmap(tile, tile, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(t);
            drawMapBackdrop(c, tile);
            float x = tile / 2f, y = tile / 2f + 60;
            switch (i) {
                case 0: pinMarker(c, x, y, 0xFFD32F2F); break;
                case 1: reticleMarker(c, x, y); break;
                case 2: pinWithReticle(c, x, y); break;
                case 3: surveyTarget(c, x, y); break;
            }
            sc.drawBitmap(t, (float) cx, (float) cy, null);
            sc.drawText(String.valueOf(i + 1), cx + 14, cy + 46, label);
        }
        save(sheet, "marker-options.png");
    }

    /** Marker option 1 as the app now draws it, on the same map backdrop. */
    @Test public void approvedMarker() {
        start("GEO", false);
        int tile = 720;
        Bitmap t = Bitmap.createBitmap(tile, tile, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(t);
        drawMapBackdrop(c, tile);
        SpotCard.marker(c, tile / 2f, tile / 2f + 90, a.ui);
        save(t, "marker-option-1.png");
    }

    private void drawMapBackdrop(Canvas c, int size) {
        Paint p = new Paint();
        p.setShader(new LinearGradient(0, 0, size, size, 0xFF5C6B57, 0xFF8A8570, android.graphics.Shader.TileMode.CLAMP));
        c.drawRect(0, 0, size, size, p);
        Paint road = new Paint(Paint.ANTI_ALIAS_FLAG);
        road.setColor(0x33FFFFFF); road.setStyle(Paint.Style.STROKE); road.setStrokeWidth(3);
        for (int i = 1; i < 6; i++) {
            c.drawLine(0, i * size / 6f, size, i * size / 6f + 30, road);
            c.drawLine(i * size / 6f, 0, i * size / 6f - 20, size, road);
        }
    }

    /** 1: the classic pin, solid, with a white centre dot. */
    private void pinMarker(Canvas c, float x, float y, int color) {
        float r = 46;
        float cy = y - 96;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x55000000);
        c.drawOval(new RectF(x - 26, y - 14, x + 26, y + 10), p);
        Path pin = new Path();
        pin.addCircle(x, cy, r, Path.Direction.CW);
        Path tail = new Path();
        tail.moveTo(x - 22, cy + r * 0.62f);
        tail.lineTo(x + 22, cy + r * 0.62f);
        tail.lineTo(x, y);
        tail.close();
        pin.op(tail, Path.Op.UNION);
        p.setColor(0xFFFFFFFF);
        Path halo = new Path(pin);
        Matrix m = new Matrix();
        m.setScale(1.08f, 1.08f, x, cy);
        halo.transform(m);
        c.drawPath(halo, p);
        p.setColor(color);
        c.drawPath(pin, p);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(x, cy, 15, p);
    }

    /** 2: a survey reticle: ring, four ticks, red centre. */
    private void reticleMarker(Canvas c, float x, float y) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x55000000);
        c.drawOval(new RectF(x - 26, y - 12, x + 26, y + 12), p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(16);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(x, y, 52, p);
        p.setStrokeWidth(9);
        p.setColor(0xFFD32F2F);
        c.drawCircle(x, y, 52, p);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(12);
        p.setColor(0xFFFFFFFF);
        for (int k = 0; k < 4; k++) {
            double ang = Math.toRadians(90 * k);
            float x0 = (float) (x + Math.cos(ang) * 66), y0 = (float) (y + Math.sin(ang) * 66);
            float x1 = (float) (x + Math.cos(ang) * 92), y1 = (float) (y + Math.sin(ang) * 92);
            c.drawLine(x0, y0, x1, y1, p);
            p.setColor(0xFFD32F2F);
            c.drawLine(x0, y0, x1, y1, p);
            p.setColor(0xFFFFFFFF);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFD32F2F);
        c.drawCircle(x, y, 20, p);
    }

    /** 3: a pin whose head carries a white crosshair. */
    private void pinWithReticle(Canvas c, float x, float y) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x55000000);
        c.drawOval(new RectF(x - 26, y - 14, x + 26, y + 10), p);
        float cy = y - 96, r = 48;
        Path pin = new Path();
        pin.addCircle(x, cy, r, Path.Direction.CW);
        Path tail = new Path();
        tail.moveTo(x - 22, cy + r * 0.62f);
        tail.lineTo(x + 22, cy + r * 0.62f);
        tail.lineTo(x, y);
        tail.close();
        pin.op(tail, Path.Op.UNION);
        p.setColor(0xFFFFFFFF);
        Path halo = new Path(pin);
        Matrix m = new Matrix();
        m.setScale(1.08f, 1.08f, x, cy);
        halo.transform(m);
        c.drawPath(halo, p);
        p.setColor(0xFFD32F2F);
        c.drawPath(pin, p);
        p.setColor(0xFFFFFFFF);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(6);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(x - 18, cy, x + 18, cy, p);
        c.drawLine(x, cy - 18, x, cy + 18, p);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(x, cy, 5, p);
    }

    /** 4: an accuracy disc: a translucent ring, a solid point and a short pointer. */
    private void surveyTarget(Canvas c, float x, float y) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0x55000000);
        c.drawOval(new RectF(x - 26, y - 12, x + 26, y + 10), p);
        float cy = y - 54;
        p.setColor(0x33D32F2F);
        c.drawCircle(x, cy, 96, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(10);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(x, cy, 96, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(x, cy, 34, p);
        p.setColor(0xFFD32F2F);
        c.drawCircle(x, cy, 26, p);
        Path tail = new Path();
        tail.moveTo(x - 12, cy + 30);
        tail.lineTo(x + 12, cy + 30);
        tail.lineTo(x, y);
        tail.close();
        p.setColor(0xFFFFFFFF);
        Path halo = new Path(tail);
        Matrix m = new Matrix();
        m.setScale(1.25f, 1.12f, x, cy);
        halo.transform(m);
        c.drawPath(halo, p);
        p.setColor(0xFFD32F2F);
        c.drawPath(tail, p);
    }
}
