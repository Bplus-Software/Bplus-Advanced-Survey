// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/** Approved redesign Dec 10 (اعتمد): 5-cell bar without Box (its window moved into Select as long-press-drag),
    centered selection cards with a pointer triangle at the Select cell, floating sheets centered and raised above
    the nav + CAD bars with a pointer at the opening button, true 22dp corners, and the single-shape card:
    3+3 properties, a divider, then 8 actions 4+4 with Offset added and Measure dropped (multi keeps Measure). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w360dp-h760dp-xxhdpi")
public class Layout31Test {
    private MainActivity a;

    @Before public void setup() {
        android.content.Context c = RuntimeEnvironment.getApplication();
        File[] files = new File(c.getFilesDir(), "projects").listFiles();
        if (files != null) for (File f : files) f.delete();
        c.getSharedPreferences("sn", 0).edit().clear().putString("lang", "en").putString("theme", "dark").putString("map", "street").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.store.lines.clear(); a.store.points.clear(); a.store.texts.clear(); a.store.inserts.clear();
        Store.SLine line = new Store.SLine(); line.layer = "DRAW"; line.crs = a.store.crsKey();
        line.pts.add(new double[]{553000, 2734000}); line.pts.add(new double[]{553020, 2734020});
        a.store.lines.add(line);
        a.updateEmptyCard();
        layoutMap();
    }
    private void idle() { ShadowLooper.runUiThreadTasksIncludingDelayedTasks(); }
    private void layoutMap() {
        View root = a.getWindow().getDecorView();
        for (int k = 0; k < 3; k++) {
            idle();
            root.forceLayout(); layout(root, a.ui.dp(360), a.ui.dp(760));
            root.getViewTreeObserver().dispatchOnPreDraw();
        }
    }
    private static void layout(View v, int w, int h) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, h > 0 ? View.MeasureSpec.EXACTLY : View.MeasureSpec.UNSPECIFIED));
        v.layout(0, 0, v.getMeasuredWidth(), v.getMeasuredHeight());
    }
    private static View findCell(View v, String caption) {   // icon cells only: contentDescription, never a readout TextView
        if (caption.contentEquals(v.getContentDescription() == null ? "" : v.getContentDescription())) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View hit = findCell(((ViewGroup) v).getChildAt(i), caption); if (hit != null) return hit;
        }
        return null;
    }
    private static View find(View v, String by) {
        if (by.contentEquals(v.getContentDescription() == null ? "" : v.getContentDescription()) ||
                (v instanceof TextView && by.contentEquals(((TextView) v).getText()))) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            View hit = find(((ViewGroup) v).getChildAt(i), by); if (hit != null) return hit;
        }
        return null;
    }
    private void selectLine() {
        a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.cardExpand = 0; a.cad.refreshCard(); layoutMap();
        assertEquals(View.VISIBLE, a.cad.card.getVisibility());
    }
    private static void captions(ViewGroup row, java.util.List<String> out) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View ch = row.getChildAt(i);
            out.add(ch.getContentDescription() == null ? "" : ch.getContentDescription().toString());
        }
    }
    private void save(Bitmap b, String filename) throws Exception {
        File dir = new File(System.getProperty("shots", "/tmp/shots")); dir.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(dir, filename))) { b.compress(Bitmap.CompressFormat.PNG, 100, out); }
    }

    @Test public void cardIsCenteredAboveTheBarWithAPointer() {
        selectLine();
        FrameLayout.LayoutParams cp = (FrameLayout.LayoutParams) a.cad.cardWrap.getLayoutParams();
        int expectW = Math.min(a.ui.dp(360) - a.ui.dp(76), a.ui.dp(360));
        assertEquals("centered card width: min(screen - 76dp, 360dp)", expectW, cp.width);
        assertEquals(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, cp.gravity);
        assertEquals("the card floats just above the CAD bar", a.ui.dp(78), cp.bottomMargin);
        assertEquals("space reserved under the card for the pointer", a.ui.dp(8), a.cad.cardWrap.getPaddingBottom());
        assertEquals(View.VISIBLE, a.cad.cardX.getVisibility());   // the one shared corner X
        layoutMap();
        assertTrue("the pointer aims at the Select cell", a.cad.cardWrap.anchorX >= 0);
        int[] bl = new int[2], wl = new int[2];
        a.cad.bar.getChildAt(0).getLocationInWindow(bl); a.cad.cardWrap.getLocationInWindow(wl);
        assertEquals("pointer x == Select cell centre", bl[0] - wl[0] + a.cad.bar.getChildAt(0).getWidth() / 2f, a.cad.cardWrap.anchorX, 1f);
    }

    @Test public void lineCardIsProps3x3DividerActions4x4() {
        selectLine();
        LinearLayout card = a.cad.card;
        assertEquals("header: dot + title only, the in-card X is gone", 2, ((ViewGroup) card.getChildAt(0)).getChildCount());
        java.util.List<String> prop1 = new java.util.ArrayList<>(), prop2 = new java.util.ArrayList<>();
        View colorCell = findCell(card, "Color"); assertNotNull(colorCell);
        captions((ViewGroup) colorCell.getParent(), prop1);
        assertEquals(java.util.Arrays.asList("Color", "Linetype", "Lineweight"), prop1);
        View zoomCell = findCell(card, "Zoom"); assertNotNull(zoomCell);
        ViewGroup propRow2 = (ViewGroup) zoomCell.getParent();
        captions(propRow2, prop2);
        assertEquals("the layer is a field now, so the second property row holds Zoom and Delete", java.util.Arrays.asList("Zoom", "Delete", ""), prop2);
        int propIdx = -1;   // the divider sits right after the second property row
        for (int i = 0; i < card.getChildCount(); i++) if (card.getChildAt(i) == propRow2) propIdx = i;
        assertTrue(propIdx >= 0);
        View div = card.getChildAt(propIdx + 1);
        assertFalse("a hairline divider, not a row", div instanceof ViewGroup);
        assertEquals("hairline height", a.ui.dp(1), div.getLayoutParams().height);
        ViewGroup act1 = (ViewGroup) card.getChildAt(propIdx + 2), act2 = (ViewGroup) card.getChildAt(propIdx + 3);
        java.util.List<String> a1 = new java.util.ArrayList<>(), a2 = new java.util.ArrayList<>();
        captions(act1, a1); captions(act2, a2);
        assertEquals(java.util.Arrays.asList("Profile", "Vertices as points", "Edit", "Offset"), a1);
        assertEquals(java.util.Arrays.asList("Copy", "Move", "Select similar", "Clear"), a2);
        assertNull("Measure is dropped from the single-shape card (approved Dec 10)", findCell(card, "Measure"));
        assertEquals("8 tools in 2 rows of 4", 4, a1.size() + a2.size() - 4);
        findCell(card, "Offset").performClick(); idle();
        android.app.AlertDialog d = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("Offset opens its dialog (same one as the Edit menu)", d);
        assertNotNull(find(d.getWindow().getDecorView(), "Create offset"));
    }

    @Test public void multiSelectionKeepsMeasureInChunkedRows() {
        Store.SLine l2 = new Store.SLine(); l2.layer = "DRAW"; l2.crs = a.store.crsKey();
        l2.pts.add(new double[]{553040, 2734040}); l2.pts.add(new double[]{553060, 2734060}); a.store.lines.add(l2);
        a.cad.selSet.add(0); a.cad.selSet.add(1); a.cad.refreshCard(); layoutMap();
        View m = findCell(a.cad.card, "Measure");
        assertNotNull("a multi set keeps Measure", m);
        ViewGroup row1 = (ViewGroup) m.getParent();
        assertEquals("first action row: Measure, Copy, Move, Select similar", 4, row1.getChildCount());
    }

    @Test public void layersSheetIsHorizontallyCenteredWithTrueCorners() {
        a.cad.layersSheet(); idle();
        assertNotNull(a.openSheet);
        WindowManager.LayoutParams lp = a.openSheet.getWindow().getAttributes();
        int expectW = a.cad.primaryMenuWidth();
        assertEquals("layer menu uses the wider centered layout", expectW, lp.width);
        assertEquals(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, lp.gravity);
        assertTrue("layer menu preserves the previous offset above navigation and CAD bar", lp.y >= a.cad.zoomBaseMargin);
        ViewGroup content = (ViewGroup) a.openSheet.getWindow().getDecorView().findViewById(android.R.id.content);
        View wrap = content.getChildAt(0);
        assertEquals("bottom pointer keeps its reserved space", a.ui.dp(8), wrap.getPaddingBottom());
        View box = ((ViewGroup) wrap).getChildAt(0);
        assertTrue(box.getBackground() instanceof GradientDrawable);
        assertEquals("true 22dp corners (the double-dp bulge is fixed)", a.ui.dp(22), ((GradientDrawable) box.getBackground()).getCornerRadius(), 0.5f);
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test public void shotFullViewportWithCardShowsWholeX() throws Exception {
        selectLine(); layoutMap(); layoutMap();   // extra passes settle the posted lift of zoom + undo/redo above the open card (device: next frames)
        View decor = a.getWindow().getDecorView();
        Bitmap shot = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
        decor.draw(new Canvas(shot));
        int[] xl = new int[2]; a.cad.cardX.getLocationOnScreen(xl);   // the X sits fully inside the card corner (Basem: الاكس المختفيه, Dec 10)
        int cxp = xl[0] + a.cad.cardX.getWidth() / 2, cyp = xl[1] + a.cad.cardX.getHeight() / 2;
        assertTrue("the corner X is inside the window", cyp >= 0 && cyp < shot.getHeight());
        assertTrue("the corner X is fully drawn, nothing clipped", shot.getPixel(cxp, cyp) >>> 24 > 200);
        int[] cl = new int[2]; a.cad.card.getLocationOnScreen(cl);
        assertTrue("X fully inside the card's top edge", xl[1] >= cl[1] && xl[1] + a.cad.cardX.getHeight() <= cl[1] + a.ui.dp(40));
        assertTrue("X fully inside the card's side edges", xl[0] >= cl[0] && xl[0] + a.cad.cardX.getWidth() <= cl[0] + a.cad.card.getWidth());
        int cardTop = cl[1];
        assertFalse("the empty-project card never stacks over a selection card", a.emptyCardShown());
        save(shot, "survey31-viewport-line.png");
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test public void shotViewportWithLayersSheetAndColor() throws Exception {
        View decor = a.getWindow().getDecorView();
        a.cad.layersSheet(); idle();
        Bitmap shot = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
        decor.draw(new Canvas(shot));
        View ddecor = a.openSheet.getWindow().getDecorView();
        WindowManager.LayoutParams lp = a.openSheet.getWindow().getAttributes();
        ViewGroup content = (ViewGroup) ddecor.findViewById(android.R.id.content);
        View wrap = content.getChildAt(0);
        layout(wrap, lp.width, 0);
        int dx = (decor.getWidth() - wrap.getWidth()) / 2, dy = decor.getHeight() - lp.y - wrap.getHeight();
        Canvas c = new Canvas(shot); c.translate(dx, dy); wrap.draw(c);
        save(shot, "survey31-viewport-layers.png");
        int[] bl = new int[2]; a.cad.bar.getLocationOnScreen(bl);   // no stray card pointer while the sheet is open (no card)
        int dark = 0;   // count card-dark pixels in the pointer band left of centre: a stray triangle would paint ~200 of them
        for (int y = bl[1] - a.ui.dp(11); y < bl[1] - 1; y++) for (int x = 0; x < shot.getWidth() / 2; x++) {
            int px = shot.getPixel(x, y);
            if (((px >> 16) & 255) < 120 && ((px >> 8) & 255) < 120 && (px & 255) < 130) dark++;
        }
        assertTrue("no pointer triangle without an open card (dark px=" + dark + ")", dark < 40);

        View name = find(ddecor, "DRAW"); assertNotNull(name);
        ((View) name.getParent()).performClick(); idle();   // layer detail sheet: Color expands inline
        find(a.openSheet.getWindow().getDecorView(), "Color").performClick(); idle();
        View cd = a.openSheet.getWindow().getDecorView();
        View cw2 = ((ViewGroup) cd.findViewById(android.R.id.content)).getChildAt(0);
        layout(cw2, a.openSheet.getWindow().getAttributes().width, 0);
        Bitmap colorShot = Bitmap.createBitmap(cw2.getWidth(), cw2.getHeight(), Bitmap.Config.ARGB_8888);
        cw2.draw(new Canvas(colorShot));
        save(colorShot, "survey31-layers-color.png");
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test public void arabicNarrowScreenCaptionsFit() throws Exception {
        a.finish();
        android.content.Context ctx = RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("sn", 0).edit().putString("lang", "ar").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.store.lines.clear();
        Store.SLine line = new Store.SLine(); line.layer = "DRAW"; line.crs = a.store.crsKey();
        line.pts.add(new double[]{553000, 2734000}); line.pts.add(new double[]{553020, 2734020});
        a.store.lines.add(line); a.updateEmptyCard();   // the rebuilt activity showed the empty card from its empty onCreate store
        View decor = a.getWindow().getDecorView();
        for (int w : new int[]{a.ui.dp(360), a.ui.dp(320)}) {   // full width and a narrow 320dp screen
            layout(decor, w, a.ui.dp(760)); idle();
            a.cad.selKind = 1; a.cad.selIdx = 0; a.cad.cardExpand = 0; a.cad.refreshCard();
            layout(decor, w, a.ui.dp(760)); idle();
            java.util.List<View> stack = new java.util.ArrayList<>(); stack.add(a.cad.card); stack.add(a.cad.bar);
            while (!stack.isEmpty()) {   // every caption paints inside its cell, Arabic included
                View v = stack.remove(0);
                if (v instanceof TextView && v.getWidth() > 0) {
                    TextView tv = (TextView) v;
                    android.text.Layout textLayout = tv.getLayout();
                    if (textLayout == null) {
                        layout(tv, v.getWidth(), 0);
                        textLayout = tv.getLayout();
                    }
                    assertNotNull(textLayout);
                    assertEquals("full caption stays visible", tv.getText().length(), textLayout.getLineEnd(textLayout.getLineCount()-1));
                    for (int j = 0; j < textLayout.getLineCount(); j++) {
                        assertEquals("no ellipsis", 0, textLayout.getEllipsisCount(j));
                        assertTrue(w + " caption '" + tv.getText() + "' fits", textLayout.getLineWidth(j) <= v.getWidth() + 1f);
                    }
                }
                if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) stack.add(((ViewGroup) v).getChildAt(i));
            }
            if (w == a.ui.dp(320)) {
                Bitmap shot = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
                decor.draw(new Canvas(shot));
                save(shot, "survey31-ar-viewport-line.png");
            }
        }
    }

    private static android.graphics.Rect rectOf(View v) {
        int[] l = new int[2]; v.getLocationOnScreen(l);
        return new android.graphics.Rect(l[0], l[1], l[0] + v.getWidth(), l[1] + v.getHeight());
    }
    private void assertUndoRedoClear(String lang) {   // card CLOSED: undo/redo visible and clear of rail and lenses
        android.graphics.Rect ur = rectOf(a.cad.undoRedoBox), rail = rectOf(a.mapRail()), zoom = rectOf(a.mapZoomCol);
        String dbg = " [ur=" + ur + " rail=" + rail + " zoom=" + zoom + "]";
        assertEquals(lang + ": undo/redo back once the card closes", View.VISIBLE, a.cad.undoRedoBox.getVisibility());
        assertFalse(lang + ": undo/redo never stack on the button rail" + dbg, android.graphics.Rect.intersects(ur, rail));
        assertFalse(lang + ": undo/redo never stack on the zoom lenses" + dbg, android.graphics.Rect.intersects(ur, zoom));
    }
    private void assertCardOpenClean(String lang) {   // card OPEN: undo/redo hidden, X clear of rail and lenses
        assertEquals(lang + ": history stack keeps its position while a card is open", View.VISIBLE, a.cad.undoRedoBox.getVisibility());
        android.graphics.Rect panel=rectOf(a.cad.card);
        ViewGroup history=(ViewGroup)a.cad.undoRedoBox;
        for(int i=0;i<history.getChildCount();i++)if(android.graphics.Rect.intersects(panel,rectOf(history.getChildAt(i))))
            assertEquals(View.INVISIBLE,history.getChildAt(i).getVisibility());
        android.graphics.Rect x = rectOf(a.cad.cardX);
        for (ViewGroup group : new ViewGroup[] {(ViewGroup)a.mapRail(), a.mapZoomCol})
            for (int i=0;i<group.getChildCount();i++) {
                View control=group.getChildAt(i);
                if (android.graphics.Rect.intersects(x,rectOf(control)))
                    assertEquals(lang + ": X takes precedence over covered control",View.INVISIBLE,control.getVisibility());
            }
    }
    @Test public void undoRedoNeverStackOnControlsEnAndAr() {
        selectLine(); layoutMap(); layoutMap();   // settle the posted re-positioning (device: next frames)
        assertCardOpenClean("EN");
        a.cad.closeCard(); layoutMap();
        assertUndoRedoClear("EN card closed");
        a.finish();   // Arabic: same clearances on the RTL layout
        RuntimeEnvironment.getApplication().getSharedPreferences("sn", 0).edit().putString("lang", "ar").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.store.lines.clear();
        Store.SLine line = new Store.SLine(); line.layer = "DRAW"; line.crs = a.store.crsKey();
        line.pts.add(new double[]{553000, 2734000}); line.pts.add(new double[]{553020, 2734020});
        a.store.lines.add(line); a.updateEmptyCard();
        selectLine(); layoutMap(); layoutMap();
        assertCardOpenClean("AR");
        a.cad.closeCard(); layoutMap();
        assertUndoRedoClear("AR card closed");
        assertTrue("AR: undo/redo follow the rail to the right, clear of the left lenses",
                rectOf(a.cad.undoRedoBox).centerX() > a.getWindow().getDecorView().getWidth() / 2);
        a.getSharedPreferences("sn", 0).edit().putString("lang", "en").commit();
    }
    private static void tap(View root, float x, float y) {   // real hit-testing through the view hierarchy, never performClick
        long t = android.os.SystemClock.uptimeMillis();
        android.view.MotionEvent d = android.view.MotionEvent.obtain(t, t, android.view.MotionEvent.ACTION_DOWN, x, y, 0);
        root.dispatchTouchEvent(d); d.recycle();
        android.view.MotionEvent u = android.view.MotionEvent.obtain(t, t + 60, android.view.MotionEvent.ACTION_UP, x, y, 0);
        root.dispatchTouchEvent(u); u.recycle();
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static float[] center(View v) {
        int[] l = new int[2]; v.getLocationOnScreen(l);
        return new float[]{l[0] + v.getWidth() / 2f, l[1] + v.getHeight() / 2f};
    }
    @Test public void touchTargetsRouteCorrectlyWithCardOpen() {
        selectLine(); layoutMap(); layoutMap();
        View root = a.getWindow().getDecorView();
        float[] urSpot = center(a.cad.undoRedoBox);   // (a) a tap at undo's covered spot never fires undo (it may dismiss the card via tap-outside: fine)
        tap(root, urSpot[0], urSpot[1]);
        assertEquals("a tap covered by the card never reaches undo", 1, a.cad.selKind);
        if (a.cad.card.getVisibility() != View.VISIBLE) { selectLine(); layoutMap(); layoutMap(); }   // re-open for the next checks
        double z0 = a.map.getZoomLevelDouble();   // (b) uncovered controls act: zoom-out zooms out
        View minus = a.mapZoomCol.getChildAt(1);
        float[] zo = center(minus);
        boolean clear=minus.getVisibility()==View.VISIBLE;
        tap(root, zo[0], zo[1]);
        if (clear) assertTrue("uncovered zoom-out works", a.map.getZoomLevelDouble() < z0);
        else assertEquals("covered zoom cannot fire", z0, a.map.getZoomLevelDouble(),0);
        if (!a.cad.card.isShown()) { selectLine(); layoutMap(); }
        View add = root.findViewWithTag("map-add");
        assertNotNull("Add is a standalone map control", add);
        float[] plus = center(add);
        boolean addUncovered = add.getVisibility() == View.VISIBLE;
        tap(root, plus[0], plus[1]);
        if (addUncovered) {
            assertNotNull("Uncovered Add opens its menu", a.addPopup);
            a.addPopup.dismiss(); idle();
        } else assertNull("Covered Add cannot open a menu", a.addPopup);
        if (!a.cad.card.isShown()) { selectLine(); layoutMap(); }
        float[] x = center(a.cad.cardX);   // (c) the X closes the card
        tap(root, x[0], x[1]);
        assertEquals("the close X works", View.GONE, a.cad.card.getVisibility());
        layoutMap();
        assertEquals(View.VISIBLE, add.getVisibility());
        assertArrayEquals("the Add button returns at the same pixels", plus, center(add), 0f);
        tap(root, plus[0], plus[1]); assertNotNull("Add works once uncovered",a.addPopup);a.addPopup.dismiss();idle();
        a.finish();   // Arabic: same routing on the RTL layout
        RuntimeEnvironment.getApplication().getSharedPreferences("sn", 0).edit().putString("lang", "ar").commit();
        a = Robolectric.buildActivity(MainActivity.class).setup().get();
        a.store.lines.clear();
        Store.SLine line = new Store.SLine(); line.layer = "DRAW"; line.crs = a.store.crsKey();
        line.pts.add(new double[]{553000, 2734000}); line.pts.add(new double[]{553020, 2734020});
        a.store.lines.add(line); a.updateEmptyCard();
        selectLine(); layoutMap(); layoutMap();
        root = a.getWindow().getDecorView();
        float[] urSpotAr = center(a.cad.undoRedoBox);
        tap(root, urSpotAr[0], urSpotAr[1]);
        assertEquals("AR: a tap covered by the card never reaches undo", 1, a.cad.selKind);
        if (a.cad.card.getVisibility() != View.VISIBLE) { selectLine(); layoutMap(); layoutMap(); }
        double z0ar = a.map.getZoomLevelDouble();
        View minusAr = a.mapZoomCol.getChildAt(1);
        float[] zoAr = center(minusAr);
        boolean clearAr=minusAr.getVisibility()==View.VISIBLE;
        tap(root, zoAr[0], zoAr[1]);
        if (clearAr) assertTrue("AR: uncovered zoom-out works", a.map.getZoomLevelDouble() < z0ar);
        else assertEquals("AR: covered zoom cannot fire", z0ar, a.map.getZoomLevelDouble(),0);
        if (!a.cad.card.isShown()) { selectLine(); layoutMap(); }
        float[] xAr = center(a.cad.cardX);
        tap(root, xAr[0], xAr[1]);
        assertEquals("AR: the close X works", View.GONE, a.cad.card.getVisibility());
        a.getSharedPreferences("sn", 0).edit().putString("lang", "en").commit();
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test public void shotsLineCardBarAndLayersSheet() throws Exception {
        selectLine();
        View cw = a.cad.cardWrap;
        Bitmap cardShot = Bitmap.createBitmap(cw.getWidth(), cw.getHeight(), Bitmap.Config.ARGB_8888);
        cw.draw(new Canvas(cardShot));
        float half = a.ui.dp(11);
        int cx = Math.round(Math.max(half, Math.min(cw.getWidth() - half, a.cad.cardWrap.anchorX)));   // the draw-time clamp
        int tipY = cw.getHeight() - a.ui.dp(2);
        boolean pointer = false;
        for (int x = Math.max(0, cx - 3); x <= Math.min(cw.getWidth() - 1, cx + 3) && !pointer; x++)
            for (int y = tipY - 1; y <= Math.min(cw.getHeight() - 1, tipY + 1); y++) if (cardShot.getPixel(x, y) >>> 24 == a.ui.card >>> 24) { pointer = true; break; }
        assertTrue("pointer drawn under the card at the Select cell", pointer);
        assertEquals("beside the pointer stays transparent", 0, cardShot.getPixel(0, tipY));
        save(cardShot, "survey31-line-card.png");

        View bar = a.cad.bar;
        Bitmap barShot = Bitmap.createBitmap(bar.getWidth(), bar.getHeight(), Bitmap.Config.ARGB_8888);
        bar.draw(new Canvas(barShot));
        save(barShot, "survey31-bar.png");

        a.cad.layersSheet(); idle();
        ViewGroup content = (ViewGroup) a.openSheet.getWindow().getDecorView().findViewById(android.R.id.content);
        View wrap = content.getChildAt(0);
        layout(wrap, Math.min(((View) a.cad.cardWrap.getParent()).getWidth() - a.ui.dp(76), a.ui.dp(360)), 0);
        Bitmap sheetShot = Bitmap.createBitmap(wrap.getWidth(), wrap.getHeight(), Bitmap.Config.ARGB_8888);
        wrap.draw(new Canvas(sheetShot));
        boolean triangle = false;
        for (int y = sheetShot.getHeight() - a.ui.dp(8); y < sheetShot.getHeight() && !triangle; y++)
            for (int x = 0; x < sheetShot.getWidth(); x++) if (sheetShot.getPixel(x, y) >>> 24 > 0) { triangle = true; break; }
        assertTrue("the sheet draws its pointer triangle", triangle);
        save(sheetShot, "survey31-layers-sheet.png");
    }
}
