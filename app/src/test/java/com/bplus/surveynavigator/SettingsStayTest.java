// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class SettingsStayTest {
    private ActivityController<MainActivity> controller;
    private MainActivity a;
    @Before public void setup() {
        android.app.Application app = RuntimeEnvironment.getApplication();
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION);
        app.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putString("map", "nomap").commit();
        controller = Robolectric.buildActivity(MainActivity.class).setup(); a = controller.get();
        layout(); click(find(a.getWindow().getDecorView(), "Settings")); layout();
        expandAll();   // Settings is sections now: open them so the rows below can be found (Basem, Dec 31)
    }
    /** every section heading carries a closed chevron; click them all */
    private void expandAll() {
        for (int pass = 0; pass < 10; pass++) {
            java.util.List<View> heads = new java.util.ArrayList<>(), bodies = new java.util.ArrayList<>();
            collectTag(a.getWindow().getDecorView(), "sec-head", heads);
            collectTag(a.getWindow().getDecorView(), "sec-body", bodies);
            if (heads.isEmpty() || heads.size() != bodies.size()) return;
            boolean any = false;
            for (int i = 0; i < heads.size(); i++) if (bodies.get(i).getVisibility() != View.VISIBLE) { click(heads.get(i)); any = true; }
            layout();
            if (!any) return;
        }
    }
    private static void collectTag(View v, String tag, java.util.List<View> out) {
        if (tag.equals(String.valueOf(v.getTag()))) out.add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collectTag(((ViewGroup) v).getChildAt(i), tag, out);
    }
    private static void collectHeads(View v, java.util.List<TextView> out) {
        if (v instanceof TextView && (((TextView) v).getText().toString().endsWith("\u25b8")) || ((TextView) v).getText().toString().endsWith("\u25c2")) out.add((TextView) v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collectHeads(((ViewGroup) v).getChildAt(i), out);
    }
    private void layout() {
        View root = a.getWindow().getDecorView(); int w = a.ui.dp(360), h = a.ui.dp(760);
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, w, h); ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static View find(View v, String text) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText())) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View hit = find(((ViewGroup) v).getChildAt(i), text); if (hit != null) return hit;
        }
        return null;
    }
    private static <T extends View> T findKind(View v, Class<T> type) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (type.isInstance(v)) return type.cast(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            T hit = findKind(((ViewGroup) v).getChildAt(i), type); if (hit != null) return hit;
        }
        return null;
    }
    private static View clickable(View v) {
        assertNotNull(v);
        while (!v.hasOnClickListeners() && v.getParent() instanceof View) v = (View) v.getParent();
        assertTrue(v.hasOnClickListeners()); return v;
    }
    private static void click(View v) { assertTrue(clickable(v).performClick()); }
    private ScrollView scroll() { ScrollView sv = findKind(a.getWindow().getDecorView(), ScrollView.class); assertNotNull(sv); return sv; }
    private void press(String text) { click(find(a.getWindow().getDecorView(), text)); layout(); }
    private void pick(String title, String value) {
        press(title); Dialog d = a.openSheet; assertNotNull(d);
        click(find(d.getWindow().getDecorView(), value)); layout();
    }
    private int moveToCard(int card, int offset) {
        ScrollView sv = scroll(); sv.scrollTo(0, ((ViewGroup) sv.getChildAt(0)).getChildAt(card).getTop() + a.ui.dp(offset));
        return sv.getScrollY();
    }
    private void stays() { assertFalse(a.isFinishing()); assertFalse(a.isDestroyed()); assertFalse(a.map.isShown()); assertTrue(scroll().isShown()); }
    private Switch switchFor(String label) {
        Switch sw = findKind(clickable(find(a.getWindow().getDecorView(), label)), Switch.class); assertNotNull(sw); return sw;
    }

    @Test public void choicesAndRepeatedSwitchTapsStayInSettingsWithoutRecreation() throws Exception {
        MainActivity original = a; press("Advanced");
        int y = moveToCard(1, 16); assertTrue(y > 0);
        press("Snap to nearby points");
        assertSame(original, controller.get()); stays(); assertEquals(y, scroll().getScrollY());
        assertFalse(switchFor("Snap to nearby points").isChecked());
        java.lang.reflect.Field f = CadUi.class.getDeclaredField("snapOn"); f.setAccessible(true); assertFalse(f.getBoolean(a.cad));
        pick("Arrival distance", "5 m"); stays(); assertEquals(5f, a.store.tolerance(), 0.01f);
        assertNotNull(find(a.getWindow().getDecorView(), "Custom system (Transverse Mercator)"));
        moveToCard(3, 10);
        for (boolean expected : new boolean[]{false, true}) {
            assertTrue(switchFor("Text background").performClick()); layout(); stays();
            assertEquals(expected, a.store.prefs.getBoolean("labelBg", true));
            assertEquals(expected, switchFor("Text background").isChecked());
        }
    }

    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test public void joinToleranceDefaultsTo25cmAndStaysInSettings() throws Exception {
        assertEquals(0.25f, a.store.prefs.getFloat("joinTol", 0.25f), 0f);
        assertNotNull(find(a.getWindow().getDecorView(), "Join tolerance"));
        assertNotNull(find(a.getWindow().getDecorView(), "25 cm"));
        int y = moveToCard(1, 0); assertTrue(y > 0);
        capture("join-tolerance-setting.png");
        pick("Join tolerance", "10 cm");
        stays(); assertEquals(0.10f, a.store.prefs.getFloat("joinTol", 0.25f), 1e-6f);
        assertNotNull(find(a.getWindow().getDecorView(), "10 cm"));
    }
    @Test public void geoidAndFixedMapShortcutsSurviveExplicitNavigation() {
        moveToCard(4, 10);
        press("EGM2008"); stays(); assertEquals("egm2008", Geoid.model(a));
        a.store.prefs.edit().putFloat("railX", 0f).putFloat("railY", 0.25f).apply();
        int y = moveToCard(1, 18);
        assertNull(find(a.getWindow().getDecorView(),"Map button position")); stays();
        press("Map"); layout();
        assertTrue(a.map.isShown()); assertTrue(a.railLeftPx() > a.map.getWidth() / 2f);
        assertEquals(.25f,a.store.prefs.getFloat("railY",-1),0f);
        press("Settings"); stays(); assertEquals(y, scroll().getScrollY());
    }

    @Test public void themeAndLanguageChangesKeepSettingsPlace() {
        press("Advanced"); int y = moveToCard(2, 18); assertTrue(y > 0);
        pick("Theme", "Dark");
        a = controller.get(); layout();
        if (!a.ui.dark) { controller.recreate(); a = controller.get(); layout(); }
        stays(); assertTrue(a.ui.dark); assertEquals(y, scroll().getScrollY());
        assertNotNull(find(a.getWindow().getDecorView(), "Custom system (Transverse Mercator)"));
        pick("Language", "العربية");
        a = controller.get(); layout();
        if (!a.ui.ar) { controller.recreate(); a = controller.get(); layout(); }
        stays(); assertTrue(a.ui.ar); assertTrue(a.ui.dark);
        int start = ((ViewGroup) scroll().getChildAt(0)).getChildAt(2).getTop();
        // Arabic rows are shorter, so the same place can sit past the end of the list: the screen then rests at its end
        View colv = ((ViewGroup) scroll().getChildAt(0));
        int maxScroll = Math.max(0, colv.getHeight() - scroll().getHeight());
        assertEquals(Math.min(start + a.ui.dp(18), maxScroll), scroll().getScrollY());
        assertNotNull(find(a.getWindow().getDecorView(), "نظام مخصص (Transverse Mercator)"));
    }

    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test public void ordinaryChangeScreenCapturesShowSameSection() throws Exception {
        int y = moveToCard(1, 0); assertTrue(y > 0);
        capture("survey-settings-snap-before.png");
        assertTrue(switchFor("Snap to nearby points").performClick()); layout(); stays();
        assertEquals(y, scroll().getScrollY()); assertFalse(switchFor("Snap to nearby points").isChecked());
        capture("survey-settings-snap-after.png");
    }
    private void capture(String name) throws java.io.IOException {
        View root = a.getWindow().getDecorView();
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(root.getWidth(),root.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
        root.draw(new android.graphics.Canvas(b));
        java.io.File dir = new java.io.File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(dir, name))) {
            b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
        }
    }

    @Test public void transparencyKeepsSettingsAndAppliesValueAfterRecreation() {
        SeekBar seek = findKind(scroll(), SeekBar.class); assertNotNull(seek);
        long t = android.os.SystemClock.uptimeMillis();
        float x = seek.getWidth() * 0.24f, y = seek.getHeight() / 2f;
        for (int action : new int[]{android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP}) {
            android.view.MotionEvent e = android.view.MotionEvent.obtain(t, t, action, x, y, 0);
            seek.onTouchEvent(e); e.recycle();
        }
        int alpha = a.store.prefs.getInt("panelAlpha", 85); assertNotEquals(85, alpha);
        a = controller.get(); layout();
        if ((a.ui.card >>> 24) != Math.round(alpha * 255 / 100f)) { controller.recreate(); a = controller.get(); layout(); }
        stays(); assertEquals(Math.round(alpha * 255 / 100f), a.ui.card >>> 24);
    }
}
