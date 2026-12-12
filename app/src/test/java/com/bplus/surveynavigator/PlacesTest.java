// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Places search (approved Dec 11): relay parsing, URL, submit-only search sheet render (Points | Places). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PlacesTest {
    private MainActivity app(String lang) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", lang).putString("theme", "dark").putBoolean("placesSearchEnabled", true).commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void urlAndParse() {
        assertEquals("https://x.test/search?q=%D8%A7%D9%84%D9%8A%D8%A7%D8%B3%D9%85%D9%8A%D9%86&lang=ar",
                Places.url("https://x.test/search", "الياسمين", "ar"));
        String body = "{\"results\":[{\"name\":\"King Fahd Road\",\"context\":\"Al Mu'tamarat, Riyadh\",\"lat\":24.681,\"lon\":46.687,\"bbox\":[24.668,46.680,24.694,46.695]},{\"name\":\"Al Yasmin District\",\"context\":\"Riyadh\",\"lat\":24.81,\"lon\":46.65}]}";
        List<Places.R> rs = Places.parse(body);
        assertEquals(2, rs.size());
        assertEquals("King Fahd Road", rs.get(0).name);
        assertEquals(24.694, rs.get(0).bbox.getLatNorth(), 1e-9);
        assertEquals(46.680, rs.get(0).bbox.getLonWest(), 1e-9);
        assertNull(rs.get(1).bbox);
        assertNull(Places.parse("nope"));
        assertNull(Places.parse(null));
        // relay errors are NOT empty results: parse rejects them, errorOf surfaces the reason (Dec 11)
        assertNull(Places.parse("{\"results\":[],\"error\":\"upstream\"}"));
        assertEquals("daily_cap", Places.errorOf("{\"results\":[],\"error\":\"daily_cap\"}"));
        assertEquals("upstream", Places.errorOf("{\"results\":[],\"error\":\"upstream\"}"));
        assertNull(Places.errorOf("{\"results\":[]}"));
        assertNull(Places.errorOf(null));
        assertTrue(Places.configured());   // live relay URL baked Dec 11
    }

    @Test public void busyIsNotNoResults() {   // 429 (relay busy) must never look like an empty result set (Dec 12)
        assertEquals("busy", Places.errorOf(429, "{\"results\":[]}"));
        assertEquals("daily_cap", Places.errorOf(503, "{\"results\":[],\"error\":\"daily_cap\"}"));
        assertNull(Places.errorOf(200, "{\"results\":[]}"));
        java.util.List<Places.R> rs = Places.parse("{\"results\":[]}");   // genuine no-results stays an empty list, not an error
        assertNotNull(rs); assertTrue(rs.isEmpty());
    }

    @Test public void rendersPlacesSheet() throws Exception {
        render("en"); render("ar");
    }

    /** Tapping a result closes the sheet and drops a marker on the map (Basem Dec 11 wants the marker seen). */
    @Test public void rendersMarkerAfterTap() throws Exception {
        MainActivity a = app("en");
        View root0 = a.getWindow().getDecorView();
        root0.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY));
        root0.layout(0, 0, 1080, 2280);
        android.app.Dialog d0;
        while ((d0 = ShadowDialog.getLatestDialog()) != null && d0.isShowing()) d0.dismiss();  // clear first-run sheets
        Method m = MainActivity.class.getDeclaredMethod("searchSheet"); m.setAccessible(true); m.invoke(a);
        View v = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        for (TextView t : all(v)) if (t.getText().toString().equals("Places")) t.performClick();
        LinearLayout res = v.findViewWithTag("placesResults");
        List<Places.R> rs = new ArrayList<>();
        Places.R r1 = new Places.R(); r1.name = "King Fahd Road"; r1.context = "Al Mu'tamarat, Riyadh"; r1.lat = 24.68; r1.lon = 46.68; rs.add(r1);
        Method m2 = MainActivity.class.getDeclaredMethod("showPlaceResults", LinearLayout.class, List.class, android.app.Dialog.class);
        m2.setAccessible(true); m2.invoke(a, res, rs, ShadowDialog.getLatestDialog());
        res.getChildAt(0).performClick();
        org.robolectric.Shadows.shadowOf(a.getMainLooper()).idle();
        assertFalse(ShadowDialog.getLatestDialog().isShowing());
        java.lang.reflect.Field pm = MainActivity.class.getDeclaredField("placeMarker"); pm.setAccessible(true);
        assertNotNull(pm.get(a));
        java.lang.reflect.Field ec = MainActivity.class.getDeclaredField("emptyCard"); ec.setAccessible(true);
        ((View) ec.get(a)).setVisibility(View.GONE);  // empty-project card re-shows on refresh; hide right before drawing
        View root = a.getWindow().getDecorView();
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 1080, 2280);
        Bitmap b = Bitmap.createBitmap(1080, 2280, Bitmap.Config.ARGB_8888); root.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File("render-search-marker.png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
    private void render(String lang) throws Exception {
        MainActivity a = app(lang);
        Method m = MainActivity.class.getDeclaredMethod("searchSheet"); m.setAccessible(true); m.invoke(a);
        View v = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        // flip to Places and inject two results as the relay would return them
        List<String> before = texts(v);
        TextView places = null;
        for (TextView t : all(v)) if (t.getText().toString().equals(lang.equals("ar") ? "الأماكن" : "Places")) places = t;
        assertNotNull(places); places.performClick();
        for (TextView t : all(v)) if (t.getText().toString().equals(lang.equals("ar") ? "العالم · عبر الإنترنت" : "World · online")) t.performClick();
        LinearLayout res = v.findViewWithTag("placesResults");
        assertNotNull(res);
        android.widget.EditText q = null;
        for (TextView t : all(v)) if (t instanceof android.widget.EditText) q = (android.widget.EditText) t;
        assertNotNull(q); System.out.println("HINT[" + lang + "]=" + q.getHint());
        List<Places.R> rs = new ArrayList<>();
        boolean ar = lang.equals("ar");
        Places.R r1 = new Places.R(); r1.name = ar ? "طريق الملك فهد" : "King Fahd Road"; r1.context = ar ? "حي المعذر، الرياض" : "Al Mu'tamarat, Riyadh"; r1.lat = 24.68; r1.lon = 46.68; rs.add(r1);
        Places.R r2 = new Places.R(); r2.name = ar ? "طريق الملك فهد" : "King Fahd Road"; r2.context = ar ? "حي النخيل، الرياض" : "Al Nakheel District, Riyadh"; r2.lat = 24.75; r2.lon = 46.65; rs.add(r2);
        Method m2 = MainActivity.class.getDeclaredMethod("showPlaceResults", LinearLayout.class, List.class, android.app.Dialog.class);
        m2.setAccessible(true); m2.invoke(a, res, rs, ShadowDialog.getLatestDialog());
        v = ShadowDialog.getLatestDialog().getWindow().getDecorView();
        assertTrue(has(texts(v), ar ? "طريق الملك فهد" : "King Fahd Road"));
        assertTrue(has(texts(v), "OpenStreetMap"));
        // Geoapify's Free plan requires a tappable follow-link, not just text (Dec 11)
        TextView attr = null;
        for (TextView t : all(v)) if (t.getText().toString().contains("Geoapify")) attr = t;
        assertNotNull(attr); assertTrue(attr.hasOnClickListeners());
        attr.performClick();
        android.content.Intent i = org.robolectric.Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedActivity();
        assertNotNull(i); assertEquals(android.content.Intent.ACTION_VIEW, i.getAction());
        assertEquals("https://www.geoapify.com/", i.getData().toString());
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.AT_MOST));
        int w = v.getMeasuredWidth(), h = v.getMeasuredHeight(); v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File("render-search-places-" + lang + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }
    private static List<TextView> all(View v) {
        List<TextView> out = new ArrayList<>();
        if (v instanceof TextView) out.add((TextView) v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) out.addAll(all(((ViewGroup) v).getChildAt(i)));
        return out;
    }
    private static List<String> texts(View v) { List<String> out = new ArrayList<>(); for (TextView t : all(v)) out.add(t.getText().toString()); return out; }
    private static boolean has(List<String> ts, String sub) { for (String t : ts) if (t.contains(sub)) return true; return false; }
}
