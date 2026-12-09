// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.ListView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;

/** Find text (approved Dec 9): the search lists matching labels and point names; picking one selects the text. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class FindTextTest {
    private MainActivity app() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }

    @Test public void findsLabelsAndPoints() {
        MainActivity a = app();
        Store.SText t = new Store.SText(); t.crs = "UTM:38"; t.text = "BOUNDARY"; t.e = 553000; t.n = 2734000;
        a.store.texts.add(t);
        a.cad.findDialog();
        AlertDialog d = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(d);
        ListView lv = findList(d);
        assertNotNull(lv);
        assertEquals(1, lv.getAdapter().getCount());
        // tap the match: map centres on it and the text becomes the selection
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
        lv.performItemClick(lv.getAdapter().getView(0, null, lv), 0, 0);
        assertEquals(2, a.cad.selKind);
        assertEquals(0, a.cad.selIdx);
    }

    private ListView findList(AlertDialog d) {
        android.view.ViewGroup vg = (android.view.ViewGroup) d.findViewById(android.R.id.content);
        return walk(vg);
    }
    private ListView walk(android.view.View v) {
        if (v instanceof ListView) return (ListView) v;
        if (v instanceof android.view.ViewGroup) { android.view.ViewGroup g = (android.view.ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) { ListView r = walk(g.getChildAt(i)); if (r != null) return r; } }
        return null;
    }
}
