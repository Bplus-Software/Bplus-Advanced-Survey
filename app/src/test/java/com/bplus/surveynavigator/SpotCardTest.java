// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.content.ClipboardManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** Long-press location card and the shape card's layer field (approved Dec 27). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class SpotCardTest {
    private MainActivity app(String crs) {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putString("crs", crs).commit();
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        return a;
    }
    private static View find(View v, String text) {
        if (v instanceof TextView && ((TextView) v).getText().toString().replace("\u2066", "").replace("\u2069", "").equals(text)) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View r = find(((ViewGroup) v).getChildAt(i), text);
            if (r != null) return r;
        }
        return null;
    }
    private static int count(View v, String text) {
        int n = v instanceof TextView && ((TextView) v).getText().toString().replace("\u2066", "").replace("\u2069", "").equals(text) ? 1 : 0;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) n += count(((ViewGroup) v).getChildAt(i), text);
        return n;
    }

    /** True when some value text on the card is selectable (long-press to select and copy). */
    private static boolean selectableNumber(View v, String marker) {
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            if (tv.getText().toString().contains(marker) && tv.isTextSelectable()) return true;
        }
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++)
            if (selectableNumber(((ViewGroup) v).getChildAt(i), marker)) return true;
        return false;
    }
    private static View described(View v, String description) {
        if (v.getContentDescription() != null && v.getContentDescription().toString().equals(description)) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View r = described(((ViewGroup) v).getChildAt(i), description);
            if (r != null) return r;
        }
        return null;
    }


    private static void collect(View v, java.util.List<String> out) {
        if (v instanceof TextView) out.add(((TextView) v).getText().toString());
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) collect(((ViewGroup) v).getChildAt(i), out);
    }

    private static String textContaining(View v, String marker) {
        java.util.List<String> all = new java.util.ArrayList<>();
        collect(v, all);
        for (String t : all) if (t.contains(marker)) return t;
        return null;
    }

    /** Release without dragging: the card names the spot in the project's system, then in WGS 84, and offers directions. */
    @Test public void releaseOpensTheLocationCard() {
        MainActivity a = app("UTM:38");
        a.map.getController().setZoom(19.0);
        a.map.getController().setCenter(new GeoPoint(24.7006, 46.7016));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        a.cad.openSpotCard(a.map.getWidth() / 2f, a.map.getHeight() / 2f);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertEquals(View.VISIBLE, a.cad.card.getVisibility());
        assertNotNull("the card is titled Location", find(a.cad.card, "Location"));
        assertNotNull("the project's own system leads", find(a.cad.card, Crs.fromKey("UTM:38").label));
        assertNotNull("WGS 84 is shown too", find(a.cad.card, "WGS 84"));
        assertNotNull("directions are offered", find(a.cad.card, "Directions in Google Maps"));
        assertTrue("the coordinates themselves can be selected and copied", selectableNumber(a.cad.card, "°"));
        assertNotNull("the pressed spot is marked on the map", a.cad.spotLat);
    }

    /** The card closes back to the map without a selection. */
    @Test public void closeReturnsToTheMap() {
        MainActivity a = app("UTM:38");
        a.cad.openSpotCard(10f, 10f);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        a.cad.closeCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertNull("the spot is cleared", a.cad.spotLat);
        assertNull("nothing stays selected", find(a.cad.card, "Location"));
    }

    /** The layer moved out of the subtitle into a field, and the grid no longer carries a Layer cell. */
    @Test public void shapeCardShowsLayerAsAField() {
        MainActivity a = app("UTM:38");
        Store.SLine l = new Store.SLine();
        l.crs = "UTM:38"; l.layer = "KML"; l.sourceName = "Test line";
        l.pts.add(new double[]{554500, 2736500}); l.pts.add(new double[]{554560, 2736560});
        a.store.lines.add(l);
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.refreshCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        assertNotNull("the layer value is a field", find(a.cad.card, "KML"));
        assertNotNull("with its own label", find(a.cad.card, "Layer"));
        assertNotNull("the shape type stays under the name", find(a.cad.card, "Line"));
        assertEquals("the Layer cell left the grid", 1, count(a.cad.card, "Layer"));
        assertNull("the old subtitle is gone", find(a.cad.card, "Line · Layer: KML"));
    }

    /** A lat/lon project still shows real UTM in the first block, never degrees printed as metres (Basem, Dec 28). */
    @Test public void geographicProjectShowsUtmInMetres() {
        MainActivity a = app("GEO");
        a.map.getController().setZoom(19.0);
        a.map.getController().setCenter(new GeoPoint(21.3912858, 39.2879797));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        a.cad.openSpotCard(a.map.getWidth() / 2f, a.map.getHeight() / 2f);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        String label = textContaining(a.cad.card, "UTM ");
        assertNotNull("the first block names a UTM zone", label);
        assertTrue("a zoned UTM label with its EPSG code: " + label,
                java.util.regex.Pattern.compile("^UTM \\d{1,2}[NS] - WGS84 \\(EPSG:32[67]\\d{2}\\)$").matcher(label).matches());
        String utm = textContaining(a.cad.card, " E,");
        assertNotNull("a UTM line is shown", utm);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(\\d+\\.\\d{3}) E,(\\d+\\.\\d{3}) N$").matcher(utm);
        assertTrue("easting then northing, three decimals, comma between: " + utm, m.matches());
        double e = Double.parseDouble(m.group(1)), n = Double.parseDouble(m.group(2));
        assertTrue("a UTM easting in metres, not a longitude: " + e, e > 100000 && e < 900000);
        assertTrue("a UTM northing in metres, not a latitude: " + n, n > 1000000 && n < 10000000);
        String wgs = textContaining(a.cad.card, "° N,");
        assertNotNull("the WGS 84 line is shown", wgs);
        assertTrue("latitude then longitude, seven decimals, comma with no space: " + wgs,
                java.util.regex.Pattern.compile("^\\d+\\.\\d{7}° N,\\d+\\.\\d{7}° E$").matcher(wgs).matches());
        assertNotNull("WGS 84 is still labelled", find(a.cad.card, "WGS 84"));
    }

    /** Copy takes the whole line, exactly as it reads on the card. */
    @Test public void copyTakesTheWholeLine() {
        MainActivity a = app("GEO");
        a.map.getController().setZoom(19.0);
        a.map.getController().setCenter(new GeoPoint(21.3912858, 39.2879797));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        a.cad.openSpotCard(a.map.getWidth() / 2f, a.map.getHeight() / 2f);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        String utm = textContaining(a.cad.card, " E,");
        assertNotNull(utm);
        View copy = described(a.cad.card, "Copy");
        assertNotNull(copy);
        copy.performClick();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        ClipboardManager cm = (ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        assertEquals("the copied text is the row itself", utm, cm.getPrimaryClip().getItemAt(0).getText().toString());
    }

    /** The hairline between the values and the property icons stays in Simple mode (Basem, Dec 28). */
    @Test public void simpleModeKeepsTheDividerUnderTheValues() {
        MainActivity a = app("UTM:38");
        a.store.prefs.edit().putBoolean("simpleMode", true).commit();
        Store.SLine l = new Store.SLine();
        l.crs = "UTM:38"; l.layer = "KML"; l.sourceName = "Test line";
        l.pts.add(new double[]{554500, 2736500}); l.pts.add(new double[]{554560, 2736560});
        a.store.lines.add(l);
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.refreshCard();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View layerLabel = find(a.cad.card, "Layer");
        assertNotNull("the layer field is there", layerLabel);
        View valuesRow = (View) layerLabel.getParent().getParent();
        int idx = -1;
        for (int i = 0; i < a.cad.card.getChildCount(); i++) if (a.cad.card.getChildAt(i) == valuesRow) idx = i;
        assertTrue("the values row is in the card", idx >= 0);
        View after = a.cad.card.getChildAt(idx + 1);
        assertFalse("a hairline, not a row, follows the values", after instanceof ViewGroup);
        assertEquals("hairline height", a.ui.dp(1), after.getLayoutParams().height);
    }
}
