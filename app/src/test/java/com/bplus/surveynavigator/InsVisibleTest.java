// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.Point;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

/** Hidden-layer guard for block inserts (his "ضيفها", Dec 10): an insert whose def and every member sit on
    hidden layers is drawn nowhere, so neither the tap pick nor the box select may catch it; a partially
    visible block stays selectable; a def-less insert is never box-selected. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class InsVisibleTest {
    private MainActivity a; private Store s;
    private void setup() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] old = new File(c.getFilesDir(), "projects").listFiles(); if (old != null) for (File q : old) q.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "light").putString("map", "street").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get(); s = a.store;
        View v = a.getWindow().getDecorView(); v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        double[] ll = Crs.fromKey(s.crsKey()).toLatLon(553030, 2734035); a.map.getController().setCenter(new GeoPoint(ll[0], ll[1])); a.map.getController().setZoom(18.0);
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 1080, 2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private Store.SLine member(String layer) {
        Store.SLine m = new Store.SLine(); m.crs = s.crsKey(); m.layer = layer; m.kind = ""; m.closed = true;
        m.pts.add(new double[]{-5, -5}); m.pts.add(new double[]{5, -5}); m.pts.add(new double[]{5, 5}); m.pts.add(new double[]{-5, 5});
        return m;
    }
    private Store.SIns blockAt(String name, String memberLayer, double e, double n) {
        Store.SBlk bk = new Store.SBlk(name); bk.members.add(member(memberLayer)); s.blocks.add(bk);
        Store.SIns ins = new Store.SIns(); ins.name = name; ins.crs = s.crsKey(); ins.e = e; ins.n = n; ins.sx = 1; ins.sy = 1; ins.rot = 0;
        s.inserts.add(ins); return ins;
    }
    private Point px(double e, double n) { double[] ll = Crs.fromKey(s.crsKey()).toLatLon(e, n); Point p = new Point(); a.map.getProjection().toPixels(new GeoPoint(ll[0], ll[1]), p); return p; }
    private MotionEvent ev(int action, float x, float y) { long t = SystemClock.uptimeMillis(); return MotionEvent.obtain(t, t, action, x, y, 0); }

    @Test public void tapPickSkipsHiddenInsert() {
        setup();
        blockAt("TREE", "TREES", 553100, 2734100);
        s.hidden.add("TREES");
        Point p = px(553100, 2734100);
        a.cad.pick(ev(MotionEvent.ACTION_UP, p.x + 4, p.y + 4));
        assertTrue("a fully hidden block is not tap-picked", a.cad.selIns.isEmpty());
        assertEquals(0, a.cad.selTotal());
        s.hidden.remove("TREES");   // unhide: the same tap selects again
        a.cad.pick(ev(MotionEvent.ACTION_UP, p.x + 4, p.y + 4));
        assertEquals(1, a.cad.selIns.size()); assertEquals(Integer.valueOf(0), a.cad.selIns.get(0));
    }

    @Test public void boxSelectSkipsHiddenInsert() {
        setup();
        blockAt("TREE", "TREES", 553100, 2734100);
        blockAt("POLE", "POLES", 553160, 2734160);
        s.hidden.add("TREES");
        Point lo = px(553050, 2734050), hi = px(553200, 2734200);
        a.cad.applyBoxSelect(Math.min(lo.x, hi.x), Math.min(lo.y, hi.y), Math.max(lo.x, hi.x), Math.max(lo.y, hi.y), true, a.map);
        assertEquals("the box catches only the visible block", 1, a.cad.selIns.size());
        assertEquals(Integer.valueOf(1), a.cad.selIns.get(0));
    }

    @Test public void partiallyVisibleBlockStaysSelectable() {
        setup();
        Store.SBlk bk = new Store.SBlk("MIX"); bk.members.add(member("HIDDENLYR")); bk.members.add(member("0")); s.blocks.add(bk);
        Store.SIns ins = new Store.SIns(); ins.name = "MIX"; ins.crs = s.crsKey(); ins.e = 553100; ins.n = 2734100; ins.sx = 1; ins.sy = 1;
        s.inserts.add(ins);
        s.hidden.add("HIDDENLYR");
        Point p = px(553100, 2734100);
        a.cad.pick(ev(MotionEvent.ACTION_UP, p.x + 4, p.y + 4));
        assertEquals("one visible member keeps the block tap-pickable", 1, a.cad.selIns.size());
        a.cad.clearSel();
        a.cad.applyBoxSelect(p.x - 40, p.y - 40, p.x + 40, p.y + 40, true, a.map);
        assertEquals("one visible member keeps the block box-selectable", 1, a.cad.selIns.size());
    }

    @Test public void defLessInsertNotBoxSelected() {
        setup();
        Store.SIns ghost = new Store.SIns(); ghost.name = "GHOST"; ghost.crs = s.crsKey(); ghost.e = 553100; ghost.n = 2734100; ghost.sx = 1; ghost.sy = 1;
        s.inserts.add(ghost);
        Point p = px(553100, 2734100);
        a.cad.applyBoxSelect(p.x - 40, p.y - 40, p.x + 40, p.y + 40, true, a.map);
        assertTrue("an insert with no block definition draws nothing and is not box-selected", a.cad.selIns.isEmpty());
        assertEquals(0, a.cad.selTotal());
    }
}
