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

    /** Copy puts both numbers of the row on the clipboard. */
    @Test public void copyTakesBothNumbers() {
        MainActivity a = app("UTM:38");
        a.cad.openSpotCard(10f, 10f);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        View copy = described(a.cad.card, "Copy");
        assertNotNull("each row has a copy button", copy);
        copy.performClick();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        ClipboardManager cm = (ClipboardManager) a.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
        assertNotNull(cm.getPrimaryClip());
        String text = cm.getPrimaryClip().getItemAt(0).getText().toString();
        assertTrue("both numbers are copied", text.contains("E ") && text.contains("N "));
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
}
