// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;


import android.app.AlertDialog;
import android.app.Dialog;
import android.text.TextWatcher;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.MotionEvent;
import android.view.View;
import android.widget.*;
import org.osmdroid.api.IGeoPoint;
import org.osmdroid.events.MapListener;
import org.osmdroid.events.ScrollEvent;
import org.osmdroid.events.ZoomEvent;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.Projection;
import org.osmdroid.views.overlay.Overlay;

import java.util.*;

/** Map tools: draw and measure (point, line, area), snap, select, edit, layers, text. Works on the open project. */
final class CadUi {
    static final int SELECT = 0, POINT = 1, LINE = 2, AREA = 3, MEASURE = 4, VERTEX = 5, CIRCLE = 6, ARC = 7, CLOUD = 8, LEADER = 9, RECT = 10;   // Box merged into Select (approved Dec 10): long-press empty space, then drag for the window
    /** Snap target kinds (OSNAP-style): each has its own map marker and its own toggle. */
    static final int SN_NODE = 1, SN_END = 2, SN_MID = 3, SN_INT = 4, SN_CEN = 5, SN_NEAR = 6, SN_EXT = 7;
    static final String DRAW = "DRAW";
    private final MainActivity a; private final Store store; private final Ui ui; private final MapView map;
    int mode = SELECT;
    final List<double[]> draft = new ArrayList<>();
    private boolean snapOn; boolean measured = false; private int areaUnit = 0;
    private double[] snapTo; private String snapLabel; private double snapZ = Double.NaN; private int snapKind;
    private boolean sn(String k, boolean d) { return store.prefs.getBoolean(k, d); }
    private boolean loupeOn; private int snapTolPx;
    private float dragX, dragY; private boolean dragSnap;   // live vertex-drag state for the loupe
    int selKind = 0, selIdx = -1; int lastShapeIdx = -1;   // the last shape he had selected, so an Edit tool still acts on it (Basem, Dec 31)
    private int vIdx = 0; private boolean vDrag, vUndo;
    LinearLayout card; private View cross; private final List<LinearLayout> toolBtns = new ArrayList<>();
    private FrameLayout undoB, redoB;
    private FrameLayout rootF; LinearLayout bar, drawBtn, drawRow, editBtn, measBtn, layersBtn; LinearLayout editRow, measRow; Store.SLine copyShape;   // editRow/measRow package-visible for tests
    int mKind = 0;                     // measure kind (approved mockup, Dec 9): 0 length, 1 area, 2 angle, 3 curve
    int cornerOp = 0;                  // pending two-object edit: 1 chamfer, 2 fillet, 3 trim, 4 extend (AutoCAD pick flow, Dec 9)
    int cornerStage = 0, cornerFirst = -1, cornerSecond = -1; boolean cornerFirstEnd = true, cornerSecondEnd = true;
    List<double[]> cornerPrev; double[] cornerCut1, cornerCut2;   // live preview (E/N in the first object's CRS) + confirmed cut points
    private CornerHit cornerFirstHit, cornerSecondHit;
    double cornerVal;                  // its distance / radius
    String curveInfo;                  // last curve measurement shown on the card
    private DraftOverlay overlay;
    private LoupeView loupe;
    private boolean snapOnly;   // a snap re-read on its own must not rebuild the card (it would rebuild, post, re-read, rebuild: a main-thread loop)
    private static final int ORANGE = 0xFFE8590C;
    private static final int[] PAL = {0xFF0B7285, 0xFF7048E8, 0xFF2F9E44, 0xFFC2255C, 0xFF1971C2, 0xFFF08C00, 0xFF5F3DC4};

    CadUi(MainActivity act) { a = act; store = act.store; ui = act.ui; map = act.map;
        reloadInteractionSettings(); }

    void reloadInteractionSettings() {
        snapOn = store.prefs.getBoolean("snap", true);
        loupeOn = store.prefs.getBoolean("loupe", true);
        snapTolPx = ui.dp(store.prefs.getInt("snapTol", 24));
        // a change of how points are picked shows at once: «tap on points» removes the X (Basem, Dec 29)
        if (cross != null) { cross.setVisibility(crossShown() ? View.VISIBLE : View.GONE); cross.invalidate(); }
        if (map != null) map.invalidate();
    }

    static int layerColor(String layer) {
        if (layer == null || layer.isEmpty()) return PAL[0];
        if (layer.equals(DRAW)) return ORANGE;
        return PAL[Math.abs(layer.hashCode()) % PAL.length];
    }

    boolean busy() { return mode != SELECT || selKind != 0; }
    boolean drawing() { return mode != SELECT; }   // Select (with its merged box window) is a selection mode: plain drags pan and taps reach pick

    // ------------------------------------------------------------ views
    FrameLayout cardX;   // the X riding every bottom panel's corner (Basem Dec 10)
    void attach(FrameLayout f) {
        rootF = f;
        overlay = new DraftOverlay();
        map.getOverlays().add(overlay);
        map.addMapListener(new MapListener() {
            @Override public boolean onScroll(ScrollEvent e) { movedThrottled(); return false; }
            @Override public boolean onZoom(ZoomEvent e) { movedThrottled(); return false; }
        });
        cross = new View(a) {
            @Override protected void onDraw(Canvas c) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); float cx = getWidth() / 2f, cy = crossY(), r = ui.dp(15);
                p.setStyle(Paint.Style.STROKE); p.setColor(Color.WHITE); p.setStrokeWidth(ui.dp(5));
                c.drawLine(cx - r * 1.7f, cy, cx - r * 0.5f, cy, p); c.drawLine(cx + r * 0.5f, cy, cx + r * 1.7f, cy, p);
                c.drawLine(cx, cy - r * 1.7f, cx, cy - r * 0.5f, p); c.drawLine(cx, cy + r * 0.5f, cx, cy + r * 1.7f, p);
                p.setColor(snapTo != null ? 0xFF2F9E44 : ORANGE); p.setStrokeWidth(ui.dp(2.5f));
                c.drawLine(cx - r * 1.7f, cy, cx - r * 0.5f, cy, p); c.drawLine(cx + r * 0.5f, cy, cx + r * 1.7f, cy, p);
                c.drawLine(cx, cy - r * 1.7f, cx, cy - r * 0.5f, p); c.drawLine(cx, cy + r * 0.5f, cx, cy + r * 1.7f, p);
                if (snapTo != null) { p.setStrokeWidth(ui.dp(3)); drawSnapMarker(c, p, cx, cy, r * 1.1f, snapKind); }
            }
        };
        cross.setClickable(false); cross.setVisibility(View.GONE);
        f.addView(cross, new FrameLayout.LayoutParams(-1, -1));
        loupe = new LoupeView(); loupe.setClickable(false); loupe.setVisibility(View.GONE);
        f.addView(loupe, new FrameLayout.LayoutParams(-1, -1));
        // bottom tool bar
        bar = ui.hbox(); bar.setBackground(ui.round(ui.card, 18)); bar.setElevation(ui.dp(5)); bar.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        String[] ic = {"sel"};   // one mode cell: Box merged into Select (approved Dec 10: الغي زرار بوكس) - long-press empty space, then drag for the window
        String[] nm = {ui.t("Select", "اختيار")};
        int[] modes = {SELECT};
        for (int i = 0; i < ic.length; i++) {
            LinearLayout b = ui.vbox(); b.setGravity(Gravity.CENTER); final int m = modes[i];
            b.addView(a.icon(ic[i], 22, ui.sub)); TextView t = capLabel(nm[i], ui.sub);
            b.addView(t, new LinearLayout.LayoutParams(-1, -2)); b.setOnClickListener(v -> setMode(m));
            bar.addView(b, new LinearLayout.LayoutParams(0, ui.dp(50), 1f)); toolBtns.add(b);
        }
        drawBtn = barButton("draw", ui.t("Draw", "أدوات"), v -> drawSheet());   // pen nib, not the wrench (approved Dec 10)
        editBtn = barButton("edit", ui.t("Edit", "تعديل"), v -> editRowToggle());
        measBtn = barButton("ruler", ui.t("Measure", "قياس"), v -> measureRowToggle());
        layersBtn = barButton("layers", ui.t("Layers", "الطبقات"), v -> layersSheet());
        if (simple()) { for (LinearLayout b : toolBtns) b.setVisibility(View.GONE); editBtn.setVisibility(View.GONE); }   // Simple mode (Basem, Dec 27)
        uniformCaptions(bar);
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-1, ui.dp(62), Gravity.BOTTOM); bp.setMargins(ui.dp(10), 0, ui.dp(10), ui.dp(8));
        f.addView(bar, bp);
        zoomBaseMargin = bp.height + bp.bottomMargin + ui.dp(8);   // floor above the tools bar for the app-styled zoom column and for raised sheets (device feedback Dec 10)
        map.post(() -> updateZoomMargin());
        card = ui.vbox(); card.setBackground(ui.round(ui.card, 18)); card.setElevation(ui.dp(5)); card.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12)); card.setVisibility(View.GONE);
        CardWrap cw = new CardWrap(); cw.setClipChildren(false); cardWrap = cw;
        ScrollView scroll = new ScrollView(a);
        cardScroll = scroll;
        scroll.setVisibility(card.getVisibility());
        scroll.setBackground(ui.round((ui.card & 0xFFFFFF) | 0xFF000000, 18));   // the card is opaque: map labels never read through its text (Basem, Dec 31)
        scroll.setClipToOutline(true);
        scroll.setScrollbarFadingEnabled(false);
        scroll.setClipToPadding(false); card.setBackground(null); scroll.addView(card, new ScrollView.LayoutParams(-1, -2));
        cw.addView(scroll, new FrameLayout.LayoutParams(-1, -2));
        cardX = new FrameLayout(a); cardX.setBackground(ui.round(ui.chip, 13)); cardX.setElevation(ui.dp(6));
        cardX.addView(a.icon("x", 14, ui.sub), new FrameLayout.LayoutParams(ui.dp(14), ui.dp(14), Gravity.CENTER));
        cardX.setContentDescription(ui.t("Close", "إغلاق")); cardX.setVisibility(View.GONE);
        cardX.setOnClickListener(v -> closeCard());   // every panel dismisses with an X (Basem Dec 10)
        FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(ui.dp(26), ui.dp(26), Gravity.TOP | Gravity.END); xp.topMargin = ui.dp(6); xp.setMarginEnd(ui.dp(6));   // fully inside the card corner, never half-hidden (Basem, Dec 10)
        cw.addView(cardX, xp);
        // Saved KMZ files / undo / redo on the physical right, under any open card.
        LinearLayout ur = ui.vbox();
        View files=a.fab("preview-panel",false,46,v->a.openSavedKmzViews());files.setTag("map-view-files");
        files.setContentDescription(ui.t("View-only files", "ملفات العرض فقط"));
        FrameLayout labels=a.fab("element-labels",false,46,v->a.elementLabelMenu.open(f,v,a.mapHeaderBottom(),Math.max(0,f.getHeight()-bar.getTop())));labels.setTag("map-element-labels");
        a.elementLabelMenu.describe(labels);
        ur.setGravity(Gravity.CENTER_HORIZONTAL);ur.addView(labels,ui.lp(ui.dp(46),ui.dp(46),0,0,0,9));ur.addView(files,ui.lp(ui.dp(46),ui.dp(46),0,0,0,9));
        undoB = a.fab("undo", false, 40, v -> { if (cancelPendingEdit()) return; if (store.undo()) { clearSel(); a.deselectPoint(); changed(); } });
        redoB = a.fab("redo", false, 40, v -> { if (ownsMapTaps()) return; if (store.redo()) { clearSel(); a.deselectPoint(); changed(); } });
        undoB.setTag("map-undo");redoB.setTag("map-redo");
        undoB.setContentDescription(ui.t("Undo", "تراجع"));redoB.setContentDescription(ui.t("Redo", "إعادة"));
        ur.addView(undoB, ui.lp(ui.dp(40), ui.dp(40), 0, 0, 0, 8)); ur.addView(redoB, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
        FrameLayout.LayoutParams up = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT); up.setMargins(ui.dp(12), ui.dp(174), ui.dp(12), 0);
        f.addView(ur, up); undoRedoBox = ur;
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM); cp.setMargins(ui.dp(10), 0, ui.dp(10), ui.dp(78));
        f.addView(cw, cp);
        cw.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, orr, ob) -> { clampCardMargins(); updateZoomMargin(); });
        f.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,orr,ob) -> { if(b-t!=ob-ot||r-l!=orr-ol)updateZoomMargin(); });
        refreshBar(); updateUndo();
    }
    View undoRedoBox;   // package-visible for tests
    CardWrap cardWrap;
    private ScrollView cardScroll;
    private void setCardVisibility(int visibility) {
        card.setVisibility(visibility);
        if (cardScroll != null) cardScroll.setVisibility(visibility);
    }
    /** Bottom-panel wrap: reserves space under the card for a pointer triangle aimed at the Select cell (approved Dec 10: مثلث من الكارت لزراره). */
    final class CardWrap extends FrameLayout {
        float anchorX = Float.NaN;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path pointer = new Path();
        CardWrap() { super(a); paint.setColor((ui.card & 0xFFFFFF) | 0xFF000000); setPadding(0, 0, 0, ui.dp(8)); setClipToPadding(false); setWillNotDraw(false); }   // near-opaque: map labels never read through the card (Basem, Dec 31)
        @Override protected void onMeasure(int width, int height) {
            int max = View.MeasureSpec.getSize(height);
            if (max > 0 && View.MeasureSpec.getMode(height) != View.MeasureSpec.UNSPECIFIED) {
                int room = Math.max(1, max - Math.max(ui.dp(108), a.mapHeaderBottom() + ui.dp(8)));
                height = View.MeasureSpec.makeMeasureSpec(room, View.MeasureSpec.AT_MOST);
            }
            super.onMeasure(width, height);
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            if (Float.isNaN(anchorX) || card == null || card.getVisibility() != View.VISIBLE) return;   // no stray pointer when no card is open
            float half = ui.dp(11), base = getHeight() - getPaddingBottom(), tip = getHeight() - ui.dp(1);
            // keep the triangle under the card's straight bottom edge: clamped only to the half width it poked out
            // past the rounded corner (Basem, Dec 31: «المثلث بعيد عن الكارت»)
            float edge = half + ui.dp(22);
            float cx = Math.max(edge, Math.min(getWidth() - edge, anchorX));
            pointer.reset(); pointer.moveTo(cx - half, base); pointer.lineTo(cx + half, base); pointer.lineTo(cx, tip); pointer.close(); c.drawPath(pointer, paint);
        }
    }

    void reorder() { map.getOverlays().remove(overlay); map.getOverlays().add(overlay); }

    private boolean cadShown = true;
    void setVisible(boolean v) {
        int vis = v ? View.VISIBLE : View.GONE;
        cadShown = v;
        bar.setVisibility(vis); updateUndoRedoVis();
        if (!v) { setCardVisibility(View.GONE); cross.setVisibility(View.GONE); } else refreshCard();
    }
    /** Shared occlusion hides covered controls individually while keeping their positions. */
    void updateUndoRedoVis() {
        if (undoRedoBox != null) undoRedoBox.setVisibility(cadShown ? View.VISIBLE : View.GONE);
    }

    private LinearLayout barButton(String ic, String nm, View.OnClickListener cb) {
        LinearLayout b = ui.vbox(); b.setGravity(Gravity.CENTER);
        b.addView(a.icon(ic, 22, ui.sub)); TextView t = capLabel(nm, ui.sub);
        b.addView(t, new LinearLayout.LayoutParams(-1, -2)); b.setOnClickListener(cb);
        bar.addView(b, new LinearLayout.LayoutParams(0, ui.dp(50), 1f)); return b;
    }
    /** Caption for icon cells: one line at the row-wide size set by uniformCaptions, two lines max so it wraps instead of clipping. */
    private TextView capLabel(String s, int color) {
        TextView t = t(s, 11, color, false); t.setGravity(Gravity.CENTER); t.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); t.setMaxLines(2); return t;
    }
    /** One caption size for a whole icon row: the largest size (11sp start, 7sp floor) at which EVERY caption fits its equal-width cell
        on one line; below the floor captions wrap to two lines instead of clipping (device feedback Dec 9: consistent text size, labels never clip). */
    void uniformCaptions(final LinearLayout row) {
        final Runnable fit = () -> {
            int n = 0; for (int i = 0; i < row.getChildCount(); i++) if (captionOf(row.getChildAt(i)) != null) n++; if (n == 0) return;   // divider and spacer views are not cells (grid panels Dec 10)
            int cw = row.getWidth() / n; if (cw <= 0) return;   // not laid out yet (rows inside sheets/dialogs): the layout listener below re-arms us (device regression Dec 10)
            android.util.DisplayMetrics dm = a.getResources().getDisplayMetrics();
            float floor = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 10, dm);   // never below readable: a row that cannot fit splits instead (Basem, Dec 10)
            float size = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 11, dm);
            for (int i = 0; i < row.getChildCount(); i++) {
                TextView tv = captionOf(row.getChildAt(i)); if (tv == null) continue;
                Paint probe = new Paint(tv.getPaint());
                probe.setTextSize(size);
                while (probe.getTextSize() > floor && probe.measureText(tv.getText().toString()) > cw - ui.dp(4))
                    probe.setTextSize(Math.max(floor, probe.getTextSize() - dm.scaledDensity * 0.5f));
                size = Math.min(size, probe.getTextSize());
            }
            for (int i = 0; i < row.getChildCount(); i++) {
                TextView tv = captionOf(row.getChildAt(i));
                if (tv != null && tv.getTextSize() != size) tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size);
            }
        };
        row.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> fit.run());   // sheets build rows before attach: post() alone saw width 0 and silently skipped the fit
        row.post(fit);
    }
    private TextView captionOf(View cell) { if (cell instanceof android.view.ViewGroup) { android.view.ViewGroup g = (android.view.ViewGroup) cell; for (int i = g.getChildCount() - 1; i >= 0; i--) if (g.getChildAt(i) instanceof TextView) return (TextView) g.getChildAt(i); } return null; }
    /** Bar label that shrinks its text (to a 7sp floor) until it fits the cell width: never clips, at any phone width or font scale (device feedback Dec 9). */
    private TextView fitLabel(String s, int color) {
        TextView t = new TextView(a) {
            @Override protected void onMeasure(int w, int h) {
                int avail = View.MeasureSpec.getSize(w);
                if (avail > 0) {
                    android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
                    float fs = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 11, dm);
                    float floor = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 7, dm);
                    getPaint().setTextSize(fs);
                    while (fs > floor && getPaint().measureText(getText().toString()) > avail) { fs -= dm.scaledDensity * 0.5f; getPaint().setTextSize(fs); }
                }
                super.onMeasure(w, h);
            }
        };
        t.setText(s); t.setTextColor(color); t.setGravity(Gravity.CENTER); t.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); t.setSingleLine(true);
        return t;
    }
    private void styleBarBtn(LinearLayout b, boolean on) {
        b.setBackground(on ? ui.round(ui.primary, 13) : null);
        ((Icon) b.getChildAt(0)).setColor(on ? ui.onPrimary : ui.sub);
        TextView t = (TextView) b.getChildAt(1); t.setTextColor(on ? ui.onPrimary : ui.sub); t.setTypeface(null, on ? Typeface.BOLD : Typeface.NORMAL);
    }
    void refreshBar() {
        int[] modes = {SELECT};
        for (int i = 0; i < toolBtns.size(); i++) styleBarBtn(toolBtns.get(i), (mode == modes[i] && !hasFloatRow() && !a.layerSheetOpen()) || (mode == VERTEX && i == 0 && !a.layerSheetOpen()));
        if (measBtn != null) styleBarBtn(measBtn, !a.layerSheetOpen() && (mode == MEASURE || measRow != null));
        if (editBtn != null) styleBarBtn(editBtn, editRow != null);
        if (drawBtn != null) styleBarBtn(drawBtn, !a.layerSheetOpen() && (drawRow != null || (mode != SELECT && mode != MEASURE && mode != VERTEX)));   // any drawing tool lights the Draw cell (device feedback Dec 9)
        if (layersBtn != null) styleBarBtn(layersBtn, a.layerSheetOpen());
        a.updateEmptyCard();
    }

    void updateUndo() { if (undoB == null) return; undoB.setAlpha(store.canUndo() ? 1f : 0.6f); redoB.setAlpha(store.canRedo() ? 1f : 0.6f); }

    // ------------------------------------------------------------ state
    boolean cloudDraw, dimDiam, circleTyped, arcRadius, curveDraw; String dimA = "", dimB = ""; int dimDir = -1;
    // "tap the map to choose the side" for the two-point arc: 0 off, 1 creating, 2 editing an existing arc
    int arcSidePick; double arcPickR; boolean arcPickLarge; int arcPickLine = -1;
    void resetDims() { circleTyped = false; dimDiam = false; arcRadius = false; dimA = ""; dimB = ""; dimDir = -1; }
    void setMode(int m) {
        cancelCopy();
        hideDrawRow(); joinPreview=null; cloudDraw = false; curveDraw = false; arcSidePick = 0; resetDims(); cornerReset(); curveInfo = null;
        if (m == mode && m != SELECT) m = SELECT;
        if (m != SELECT) { cancelBoxPending(); boxArm = false; boxActive = false; spotLat = null; spotLon = null; }   // the window gesture only lives in Select (Box merged, approved Dec 10)
        mode = m; breakOp = false; draft.clear(); measured = false; snapTo = null; snapZ = Double.NaN;
        if (m != SELECT && m != VERTEX) clearSel();
        if (m == SELECT) { /* keep selection */ }
        refreshBar(); moved(); refreshCard(); map.invalidate();
    }

    /** Cloud by points (approved mockup, Dec 9): same point-by-point drawing as Area; Done opens the cloud options and only the cloud is saved. */
    void startCloudDraw() {
        mode = AREA; cloudDraw = true; draft.clear(); measured = false; snapTo = null; snapZ = Double.NaN; resetDims();
        clearSel(); refreshBar(); moved(); refreshCard(); map.invalidate();
    }

    void clearSel() { joinPreview=null; dropCopy(); cornerReset(); breakOp = false; breakReset(); cardExpand = 0; selKind = 0; selIdx = -1; selSet.clear(); selPts.clear(); selTxts.clear(); selIns.clear(); cancelBoxPending(); boxArm = false; boxActive = false; if (mode == VERTEX) mode = SELECT; refreshBar(); refreshCard(); map.invalidate(); }

    /** Box-select multi-selection (approved Dec 9): indices of the shapes caught by the rubber band. */
    final List<Integer> selSet = new ArrayList<>();
    /** Box-selected survey points, texts and block inserts (device feedback Dec 9: the box catches everything). */
    final List<Integer> selPts = new ArrayList<>(), selTxts = new ArrayList<>(), selIns = new ArrayList<>();
    /** Which property section is expanded inline in the selection card: 0 none, 1 color, 2 linetype, 3 weight, 4 layer (approved Dec 9). */
    int cardExpand = 0;
    boolean boxArm = false, boxActive = false; float boxX0, boxY0, boxX1, boxY1;
    Double spotLat = null, spotLon = null;   // the long-press location card (Basem, Dec 27)
    /** Long-press arming (device feedback Dec 9): the rubber band starts only after a still long press on empty space. */
    boolean boxPending = false;
    final Runnable boxArmRun = new Runnable() { @Override public void run() { if (boxPending) { boxPending = false; boxArm = true; map.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); map.invalidate(); } } };
    void cancelBoxPending() { boxPending = false; if (map != null) map.removeCallbacks(boxArmRun); }
    /** Total selected entities across shapes, points, texts and inserts. */
    int selTotal() { return selSet.size() + selPts.size() + selTxts.size() + selIns.size(); }
    /** Effective shape selection: the box set, or the single selected shape. */
    List<Integer> effLines() { if (!selSet.isEmpty()) return selSet; List<Integer> one = new ArrayList<>(); if (selKind == 1 && selIdx >= 0 && selIdx < store.lines.size()) one.add(selIdx); return one; }
    List<Integer> effTxts() { if (!selTxts.isEmpty()) return selTxts; List<Integer> one = new ArrayList<>(); if (selKind == 2 && selIdx >= 0 && selIdx < store.texts.size()) one.add(selIdx); return one; }
    boolean pinchScale = false; float pinchLastDist = 0;   // two-finger live scale of the selected shape (approved Dec 9)

    void cornerReset() { cornerOp = 0; cornerStage = 0; cornerFirst = -1; cornerSecond = -1; cornerPrev = null; cornerCut1 = cornerCut2 = null; cornerFirstHit = cornerSecondHit = null; }

    /** Is the join review card up, waiting for his confirm? For tests. */
    boolean joinPreviewOpen() { return joinPreview != null; }

    /** Every text line on the card right now, for tests: what the panel is telling him. */
    String cardTextForTest() {
        StringBuilder sb = new StringBuilder();
        if (card == null) return "";
        for (int i = 0; i < card.getChildCount(); i++) {
            View v = card.getChildAt(i);
            if (v instanceof android.widget.TextView) sb.append(((android.widget.TextView) v).getText()).append(" | ");
            else if (v instanceof android.view.ViewGroup) for (int k = 0; k < ((android.view.ViewGroup) v).getChildCount(); k++) {
                View c = ((android.view.ViewGroup) v).getChildAt(k);
                if (c instanceof android.widget.TextView) sb.append(((android.widget.TextView) c).getText()).append(" | ");
            }
        }
        return sb.toString();
    }

    private void changed() { a.afterEdit(); updateUndo(); refreshCard(); map.invalidate(); }

    /** Does the crosshair exist right now? Choosing «tap on points» in Settings means he picks with his finger,
        so the X must be gone completely (Basem, Dec 29: he chose manual picking and the X stayed on screen). */
    View crossView() { return cross; }   // for tests: whether the X is on screen at all
    double[] snapTargetView() { return snapTo; }   // for tests: what the X is pointing at
    String snapLabelView() { return snapLabel; }
    boolean crossShown() {
        return drawing() && mode != VERTEX && !"tap".equals(store.prefs.getString("connect", "cross"));
    }
    /** Y of the crosshair and of the point being drawn: the middle of the free map area above an open card, so the card never covers it (Basem, Dec 29).
        Sits below the middle of that free area (Basem, Dec 29: «انزل علامة X تحت»), so the shape being drawn stays in view above it. */
    float crossY() {
        if (cardWrap == null || cardWrap.getVisibility() != View.VISIBLE || cardWrap.getTop() <= 0) return map.getHeight() / 2f;
        float top = a.mapHeaderBottom(), bottom = cardWrap.getTop();
        float mid = top + (bottom - top) * 0.60f;
        return mid > top + ui.dp(60) ? mid : map.getHeight() / 2f;
    }
    /** A screen point in the map's own pixel space. The map is rotated about its centre, so with a rotated map a
        screen point has to be turned back before it can be read as a coordinate; osmdroid's own inverse is used
        (the same call KmzPreviewMap makes). Without this the point landed beside the X whenever the map was
        rotated - and the error came and went with the two-finger zoom that also rotates (Basem, Dec 30). */
    Point mapPx(float x, float y) {
        float o = map.getMapOrientation();
        if (o != 0 && map.getWidth() > 0) {
            // the renderer turns the map by +orientation about the view centre, so undo that turn here
            // (measured against the drawn pixels: a point at map pixel P is drawn at C + R(+o)(P - C))
            double a = Math.toRadians(o), cos = Math.cos(a), sin = Math.sin(a);
            float cxm = map.getWidth() / 2f, cym = map.getHeight() / 2f;
            float dx = x - cxm, dy = y - cym;
            x = (float) (cxm + dx * cos + dy * sin);
            y = (float) (cym - dx * sin + dy * cos);
        }
        return new Point(Math.round(x), Math.round(y));
    }
    /** The crosshair as a coordinate, whatever the map's rotation. */
    double[] crossLatLon() {
        float[] cp = crossPx();
        Point p = mapPx(cp[0], cp[1]);
        IGeoPoint g = map.getProjection().fromPixels(p.x, p.y);
        return new double[]{g.getLatitude(), g.getLongitude()};
    }
    /** The crosshair exactly where it is drawn, in map pixel space: ONE source of truth for drawing, snapping and
        placing a point (Basem, Dec 29: the pick centre sat away from the X, so he had to aim off a target to take it).
        The cross view's real position on screen is used, so a header, a rail or a card that changes the layout can
        never move the pick away from the X again. */
    float[] crossPx() {
        float x = map.getWidth() / 2f, y = crossY();
        if (cross != null && cross.getWidth() > 0 && map.getWidth() > 0) {
            int[] m = new int[2], c = new int[2];
            map.getLocationOnScreen(m); cross.getLocationOnScreen(c);
            x = c[0] - m[0] + cross.getWidth() / 2f;
            y = c[1] - m[1] + crossY();
        }
        return new float[]{x, y};
    }
    double[] center() {
        if (!crossShown()) { GeoPoint c0 = (GeoPoint) map.getMapCenter(); return new double[]{c0.getLatitude(), c0.getLongitude()}; }   // no X on screen: nothing to aim
        float[] cp = crossPx();
        if (Math.abs(cp[1] - map.getHeight() / 2f) < 1f && Math.abs(cp[0] - map.getWidth() / 2f) < 1f) { GeoPoint c = (GeoPoint) map.getMapCenter(); return new double[]{c.getLatitude(), c.getLongitude()}; }
        return crossLatLon();
    }
    private double[] target() { return snapTo != null ? snapTo : center(); }

    // Lat/lon of a shape's vertices is recomputed on every map move (snap search) and every frame (selection): the CRS inverse
    // (trig-heavy) dominated. Cache per shape, keyed by a cheap coordinate checksum so any edit invalidates it.
    private final java.util.IdentityHashMap<Store.SLine, Object[]> llCache = new java.util.IdentityHashMap<>();
    private List<double[]> llsCached(Store.SLine l) {
        double sum = l.pts.size(); String ck = l.crs;
        for (double[] d : l.pts) sum = sum * 1.0000003 + d[0] * 0.37 + d[1] * 0.61;
        Object[] e = llCache.get(l);
        if (e != null && ((Double) e[0]) == sum && java.util.Objects.equals(e[2], ck)) { @SuppressWarnings("unchecked") List<double[]> r = (List<double[]>) e[1]; return r; }
        List<double[]> o = new ArrayList<>(); Crs c = Crs.fromKey(l.crs); for (double[] d : l.pts) o.add(c.toLatLon(d[0], d[1]));
        if (llCache.size() > 5000) llCache.clear();
        llCache.put(l, new Object[]{sum, o, ck}); return o;
    }
    private double[] ll(Store.SLine l, int i) { return llsCached(l).get(i); }
    private List<double[]> lls(Store.SLine l) { return new ArrayList<>(llsCached(l)); }
    private long lastMoved = 0; private boolean movePending = false;
    /** Map scroll/zoom fire many events per second: run the snap search at most every 45 ms, with a trailing run so the final position is exact. */
    private void movedThrottled() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastMoved >= 45) { lastMoved = now; moved(); return; }
        if (!movePending) { movePending = true; map.postDelayed(() -> { movePending = false; lastMoved = android.os.SystemClock.uptimeMillis(); moved(); }, 45); }
    }
    private double[] toCrs(double[] ll) { return Crs.fromKey(store.crsKey()).fromLatLon(ll[0], ll[1]); }
    private void writeBack(Store.SLine l, List<double[]> pts) {
        Crs c = Crs.fromKey(l.crs); List<double[]> old = l.pts; l.pts = new ArrayList<>();
        for (int i = 0; i < pts.size(); i++) { double[] en = c.fromLatLon(pts.get(i)[0], pts.get(i)[1]);
            if (i < old.size() && old.get(i).length > 2) l.pts.add(new double[]{en[0], en[1], old.get(i)[2]}); else l.pts.add(en); }
    }

    void moved() {
        if (!drawing() || map.getWidth() == 0) { if (snapTo != null) { snapTo = null; snapZ = Double.NaN; } if (cross != null) cross.setVisibility(crossShown() ? View.VISIBLE : View.GONE); return; }
        snapTo = null; snapLabel = null; snapZ = Double.NaN; snapKind = 0;
        if (snapOn && mode != VERTEX) {
            Projection pr = map.getProjection(); float[] cp = crossPx(); Point cpM = mapPx(cp[0], cp[1]); float cx = cpM.x, cy = cpM.y; double best = snapTolPx; Point t = new Point();
            if (a.projectPointsVisible() && sn("snapPt", true)) for (int i = 0; i < store.points.size(); i++) {
                Store.SPoint p = store.points.get(i); if (store.hidden.contains(layerOf(p))) continue;
                double[] q = p.latLon(); pr.toPixels(new GeoPoint(q[0], q[1]), t); double d = Math.hypot(t.x - cx, t.y - cy);
                if (d < best) { best = d; snapTo = q; snapLabel = p.name; snapZ = p.hasZ ? p.z : Double.NaN; snapKind = SN_NODE; }
            }
            boolean snEnd = sn("snapEnd", true), snMid = sn("snapMid", true), snInt = sn("snapInt", true), snNear = sn("snapNear", false);
            List<float[]> segs = (snInt || snNear) ? new ArrayList<float[]>() : null;   // pixel segments near the crosshair, for intersection / nearest
            for (int li = 0; li < store.lines.size(); li++) {
                Store.SLine l = store.lines.get(li); if (store.hidden.contains(l.layer == null ? "" : l.layer)) continue;
                int n = l.pts.size();
                if (sn("snapCen", false) && (l.isCircle() || l.isArc()) && n >= 1) {
                    double[] cen = null;
                    if (l.isCircle()) cen = new double[]{l.pts.get(0)[0], l.pts.get(0)[1]};
                    else if (l.isArc() && n >= 3) {   // the centre snap of an arc is its circle centre, not its start point (Dec 9)
                        double[] g = DrawGeo.arc3(l.pts.get(0)[0], l.pts.get(0)[1], l.pts.get(1)[0], l.pts.get(1)[1], l.pts.get(2)[0], l.pts.get(2)[1]);
                        if (g != null) cen = new double[]{g[0], g[1]};
                    }
                    if (cen != null) {
                        double[] q = Crs.fromKey(l.crs).toLatLon(cen[0], cen[1]); pr.toPixels(new GeoPoint(q[0], q[1]), t); double d = Math.hypot(t.x - cx, t.y - cy);
                        if (d < best) { best = d; snapTo = q; snapLabel = ui.t("center", "مركز"); snapZ = Double.NaN; snapKind = SN_CEN; }
                    }
                }
                if (l.isCircle()) continue;   // a circle has one anchor (its center) only
                int segCount = l.isArc() ? 0 : (l.closed ? n : n - 1);   // an arc is curved: its straight chords are not on the drawing, so no midpoint/nearest/intersection snap on them (anchors still snap)
                for (int k = 0; k < n; k++) {
                    if (mode == VERTEX && selKind == 1 && li == selIdx && k == vIdx) continue;
                    if (l.isArc() && k == 1) { }   // arc mid anchor still snaps as a vertex
                    if (snEnd) {
                        double[] q = ll(l, k); pr.toPixels(new GeoPoint(q[0], q[1]), t); double d = Math.hypot(t.x - cx, t.y - cy);
                        if (d < best) { best = d; snapTo = q; snapLabel = ui.t("vertex", "رأس"); snapZ = l.pts.get(k).length > 2 ? l.pts.get(k)[2] : Double.NaN; snapKind = SN_END; }
                    }
                    if (k < segCount) {
                        double[] A = ll(l, k), B = ll(l, (k + 1) % n); Point p0 = new Point(), p1 = new Point();
                        pr.toPixels(new GeoPoint(A[0], A[1]), p0); pr.toPixels(new GeoPoint(B[0], B[1]), p1);
                        if (snMid) {
                            double mx = (p0.x + p1.x) / 2.0, my = (p0.y + p1.y) / 2.0; double d = Math.hypot(mx - cx, my - cy);
                            if (d < best) {
                                double[] qa = A, qb = B; IGeoPoint mg = pr.fromPixels((int) mx, (int) my);
                                best = d; snapTo = new double[]{mg.getLatitude(), mg.getLongitude()}; snapLabel = ui.t("midpoint", "منتصف");
                                double[] va = l.pts.get(k), vb = l.pts.get((k + 1) % n);
                                snapZ = va.length > 2 && vb.length > 2 ? (va[2] + vb[2]) / 2 : Double.NaN; snapKind = SN_MID;
                            }
                        }
                        if (segs != null && segs.size() < 80 && Math.min(Math.hypot(p0.x - cx, p0.y - cy), Math.hypot(p1.x - cx, p1.y - cy)) < 600) segs.add(new float[]{p0.x, p0.y, p1.x, p1.y});
                    }
                }
            }
            if (segs != null) {
                for (int i1 = 0; i1 < segs.size(); i1++) {
                    float[] s1 = segs.get(i1);
                    if (snNear) {   // nearest point on the segment to the crosshair
                        double dx = s1[2] - s1[0], dy = s1[3] - s1[1], l2 = dx * dx + dy * dy;
                        double tt = l2 == 0 ? 0 : ((cx - s1[0]) * dx + (cy - s1[1]) * dy) / l2;
                        if (tt > 0.02 && tt < 0.98) {
                            double mx = s1[0] + tt * dx, my = s1[1] + tt * dy; double d = Math.hypot(mx - cx, my - cy);
                            if (d < best) { IGeoPoint g = pr.fromPixels((int) mx, (int) my); best = d; snapTo = new double[]{g.getLatitude(), g.getLongitude()}; snapLabel = ui.t("nearest", "أقرب نقطة"); snapZ = Double.NaN; snapKind = SN_NEAR; }
                        }
                    }
                    if (!snInt) continue;
                    for (int i2 = i1 + 1; i2 < segs.size(); i2++) {
                        float[] s2 = segs.get(i2);
                        double den = (s1[2] - s1[0]) * (s2[3] - s2[1]) - (s1[3] - s1[1]) * (s2[2] - s2[0]);
                        if (Math.abs(den) < 1e-9) continue;
                        double t1 = ((s2[0] - s1[0]) * (s2[3] - s2[1]) - (s2[1] - s1[1]) * (s2[2] - s2[0])) / den;
                        double t2 = ((s2[0] - s1[0]) * (s1[3] - s1[1]) - (s2[1] - s1[1]) * (s1[2] - s1[0])) / den;
                        if (t1 < 0 || t1 > 1 || t2 < 0 || t2 > 1) continue;
                        double mx = s1[0] + t1 * (s1[2] - s1[0]), my = s1[1] + t1 * (s1[3] - s1[1]); double d = Math.hypot(mx - cx, my - cy);
                        if (d < best) { IGeoPoint g = pr.fromPixels((int) mx, (int) my); best = d; snapTo = new double[]{g.getLatitude(), g.getLongitude()}; snapLabel = ui.t("intersection", "تقاطع"); snapZ = Double.NaN; snapKind = SN_INT; }
                    }
                }
            }
            if (snEnd) for (int k = 0; k < draft.size(); k++) {
                double[] q = draft.get(k); pr.toPixels(new GeoPoint(q[0], q[1]), t); double d = Math.hypot(t.x - cx, t.y - cy);
                if (d < best) { best = d; snapTo = q; snapLabel = ui.t("vertex", "رأس"); snapKind = SN_END; }
            }
            if (sn("snapExt", false) && draft.size() >= 2) {   // imaginary extension of the draft's last segment
                double[] A = draft.get(draft.size() - 2), B = draft.get(draft.size() - 1); Point p0 = new Point(), p1 = new Point();
                pr.toPixels(new GeoPoint(A[0], A[1]), p0); pr.toPixels(new GeoPoint(B[0], B[1]), p1);
                double dx = p1.x - p0.x, dy = p1.y - p0.y, l2 = dx * dx + dy * dy;
                if (l2 > 1) {
                    double tt = ((cx - p0.x) * dx + (cy - p0.y) * dy) / l2;
                    if (tt > 1.02 && tt < 20) {
                        double mx = p0.x + tt * dx, my = p0.y + tt * dy; double d = Math.hypot(mx - cx, my - cy);
                        if (d < best) { IGeoPoint g = pr.fromPixels((int) mx, (int) my); best = d; snapTo = new double[]{g.getLatitude(), g.getLongitude()}; snapLabel = ui.t("extension", "امتداد"); snapZ = Double.NaN; snapKind = SN_EXT; }
                    }
                }
            }
        }
        cross.setVisibility(crossShown() ? View.VISIBLE : View.GONE); cross.invalidate();
        if (!snapOnly && card != null && card.getVisibility() == View.VISIBLE) refreshCard();
        map.invalidate();
    }

    private static String layerOf(Store.SPoint p) { return p.layer == null || p.layer.isEmpty() ? "POINTS" : p.layer; }

    /** AutoCAD-style snap marker: distinct shape per target kind so you can see what the snap caught. */
    static void drawSnapMarker(Canvas c, Paint p, float x, float y, float r, int kind) {
        switch (kind) {
            case SN_NODE: c.drawCircle(x, y, r * 0.7f, p); c.drawCircle(x, y, r * 0.18f, p); break;
            case SN_MID: { Path pa = new Path(); pa.moveTo(x, y - r * 0.7f); pa.lineTo(x + r * 0.7f, y + r * 0.5f); pa.lineTo(x - r * 0.7f, y + r * 0.5f); pa.close(); c.drawPath(pa, p); break; }
            case SN_INT: c.drawLine(x - r * 0.6f, y - r * 0.6f, x + r * 0.6f, y + r * 0.6f, p); c.drawLine(x + r * 0.6f, y - r * 0.6f, x - r * 0.6f, y + r * 0.6f, p); break;
            case SN_CEN: c.drawCircle(x, y, r * 0.6f, p); break;
            case SN_NEAR: { Path pa = new Path(); pa.moveTo(x - r * 0.55f, y - r * 0.6f); pa.lineTo(x + r * 0.55f, y - r * 0.6f); pa.lineTo(x - r * 0.55f, y + r * 0.6f); pa.lineTo(x + r * 0.55f, y + r * 0.6f); pa.close(); c.drawPath(pa, p); break; }
            case SN_EXT: { android.graphics.DashPathEffect de = new android.graphics.DashPathEffect(new float[]{r * 0.45f, r * 0.3f}, 0); p.setPathEffect(de); c.drawLine(x - r * 0.8f, y, x + r * 0.8f, y, p); p.setPathEffect(null); break; }
            default: c.drawRect(x - r * 0.55f, y - r * 0.55f, x + r * 0.55f, y + r * 0.55f, p); break;   // SN_END square
        }
    }

    /** Small canvas view that shows one snap marker (for the settings rows). */
    private View snapIcon(final int kind, final int color) {
        return new View(a) {
            { setMinimumWidth(ui.dp(26)); setMinimumHeight(ui.dp(26)); }
            @Override protected void onDraw(Canvas c) {
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(ui.dp(2.2f)); p.setColor(color);
                drawSnapMarker(c, p, getWidth() / 2f, crossY(), ui.dp(11), kind);
            }
        };
    }

    /** App-style checkbox: 22dp square, radius 5, blue fill with a white check when on (same as layer import). */
    private View checkBox(final boolean[] st) {
        final int sz = ui.dp(22);
        FrameLayout f = new FrameLayout(a) {
            { GradientDrawable g = ui.round(st[0] ? 0xFF4C88C8 : ui.card, 5); g.setStroke(ui.dp(2), st[0] ? 0xFF4C88C8 : ui.line); setBackground(g); }
            @Override protected void onDraw(Canvas c) {
                super.onDraw(c);
                if (!st[0]) return;
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(ui.dp(2.4f)); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(Color.WHITE);
                c.drawLine(sz * 0.25f, sz * 0.52f, sz * 0.44f, sz * 0.7f, p); c.drawLine(sz * 0.44f, sz * 0.7f, sz * 0.76f, sz * 0.32f, p);
            }
        };
        f.setLayoutParams(new FrameLayout.LayoutParams(sz, sz)); return f;
    }

    /** Snap settings sheet: master toggle, per-type basics (default on), "متقدم" types (default off). */
    void snapSheet() {
        final LinearLayout b = ui.vbox(); final Dialog[] h = new Dialog[1]; final boolean[] adv = {false};
        final int GREEN = 0xFF2F9E44, GRAY = 0xFF8A94A0;
        final String[] keys = {"snapPt", "snapEnd", "snapMid", "snapInt", "snapCen", "snapNear", "snapExt"};
        final String[] names = {ui.t("Survey point", "نقطة إحداثية"), ui.t("Line end / vertex", "نهاية خط أو رأس"), ui.t("Line midpoint", "منتصف خط"), ui.t("Intersection", "تقاطع خطين"),
                ui.t("Circle / arc center", "مركز دائرة أو قوس"), ui.t("Nearest on line", "أقرب نقطة على خط"), ui.t("Line extension (imaginary)", "امتداد خط (تخيلي)")};
        final int[] kinds = {SN_NODE, SN_END, SN_MID, SN_INT, SN_CEN, SN_NEAR, SN_EXT};
        final boolean[] dfl = {true, true, true, true, false, false, false};
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            b.removeAllViews();
            LinearLayout top = ui.hbox(); top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(ui.label(ui.t("Snap", "التقاط"), 17, ui.text, true), new LinearLayout.LayoutParams(0, -2, 1f));
            final TextView swState = ui.label(snapOn ? ui.t("On", "مفعّل") : ui.t("Off", "متوقف"), 13, snapOn ? GREEN : ui.sub, true);
            android.widget.Switch sw = new android.widget.Switch(a); sw.setChecked(snapOn); a.ui.tint(sw);
            android.content.res.ColorStateList on = android.content.res.ColorStateList.valueOf(GREEN), off = android.content.res.ColorStateList.valueOf(GRAY);
            sw.setThumbTintList(snapOn ? on : off); sw.setTrackTintList(android.content.res.ColorStateList.valueOf(snapOn ? 0xFF9ED8AE : 0xFFCBD2DA));
            sw.setOnClickListener(v -> { snapOn = sw.isChecked(); store.prefs.edit().putBoolean("snap", snapOn).apply();
                swState.setText(snapOn ? ui.t("On", "مفعّل") : ui.t("Off", "متوقف")); swState.setTextColor(snapOn ? GREEN : ui.sub);
                sw.setThumbTintList(snapOn ? on : off); sw.setTrackTintList(android.content.res.ColorStateList.valueOf(snapOn ? 0xFF9ED8AE : 0xFFCBD2DA));
                moved(); refreshCard(); });
            top.addView(swState, ui.lp(-2, -2, 6, 0, 2, 0));
            top.addView(sw);
            b.addView(top, ui.lp(-1, -2, 0, 2, 0, 6)); b.addView(ui.divider());
            int upto = adv[0] ? keys.length : 4;
            for (int i = 0; i < upto; i++) {
                if (i == 4) { b.addView(ui.divider()); LinearLayout ah = ui.hbox(); ah.setGravity(Gravity.CENTER_VERTICAL);
                    ah.addView(ui.label(ui.t("Advanced", "متقدم"), 14, ui.primaryInk, true), new LinearLayout.LayoutParams(0, -2, 1f));
                    ah.addView(a.icon("chev", 18, ui.primaryInk)); ah.setOnClickListener(v -> { adv[0] = false; draw[0].run(); }); b.addView(ah, ui.lp(-1, -2, 0, 6, 0, 2)); }
                final int k = i; final boolean[] st = {sn(keys[k], dfl[k])};
                LinearLayout r = ui.hbox(); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(0, ui.dp(9), 0, ui.dp(9));
                View cb = checkBox(st);
                r.addView(snapIcon(kinds[k], k < 4 || st[0] ? GREEN : GRAY), ui.lp(ui.dp(26), ui.dp(26), 6, 0, 6, 0));
                TextView nm = ui.label(names[k], 15, st[0] ? ui.text : ui.sub, false); r.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
                r.addView(cb); final View cbv = cb, row = r;
                View.OnClickListener tog = v -> { boolean nv = !st[0]; store.prefs.edit().putBoolean(keys[k], nv).apply(); st[0] = nv;
                    GradientDrawable g = ui.round(nv ? 0xFF4C88C8 : ui.card, 5); g.setStroke(ui.dp(2), nv ? 0xFF4C88C8 : ui.line); cbv.setBackground(g); cbv.invalidate();
                    nm.setTextColor(nv ? ui.text : ui.sub); draw[0].run(); };
                cb.setOnClickListener(tog); r.setOnClickListener(tog);
                b.addView(r);
            }
            if (!adv[0]) { LinearLayout ah = ui.hbox(); ah.setGravity(Gravity.CENTER_VERTICAL);
                ah.addView(ui.label(ui.t("Advanced", "متقدم"), 14, ui.primaryInk, true), new LinearLayout.LayoutParams(0, -2, 1f));
                ah.addView(a.icon("chev", 18, ui.primaryInk)); ah.setOnClickListener(v -> { adv[0] = true; draw[0].run(); }); b.addView(ah, ui.lp(-1, -2, 0, 10, 0, 2)); }
            b.addView(ui.label(ui.t("Each type has its own marker on the map. Basic types are on by default.", "لكل نوع علامة مختلفة على الخريطة؛ الأنواع الأساسية مفعّلة افتراضيًا."), 11, ui.sub, false), ui.lp(-2, -2, 0, 10, 0, 0));
        };
        draw[0].run();
        h[0] = a.sheet(ui.t("Snap settings", "إعدادات الالتقاط"), null, b, null, null);
    }

    // ------------------------------------------------------------ card
    private TextView t(String s, float sp, int col, boolean bold) { return ui.label(s, sp, col, bold); }
    private LinearLayout col2(String small, String big, int bigCol, float sp) {
        LinearLayout c = ui.vbox(); c.addView(t(small, 11, ui.sub, false)); TextView b = t(big, sp, bigCol, true); b.setTextDirection(View.TEXT_DIRECTION_LTR); b.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); c.addView(b); return c;
    }
    private Button btn(String s, boolean filled, View.OnClickListener l) { Button b = ui.button(s, filled); b.setOnClickListener(l); b.setMinHeight(0); b.setMinimumHeight(ui.dp(46)); return b; }
    private Button circleAction(String icon, String label, View.OnClickListener action) {
        return circleAction(icon,label,false,action);
    }
    private Button circleAction(String icon, String label, boolean filled, View.OnClickListener action) {
        Button b = btn(label, filled, action);
        int size = ui.dp(18);
        Path path = androidx.core.graphics.PathParser.createPathFromPathData(Icon.pathData(icon));
        Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        pen.setColor(filled ? ui.onPrimary : ui.primary); pen.setStyle(Paint.Style.STROKE); pen.setStrokeWidth(2);
        pen.setStrokeCap(Paint.Cap.ROUND); pen.setStrokeJoin(Paint.Join.ROUND);
        android.graphics.drawable.Drawable d = new android.graphics.drawable.Drawable() {
            @Override public void draw(Canvas canvas) {
                Rect r = getBounds(); canvas.save(); canvas.translate(r.left, r.top);
                canvas.scale(r.width()/24f, r.height()/24f); canvas.drawPath(path, pen); canvas.restore();
            }
            @Override public void setAlpha(int alpha) { pen.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter filter) { pen.setColorFilter(filter); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
        d.setBounds(0, 0, size, size);
        b.setCompoundDrawablesRelative(d, null, null, null);
        b.setCompoundDrawablePadding(ui.dp(8));
        b.setPaddingRelative(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        return b;
    }
    /** The two primary circle actions always share one row equally. Labels can wrap. */
    private void circleActionPair(Button first, Button second) {
        LinearLayout row = ui.hbox();
        for (Button b : new Button[]{first, second}) {
            b.setMinWidth(0); b.setMinimumWidth(0);
            b.setTextSize(13);
            b.setPaddingRelative(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(8));
            centerActionCaption(b, 12, 2);
            b.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
            if (b == second) lp.setMarginStart(ui.dp(8));
            row.addView(b, lp);
        }
        card.addView(row, ui.lp(-1, -2, 0, 4, 0, 0));
    }
    /** Reserve equal space on either side so the caption stays centered beside its start icon. */
    private void centerActionCaption(Button b, int iconSize, int gap) {
        b.setCompoundDrawablePadding(ui.dp(gap));
        android.graphics.drawable.Drawable glyph=b.getCompoundDrawablesRelative()[0];
        android.graphics.drawable.Drawable spacer=new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT);
        glyph.setBounds(0,0,ui.dp(iconSize),ui.dp(iconSize)); spacer.setBounds(glyph.getBounds());
        b.setCompoundDrawablesRelative(glyph,null,spacer,null);
        b.setGravity(Gravity.CENTER); b.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
    }
    /** Match the row to its measured width, including the dialog and split-screen cases. */
    private void actionRow(LinearLayout parent, int minH, int topMargin, Button... buttons) {
        LinearLayout row = new LinearLayout(a) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int gap = ui.dp(8);
                int[] widths = new int[buttons.length];
                int need = gap * (buttons.length - 1);
                for (int n = 0; n < buttons.length; n++) {
                    Button button = buttons[n];
                    widths[n] = (int) Math.ceil(android.text.Layout.getDesiredWidth(button.getText(), button.getPaint()))
                            + button.getCompoundPaddingLeft() + button.getCompoundPaddingRight() + 1;
                    need += widths[n];
                }
                boolean stack = View.MeasureSpec.getMode(widthSpec) != View.MeasureSpec.UNSPECIFIED
                        && need > View.MeasureSpec.getSize(widthSpec);
                setOrientation(stack ? VERTICAL : HORIZONTAL);
                for (int n = 0; n < buttons.length; n++) {
                    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) buttons[n].getLayoutParams();
                    lp.width = stack ? LayoutParams.MATCH_PARENT : widths[n];
                    lp.weight = stack ? 0f : 1f;
                    lp.topMargin = stack && n > 0 ? gap : 0;
                    lp.setMarginStart(!stack && n > 0 ? gap : 0);
                    lp.resolveLayoutDirection(getLayoutDirection());
                }
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        row.setGravity(Gravity.CENTER_VERTICAL);
        for (Button b : buttons) {
            b.setMinimumHeight(ui.dp(minH));
            row.addView(b, new LinearLayout.LayoutParams(-1, -2));
        }
        parent.addView(row, ui.lp(-1, -2, 0, topMargin, 0, 0));
    }
    private FrameLayout sq(String ic, boolean on, View.OnClickListener l) {
        FrameLayout f = new FrameLayout(a); android.graphics.drawable.GradientDrawable g = ui.round(on ? ui.primary : ui.card, 12); g.setStroke(ui.dp(2), ui.primaryInk); f.setBackground(g);
        f.addView(a.icon(ic, 22, on ? ui.onPrimary : ui.primary), new FrameLayout.LayoutParams(ui.dp(22), ui.dp(22), Gravity.CENTER)); f.setOnClickListener(l); return f;
    }

    /** The panel X (Basem Dec 10): back to plain Select - a pending break is cancelled, a drawing/measure mode exits, a selection clears. */
    boolean cancelPendingEdit() {
        if(cancelArcSidePick()) return true;
        if(cancelJoin() || cancelCopy()) return true;
        if(cornerOp==0 && !breakOp) return false;
        cornerReset(); breakOp=false; breakReset(); refreshCard(); map.invalidate(); return true;
    }

    void closeCard() {
        if (spotLat != null) { closeSpotCard(); return; }
        if(cancelPendingEdit()) return;
        if (mode == SELECT) { clearSel(); a.deselectPoint(); refreshBar(); refreshCard(); }
        else setMode(SELECT);
    }
    /** Long press on empty map, released without dragging: the location card for that spot (Basem, Dec 27). */
    void openSpotCard(float x, float y) {
        GeoPoint g = (GeoPoint) map.getProjection().fromPixels((int) x, (int) y);
        spotLat = g.getLatitude(); spotLon = g.getLongitude();
        selKind = 0; selIdx = -1; selSet.clear(); selPts.clear(); selTxts.clear(); selIns.clear(); cardExpand = 0;
        a.deselectPoint();
        refreshCard(); map.invalidate();
    }
    void closeSpotCard() { spotLat = null; spotLon = null; refreshCard(); map.invalidate(); }
    private void spotCard() {
        setCardVisibility(View.VISIBLE);
        LinearLayout head = ui.hbox();
        head.addView(t(ui.t("Location", "الموقع"), 17, ui.text, true), new LinearLayout.LayoutParams(0, -2, 1f));
        head.setPaddingRelative(0, 0, ui.dp(30), 0);   // one corner X only: the shared wrapper button
        card.addView(head);
        SpotCard.fill(a, card, spotLat, spotLon, store.crsKey(), null);
    }
    /** Any value in a card can be long-pressed, selected and copied (Basem, Dec 27). */
    private void makeCopyable(View v) {
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            if (!tv.isClickable() && tv.length() > 0) tv.setTextIsSelectable(true);
        } else if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) makeCopyable(g.getChildAt(i));
        }
    }
    int zoomBaseMargin;   // bar height + margins: the +/- floor when no card is open

    void updateZoomMargin() {
        if (map == null || a.mapZoomCol == null) return;
        map.post(() -> {
            int w = rootF.getWidth(), h = rootF.getHeight();
            if (w <= 0 || h <= 0) return;
            if (undoRedoBox == null) return;
            int groupHeight=ui.dp(143);
            int plusBottomMargin=ui.dp(h<ui.dp(490)?86:108);
            View add=a.mapRail();FrameLayout.LayoutParams ap=(FrameLayout.LayoutParams)add.getLayoutParams();
            if(ap.bottomMargin!=plusBottomMargin){ap.bottomMargin=plusBottomMargin;add.setLayoutParams(ap);}
            int latest=h-plusBottomMargin-ui.dp(46+14)-groupHeight;
            int oldTop=Math.max(ui.dp(8),Math.min((h-groupHeight)/2,latest));
            int top=Math.max(0,oldTop-ui.dp(46)-ui.dp(9));
            int headerFloor=a.mapHeaderBottom()+ui.dp(3);
            // Keep the established rail positions normally. On short maps or with wrapped header text,
            // keep the new button below the header and preserve the order, using closer gaps if needed.
            int maxBottom=h-plusBottomMargin-ui.dp(46)-ui.dp(8);
            boolean compact=top<headerFloor && headerFloor+groupHeight+ui.dp(46)+ui.dp(9)>maxBottom;
            LinearLayout rail=(LinearLayout)undoRedoBox;
            for(int i=0;i<3;i++){
                View child=rail.getChildAt(i);LinearLayout.LayoutParams margin=(LinearLayout.LayoutParams)child.getLayoutParams();
                int gap=ui.dp(compact?4:i==2?8:9);
                if(margin.bottomMargin!=gap){margin.bottomMargin=gap;child.setLayoutParams(margin);}
            }
            top=Math.max(top,headerFloor);
            FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)undoRedoBox.getLayoutParams();
            if(p.topMargin!=top){p.topMargin=top;undoRedoBox.setLayoutParams(p);}
        });
    }
    /** Bottom panels are centered cards of a fixed width (approved Dec 10: الكروت فى نص الشاشه بالعرض), with a pointer triangle under the card aiming at the Select cell. */
    private int normalCardWidth(int sw) { return Math.max(1, Math.min(sw - ui.dp(76), ui.dp(360))); }
    void clampCardMargins() {
        if (cardWrap == null || rootF == null) return;
        int sw = rootF.getWidth(); if (sw <= 0) return;
        int w = normalCardWidth(sw);
        FrameLayout.LayoutParams cp = (FrameLayout.LayoutParams) cardWrap.getLayoutParams();
        if (cp.width != w || cp.bottomMargin != ui.dp(78) || cp.gravity != (Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL)) {
            cp.width = w; cp.setMargins(0, 0, 0, ui.dp(78)); cp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL; cardWrap.setLayoutParams(cp);
        }
        if (!toolBtns.isEmpty()) {   // the pointer sits on the Select cell's centre, wherever the bar put it
            int[] bl = new int[2], wl = new int[2]; toolBtns.get(0).getLocationInWindow(bl); cardWrap.getLocationInWindow(wl);
            cardWrap.anchorX = bl[0] - wl[0] + toolBtns.get(0).getWidth() / 2f;
        }
    }

    void refreshCard() { refreshCardBody(); makeCopyable(card); updateUndoRedoVis(); a.updateEmptyCard();   // the empty card re-evaluates once this card's visibility is final (setMode order: refreshBar runs first)
        if (card != null && card.getVisibility() == View.VISIBLE) a.dismissSheet();   // one panel at a time: an opening card closes any sheet (Basem, Dec 10)
        if (cardX != null && card != null) cardX.setVisibility(mode == MEASURE ? View.GONE : card.getVisibility()); }
    boolean propsCard = false;   // the Properties card replaced the shape card (Basem, Dec 31)
    int propsExpand = 0;         // which of its three lists is open under its row
    private void refreshCardBody() {
        if (card == null) return;
        card.removeAllViews();
        // one panel at a time, and that includes the Location card: with it open, opening a sheet or a tool row
        // used to leave the card up, and the card's own refresh then dismissed the sheet that had just opened -
        // Layers lit up and nothing appeared (Basem, Dec 31 recording)
        if (hasFloatRow() || a.layerSheetOpen()) { setCardVisibility(View.GONE); return; }
        if (spotLat != null) { spotCard(); return; }
        boolean selMode = mode == SELECT;   // Select (box window merged in) shows selection panels, never a drawing panel
        if(selMode && joinPreview!=null) { joinCard(); return; }
        if (selMode && breakOp) {   // break-at-point (approved breakfix25, Dec 10): step 2 drops a draggable marker - nothing is cut until Cut here
            setCardVisibility(View.VISIBLE);
            breakDistLabel = null;
            TextView step = t(breakStage == 0 ? ui.t("Step 1: tap the polyline to break", "الخطوة ١: المس البولي لاين المراد كسره")
                    : ui.t("Step 2: place the cut", "الخطوة ٢: حدد مكان الكسر"), 13, ui.sub, false);
            step.setPaddingRelative(0, 0, ui.dp(30), 0);
            step.setMinHeight(ui.dp(26));
            card.addView(step, ui.lp(-1, -2, 0, 0, 0, breakStage == 0 ? 0 : 2));
            if (breakStage != 0) {
                Store.SLine bl = selKind == 1 && selIdx >= 0 && selIdx < store.lines.size() ? store.lines.get(selIdx) : null;
                breakDistLabel = t(bl != null && breakEN != null ? breakDistText(bl) : ui.t("Tap on the polyline to drop the marker", "المس البولي لاين لإسقاط العلامة"), 16, ui.text, true);
                card.addView(breakDistLabel, ui.lp(-1, -2, 0, 2, 0, 2));
                card.addView(t(ui.t("Drag the marker into place. It snaps to vertices. Nothing is cut until you confirm.", "اسحب العلامة إلى المكان المطلوب. تثبت على الرؤوس، ولا يُقطع شيء قبل التأكيد."), 12, ui.sub, false), ui.lp(-1, -2, 0, 2, 0, 6));
                Button cut = btn(ui.t("Cut here", "اكسر هنا"), true, v -> applyBreakCut());
                actionRow(card, 46, 2, cut);
            }
            return;
        }
        if (selMode && cornerOp != 0) { cornerCard(); return; }
        if (selMode && selKind == 0 && selTotal() == 0) { setCardVisibility(View.GONE); return; }
        if (selMode && selIns.size() == 1 && selSet.isEmpty() && selPts.isEmpty() && selTxts.isEmpty() && selIns.get(0) >= 0 && selIns.get(0) < store.inserts.size()) {
            insertCard(store.inserts.get(selIns.get(0))); return;   // one block on its own: the same settings a shape gets (Basem, Dec 29)
        }
        if (selMode && selTotal() > 0) { multiCard(); return; }                                       // any box-selected set, even one point (device feedback Dec 9)
        if (selMode && propsCard && selKind == 1 && selIdx >= 0 && selIdx < store.lines.size()) { propsCardView(store.lines.get(selIdx)); return; }   // خصائص replaces the card until Back (Basem, Dec 31)
        if (selMode && selKind == 1) { if (copyActive()) copyCard(); else { shapeCard(); if (!simple()) selActionRows(); } return; }   // single shape: card plus the action bar (device feedback Dec 9)
        if (selMode && selKind == 2) { textCard(); selActionRows(); return; }                          // single text: card plus the action bar
        if (mode == VERTEX) { vertexCard(); return; }
        if (mode == MEASURE) { measureCard(); return; }
        if (mode == CLOUD) {
            setCardVisibility(View.VISIBLE);
            TextView prompt = t(ui.t("Tap a saved closed shape to outline it with a revision cloud, or draw a cloud with points.", "المس شكلًا محفوظًا لعمل سحابة حوله، أو ارسم سحابة بنقط."), 13, ui.sub, false);
            prompt.setPaddingRelative(0, 0, ui.dp(30), 0);
            prompt.setMinHeight(ui.dp(26));
            card.addView(prompt, ui.lp(-1, -2, 0, 0, 0, 8));
            Button dc = btn(ui.t("Draw cloud", "ارسم سحابة"), true, v -> startCloudDraw()); dc.setMinimumHeight(ui.dp(48));   // wrap height, same size at normal font
            card.addView(dc, ui.lp(-1, -2, 0, 0, 0, 6));
            return;
        }
        setCardVisibility(View.VISIBLE);
        List<double[]> pts = new ArrayList<>(draft);
        double[] tg = target();
        if (mode == POINT) {
            double[] en = toCrs(tg); Crs c = Crs.fromKey(store.crsKey());
            String co = c.geographic ? (a.dmsFmt() ? MainActivity.dms(en[1], 'N', 'S') + "  " + MainActivity.dms(en[0], 'E', 'W') : String.format(Locale.US, "%.6f, %.6f", en[1], en[0])) : String.format(Locale.US, "E:%1$." + (a.prec() + 2) + "f  N:%2$." + (a.prec() + 2) + "f", en[0], en[1]);   // colon after the letter (Basem, Dec 10)
            LinearLayout r = ui.hbox(); TextView hint = t(snapTo != null ? ui.t("Snap: ", "التقاط: ") + snapLabel : ui.t("Move the map, then tap Add point", "حرّك الخريطة ثم اضغط إضافة نقطة"), 12, snapTo != null ? 0xFF2F9E44 : ui.sub, false);
            r.addView(hint, new LinearLayout.LayoutParams(0, -2, 1f)); FrameLayout mg = sq("magnet", snapOn, v -> { snapOn = !snapOn; store.prefs.edit().putBoolean("snap", snapOn).apply(); moved(); refreshCard(); }); mg.setOnLongClickListener(v -> { snapSheet(); return true; }); r.addView(mg, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(34)));
            addDrawHeader(r);
            TextView cv = t(co, 15, ui.text, true); cv.setTextDirection(View.TEXT_DIRECTION_LTR); card.addView(cv, ui.lp(-2, -2, 0, 2, 0, 8));
            Button pa = btn(ui.t("Add point", "إضافة نقطة"), true, v -> addPointAtTarget()); pa.setMinimumHeight(ui.dp(48));
            card.addView(pa, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        if (mode == LINE) {   // straight or curved while connecting points (Basem, Dec 29)
            LinearLayout r0 = ui.hbox();
            TextView hint = t(snapTo != null ? ui.t("Snap: ", "التقاط: ") + snapLabel : ui.t(draft.isEmpty() ? "Line: tap the first point" : "Line: tap the next point", draft.isEmpty() ? "الخط: المس النقطة الأولى" : "الخط: المس النقطة التالية"), 12, snapTo != null ? 0xFF2F9E44 : ui.sub, false);
            r0.addView(hint, new LinearLayout.LayoutParams(0, -2, 1f));
            r0.addView(sq("magnet", snapOn, v -> { snapOn = !snapOn; store.prefs.edit().putBoolean("snap", snapOn).apply(); moved(); refreshCard(); }), new LinearLayout.LayoutParams(ui.dp(40), ui.dp(34)));
            addDrawHeader(r0);
        }
        if (mode == CIRCLE || mode == ARC || mode == RECT || mode == LEADER) {
            LinearLayout r0 = ui.hbox(); TextView hint = t(snapTo != null ? ui.t("Snap: ", "التقاط: ") + snapLabel
                    : mode == RECT ? ui.t(draft.isEmpty() ? "Rectangle: first corner" : "Rectangle: opposite corner", draft.isEmpty() ? "المستطيل: الركن الأول" : "المستطيل: الركن المقابل")
                    : mode == LEADER ? ui.t(draft.isEmpty() ? "Leader: the point to show (arrow)" : draft.size() == 1 ? "Leader: the bend" : "Leader: where the text goes", draft.isEmpty() ? "خط الإشارة: النقطة المشار إليها (السهم)" : draft.size() == 1 ? "خط الإشارة: نقطة الكسر" : "خط الإشارة: مكان النص")
                    : (mode == CIRCLE ? ui.t(draft.isEmpty() ? "Center of the circle" : circleTyped ? "Enter circle size" : "A point on the circle", draft.isEmpty() ? "مركز الدائرة" : circleTyped ? "أدخل مقاس الدائرة" : "نقطة على المحيط")
                                      : arcSidePick != 0 ? ui.t("Arc: tap the side the curve bulges to", "القوس: المس الجهة التي يتقوس ناحيتها")
                                      : arcRadius ? ui.t(draft.isEmpty() ? "Arc: start point" : "Arc: end point", draft.isEmpty() ? "القوس: نقطة البداية" : "القوس: نقطة النهاية")
                                      : ui.t(draft.size() < 2 ? "Arc: start, then middle" : "Arc: end point", draft.size() < 2 ? "القوس: البداية ثم الوسط" : "القوس: نقطة النهاية")), 12, snapTo != null ? 0xFF2F9E44 : ui.sub, false);
            r0.addView(hint, new LinearLayout.LayoutParams(0, -2, 1f));
            r0.addView(sq("magnet", snapOn, v -> { snapOn = !snapOn; store.prefs.edit().putBoolean("snap", snapOn).apply(); moved(); refreshCard(); }), new LinearLayout.LayoutParams(ui.dp(40), ui.dp(34)));
            addDrawHeader(r0);
            if (mode == CIRCLE && !draft.isEmpty()) {
                double[] tg2 = target(); Crs cc = Crs.fromKey(store.crsKey());
                double[] e0 = cc.fromLatLon(draft.get(0)[0], draft.get(0)[1]), e1 = cc.fromLatLon(tg2[0], tg2[1]);
                TextView rv = t(ui.t("Radius ", "نصف القطر ") + ui.iso(a.fmtDist(Math.hypot(e1[0] - e0[0], e1[1] - e0[1])).replace(' ', '\u00A0')), 19, ui.primaryInk, true);
                card.addView(rv, ui.lp(-2, -2, 0, 4, 0, 8));
            }
            if (mode == CIRCLE && !draft.isEmpty() && !Crs.fromKey(store.crsKey()).geographic && circleTyped) {
                typedCircleRow();
                Button reset = circleAction("undo", ui.t("Undo", "تراجع"), v -> { draft.clear(); resetDims(); moved(); refreshCard(); map.invalidate(); });
                Button create = circleAction("check", ui.t("Create", "إنشاء"), true, v -> createCircleFromSizeOrMap());
                circleActionPair(reset, create);
                card.addView(ui.label(ui.t("Leave blank to use the map radius", "اترك الخانة فارغة لاستخدام نصف القطر من الخريطة"),11,ui.sub,false), ui.lp(-1,-2,0,5,0,0));
                return;
            }
            if (mode == CIRCLE && !draft.isEmpty() && !Crs.fromKey(store.crsKey()).geographic) {
                Button fromMap = circleAction("check", ui.t("Use map radius", "استخدم نصف القطر من الخريطة"), v -> addVertex());
                Button type = circleAction("edit", ui.t("Type a size", "اكتب المقاس"), v -> { circleTyped = true; refreshCard(); });
                circleActionPair(fromMap,type);
                Button undo = circleAction("undo",ui.t("Reset center","إعادة تحديد المركز"),v -> { draft.clear(); resetDims(); moved(); refreshCard(); map.invalidate(); });
                card.addView(undo,ui.lp(-1,-2,0,8,0,0));
                return;
            }
            if (mode == RECT && draft.size() == 1 && !Crs.fromKey(store.crsKey()).geographic) typedRectRow();
            String action = mode == RECT ? (draft.isEmpty() ? ui.t("First corner", "الركن الأول") : ui.t("Opposite corner", "الركن المقابل"))
                    : mode == LEADER ? (draft.isEmpty() ? ui.t("Arrow point", "نقطة السهم") : draft.size() == 1 ? ui.t("Bend point", "نقطة الكسر") : ui.t("Text position", "مكان النص"))
                    : mode == CIRCLE ? (draft.isEmpty() ? ui.t("Set center", "تحديد المركز") : ui.t("Use map radius", "استخدم نصف القطر من الخريطة"))
                    : ui.t("Add point", "إضافة نقطة");
            Button add = mode == CIRCLE && !draft.isEmpty() ? circleAction("check", action, v -> addVertex()) : btn(action, true, v -> addVertex());
            card.addView(add, ui.lp(-1, -2, 0, 6, 0, 0));
            if (!draft.isEmpty()) {
                View.OnClickListener undoAction = v -> { draft.remove(draft.size() - 1); if (draft.isEmpty()) resetDims(); moved(); refreshCard(); map.invalidate(); };
                Button undo = mode == CIRCLE ? circleAction("undo", ui.t("Reset center", "إعادة تحديد المركز"), undoAction)
                        : btn(ui.t("Undo point", "تراجع عن النقطة"), false, undoAction);
                actionRow(card, 44, 6, undo);
            }
            return;
        }
        List<double[]> withT = new ArrayList<>(pts);
        boolean closedShape = mode == AREA;
        if (mode == AREA) {
            double ar = pts.size() >= 3 ? Geo.area(pts) : 0, per = pts.size() >= 2 ? Geo.length(pts, true) : 0;
            LinearLayout h = ui.hbox(); h.addView(t(cloudDraw ? ui.t("Cloud outline", "مخطط السحابة") : ui.t("Area", "المساحة"), 13, ui.sub, true), new LinearLayout.LayoutParams(0, -2, 1f));
            String[] us = {ui.t("m²", "م²"), ui.t("ha", "هكتار"), ui.t("km²", "كم²")};
            areaUnit = 0;   // one unit row removed: the area is shown in m2 (Basem, Dec 30)
            if (!cloudDraw) {
                h.setPaddingRelative(0, 0, ui.dp(30), 0);
                h.setMinimumHeight(ui.dp(26));
            }
            card.addView(h, ui.lp(-1, -2, 0, cloudDraw ? 22 : 0, 0, 4));
            TextView big = t(Geo.fmt(Geo.toUnit(ar, areaUnit)) + " " + us[areaUnit], 28, ui.primaryInk, true); big.setTextDirection(View.TEXT_DIRECTION_LTR); card.addView(big);
            LinearLayout r = ui.hbox(); r.addView(t(ui.t("Perimeter ", "المحيط ") + a.fmtDist(per) + "   ·   " + pts.size() + "\u00a0" + (pts.size() == 1 ? ui.t("vertex", "رأس") : ui.t("vertices", "رؤوس")), 13, ui.text, false)); card.addView(r, ui.lp(-1, -2, 0, 2, 0, 8));
        } else {
            double tot = pts.size() >= 2 ? Geo.length(pts, false) : 0, last = pts.size() >= 2 ? Geo.segment(pts, pts.size() - 2) : 0;
            LinearLayout r = ui.hbox();
            r.addView(col2(ui.t("Total length", "الطول الكلي"), a.fmtDist(tot), ui.primary, 24), new LinearLayout.LayoutParams(0, -2, 1f));
            r.addView(col2(ui.t("Last side", "آخر ضلع"), a.fmtDist(last), ui.text, 16)); card.addView(r, ui.lp(-1, -2, 0, 23, 0, 0));
            if (mode == MEASURE && pts.size() >= 3) {
                TextView ex = t(ui.t("If closed: area ", "لو مغلق: المساحة ") + Geo.fmt(Geo.area(pts)) + ui.t(" m²", " م²") + ui.t(", perimeter ", "، المحيط ") + a.fmtDist(Geo.length(pts, true)), 12, ui.sub, false);
                card.addView(ex, ui.lp(-2, -2, 0, 2, 0, 0));
            }
            card.addView(new View(a), new LinearLayout.LayoutParams(1, ui.dp(8)));
        }
        if (mode != LINE) {   // the line card already says what the X is on in its header row, so it is not repeated here (Basem, Dec 29)
            // always one line of the same height: a row that came and went made the card breathe, and the X with it (Basem, Dec 29)
            boolean hasSnap = snapTo != null && !measured;
            TextView sn = t(hasSnap ? ui.t("Snap: ", "التقاط: ") + snapLabel
                    : draft.isEmpty() ? ui.t("Move the map, then tap Add point", "حرّك الخريطة ثم اضغط إضافة نقطة") : " ",
                    12, hasSnap ? 0xFF2F9E44 : ui.sub, hasSnap);
            sn.setMinHeight(ui.dp(16));
            card.addView(sn, ui.lp(-2, -2, 0, 0, 0, 6));
        }
        if (mode == MEASURE && measured) {
            Button s1 = btn(ui.t("Save as line", "حفظ كخط"), true, v -> finishDraft(false)); Button s2 = btn(pts.size() >= 3 ? ui.t("Save as area", "حفظ كمساحة") : ui.t("New", "جديد"), false, v -> { if (pts.size() >= 3) finishDraft(true); else { draft.clear(); measured = false; refreshCard(); map.invalidate(); } });
            actionRow(card, 48, 0, s1, s2);
            if (pts.size() >= 3) card.addView(btn(ui.t("New measurement", "قياس جديد"), false, v -> { draft.clear(); measured = false; refreshCard(); map.invalidate(); }), ui.lp(-1, -2, 0, 8, 0, 0));
            return;
        }
        LinearLayout r = ui.hbox();
        boolean areaCreate = mode == AREA && !cloudDraw;
        int compact = areaCreate ? 48 : (mode == LINE ? 46 : 50), gap = areaCreate ? 6 : (mode == LINE ? 5 : 8);   // five buttons in the line row must fit one line
        r.addView(sq("undo", false, v -> { if (!draft.isEmpty()) { draft.remove(draft.size() - 1); moved(); refreshCard(); map.invalidate(); } }), new LinearLayout.LayoutParams(ui.dp(compact), ui.dp(48)));
        if (mode != LINE) {   // LINE carries its magnet in the header row, so it shows once, not twice (Basem, Dec 29)
            FrameLayout mg2 = sq("magnet", snapOn, v -> { snapOn = !snapOn; store.prefs.edit().putBoolean("snap", snapOn).apply(); moved(); refreshCard(); }); mg2.setOnLongClickListener(v -> { snapSheet(); return true; }); LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(ui.dp(compact), ui.dp(48)); ml.setMarginStart(ui.dp(gap)); r.addView(mg2, ml);
        }
        if (mode == LINE) {   // Straight and Curved as two icons beside the check, not a whole row of their own (Basem, Dec 29)
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ui.dp(compact), ui.dp(48)); sl.setMarginStart(ui.dp(gap));
            r.addView(sq("line", !curveDraw, v -> { curveDraw = false; refreshCard(); map.invalidate(); }), sl);
            r.getChildAt(r.getChildCount() - 1).setContentDescription(ui.t("Straight", "مستقيم"));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ui.dp(compact), ui.dp(48)); cl.setMarginStart(ui.dp(gap));
            r.addView(sq("arc", curveDraw, v -> { curveDraw = true; refreshCard(); map.invalidate(); }), cl);
            r.getChildAt(r.getChildCount() - 1).setContentDescription(ui.t("Curved", "منحنى"));
        }
        {   // the point button is a + icon in the same row, right before Create / the check (Basem, Dec 30)
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ui.dp(mode == LINE ? 46 : compact), ui.dp(48)); pl.setMarginStart(ui.dp(gap));
            r.addView(sq("plus", false, v -> addVertex()), pl);
            r.getChildAt(r.getChildCount() - 1).setContentDescription(ui.t("Add point", "إضافة نقطة"));
        }
        if (areaCreate) {
            Button create = circleAction("check", ui.t("Create", "إنشاء"), v -> done());
            create.setTextSize(13);
            create.setPaddingRelative(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(8));
            centerActionCaption(create, 14, 3);
            create.setMinimumHeight(ui.dp(48));
            create.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);
            // the tick must sit WITH the word, not at the button's left edge: the border goes on a wrapper and the
            // icon+label group is centred inside it (Basem, Dec 30: the tick was detached from «Create»)
            FrameLayout wrap = new FrameLayout(a);
            android.graphics.drawable.Drawable border = create.getBackground();
            create.setBackground(null);
            wrap.setBackground(border);
            wrap.addView(create, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            wrap.setOnClickListener(v -> create.performClick());
            wrap.setMinimumHeight(ui.dp(48));
            LinearLayout.LayoutParams action = new LinearLayout.LayoutParams(0, -1, 1f);
            action.setMarginStart(ui.dp(gap));
            r.addView(wrap, action);
        } else {
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ui.dp(compact), ui.dp(48)); dl.setMarginStart(ui.dp(gap)); r.addView(sq("check", false, v -> done()), dl);
        }
        card.addView(r);
        // the card just changed the free area under the X: re-read what it points at, so the pick never drifts from the X (Basem, Dec 29).
        // snapOnly: this re-read must not call refreshCard again, or the card would rebuild, post, re-read, rebuild for ever (Basem, Dec 30)
        card.post(() -> { snapOnly = true; try { moved(); } finally { snapOnly = false; } });
    }

    /** Leave the shared corner Close button its own touch target. */
    private void addDrawHeader(LinearLayout row) {
        row.setPaddingRelative(0, 0, ui.dp(30), 0);
        row.setGravity(Gravity.CENTER_VERTICAL);
        View snap = row.getChildAt(row.getChildCount() - 1);
        snap.setTag("draw-snap");
        snap.setContentDescription(ui.t("Snap", "التقاط"));
        snap.setSelected(snapOn);
        snap.setOnLongClickListener(v -> { snapSheet(); return true; });
        card.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    /** Tap-to-connect (Settings): add a stored point to the draft, or a free vertex at the tapped spot. */
    void tapPoint(int storeIdx) {
        if (storeIdx < 0 || storeIdx >= store.points.size()) return;
        Store.SPoint sp = store.points.get(storeIdx); double[] q = sp.latLon();
        if (!draft.isEmpty()) { double[] l = draft.get(draft.size() - 1); if (Geo.length(Arrays.asList(l, q), false) < 0.01) return; }
        draft.add(sp.hasZ ? new double[]{q[0], q[1], sp.z} : q); snapTo = q; snapLabel = sp.name; snapZ = sp.hasZ ? sp.z : Double.NaN;
        if (autoComplete()) return; refreshCard(); map.invalidate();
    }
    void tapFree(double lat, double lon) {
        double[] q = {lat, lon};
        if (!draft.isEmpty()) { double[] l = draft.get(draft.size() - 1); if (Geo.length(Arrays.asList(l, q), false) < 0.01) return; }
        draft.add(q); if (autoComplete()) return; refreshCard(); map.invalidate();
    }

    void addVertex() {
        if (arcSidePick != 0) { applyArcSidePick(map.getWidth() / 2f, crossY()); return; }   // Add point picks the side, never a third point
        if (snapOn) moved();   // the point goes where the X is over NOW: a snap left over from before a zoom or a card change must not decide it (Basem, Dec 29)
        if (mode == LEADER && draft.size() >= 3) { leaderText(null); return; }
        double[] t = target().clone();
        if (!draft.isEmpty()) { double[] l = draft.get(draft.size() - 1); if (Geo.length(Arrays.asList(l, t), false) < 0.01) return; }
        draft.add(snapTo != null && !Double.isNaN(snapZ) ? new double[]{t[0], t[1], snapZ} : t);
        if (autoComplete()) return;
        moved(); refreshCard(); map.invalidate();
    }

    /** Rectangle with its second corner, leader with its third point: finish (the leader asks for its text first). */
    private boolean autoComplete() {
        if (mode == CIRCLE && draft.size() == 2) { finishCircle(); return true; }
        if (mode == ARC && arcRadius && draft.size() == 2) { arcRadiusPrompt(); return true; }
        if (mode == ARC && draft.size() == 3) { finishArc(); return true; }
        if (mode == RECT && draft.size() == 2) { finishRect(); return true; }
        if (mode == LEADER && draft.size() >= 3) { leaderText(null); return true; }
        return false;
    }

    /** Rectangle from two opposite corners, aligned to the project CRS (E/N). Saved as a plain closed 4-vertex shape. */
    private EditText dimEdit(String hint, boolean first) {
        EditText ev = a.edit(hint, true); ev.setText(first ? dimA : dimB);
        ev.addTextChangedListener(new android.text.TextWatcher() { public void beforeTextChanged(CharSequence x, int y, int z, int w) { } public void onTextChanged(CharSequence x, int y, int z, int w) { if (first) dimA = x.toString(); else dimB = x.toString(); } public void afterTextChanged(android.text.Editable x) { } });
        return ev;
    }
    private void field(LinearLayout panel, TextView label, EditText input) {
        LinearLayout row = ui.vbox();
        if (input.getId() == View.NO_ID) input.setId(View.generateViewId());
        label.setLabelFor(input.getId());
        row.addView(label, new LinearLayout.LayoutParams(-1, -2));
        row.addView(input, new LinearLayout.LayoutParams(-1, -2));
        panel.addView(row, ui.lp(-1, -2, 0, 6, 0, 0));
    }
    private TextView fieldLabel(String label) { return t(label, 12, ui.sub, true); }

    private static double num(String s) { try { double d = Double.parseDouble(s.trim().replace(',', '.')); return Double.isNaN(d) || Double.isInfinite(d) ? -1 : d; } catch (Exception e) { return -1; } }

    /** Typed size next to the map tap (approved mockup, Dec 9): radius or diameter in metres. */
    private void typedCircleRow() {
        LinearLayout cr = ui.hbox();
        cr.addView(a.chipView(ui.t("Radius", "نصف القطر"), !dimDiam, v -> { dimDiam = false; refreshCard(); }));
        cr.addView(a.chipView(ui.t("Diameter", "القطر"), dimDiam, v -> { dimDiam = true; refreshCard(); }));
        card.addView(cr);
        card.addView(ui.label(dimDiam ? ui.t("Diameter in metres", "القطر بالمتر") : ui.t("Radius in metres", "نصف القطر بالمتر"), 12, ui.sub, false));
        EditText size=dimEdit(dimDiam ? ui.t("Type the diameter", "اكتب القطر") : ui.t("Type the radius", "اكتب نصف القطر"), true);
        size.setTag("circle-size");
        card.addView(size, ui.lp(-1, -2, 0, 4, 0, 4));
    }
    private void createCircleFromSizeOrMap() {
        if (mode != CIRCLE || draft.size() != 1) return;
        if (!dimA.trim().isEmpty()) { createCircleTyped(); return; }
        if (Geo.length(Arrays.asList(draft.get(0),target()),false) < 0.01) {
            Toast.makeText(a, ui.t("Pick a map point away from the center", "اختر نقطة على الخريطة بعيدة عن المركز"),Toast.LENGTH_SHORT).show(); return;
        }
        addVertex();
    }
    void createCircleTyped() {
        if (mode != CIRCLE || draft.size() != 1) return;
        double v = num(dimA); double r = dimDiam ? v / 2 : v;
        if (!(r > 0)) { Toast.makeText(a, ui.t("Type a value more than zero", "اكتب قيمة أكبر من صفر"), Toast.LENGTH_SHORT).show(); return; }
        Crs c = Crs.fromKey(store.crsKey()); double[] e0 = c.fromLatLon(draft.get(0)[0], draft.get(0)[1]);
        draft.add(c.toLatLon(e0[0] + r, e0[1])); resetDims(); finishCircle();
    }

    /** Typed width (east-west) and length (north-south) from the first corner, with the direction chosen or taken from the crosshair. */
    private int rectDir() {
        if (dimDir >= 0) return dimDir;
        Crs c = Crs.fromKey(store.crsKey()); double[] e0 = c.fromLatLon(draft.get(0)[0], draft.get(0)[1]), et = c.fromLatLon(target()[0], target()[1]);
        boolean east = et[0] >= e0[0], north = et[1] >= e0[1];
        return north ? (east ? 0 : 1) : (east ? 2 : 3);
    }
    private void typedRectRow() {
        LinearLayout tr = ui.hbox();
        LinearLayout lb = ui.hbox();
        lb.addView(ui.label(ui.t("Width, east-west (m)", "العرض شرق-غرب (م)"), 12, ui.sub, false), new LinearLayout.LayoutParams(0, -2, 1f));
        lb.addView(ui.label(ui.t("Length, north-south (m)", "الطول شمال-جنوب (م)"), 12, ui.sub, false), ui.lp(0, -2, 8, 0, 0, 0)); ((LinearLayout.LayoutParams) lb.getChildAt(1).getLayoutParams()).weight = 1;
        card.addView(lb, ui.lp(-1, -2, 0, 4, 0, 0));
        tr.addView(dimEdit(ui.t("Width (m)", "العرض (م)"), true), new LinearLayout.LayoutParams(0, -2, 1f));
        tr.addView(dimEdit(ui.t("Length (m)", "الطول (م)"), false), ui.lp(0, -2, 8, 0, 0, 0)); ((LinearLayout.LayoutParams) tr.getChildAt(1).getLayoutParams()).weight = 1;
        card.addView(tr, ui.lp(-1, -2, 0, 4, 0, 4));
        String[] dn = {ui.t("North-East", "شمال شرق"), ui.t("North-West", "شمال غرب"), ui.t("South-East", "جنوب شرق"), ui.t("South-West", "جنوب غرب")}; int cur = rectDir();
        LinearLayout d1 = ui.hbox(), d2 = ui.hbox();
        for (int i = 0; i < 4; i++) { final int k = i; (i < 2 ? d1 : d2).addView(a.chipView(dn[i], cur == k, v -> { dimDir = k; refreshCard(); })); }
        card.addView(ui.label(ui.t("Direction from the first corner", "الاتجاه من الركن الأول"), 12, ui.sub, false)); card.addView(d1); card.addView(d2);
        card.addView(btn(ui.t("Create rectangle", "إنشاء المستطيل"), false, v -> createRectTyped()), ui.lp(-1, -2, 0, 4, 0, 8));
    }
    void createRectTyped() {
        if (mode != RECT || draft.size() != 1) return;
        double w = num(dimA), h = num(dimB);
        if (!(w > 0) || !(h > 0)) { Toast.makeText(a, ui.t("Type width and length, both more than zero", "اكتب العرض والطول، كلاهما أكبر من صفر"), Toast.LENGTH_SHORT).show(); return; }
        int d = rectDir(); Crs c = Crs.fromKey(store.crsKey()); double[] e0 = c.fromLatLon(draft.get(0)[0], draft.get(0)[1]);
        draft.add(c.toLatLon(e0[0] + (d == 0 || d == 2 ? w : -w), e0[1] + (d < 2 ? h : -h))); resetDims(); finishRect();
    }

    /** A closed 4-vertex plain shape with right angles (drawn rectangles, also rotated or copied ones). */
    static boolean isRectShape(Store.SLine l) {
        if (!l.isPlain() || !l.closed || l.pts.size() != 4) return false;
        double[] p0 = l.pts.get(0), p1 = l.pts.get(1), p2 = l.pts.get(2), p3 = l.pts.get(3);
        double ax = p1[0] - p0[0], ay = p1[1] - p0[1], bx = p3[0] - p0[0], by = p3[1] - p0[1];
        double la = Math.hypot(ax, ay), lb = Math.hypot(bx, by); if (la < 1e-9 || lb < 1e-9) return false;
        double tol = 1e-6 * Math.max(la, lb) + 1e-9;
        return Math.abs(ax * bx + ay * by) <= 1e-6 * la * lb && Math.abs(p2[0] - (p0[0] + ax + bx)) <= tol && Math.abs(p2[1] - (p0[1] + ay + by)) <= tol;
    }
    /** First corner fixed; the two sides keep their directions. */
    static void resizeRect(Store.SLine l, double w, double h) {
        double[] p0 = l.pts.get(0), p1 = l.pts.get(1), p3 = l.pts.get(3);
        double ax = p1[0] - p0[0], ay = p1[1] - p0[1], bx = p3[0] - p0[0], by = p3[1] - p0[1]; double la = Math.hypot(ax, ay), lb = Math.hypot(bx, by);
        ax = ax / la * w; ay = ay / la * w; bx = bx / lb * h; by = by / lb * h;
        List<double[]> n = new ArrayList<>();
        n.add(p0.clone()); n.add(new double[]{p0[0] + ax, p0[1] + ay}); n.add(new double[]{p0[0] + ax + bx, p0[1] + ay + by}); n.add(new double[]{p0[0] + bx, p0[1] + by});
        for (int i = 1; i < 4; i++) if (l.pts.get(i).length > 2) { double[] q = n.get(i); n.set(i, new double[]{q[0], q[1], l.pts.get(i)[2]}); }
        l.pts = n;
    }

    void finishRect() {
        Crs c = Crs.fromKey(store.crsKey()); double[] a0 = c.fromLatLon(draft.get(0)[0], draft.get(0)[1]), b0 = c.fromLatLon(draft.get(1)[0], draft.get(1)[1]);
        List<double[]> k = DrawGeo.rectCorners(a0, b0);
        if (k == null) { draft.clear(); Toast.makeText(a, ui.t("The two corners are on one line, so there is no rectangle. Pick them again.", "الركنان على خط واحد فلا يوجد مستطيل. اخترهما من جديد."), Toast.LENGTH_SHORT).show(); changed(); return; }
        store.pushUndo();
        Store.SLine l = new Store.SLine(); l.crs = store.crsKey(); l.layer = DRAW; l.closed = true; l.pts.addAll(k);
        store.lines.add(l); store.edited(); draft.clear(); measured = false; mode = SELECT; refreshBar();
        selKind = 1; selIdx = store.lines.size() - 1; cross.setVisibility(View.GONE); a.deselectPoint();
        Toast.makeText(a, ui.t("Saved in the project", "تم الحفظ في المشروع"), Toast.LENGTH_SHORT).show(); changed();
    }

    /** Leader text: asked after the three points. With an existing leader it edits that text. */
    void leaderText(Store.SLine existing) {
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0); EditText v = a.edit(ui.t("Text", "النص"), false); if (existing != null) v.setText(existing.text); box.addView(v);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        ui.dlg(a).setTitle(existing == null ? ui.t("Leader text", "نص خط الإشارة") : ui.t("Edit text", "تعديل النص")).setView(box).setPositiveButton(ui.t("OK", "حسنًا"), (d, w) -> {
            String s = v.getText().toString().trim().replaceAll("[\\r\\n]", " "); if (s.isEmpty()) return;
            if (existing != null) { store.pushUndo(); existing.text = s; store.edited(); changed(); } else finishLeader(s);
        }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }

    void finishLeader(String text) {
        if (draft.size() < 3) return;
        Crs c = Crs.fromKey(store.crsKey()); Store.SLine l = new Store.SLine(); l.crs = store.crsKey(); l.layer = DRAW; l.kind = "L"; l.text = text;
        for (int i = 0; i < 3; i++) l.pts.add(c.fromLatLon(draft.get(i)[0], draft.get(i)[1]));
        if (Math.hypot(l.pts.get(0)[0] - l.pts.get(1)[0], l.pts.get(0)[1] - l.pts.get(1)[1]) < 1e-6) { draft.clear(); Toast.makeText(a, ui.t("The arrow point and the bend are the same spot. Pick them again.", "نقطة السهم ونقطة الكسر في نفس المكان. اخترهما من جديد."), Toast.LENGTH_SHORT).show(); changed(); return; }
        store.pushUndo();
        store.lines.add(l); store.edited(); draft.clear(); measured = false; mode = SELECT; refreshBar();
        selKind = 1; selIdx = store.lines.size() - 1; cross.setVisibility(View.GONE); a.deselectPoint();
        Toast.makeText(a, ui.t("Saved in the project", "تم الحفظ في المشروع"), Toast.LENGTH_SHORT).show(); changed();
    }

    void addPointAtTarget() {
        if (snapOn) moved();   // the point goes where the X is over NOW, never to a snap target left over from an earlier layout (Basem, Dec 29)
        double[] en = toCrs(target()); store.pushUndo();
        Store.SPoint p = new Store.SPoint(); p.crs = store.crsKey(); p.e = en[0]; p.n = en[1]; p.layer = "";
        int n = store.points.size() + 1; Set<String> names = new HashSet<>(); for (Store.SPoint q : store.points) names.add(q.name);
        while (names.contains(String.valueOf(n))) n++; p.name = String.valueOf(n);   // numeric fallback, no invented prefix (approved Dec 10)
        store.points.add(p); store.edited(); Toast.makeText(a, p.name + " " + ui.t("added", "تمت الإضافة"), Toast.LENGTH_SHORT).show(); changed();
    }

    void done() {
        if (mode == CIRCLE) { if (draft.size() < 2) { Toast.makeText(a, ui.t("Center first, then a point on the circle", "المركز أولًا ثم نقطة على المحيط"), Toast.LENGTH_SHORT).show(); return; } finishCircle(); return; }
        if (mode == ARC) { if (draft.size() < 3) { Toast.makeText(a, ui.t("Three points: start, middle, end", "ثلاث نقاط: البداية والوسط والنهاية"), Toast.LENGTH_SHORT).show(); return; } finishArc(); return; }
        if (mode == RECT) { Toast.makeText(a, ui.t("Two opposite corners", "ركنان متقابلان"), Toast.LENGTH_SHORT).show(); return; }
        if (mode == LEADER) { Toast.makeText(a, ui.t("Three points: arrow, bend, text position", "ثلاث نقاط: السهم والكسر ومكان النص"), Toast.LENGTH_SHORT).show(); return; }
        if (cloudDraw) {
            if (draft.size() < 3) { Toast.makeText(a, ui.t("Add at least 3 points around the area", "أضف 3 نقاط على الأقل حول المنطقة"), Toast.LENGTH_SHORT).show(); return; }
            Store.SLine tmp = new Store.SLine(); tmp.crs = store.crsKey(); tmp.closed = true;
            for (double[] q : draft) { double[] en = toCrs(q); tmp.pts.add(new double[]{en[0], en[1]}); }
            cloudOptions(tmp, true); return;
        }
        int min = mode == AREA ? 3 : (mode == MEASURE && mKind >= 2) ? 3 : 2;
        if (draft.size() < min) { Toast.makeText(a, ui.t(min == 3 ? "Add 3 points first" : "Add more points first", min == 3 ? "أضف ٣ نقاط أولًا" : "أضف نقاطًا أكثر أولًا"), Toast.LENGTH_SHORT).show(); return; }
        if (mode == MEASURE) {
            if (mKind == 3) { double[] A = toCrsM(draft.get(0)), M = toCrsM(draft.get(1)), B = toCrsM(draft.get(2)); curveInfo = a.fmtDist(DrawGeo.arcLength(A[0], A[1], M[0], M[1], B[0], B[1])); }
            measured = true; cross.setVisibility(View.GONE); refreshCard(); map.invalidate(); return;
        }
        finishDraft(mode == AREA);
    }

    /** A smooth curve through the drawn points (Catmull-Rom), so a line can be drawn curved instead of straight (Basem, Dec 29). */
    static List<double[]> smoothPath(List<double[]> p, int per) {
        if (p == null || p.size() < 3) return p;
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < p.size() - 1; i++) {
            double[] p0 = p.get(Math.max(0, i - 1)), p1 = p.get(i), p2 = p.get(i + 1), p3 = p.get(Math.min(p.size() - 1, i + 2));
            for (int k = 0; k < per; k++) {
                double t = k / (double) per, t2 = t * t, t3 = t2 * t;
                double x = 0.5 * (2 * p1[0] + (-p0[0] + p2[0]) * t + (2 * p0[0] - 5 * p1[0] + 4 * p2[0] - p3[0]) * t2 + (-p0[0] + 3 * p1[0] - 3 * p2[0] + p3[0]) * t3);
                double y = 0.5 * (2 * p1[1] + (-p0[1] + p2[1]) * t + (2 * p0[1] - 5 * p1[1] + 4 * p2[1] - p3[1]) * t2 + (-p0[1] + 3 * p1[1] - 3 * p2[1] + p3[1]) * t3);
                out.add(new double[]{x, y});
            }
        }
        out.add(p.get(p.size() - 1));
        return out;
    }

    void finishDraft(boolean closed) {
        store.pushUndo();
        Store.SLine l = new Store.SLine(); l.crs = store.crsKey(); l.layer = DRAW; l.closed = closed;
        List<double[]> src = curveDraw && !closed ? smoothPath(new ArrayList<>(draft), 12) : draft;
        for (double[] p : src) { double[] en = toCrs(p); l.pts.add(p.length > 2 ? new double[]{en[0], en[1], p[2]} : en); }
        store.lines.add(l); store.edited(); draft.clear(); measured = false; mode = SELECT; refreshBar();
        selKind = 1; selIdx = store.lines.size() - 1; cross.setVisibility(View.GONE); a.deselectPoint();
        Toast.makeText(a, ui.t("Saved in the project", "تم الحفظ في المشروع"), Toast.LENGTH_SHORT).show(); changed();
    }

    /** The pointer uses reserved space inside the same popup as its panel, not a separately measured trailing view. */
    private final class ToolPanel extends LinearLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path pointer = new Path();
        private float anchorX;
        ToolPanel() {
            super(a); setOrientation(VERTICAL); setPadding(0, 0, 0, ui.dp(15));
            paint.setColor(ui.card);
        }
        @Override protected void dispatchDraw(Canvas c) {
            super.dispatchDraw(c);
            float half = ui.dp(11), base = getHeight() - getPaddingBottom(), tip = getHeight() - ui.dp(1);
            float cx = Math.max(0, Math.min(getWidth(), anchorX));
            float bx = Math.max(half, Math.min(getWidth() - half, cx));
            pointer.reset(); pointer.moveTo(bx - half, base); pointer.lineTo(bx + half, base);
            pointer.lineTo(cx, tip); pointer.close(); c.drawPath(pointer, paint);
        }
    }

    android.widget.PopupWindow toolPopup;
    final Rect menuBounds = new Rect();

    int primaryMenuWidth() {
        int viewport = rootF.getWidth() > 0 ? rootF.getWidth() : a.getResources().getDisplayMetrics().widthPixels;
        return Math.max(1, Math.min(viewport - ui.dp(24), ui.dp(380)));
    }

    /** Center horizontally; keep the popup bottom above the same CAD button as before. */
    void toolDropdown(LinearLayout anchorBtn, View content) {
        int ww = primaryMenuWidth();
        ToolPanel panel = new ToolPanel();
        ScrollView scroll = new ScrollView(a);
        scroll.setBackground(ui.round(ui.card, 16));
        scroll.setClipToOutline(true);
        scroll.addView(content, new ScrollView.LayoutParams(-1,-2));
        panel.addView(scroll, new LinearLayout.LayoutParams(-1,-2));
        int[] pos = new int[2], anchor = new int[2];
        rootF.getLocationInWindow(pos);
        anchorBtn.getLocationInWindow(anchor);
        int left = pos[0] + (rootF.getWidth() - ww) / 2;
        int bottom = anchor[1] - ui.dp(3);
        int maxHeight = Math.max(ui.dp(48), bottom - pos[1] - a.mapHeaderBottom() - ui.dp(8));
        panel.measure(View.MeasureSpec.makeMeasureSpec(ww, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST));
        int top = Math.max(ui.dp(4), bottom - panel.getMeasuredHeight());
        panel.anchorX = anchor[0] + anchorBtn.getWidth() / 2f - left;
        android.graphics.Rect cover=new android.graphics.Rect(left,top,left+ww,top+panel.getMeasuredHeight());
        if (card != null) setCardVisibility(View.GONE);  // hide the card, retain its selected entities
        if (cardX != null) cardX.setVisibility(View.GONE);
        a.updateSelCard(); updateZoomMargin();
        PopupWindow popup = new PopupWindow(panel, ww, panel.getMeasuredHeight(), true);
        toolPopup = popup;
        menuBounds.set(cover);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setElevation(ui.dp(8)); popup.setOutsideTouchable(true);
        popup.setOnDismissListener(() -> {
            if (toolPopup != popup) return;
            toolPopup = null; menuBounds.setEmpty(); drawRow = null; editRow = null; measRow = null;
            refreshBar(); refreshCard(); a.updateSelCard();
        });
        popup.showAtLocation(rootF, Gravity.TOP | Gravity.LEFT, left, top);
        rootF.invalidate();
    }

    /** Draw tools dropdown anchored at the Draw button (approved mockup Dec 9, grid Dec 9): line, area, text, circle, arc, cloud, rectangle, leader, block. */
    void drawSheet() {
        if(ownsMapTaps()) return;
        if (drawRow != null) { hideDrawRow(); return; }
        if (mode != SELECT) setMode(SELECT);
        else hideDrawRow();
        String[][] r1 = {{"pin", ui.t("Point", "نقطة")}, {"line", ui.t("Line", "خط")}, {"poly", ui.t("Area", "مساحة")}, {"text", ui.t("Text", "نص")}, {"circle", ui.t("Circle", "دائرة")}};   // Point moved here from the bar, first cell (approved Dec 9)
        List<String[]> r2 = new ArrayList<>(java.util.Arrays.asList(new String[][]{{"arc", ui.t("Arc", "منحنى")}, {"arcr", ui.t("Arc 2P+R", "قوس بنقطتين ونصف قطر")}, {"cloud", ui.t("Cloud", "سحابة")}, {"rect", ui.t("Rectangle", "مستطيل")}, {"leader", ui.t("Leader", "خط إشارة")}}));
        if (!store.blocks.isEmpty()) r2.add(new String[]{"block", ui.t("Block", "بلوك")});   // place an imported block (approved Dec 9)
        List<String[]> all = new ArrayList<>(java.util.Arrays.asList(r1)); all.addAll(r2);
        LinearLayout grid = toolGrid(all.toArray(new String[0][]), this::drawOp);
        drawRow = grid; toolDropdown(drawBtn, grid); refreshBar();
    }
    private void drawOp(String op) {
        hideDrawRow();
        if (op.equals("pin")) setMode(POINT);
        else if (op.equals("line")) setMode(LINE);
        else if (op.equals("poly")) setMode(AREA);
        else if (op.equals("text")) addText();
        else if (op.equals("circle")) setMode(CIRCLE);
        else if (op.equals("arc")) setMode(ARC);
        else if (op.equals("arcr")) { setMode(ARC); arcRadius = true; refreshCard(); map.invalidate(); }
        else if (op.equals("rect")) setMode(RECT);
        else if (op.equals("leader")) setMode(LEADER);
        else if (op.equals("block")) placeBlockDialog();
        else setMode(CLOUD);
    }
    interface ToolPick { void on(String op); }
    /** One visible grid for a tool panel (approved Dec 10): up to 5 columns with visible 1dp hairline dividers,
        no blank padding cells (Basem: شيل الزيادات), captions shrink to fit instead of clipping, tight padding. */
    /** The same icon cells the selection card uses: four per row, icon over its name, no dividers, generous touch height.
     *  The Edit panel reads as one card of tools, not as a cramped table (Basem, Dec 31). */
    LinearLayout toolCard(String[][] it, ToolPick cb) {
        LinearLayout grid = ui.vbox(); grid.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
        int cols = 4;
        int rows = (it.length + cols - 1) / cols;
        for (int r = 0; r < rows; r++) {
            LinearLayout row = ui.hbox();
            row.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
            int n = Math.min(cols, it.length - r * cols);
            for (int c = 0; c < n; c++) {
                int i = r * cols + c;
                String op = it[i][0]; boolean red = op.equals("trash");
                LinearLayout cell = iconCell(op, null, it[i][1], red ? 0xFFD64545 : ui.primary, true, v -> cb.on(op), 24);
                row.addView(cell, new LinearLayout.LayoutParams(0, -2, 1f));
            }
            for (int c = n; c < cols; c++) row.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));   // keep the columns aligned
            grid.addView(row);
        }
        return grid;
    }

    LinearLayout toolGrid(String[][] it, ToolPick cb) {
        final int maxCols = 5;
        int div = ui.dark ? 0x59FFFFFF : ui.line;   // hairline that stays visible over satellite through the translucent panel (device feedback Dec 10: الشبكه مش ظاهره)
        int available=primaryMenuWidth(), gap=ui.dp(1), horizontalPadding=ui.dp(8);
        Paint measure = new Paint();
        measure.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 11, a.getResources().getDisplayMetrics()));
        int widestWord=0;
        for(String[] item:it) for(String word:item[1].split("\\s+"))
            widestWord=Math.max(widestWord,(int)Math.ceil(measure.measureText(word)));
        int minCell=Math.max(ui.dp(54),widestWord+ui.dp(6));
        int cols=Math.min(Math.min(maxCols,it.length),Math.max(1,(available-horizontalPadding+gap)/(minCell+gap)));
        int cellW=Math.max(1,(available-horizontalPadding-(cols-1)*gap)/cols);
        LinearLayout grid = ui.vbox();
        int rows = (it.length + cols - 1) / cols;
        for (int r = 0; r < rows; r++) {
            if (r > 0) { View hd = new View(a); hd.setBackgroundColor(div); grid.addView(hd, new LinearLayout.LayoutParams(available, ui.dp(1))); }   // explicit width: MATCH_PARENT dividers stretched the panel edge-to-edge (root cause, Dec 10)
            LinearLayout row = ui.hbox(); row.setGravity(Gravity.CENTER); row.setPadding(ui.dp(4), ui.dp(3), ui.dp(4), ui.dp(3));
            row.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
            int n = Math.min(cols, it.length - r * cols);
            for (int c = 0; c < n; c++) {   // no blank padding cells: the panel hugs its real tools (Basem, Dec 10: شيل الزيادات)
                if (c > 0) { View vd = new View(a); vd.setBackgroundColor(div); row.addView(vd, new LinearLayout.LayoutParams(ui.dp(1), ui.dp(48))); }
                int i = r * cols + c;
                final String op = it[i][0]; boolean red = op.equals("trash"); int col = red ? 0xFFD64545 : ui.primary;
                LinearLayout cell = ui.vbox(); cell.setGravity(Gravity.CENTER); cell.setPadding(ui.dp(2), ui.dp(5), ui.dp(2), ui.dp(5)); cell.setContentDescription(it[i][1]);
                cell.addView(a.icon(op, 28, col), new LinearLayout.LayoutParams(ui.dp(28), ui.dp(28)));
                TextView tv = capLabel(it[i][1], red ? col : ui.text); tv.setPadding(0,ui.dp(2),0,0); cell.addView(tv, new LinearLayout.LayoutParams(-1, -2));
                cell.setOnClickListener(v -> cb.on(op));
                row.addView(cell, new LinearLayout.LayoutParams(cellW, -2));
            }
            grid.addView(row);
            uniformCaptions(row);
        }
        return grid;
    }

    boolean hasDrawRow() { return drawRow != null; }
    boolean hasFloatRow() { return drawRow != null || editRow != null || measRow != null; }
    /** Simple mode (Basem, Dec 27): no Select or Edit tools, and the shape card stops after its six upper icons. */
    boolean simple() { return store.prefs.getBoolean("simpleMode", false); }

    private LinearLayout rowShell() {
        LinearLayout row = ui.hbox(); row.setGravity(Gravity.CENTER); row.setPadding(ui.dp(3), ui.dp(6), ui.dp(3), ui.dp(6));
        row.setBackground(ui.round(ui.card, 24)); row.setElevation(ui.dp(8));
        row.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        return row;
    }
    private LinearLayout rowChip(String icon, String label, View.OnClickListener cb) {
        LinearLayout c = ui.vbox(); c.setGravity(Gravity.CENTER); c.setPadding(ui.dp(2), ui.dp(6), ui.dp(2), ui.dp(6)); c.setContentDescription(label);
        c.addView(a.icon(icon, 26, ui.primaryInk), new LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)));
        TextView tv = capLabel(label, ui.text); c.addView(tv, new LinearLayout.LayoutParams(-1, -2));   // row-wide size, wraps instead of clipping (راجع Dec 9)
        c.setOnClickListener(cb); return c;
    }
    private void placeRow(LinearLayout row, LinearLayout anchorBtn) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT); lp.bottomMargin = ui.dp(78); lp.leftMargin = ui.dp(4);
        rootF.addView(row, lp);
        row.post(() -> {   // centre the row over its button, kept inside the screen
            if (row.getParent() == null || anchorBtn == null) return;
            int[] bl = new int[2], rl = new int[2]; anchorBtn.getLocationInWindow(bl); rootF.getLocationInWindow(rl);
            float cx = bl[0] - rl[0] + anchorBtn.getWidth() / 2f; int w = row.getWidth(), W = rootF.getWidth();
            int left = (int) (cx - w / 2f); if (W > 0) left = Math.min(left, W - w - ui.dp(4)); left = Math.max(left, ui.dp(4));
            FrameLayout.LayoutParams q = (FrameLayout.LayoutParams) row.getLayoutParams(); q.leftMargin = left; row.setLayoutParams(q);
        });
    }

    /** Unified Edit dropdown (approved mockup Dec 9): every edit op as a compact icon grid, 5 per row like the other menus. Offset/Copy/Array/Move/Rotate/Scale act on the selected shape, same as the shape card's Edit sheet. */
    void editRowToggle() {
        if(ownsMapTaps()) return;
        if (editRow != null) { hideDrawRow(); return; }
        if (mode != SELECT) setMode(SELECT);   // a tool panel never stacks over another tool's card (device feedback Dec 9)
        hideDrawRow();
        String[][] it = {{"join", ui.t("Join", "دمج")}, {"explode", ui.t("Explode", "فك")}, {"chamf", ui.t("Chamfer", "شطبة")}, {"fillet", ui.t("Fillet", "تقويس")}, {"trim", ui.t("Trim", "قص")},
                {"extend", ui.t("Extend", "تمديد")}, {"break", ui.t("Break", "كسر")}, {"offset", ui.t("Offset", "إزاحة")}, {"copy", ui.t("Copy", "نسخ")}, {"array", ui.t("Array", "مصفوفة")},
                {"move", ui.t("Move", "تحريك")}, {"rot", ui.t("Rotate", "تدوير")}, {"scale", ui.t("Scale", "تكبير")}, {"trash", ui.t("Delete", "حذف")}};
        LinearLayout grid = toolCard(it, op -> { hideDrawRow(); editOp(op); });   // icon cells like the selection card (Basem, Dec 31)
        editRow = grid; toolDropdown(editBtn, grid); refreshBar();
    }

    /** Measure row (approved mockup, Dec 9): length, area, angle, curve - one measuring mode, never edits the drawing. */
    void measureRowToggle() {
        if(ownsMapTaps()) return;
        if (measRow != null) { hideDrawRow(); return; }
        if (mode == MEASURE) { setMode(SELECT); return; }   // tapping Measure while measuring exits: the card already carries the kind tabs, never a second selector (device feedback Dec 9)
        if (mode != SELECT) setMode(SELECT);   // a tool panel never stacks over another tool's card
        hideDrawRow();
        String[][] it = {{"ruler", ui.t("Length", "طول")}, {"poly", ui.t("Area", "مساحة")}, {"angle", ui.t("Angle", "زاوية")}, {CURVE_ICON, ui.t("Curve", "منحنى")}, {"search", ui.t("Find", "بحث")}};
        LinearLayout row = toolGrid(it, op -> { hideDrawRow(); if (op.equals("ruler")) setMeasureKind(0); else if (op.equals("poly")) setMeasureKind(1); else if (op.equals("angle")) setMeasureKind(2); else if (op.equals(CURVE_ICON)) setMeasureKind(3); else findDialog(); });
        measRow = row; toolDropdown(measBtn, row); refreshBar();
    }

    // ------------------------------------------------------------ block placement (approved Dec 9)
    /** Pick an imported block definition, then place it at the map centre (crosshair). One undo removes it. */
    void placeBlockDialog() {
        if (store.blocks.isEmpty()) { Toast.makeText(a, ui.t("No blocks in this drawing yet", "لا توجد بلوكات في هذا الرسم بعد"), Toast.LENGTH_SHORT).show(); return; }
        String[] names = new String[store.blocks.size()];
        for (int i = 0; i < names.length; i++) names[i] = store.blocks.get(i).name;
        ui.dlg(a).setTitle(ui.t("Place block", "إدراج بلوك")).setItems(names, (d2, w2) -> placeBlock(names[w2])).show();
    }

    /** Place block `name` at the current map centre, scale 1, rotation 0 (approved Dec 9). */
    void placeBlock(String name) {
        Store.SBlk bk = store.blockDef(name); if (bk == null || bk.members.isEmpty()) return;
        IGeoPoint gc = map.getMapCenter();
        Crs c = Crs.fromKey(store.crsKey());
        double[] en = c.fromLatLon(gc.getLatitude(), gc.getLongitude());
        store.pushUndo();
        Store.SIns ins = new Store.SIns(); ins.name = name; ins.crs = store.crsKey(); ins.e = en[0]; ins.n = en[1];
        store.inserts.add(ins); store.edited(); changed(); map.invalidate();
    }

    // ------------------------------------------------------------ elevation profile (approved Dec 9)
    static final double PROFILE_CORRIDOR = 5.0;   // metres either side of the path (judgment call, flagged in the report)

    /** (chainage, Z) pairs along the shape: surveyed points with Z inside the corridor, projected onto the path,
        plus the shape's own vertex Z values. Sorted by chainage. Empty when no Z data exists near the path. */
    final List<String> profZg = new ArrayList<>();   /* geoid labels referenced by profile entries' 4th slot (Dec 11) */
    List<double[]> elevProfile(Store.SLine l) {
        profZg.clear();
        List<double[]> path = l.isArc() && l.pts.size() >= 3 ? tessellated(l) : l.isCloud() ? cloudPath(l) : lls(l);
        if (path.size() < 2) return new ArrayList<>();
        double[] base = path.get(0);
        int n = path.size(), segs = l.closed || l.isCloud() ? n : n - 1;
        double[] cum = new double[n + 1];
        for (int k = 0; k < segs; k++) cum[k + 1] = cum[k] + Geo.segment(path, k);
        List<double[]> out = new ArrayList<>();
        for (Store.SPoint p : store.points) {
            if (!p.hasZ) continue;
            double[] q = p.latLon(); double[] m = Geo.local(base, q);
            double bestD = Double.MAX_VALUE, bestCh = 0;
            for (int k = 0; k < segs; k++) {
                double[] a = Geo.local(base, path.get(k)), b = Geo.local(base, path.get((k + 1) % n));
                double dx = b[0] - a[0], dy = b[1] - a[1], len2 = dx * dx + dy * dy;
                double f = len2 > 0 ? Math.max(0, Math.min(1, ((m[0] - a[0]) * dx + (m[1] - a[1]) * dy) / len2)) : 0;
                double d = Math.hypot(m[0] - (a[0] + f * dx), m[1] - (a[1] + f * dy));
                if (d < bestD) { bestD = d; bestCh = cum[k] + f * Math.sqrt(len2); }
            }
            if (bestD <= PROFILE_CORRIDOR) {
                int ord = 0;
                if (!p.zg.isEmpty()) { ord = profZg.indexOf(p.zg) + 1; if (ord == 0) { profZg.add(p.zg); ord = profZg.size(); } }
                out.add(new double[]{bestCh, p.z, zsrcCode(p.zs), ord});
            }
        }
        for (int k = 0; k < l.pts.size() && k < n; k++) {
            double[] d = l.pts.get(k);
            if (d.length > 2) out.add(new double[]{cum[k], d[2], 3, 0});
        }
        out.sort((x, y) -> Double.compare(x[0], y[0]));
        return out;
    }

    /** Z source ordinal for profile entries (approved Dec 11: source line on the profile). */
    static int zsrcCode(String zs) { return "file".equals(zs) ? 1 : "manual".equals(zs) ? 2 : "vertices".equals(zs) ? 3 : "converted".equals(zs) ? 4 : 0; }
    private String zsrcLabel(int c) {
        return c == 1 ? ui.t("imported file (Z as in file)", "من الملف (المنسوب كما فيه)") : c == 2 ? ui.t("manual entry", "إدخال يدوي") : c == 3 ? ui.t("line vertices", "رؤوس الخط") : c == 4 ? ui.t("converted coordinates", "تحويل إحداثيات") : ui.t("not recorded (existing points)", "غير مسجّل (نقاط موجودة)");
    }
    /** Geoid line (parent Dec 11): separate from Source, shown only when every entry carries the same recorded geoid label. */
    String zgSummary(List<double[]> pr) {
        if (pr.isEmpty()) return "";
        int ord = -1;
        for (double[] d : pr) {
            int o = d.length > 3 ? (int) d[3] : 0;
            if (o == 0) return "";
            if (ord < 0) ord = o; else if (ord != o) return "";
        }
        return profZg.get(ord - 1);
    }

    /** Source line text for a profile: exact when uniform, honest mix otherwise. */
    String zsrcSummary(List<double[]> pr) {
        int seen = 0; for (double[] d : pr) if (d.length > 2) seen |= 1 << (int) d[2];
        if (seen == 0) return "";
        if ((seen & (seen - 1)) == 0) return zsrcLabel(Integer.numberOfTrailingZeros(seen));
        StringBuilder m = new StringBuilder();
        for (int c = 1; c <= 4; c++) if ((seen & (1 << c)) != 0) { if (m.length() > 0) m.append(", "); m.append(zsrcLabel(c)); }
        if ((seen & 1) != 0) m.append(m.length() > 0 ? ", " : "").append(zsrcLabel(0));
        return ui.t("mixed: ", "مختلط: ") + m;
    }

    /** Elevation grid step: nice 1-2-5 steps, denser when the range is small (Basem, Dec 11: لو الفرق قليل زود الخطوط). */
    static double gridStep(double range) {
        double[] steps = {0.1, 0.2, 0.5, 1, 2, 5, 10, 20, 50, 100, 200, 500, 1000};
        for (double st : steps) if (range / st <= 6) return st;
        return 2000;
    }
    static String gridLbl(double v, double step) {
        if (step >= 1 || v == Math.rint(v)) return String.format(java.util.Locale.US, "%.0f", v);
        return String.format(java.util.Locale.US, "%.1f", v);
    }

    /** Elevation profile sheet (approved Dec 9): a simple distance/height chart with min/max. */
    void elevSheet(Store.SLine l) {
        List<double[]> pr = elevProfile(l);
        LinearLayout b = ui.vbox();
        if (pr.size() < 2) {
            /* Empty state (approved Dec 11): neutral wording, opt-in terrain estimate; coordinates leave the device only on tap. */
            b.addView(ui.label(ui.t("No elevations on or near this path yet.", "لا توجد مناسيب لهذا المسار بعد."), 14, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 8));
            Button est = ui.button(ui.t("Use map terrain estimate", "استخدم تقدير تضاريس الخريطة"), true);
            est.setOnClickListener(v -> terrainFlow(l));
            b.addView(est, ui.lp(-1, -2, 0, 0, 0, 6));
            b.addView(ui.label(ui.t("Downloads map-terrain tiles for the area (kept on the device). Only the coarse 1°×1° tile is requested - this path never leaves the device.", "ينزّل بلاطات تضاريس للمنطقة (تُحفظ على الجهاز). لا يُرسل سوى بلاطة المنطقة العامة ١°×١° - هذا المسار لا يغادر الجهاز أبدًا."), 12, ui.sub, false));
            a.sheet(ui.t("Elevation profile", "مقطع الارتفاع"), null, b, null, null); return;
        }
        double mn = Double.MAX_VALUE, mx = -Double.MAX_VALUE, end = 0;
        for (double[] d : pr) { mn = Math.min(mn, d[1]); mx = Math.max(mx, d[1]); end = Math.max(end, d[0]); }
        final double fmn = mn, fmx = mx, fend = end;
        b.addView(ui.label(ui.t("Lowest ", "أدنى ") + Geo.fmt(mn) + ui.t(" m  ·  Highest ", " م  ·  أعلى ") + Geo.fmt(mx) + ui.t(" m  ·  Path ", " م  ·  المسار ") + a.fmtDist(end), 13, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 6));
        String src = zsrcSummary(pr); if (!src.isEmpty()) b.addView(ui.label(ui.t("Source: ", "المصدر: ") + src, 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 4));
        String zg = zgSummary(pr); if (!zg.isEmpty()) b.addView(ui.label(ui.t("Heights: geoid ", "الارتفاعات: جيود ") + zg, 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 4));
        View chart = new View(a) {
            @Override protected void onDraw(Canvas c) {
                super.onDraw(c);
                /* Axes + grid (approved Dec 11): Y elevation axis with adaptive nice steps (denser when the range is small), X every 50 m, faint grid behind the curve. */
                float w = getWidth(), h = getHeight();
                float left = ui.dp(34), right = w - ui.dp(8), top = ui.dp(8), base = h - ui.dp(20);
                double range = Math.max(0.5, fmx - fmn);
                float span = base - top - ui.dp(6);
                Paint ax = new Paint(Paint.ANTI_ALIAS_FLAG); ax.setColor(ui.sub); ax.setStrokeWidth(2);   /* ui.line is near-invisible on the card; ui.sub matches the approved mock contrast */
                Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG); grid.setColor(ui.sub); grid.setAlpha(90); grid.setStrokeWidth(2);
                Paint tx = new Paint(Paint.ANTI_ALIAS_FLAG); tx.setColor(ui.sub); tx.setTextSize(ui.dp(10));
                double step = gridStep(range);
                tx.setTextAlign(Paint.Align.RIGHT);
                for (double v = Math.ceil(fmn / step) * step; v <= fmx + 1e-9; v += step) {
                    float y = base - (float) ((v - fmn) / range) * span;
                    c.drawLine(left, y, right, y, grid);
                    c.drawLine(left, y, left + ui.dp(5), y, ax);
                    c.drawText(gridLbl(v, step), left - ui.dp(5), y + ui.dp(3.5f), tx);
                }
                int lines = (int) Math.floor(fend / 50.0);
                int skip = Math.max(1, (int) Math.ceil((lines + 1) / 8.0));   // labels thin out on long paths; the 50 m lines stay
                boolean showEnd = fend - lines * 50.0 > 5;
                tx.setTextAlign(Paint.Align.CENTER);
                for (int i = 0; i <= lines; i++) {
                    float x = left + (float) (i * 50.0 / Math.max(0.01, fend)) * (right - left);
                    c.drawLine(x, top, x, base, grid);
                    c.drawLine(x, base, x, base + ui.dp(4), ax);
                    if (i % skip == 0 && !(showEnd && fend - i * 50.0 < 40)) c.drawText(String.format(java.util.Locale.US, "%.0f", i * 50.0), x, base + ui.dp(15), tx);   // keep clear of the end label
                }
                if (showEnd) {
                    tx.setTextAlign(Paint.Align.RIGHT);
                    c.drawLine(right, base, right, base + ui.dp(4), ax);
                    c.drawText(String.format(java.util.Locale.US, "%.1f", fend), right, base + ui.dp(15), tx);
                }
                c.drawLine(left, top, left, base, ax);
                c.drawLine(left, base, right, base, ax);
                Paint pl = new Paint(Paint.ANTI_ALIAS_FLAG); pl.setStyle(Paint.Style.STROKE); pl.setStrokeWidth(4); pl.setColor(ui.primaryInk);
                Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG); dot.setStyle(Paint.Style.FILL); dot.setColor(ui.primaryInk);
                float lx = 0, ly = 0; boolean first = true;
                for (double[] d : pr) {
                    float x = left + (float) (d[0] / Math.max(0.01, fend)) * (right - left);
                    float y = base - (float) ((d[1] - fmn) / range) * span;
                    if (!first) c.drawLine(lx, ly, x, y, pl);
                    c.drawCircle(x, y, 5, dot);
                    lx = x; ly = y; first = false;
                }
            }
        };
        b.addView(chart, new LinearLayout.LayoutParams(-1, ui.dp(180)));
        a.sheet(ui.t("Elevation profile", "مقطع الارتفاع"), pr.size() + ui.t(" Z points", " نقطة منسوب"), b, null, null);
    }

    /** Terrain estimate (approved Dec 11): user-triggered from the empty state; samples the path locally from SRTM tiles. Only coarse tile ids can leave the device, after Download. */
    void terrainFlow(Store.SLine l) {
        List<double[]> path = l.isArc() && l.pts.size() >= 3 ? tessellated(l) : l.isCloud() ? cloudPath(l) : lls(l);
        if (path.size() < 2) return;
        List<Double> cum = new ArrayList<>(); cum.add(0.0);
        for (int k = 0; k < path.size() - 1; k++) cum.add(cum.get(k) + Geo.segment(path, k));
        double total = cum.get(cum.size() - 1); if (total < 1) return;
        int n = Math.max(2, Math.min(100, (int) Math.ceil(total / 25.0) + 1));
        final List<double[]> smp = new ArrayList<>();   // {chainage, lat, lon} - path entries are already lat/lon (llsCached), no CRS conversion here
        for (int i = 0; i < n; i++) {
            double ch = total * i / (n - 1);
            int k = 0; while (k < cum.size() - 2 && cum.get(k + 1) < ch) k++;
            double seg = cum.get(k + 1) - cum.get(k), f = seg > 0 ? (ch - cum.get(k)) / seg : 0;
            double[] p1 = path.get(k), p2 = path.get(Math.min(k + 1, path.size() - 1));
            smp.add(new double[]{ch, p1[0] + f * (p2[0] - p1[0]), p1[1] + f * (p2[1] - p1[1])});
        }
        /* On-device SRTM (route approved Dec 11): download the 1-degree tiles this path touches,
           cache them, sample locally. Only the coarse tile id ever reaches the host. */
        if (Srtm.tilesNeeded(smp) > Srtm.MAX_TILES_PER_ESTIMATE) {   // distinct from network failure (Dec 11)
            Toast.makeText(a, ui.t("Path too long for a terrain estimate", "هذا المسار أطول من حد تقدير التضاريس"), Toast.LENGTH_LONG).show(); return;
        }
        int missing = Srtm.uncachedTiles(a.getApplicationContext(), smp);
        if (missing == 0) { a.dismissSheet(); runTerrainEstimate(smp, false); return; }   // fully cached: no prompt, works offline
        a.dismissSheet();
        LinearLayout b = ui.vbox();
        /* Size honesty (Dec 11): the ceiling matches the enforced 40 MB/tile fetch cap; "typically" is the
           measured ~10.5 MB per Saudi tile. No tile request happens before he taps Download. */
        b.addView(ui.label(ui.t("This estimate needs to download ", "يحتاج هذا التقدير تنزيل ") + missing + (missing == 1
                ? ui.t(" terrain tile (typically 10-15 MB, at most 40 MB, kept on the device for offline use).", " بلاطة تضاريس (عادةً ١٠ إلى ١٥ ميجا، بحد أقصى ٤٠ ميجا، تُحفظ على الجهاز للعمل دون اتصال).")
                : ui.t(" terrain tiles (typically 10-15 MB each, at most 40 MB each, kept on the device for offline use).", " بلاطات تضاريس (عادةً ١٠ إلى ١٥ ميجا لكل بلاطة، بحد أقصى ٤٠ ميجا لكل بلاطة، تُحفظ على الجهاز للعمل دون اتصال).")), 13, ui.text, false), ui.lp(-1, -2, 0, 0, 0, 8));
        Button dl = ui.button(ui.t("Download", "تنزيل"), true), cancel = ui.button(ui.t("Cancel", "إلغاء"), false);
        dl.setOnClickListener(v -> { a.dismissSheet(); runTerrainEstimate(smp, true); });
        cancel.setOnClickListener(v -> a.dismissSheet());
        b.addView(dl, ui.lp(-1, -2, 0, 0, 0, 4)); b.addView(cancel);
        a.sheet(ui.t("Terrain estimate", "تقدير التضاريس"), null, b, null, null);
    }
    private void runTerrainEstimate(final List<double[]> smp, boolean downloading) {
        if (downloading) Toast.makeText(a, ui.t("Downloading terrain tiles...", "ينزّل بلاطات التضاريس..."), Toast.LENGTH_LONG).show();
        new Thread(() -> {
            final List<double[]> got = Srtm.estimate(a.getApplicationContext(), smp, downloading);
            a.runOnUiThread(() -> {
                if (a.isFinishing() || a.isDestroyed()) return;
                if (got == null) Toast.makeText(a, ui.t("Terrain estimate unavailable right now", "تقدير التضاريس غير متاح الآن"), Toast.LENGTH_LONG).show();
                else terrainSheet(got);
            });
        }).start();
    }
    /** Dashed terrain chart (approved Dec 11): same grid, unmistakably an estimate. */
    void terrainSheet(final List<double[]> pr) {
        double mn = Double.MAX_VALUE, mx = -Double.MAX_VALUE, end = 0;
        for (double[] d : pr) { mn = Math.min(mn, d[1]); mx = Math.max(mx, d[1]); end = Math.max(end, d[0]); }
        final double fmn = mn, fmx = mx, fend = end;
        LinearLayout b = ui.vbox();
        b.addView(ui.label(ui.t("Lowest ", "أدنى ") + Geo.fmt(mn) + ui.t(" m  ·  Highest ", " م  ·  أعلى ") + Geo.fmt(mx) + ui.t(" m  ·  Path ", " م  ·  المسار ") + a.fmtDist(end), 13, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 2));
        /* Conservative label (Dec 11): grid size doesn't prove source/datum for Mapzen's delivered tiles;
           no datum asserted in UI. Credits stay on the next line. */
        b.addView(ui.label(ui.t("Source: terrain estimate (Mapzen Terrain Tiles) - not surveyed", "المصدر: تقدير تضاريس (Mapzen Terrain Tiles) - ليست مناسيب رفع"), 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 1));
        b.addView(ui.label(ui.t("Terrain data: SRTM · USGS · Mapzen", "بيانات التضاريس: SRTM · USGS · Mapzen"), 11, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 4));  // required attribution
        View chart = new View(a) {
            @Override protected void onDraw(Canvas c) {
                super.onDraw(c);
                float w = getWidth(), h = getHeight();
                float left = ui.dp(34), right = w - ui.dp(8), top = ui.dp(8), base = h - ui.dp(20);
                double range = Math.max(0.5, fmx - fmn);
                float span = base - top - ui.dp(6);
                Paint ax = new Paint(Paint.ANTI_ALIAS_FLAG); ax.setColor(ui.sub); ax.setStrokeWidth(2);
                Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG); grid.setColor(ui.sub); grid.setAlpha(90); grid.setStrokeWidth(2);
                Paint tx = new Paint(Paint.ANTI_ALIAS_FLAG); tx.setColor(ui.sub); tx.setTextSize(ui.dp(10));
                double step = gridStep(range);
                tx.setTextAlign(Paint.Align.RIGHT);
                for (double v = Math.ceil(fmn / step) * step; v <= fmx + 1e-9; v += step) {
                    float y = base - (float) ((v - fmn) / range) * span;
                    c.drawLine(left, y, right, y, grid);
                    c.drawLine(left, y, left + ui.dp(5), y, ax);
                    c.drawText(gridLbl(v, step), left - ui.dp(5), y + ui.dp(3.5f), tx);
                }
                int lines = (int) Math.floor(fend / 50.0);
                int skip = Math.max(1, (int) Math.ceil((lines + 1) / 8.0));                boolean showEnd = fend - lines * 50.0 > 5;
                tx.setTextAlign(Paint.Align.CENTER);
                for (int i = 0; i <= lines; i++) {
                    float x = left + (float) (i * 50.0 / Math.max(0.01, fend)) * (right - left);
                    c.drawLine(x, top, x, base, grid);
                    c.drawLine(x, base, x, base + ui.dp(4), ax);
                    if (i % skip == 0 && !(showEnd && fend - i * 50.0 < 40)) c.drawText(String.format(java.util.Locale.US, "%.0f", i * 50.0), x, base + ui.dp(15), tx);   // keep clear of the end label
                }
                if (showEnd) {
                    tx.setTextAlign(Paint.Align.RIGHT);
                    c.drawLine(right, base, right, base + ui.dp(4), ax);
                    c.drawText(String.format(java.util.Locale.US, "%.1f", fend), right, base + ui.dp(15), tx);
                }
                c.drawLine(left, top, left, base, ax);
                c.drawLine(left, base, right, base, ax);
                Paint pl = new Paint(Paint.ANTI_ALIAS_FLAG); pl.setStyle(Paint.Style.STROKE); pl.setStrokeWidth(4); pl.setColor(ui.primaryInk);
                pl.setPathEffect(new DashPathEffect(new float[]{ui.dp(8), ui.dp(5)}, 0));   /* dashed = estimate, never confused with surveyed */
                float lx = 0, ly = 0; boolean first = true;
                for (double[] d : pr) {
                    float x = left + (float) (d[0] / Math.max(0.01, fend)) * (right - left);
                    float y = base - (float) ((d[1] - fmn) / range) * span;
                    if (!first) c.drawLine(lx, ly, x, y, pl);
                    lx = x; ly = y; first = false;
                }
            }
        };
        b.addView(chart, new LinearLayout.LayoutParams(-1, ui.dp(180)));
        a.sheet(ui.t("Elevation profile", "مقطع الارتفاع"), ui.t("Terrain estimate", "تقدير التضاريس"), b, null, null);
    }

    /** Find text (approved Dec 9): search labels and point names, tap a match to jump the map to it. */
    void findDialog() {
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        EditText q = a.edit("", false);
        ListView lv = new ListView(a);
        TextView queryLabel = ui.label(ui.t("Search labels and point names", "ابحث في النصوص وأسماء النقاط"), 13, ui.sub, true);
        q.setId(View.generateViewId()); queryLabel.setLabelFor(q.getId());
        box.addView(queryLabel);
        box.addView(q);
        TextView empty = ui.label("", 13, ui.sub, false);
        box.addView(empty, ui.lp(-1, -2, 0, 6, 0, 12));
        box.addView(lv, new LinearLayout.LayoutParams(-1, ui.dp(260)));
        final List<Object[]> matches = new ArrayList<>();   // {label, lat, lon, kind(0=text,1=point), index}
        final ArrayAdapter<String> ad = new ArrayAdapter<String>(a, android.R.layout.simple_list_item_1, new ArrayList<String>()) {
            @Override public View getView(int p, View v, android.view.ViewGroup g) { View r = super.getView(p, v, g); ((TextView) r.findViewById(android.R.id.text1)).setTextColor(ui.text); return r; }
        };
        lv.setAdapter(ad);
        Runnable refill = () -> {
            matches.clear(); ad.clear(); String needle = q.getText().toString().trim().toLowerCase();
            for (int i = 0; i < store.texts.size(); i++) {
                Store.SText t = store.texts.get(i); if (t.text == null) continue;
                if (needle.isEmpty() || t.text.toLowerCase().contains(needle)) { double[] q2 = t.latLon(); matches.add(new Object[]{t.text, q2[0], q2[1], 0, i}); ad.add(t.text); }
            }
            for (int i = 0; i < store.points.size(); i++) {
                Store.SPoint p = store.points.get(i); if (p.name == null) continue;
                if (needle.isEmpty() || p.name.toLowerCase().contains(needle)) { double[] q2 = p.latLon(); matches.add(new Object[]{p.name + "  " + ui.t("(point)", "(نقطة)"), q2[0], q2[1], 1, i}); ad.add(p.name + "  " + ui.t("(point)", "(نقطة)")); }
            }
            ad.notifyDataSetChanged();
            boolean hasMatches = !matches.isEmpty();
            empty.setText(needle.isEmpty() ? ui.t("No labels or named points in this project yet.", "لا توجد نصوص أو نقاط بأسماء في هذا المشروع بعد.") : ui.t("No matches. Try a different search.", "لا توجد نتائج. جرّب كلمات أخرى."));
            empty.setVisibility(hasMatches ? View.GONE : View.VISIBLE);
            lv.setVisibility(hasMatches ? View.VISIBLE : View.GONE);
        };
        refill.run();
        q.addTextChangedListener(new TextWatcher() { public void beforeTextChanged(CharSequence c, int s2, int b, int n) {} public void onTextChanged(CharSequence c, int s2, int b, int n) { refill.run(); } public void afterTextChanged(android.text.Editable e) {} });
        AlertDialog dlg = ui.dlg(a).setTitle(ui.t("Find", "بحث")).setView(box).setNegativeButton(ui.t("Close", "إغلاق"), null).show();
        lv.setOnItemClickListener((av, v, p, id) -> {
            Object[] m = matches.get(p);
            a.map.getController().setCenter(new GeoPoint((double) m[1], (double) m[2]));
            if ((int) m[3] == 0) { selKind = 2; selIdx = (int) m[4]; selSet.clear(); selPts.clear(); selTxts.clear(); selIns.clear(); cardExpand = 0; setMode(SELECT); refreshBar(); refreshCard(); }   // same stale-member fix
            dlg.dismiss();
        });
    }

    void setMeasureKind(int k) {
        mKind = k; curveInfo = null;
        if (mode != MEASURE) setMode(MEASURE);
        else { draft.clear(); measured = false; snapTo = null; snapZ = Double.NaN; moved(); refreshCard(); map.invalidate(); }
    }

    /** Break-at-point (approved Dec 9): tap a polyline where it should split; snap applies; one undo restores. */
    boolean breakOp = false; int breakStage = 0;   // 0 = pick the polyline, 1 = place the cut marker on it (approved flow, Dec 9)
    int breakSeg = -1; double breakT; int breakVAt = -1; double[] breakEN; boolean breakDragOn; TextView breakDistLabel;   // the placed cut marker (approved breakfix25, Dec 10)
    void startBreak() { breakOp = true; breakReset(); cornerReset(); refreshCard(); map.invalidate(); }
    void breakReset() { breakStage = 0; breakSeg = -1; breakT = 0; breakVAt = -1; breakEN = null; breakDragOn = false; breakDistLabel = null; }

    /** Marker position in the line's CRS: the snapped vertex, else the free on-segment point. */
    double[] breakMarkerEN(Store.SLine l) { return breakVAt >= 0 && breakVAt < l.pts.size() ? l.pts.get(breakVAt) : breakEN; }

    /** Distance along the polyline from its first vertex to the marker (metres in the project CRS). */
    double breakDistFromStart(Store.SLine l) {
        int n = l.pts.size(); double sum = 0;
        int upto = breakVAt >= 0 ? breakVAt : Math.max(0, breakSeg);
        for (int j = 0; j < Math.min(upto, n - 1); j++) sum += Math.hypot(l.pts.get(j + 1)[0] - l.pts.get(j)[0], l.pts.get(j + 1)[1] - l.pts.get(j)[1]);
        if (breakVAt < 0 && breakSeg >= 0 && breakSeg < n - 1) { double[] A = l.pts.get(breakSeg), B = l.pts.get(breakSeg + 1); sum += breakT * Math.hypot(B[0] - A[0], B[1] - A[1]); }
        return sum;
    }

    String breakDistText(Store.SLine l) { return ui.t("Cut at ", "اكسر عند ") + a.fmtDist(breakDistFromStart(l)) + ui.t(" from start", " من البداية"); }

    /** Drag the cut marker: it slides along the polyline and snaps to vertices within the snap tolerance (24 px default); live distance in the card. */
    void breakSlideTo(float x, float y, MapView mv) {
        if (selIdx < 0 || selIdx >= store.lines.size()) return;
        Store.SLine l = store.lines.get(selIdx); Projection pr = mv.getProjection(); Point p0 = new Point(), p1 = new Point(), pv = new Point();
        int n = l.pts.size(), segs = l.closed ? n : n - 1;
        int bk = -1; double bt = 0, bd = Double.MAX_VALUE;
        int keepSeg = breakSeg, keepV = breakVAt; double keepT = 0, keepD = -1;   // hysteresis: stay on the current strand / caught vertex while the finger is near - no teleport on folded lines (device video Dec 10)
        for (int k = 0; k < segs; k++) {
            double[] A = ll(l, k), B = ll(l, (k + 1) % n); pr.toPixels(new GeoPoint(A[0], A[1]), p0); pr.toPixels(new GeoPoint(B[0], B[1]), p1);
            double dx = p1.x - p0.x, dy = p1.y - p0.y, len2 = dx * dx + dy * dy; if (len2 < 1e-6) continue;
            double tt = ((x - p0.x) * dx + (y - p0.y) * dy) / len2; tt = Math.max(0, Math.min(1, tt));
            double d = Math.hypot(x - (p0.x + tt * dx), y - (p0.y + tt * dy));
            if (d < bd) { bd = d; bk = k; bt = tt; }
            if (k == keepSeg) { keepT = tt; keepD = d; }
        }
        if (bk < 0) return;
        if (keepD >= 0 && bk != keepSeg && keepD <= bd * 1.5) { bk = keepSeg; bt = keepT; }   // switch only when clearly closer: a fixed margin would glue the marker on strands closer than the snap radius
        breakSeg = bk; breakT = bt; breakVAt = -1; breakEN = null;
        int snapV = -1;
        if (keepV >= 0 && keepV < n) {   // keep the caught vertex while the finger stays inside its radius
            double[] q0 = ll(l, keepV); pr.toPixels(new GeoPoint(q0[0], q0[1]), pv);
            if (Math.hypot(x - pv.x, y - pv.y) <= snapTolPx) snapV = keepV;
        }
        if (snapV < 0) { double svd = snapTolPx;
            for (int j = 0; j < n; j++) { double[] q = ll(l, j); pr.toPixels(new GeoPoint(q[0], q[1]), pv); double d = Math.hypot(x - pv.x, y - pv.y); if (d < svd) { svd = d; snapV = j; } } }
        if (snapV >= 0) breakVAt = snapV;
        else {
            double[] A = ll(l, bk), B = ll(l, (bk + 1) % n); pr.toPixels(new GeoPoint(A[0], A[1]), p0); pr.toPixels(new GeoPoint(B[0], B[1]), p1);
            GeoPoint g = (GeoPoint) pr.fromPixels((int) Math.round(p0.x + bt * (p1.x - p0.x)), (int) Math.round(p0.y + bt * (p1.y - p0.y)));
            breakEN = Crs.fromKey(l.crs).fromLatLon(g.getLatitude(), g.getLongitude());
        }
        if (breakDistLabel != null) breakDistLabel.setText(breakDistText(l));
    }

    boolean breakDrag(MotionEvent e, MapView mv) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                if (selIdx < 0 || selIdx >= store.lines.size()) return false;
                Store.SLine l = store.lines.get(selIdx); double[] mp = breakMarkerEN(l); if (mp == null) return false;
                Projection pr = mv.getProjection(); Point t = new Point(); double[] q = Crs.fromKey(l.crs).toLatLon(mp[0], mp[1]); pr.toPixels(new GeoPoint(q[0], q[1]), t);
                if (Math.hypot(x - t.x, y - t.y) > ui.dp(32)) return false;
                breakDragOn = true; dragX = x; dragY = y; dragSnap = false; return true;
            }
            case MotionEvent.ACTION_MOVE:
                if (!breakDragOn) return false;
                dragX = x; dragY = y;
                breakSlideTo(x, y, mv); dragSnap = breakVAt >= 0;
                if (loupe != null) { loupe.setVisibility(loupeOn ? View.VISIBLE : View.GONE); loupe.invalidate(); }
                mv.invalidate(); return true;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                if (!breakDragOn) return false;
                breakDragOn = false; if (loupe != null) loupe.setVisibility(View.GONE); mv.invalidate(); return true;
            default: return breakDragOn;
        }
    }

    /** Cut here: the stored marker position splits the selected polyline. One undo step. */
    void applyBreakCut() {
        if (selIdx < 0 || selIdx >= store.lines.size() || breakSeg < 0) return;
        int bi = selIdx, bk = breakSeg, vAt = breakVAt; double[] en = breakEN;
        Store.SLine l = store.lines.get(bi); int n = l.pts.size();
        if (l.closed) {
            store.pushUndo();
            List<double[]> np = new ArrayList<>();
            if (vAt >= 0) { for (int j = vAt; j < n; j++) np.add(l.pts.get(j).clone()); for (int j = 0; j <= vAt; j++) np.add(l.pts.get(j).clone()); }
            else { np.add(en); for (int j = bk + 1; j < n; j++) np.add(l.pts.get(j).clone()); for (int j = 0; j <= bk; j++) np.add(l.pts.get(j).clone()); np.add(en); }
            l.pts.clear(); l.pts.addAll(np); l.closed = false;
        } else {
            if (vAt == 0 || vAt == n - 1) { Toast.makeText(a, ui.t("Pick an interior point", "اختر نقطة داخلية"), Toast.LENGTH_SHORT).show(); return; }
            store.pushUndo();
            Store.SLine second = cloneLine(l); second.pts.clear();
            if (vAt >= 0) { for (int q = vAt; q < n; q++) second.pts.add(l.pts.get(q).clone()); while (l.pts.size() > vAt + 1) l.pts.remove(l.pts.size() - 1); }
            else { second.pts.add(en); for (int q = bk + 1; q < n; q++) second.pts.add(l.pts.get(q).clone()); while (l.pts.size() > bk + 1) l.pts.remove(l.pts.size() - 1); l.pts.add(en); }
            store.lines.add(bi + 1, second);
        }
        store.edited(); clearSel(); a.deselectPoint(); changed();
    }

    private void editOp(String op) {
        restoreLastShape();   // an Edit tool always acts on the shape he just had, whatever dropped the selection (Basem, Dec 31)
        switch (op) {
            case "join": joinSelected(); break;
            case "explode": explodeSelected(); break;
            case "trash": deleteSelected(); break;
            case "chamf": cornerDialog(false); break;
            case "fillet": cornerDialog(true); break;
            case "trim": startCornerOp(3, 0); break;
            case "extend": startCornerOp(4, 0); break;
            case "break": startBreak(); break;
            case "offset": case "copy": case "move": case "rot": case "scale": case "array": {
                if (noSel()) return;
                Store.SLine l = store.lines.get(selIdx);
                if (op.equals("array")) arrayDialog(l); else editAction(op, l);
                break; }
        }
    }

    /** The selection can be dropped on the way to an Edit tool; the shape he just had stays the target (Basem, Dec 31:
        «Join و Explode خربانين» - the panel only ever answered «Select one shape on the map first»). */
    private void restoreLastShape() {
        if (selTotal()==0 && (selKind != 1 || selIdx < 0 || selIdx >= store.lines.size())
                && lastShapeIdx >= 0 && lastShapeIdx < store.lines.size()) {
            selKind = 1; selIdx = lastShapeIdx; refreshCard(); map.invalidate();
        }
    }

    private boolean noSel() {
        if (selTotal()==0 && selKind == 1 && selIdx >= 0 && selIdx < store.lines.size()) return false;
        restoreLastShape();
        if (selTotal()==0 && selKind == 1 && selIdx >= 0 && selIdx < store.lines.size()) return false;
        // one shape chosen with a box/tap set is a selection too (Basem, Dec 31: Explode refused a selected polyline)
        if (selSet.size() == 1 && selSet.get(0) >= 0 && selSet.get(0) < store.lines.size()) { selIdx = selSet.get(0); selKind = 1; return false; }
        Toast.makeText(a, ui.t("Select one shape on the map first", "حدد شكلًا واحدًا على الخريطة أولًا"), Toast.LENGTH_SHORT).show(); return true;
    }

    private static final class JoinPreview {
        final String project;
        final List<Store.SLine> parts;
        final Weld.Plan plan;
        final Crs crs;
        final int ignored;
        JoinPreview(String project,List<Store.SLine> parts,Weld.Plan plan,Crs crs,int ignored) {
            this.project=project; this.parts=parts; this.plan=plan; this.crs=crs; this.ignored=ignored;
        }
    }
    private JoinPreview joinPreview;
    private static boolean weldable(Store.SLine l) {
        return !l.closed && (l.isPlain() && l.pts.size()>=2 || l.isArc() && l.pts.size()==3);
    }
    private boolean joinVisible(Store.SLine l) {
        return !store.hidden.contains(l.layer==null?"":l.layer);
    }
    private static List<double[]> weldPath(Store.SLine l) { return l.isArc()?Weld.arc(l.pts):l.pts; }
    boolean cancelJoin() {
        if(joinPreview==null) return false;
        joinPreview=null; refreshCard(); map.invalidate(); return true;
    }
    private void joinMessage(String en,String ar) { Toast.makeText(a,ui.t(en,ar),Toast.LENGTH_LONG).show(); }
    /** Endpoint tolerance the join welds with: Settings > Join tolerance, 0.25 m unless he changed it. */
    double joinLimit() { return store.prefs.getFloat("joinTol", (float)Weld.LIMIT); }
    private static double side(double[] a, double[] b, double[] c) { return (b[0]-a[0])*(c[1]-a[1]) - (b[1]-a[1])*(c[0]-a[0]); }
    /** Two segments that properly cross, not merely meet at a shared vertex. */
    private static boolean crosses(double[] a, double[] b, double[] c, double[] d) {
        double d1=side(c,d,a), d2=side(c,d,b), d3=side(a,b,c), d4=side(a,b,d);
        return ((d1>0&&d2<0)||(d1<0&&d2>0)) && ((d3>0&&d4<0)||(d3<0&&d4>0));
    }
    /** The outline crosses itself when closed, so it is not a parcel and gets no area readout and no Join. */
    static boolean selfCrossing(List<double[]> p) {
        int n=p.size(); if (n<4 || n>800) return false;
        for (int i=0;i<n;i++) {
            double[] a=p.get(i), b=p.get((i+1)%n);
            for (int j=i+1;j<n;j++) {
                if (j==i || (j+1)%n==i || j==(i+1)%n) continue;   // edges that share a vertex
                if (crosses(a,b,p.get(j),p.get((j+1)%n))) return true;
            }
        }
        return false;
    }
    /** An open line whose two ends meet within the join tolerance: it is shown as an area as if the small gap were
        closed, without joining it first (Basem, Dec 31: «الخط اللي مقفل على نفسه بفجوة صغيرة المفروض يجيب الاري»). */
    boolean closesItself(Store.SLine l) {
        if (l == null || l.closed || l.isCircle() || l.isArc() || l.isCloud() || l.isLeader() || l.pts.size() < 3) return false;
        List<double[]> p = lls(l);
        // Settings > Closing gap: no limit unless he picks one (Basem, Dec 31). With no limit, any open line that
        // can be a polygon reads as closed; a straight or collinear run has no area and stays a line.
        double limit = store.prefs.getFloat("closeGap", -1f);
        if (limit >= 0) {
            double[] a0 = l.pts.get(0), b0 = l.pts.get(l.pts.size() - 1);
            if (Weld.gap(Crs.fromKey(l.crs), a0, b0) > limit) return false;
        }
        double per = Geo.length(p, false);
        if (Math.abs(Geo.area(p)) <= Math.max(0.01, 1e-6 * per * per)) return false;
        return !selfCrossing(p);   // a ring that crosses itself is no parcel outline: no area, no Join (Basem, Dec 31)
    }
    private String joinLimitText() {
        double v=joinLimit();
        return ui.ar ? (Math.abs(v-Math.rint(v))<1e-9 ? String.format(Locale.US,"%.0f",v) : String.format(Locale.US,"%.2f",v)) + " م"
                     : (Math.abs(v-Math.rint(v))<1e-9 ? String.format(Locale.US,"%.0f",v) : String.format(Locale.US,"%.2f",v)) + " m";
    }
    /** Explicit multi-select joins only its own members. Single select retains nearby-chain discovery, with review. */
    void joinSelected() {
        restoreLastShape();
        List<Integer> selected=new ArrayList<>(new LinkedHashSet<>(effLines()));
        if(selected.isEmpty()) {   // points, texts and blocks in the selection are ignored, not a reason to refuse (Basem, Dec 29)
            joinMessage("Select open lines or arcs to join", "حدد خطوطًا مفتوحة أو أقواسًا للدمج"); return;
        }
        List<Store.SLine> parts=new ArrayList<>(); List<List<double[]>> paths=new ArrayList<>();
        if(selected.get(0)<0 || selected.get(0)>=store.lines.size()) return;
        String key=store.lines.get(selected.get(0)).crs; Crs crs=Crs.fromKey(key);
        for(int i:selected) {
            if(i<0 || i>=store.lines.size()) return;
            Store.SLine l=store.lines.get(i);
            if(!weldable(l) || !joinVisible(l) || !Objects.equals(key,l.crs)) {
                joinMessage("Use visible open lines or arcs in the same coordinate system", "استخدم خطوطًا مفتوحة أو أقواسًا ظاهرة في نظام إحداثيات واحد"); return;
            }
            parts.add(l); paths.add(weldPath(l));
        }
        if(selSet.isEmpty()) {
            // Index candidates once; discover only the endpoint-connected component of the tapped object.
            List<Store.SLine> candidates=new ArrayList<>();
            for(Store.SLine l:store.lines) if(l!=parts.get(0) && weldable(l) && joinVisible(l) && Objects.equals(key,l.crs)) candidates.add(l);
            for(int k=0;k<parts.size() && parts.size()<=Weld.MAX_PARTS;k++) {
                List<double[]> path=paths.get(k); double[] first=path.get(0), last=path.get(path.size()-1);
                for(Iterator<Store.SLine> it=candidates.iterator();it.hasNext();) {
                    Store.SLine l=it.next(); double[] x=l.pts.get(0), y=l.pts.get(l.pts.size()-1);
                    if(Math.min(Math.min(Weld.gap(crs,first,x),Weld.gap(crs,first,y)),Math.min(Weld.gap(crs,last,x),Weld.gap(crs,last,y)))>joinLimit()) continue;
                    parts.add(l); paths.add(weldPath(l)); it.remove();
                    if(parts.size()>Weld.MAX_PARTS) break;
                }
            }
        }
        if(selSet.isEmpty() && paths.size() == 1 && closesItself(parts.get(0))) {
            // one polyline that closes on itself: joining it closes the gap and makes it an area (Basem, Dec 31)
            Store.SLine only = parts.get(0);
            store.pushUndo();
            only.closed = true;
            store.edited();
            clearSel(); selKind = 1; selIdx = store.lines.indexOf(only);
            Toast.makeText(a, ui.t("Closed into an area", "اتقفل وبقى مساحة"), Toast.LENGTH_SHORT).show();
            changed();
            return;
        }
        if(selSet.isEmpty()) {
            Weld.Plan one=Weld.plan(paths,crs,joinLimit(),false);
            if(one==null) { joinMessage("Select one continuous path without branches (gaps up to "+joinLimitText()+")", "حدد مسارًا متصلًا واحدًا بلا تفرعات (الفجوات حتى "+joinLimitText()+")"); return; }
            finishJoinPreview(parts,one,crs,0); return;
        }
        // A selected shape that touches nothing else is dropped and the touching ones are joined (Basem, Dec 29).
        List<List<Store.SLine>> groups=joinClusters(parts,crs,joinLimit());
        if(groups.stream().noneMatch(g -> g.size()>1)) {
            joinMessage("Selected shapes do not touch each other (gaps up to "+joinLimitText()+")", "الأشكال المحددة لا تتلامس مع بعضها (الفجوات حتى "+joinLimitText()+")"); return;
        }
        groups.sort((x,y) -> y.size()-x.size());   // stable: equal groups keep the selection order
        for(List<Store.SLine> g:groups) {
            if(g.size()<2) continue;
            List<List<double[]>> gp=new ArrayList<>();
            for(Store.SLine l:g) gp.add(weldPath(l));
            Weld.Plan p=Weld.plan(gp,crs,joinLimit(),false);
            if(p==null) continue;
            finishJoinPreview(g,p,crs,parts.size()-g.size()); return;
        }
        joinMessage("Select one continuous path without branches (gaps up to "+joinLimitText()+")", "حدد مسارًا متصلًا واحدًا بلا تفرعات (الفجوات حتى "+joinLimitText()+")");
    }
    /** Split a selection into groups whose endpoints touch (within the weld limit); each group welds on its own. */
    private static List<List<Store.SLine>> joinClusters(List<Store.SLine> parts,Crs crs,double limit) {
        int n=parts.size(); int[] up=new int[n];
        for(int i=0;i<n;i++) up[i]=i;
        for(int i=0;i<n;i++) for(int j=i+1;j<n;j++) {
            List<double[]> a=weldPath(parts.get(i)), b=weldPath(parts.get(j));
            double[][] ea={a.get(0),a.get(a.size()-1)}, eb={b.get(0),b.get(b.size()-1)};
            double best=Double.POSITIVE_INFINITY;
            for(double[] p:ea) for(double[] q:eb) best=Math.min(best,Weld.gap(crs,p,q));
            if(best<=limit) { int ri=find(up,i), rj=find(up,j); if(ri!=rj) up[ri]=rj; }
        }
        LinkedHashMap<Integer,List<Store.SLine>> byRoot=new LinkedHashMap<>();
        for(int i=0;i<n;i++) byRoot.computeIfAbsent(find(up,i),k -> new ArrayList<>()).add(parts.get(i));
        return new ArrayList<>(byRoot.values());
    }
    private static int find(int[] up,int i) { while(up[i]!=i) { up[i]=up[up[i]]; i=up[i]; } return i; }
    /** Join across an elevation step: the later part takes the earlier elevation, so the result is one level. */
    void joinIgnoreElevation() {
        JoinPreview p=joinPreview; if(p==null) return;
        List<List<double[]>> paths=new ArrayList<>();
        for(Store.SLine l:p.parts) paths.add(weldPath(l));
        Weld.Plan plan=Weld.plan(paths,p.crs,joinLimit(),true);
        if(plan==null) { joinMessage("These parts cannot be joined into one path", "لا يمكن دمج هذه الأجزاء في مسار واحد"); return; }
        joinPreview=new JoinPreview(p.project,p.parts,plan,p.crs,p.ignored); refreshCard(); map.invalidate();
    }
    private void finishJoinPreview(List<Store.SLine> parts,Weld.Plan plan,Crs crs,int ignored) {
        cornerReset(); breakOp=false; breakReset(); cancelBoxPending(); boxArm=boxActive=false;
        joinPreview=new JoinPreview(store.currentId(),parts,plan,crs,ignored); refreshCard(); map.invalidate();
    }
    void confirmJoin() {
        JoinPreview preview=joinPreview;
        if(preview==null) return;
        if(!Objects.equals(preview.project,store.currentId()) || !store.lines.containsAll(preview.parts)
                || preview.parts.stream().anyMatch(l -> !joinVisible(l))) { cancelJoin(); return; }
        store.pushUndo();
        Store.SLine line=preview.parts.get(0);
        /* Keep the colour the pieces carry as a SETTING, not a snapshot (Basem, Dec 29): a ByLayer piece used to
           resolve to 0, which read as Auto on the closed result and turned the area red by itself. */
        int aci = line.color, rgb = line.colorRgb;
        int seen = Aci.lineColor(line, ui.dark);             // the colour he saw on the part, while it is still open
        if (rgb == 0 && (aci < 0 || aci > 255)) {            // ByLayer (256) or a bogus index: take the layer's colour
            Store.SLayer ld = store.layerDef(line.layer);
            if (ld != null && ld.colorRgb != 0) { rgb = ld.colorRgb; aci = 0; }
            else if (ld != null && ld.color > 0 && ld.color <= 255) { aci = ld.color; }
            else { aci = 0; }                                // no layer colour: keep the colour he saw below
        }
        line.kind=""; line.param=0; line.closed=preview.plan.closed;
        if (rgb != 0) { line.color = 0; line.colorRgb = rgb & 0x00FFFFFF; }
        else if (aci > 0 && aci <= 255) { line.color = aci; line.colorRgb = 0; }
        else {                                                // Auto: keep the colour he saw, never the closed-red of the result
            if (seen == 0 || seen == 0xFF000000) { line.color = 0; line.colorRgb = 0; }
            else { line.color = 0; line.colorRgb = seen & 0x00FFFFFF; }
        }
        line.pts=preview.plan.points;
        for(int i=1;i<preview.parts.size();i++) store.lines.remove(preview.parts.get(i));
        store.edited();
        // The result opens its own card at once, so its settings are in reach without hunting for the shape again (Basem, Dec 29)
        clearSel(); a.deselectPoint(); lastShapeIdx = store.lines.indexOf(line); changed();   // and an Edit tool right after still finds it (Dec 31)
        int at = store.lines.indexOf(line);
        if (at >= 0) { selKind = 1; selIdx = at; selSet.clear(); cardExpand = 0; refreshCard(); }
    }
    private void joinCard() {
        JoinPreview p=joinPreview; setCardVisibility(View.VISIBLE);
        card.addView(t(ui.t("Review join", "مراجعة الدمج"),16,ui.primary,true),ui.lp(-1,-2,0,23,0,6));
        int count=0, steps=0; double max=0;
        for(Weld.Joint j:p.plan.joints) { if(j.gap>Weld.SAME) { count++; max=Math.max(max,j.gap); } if(j.zStep()) steps++; }
        card.addView(t(ui.t("Parts: ","الأجزاء: ")+p.parts.size()+ui.t(" · Result: one shape"," · النتيجة: شكل واحد"),14,ui.text,true));
        if(count>0) card.addView(t(ui.t("Gaps: ", "الفجوات: ")+count+ui.t(" · largest ", " · أكبرها ")+String.format(Locale.US,"%.3f",max)+ui.t(" m", " م"),13,ui.text,false),ui.lp(-1,-2,0,4,0,0));
        if(p.plan.zIgnored) card.addView(t(ui.t("Elevations ignored: one level at "+String.format(Locale.US,"%.3f",p.plan.zLevel)+" m", "تم تجاهل المناسيب: منسوب واحد عند "+String.format(Locale.US,"%.3f",p.plan.zLevel)+" م"),13,ui.text,false),ui.lp(-1,-2,0,4,0,0));
        else if(steps>0) card.addView(t(ui.t("Different elevations kept as recorded", "المناسيب المختلفة تبقى كما هي"),13,ui.text,false),ui.lp(-1,-2,0,4,0,0));
        if(p.ignored>0) card.addView(t(ui.t(p.ignored==1?"Left out: 1 shape not touching the rest":"Left out: "+p.ignored+" shapes not touching the rest", p.ignored==1?"مستبعد: شكل واحد لا يلمس الباقي":"مستبعد: "+p.ignored+" أشكال لا تلمس الباقي"),13,ui.sub,false),ui.lp(-1,-2,0,4,0,0));
        if(p.parts.stream().anyMatch(Store.SLine::isArc)) card.addView(t(ui.t("Arcs become short segments in the joined shape", "تتحول الأقواس إلى مقاطع قصيرة في الشكل المدمج"),12,ui.sub,false),ui.lp(-1,-2,0,4,0,0));
        if(steps>0 && !p.plan.zIgnored) actionRow(card,46,8,btn(ui.t("Ignore elevations", "تجاهل المناسيب"),false,v->joinIgnoreElevation()),btn(ui.t("Join", "دمج"),true,v->confirmJoin()));
        else actionRow(card,46,8,btn(ui.t("Join", "دمج"),true,v->confirmJoin()));
    }

    /** Explode the selected shape into plain 2-point open line segments on the same layer and color. One undo. */
    void explodeSelected() {
        if (noSel()) return;
        Store.SLine sel = store.lines.get(selIdx);
        List<double[]> path; boolean closedPath;
        if (sel.isCircle()) {
            if (sel.pts.isEmpty() || sel.param <= 0) { Toast.makeText(a, ui.t("Nothing to explode", "لا شيء للفك"), Toast.LENGTH_SHORT).show(); return; }
            path = new ArrayList<>(); double[] c0 = sel.pts.get(0);
            for (int i = 0; i < 36; i++) { double an = 2 * Math.PI * i / 36; path.add(new double[]{c0[0] + sel.param * Math.cos(an), c0[1] + sel.param * Math.sin(an)}); }
            closedPath = true;
        } else if (sel.isArc() && sel.pts.size() >= 3) {
            path = Weld.arc(sel.pts); closedPath = false;
        } else if (sel.isCloud()) {
            path = DrawGeo.cloudTessellate(sel.pts, sel.param != 0 ? sel.param : DrawGeo.CLOUD_BULGE); closedPath = true;
        } else if (sel.isPlain()) {
            path = sel.pts; closedPath = sel.closed;
        } else { Toast.makeText(a, ui.t("This shape cannot be exploded", "لا يمكن فك هذا الشكل"), Toast.LENGTH_SHORT).show(); return; }
        int n = path.size();
        if (n >= 2 && Arrays.equals(path.get(0), path.get(n - 1))) { path = new ArrayList<>(path); path.remove(n - 1); n--; }   // drop a duplicated closing point
        int segs = closedPath ? n : n - 1;
        if (segs < 1) { Toast.makeText(a, ui.t("Nothing to explode", "لا شيء للفك"), Toast.LENGTH_SHORT).show(); return; }
        store.pushUndo();
        int made = 0;
        for (int k = 0; k < segs; k++) {
            double[] p1 = path.get(k), p2 = path.get((k + 1) % n);
            // a duplicate vertex would make a zero-length piece, and that piece stops the join back (Basem, Dec 31)
            if (Math.hypot(p1[0] - p2[0], p1[1] - p2[1]) <= 1e-9) continue;
            Store.SLine seg = new Store.SLine(); seg.crs = sel.crs; seg.layer = sel.layer; seg.color = sel.color; seg.colorRgb = sel.colorRgb; seg.ltype=sel.ltype; seg.weight=sel.weight; seg.closed = false;
            seg.pts.add(p1.clone()); seg.pts.add(p2.clone());
            store.lines.add(seg); made++;
        }
        store.lines.remove(sel); clearSel(); store.edited();
        // the pieces stay selected, so the result card opens on them and the next Edit tool still has them (Basem, Dec 31)
        int first = store.lines.size() - made;
        if (first >= 0 && made > 0) {
            lastShapeIdx = first;
            if (made == 1) { selKind = 1; selIdx = first; } else { selSet.clear(); for (int k = 0; k < made; k++) selSet.add(first + k); }
        }
        Toast.makeText(a, ui.t("Exploded into ", "فُكّ إلى ") + made + ui.t(" lines", " خط"), Toast.LENGTH_SHORT).show(); changed();
    }

    void deleteSelected() {
        if (noSel()) return;
        Store.SLine target=store.lines.get(selIdx); String project=store.currentId();
        ui.confirmDelete(ui.t("Delete shape", "حذف الشكل"), ui.t("Delete this shape? You can undo until the project is closed.", "حذف الشكل؟ يمكن التراجع حتى إغلاق المشروع."), () -> {
            if(!Objects.equals(project,store.currentId()) || !store.lines.contains(target)) return;
            store.pushUndo(); store.lines.remove(target); store.edited(); clearSel(); changed();
        });
    }

    /** Chamfer / fillet: ask the one equal value first, then the user taps the corner (approved mockup, Dec 9). */
    void cornerDialog(final boolean fillet) {
        LinearLayout box = new LinearLayout(a); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(ui.dp(18), ui.dp(4), ui.dp(18), ui.dp(8));
        final EditText ev = a.edit(fillet ? ui.t("Radius (m)", "نصف القطر (م)") : ui.t("Distance (m)", "المسافة (م)"), true); ev.setText("1");
        box.addView(ui.label(ui.t("Tap the side you want to keep on each line. Gaps can be joined by extending or trimming the ends.", "المس الجزء الذي تريد الاحتفاظ به من كل خط. يمكن وصل الفجوة بالتمديد أو القص."), 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 6));
        field(box,fieldLabel(fillet ? ui.t("Radius (m)", "نصف القطر (م)") : ui.t("Distance (m)", "المسافة (م)")),ev);
        ui.dlg(a).setTitle(fillet ? ui.t("Fillet two objects", "تقويس بين عنصرين") : ui.t("Chamfer two objects", "شطبة بين عنصرين")).setView(box).setPositiveButton(ui.t("Apply", "تطبيق"), (d, w) -> {
            double v = num(ev.getText().toString());
            if (!(v > 0) || !Double.isFinite(v)) { Toast.makeText(a, ui.t("Type a value more than zero", "اكتب قيمة أكبر من صفر"), Toast.LENGTH_SHORT).show(); return; }
            startCornerOp(fillet ? 2 : 1, v);
        }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }

    /** Begin a two-object edit (fillet/chamfer with a value, trim/extend without): pick first object, pick second, preview, confirm. */
    void startCornerOp(int op, double val) {
        if (mode != SELECT) setMode(SELECT);
        breakOp = false; breakReset(); cornerReset(); cornerOp = op; cornerVal = val; refreshCard(); map.invalidate();
    }

    /** Keep the point on the hit segment, not just the closer endpoint. */
    private static class CornerHit {
        final int segment;
        final double fraction, tolerance;
        CornerHit(int segment, double fraction, double tolerance) {
            this.segment = segment; this.fraction = fraction; this.tolerance = tolerance;
        }
        boolean terminal(int size) { return segment == 0 || segment == size - 2; }
        boolean lastEnd(int size) { return size == 2 ? fraction >= .5 : segment == size - 2; }
    }

    void cornerTap(float x, float y) {
        if (cornerStage >= 2) return; // the confirmed choices stay fixed until Confirm or Cancel
        Projection pr = map.getProjection(); Point p0 = new Point(), p1 = new Point();
        double best = ui.dp(28); int bi = -1; CornerHit hit = null;
        boolean boundaryPick = cornerOp >= 3 && cornerStage == 1;
        for (int i = 0; i < store.lines.size(); i++) {
            Store.SLine l = store.lines.get(i);
            if (store.hidden.contains(l.layer == null ? "" : l.layer) || !l.isPlain() || l.pts.size() < 2) continue;
            if ((!boundaryPick && l.closed) || (cornerStage == 1 && i == cornerFirst)) continue;
            int n = l.pts.size(), segs = l.closed ? n : n - 1;
            for (int k = 0; k < segs; k++) {
                double[] A = ll(l, k), B = ll(l, (k + 1) % n);
                pr.toPixels(new GeoPoint(A[0], A[1]), p0); pr.toPixels(new GeoPoint(B[0], B[1]), p1);
                double dx = p1.x - p0.x, dy = p1.y - p0.y, len2 = dx*dx + dy*dy;
                if (len2 == 0) continue;
                double t = Math.max(0, Math.min(1, ((x-p0.x)*dx + (y-p0.y)*dy)/len2));
                double d = Math.hypot(x - p0.x - t*dx, y - p0.y - t*dy);
                if (d < best) { best = d; bi = i; hit = new CornerHit(k, t, 1 / Math.sqrt(len2)); }
            }
        }
        if (bi < 0) { Toast.makeText(a, ui.t("Tap a plain line on the map", "المس خطًا عاديًا على الخريطة"), Toast.LENGTH_SHORT).show(); return; }
        Store.SLine line = store.lines.get(bi);
        if (!boundaryPick && !hit.terminal(line.pts.size())) {
            Toast.makeText(a, ui.t("Tap the first or last segment of the line", "المس أول مقطع أو آخر مقطع من الخط"), Toast.LENGTH_SHORT).show(); return;
        }
        if (cornerStage == 0) cornerFirstHit = hit; else cornerSecondHit = hit;
        cornerPick(bi, hit.lastEnd(line.pts.size()));
    }

    /** Pick a worked endpoint (programmatic callers), or resolve it against the hit segment in cornerCompute. */
    void cornerPick(int bi, boolean end) {
        if (cornerStage == 0) {
            cornerFirst = bi; cornerFirstEnd = end; cornerStage = 1; refreshCard(); map.invalidate(); return;
        }
        Store.SLine l1 = store.lines.get(cornerFirst), l2 = store.lines.get(bi);
        if (!java.util.Objects.equals(l1.crs, l2.crs)) { Toast.makeText(a, ui.t("The two objects are in different coordinate systems", "العنصران في نظامي إحداثيات مختلفين"), Toast.LENGTH_SHORT).show(); return; }
        cornerSecond = bi; cornerSecondEnd = l2.closed || end;
        String err = cornerCompute();
        if (err != null) { Toast.makeText(a, err, Toast.LENGTH_LONG).show(); cornerSecond = -1; cornerSecondHit = null; cornerPrev = null; cornerCut1 = cornerCut2 = null; return; }
        cornerStage = 2; refreshCard(); map.invalidate();
    }

    private String pickAwayFromCrossing() {
        return ui.t("Tap farther from the intersection to choose the side", "المس بعيدًا عن التقاطع لتحديد الجهة");
    }

    /** Compute the preview + cut points for the current two-object picks; null on success, the error text otherwise. */
    String cornerCompute() {
        Store.SLine l1 = store.lines.get(cornerFirst), l2 = store.lines.get(cornerSecond);
        int n1 = l1.pts.size();
        double[] A1 = l1.pts.get(cornerFirstEnd ? n1 - 2 : 1), B1 = l1.pts.get(cornerFirstEnd ? n1 - 1 : 0);
        if (cornerOp <= 2) {
            int n2 = l2.pts.size();
            // Resolve against the crossing on both hit segments. The tapped ray survives.
            if (cornerFirstHit != null && cornerSecondHit != null) {
                CornerHit h1 = cornerFirstHit, h2 = cornerSecondHit;
                double[] cross = EditGeo.lineX(l1.pts.get(h1.segment), l1.pts.get(h1.segment + 1),
                        l2.pts.get(h2.segment), l2.pts.get(h2.segment + 1));
                if (cross == null) return ui.t("The two lines are parallel", "الخطان متوازيان");
                if (Math.abs(h1.fraction - cross[2]) <= h1.tolerance) {
                    cornerFirst = -1; cornerFirstHit = null; cornerStage = 0; refreshCard(); map.invalidate();
                    return ui.t("Tap the first line farther from the intersection", "المس الخط الأول بعيدًا عن التقاطع");
                }
                if (Math.abs(h2.fraction - cross[3]) <= h2.tolerance) return pickAwayFromCrossing();
                boolean firstEnd = h1.fraction < cross[2], secondEnd = h2.fraction < cross[3];
                if ((n1 > 2 && firstEnd != h1.lastEnd(n1)) || (n2 > 2 && secondEnd != h2.lastEnd(n2)))
                    return ui.t("This side is not a free end of the polyline", "هذه الجهة ليست طرفًا حرًا للبولي لاين");
                cornerFirstEnd = firstEnd; cornerSecondEnd = secondEnd;
                A1 = l1.pts.get(firstEnd ? n1 - 2 : 1); B1 = l1.pts.get(firstEnd ? n1 - 1 : 0);
            }
            double[] A2 = l2.pts.get(cornerSecondEnd ? n2 - 2 : 1), B2 = l2.pts.get(cornerSecondEnd ? n2 - 1 : 0);
            double[] X = EditGeo.lineX(A1, B1, A2, B2);
            if (X == null) return ui.t("The two lines are parallel", "الخطان متوازيان");
            if (X[2] < 0 || X[3] < 0) return ui.t("The lines do not meet on these ends", "الخطان لا يلتقيان عند هذين الطرفين");
            double[] I = {X[0], X[1]};
            List<double[]> pts;
            if (cornerOp == 2) {
                pts = EditGeo.fillet(A1, I, A2, cornerVal, 12);
                if (pts == null || pts.size() < 2) return ui.t("The radius is too large for these lines", "نصف القطر أكبر من هذين الخطين");
            } else {
                double[][] cc = EditGeo.cutPoints(A1, I, A2, cornerVal);
                if (cc == null) return ui.t("The distance is too large for these lines", "المسافة أكبر من هذين الخطين");
                pts = new ArrayList<>(); pts.add(cc[0]); pts.add(cc[1]);
            }
            cornerCut1 = pts.get(0); cornerCut2 = pts.get(pts.size() - 1); cornerPrev = pts;
            return null;
        }
        double[] bestI = null; double bestDist = Double.MAX_VALUE;
        boolean bestEnd = cornerFirstEnd;
        int n2 = l2.pts.size(), s2 = l2.closed ? n2 : n2 - 1;
        for (int k = 0; k < s2; k++) {
            double[] A2 = l2.pts.get(k), B2 = l2.pts.get((k + 1) % n2);
            double[] X = EditGeo.lineX(A1, B1, A2, B2);
            if (X == null || X[3] < 0 || X[3] > 1) continue;                 // the crossing must lie on the boundary segment
            if (cornerOp == 3 && (X[2] < 0 || X[2] > 1)) continue;           // trim: inside the worked end segment
            if (cornerOp == 4 && X[2] <= 1) continue;                        // extend: ahead of the free end
            boolean workedEnd = cornerFirstEnd;
            double d = Math.hypot(X[0] - B1[0], X[1] - B1[1]);
            if (cornerOp == 3 && cornerFirstHit != null) {
                CornerHit h = cornerFirstHit;
                double t = cornerFirstEnd ? X[2] : 1 - X[2];
                if (Math.abs(h.fraction - t) <= h.tolerance) continue;
                workedEnd = h.fraction > t; // Trim removes the ray the user tapped.
                if (n1 > 2 && workedEnd != h.lastEnd(n1)) continue;
                d = Math.abs(h.fraction - t);
            }
            if (d < bestDist) { bestDist = d; bestI = X; bestEnd = workedEnd; }
        }
        if (bestI == null) return cornerOp == 3 ? ui.t("No crossing inside this end", "لا يوجد تقاطع داخل هذا الطرف") : ui.t("The line does not reach the boundary", "الخط لا يصل إلى الحد");
        cornerFirstEnd = bestEnd;
        A1 = l1.pts.get(cornerFirstEnd ? n1 - 2 : 1);
        cornerCut1 = new double[]{bestI[0], bestI[1]}; cornerCut2 = null;
        cornerPrev = new ArrayList<>(); cornerPrev.add(new double[]{A1[0], A1[1]}); cornerPrev.add(new double[]{bestI[0], bestI[1]});
        return null;
    }

    /** Confirm the previewed two-object edit. Cut points keep each line's interpolated Z; the fillet arc interpolates between the two cut Zs; source elevations are never flattened. One undo step. */
    void applyCorner2() {
        if (cornerFirst < 0 || cornerFirst >= store.lines.size() || cornerCut1 == null) { cornerReset(); refreshCard(); return; }
        Store.SLine l1 = store.lines.get(cornerFirst);
        int n1 = l1.pts.size();
        double[] A1 = l1.pts.get(cornerFirstEnd ? n1 - 2 : 1), B1 = l1.pts.get(cornerFirstEnd ? n1 - 1 : 0);
        double[] c1 = EditGeo.at(A1, B1, EditGeo.param(A1, B1, cornerCut1));
        store.pushUndo();
        if (cornerOp <= 2 && cornerSecond >= 0 && cornerSecond < store.lines.size() && cornerCut2 != null) {
            Store.SLine l2 = store.lines.get(cornerSecond); int n2 = l2.pts.size();
            double[] A2 = l2.pts.get(cornerSecondEnd ? n2 - 2 : 1), B2 = l2.pts.get(cornerSecondEnd ? n2 - 1 : 0);
            double[] c2 = EditGeo.at(A2, B2, EditGeo.param(A2, B2, cornerCut2));
            setEnd(l1, cornerFirstEnd, c1); setEnd(l2, cornerSecondEnd, c2);
            Store.SLine nl = new Store.SLine(); nl.crs = l1.crs; nl.layer = l1.layer;
            if (cornerOp == 2) {   // fillet: a native arc through the two cuts (degrades to a polyline in DWG, accepted caveat)
                nl.kind = "A"; double[] mid = cornerPrev.get(cornerPrev.size() / 2);
                nl.pts.add(c1);
                nl.pts.add(c1.length > 2 && c2.length > 2 ? new double[]{mid[0], mid[1], (c1[2] + c2[2]) / 2} : new double[]{mid[0], mid[1]});
                nl.pts.add(c2);
            } else { nl.pts.add(c1); nl.pts.add(c2); }   // chamfer: the connector line, as AutoCAD adds
            store.lines.add(nl);
        } else setEnd(l1, cornerFirstEnd, c1);   // trim / extend: the worked end moves to the crossing
        store.edited(); clearSel(); a.deselectPoint(); changed();
    }

    private static void setEnd(Store.SLine l, boolean end, double[] pt) { l.pts.set(end ? l.pts.size() - 1 : 0, pt); }

    /** Curve measure (approved mockup, Dec 9): tap an existing arc, cloud, circle or shape to measure its curve length. */
    private void measureCurveAt(float x, float y) {
        Projection pr = map.getProjection(); Point p0 = new Point(), p1 = new Point(); double best = ui.dp(28); int bi = -1;
        for (int i = 0; i < store.lines.size(); i++) {
            Store.SLine l = store.lines.get(i); if (store.hidden.contains(l.layer == null ? "" : l.layer)) continue;
            if (l.isCircle() && !l.pts.isEmpty()) {
                double[] q = ll(l, 0); pr.toPixels(new GeoPoint(q[0], q[1]), p0);
                double d = Math.abs(Math.hypot(x - p0.x, y - p0.y) - pr.metersToPixels((float) l.param));
                if (d < best) { best = d; bi = i; }
                continue;
            }
            List<double[]> path = l.isArc() && l.pts.size() >= 3 ? tessellated(l) : l.isCloud() ? cloudPath(l) : lls(l);
            int n = path.size(), segs = l.closed || l.isCloud() ? n : n - 1;
            for (int k = 0; k < segs; k++) {
                double[] A = path.get(k), B = path.get((k + 1) % n); pr.toPixels(new GeoPoint(A[0], A[1]), p0); pr.toPixels(new GeoPoint(B[0], B[1]), p1);
                double d = distPx(x, y, p0.x, p0.y, p1.x, p1.y); if (d < best) { best = d; bi = i; }
            }
        }
        if (bi < 0) { Toast.makeText(a, ui.t("Tap a shape on the map to measure it", "المس شكلًا على الخريطة لقياسه"), Toast.LENGTH_SHORT).show(); return; }
        Store.SLine l = store.lines.get(bi);
        double len;
        if (l.isCircle()) len = 2 * Math.PI * l.param;
        else if (l.isArc() && l.pts.size() >= 3) { double[] A = l.pts.get(0), M = l.pts.get(1), B = l.pts.get(2); len = DrawGeo.arcLength(A[0], A[1], M[0], M[1], B[0], B[1]); }
        else if (l.isCloud()) {   // the bulges are part of the curve length
            Crs cc = Crs.fromKey(l.crs); List<double[]> tll = new ArrayList<>();
            for (double[] en : DrawGeo.cloudTessellate(l.pts, l.param != 0 ? l.param : DrawGeo.CLOUD_BULGE)) tll.add(cc.toLatLon(en[0], en[1]));
            len = Geo.length(tll, true);
        }
        else len = Geo.length(lls(l), l.closed);
        curveInfo = a.fmtDist(len); measured = true; draft.clear(); cross.setVisibility(View.GONE); refreshCard(); map.invalidate();
    }
    /** Arc vertices in lat/lon along the true curve (for picking and measuring). */
    List<double[]> tessellated(Store.SLine l) {
        double[] A = l.pts.get(0), M = l.pts.get(1), B = l.pts.get(2);
        Crs c = Crs.fromKey(l.crs); List<double[]> out = new ArrayList<>();
        for (double[] en : DrawGeo.arcTessellate(A[0], A[1], M[0], M[1], B[0], B[1])) out.add(c.toLatLon(en[0], en[1]));
        return out;
    }
    /** Cloud edge in lat/lon along the bulged arcs (for picking and measuring). */
    List<double[]> cloudPath(Store.SLine l) {
        Crs c = Crs.fromKey(l.crs); List<double[]> out = new ArrayList<>();
        for (double[] en : DrawGeo.cloudTessellate(l.pts, l.param != 0 ? l.param : DrawGeo.CLOUD_BULGE)) out.add(c.toLatLon(en[0], en[1]));
        return out;
    }
    /** Draft point in a local metre frame (projected CRS units, or scaled degrees for a geographic CRS). */
    private double[] toCrsM(double[] ll) {
        Crs c = Crs.fromKey(store.crsKey()); double[] en = c.fromLatLon(ll[0], ll[1]);
        return c.geographic ? new double[]{en[0] * 111320 * Math.cos(Math.toRadians(en[1])), en[1] * 110540} : en;
    }
    void hideDrawRow() {
        if (toolPopup != null) { toolPopup.dismiss(); toolPopup = null; }
        menuBounds.setEmpty();   // the dismiss listener clears the row markers
        drawRow = null; editRow = null; measRow = null;
        refreshBar();
    }

    void finishCircle() {
        Store.SLine l = new Store.SLine(); l.crs = store.crsKey(); l.layer = DRAW; l.closed = true; l.kind = "C";
        Crs c = Crs.fromKey(l.crs); double[] e0 = c.fromLatLon(draft.get(0)[0], draft.get(0)[1]); double[] e1 = c.fromLatLon(draft.get(1)[0], draft.get(1)[1]);
        l.pts.add(e0); l.param = Math.hypot(e1[0] - e0[0], e1[1] - e0[1]);
        if (l.param < 1e-6) { draft.clear(); Toast.makeText(a, ui.t("The radius is zero. Pick a point away from the centre.", "نصف القطر صفر. اختر نقطة بعيدة عن المركز."), Toast.LENGTH_SHORT).show(); changed(); return; }
        View size = card.findViewWithTag("circle-size");
        if (size != null && size.hasFocus()) {
            android.view.inputmethod.InputMethodManager keyboard = a.getSystemService(android.view.inputmethod.InputMethodManager.class);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(size.getWindowToken(), 0);
            size.clearFocus();
        }
        ((ScrollView)card.getParent()).scrollTo(0, 0);
        store.pushUndo();
        store.lines.add(l); store.edited(); draft.clear(); measured = false; mode = SELECT; refreshBar();
        selKind = 1; selIdx = store.lines.size() - 1; cross.setVisibility(View.GONE); a.deselectPoint();
        Toast.makeText(a, ui.t("Saved in the project", "تم الحفظ في المشروع"), Toast.LENGTH_SHORT).show(); changed();
    }

    /** Arc by two endpoints and a radius (Basem, Dec 29): the radius is typed, then the arc is stored as start/mid/end like every other arc. */
    void arcRadiusPrompt() {
        if (draft.size() < 2) return;
        Crs c = Crs.fromKey(store.crsKey());
        double[] A = c.fromLatLon(draft.get(0)[0], draft.get(0)[1]), B = c.fromLatLon(draft.get(1)[0], draft.get(1)[1]);
        double chord = Math.hypot(B[0] - A[0], B[1] - A[1]);
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(16), ui.dp(2), ui.dp(16), 0);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        box.addView(t(ui.t("Between the two points: ", "بين النقطتين: ") + ui.iso(a.fmtDist(chord)), 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 2));
        EditText rv = a.edit(ui.t("Radius", "نصف القطر"), true); box.addView(rv, ui.lp(-1, -2, 0, 0, 0, 0));
        final boolean[] large = {false}; final int[] side = {1};
        LinearLayout chooser = ui.vbox(); box.addView(chooser); fillArcChooser(chooser, large, side);
        ui.dlg(a).setTitle(ui.t("Arc radius", "نصف قطر القوس")).setView(box)
                .setPositiveButton(ui.t("Create", "إنشاء"), (d, w) -> {
                    double r;
                    try { r = Double.parseDouble(rv.getText().toString().trim().replace(',', '.')); } catch (Exception e) { r = -1; }
                    if (!(r > 0)) { Toast.makeText(a, ui.t("Enter the radius as a number.", "أدخل نصف القطر كرقم."), Toast.LENGTH_SHORT).show(); draft.clear(); refreshCard(); map.invalidate(); return; }
                    if (side[0] == 0) { arcSidePick = 1; arcPickR = r; arcPickLarge = large[0]; refreshCard(); map.invalidate(); }   // the next map tap picks the side (Basem, Dec 29)
                    else finishArcRadius(r, large[0], side[0]);
                })
                .setNegativeButton(ui.t("Cancel", "إلغاء"), (d, w) -> { draft.clear(); refreshCard(); map.invalidate(); }).show();
    }

    void finishArcRadius(double radius, boolean large) { finishArcRadius(radius, large, 1); }
    void finishArcRadius(double radius, boolean large, int side) {
        if (draft.size() < 2) return;
        Crs c = Crs.fromKey(store.crsKey());
        double[] A = c.fromLatLon(draft.get(0)[0], draft.get(0)[1]), B = c.fromLatLon(draft.get(1)[0], draft.get(1)[1]);
        double[] M = DrawGeo.arcMidFromChord(A[0], A[1], B[0], B[1], radius, large, side);
        if (M == null) {
            draft.clear(); arcRadius = false;
            Toast.makeText(a, ui.t("The radius must be at least half the distance between the two points.", "نصف القطر يجب أن يكون نصف المسافة بين النقطتين على الأقل."), Toast.LENGTH_LONG).show();
            changed(); return;
        }
        Store.SLine l = new Store.SLine(); l.crs = store.crsKey(); l.layer = DRAW; l.kind = "A";
        l.pts.add(A); l.pts.add(M); l.pts.add(B);
        if (DrawGeo.arc3(A[0], A[1], M[0], M[1], B[0], B[1]) == null) { draft.clear(); Toast.makeText(a, ui.t("This arc cannot be built. Pick the two points again.", "لا يمكن بناء هذا القوس. اختر النقطتين من جديد."), Toast.LENGTH_SHORT).show(); changed(); return; }
        store.pushUndo();
        store.lines.add(l); store.edited(); draft.clear(); measured = false; arcRadius = false; mode = SELECT; refreshBar();
        selKind = 1; selIdx = store.lines.size() - 1; cross.setVisibility(View.GONE); a.deselectPoint();
        Toast.makeText(a, ui.t("Saved in the project", "تم الحفظ في المشروع"), Toast.LENGTH_SHORT).show(); changed();
    }

    void finishArc() {
        Store.SLine l = new Store.SLine(); l.crs = store.crsKey(); l.layer = DRAW; l.kind = "A";
        Crs c = Crs.fromKey(l.crs);
        for (double[] p : draft) l.pts.add(c.fromLatLon(p[0], p[1]));
        double[] q0 = l.pts.get(0), q1 = l.pts.get(1), q2 = l.pts.get(2);
        if (DrawGeo.arc3(q0[0], q0[1], q1[0], q1[1], q2[0], q2[1]) == null) {   // three points on one line, or two the same: no arc exists
            draft.clear(); Toast.makeText(a, ui.t("These 3 points are on one line, so there is no arc. Pick them again.", "النقاط الثلاث على خط واحد فلا يوجد منحنى. اخترها من جديد."), Toast.LENGTH_SHORT).show(); changed(); return;
        }
        store.pushUndo();
        store.lines.add(l); store.edited(); draft.clear(); measured = false; mode = SELECT; refreshBar();
        selKind = 1; selIdx = store.lines.size() - 1; cross.setVisibility(View.GONE); a.deselectPoint();
        Toast.makeText(a, ui.t("Saved in the project", "تم الحفظ في المشروع"), Toast.LENGTH_SHORT).show(); changed();
    }

    /** Current radius of a three-point arc, or 0 when the points are degenerate. */
    static double arcRadius(Store.SLine l) {
        if (l == null || l.pts.size() < 3) return 0;
        double[] A = l.pts.get(0), M = l.pts.get(1), B = l.pts.get(2);
        double[] c = DrawGeo.circle3(A[0], A[1], M[0], M[1], B[0], B[1]);
        return c == null ? 0 : c[2];
    }
    /** True when the arc bends the long way round (more than half a circle). */
    static boolean arcIsLarge(Store.SLine l) {
        if (l == null || l.pts.size() < 3) return false;
        double[] A = l.pts.get(0), M = l.pts.get(1), B = l.pts.get(2);
        double r = arcRadius(l); if (!(r > 0)) return false;
        // Near the smallest radius the two candidate mid points are a few centimetres apart, so comparing them flips on
        // rounding (Basem, Dec 29). The bulge itself decides: a minor arc stays inside the radius, a major one passes it.
        return bulge(A, M, B) > r;
    }
    /** Distance from the arc's mid anchor to the straight chord between its ends. */
    private static double bulge(double[] A, double[] M, double[] B) {
        double dx = B[0] - A[0], dy = B[1] - A[1], len = Math.hypot(dx, dy);
        if (len < 1e-12) return 0;
        return Math.abs(dx * (M[1] - A[1]) - dy * (M[0] - A[0])) / len;
    }
    /** +1 when the arc bulges to the right of start->end, -1 when it bulges to the left. */
    static int arcSide(Store.SLine l) {
        if (l == null || l.pts.size() < 3) return 1;
        double[] A = l.pts.get(0), M = l.pts.get(1), B = l.pts.get(2);
        // The side of the chord the arc's centre sits on, read from the anchors' own circle: that is what the «يمين» chip
        // picks. Comparing re-solved candidate points flipped near the smallest radius (Basem, Dec 29).
        double[] g = DrawGeo.circle3(A[0], A[1], M[0], M[1], B[0], B[1]);
        if (g == null) return 1;
        double cross = (B[0] - A[0]) * (g[1] - A[1]) - (B[1] - A[1]) * (g[0] - A[0]);
        return cross > 0 ? 1 : -1;
    }

    /** Size and side chips, shared by the creation dialog and the editor (Basem, Dec 29: يختار الجهة). */
    private void fillArcChooser(final LinearLayout into, final boolean[] large, final int[] side) {
        into.removeAllViews();
        into.addView(chipRow(ui.t("Size", "الحجم"), new String[]{ui.t("Small", "صغير"), ui.t("Large", "كبير")}, large[0] ? 1 : 0,
                i -> { large[0] = i == 1; fillArcChooser(into, large, side); }), ui.lp(-1, -2, 0, 0, 0, 3));
        into.addView(chipRow(ui.t("Side", "الجهة"), new String[]{ui.t("Right", "يمين"), ui.t("Left", "يسار"), ui.t("On the map", "على الخريطة")}, side[0] == 0 ? 2 : side[0] < 0 ? 1 : 0,
                i -> { side[0] = i == 0 ? 1 : i == 1 ? -1 : 0; fillArcChooser(into, large, side); }), ui.lp(-1, -2, 0, 0, 0, 0));
    }

    /** A label and its choice chips on one line, with a gap between them (arc size and side). */
    private LinearLayout chipRow(String label, String[] options, int on, java.util.function.IntConsumer pick) {
        LinearLayout row = ui.hbox();
        TextView lab = t(label, 12, ui.sub, false);
        lab.setMinWidth(ui.dp(46));
        row.addView(lab);
        for (int i = 0; i < options.length; i++) {
            final int k = i;
            TextView ch = chip(options[i], i == on, v -> pick.accept(k));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMargins(ui.dp(6), 0, 0, 0);
            row.addView(ch, lp);
        }
        return row;
    }

    /** Applies a new radius to an existing arc, keeping its ends and its side. Same rule as the creation dialog:
        the radius cannot be shorter than half the distance between the two ends. Returns false when it is refused. */
    boolean applyArcRadius(Store.SLine l, double r, boolean large) { return applyArcRadius(l, r, large, 1); }
    boolean applyArcRadius(Store.SLine l, double r, boolean large, int side) {
        if (l == null || l.pts.size() < 3 || !(r > 0) || Double.isInfinite(r)) return false;
        double[] A = l.pts.get(0), B = l.pts.get(2);
        double[] M = DrawGeo.arcMidFromChord(A[0], A[1], B[0], B[1], r, large, side);
        if (M == null) return false;
        if (DrawGeo.arc3(A[0], A[1], M[0], M[1], B[0], B[1]) == null) return false;
        store.pushUndo();
        l.pts.set(1, M);
        store.edited(); changed();
        return true;
    }
    /** Length editing on a line (Basem, Dec 29): set the total length, or extend it by a distance at the start,
        the end, or both ends. The line's direction and its other points never move sideways. */
    void lengthDialog(Store.SLine l) {
        if (l == null || !l.isPlain() || l.closed || l.pts.size() < 2) return;
        final int[] mode = {0};
        final int[] end = {2};
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(16), ui.dp(2), ui.dp(16), 0);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        double cur = Geo.length(lls(l), false);
        box.addView(t(ui.t("Current length: ", "الطول الحالي: ") + ui.iso(a.fmtDist(cur)), 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 2));
        final EditText val = a.edit(ui.t("Metres", "بالمتر"), true); val.setText(Geo.fmt(cur));
        final LinearLayout chooser = ui.vbox();
        final Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            chooser.removeAllViews();
            chooser.addView(chipRow(ui.t("What", "العملية"), new String[]{ui.t("Set total", "الطول الإجمالي"), ui.t("Add distance", "إضافة مسافة")}, mode[0],
                    i -> { mode[0] = i; fill[0].run(); }), ui.lp(-1, -2, 0, 0, 0, 3));
            if (mode[0] == 1) chooser.addView(chipRow(ui.t("Where", "الجهة"), new String[]{ui.t("Start", "البداية"), ui.t("End", "النهاية"), ui.t("Both", "الطرفين")}, end[0],
                    i -> { end[0] = i; fill[0].run(); }), ui.lp(-1, -2, 0, 0, 0, 0));
        };
        fill[0].run();
        box.addView(val); box.addView(chooser);
        ui.dlg(a).setTitle(ui.t("Line length", "طول الخط")).setView(box)
                .setPositiveButton(ui.t("Apply", "تطبيق"), (d, w) -> {
                    double v;
                    try { v = Double.parseDouble(val.getText().toString().trim().replace(',', '.')); } catch (Exception e) { v = Double.NaN; }
                    if (Double.isNaN(v) || (mode[0] == 0 && !(v > 0)) || (mode[0] == 1 && v == 0)) {
                        Toast.makeText(a, ui.t("Enter a length in metres.", "أدخل طولًا بالمتر."), Toast.LENGTH_SHORT).show(); return;
                    }
                    if (!applyLength(l, mode[0], end[0], v))
                        Toast.makeText(a, ui.t("This line cannot take that length.", "هذا الخط لا يقبل هذا الطول."), Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }

    /** Applies a length change to a line: mode 0 sets the total length, mode 1 adds a distance at end 0/1/2. */
    boolean applyLength(Store.SLine l, int mode, int end, double v) {
        if (l == null || !l.isPlain() || l.closed || l.pts.size() < 2 || Double.isNaN(v) || Double.isInfinite(v)) return false;
        Crs c = Crs.fromKey(l.crs);
        List<double[]> ll = lls(l);
        List<double[]> en = new ArrayList<>();
        for (double[] q : ll) en.add(c.fromLatLon(q[0], q[1]));
        if (mode == 0) {
            double cur = Geo.length(ll, false);
            if (!(cur > 1e-9) || !(v > 0)) return false;
            double k = v / cur, x0 = en.get(0)[0], y0 = en.get(0)[1];
            for (int i = 1; i < en.size(); i++) { en.get(i)[0] = x0 + (en.get(i)[0] - x0) * k; en.get(i)[1] = y0 + (en.get(i)[1] - y0) * k; }
        } else {
            if (v == 0) return false;
            if (end == 0 || end == 2) {
                double[] a = en.get(0), b = en.get(1);
                double dx = a[0] - b[0], dy = a[1] - b[1], len = Math.hypot(dx, dy);
                if (len < 1e-9) return false;
                a[0] += dx / len * v; a[1] += dy / len * v;
            }
            if (end == 1 || end == 2) {
                int n = en.size();
                double[] a = en.get(n - 1), b = en.get(n - 2);
                double dx = a[0] - b[0], dy = a[1] - b[1], len = Math.hypot(dx, dy);
                if (len < 1e-9) return false;
                a[0] += dx / len * v; a[1] += dy / len * v;
            }
        }
        List<double[]> out = new ArrayList<>();
        for (double[] q : en) out.add(c.toLatLon(q[0], q[1]));
        store.pushUndo(); writeBack(l, out); store.edited(); changed(); refreshCard(); map.invalidate();
        return true;
    }

    /** Tap the radius on a curve's card (or Edit -> Edit radius) to change it (Basem, Dec 29). */
    void editArcRadius(Store.SLine l) {
        if (l == null || !l.isArc() || l.pts.size() < 3) return;
        double cur = arcRadius(l), chord = Math.hypot(l.pts.get(2)[0] - l.pts.get(0)[0], l.pts.get(2)[1] - l.pts.get(0)[1]);
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(16), ui.dp(2), ui.dp(16), 0);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        box.addView(t(ui.t("Between the two ends: ", "بين الطرفين: ") + ui.iso(a.fmtDist(chord)), 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 2));
        EditText rv = a.edit(ui.t("Radius", "نصف القطر"), true); rv.setText(Geo.fmt(cur)); box.addView(rv, ui.lp(-1, -2, 0, 0, 0, 0));
        final boolean[] large = {arcIsLarge(l)}; final int[] side = {arcSide(l)};
        LinearLayout chooser = ui.vbox(); box.addView(chooser); fillArcChooser(chooser, large, side);
        ui.dlg(a).setTitle(ui.t("Arc radius", "نصف قطر القوس")).setView(box)
                .setPositiveButton(ui.t("Apply", "تطبيق"), (d, w) -> {
                    double r;
                    try { r = Double.parseDouble(rv.getText().toString().trim().replace(',', '.')); } catch (Exception e) { r = -1; }
                    if (!(r > 0)) { Toast.makeText(a, ui.t("Enter the radius as a number.", "أدخل نصف القطر كرقم."), Toast.LENGTH_SHORT).show(); return; }
                    if (side[0] == 0) { arcSidePick = 2; arcPickR = r; arcPickLarge = large[0]; arcPickLine = store.lines.indexOf(l); refreshCard(); map.invalidate(); return; }
                    if (!applyArcRadius(l, r, large[0], side[0]))
                        Toast.makeText(a, ui.t("The radius must be at least half the distance between the two ends.", "نصف القطر يجب أن يكون نصف المسافة بين الطرفين على الأقل."), Toast.LENGTH_LONG).show();
                })
                .setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }

    /** Revision cloud around a tapped closed shape. size 0/1/2 = small/medium/large arcs; outward or inward; optional ACI color and layer; the original is kept unless asked. */
    void cloudFrom(Store.SLine src, int size, boolean outward, int aci, String layer, boolean keepOriginal) {
        store.pushUndo();
        Store.SLine l = new Store.SLine(); l.crs = src.crs; l.layer = layer == null || layer.trim().isEmpty() ? DRAW : layer.trim(); l.closed = true; l.kind = "R"; l.param = DrawGeo.CLOUD_BULGE; l.color = aci;
        l.pts.addAll(DrawGeo.cloudBoundary(src.pts, size, outward));
        if (!keepOriginal) store.lines.remove(src);
        store.lines.add(l); store.edited(); mode = SELECT; cloudDraw = false; draft.clear(); measured = false; refreshBar();
        selKind = 1; selIdx = store.lines.size() - 1; cross.setVisibility(View.GONE); a.deselectPoint();
        Toast.makeText(a, ui.t("Cloud saved in the project", "تم حفظ السحابة في المشروع"), Toast.LENGTH_SHORT).show(); changed();
    }

    /** Options sheet before the cloud is made (approved mockup, Dec 8): arc size, direction, and Advanced (color, layer, keep original). */
    private void cloudOptions(final Store.SLine src) { cloudOptions(src, false); }
    private void cloudOptions(final Store.SLine src, final boolean temp) {
        final int[] size = {1}; final boolean[] out = {true}, adv = {false}, keep = {true}; final int[] aci = {0}; final String[] layer = {DRAW};
        final LinearLayout b = ui.vbox(); final Dialog[] h = new Dialog[1]; final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            b.removeAllViews();
            b.addView(ui.label(ui.t("Arc size", "حجم الأقواس"), 12, ui.sub, false));
            LinearLayout r1 = ui.hbox(); String[] sn = {ui.t("Small", "صغير"), ui.t("Medium", "متوسط"), ui.t("Large", "كبير")};
            for (int i = 0; i < 3; i++) { final int k = i; r1.addView(a.chipView(sn[i], size[0] == k, v -> { size[0] = k; draw[0].run(); })); }
            b.addView(r1);
            b.addView(ui.label(ui.t("Arc direction", "اتجاه الأقواس"), 12, ui.sub, false), ui.lp(-1, -2, 0, 6, 0, 0));
            LinearLayout r2 = ui.hbox();
            r2.addView(a.chipView(ui.t("Outward", "للخارج"), out[0], v -> { out[0] = true; draw[0].run(); }));
            r2.addView(a.chipView(ui.t("Inward", "للداخل"), !out[0], v -> { out[0] = false; draw[0].run(); }));
            b.addView(r2);
            b.addView(ui.divider());
            TextView at = ui.label((adv[0] ? "\u25B4 " : "\u25BE ") + ui.t("Advanced", "متقدم"), 14, ui.primaryInk, true); at.setPadding(0, ui.dp(8), 0, ui.dp(2));
            at.setOnClickListener(v -> { adv[0] = !adv[0]; draw[0].run(); }); b.addView(at);
            if (!adv[0]) b.addView(ui.label(temp ? ui.t("Color, layer", "اللون، الطبقة") : ui.t("Color, layer, keep the original", "اللون، الطبقة، الاحتفاظ بالشكل الأصلي"), 12, ui.sub, false));
            else {
                b.addView(ui.label(ui.t("Color", "اللون"), 12, ui.sub, false), ui.lp(-1, -2, 0, 4, 0, 0));
                LinearLayout cr = ui.hbox(); int[] cs = {0, 1, 2, 3, 4, 5, 6, 7};
                for (int c : cs) { final int cc = c; String nm = c == 0 ? ui.t("Auto", "تلقائي") : null;
                    if (nm != null) cr.addView(a.chipView(nm, aci[0] == 0, v -> { aci[0] = 0; draw[0].run(); }));
                    else { View dot = colorDot(Aci.rgb(c, ui.dark), v -> { aci[0] = cc; draw[0].run(); });
                        if (aci[0] == c) { FrameLayout fl = (FrameLayout) dot; CheckBoxView ck = new CheckBoxView(a, 0, 0, (c == 7 || c == 2) ? 0xFF212529 : Color.WHITE, 0, 0); ck.setChecked(true); fl.addView(ck, new FrameLayout.LayoutParams(ui.dp(14), ui.dp(14), Gravity.CENTER)); }
                        cr.addView(dot, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34))); } }
                android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(a); hs.setHorizontalScrollBarEnabled(false); hs.addView(cr); b.addView(hs);
                b.addView(ui.label(ui.t("Layer", "الطبقة"), 12, ui.sub, false), ui.lp(-1, -2, 0, 8, 0, 0));
                EditText le = a.edit(ui.t("Layer name", "اسم الطبقة"), false); le.setText(layer[0]); b.addView(le);
                le.addTextChangedListener(new android.text.TextWatcher() { public void beforeTextChanged(CharSequence s, int x, int y, int z) { } public void onTextChanged(CharSequence s, int x, int y, int z) { layer[0] = s.toString(); } public void afterTextChanged(android.text.Editable s) { } });
                LinearLayout kr = ui.hbox();
                if (!temp) kr.addView(a.chipView(ui.t("Keep the original shape", "الاحتفاظ بالشكل الأصلي"), keep[0], v -> { keep[0] = !keep[0]; draw[0].run(); }));
                if (!temp) b.addView(kr, ui.lp(-1, -2, 0, 6, 0, 0));
            }
            Button go = ui.button(ui.t("Create cloud", "إنشاء السحابة"), true);
            go.setOnClickListener(v -> { h[0].dismiss(); cloudFrom(src, size[0], out[0], aci[0], layer[0], keep[0]); });
            b.addView(go, ui.lp(-1, ui.dp(50), 0, 10, 0, 0));
            b.addView(a.textButton(ui.t("Cancel", "إلغاء"), v -> h[0].dismiss()), new LinearLayout.LayoutParams(-1, -2));
        };
        draw[0].run();
        h[0] = a.sheet(ui.t("Revision cloud", "سحابة مراجعة"), null, b, null, null);
    }

    /** Edit an existing cloud like Text is edited (Dec 9): arc size, direction, color, layer; the boundary is regenerated in place with undo. */
    private void cloudEditOptions(final Store.SLine l) {
        final int[] size = {1}; final boolean[] out = {DrawGeo.signedArea(l.pts) >= 0}; final int[] aci = {l.color}; final String[] layer = {l.layer == null ? "" : l.layer};
        final LinearLayout b = ui.vbox(); final Dialog[] h = new Dialog[1]; final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            b.removeAllViews();
            b.addView(ui.label(ui.t("Arc size", "حجم الأقواس"), 12, ui.sub, false));
            LinearLayout r1 = ui.hbox(); String[] sn = {ui.t("Small", "صغير"), ui.t("Medium", "متوسط"), ui.t("Large", "كبير")};
            for (int i = 0; i < 3; i++) { final int k = i; r1.addView(a.chipView(sn[i], size[0] == k, v -> { size[0] = k; draw[0].run(); })); }
            b.addView(r1);
            b.addView(ui.label(ui.t("Arc direction", "اتجاه الأقواس"), 12, ui.sub, false), ui.lp(-1, -2, 0, 6, 0, 0));
            LinearLayout r2 = ui.hbox();
            r2.addView(a.chipView(ui.t("Outward", "للخارج"), out[0], v -> { out[0] = true; draw[0].run(); }));
            r2.addView(a.chipView(ui.t("Inward", "للداخل"), !out[0], v -> { out[0] = false; draw[0].run(); }));
            b.addView(r2);
            b.addView(ui.divider());
            b.addView(ui.label(ui.t("Color", "اللون"), 12, ui.sub, false), ui.lp(-1, -2, 0, 4, 0, 0));
            LinearLayout cr = ui.hbox(); int[] cs = {0, 1, 2, 3, 4, 5, 6, 7};
            for (int c : cs) { final int cc = c;
                if (c == 0) cr.addView(a.chipView(ui.t("Auto", "تلقائي"), aci[0] == 0, v -> { aci[0] = 0; draw[0].run(); }));
                else { View dot = colorDot(Aci.rgb(c, ui.dark), v -> { aci[0] = cc; draw[0].run(); });
                    if (aci[0] == c) { FrameLayout fl = (FrameLayout) dot; CheckBoxView ck = new CheckBoxView(a, 0, 0, (c == 7 || c == 2) ? 0xFF212529 : Color.WHITE, 0, 0); ck.setChecked(true); fl.addView(ck, new FrameLayout.LayoutParams(ui.dp(14), ui.dp(14), Gravity.CENTER)); }
                    cr.addView(dot, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34))); } }
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(a); hs.setHorizontalScrollBarEnabled(false); hs.addView(cr); b.addView(hs);
            b.addView(ui.label(ui.t("Layer", "الطبقة"), 12, ui.sub, false), ui.lp(-1, -2, 0, 8, 0, 0));
            EditText le = a.edit(ui.t("Layer name", "اسم الطبقة"), false); le.setText(layer[0]); b.addView(le);
            le.addTextChangedListener(new android.text.TextWatcher() { public void beforeTextChanged(CharSequence s, int x, int y, int z) { } public void onTextChanged(CharSequence s, int x, int y, int z) { layer[0] = s.toString(); } public void afterTextChanged(android.text.Editable s) { } });
            Button go = ui.button(ui.t("Apply", "تطبيق"), true);
            go.setOnClickListener(v -> { h[0].dismiss();
                store.pushUndo();
                List<double[]> nb = DrawGeo.cloudBoundary(l.pts, size[0], out[0]);
                l.pts.clear(); l.pts.addAll(nb); l.color = aci[0]; l.colorRgb = 0; l.layer = layer[0];
                store.edited(); changed(); map.invalidate();
                Toast.makeText(a, ui.t("Cloud updated", "تم تحديث السحابة"), Toast.LENGTH_SHORT).show(); });
            b.addView(go, ui.lp(-1, ui.dp(50), 0, 10, 0, 0));
            b.addView(a.textButton(ui.t("Cancel", "إلغاء"), v -> h[0].dismiss()), new LinearLayout.LayoutParams(-1, -2));
        };
        draw[0].run();
        h[0] = a.sheet(ui.t("Edit cloud", "تعديل السحابة"), null, b, null, null);
    }

    // ------------------------------------------------------------ pinch to scale (approved Dec 9)
    /** Is this screen point on (within tol px of) the given shape? Used to start the pinch gesture on the selected shape. */
    boolean nearShape(float x, float y, Store.SLine l, double tolPx) {
        Projection pr = map.getProjection(); Point p0 = new Point(), p1 = new Point();
        if (l.isCircle() && !l.pts.isEmpty()) {
            double[] q = ll(l, 0); pr.toPixels(new GeoPoint(q[0], q[1]), p0);
            return Math.abs(Math.hypot(x - p0.x, y - p0.y) - pr.metersToPixels((float) l.param)) < tolPx || Math.hypot(x - p0.x, y - p0.y) < tolPx;
        }
        List<double[]> path = l.isArc() && l.pts.size() >= 3 ? tessellated(l) : l.isCloud() ? cloudPath(l) : lls(l);
        int n = path.size(), segs = l.closed || l.isCloud() ? n : n - 1;
        for (int k = 0; k < segs; k++) {
            double[] A = path.get(k), B = path.get((k + 1) % n); pr.toPixels(new GeoPoint(A[0], A[1]), p0); pr.toPixels(new GeoPoint(B[0], B[1]), p1);
            if (distPx(x, y, p0.x, p0.y, p1.x, p1.y) < tolPx) return true;
        }
        return false;
    }

    /** Scale the shape about its centre by f (clamped); circle radius scales directly, Z values are kept. */
    void pinchScaleBy(Store.SLine l, double f) {
        f = Math.max(0.05, Math.min(20, f));
        if (l.isCircle() && !l.pts.isEmpty()) { l.param *= f; return; }
        writeBack(l, Geo.scale(lls(l), f));
    }

    // ------------------------------------------------------------ box select (approved Dec 9)
    /** Read-only hit test: is there a line or text near this screen point? Used to arm the box select only on empty space. */
    boolean hitShape(float x, float y) {
        Projection pr = map.getProjection(); Point p0 = new Point(), p1 = new Point(); double best = ui.dp(28);
        for (Store.SLine l : store.lines) {
            if (store.hidden.contains(l.layer == null ? "" : l.layer)) continue;
            if (l.isCircle() && !l.pts.isEmpty()) {
                double[] q = ll(l, 0); pr.toPixels(new GeoPoint(q[0], q[1]), p0);
                if (Math.abs(Math.hypot(x - p0.x, y - p0.y) - pr.metersToPixels((float) l.param)) < best) return true;
                continue;
            }
            List<double[]> path = l.isArc() && l.pts.size() >= 3 ? tessellated(l) : l.isCloud() ? cloudPath(l) : lls(l);
            int n = path.size(), segs = l.closed || l.isCloud() ? n : n - 1;
            for (int k = 0; k < segs; k++) {
                double[] A = path.get(k), B = path.get((k + 1) % n); pr.toPixels(new GeoPoint(A[0], A[1]), p0); pr.toPixels(new GeoPoint(B[0], B[1]), p1);
                if (distPx(x, y, p0.x, p0.y, p1.x, p1.y) < best) return true;
            }
        }
        for (Store.SText t : store.texts) {
            if (store.hidden.contains(t.layer == null || t.layer.isEmpty() ? "TEXT" : t.layer)) continue;
            double[] q = t.latLon(); pr.toPixels(new GeoPoint(q[0], q[1]), p0);
            if (Math.hypot(x - p0.x, y - p0.y) < best) return true;
        }
        return false;
    }

    private static boolean segSeg(float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy) {
        double d = (bx - ax) * (dy - cy) - (by - ay) * (dx - cx); if (Math.abs(d) < 1e-9) return false;
        double t = ((cx - ax) * (dy - cy) - (cy - ay) * (dx - cx)) / d, u = ((cx - ax) * (by - ay) - (cy - ay) * (bx - ax)) / d;
        return t >= 0 && t <= 1 && u >= 0 && u <= 1;
    }
    private static boolean segRect(float ax, float ay, float bx, float by, float x0, float y0, float x1, float y1) {
        if ((ax >= x0 && ax <= x1 && ay >= y0 && ay <= y1) || (bx >= x0 && bx <= x1 && by >= y0 && by <= y1)) return true;
        return segSeg(ax, ay, bx, by, x0, y0, x1, y0) || segSeg(ax, ay, bx, by, x1, y0, x1, y1) || segSeg(ax, ay, bx, by, x1, y1, x0, y1) || segSeg(ax, ay, bx, by, x0, y1, x0, y0);
    }

    /** Apply the rubber band: right drag = window (fully inside only), left drag = crossing (anything touched) - AutoCAD's exact model. */
    void applyBoxSelect(float x0, float y0, float x1, float y1, boolean window, MapView mv) {
        Projection pr = mv.getProjection(); Point p0 = new Point(), p1 = new Point();
        selSet.clear(); selPts.clear(); selTxts.clear(); selIns.clear();
        for (int i = 0; i < store.lines.size(); i++) {
            Store.SLine l = store.lines.get(i); if (store.hidden.contains(l.layer == null ? "" : l.layer)) continue;
            if (l.isCircle() && !l.pts.isEmpty()) {
                double[] q = ll(l, 0); pr.toPixels(new GeoPoint(q[0], q[1]), p0); float r = pr.metersToPixels((float) l.param);
                boolean inside = p0.x - r >= x0 && p0.x + r <= x1 && p0.y - r >= y0 && p0.y + r <= y1;
                boolean touch = p0.x + r >= x0 && p0.x - r <= x1 && p0.y + r >= y0 && p0.y - r <= y1;
                if ((window && inside) || (!window && touch)) selSet.add(i);
                continue;
            }
            List<double[]> path = l.isArc() && l.pts.size() >= 3 ? tessellated(l) : l.isCloud() ? cloudPath(l) : lls(l);
            boolean closed = l.closed || l.isCloud();
            int n = path.size(), segs = closed ? n : n - 1;
            boolean allIn = n > 0, any = false;
            for (int k = 0; k < n; k++) {
                double[] A = path.get(k); pr.toPixels(new GeoPoint(A[0], A[1]), p0);
                boolean in = p0.x >= x0 && p0.x <= x1 && p0.y >= y0 && p0.y <= y1;
                if (!in) allIn = false; else any = true;
                if (k < segs && !any) { double[] B = path.get((k + 1) % n); pr.toPixels(new GeoPoint(B[0], B[1]), p1); if (segRect(p0.x, p0.y, p1.x, p1.y, x0, y0, x1, y1)) any = true; }
            }
            if ((window && allIn) || (!window && any)) selSet.add(i);
        }
        if(a.projectPointsVisible())for (int i = 0; i < store.points.size(); i++) {
            Store.SPoint p = store.points.get(i); if (store.hidden.contains(p.layer == null ? "" : p.layer)) continue;
            double[] q = p.latLon(); pr.toPixels(new GeoPoint(q[0], q[1]), p0);
            if (p0.x >= x0 && p0.x <= x1 && p0.y >= y0 && p0.y <= y1) selPts.add(i);
        }
        for (int i = 0; i < store.texts.size(); i++) {
            Store.SText tx = store.texts.get(i); if (store.hidden.contains(tx.layer == null ? "" : tx.layer)) continue;
            double[] q = tx.latLon(); pr.toPixels(new GeoPoint(q[0], q[1]), p0);
            if (p0.x >= x0 && p0.x <= x1 && p0.y >= y0 && p0.y <= y1) selTxts.add(i);
        }
        for (int i = 0; i < store.inserts.size(); i++) {
            Store.SIns s = store.inserts.get(i); if (!insVisible(s)) continue;   // hidden-layer guard (approved Dec 10)
            double[] q = Crs.fromKey(s.crs).toLatLon(s.e, s.n); pr.toPixels(new GeoPoint(q[0], q[1]), p0);
            if (p0.x >= x0 && p0.x <= x1 && p0.y >= y0 && p0.y <= y1) selIns.add(i);
        }
        int total = selTotal();
        if (total == 0) { clearSel(); return; }
        if (total == 1 && selSet.size() == 1) { selKind = 1; selIdx = selSet.get(0); selSet.clear(); }        // single shape keeps its card, plus the action bar (device feedback Dec 9)
        else if (total == 1 && selTxts.size() == 1) { selKind = 2; selIdx = selTxts.get(0); selTxts.clear(); }   // single text keeps its card, plus the action bar
        else { selKind = 1; selIdx = selSet.isEmpty() ? -1 : selSet.get(0); }                                  // multi, or a single point/block: the action bar shows
        cardExpand = 0; refreshBar(); refreshCard();
    }

    /** Selection action bar (approved mockup Dec 9; device feedback Dec 9: shown for ANY selection - a multi set, a single point, a single shape or a single text). */
    private void multiCard() {
        setCardVisibility(View.VISIBLE);
        card.addView(t(selSummary() + ui.t(" selected", " محددة"), 13, ui.sub, true), ui.lp(-1, -2, 0, 2, 0, 4));
        selActionRows();
    }

    /** The colour a block placement draws with: its own setting, else its first member's (Basem, Dec 29). */
    private int insColor(Store.SIns ins) {
        if (ins.colorRgb != 0) return 0xFF000000 | ins.colorRgb;
        if (ins.color != 0) return Aci.rgb(ins.color, ui.dark);
        Store.SBlk bk = store.blockDef(ins.name);
        if (bk != null) for (Store.SLine m : bk.members) return Aci.lineColor(m, ui.dark);
        return ui.sub;
    }

    /** One selected block placement: the same settings a shape carries, applied to every member (Basem, Dec 29). */
    private void insertCard(final Store.SIns ins) {
        setCardVisibility(View.VISIBLE);
        Store.SBlk bk = store.blockDef(ins.name);
        LinearLayout h = ui.hbox(); View dot = new View(a); dot.setBackground(ui.round(insColor(ins), 2)); dot.setContentDescription("shape-colour");
        h.addView(dot, new LinearLayout.LayoutParams(ui.dp(10), ui.dp(10)));
        String nm = ins.name == null || ins.name.trim().isEmpty() ? ui.t("Block", "بلوك") : ins.name.trim();
        TextView tt = t(ui.iso(nm), 15, ui.text, true); tt.setPaddingRelative(ui.dp(8), 0, 0, 0); h.addView(tt, new LinearLayout.LayoutParams(0, -2, 1f));
        h.setPaddingRelative(0, 0, ui.dp(30), 0); card.addView(h);
        String layer = ins.layer == null || ins.layer.isEmpty() ? "-" : ins.layer;
        card.addView(t(ui.t("Block", "بلوك") + "  ·  " + ui.iso(layer), 12, ui.sub, false), ui.lp(-1, -2, 0, 3, 0, 4));
        LinearLayout row = ui.hbox();
        row.addView(iconCell(null, colorDot(insColor(ins), null), ui.t("Color", "اللون"), ui.primary, true, v -> toggleExpand(1)), new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(iconCell("dash", null, ui.t("Linetype", "نوع الخط"), ui.primary, true, v -> toggleExpand(2)), new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(iconCell("wt", null, ui.t("Lineweight", "السماكة"), ui.primary, true, v -> toggleExpand(3)), new LinearLayout.LayoutParams(0, -2, 1f));
        uniformCaptions(row);
        card.addView(row, ui.lp(-1, -2, 0, 4, 0, 0));
        LinearLayout row2 = ui.hbox();
        row2.addView(iconCell("fit", null, ui.t("Zoom", "تقريب"), ui.primary, true, v -> zoomIns(ins)), new LinearLayout.LayoutParams(0, -2, 1f));
        row2.addView(iconCell("layers", null, ui.t("Layer", "الطبقة"), ui.primary, true, v -> toggleExpand(4)), new LinearLayout.LayoutParams(0, -2, 1f));
        row2.addView(iconCell("trash", null, ui.t("Delete", "حذف"), 0xFFD64545, true, v -> insDelete(ins)), new LinearLayout.LayoutParams(0, -2, 1f));
        uniformCaptions(row2);
        card.addView(row2, ui.lp(-1, -2, 0, 2, 0, 4));
        if (cardExpand == 1) card.addView(insColorRow(ins), ui.lp(-1, -2, 0, 4, 0, 0));
        else if (cardExpand == 2) card.addView(ltypeOptions(ins.ltype == null ? "" : ins.ltype, type -> {
            store.pushUndo(); ins.ltype = type; store.edited(); cardExpand = 0; changed(); refreshCard(); map.invalidate(); }), ui.lp(-1, -2, 0, 4, 0, 0));
        else if (cardExpand == 3) card.addView(weightOptions(ui.t("ByLayer", "حسب الطبقة"), ins.weight, w -> {
            store.pushUndo(); ins.weight = w; store.edited(); cardExpand = 0; changed(); refreshCard(); map.invalidate(); }), ui.lp(-1, -2, 0, 4, 0, 0));
        else if (cardExpand == 4) card.addView(insLayerRow(ins), ui.lp(-1, -2, 0, 4, 0, 0));
    }

    private View insColorRow(final Store.SIns ins) {
        LinearLayout wrap = optionGrid("inlineColor");
        swatchesInto(wrap, ins.color, aci -> {
            store.pushUndo(); ins.color = aci; ins.colorRgb = 0; store.edited(); cardExpand = 0; changed(); refreshCard(); map.invalidate(); });
        return wrap;
    }

    private View insLayerRow(final Store.SIns ins) {
        Set<String> names = new TreeSet<>();
        for (Store.SLayer d : store.layers) names.add(d.name);
        for (Store.SLine q : store.lines) names.add(q.layer == null ? "" : q.layer);
        Store.SBlk bk = store.blockDef(ins.name);
        if (bk != null) for (Store.SLine m : bk.members) names.add(m.layer == null ? "" : m.layer);
        LinearLayout wrap = chipScroll("inlineLayer"); LinearLayout row = chipRowOf(wrap);
        final String cur = ins.layer == null ? "" : ins.layer;
        for (final String nm : names) if (!nm.isEmpty()) row.addView(chip(nm, nm.equals(cur), v -> {
            store.pushUndo(); ins.layer = nm; store.edited(); cardExpand = 0; changed(); refreshCard(); map.invalidate(); }), ui.lp(-2, -2, 4, 0, 4, 0));
        return wrap;
    }

    private void zoomIns(Store.SIns ins) {
        double[] ll = Crs.fromKey(ins.crs == null || ins.crs.isEmpty() ? store.crsKey() : ins.crs).toLatLon(ins.e, ins.n);
        map.getController().setZoom(21.0);
        map.getController().setCenter(new GeoPoint(ll[0], ll[1]));
        map.invalidate();
    }

    private void insDelete(Store.SIns ins) {
        ui.confirmDelete(ui.t("Delete block", "حذف البلوك"), ui.t("Delete this block? You can undo until the project is closed.", "حذف هذا البلوك؟ يمكن التراجع حتى إغلاق المشروع."), () -> {
            store.pushUndo(); store.inserts.remove(ins); store.edited(); clearSel(); changed(); });
    }

    /** "2 shapes, 1 point" style summary across shapes, points, texts and blocks. */
    private String selSummary() {
        int shapes = effLines().size(), pts = selPts.size(), txs = effTxts().size(), ins = selIns.size();
        List<String> parts = new ArrayList<>();
        if (shapes > 0) parts.add(shapes + ui.t(" shapes", " أشكال"));
        if (pts > 0) parts.add(pts + ui.t(" points", " نقاط"));
        if (txs > 0) parts.add(txs + ui.t(" texts", " نصوص"));
        if (ins > 0) parts.add(ins + ui.t(" blocks", " بلوكات"));
        return android.text.TextUtils.join(ui.t(", ", "، "), parts);
    }

    /** One icon cell with a tiny caption (approved Dec 9): every panel action is an icon that shows its function. */
    private LinearLayout iconCell(String ic, View custom, String caption, int color, boolean enabled, View.OnClickListener cb) { return iconCell(ic, custom, caption, color, enabled, cb, 22); }
    private LinearLayout iconCell(String ic, View custom, String caption, int color, boolean enabled, View.OnClickListener cb, int iconDp) {
        LinearLayout cell = ui.vbox(); cell.setGravity(Gravity.CENTER); cell.setPadding(ui.dp(2), ui.dp(4), ui.dp(2), ui.dp(4)); cell.setContentDescription(caption);
        View icon = custom != null ? custom : a.icon(ic, iconDp, enabled ? color : ui.sub);
        cell.addView(icon, new LinearLayout.LayoutParams(ui.dp(iconDp), ui.dp(iconDp)));   // one slot size for every cell (device feedback Dec 9)
        TextView tv = capLabel(caption, color == 0xFFD64545 ? 0xFFD64545 : ui.text); cell.addView(tv, new LinearLayout.LayoutParams(-1, -2));
        if (enabled) {
            /* the icon, the caption and the cell all carry the action, and the cell never drops below a 48dp touch target,
               so a tap anywhere on the button lands (Basem, Dec 29: the Color button only answered above itself) */
            cell.setOnClickListener(cb); icon.setOnClickListener(cb); tv.setOnClickListener(cb);
            cell.setMinimumHeight(ui.dp(48)); tv.setMinHeight(ui.dp(14));
        } else cell.setAlpha(0.45f);
        return cell;
    }
    private void toggleExpand(int k) {
        cardExpand = cardExpand == k ? 0 : k; refreshCard();
        // The card can be scrolled down when a property is tapped; the picker opens above, so bring it into view (Basem, Dec 29)
        if (cardExpand != 0 && card.getParent() instanceof android.widget.ScrollView) {
            android.widget.ScrollView sv = (android.widget.ScrollView) card.getParent();
            sv.post(() -> sv.smoothScrollTo(0, 0));
        }
    }
    /** One labeled chip for the inline pickers; the current value is highlighted. */
    private TextView chip(String label, boolean on, View.OnClickListener cb) {
        TextView ch = t(label, 13, on ? ui.onPrimary : ui.text, on);
        ch.setBackground(ui.round(on ? ui.primary : ui.card, 10)); ch.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        ch.setGravity(Gravity.CENTER); ch.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);   // the label sits centred in its tile (Basem, Dec 31)
        ch.setOnClickListener(cb); return ch;
    }
    /** Horizontal-scroll container for the variable list of imported layer names. */
    private LinearLayout chipScroll(String cd) {
        LinearLayout wrap = ui.vbox(); wrap.setBackground(ui.round(ui.chip, 12)); wrap.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6)); wrap.setContentDescription(cd);
        HorizontalScrollView hs = new HorizontalScrollView(a); hs.setHorizontalScrollBarEnabled(false); LinearLayout row = ui.hbox();
        hs.addView(row); wrap.addView(hs); return wrap;
    }
    private LinearLayout chipRowOf(LinearLayout wrap) { return (LinearLayout) ((HorizontalScrollView) wrap.getChildAt(0)).getChildAt(0); }

    private LinearLayout optionGrid(String tag) {
        LinearLayout grid = ui.vbox(); grid.setBackground(ui.round(ui.chip, 12));
        grid.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4)); grid.setContentDescription(tag);
        grid.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        return grid;
    }
    private void addOption(LinearLayout grid, int i, int columns, View cell) {
        if (i % columns == 0) grid.addView(ui.hbox(), new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = (LinearLayout) grid.getChildAt(grid.getChildCount() - 1);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
        lp.setMargins(ui.dp(2), ui.dp(2), ui.dp(2), ui.dp(2));
        row.addView(cell, lp);
    }

    /** Inline color swatches: all standard colors and any custom current ACI stay visible, without scrolling. */
    private View colorSwatchRow(final Store.SLine l, final Store.SText x) {
        final int cur = x != null ? x.color : l.color;
        LinearLayout wrap = optionGrid("inlineColor");
        swatchesInto(wrap, cur, aci -> pickColor(l, x, aci));
        return wrap;
    }
    interface IntCb { void pick(int aci); }
    /** Real color swatches (approved mockups Dec 9): the Auto tile (red/green oval + caption) then one oval per ACI color, the current one
        checked; a tap reports the ACI index. Shared by the properties card and the layer sheet so both look the same (device feedback Dec 9). */
    void swatchesInto(LinearLayout row, final int cur, final IntCb cb) {
        GradientDrawable half = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFFE03131, 0xFF2F9E44}); half.setShape(GradientDrawable.OVAL);
        // the caption under the oval is gone: the swatches line up on one row (Basem, Dec 31), Auto stays a choice
        FrameLayout auto = new FrameLayout(a); auto.setContentDescription(ui.t("Auto", "تلقائي"));
        View ad = new View(a); ad.setBackground(half); auto.addView(ad, new FrameLayout.LayoutParams(ui.dp(26), ui.dp(26), Gravity.CENTER));
        if (cur == 0) { CheckBoxView k = new CheckBoxView(a, 0, 0, Color.WHITE, 0, 0); k.setChecked(true); auto.addView(k, new FrameLayout.LayoutParams(ui.dp(16), ui.dp(16), Gravity.CENTER)); }
        auto.setMinimumHeight(ui.dp(46)); auto.setOnClickListener(v -> cb.pick(0)); addOption(row, 0, 5, auto);
        int index = 1;
        int[] sw = SWATCH;   // the presets only: a colour outside them is named in the row, never left as a lone tile (Basem, Dec 31)
        for (int s2 : sw) {
            FrameLayout f2 = new FrameLayout(a);
            GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(Aci.rgb(s2, ui.dark)); g.setStroke(ui.dp(1), s2 == 7 && ui.dark ? 0xFFADB5BD : ui.line);
            View cv = new View(a); cv.setBackground(g); f2.addView(cv, new FrameLayout.LayoutParams(ui.dp(26), ui.dp(26), Gravity.CENTER));
            if (s2 == cur) { CheckBoxView k = new CheckBoxView(a, 0, 0, (s2 == 7 || s2 == 2) ? 0xFF212529 : Color.WHITE, 0, 0); k.setChecked(true); f2.addView(k, new FrameLayout.LayoutParams(ui.dp(16), ui.dp(16), Gravity.CENTER)); }
            f2.setContentDescription("ACI " + s2);
            final int aci = s2; f2.setOnClickListener(v -> cb.pick(aci));
            f2.setMinimumHeight(ui.dp(46)); addOption(row, index++, 5, f2);   // Auto plus the nine presets: two even rows of five, nothing appended (Basem, Dec 31)
        }
    }
    private void pickColor(Store.SLine l, Store.SText x, int aci) {
        store.pushUndo(); if (x != null) { x.color = aci; x.colorRgb = 0; } else { l.color = aci; l.colorRgb = 0; }
        store.edited(); cardExpand = 0; changed(); refreshCard(); map.invalidate();
    }
    private interface TypePick { void pick(String type); }

    /** Small sample of the existing map stroke style, displayed next to its name. */
    private final class LineSample extends android.graphics.drawable.Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        LineSample(String type, int color) {
            paint.setColor(color); paint.setStrokeWidth(1.5f);
            paint.setPathEffect(Store.dashFor(type, type.equals("DASHED") ? 1.35f : 1f));
            if (type.equals("DOTTED")) paint.setStrokeCap(Paint.Cap.ROUND);
        }
        @Override public void draw(Canvas c) {
            Rect r = getBounds();
            c.save(); c.translate(r.left, r.exactCenterY()); c.scale(r.width() / 24f, ui.dp(1));
            c.drawLine(1, 0, 23, 0, paint); c.restore();
        }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private View ltypeOptions(String current, TypePick pick) {
        LinearLayout grid = optionGrid("inlineLtype");
        for (int i = 0; i < Store.LTYPES.length; i++) {
            final String type = Store.LTYPES[i]; boolean on = type.equals(current);
            String label = type.isEmpty() ? ui.t("ByLayer", "حسب الطبقة") : ltypeLabel(type);
            int color = on ? Color.WHITE : ui.text;
            LineSample sample = new LineSample(type, type.isEmpty() ? (on ? 0xBBFFFFFF : ui.sub) : color);
            TextView cell = new TextView(a) {
                @Override protected void onMeasure(int wSpec, int hSpec) {
                    int available = View.MeasureSpec.getSize(wSpec) - getPaddingLeft() - getPaddingRight() - getCompoundDrawablePadding();
                    android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
                    float preferred = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 11, dm);
                    float floor = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 10, dm);
                    Paint sizing = new Paint(getPaint()); sizing.setTextSize(preferred);
                    if (available > 0 && sizing.measureText(label) + ui.dp(12) > available) sizing.setTextSize(floor);
                    if (getTextSize() != sizing.getTextSize()) setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, sizing.getTextSize());
                    int width = Math.max(ui.dp(11), Math.min(ui.dp(28), available - (int) Math.ceil(sizing.measureText(label)) - ui.dp(1)));
                    if (sample.getBounds().width() != width) {
                        sample.setBounds(0, 0, width, ui.dp(12));
                        setCompoundDrawablesRelative(sample, null, null, null);
                    }
                    super.onMeasure(wSpec, hSpec);
                }
            };
            cell.setText(label); cell.setTextSize(11); cell.setTextColor(color); cell.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            cell.setBackground(ui.round(on ? ui.primary : ui.card, 10)); cell.setSelected(on);
            cell.setPaddingRelative(ui.dp(6), ui.dp(5), ui.dp(6), ui.dp(5)); cell.setMinimumHeight(ui.dp(38));
            sample.setBounds(0, 0, ui.dp(22), ui.dp(12)); cell.setCompoundDrawablePadding(ui.dp(3));
            cell.setCompoundDrawablesRelative(sample, null, null, null);
            cell.setOnClickListener(v -> pick.pick(type));
            addOption(grid, i, 3, cell);
        }
        return grid;
    }
    private View ltypeChipRow(final Store.SLine l) {
        return ltypeOptions(l.ltype == null ? "" : l.ltype, type -> {
            store.pushUndo(); l.ltype = type; store.edited(); cardExpand = 0; changed(); refreshCard(); map.invalidate();
        });
    }
    private View weightOptions(String defaultName, int current, IntCb pick) {
        LinearLayout grid = optionGrid("inlineWeight");
        for (int i = 0; i < Store.LWEIGHTS.length; i++) {
            final int weight = Store.LWEIGHTS[i]; boolean on = weight == current;
            String label = weight == 0 ? defaultName : String.format(Locale.US, ui.t("%.2f mm", "%.2f مم"), weight / 100.0);
            TextView cell = chip(label, on, v -> pick.pick(weight)); cell.setTextSize(11); cell.setSelected(on);
            cell.setPaddingRelative(ui.dp(3), ui.dp(5), ui.dp(3), ui.dp(5)); cell.setGravity(Gravity.CENTER); cell.setMinimumHeight(ui.dp(38));
            if (i == 0) grid.addView(cell, ui.lp(-1, -2, 2, 2, 2, 2));
            else addOption(grid, i - 1, 3, cell);
        }
        return grid;
    }
    private View weightChipRow(final Store.SLine l) {
        return weightOptions(ui.t("ByLayer", "حسب الطبقة"), l.weight, weight -> {
            store.pushUndo(); l.weight = weight; store.edited(); cardExpand = 0; changed(); refreshCard(); map.invalidate();
        });
    }
    /** Inline layer chips (approved Dec 9): assign the shape to an existing layer with one tap. */
    private View layerChipRow(final Store.SLine l) {
        Set<String> names = new TreeSet<>();
        for (Store.SLine q : store.lines) names.add(q.layer == null ? "" : q.layer);
        for (Store.SPoint p : store.points) names.add(layerOf(p));
        for (Store.SText x2 : store.texts) names.add(x2.layer == null || x2.layer.isEmpty() ? "TEXT" : x2.layer);
        LinearLayout wrap = chipScroll("inlineLayer"); LinearLayout row = chipRowOf(wrap);
        final String cur = l.layer == null ? "" : l.layer;
        for (final String nm : names) if (!nm.isEmpty()) row.addView(chip(nm, nm.equals(cur), v -> {
            store.pushUndo(); l.layer = nm; store.edited(); cardExpand = 0; changed(); refreshCard(); map.invalidate(); }), ui.lp(-2, -2, 4, 0, 4, 0));
        return wrap;
    }
    /** Zoom the map to the selected shape (approved Dec 9). */
    private void zoomShape(Store.SLine l) {
        List<GeoPoint> g = new ArrayList<>(); for (double[] d : lls(l)) g.add(new GeoPoint(d[0], d[1]));
        if (g.isEmpty()) return;
        if (g.size() == 1) { map.getController().setZoom(19.0); map.getController().setCenter(g.get(0)); }
        else { BoundingBox bb = BoundingBox.fromGeoPoints(g); map.post(() -> map.zoomToBoundingBox(bb.increaseByScale(1.3f), true)); }
    }
    private void shapeDelete(final Store.SLine l) {
        ui.confirmDelete(ui.t("Delete shape", "حذف الشكل"), ui.t("Delete this shape? You can undo until the project is closed.", "حذف الشكل؟ يمكن التراجع حتى إغلاق المشروع."), () -> { store.pushUndo(); store.lines.remove(l); store.edited(); clearSel(); changed(); });
    }
    /** The single-shape property row (approved Dec 9): color, linetype, weight, layer, zoom, delete - tidy icons with tiny captions. */
    private void shapePropRow(final Store.SLine l) {
        // One row: Properties, Zoom, Delete. Colour, linetype and lineweight live inside Properties, and the layer
        // is changed by tapping the layer value in the header (Basem, Dec 31).
        LinearLayout row = ui.hbox();
        row.addView(iconCell("properties", null, ui.t("Properties", "خصائص"), ui.primary, true, v -> { propsCard = true; propsExpand = 0; refreshCard(); }), new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(iconCell("fit", null, ui.t("Zoom", "تقريب"), ui.primary, true, v -> zoomShape(l)), new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(iconCell("trash", null, ui.t("Delete", "حذف"), 0xFFD64545, true, v -> shapeDelete(l)), new LinearLayout.LayoutParams(0, -2, 1f));
        uniformCaptions(row);
        card.addView(row, ui.lp(-1, -2, 0, 4, 0, 4));
    }
    /** The expanded inline section under the property row (approved Dec 9). */
    private void shapeExpandSection(Store.SLine l) {
        if (cardExpand == 1) card.addView(colorSwatchRow(l, null), ui.lp(-1, -2, 0, 4, 0, 0));
        else if (cardExpand == 2) card.addView(ltypeChipRow(l), ui.lp(-1, -2, 0, 4, 0, 0));
        else if (cardExpand == 3) card.addView(weightChipRow(l), ui.lp(-1, -2, 0, 4, 0, 0));
        else if (cardExpand == 4) card.addView(layerChipRow(l), ui.lp(-1, -2, 0, 4, 0, 0));
        else if (cardExpand == 5) {   // خصائص: colour, linetype and lineweight together (Basem, Dec 31)
            card.addView(propsCaption(ui.t("Color", "اللون")));
            card.addView(colorSwatchRow(l, null), ui.lp(-1, -2, 0, 2, 0, 6));
            card.addView(propsCaption(ui.t("Linetype", "نوع الخط")));
            card.addView(ltypeChipRow(l), ui.lp(-1, -2, 0, 2, 0, 6));
            card.addView(propsCaption(ui.t("Lineweight", "السماكة")));
            card.addView(weightChipRow(l), ui.lp(-1, -2, 0, 0, 0, 4));
        }
    }
    private TextView propsCaption(String s) { TextView t = t(s, 12, ui.sub, false); t.setPaddingRelative(0, ui.dp(6), 0, ui.dp(2)); return t; }
    /** The Properties card: a second card holding colour, linetype and lineweight, each opening its list under it,
        and a back control that returns to the shape card (Basem, Dec 31). */
    private void propsCardView(final Store.SLine l) {
        setCardVisibility(View.VISIBLE);
        LinearLayout h = ui.hbox(); h.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = t(ui.ar ? "\u2192" : "\u2190", 22, ui.text, true); back.setContentDescription("properties-back");
        back.setOnClickListener(v -> closePropsCard());
        h.addView(back, new LinearLayout.LayoutParams(ui.dp(32), ui.dp(32)));
        TextView tt = t(ui.t("Properties", "خصائص"), 16, ui.text, true); tt.setPaddingRelative(ui.dp(6), 0, 0, 0);
        h.addView(tt, new LinearLayout.LayoutParams(0, -2, 1f));
        h.setPaddingRelative(0, 0, ui.dp(30), 0); card.addView(h);
        String type = l.isCircle() ? ui.t("Circle", "دائرة") : l.isArc() ? ui.t("Arc", "منحنى") : l.isCloud() ? ui.t("Revision cloud", "سحابة مراجعة") : l.isLeader() ? ui.t("Leader", "خط إشارة") : l.closed ? ui.t("Area shape", "شكل مغلق") : l.pts.size() > 2 ? ui.t("Polyline", "بولي لاين") : ui.t("Line", "خط");
        card.addView(t(type, 12, ui.sub, false), ui.lp(-1, -2, 0, 2, 0, 6));
        String lt = l.ltype == null || l.ltype.isEmpty() ? ui.t("ByLayer", "حسب الطبقة") : ltypeLabel(l.ltype);
        String wt = l.weight == 0 ? ui.t("ByLayer", "حسب الطبقة") : String.format(Locale.US, ui.t("%.2f mm", "%.2f مم"), l.weight / 100.0);
        propsRow(1, ui.t("Color", "اللون"), null, colorName(l.color), colorSwatchRow(l, null));   // the name reads like the other two rows (Basem, Dec 31)
        propsRow(2, ui.t("Linetype", "نوع الخط"), null, lt, ltypeChipRow(l));
        propsRow(3, ui.t("Lineweight", "السماكة"), null, wt, weightChipRow(l));
    }
    /** The ACI colour in words, so the colour row reads like the other two (Basem, Dec 31). */
    String colorName(int aci) {
        switch (aci) {
            case 0: return ui.t("Auto", "تلقائي");
            case 1: return ui.t("Red", "أحمر");
            case 2: return ui.t("Yellow", "أصفر");
            case 3: return ui.t("Green", "أخضر");
            case 4: return ui.t("Cyan", "سماوي");
            case 5: return ui.t("Blue", "أزرق");
            case 6: return ui.t("Magenta", "أرجواني");
            case 7: return ui.t("White", "أبيض");
            case 8: return ui.t("Grey", "رمادي");
            case 9: return ui.t("Light grey", "رمادي فاتح");
            case 30: return ui.t("Orange", "برتقالي");
            default: break;
        }
        if (aci > 255) return ui.t("ByLayer", "حسب الطبقة");
        // any other ACI (or a true colour) is named by its own hue, so the row always reads a colour (Basem, Dec 31)
        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(Aci.rgb(aci, ui.dark) | 0xFF000000, hsv);
        String base;
        float h = hsv[0], sat = hsv[1], val = hsv[2];
        if (val < 0.20f) base = ui.t("Black", "أسود");
        else if (sat < 0.12f) base = val > 0.85f ? ui.t("White", "أبيض") : ui.t("Grey", "رمادي");
        else if (h < 15f || h >= 345f) base = ui.t("Red", "أحمر");
        else if (h < 40f) base = ui.t("Brown", "بني");
        else if (h < 70f) base = ui.t("Yellow", "أصفر");
        else if (h < 165f) base = ui.t("Green", "أخضر");
        else if (h < 195f) base = ui.t("Cyan", "سماوي");
        else if (h < 255f) base = ui.t("Blue", "أزرق");
        else if (h < 295f) base = ui.t("Purple", "بنفسجي");
        else base = ui.t("Magenta", "أرجواني");
        if (val < 0.45f && sat >= 0.12f) base = ui.t("Dark ", "غامق ") + base;
        else if (sat < 0.35f && val > 0.72f) base = ui.t("Light ", "فاتح ") + base;
        return base;
    }
    /** Every part of a row carries the action - the row, its label, its value and its chevron - so a finger anywhere on
        it lands (Basem, Dec 29: a cell that only answered above itself; Dec 31: the layer value and the rows not opening). */
    void armRow(final View row, final Runnable act) {
        View.OnClickListener hit = v -> act.run();
        row.setOnClickListener(hit);
        if (row instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) row;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                c.setOnClickListener(hit);
                if (c instanceof android.view.ViewGroup) {
                    android.view.ViewGroup cc = (android.view.ViewGroup) c;
                    for (int j = 0; j < cc.getChildCount(); j++) cc.getChildAt(j).setOnClickListener(hit);
                }
            }
        }
    }
    private void propsRow(final int k, String label, View glyph, String value, View list) {
        LinearLayout r = ui.hbox(); r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(ui.dp(8), ui.dp(10), ui.dp(8), ui.dp(10));
        r.setBackground(ui.round(propsExpand == k ? ui.chip : 0x00000000, 12));
        if (glyph != null) r.addView(glyph, new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
        TextView lab = t(label, 14, ui.text, true); lab.setPaddingRelative(ui.dp(10), 0, 0, 0);
        r.addView(lab, new LinearLayout.LayoutParams(0, -2, 1f));
        if (value != null && !value.isEmpty()) r.addView(t(value, 13, ui.sub, false));
        TextView chev = t(ui.ar ? "\u2039" : "\u203a", 18, ui.sub, false);
        chev.setGravity(Gravity.CENTER); chev.setIncludeFontPadding(false);   // the arrow sits on the same line as its value (Basem, Dec 31)
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ui.dp(20), ui.dp(22));
        clp.setMarginStart(ui.dp(6));   // a small gap between the value and its arrow (Basem, Dec 31)
        r.addView(chev, clp);
        final Runnable act = () -> { propsExpand = propsExpand == k ? 0 : k; refreshCard(); if (cardScroll != null) cardScroll.scrollTo(0, 0); };
        armRow(r, act);
        card.addView(r, ui.lp(-1, -2, 0, 2, 0, 2));
        if (propsExpand == k) card.addView(list, ui.lp(-1, -2, 0, 2, 0, 6));
    }
    void closePropsCard() { propsCard = false; propsExpand = 0; refreshCard(); }
    /** Text card icon row (approved mockup selpanel25, Dec 10): color (inline), edit, move, copy - Move beside Copy; Delete lives in the action row. */
    private void textPropRow(final Store.SText x) {
        LinearLayout row = ui.hbox();
        row.addView(iconCell(null, colorDot(Aci.textColor(x, ui.dark, 0xFF1B2733), null), ui.t("Color", "اللون"), ui.primary, true, v -> toggleExpand(1)), new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(iconCell("edit", null, ui.t("Edit", "تعديل"), ui.primary, true, v -> textDialog(x)), new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(iconCell("move", null, ui.t("Move", "تحريك"), ui.primary, true, v -> multiMoveDialog(false)), new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(iconCell("copy", null, ui.t("Copy", "نسخ"), ui.primary, true, v -> multiMoveDialog(true)), new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(row, ui.lp(-1, -2, 0, 8, 0, 0));
    }

    /** The selection action row (approved Dec 9): compact function icons with tiny captions. A multi set gets Measure/Copy/Move/Layer/Delete/Clear;
        for a single shape or text the property row already carries Layer and Delete, so they are not duplicated here. */
    private void selActionRows() {
        boolean multi = selTotal() > 0;
        boolean singleText = !multi && selKind == 2;
        boolean singleShape = !multi && selKind == 1 && selIdx >= 0 && selIdx < store.lines.size();
        List<LinearLayout> cells = new ArrayList<>();
        if (singleShape) {   // the shape's own actions lead (approved Dec 10): Offset joins here, Measure drops out - its length is already in the readouts
            final Store.SLine sl = store.lines.get(selIdx);
            cells.add(iconCell("profile", null, ui.t("Profile", "مقطع"), ui.primary, true, v -> elevSheet(sl)));
            if (sl.isPlain()) cells.add(iconCell("v2pts", null, ui.t("Vertices as points", "الرؤوس كنقاط"), ui.primary, true, v -> verticesAsPoints(sl)));
            cells.add(iconCell("edit", null, ui.t("Edit", "تعديل"), ui.primary, true, v -> editSheet()));
            if (!sl.isCloud() && !sl.isLeader()) cells.add(iconCell("offset", null, ui.t("Offset", "إزاحة"), ui.primary, true, v -> offsetDialog(sl)));   // same dialog as the Edit menu (approved Dec 10: ضيف الاوفست)
        }
        boolean canMeasure = !effLines().isEmpty();
        boolean canCopy = canMeasure || !effTxts().isEmpty() || !selIns.isEmpty();   // points are not copied
        if (!singleShape) cells.add(iconCell("ruler", null, ui.t("Measure", "قياس"), ui.primary, canMeasure, v -> multiMeasureSheet()));   // a single shape already shows its length/area in the card
        if (!singleText) {   // single text: Move and Copy already sit beside each other in its property row (approved Dec 10)
            cells.add(iconCell("copy", null, ui.t("Copy", "نسخ"), ui.primary, canCopy, v -> multiMoveDialog(true)));
            cells.add(iconCell("move", null, ui.t("Move", "تحريك"), ui.primary, true, v -> multiMoveDialog(false)));
        }
        if (multi) {   // CAD actions that belong to a set of shapes (Basem, Dec 29)
            cells.add(iconCell("join", null, ui.t("Join", "دمج"), ui.primary, effLines().size() >= 1, v -> joinSelected()));   // one nearly-closed line can be closed on its own (Basem, Dec 31)
            cells.add(iconCell("explode", null, ui.t("Explode", "تفكيك"), ui.primary, selIdx >= 0 && selIdx < store.lines.size(), v -> explodeSelected()));
        }
        cells.add(iconCell("sims", null, ui.t("Select similar", "تحديد المشابه"), ui.primary, true, v -> selectSimilar()));
        if (multi || singleText) {   // single shape: Layer and Delete live in the property rows - never duplicated (approved Dec 9)
            if (multi) cells.add(iconCell("layers", null, ui.t("Layer", "الطبقة"), ui.primary, true, v -> multiLayerDialog()));
            if (multi && canMeasure) cells.add(iconCell("properties", null, ui.t("Properties", "خصائص"), ui.primary, true, v -> linePropertiesSheet()));
            cells.add(iconCell("trash", null, ui.t("Delete", "حذف"), 0xFFD64545, true, v -> multiDelete()));
        }
        cells.add(iconCell("x", null, ui.t("Clear", "إلغاء"), ui.primary, true, v -> clearSel()));
        if (singleShape) {   // confirmed divider between the property rows and the edit tools (his green markup, Dec 10)
            View div = new View(a); div.setBackgroundColor(ui.dark ? 0x59FFFFFF : ui.line);
            LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, ui.dp(1)); dp.setMargins(0, ui.dp(4), 0, ui.dp(4));
            card.addView(div, dp);
        }
        for (int i = 0; i < cells.size(); i += 4) {   // four per row, whole-word captions (approved Dec 10: ٨ ادوات ٤ فى كل صف)
            LinearLayout row = ui.hbox();
            for (int j = i; j < Math.min(i + 4, cells.size()); j++) row.addView(cells.get(j), new LinearLayout.LayoutParams(0, -2, 1f));
            uniformCaptions(row);
            card.addView(row, ui.lp(-1, -2, 0, 4, 0, 0));
        }
    }

    /** Select similar (approved Dec 10): every element of the same type on the same layer as the current selection
        (blocks: same block name). Works for points, shapes, texts and blocks; reports how many were added. */
    private void selectSimilar() {
        java.util.Set<String> ll = new java.util.HashSet<>(), pl = new java.util.HashSet<>(), tl = new java.util.HashSet<>(), in = new java.util.HashSet<>();
        for (int i : effLines()) ll.add(store.lines.get(i).layer == null ? "" : store.lines.get(i).layer);
        for (int i : selPts) pl.add(store.points.get(i).layer == null ? "" : store.points.get(i).layer);
        for (int i : effTxts()) tl.add(store.texts.get(i).layer == null ? "" : store.texts.get(i).layer);
        for (int i : selIns) in.add(store.inserts.get(i).name);
        if (ll.isEmpty() && pl.isEmpty() && tl.isEmpty() && in.isEmpty()) return;
        int before = selTotal() + (selKind != 0 && selIdx >= 0 ? 1 : 0);
        if (!ll.isEmpty()) for (int i = 0; i < store.lines.size(); i++) { String y = store.lines.get(i).layer; if (ll.contains(y == null ? "" : y) && !selSet.contains(i) && !(selKind == 1 && i == selIdx)) selSet.add(i); }
        if (a.projectPointsVisible() && !pl.isEmpty()) for (int i = 0; i < store.points.size(); i++) { String y = store.points.get(i).layer; if (pl.contains(y == null ? "" : y) && !selPts.contains(i)) selPts.add(i); }
        if (!tl.isEmpty()) for (int i = 0; i < store.texts.size(); i++) { String y = store.texts.get(i).layer; if (tl.contains(y == null ? "" : y) && !selTxts.contains(i) && !(selKind == 2 && i == selIdx)) selTxts.add(i); }
        if (!in.isEmpty()) for (int i = 0; i < store.inserts.size(); i++) { if (in.contains(store.inserts.get(i).name) && !selIns.contains(i)) selIns.add(i); }
        if (selKind == 1 && selIdx >= 0 && !selSet.contains(selIdx)) selSet.add(selIdx);   // the tapped shape stays in the selection and keeps its mark (Basem, Dec 10: الشكل اللي ضغط عليه لازم يتظلل)
        if (selKind == 2 && selIdx >= 0 && !selTxts.contains(selIdx)) selTxts.add(selIdx);
        if (selTotal() > 0) { selKind = 1; selIdx = selSet.isEmpty() ? -1 : selSet.get(0); }   // any set renders as the multi card (same as box select)
        int after = selTotal();
        Toast.makeText(a, ui.t("Select similar: ", "تحديد المشابه: ") + Math.max(0, after - before) + ui.t(" added, ", " أُضيف، ") + after + ui.t(" total", " إجمالي"), Toast.LENGTH_SHORT).show();
        refreshBar(); refreshCard(); map.invalidate();
    }

    /** Offset one lat/lon by meters; returns the new lat/lon. */
    private double[] moveLl(double lat, double lon, double e, double n) { List<double[]> in = new ArrayList<>(); in.add(new double[]{lat, lon}); return Geo.move(in, e, n).get(0); }
    private Store.SText copyText(Store.SText t0, double e, double n) { Store.SText cp = new Store.SText(); cp.crs = t0.crs; cp.layer = t0.layer; cp.text = t0.text; cp.h = t0.h; cp.color = t0.color; cp.colorRgb = t0.colorRgb; double[] g = moveLl(t0.latLon()[0], t0.latLon()[1], e, n); double[] en = Crs.fromKey(t0.crs).fromLatLon(g[0], g[1]); cp.e = en[0]; cp.n = en[1]; return cp; }
    private Store.SIns copyIns(Store.SIns s0, double e, double n) { Store.SIns cp = new Store.SIns(); cp.name = s0.name; cp.crs = s0.crs; cp.sx = s0.sx; cp.sy = s0.sy; cp.rot = s0.rot; double[] ll = Crs.fromKey(s0.crs).toLatLon(s0.e, s0.n); double[] g = moveLl(ll[0], ll[1], e, n); double[] en = Crs.fromKey(s0.crs).fromLatLon(g[0], g[1]); cp.e = en[0]; cp.n = en[1]; return cp; }

    /** Measure the selected shapes: one row per shape in selection order plus totals (approved mockup, Dec 9). */
    private void multiMeasureSheet() {
        LinearLayout b = ui.vbox(); double totLen = 0, totArea = 0; int k = 1;
        for (int i : effLines()) {
            if (i < 0 || i >= store.lines.size()) continue;
            Store.SLine l = store.lines.get(i);
            double len; double area = -1;
            if (l.isCircle()) { len = 2 * Math.PI * l.param; area = Math.PI * l.param * l.param; }
            else if (l.isArc() && l.pts.size() >= 3) { double[] A = l.pts.get(0), M = l.pts.get(1), B = l.pts.get(2); len = DrawGeo.arcLength(A[0], A[1], M[0], M[1], B[0], B[1]); }
            else if (l.isCloud()) { len = Geo.length(cloudPath(l), true); }
            else { len = Geo.length(lls(l), l.closed); if (l.closed) area = Geo.area(lls(l)); }
            totLen += len; if (area > 0) totArea += area;
            String row = ui.t("Shape ", "شكل ") + (k++) + ":  " + (l.closed || l.isCircle() || l.isCloud() ? ui.t("Perimeter ", "المحيط ") : ui.t("Length ", "الطول ")) + a.fmtDist(len);
            if (area > 0) row += "  ·  " + ui.t("Area ", "المساحة ") + Geo.fmt(area) + ui.t(" m²", " م²");
            b.addView(ui.label(row, 14, ui.text, false), ui.lp(-1, -2, 0, 3, 0, 3));
        }
        b.addView(ui.divider());
        b.addView(ui.label(ui.t("Total lengths ", "إجمالي الأطوال ") + a.fmtDist(totLen), 15, ui.primaryInk, true), ui.lp(-1, -2, 0, 6, 0, 2));
        if (totArea > 0) b.addView(ui.label(ui.t("Total areas ", "إجمالي المساحات ") + Geo.fmt(totArea) + ui.t(" m²", " م²"), 15, ui.primaryInk, true), ui.lp(-1, -2, 0, 2, 0, 6));
        a.sheet(ui.t("Measure selection", "قياس التحديد"), null, b, null, null);
    }

    /** Copy or move the whole selection by a typed distance (one undo step). */
    private void multiMoveDialog(final boolean copy) {
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        EditText de = a.edit(ui.t("East (m, negative = west)", "شرق (م، سالب = غرب)"), true), dn = a.edit(ui.t("North (m, negative = south)", "شمال (م، سالب = جنوب)"), true); de.setText("0"); dn.setText("0");
        box.addView(de); box.addView(dn);
        android.app.AlertDialog.Builder mb = ui.dlg(a).setTitle(copy ? ui.t("Copy selection", "نسخ التحديد") : ui.t("Move selection", "تحريك التحديد")).setView(box).setPositiveButton(ui.t("OK", "حسنًا"), (d, w) -> {
            try { double e = Double.parseDouble(de.getText().toString()), n = Double.parseDouble(dn.getText().toString());
                if (!Double.isFinite(e) || !Double.isFinite(n)) throw new NumberFormatException();
                store.pushUndo();
                List<Integer> eff = effLines();
                if (copy) {
                    List<Store.SLine> made = new ArrayList<>();
                    for (int i : eff) { Store.SLine l = store.lines.get(i); Store.SLine cp = cloneLine(l); writeBack(cp, Geo.move(lls(l), e, n)); made.add(cp); }
                    store.lines.addAll(made);
                    for (int i : effTxts()) store.texts.add(copyText(store.texts.get(i), e, n));
                    for (int i : selIns) store.inserts.add(copyIns(store.inserts.get(i), e, n));
                    clearSel();
                } else {
                    for (int i : eff) { Store.SLine l = store.lines.get(i); writeBack(l, Geo.move(lls(l), e, n)); }
                    for (int i : effTxts()) { Store.SText t0 = store.texts.get(i); double[] g = moveLl(t0.latLon()[0], t0.latLon()[1], e, n); double[] en = Crs.fromKey(t0.crs).fromLatLon(g[0], g[1]); t0.e = en[0]; t0.n = en[1]; }
                    for (int i : selPts) { Store.SPoint p = store.points.get(i); double[] g = moveLl(p.latLon()[0], p.latLon()[1], e, n); double[] en = Crs.fromKey(p.crs).fromLatLon(g[0], g[1]); p.e = en[0]; p.n = en[1]; }
                    for (int i : selIns) { Store.SIns s0 = store.inserts.get(i); double[] ll = Crs.fromKey(s0.crs).toLatLon(s0.e, s0.n); double[] g = moveLl(ll[0], ll[1], e, n); double[] en = Crs.fromKey(s0.crs).fromLatLon(g[0], g[1]); s0.e = en[0]; s0.n = en[1]; }
                }
                store.edited(); changed();
            } catch (Exception ex) { Toast.makeText(a, ui.t("Invalid values", "قيم غير صحيحة"), Toast.LENGTH_SHORT).show(); }
        }).setNegativeButton(ui.t("Cancel", "إلغاء"), null);
        if (!copy) mb.setNeutralButton(ui.t("To map center", "إلى وسط الخريطة"), (d, w) -> moveSelectionToCenter());   // the old Move here, folded in (approved Dec 10)
        mb.show();
    }

    /** Move the whole selection so its centroid lands on the current map centre (one undo step). */
    private void moveSelectionToCenter() {
        double[] c = toCrs(center()); double sx = 0, sy = 0; int n = 0;
        for (int i : effLines()) for (double[] p : store.lines.get(i).pts) { sx += p[0]; sy += p[1]; n++; }
        for (int i : effTxts()) { sx += store.texts.get(i).e; sy += store.texts.get(i).n; n++; }
        for (int i : selPts) { sx += store.points.get(i).e; sy += store.points.get(i).n; n++; }
        for (int i : selIns) { sx += store.inserts.get(i).e; sy += store.inserts.get(i).n; n++; }
        if (n == 0) return;
        double de = c[0] - sx / n, dn = c[1] - sy / n;
        store.pushUndo();
        for (int i : effLines()) { Store.SLine l = store.lines.get(i); writeBack(l, Geo.move(lls(l), de, dn)); }
        for (int i : effTxts()) { Store.SText t0 = store.texts.get(i); t0.e += de; t0.n += dn; }
        for (int i : selPts) { Store.SPoint p = store.points.get(i); p.e += de; p.n += dn; }
        for (int i : selIns) { Store.SIns s0 = store.inserts.get(i); s0.e += de; s0.n += dn; }
        store.edited(); changed();
    }

    /** A modal draft: null means keep the field exactly as stored, not Auto/ByLayer. */
    private final class BatchLineStyle {
        Integer color, weight;
        String type;
        boolean changes(Store.SLine l) {
            return (color != null && (l.color != color || l.colorRgb != 0))
                    || (weight != null && l.weight != weight) || (type != null && !type.equals(l.ltype));
        }
        void write(Store.SLine l) {
            if (color != null) { l.color = color; l.colorRgb = 0; }
            if (weight != null) l.weight = weight;
            if (type != null) l.ltype = type;
        }
    }

    private void linePropertiesSheet() {
        final List<Store.SLine> targets = new ArrayList<>();
        for (int i : new LinkedHashSet<>(effLines())) {
            if (i >= 0 && i < store.lines.size()) targets.add(store.lines.get(i));
        }
        if (targets.isEmpty()) return;
        final String project = store.currentId();
        BatchLineStyle style = new BatchLineStyle();
        Dialog dialog = new Dialog(a); dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = ui.vbox(); box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        box.setBackground(ui.round(ui.card, 18)); box.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(14));
        View grip = new View(a); grip.setBackground(ui.round(ui.line, 2));
        LinearLayout.LayoutParams gripLp = ui.lp(ui.dp(38), ui.dp(3), 0, 0, 0, 8);
        gripLp.gravity = Gravity.CENTER_HORIZONTAL; box.addView(grip, gripLp);
        LinearLayout content = ui.vbox(); ScrollView scroll = new ScrollView(a); scroll.setFillViewport(false);
        scroll.addView(content, new FrameLayout.LayoutParams(-1, -2));
        box.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1f));
        Button cancel = btn(ui.t("Cancel", "إلغاء"), false, v -> dialog.dismiss());
        Button apply = btn(ui.t("Apply", "تطبيق"), true, v -> {
            // Guard against a project/undo reload replacing entities while the editor was open.
            Set<Store.SLine> live = Collections.newSetFromMap(new IdentityHashMap<>());
            live.addAll(store.lines);
            if (!Objects.equals(project, store.currentId()) || !live.containsAll(targets)) {
                dialog.dismiss(); Toast.makeText(a, ui.t("Selection changed. Select the lines again.", "تغيّر التحديد. حدّد الخطوط مرة أخرى."), Toast.LENGTH_SHORT).show(); return;
            }
            boolean hasChange = false;
            for (Store.SLine l : targets) if (style.changes(l)) { hasChange = true; break; }
            dialog.dismiss(); if (!hasChange) return;
            store.pushUndo(); for (Store.SLine l : targets) style.write(l);
            store.edited(); clearSel(); changed();
        });
        apply.setTag("batch-apply"); cancel.setTag("batch-cancel");
        actionRow(box, 48, 8, apply, cancel);   // primary first (start side), wrap height (Basem, Dec 12)
        int[] expanded = {-1};
        Runnable render = new Runnable() { @Override public void run() {
            content.removeAllViews();
            content.addView(t(ui.t("Line properties", "خصائص الخطوط"), 20, ui.text, true));
            content.addView(t(ui.t("Only selected lines will change: ", "يقتصر التعديل على الخطوط المحددة: ") + targets.size(), 13, ui.sub, false), ui.lp(-1, -2, 0, 4, 0, 7));
            String keep = ui.t("No change", "بدون تغيير"), byLayer = ui.t("ByLayer", "حسب الطبقة");
            String color = style.color == null ? keep : style.color == 0 ? ui.t("Auto", "تلقائي") : "ACI " + style.color;
            String weight = style.weight == null ? keep : style.weight == 0 ? byLayer : String.format(Locale.US, ui.t("%.2f mm", "%.2f مم"), style.weight / 100.0);
            String type = style.type == null ? keep : style.type.isEmpty() ? byLayer : ltypeLabel(style.type);
            String[] labels = {ui.t("Color", "اللون"), ui.t("Lineweight", "السماكة"), ui.t("Linetype", "نوع الخط")};
            String[] values = {color, weight, type};
            for (int i = 0; i < 3; i++) {
                final int k = i;
                LinearLayout row = ui.hbox(); row.setTag("batch-field-" + i); row.setMinimumHeight(ui.dp(44));
                row.setBackground(ui.round(ui.chip, 10)); row.setPaddingRelative(ui.dp(10), 0, ui.dp(8), 0);
                row.addView(t(labels[i], 14, ui.text, false), new LinearLayout.LayoutParams(0, -2, 1f));
                TextView val = t(values[i], 13, values[i].equals(keep) ? ui.sub : ui.primary, !values[i].equals(keep));
                row.addView(val); row.addView(t(expanded[0] == i ? "  ▴" : "  ▾", 13, ui.sub, false));
                row.setContentDescription(labels[i] + ": " + values[i]);
                row.setOnClickListener(v -> { expanded[0] = expanded[0] == k ? -1 : k; run(); if (expanded[0] == k) scroll.post(() -> { View next = content.findViewWithTag("batch-options"); if (next != null) scroll.smoothScrollTo(0, Math.max(0, next.getTop() - ui.dp(48))); }); });
                content.addView(row, ui.lp(-1, -2, 0, 3, 0, 3));
                if (expanded[0] != i) continue;
                LinearLayout options = ui.vbox(); options.setTag("batch-options");
                TextView keepBtn = chip(keep, values[i].equals(keep), v -> {
                    if (k == 0) style.color = null; else if (k == 1) style.weight = null; else style.type = null;
                    expanded[0] = -1; run();
                });
                keepBtn.setTag("batch-keep"); options.addView(keepBtn, ui.lp(-1, -2, 0, 0, 0, 3));
                if (i == 0) {
                    LinearLayout sw = optionGrid("batchColor");
                    swatchesInto(sw, style.color == null ? -1 : style.color, aci -> { style.color = aci; expanded[0] = -1; run(); });
                    options.addView(sw);
                } else if (i == 1) options.addView(weightOptions(byLayer, style.weight == null ? -1 : style.weight, w -> { style.weight = w; expanded[0] = -1; run(); }));
                else options.addView(ltypeOptions(style.type, ty -> { style.type = ty; expanded[0] = -1; run(); }));
                content.addView(options, ui.lp(-1, -2, 0, 3, 0, 3));
            }
            // The sample represents explicit draft values only; no fictitious color/ByLayer value for a mixed set.
            boolean explicitColor = style.color != null && style.color > 0;
            boolean explicitWeight = style.weight != null && style.weight > 0;
            boolean explicitType = style.type != null && !style.type.isEmpty();
            if (explicitColor || explicitWeight || explicitType) {
                LinearLayout sample = ui.hbox(); sample.setBackground(ui.round(ui.card, 8));
                sample.addView(t(explicitColor ? ui.t("Line sample", "عينة الخط") : explicitType && explicitWeight ? ui.t("Pattern and weight", "عينة النوع والسماكة")
                        : explicitType ? ui.t("Pattern sample", "عينة نوع الخط") : ui.t("Weight sample", "عينة السماكة"), 12, ui.sub, false), new LinearLayout.LayoutParams(-2, -2));
                View stroke = new View(a) {
                    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                    @Override protected void onDraw(Canvas c) {
                        p.setColor(explicitColor ? Aci.rgb(style.color, ui.dark) : ui.sub);
                        float width = explicitWeight ? 2 + style.weight / 35f : 1.6f;
                        p.setStrokeWidth(ui.dp(width));
                        p.setPathEffect(explicitType ? Store.dashFor(style.type, ui.dp(1.5f)) : null);
                        c.drawLine(ui.dp(10), getHeight()/2f, getWidth()-ui.dp(10), getHeight()/2f, p);
                    }
                };
                sample.addView(stroke, new LinearLayout.LayoutParams(0, ui.dp(32), 1f));
                content.addView(sample, ui.lp(-1, -2, 0, 4, 0, 1));
            }
            content.addView(t(ui.t("Only fields you change will be applied.", "تُطبّق التغييرات على الخصائص التي تعدّلها فقط."), 12, ui.sub, false), ui.lp(-1, -2, 0, 5, 0, 0));
            boolean canApply = false;
            for (Store.SLine l : targets) if (style.changes(l)) { canApply = true; break; }
            apply.setEnabled(canApply); apply.setAlpha(canApply ? 1f : 0.52f);
        }};
        render.run(); dialog.setContentView(box); dialog.show();
        Window w = dialog.getWindow(); w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        w.setLayout(Math.min(a.getResources().getDisplayMetrics().widthPixels - ui.dp(16), ui.dp(440)), -2);
        w.setDimAmount(0.32f);
    }

    /** Tap a layer value on a card: choose that object's layer from the drawing's layers, or type a new one (Basem, Dec 31). */
    void pickLayer(final String current, final java.util.function.Consumer<String> apply) {
        java.util.TreeSet<String> set = new java.util.TreeSet<>();
        for (Store.SLayer d : store.layers) if (d.name != null && !d.name.isEmpty()) set.add(d.name);
        for (Store.SLine q : store.lines) if (q.layer != null && !q.layer.isEmpty()) set.add(q.layer);
        for (Store.SPoint q : store.points) if (q.layer != null && !q.layer.isEmpty()) set.add(q.layer);
        final String[] names = set.toArray(new String[0]);
        if (names.length == 0) { newLayerName(current, apply); return; }
        ui.dlg(a).setTitle(ui.t("Change layer", "تغيير الطبقة"))
            .setItems(names, (d, w) -> { store.pushUndo(); apply.accept(names[w]); store.edited(); cardExpand = 0; changed(); refreshCard(); map.invalidate(); })
            .setNeutralButton(ui.t("New layer", "طبقة جديدة"), (d, w) -> newLayerName(current, apply))
            .setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }
    private void newLayerName(final String current, final java.util.function.Consumer<String> apply) {
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        EditText le = a.edit(ui.t("Layer name", "اسم الطبقة"), false); le.setText(current == null ? "" : current); box.addView(le);
        ui.dlg(a).setTitle(ui.t("Change layer", "تغيير الطبقة")).setView(box).setPositiveButton(ui.t("Apply", "تطبيق"), (d, w) -> {
            store.pushUndo(); apply.accept(le.getText().toString()); store.edited(); cardExpand = 0; changed(); refreshCard(); map.invalidate();
        }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }

    private void multiLayerDialog() {
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        EditText le = a.edit(ui.t("Layer name", "اسم الطبقة"), false); box.addView(le);
        ui.dlg(a).setTitle(ui.t("Change layer", "تغيير الطبقة")).setView(box).setPositiveButton(ui.t("Apply", "تطبيق"), (d, w) -> {
            store.pushUndo();
            for (int i : effLines()) store.lines.get(i).layer = le.getText().toString();
            for (int i : effTxts()) store.texts.get(i).layer = le.getText().toString();
            for (int i : selPts) store.points.get(i).layer = le.getText().toString();
            store.edited(); changed(); refreshCard(); map.invalidate();
        }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }

    /** Delete the whole selection: red confirm, one undo restores all (approved Dec 9). */
    private void multiDelete() {
        ui.dlg(a).setTitle(ui.t("Delete selection?", "حذف التحديد؟")).setMessage(selSummary() + ui.t(" will be deleted", " ستحذف"))
            .setPositiveButton(ui.t("Delete", "حذف"), (d, w) -> {
                store.pushUndo();
                List<Store.SLine> gone = new ArrayList<>(); for (int i : effLines()) gone.add(store.lines.get(i)); store.lines.removeAll(gone);
                List<Store.SText> tgone = new ArrayList<>(); for (int i : effTxts()) tgone.add(store.texts.get(i)); store.texts.removeAll(tgone);
                List<Store.SPoint> pgone = new ArrayList<>(); for (int i : selPts) pgone.add(store.points.get(i)); store.points.removeAll(pgone); a.pointsRemoved(selPts);
                List<Store.SIns> igone = new ArrayList<>(); for (int i : selIns) igone.add(store.inserts.get(i)); store.inserts.removeAll(igone);
                clearSel(); store.edited(); changed();
            }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }

    // ------------------------------------------------------------ select
    private final android.graphics.Paint tpick = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    /** Screen bbox of a placed block instance, same transform as drawIns (scale, then CCW rotation about the insert point).
        Top-level members only; the insert point itself always counts. Null when the definition is missing. */
    /** A block instance is selectable only while some part of it is actually drawn (hidden-layer guard, his "ضيفها" Dec 10):
        the def must exist and at least one member or nested instance must sit on a non-hidden layer. Mirrors drawIns. */
    boolean insVisible(Store.SIns ins) { return insVisible(ins, 0, new java.util.HashSet<String>()); }
    private boolean insVisible(Store.SIns ins, int depth, java.util.Set<String> guard) {
        if (ins == null || ins.name == null || depth > 8 || !guard.add(ins.name)) return false;
        try {
            Store.SBlk bk = store.blockDef(ins.name);
            if (bk == null) return false;   // a def-less insert draws nothing: not selectable
            if (ins.layer != null && !ins.layer.isEmpty() && store.hidden.contains(ins.layer)) return false;   // the placement's own layer hides the whole block (Basem, Dec 29)
            for (Store.SLine ml : bk.members) if (!store.hidden.contains(ml.layer == null ? "" : ml.layer)) return true;   // any visible member keeps the whole block selectable
            for (Store.SIns ni : bk.inserts) if (insVisible(ni, depth + 1, guard)) return true;
            return false;
        } finally { guard.remove(ins.name); }
    }

    float[] insScreenBounds(Store.SIns ins, Projection pr) {
        Store.SBlk bk = store.blockDef(ins.name); if (bk == null) return null;
        Crs ic = ins.crs == null || ins.crs.isEmpty() ? Crs.fromKey(bk.members.isEmpty() ? "GEO" : bk.members.get(0).crs) : Crs.fromKey(ins.crs);
        double ca = Math.cos(Math.toRadians(ins.rot)), sa = Math.sin(Math.toRadians(ins.rot));
        Point tp = new Point();
        double[] q0 = ic.toLatLon(ins.e, ins.n); pr.toPixels(new GeoPoint(q0[0], q0[1]), tp);
        float l = tp.x, t = tp.y, r = tp.x, b = tp.y;
        for (Store.SLine ml : bk.members) {
            for (double[] d : ml.pts) {
                double dx = d[0] * ins.sx, dy = d[1] * ins.sy;
                double[] ll2 = ic.toLatLon(ins.e + dx * ca - dy * sa, ins.n + dx * sa + dy * ca);
                pr.toPixels(new GeoPoint(ll2[0], ll2[1]), tp);
                l = Math.min(l, tp.x); t = Math.min(t, tp.y); r = Math.max(r, tp.x); b = Math.max(b, tp.y);
            }
            if (ml.isCircle()) {   // the circle's radius reaches past its centre point
                float rad = pr.metersToPixels((float) (ml.param * (Math.abs(ins.sx) + Math.abs(ins.sy)) / 2));
                l -= rad; t -= rad; r += rad; b += rad;
            }
        }
        return new float[]{l, t, r, b};
    }

    boolean ownsMapTaps() { return joinPreview!=null || copyActive() || breakOp || cornerOp!=0; }
    /** A pending «على الخريطة» side pick must never hold the toolbar: it is cancelled by back, close and any tool change (Basem, Dec 29). */
    boolean cancelArcSidePick() {
        if (arcSidePick == 0) return false;
        arcSidePick = 0; arcPickLine = -1; refreshCard(); map.invalidate(); return true;
    }

    /** Side of the chord A->B that a screen point falls on: +1 is the side the "right" chip gives. */
    /** The arc the side pick is about to make, drawn under the crosshair: the side comes from where the crosshair sits,
        never from a third point (Basem, Dec 29: the pick looked like it was adding a point). */
    List<double[]> arcSidePreview() {
        if (arcSidePick == 0 || arcPickR <= 0 || draft.size() < 2 || mode != ARC) return null;
        Crs c = Crs.fromKey(store.crsKey());
        double[] A = c.fromLatLon(draft.get(0)[0], draft.get(0)[1]), B = c.fromLatLon(draft.get(1)[0], draft.get(1)[1]);
        double[] tg = target(); Projection pr = map.getProjection(); Point t = new Point();
        pr.toPixels(new GeoPoint(tg[0], tg[1]), t);
        int sd = sideOfTap(draft.get(0)[0], draft.get(0)[1], draft.get(1)[0], draft.get(1)[1], t.x, t.y);
        double[] M = DrawGeo.arcMidFromChord(A[0], A[1], B[0], B[1], arcPickR, arcPickLarge, sd);
        if (M == null) return null;
        List<double[]> out = new ArrayList<>();
        for (double[] en : DrawGeo.arcTessellate(A[0], A[1], M[0], M[1], B[0], B[1])) out.add(c.toLatLon(en[0], en[1]));
        return out;
    }
    private int sideOfTap(double ax, double ay, double bx, double by, float x, float y) {
        Projection pr = map.getProjection(); Point pa = new Point(), pb = new Point();
        pr.toPixels(new GeoPoint(ax, ay), pa); pr.toPixels(new GeoPoint(bx, by), pb);
        double cross = (pb.x - pa.x) * (double) ((int) y - pa.y) - (pb.y - pa.y) * (double) ((int) x - pa.x);
        // The tap picks where the arc should bulge: the side codes put the arc on the side the chip of the same name
        // gives, so a tap above the chord must ask for the other code (Basem, Dec 29: the arc came out on the far side).
        return cross < 0 ? -1 : 1;
    }
    /** Resolves a pending «على الخريطة» side pick at a screen point: the tap on the map and the Add point button both land here,
        so pressing Add point can never add a third point and build the arc through it (Basem, Dec 29: the wrong arc on his phone). */
    boolean applyArcSidePick(float x, float y) {
        if (arcSidePick == 0) return false;
        int side = 1;
        if (arcSidePick == 1 && draft.size() >= 2) side = sideOfTap(draft.get(0)[0], draft.get(0)[1], draft.get(1)[0], draft.get(1)[1], x, y);
        else if (arcSidePick == 2 && arcPickLine >= 0 && arcPickLine < store.lines.size()) {
            Store.SLine l = store.lines.get(arcPickLine);
            if (l.pts.size() >= 3) { Crs c = Crs.fromKey(l.crs); double[] a = c.toLatLon(l.pts.get(0)[0], l.pts.get(0)[1]), b = c.toLatLon(l.pts.get(2)[0], l.pts.get(2)[1]);
                side = sideOfTap(a[0], a[1], b[0], b[1], x, y); }
        }
        int kind = arcSidePick; double r = arcPickR; boolean lg = arcPickLarge; int li = arcPickLine;
        arcSidePick = 0; arcPickLine = -1;
        if (kind == 1) finishArcRadius(r, lg, side);
        else if (li >= 0 && li < store.lines.size()) applyArcRadius(store.lines.get(li), r, lg, side);
        return true;
    }
    boolean pick(MotionEvent e) {
        if (arcSidePick != 0) { applyArcSidePick(e.getX(), e.getY()); return true; }   // the tap chooses the side (Basem, Dec 29)
        if(joinPreview!=null || copyActive()) return true;
        if (mode == MEASURE && mKind == 3) { measureCurveAt(e.getX(), e.getY()); return true; }
        if (mode == SELECT && cornerOp != 0) { cornerTap(e.getX(), e.getY()); return true; }
        if (mode == SELECT && breakOp) { overlay.breakTap(e.getX(), e.getY()); return true; }
        if (mode == CLOUD) {   // tap a closed shape to outline it with a revision cloud
            Projection pr = map.getProjection(); Point p0 = new Point(), p1 = new Point(); double best = ui.dp(28); int bi = -1;
            for (int i = 0; i < store.lines.size(); i++) {
                Store.SLine l = store.lines.get(i); if (!l.closed || l.isCircle() || l.isCloud()) continue;
                if (store.hidden.contains(l.layer == null ? "" : l.layer)) continue;
                int n = l.pts.size();
                for (int k = 0; k < n; k++) {
                    double[] A = ll(l, k), B = ll(l, (k + 1) % n); pr.toPixels(new GeoPoint(A[0], A[1]), p0); pr.toPixels(new GeoPoint(B[0], B[1]), p1);
                    double d = distPx(e.getX(), e.getY(), p0.x, p0.y, p1.x, p1.y); if (d < best) { best = d; bi = i; }
                }
            }
            if (bi < 0) {   // not near an edge: a tap INSIDE a closed shape counts too (smallest containing shape wins)
                double bestArea = Double.MAX_VALUE;
                for (int i = 0; i < store.lines.size(); i++) {
                    Store.SLine l = store.lines.get(i); if (!l.closed || l.isCircle() || l.isCloud() || l.pts.size() < 3) continue;
                    if (store.hidden.contains(l.layer == null ? "" : l.layer)) continue;
                    int n = l.pts.size(); boolean in = false; double ar = 0;
                    for (int k = 0, j = n - 1; k < n; j = k++) {
                        double[] A = ll(l, k), B = ll(l, j); pr.toPixels(new GeoPoint(A[0], A[1]), p0); pr.toPixels(new GeoPoint(B[0], B[1]), p1);
                        if ((p0.y > e.getY()) != (p1.y > e.getY()) && e.getX() < (p1.x - p0.x) * (e.getY() - p0.y) / (double) (p1.y - p0.y) + p0.x) in = !in;
                        ar += p1.x * (double) p0.y - p0.x * (double) p1.y;
                    }
                    if (in && Math.abs(ar) < bestArea) { bestArea = Math.abs(ar); bi = i; }
                }
            }
            if (bi < 0) {   // say why nothing happened instead of staying silent
                Toast.makeText(a, ui.t("No saved closed shape here. Finish an Area first, then tap its edge or inside it.", "لا يوجد شكل مغلق محفوظ هنا. أنهِ رسم مساحة أولًا ثم المس حافتها أو داخلها."), Toast.LENGTH_LONG).show();
                return true;
            }
            final Store.SLine src = store.lines.get(bi);
            cloudOptions(src);
            return true;
        }
        if (mode != SELECT && mode != VERTEX) return false;
        if (mode == VERTEX) {
            // Vertex editing: only the handles react; an empty tap keeps the mode alive (approved mockup, Dec 8).
            if (selKind == 1 && selIdx >= 0 && selIdx < store.lines.size()) {
                int hit = hitVertex(store.lines.get(selIdx), e.getX(), e.getY());
                if (hit >= 0) { vIdx = hit; refreshCard(); map.invalidate(); return true; }
            }
            return false;
        }
        Projection pr = map.getProjection(); Point p0 = new Point(), p1 = new Point(); double best = ui.dp(28); int bk = 0, bi = -1;
        for (int i = 0; i < store.lines.size(); i++) {
            Store.SLine l = store.lines.get(i); if (store.hidden.contains(l.layer == null ? "" : l.layer)) continue;
            if (l.isCircle() && !l.pts.isEmpty()) {
                double[] q = ll(l, 0); pr.toPixels(new GeoPoint(q[0], q[1]), p0);
                double d = Math.abs(Math.hypot(e.getX() - p0.x, e.getY() - p0.y) - pr.metersToPixels((float) l.param));
                if (d < best) { best = d; bk = 1; bi = i; }
                continue;
            }
            if (l.isArc() && l.pts.size() >= 3) {   // distance to the tessellated arc
                double[] A = ll(l, 0), M = ll(l, 1), B = ll(l, 2);
                Point pm = new Point(), pb = new Point();
                pr.toPixels(new GeoPoint(A[0], A[1]), p0); pr.toPixels(new GeoPoint(M[0], M[1]), pm); pr.toPixels(new GeoPoint(B[0], B[1]), pb);
                List<double[]> seg = DrawGeo.arcTessellate(p0.x, p0.y, pm.x, pm.y, pb.x, pb.y);
                Point prev = new Point(); boolean fst = true;
                for (double[] sp : seg) { (fst ? prev : p1).set((int) Math.round(sp[0]), (int) Math.round(sp[1])); if (!fst) { double d = distPx(e.getX(), e.getY(), prev.x, prev.y, p1.x, p1.y); if (d < best) { best = d; bk = 1; bi = i; } prev.set(p1.x, p1.y); } else fst = false; }
                continue;
            }
            if (l.isCloud()) {   // the visible bulges are the pickable edge, not the invisible chords (Dec 9)
                Crs cc = Crs.fromKey(l.crs);
                List<double[]> tes = DrawGeo.cloudTessellate(l.pts, l.param != 0 ? l.param : DrawGeo.CLOUD_BULGE);
                Point prev = new Point(); boolean fst = true;
                for (double[] en : tes) {
                    double[] q = cc.toLatLon(en[0], en[1]); pr.toPixels(new GeoPoint(q[0], q[1]), p1);
                    if (fst) { prev.set(p1.x, p1.y); fst = false; continue; }
                    double d = distPx(e.getX(), e.getY(), prev.x, prev.y, p1.x, p1.y); if (d < best) { best = d; bk = 1; bi = i; }
                    prev.set(p1.x, p1.y);
                }
                continue;
            }
            int n = l.pts.size(); int segs = l.closed ? n : n - 1;
            for (int k = 0; k < segs; k++) {
                double[] A = ll(l, k), B = ll(l, (k + 1) % n); pr.toPixels(new GeoPoint(A[0], A[1]), p0); pr.toPixels(new GeoPoint(B[0], B[1]), p1);
                double d = distPx(e.getX(), e.getY(), p0.x, p0.y, p1.x, p1.y); if (d < best) { best = d; bk = 1; bi = i; }
            }
        }
        for (int i = 0; i < store.texts.size(); i++) {
            Store.SText x = store.texts.get(i); if (store.hidden.contains(x.layer == null || x.layer.isEmpty() ? "TEXT" : x.layer)) continue;
            double[] q = x.latLon(); pr.toPixels(new GeoPoint(q[0], q[1]), p0);
            tpick.setTextSize(24);   // map text labels draw at 24px (DraftOverlay.label); the whole visible pill is the tap target, not a small circle at the anchor (device feedback Dec 10: tapping a text selected nothing)
            float tw = tpick.measureText(x.text);
            float tl2 = p0.x - 6 - ui.dp(4), tt2 = p0.y - 32 - ui.dp(4), tr2 = p0.x + 18 + 1.2f * tw + ui.dp(4), tb2 = p0.y + 8 + ui.dp(4);
            float tdx = Math.max(0, Math.max(tl2 - e.getX(), e.getX() - tr2)), tdy = Math.max(0, Math.max(tt2 - e.getY(), e.getY() - tb2));
            double d = Math.hypot(tdx, tdy); if (d < best) { best = d; bk = 2; bi = i; }
        }
        for (int i = 0; i < store.inserts.size(); i++) {   // a tapped block selects too (Basem, Dec 10: الضغط على البلوكات)
            if (!insVisible(store.inserts.get(i))) continue;   // hidden-layer guard (approved Dec 10)
            float[] bb = insScreenBounds(store.inserts.get(i), pr); if (bb == null) continue;
            float m = ui.dp(6);
            float bdx = Math.max(0, Math.max(bb[0] - m - e.getX(), e.getX() - bb[2] - m)), bdy = Math.max(0, Math.max(bb[1] - m - e.getY(), e.getY() - bb[3] - m));
            double d = Math.hypot(bdx, bdy); if (d < best) { best = d; bk = 3; bi = i; }
        }
        if (bk == 0) {   // a tap inside an area shape selects it (Basem, Dec 29: its settings felt unreachable)
            double bestArea = Double.MAX_VALUE;
            for (int i = 0; i < store.lines.size(); i++) {
                Store.SLine cl = store.lines.get(i);
                if (!cl.closed || cl.isCircle() || cl.isArc() || cl.isCloud() || cl.isLeader()) continue;
                if (store.hidden.contains(cl.layer == null ? "" : cl.layer)) continue;
                List<double[]> ring = lls(cl); if (ring.size() < 3) continue;
                float[] vx = new float[ring.size()], vy = new float[ring.size()];
                for (int k = 0; k < ring.size(); k++) { pr.toPixels(new GeoPoint(ring.get(k)[0], ring.get(k)[1]), p0); vx[k] = p0.x; vy[k] = p0.y; }
                boolean in = false; double a2 = 0;
                for (int k = 0, j2 = ring.size() - 1; k < ring.size(); j2 = k++) {
                    if ((vy[k] > e.getY()) != (vy[j2] > e.getY()) && e.getX() < (vx[j2] - vx[k]) * (e.getY() - vy[k]) / (vy[j2] - vy[k]) + vx[k]) in = !in;
                    a2 += (double) vx[j2] * vy[k] - (double) vx[k] * vy[j2];
                }
                if (in) { a2 = Math.abs(a2); if (a2 < bestArea) { bestArea = a2; bk = 1; bi = i; } }
            }
        }
        if (bk == 0) {
            if (selKind != 0 || selTotal() > 0) {   // a tap on empty space clears the selection (Basem, Dec 29: بيفضل متحدد)
                clearSel(); return true;
            }
            return false;
        }
        if (bk == 3) {   // one block: same panel state as a box-selected block (approved Dec 10)
            selKind = 1; selIdx = -1; selSet.clear(); selPts.clear(); selTxts.clear(); selIns.clear(); selIns.add(bi);
            cardExpand = 0; a.deselectPoint(); refreshBar(); refreshCard(); map.invalidate(); return true;
        }
        boolean inSel = (bk == 1 && (selSet.contains(bi) || (selKind == 1 && bi == selIdx))) || (bk == 2 && (selTxts.contains(bi) || (selKind == 2 && bi == selIdx))) || (bk == 3 && selIns.contains(bi));
        if (inSel && card != null && card.getVisibility() != View.VISIBLE) { refreshCard(); map.invalidate(); return true; }   // re-tapping a selected element reopens the panel; the selection is unchanged (Basem, Dec 10)
        if (!inSel && selTotal() > 0) {   // an existing multi selection grows: tap more elements to add them (Basem, Dec 29)
            if (bk == 1) { if (!selSet.contains(bi)) selSet.add(bi); }
            else if (bk == 2) { if (!selTxts.contains(bi)) selTxts.add(bi); }
            else if (bk == 3) { if (!selIns.contains(bi)) selIns.add(bi); }
            mode = SELECT; selKind = 1; selIdx = selSet.isEmpty() ? (bk == 1 ? bi : -1) : selSet.get(0);
            cardExpand = 0; a.deselectPoint(); refreshBar(); refreshCard(); map.invalidate(); return true;
        }
        mode = SELECT;   // a shape tap selects into plain Select (Box merged, approved Dec 10)
        selKind = bk; selIdx = bi; selSet.clear(); selPts.clear(); selTxts.clear(); selIns.clear(); cardExpand = 0; a.deselectPoint(); refreshBar(); refreshCard(); map.invalidate(); return true;   // tap owns the selection: no stale box members (device bug Dec 9)
    }
    /** Nearest vertex handle of the shape to a screen point, or -1. Handles are the tappable circles of vertex edit mode. */
    int hitVertex(Store.SLine l, float x, float y) {
        Projection pr = map.getProjection(); Point p0 = new Point(); int best = -1; double bd = ui.dp(22);
        for (int i = 0; i < l.pts.size(); i++) { double[] q = ll(l, i); pr.toPixels(new GeoPoint(q[0], q[1]), p0); double d = Math.hypot(x - p0.x, y - p0.y); if (d < bd) { bd = d; best = i; } }
        return best;
    }

    private static double distPx(double px, double py, double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay, l2 = dx * dx + dy * dy, t = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / l2));
        return Math.hypot(px - (ax + t * dx), py - (ay + t * dy));
    }

    /** Measure card (approved mockup, Dec 9): one measuring mode with kinds length / area / angle / curve; it never edits the drawing. */
    private void measureCard() {
        setCardVisibility(View.VISIBLE);
        List<double[]> pts = new ArrayList<>(draft);
        String[] kinds = {ui.t("Length", "طول"), ui.t("Area", "مساحة"), ui.t("Angle", "زاوية"), ui.t("Curve", "منحنى")};
        int direction = ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR;
        LinearLayout hr = ui.hbox(); hr.setLayoutDirection(direction);
        hr.addView(t(ui.t("Measure", "القياس"), 16, ui.text, true), new LinearLayout.LayoutParams(0, -2, 1f));
        FrameLayout mag = sq("magnet", snapOn, v -> {
            snapOn = !snapOn; store.prefs.edit().putBoolean("snap", snapOn).apply(); moved(); refreshCard(); map.invalidate();
        });
        mag.setTag("measure-snap"); mag.setContentDescription(ui.t("Snap", "التقاط")); mag.setSelected(snapOn);
        hr.addView(mag, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        FrameLayout close = new FrameLayout(a); close.setBackground(ui.round(ui.chip, 13));
        close.addView(a.icon("x", 17, ui.sub), new FrameLayout.LayoutParams(ui.dp(17), ui.dp(17), Gravity.CENTER));
        close.setContentDescription(ui.t("Close", "إغلاق")); close.setTag("measure-close"); close.setOnClickListener(v -> closeCard());
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)); cl.setMarginStart(ui.dp(8)); hr.addView(close, cl);
        card.addView(hr, ui.lp(-1, -2, 0, 0, 0, 8));
        LinearLayout un = ui.hbox(); un.setLayoutDirection(direction); un.setTag("measure-kinds");
        un.setBackground(ui.round(ui.chip, 11)); un.setPadding(ui.dp(2), ui.dp(2), ui.dp(2), ui.dp(2));
        for (int i = 0; i < 4; i++) {
            final int k = i;
            TextView u = t(kinds[i], 12, i == mKind ? ui.onPrimary : ui.sub, true);
            u.setGravity(Gravity.CENTER); u.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            u.setTextDirection(ui.ar ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);
            u.setMaxLines(1); u.setHorizontallyScrolling(false); u.setSelected(i == mKind);
            if (i == mKind) u.setBackground(ui.round(ui.primary, 9));
            u.setOnClickListener(v -> setMeasureKind(k));
            un.addView(u, new LinearLayout.LayoutParams(0, ui.dp(40), 1f));
        }
        card.addView(un, ui.lp(-1, -2, 0, 0, 0, 10));

        if (mKind == 3 && curveInfo != null) {   // a tapped shape or a finished 3-point arc
            TextView big = t(curveInfo, 30, ui.primaryInk, true); big.setTextDirection(View.TEXT_DIRECTION_LTR); card.addView(big);
            card.addView(t(ui.t("Curve length", "طول المنحنى"), 12, ui.sub, false), ui.lp(-2, -2, 0, 0, 0, 6));
            card.addView(btn(ui.t("New measurement", "قياس جديد"), false, v -> { curveInfo = null; measured = false; draft.clear(); refreshCard(); map.invalidate(); }), ui.lp(-1, -2, 0, 8, 0, 0));
            return;
        }
        if (mKind == 2) {   // angle: 3 points, the vertex is the 2nd
            if (measured && pts.size() >= 3) {
                double[] A = toCrsM(pts.get(0)), V = toCrsM(pts.get(1)), B = toCrsM(pts.get(2));
                TextView big = t(String.format(Locale.US, "%.2f\u00B0", EditGeo.angleDeg(A, V, B)), 30, ui.primaryInk, true); big.setTextDirection(View.TEXT_DIRECTION_LTR); card.addView(big);
                card.addView(t(ui.t("Angle at point 2", "الزاوية عند النقطة ٢"), 12, ui.sub, false), ui.lp(-2, -2, 0, 0, 0, 6));
                card.addView(btn(ui.t("New measurement", "قياس جديد"), false, v -> { measured = false; draft.clear(); refreshCard(); map.invalidate(); }), ui.lp(-1, -2, 0, 8, 0, 0));
                return;
            }
            card.addView(t(ui.t("Three points: the vertex is point 2", "ثلاث نقاط: الرأس هو النقطة ٢"), 12, ui.sub, false), ui.lp(-2, -2, 0, 2, 0, 6));
            if (pts.size() >= 2) {
                double[] A = toCrsM(pts.get(0)), V = toCrsM(pts.get(1)), B = toCrsM(target());
                TextView live = t(String.format(Locale.US, "%.2f\u00B0", EditGeo.angleDeg(A, V, B)), 24, ui.primaryInk, true); live.setTextDirection(View.TEXT_DIRECTION_LTR); card.addView(live, ui.lp(-2, -2, 0, 0, 0, 6));
            }
            if (snapTo != null) card.addView(t(ui.t("Snap: ", "التقاط: ") + snapLabel, 12, 0xFF2F9E44, true), ui.lp(-2, -2, 0, 0, 0, 6));
            measureButtons(); return;
        }
        if (mKind == 3) {   // curve: tap an existing shape, or 3 points for a new arc
            card.addView(t(ui.t("Tap an arc, cloud or circle on the map, or add 3 points for a new arc", "المس قوسًا أو سحابة أو دائرة على الخريطة، أو أضف ٣ نقاط لقوس جديد"), 12, ui.sub, false), ui.lp(-2, -2, 0, 2, 0, 6));
            if (pts.size() >= 3) {
                double[] A = toCrsM(pts.get(0)), M = toCrsM(pts.get(1)), B = toCrsM(pts.get(2));
                TextView live = t(ui.t("Arc length ", "طول القوس ") + a.fmtDist(DrawGeo.arcLength(A[0], A[1], M[0], M[1], B[0], B[1])), 20, ui.primaryInk, true); live.setTextDirection(View.TEXT_DIRECTION_LTR); card.addView(live, ui.lp(-2, -2, 0, 0, 0, 6));
            }
            if (snapTo != null) card.addView(t(ui.t("Snap: ", "التقاط: ") + snapLabel, 12, 0xFF2F9E44, true), ui.lp(-2, -2, 0, 0, 0, 6));
            measureButtons(); return;
        }
        if (mKind == 1) {   // area
            double ar = pts.size() >= 3 ? Geo.area(pts) : 0, per = pts.size() >= 2 ? Geo.length(pts, true) : 0;
            TextView big = t(Geo.fmt(ar) + ui.t(" m\u00B2", " م\u00B2"), 28, ui.primaryInk, true); big.setTextDirection(View.TEXT_DIRECTION_LTR); card.addView(big);
            card.addView(t(ui.t("Perimeter ", "المحيط ") + a.fmtDist(per), 13, ui.text, false), ui.lp(-1, -2, 0, 2, 0, 8));
            if (measured) {
                actionRow(card, 48, 0, btn(ui.t("Save as area", "حفظ كمساحة"), true, v -> finishDraft(true)),
                        btn(ui.t("New", "جديد"), false, v -> { draft.clear(); measured = false; refreshCard(); map.invalidate(); }));
                return;
            }
            if (snapTo != null) card.addView(t(ui.t("Snap: ", "التقاط: ") + snapLabel, 12, 0xFF2F9E44, true), ui.lp(-2, -2, 0, 0, 0, 6));
            else if (draft.isEmpty()) card.addView(t(ui.t("Move the map, then tap Add point", "حرّك الخريطة ثم اضغط إضافة نقطة"), 12, ui.sub, false), ui.lp(-2, -2, 0, 0, 0, 6));
            measureButtons(); return;
        }
        // length (mKind 0)
        double tot = pts.size() >= 2 ? Geo.length(pts, false) : 0, last = pts.size() >= 2 ? Geo.segment(pts, pts.size() - 2) : 0;
        LinearLayout r = ui.hbox();
        r.addView(col2(ui.t("Total length", "الطول الكلي"), a.fmtDist(tot), ui.primary, 24), new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(col2(ui.t("Last side", "آخر ضلع"), a.fmtDist(last), ui.text, 16)); card.addView(r);
        if (pts.size() >= 3) {
            TextView ex = t(ui.t("If closed: area ", "لو مغلق: المساحة ") + Geo.fmt(Geo.area(pts)) + ui.t(" m\u00B2", " م\u00B2") + ui.t(", perimeter ", "، المحيط ") + a.fmtDist(Geo.length(pts, true)), 12, ui.sub, false);
            card.addView(ex, ui.lp(-2, -2, 0, 2, 0, 0));
        }
        card.addView(new View(a), new LinearLayout.LayoutParams(1, ui.dp(8)));
        if (snapTo != null && !measured) card.addView(t(ui.t("Snap: ", "التقاط: ") + snapLabel, 12, 0xFF2F9E44, true), ui.lp(-2, -2, 0, 0, 0, 6));
        else if (draft.isEmpty()) card.addView(t(ui.t("Move the map, then tap Add point", "حرّك الخريطة ثم اضغط إضافة نقطة"), 12, ui.sub, false), ui.lp(-2, -2, 0, 0, 0, 6));
        if (measured) {
            Button s1 = btn(ui.t("Save as line", "حفظ كخط"), true, v -> finishDraft(false)); Button s2 = btn(pts.size() >= 3 ? ui.t("Save as area", "حفظ كمساحة") : ui.t("New", "جديد"), false, v -> { if (pts.size() >= 3) finishDraft(true); else { draft.clear(); measured = false; refreshCard(); map.invalidate(); } });
            actionRow(card, 48, 0, s1, s2);
            if (pts.size() >= 3) card.addView(btn(ui.t("New measurement", "قياس جديد"), false, v -> { draft.clear(); measured = false; refreshCard(); map.invalidate(); }), ui.lp(-1, -2, 0, 8, 0, 0));
            return;
        }
        measureButtons();
    }

    private void measureButtons() {
        LinearLayout r = ui.hbox();
        r.addView(sq("undo", false, v -> { if (!draft.isEmpty()) { draft.remove(draft.size() - 1); measured = false; moved(); refreshCard(); map.invalidate(); } }), new LinearLayout.LayoutParams(ui.dp(50), ui.dp(48)));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ui.dp(50), ui.dp(48)); dl.setMarginStart(ui.dp(8)); r.addView(sq("check", false, v -> done()), dl);
        card.addView(r);
        Button add = btn(ui.t("Add point", "إضافة نقطة"), true, v -> addVertex()); add.setMinimumHeight(ui.dp(48));   // full width under the icons, same fix as Draw (Basem, Dec 12)
        card.addView(add, ui.lp(-1, -2, 0, 8, 0, 0));
    }

    private void shapeCard() {
        if (selIdx < 0 || selIdx >= store.lines.size()) { selKind = 0; setCardVisibility(View.GONE); return; }
        lastShapeIdx = selIdx;
        Store.SLine l = store.lines.get(selIdx); List<double[]> p = lls(l);
        setCardVisibility(View.VISIBLE);
        // The object's own name leads the card when the file carries one; the shape type stays visible under it (Basem, Dec 27).
        String type = l.isCircle() ? ui.t("Circle", "دائرة") : l.isArc() ? ui.t("Arc", "منحنى") : l.isCloud() ? ui.t("Revision cloud", "سحابة مراجعة") : l.isLeader() ? ui.t("Leader", "خط إشارة") : l.closed ? ui.t("Area shape", "شكل مغلق") : l.pts.size() > 2 ? ui.t("Polyline", "بولي لاين") : ui.t("Line", "خط");   // more than two vertices is a polyline (Basem, Dec 31)
        String name = l.sourceName == null ? "" : l.sourceName.trim();
        LinearLayout h = ui.hbox(); View dot = new View(a); dot.setBackground(ui.round(Aci.lineColor(l, ui.dark), 2)); dot.setContentDescription("shape-colour"); h.addView(dot, new LinearLayout.LayoutParams(ui.dp(10), ui.dp(10)));   // the square follows the shape's own colour (Basem, Dec 29)
        TextView tt = t(name.isEmpty() ? type : ui.iso(name), 15, ui.text, true); tt.setPaddingRelative(ui.dp(8), 0, 0, 0); h.addView(tt, new LinearLayout.LayoutParams(0, -2, 1f));
        h.setPaddingRelative(0, 0, ui.dp(30), 0); card.addView(h);   // one corner X only: the shared wrapper button (approved Dec 10)
        String layer = l.layer == null || l.layer.isEmpty() ? "-" : l.layer;
        card.addView(t(type, 12, ui.sub, false), ui.lp(-1, -2, 0, 3, 0, 4));   // the type stays under the name; the layer becomes a field (Basem, Dec 27)
        LinearLayout r = ui.hbox(); r.setGravity(Gravity.TOP);
        if (l.isCircle()) {   // native circle: 2*pi*r and pi*r^2 from the radius, not from its single anchor
            r.addView(col2(ui.t("Perimeter", "المحيط"), a.fmtDist(2 * Math.PI * l.param).replace(' ', '\u00a0'), ui.text, 12), new LinearLayout.LayoutParams(0, -2, .85f));
            r.addView(col2(ui.t("Area", "المساحة"), Geo.fmt(Math.PI * l.param * l.param) + ui.t(" m²", " م²"), ui.text, 12), new LinearLayout.LayoutParams(0, -2, 1.15f));   // same white as its neighbours (Basem, Dec 31)
        } else if (l.isArc() && l.pts.size() >= 3) {   // native arc: true arc length and radius, not the 3-point chord path
            double[] A = l.pts.get(0), M = l.pts.get(1), B = l.pts.get(2); double[] cg = DrawGeo.circle3(A[0], A[1], M[0], M[1], B[0], B[1]);
            r.addView(col2(ui.t("Length", "الطول"), a.fmtDist(DrawGeo.arcLength(A[0], A[1], M[0], M[1], B[0], B[1])), ui.text, 12), new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout radCol = col2(ui.t("Radius", "نصف القطر"), cg == null ? "-" : a.fmtDist(cg[2]), ui.text, 12);   // tappable: edit the radius here (Basem, Dec 29); white like its neighbours (Dec 31)
            radCol.setOnClickListener(v -> editArcRadius(l));
            r.addView(radCol, new LinearLayout.LayoutParams(0, -2, 1f));
        } else {
            boolean asArea = l.closed || closesItself(l);   // a small gap at the end still reads as its area (Basem, Dec 31)
            r.addView(col2(asArea ? ui.t("Perimeter", "المحيط") : ui.t("Length", "الطول"), a.fmtDist(Geo.length(p, asArea)), ui.text, 12), new LinearLayout.LayoutParams(0, -2, .85f));
            if (asArea) r.addView(col2(ui.t("Area", "المساحة"), Geo.fmt(Geo.area(p)) + ui.t(" m²", " م²"), ui.text, 12), new LinearLayout.LayoutParams(0, -2, 1.15f));
            else r.addView(col2(ui.t("Vertices", "الرؤوس"), String.valueOf(p.size()), ui.text, 12), new LinearLayout.LayoutParams(0, -2, 1.15f));
        }
        LinearLayout layerField = col2(ui.t("Layer", "الطبقة"), ui.iso(layer), ui.text, 12);
        armRow(layerField, () -> pickLayer(layer, nm -> l.layer = nm));   // tapping the layer value picks the object's layer (Basem, Dec 31)
        r.addView(layerField, new LinearLayout.LayoutParams(0, -2, 1f));
        r.setGravity(Gravity.CENTER_HORIZONTAL);
        float[] colWeight = {1f, 1f, 1f};   // equal thirds; each value shrinks to fit instead of wrapping (narrow screens, Dec 27)
        for (int i = 0; i < r.getChildCount(); i++) {   // one centred group, even gaps, each value centred under its label
            View ch = r.getChildAt(i);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, colWeight[Math.min(i, 2)]);   // weighted: nothing can be pushed out of the card on a narrow screen
            cp.setMargins(ui.dp(4), 0, ui.dp(4), 0);
            ch.setLayoutParams(cp);
            if (ch instanceof LinearLayout) {
                LinearLayout cc = (LinearLayout) ch;
                cc.setGravity(Gravity.CENTER_HORIZONTAL);
                for (int k = 0; k < cc.getChildCount(); k++) {
                    View kk = cc.getChildAt(k);
                    if (kk instanceof TextView) {
                        TextView kt = (TextView) kk;
                        kt.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); kt.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
                        if (k == 1) {   // the value: break at the unit only, never inside the number (narrow screens, Dec 27)
                            kt.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
                            kt.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
                            kt.setText(kt.getText().toString().replace(",", ",\u2060").replace(".", ".\u2060"));
                        }
                    }
                }
            }
        }
        card.addView(r, ui.lp(-1, -2, 0, 4, 0, 4));
        // The hairline between the values and the property icons belongs to the approved card in every mode,
        // Simple included: without it the card reads as one undivided block (Basem, Dec 28).
        View fieldDiv = new View(a); fieldDiv.setBackgroundColor(ui.dark ? 0x59FFFFFF : ui.line);
        LinearLayout.LayoutParams fdp = new LinearLayout.LayoutParams(-1, ui.dp(1)); fdp.setMargins(0, ui.dp(4), 0, ui.dp(4));
        card.addView(fieldDiv, fdp);
        shapePropRow(l); shapeExpandSection(l);   // Profile / Vertices as points / Edit live in the merged action row below (approved propsgrid25b, Dec 10 - no big text buttons in property panels)
    }

    /** Two-object edit card: stage prompt, then Confirm + Cancel on the preview (AutoCAD pick flow, approved Dec 9). */
    private void cornerCard() {
        setCardVisibility(View.VISIBLE);
        String msg;
        if (cornerStage == 0) msg = cornerOp == 2 ? ui.t("Fillet: tap the side to keep on the first line", "تقويس: المس الجزء المراد إبقاؤه من الخط الأول") : cornerOp == 1 ? ui.t("Chamfer: tap the side to keep on the first line", "شطبة: المس الجزء المراد إبقاؤه من الخط الأول") : cornerOp == 3 ? ui.t("Trim: tap the part to remove", "قص: المس الجزء المراد إزالته") : ui.t("Extend: tap near the end to extend", "تمديد: المس بالقرب من الطرف المراد تمديده");
        else if (cornerStage == 1) msg = cornerOp <= 2 ? ui.t("Tap the side to keep on the second line", "المس الجزء المراد إبقاؤه من الخط الثاني") : cornerOp == 3 ? ui.t("Tap the cutting edge", "المس حد القص") : ui.t("Tap the boundary to extend to", "المس حد التمديد");
        else msg = ui.t("Review the preview, then confirm", "راجع المعاينة ثم أكد");
        TextView prompt = t(msg, 13, ui.primaryInk, true);
        prompt.setPaddingRelative(0, 0, ui.dp(30), 0);
        prompt.setMinHeight(ui.dp(26));
        card.addView(prompt, ui.lp(-1, -2, 0, 0, 0, cornerStage == 2 ? 8 : 0));
        if (cornerStage == 2) actionRow(card, 46, 0, btn(ui.t("Confirm", "تأكيد"), true, v -> applyCorner2()));
    }

    private void textCard() {
        if (selIdx < 0 || selIdx >= store.texts.size()) { selKind = 0; setCardVisibility(View.GONE); return; }
        Store.SText x = store.texts.get(selIdx); setCardVisibility(View.VISIBLE);
        LinearLayout h = ui.hbox(); TextView tt = t(x.text, 16, ui.text, true); h.addView(tt, new LinearLayout.LayoutParams(0, -2, 1f));
        h.setPaddingRelative(0, 0, ui.dp(30), 0); card.addView(h);
        textPropRow(x);
        if (cardExpand == 1) card.addView(colorSwatchRow(null, x), ui.lp(-1, -2, 0, 6, 0, 0));
    }

    private static final int[] SWATCH = {1, 2, 3, 4, 5, 6, 7, 8, 30};
    static final int SWATCH_COUNT = SWATCH.length;   // package-visible for tests
    static final String CURVE_ICON = "arc";   // the measure Curve and draw Arc share one glyph (device feedback Dec 9)

    private View colorDot(int argb, View.OnClickListener cb) {
        FrameLayout f = new FrameLayout(a);
        GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(argb); g.setStroke(ui.dp(1.5f), ui.line);
        View c = new View(a); c.setBackground(g); f.addView(c, new FrameLayout.LayoutParams(ui.dp(22), ui.dp(22), Gravity.CENTER));
        f.setOnClickListener(cb); return f;
    }

    private void verticesAsPoints(Store.SLine l) {
        final int cnt = l.pts.size(); int withZ = 0; for (double[] d : l.pts) if (d.length > 2 && !Double.isNaN(d[2])) withZ++;
        String zNote = withZ == 0 ? ui.t("The vertices have no elevation, so the points get none.", "الرؤوس بلا منسوب فلن يكون للنقاط منسوب.")
                : ui.t("Elevation (Z) is taken from the vertices (" + withZ + " of " + cnt + " have one).", "المنسوب (Z) يؤخذ من الرؤوس (" + withZ + " من " + cnt + " لها منسوب).");
        ui.dlg(a).setTitle(ui.t("Vertices as points", "الرؤوس كنقاط"))
            .setView(ui.msg(ui.t("Create " + cnt + " points, one at each vertex? ", "إنشاء " + cnt + " نقطة، واحدة عند كل رأس؟ ") + zNote + ui.t(" You can undo it.", " يمكنك التراجع.")))
            .setPositiveButton(ui.t("Create", "إنشاء"), (d, w) -> {
                store.pushUndo(); Set<String> names = new HashSet<>(); for (Store.SPoint q : store.points) names.add(q.name);
                List<Store.SPoint> add = PointsImport.verticesToPoints(l, names); for (Store.SPoint q : add) if (q.hasZ) q.zs = "vertices"; store.points.addAll(add);
                store.edited(); Toast.makeText(a, add.size() + " " + ui.t("points added", "نقطة تمت إضافتها"), Toast.LENGTH_SHORT).show(); changed();
            }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }


    // ------------------------------------------------------------ copy + offset (1.0.13)
    boolean copyActive() { return copyShape != null && selKind == 1 && selIdx >= 0 && selIdx < store.lines.size() && store.lines.get(selIdx) == copyShape; }

    /** Array of the selected shape (AutoCAD mobile pattern: select, command, base point is the shape itself).
        Rectangular: rows x cols with column/row spacing in metres. Polar: count items filling a total clockwise angle around the shape's centre.
        One undo step; copies keep the original's layer, colour and kind. */
    void arrayDialog(final Store.SLine l) {
        if (l.isCloud() || l.isLeader()) { Toast.makeText(a, ui.t("Array is not available for revision clouds or leaders", "المصفوفة غير متاحة للسحابة أو خط الإشارة"), Toast.LENGTH_SHORT).show(); return; }
        final boolean[] polar = {false};
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        LinearLayout kind = ui.hbox();
        final EditText f1 = a.edit(ui.t("Rows", "الصفوف"), true), f2 = a.edit(ui.t("Columns", "الأعمدة"), true), f3 = a.edit(ui.t("Column spacing (m)", "المسافة بين الأعمدة (م)"), true), f4 = a.edit(ui.t("Row spacing (m)", "المسافة بين الصفوف (م)"), true);
        final TextView hint = ui.label("", 12, ui.sub, false);
        final TextView label1 = fieldLabel(""), label2 = fieldLabel("");
        final TextView label3 = fieldLabel(ui.t("Column spacing (m)", "المسافة بين الأعمدة (م)")), label4 = fieldLabel(ui.t("Row spacing (m)", "المسافة بين الصفوف (م)"));
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> { kind.removeAllViews();
            kind.addView(a.chipView(ui.t("Rectangular", "مستطيلة"), !polar[0], v -> { polar[0] = false; draw[0].run(); }));
            kind.addView(a.chipView(ui.t("Polar", "قطبية"), polar[0], v -> { polar[0] = true; draw[0].run(); }));
            label1.setText(polar[0] ? ui.t("Count", "العدد") : ui.t("Rows", "الصفوف"));
            label2.setText(polar[0] ? ui.t("Total angle (deg, clockwise)", "الزاوية الكلية (درجة، مع عقارب الساعة)") : ui.t("Columns", "الأعمدة"));
            ((View) f3.getParent()).setVisibility(polar[0] ? View.GONE : View.VISIBLE);
            ((View) f4.getParent()).setVisibility(polar[0] ? View.GONE : View.VISIBLE);
            hint.setText(polar[0] ? ui.t("Copies rotate around the centre of the shape.", "تدور النسخ حول مركز الشكل.") : ui.t("Copies shift east and north from the original, which stays.", "تتزاح النسخ شرقًا وشمالًا من الأصل الذي يبقى كما هو.")); };
        f1.setText("2"); f2.setText("2"); f3.setText("5"); f4.setText("5");
        box.addView(kind); field(box,label1,f1); field(box,label2,f2); field(box,label3,f3); field(box,label4,f4); box.addView(hint);
        draw[0].run();
        ui.dlg(a).setTitle(ui.t("Array", "مصفوفة")).setView(box).setPositiveButton(ui.t("Create", "إنشاء"), (d, w) -> {
            try {
                int n1 = Integer.parseInt(f1.getText().toString().trim()); double v2 = Double.parseDouble(f2.getText().toString().trim());
                double dE = polar[0] ? 0 : Double.parseDouble(f3.getText().toString().trim()), dN = polar[0] ? 0 : Double.parseDouble(f4.getText().toString().trim());
                List<Store.SLine> made = arrayCopies(l, polar[0], n1, v2, dE, dN);
                if (made.isEmpty()) throw new NumberFormatException();
                store.pushUndo(); store.lines.addAll(made); store.edited(); changed();
                Toast.makeText(a, made.size() + ui.t(" copies created", " نسخة أُنشئت"), Toast.LENGTH_SHORT).show();
            } catch (Exception ex) { Toast.makeText(a, ui.t("Invalid values", "قيم غير صحيحة"), Toast.LENGTH_SHORT).show(); }
        }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }

    /** The copies an array would make (no store change; the dialog applies them in one undo step). Empty when the values make no array. */
    List<Store.SLine> arrayCopies(Store.SLine l, boolean polar, int n1, double v2, double dE, double dN) {
        List<Store.SLine> made = new ArrayList<>();
        if (!Double.isFinite(v2) || !Double.isFinite(dE) || !Double.isFinite(dN) || (!polar && v2 != Math.rint(v2))) return made;
        List<double[]> base = lls(l);
        if (!polar) {
            int cols = (int) v2; if (n1 < 1 || cols < 1 || (long) n1 * cols > 400) return made;
            for (int r = 0; r < n1; r++) for (int c = 0; c < cols; c++) {
                if (r == 0 && c == 0) continue;
                Store.SLine cp = cloneLine(l); writeBack(cp, Geo.move(base, c * dE, r * dN)); made.add(cp);
            }
        } else {
            if (n1 < 2 || n1 > 200 || v2 == 0) return made;
            double step = Math.abs(v2) == 360 ? v2 / n1 : v2 / (n1 - 1);
            for (int k = 1; k < n1; k++) { Store.SLine cp = cloneLine(l); writeBack(cp, Geo.rotate(base, step * k)); made.add(cp); }
        }
        return made;
    }

    static Store.SLine cloneLine(Store.SLine l) {
        Store.SLine c = new Store.SLine(); c.crs = l.crs; c.layer = l.layer; c.closed = l.closed; c.kind = l.kind; c.param = l.param; c.text = l.text; c.color = l.color; c.colorRgb = l.colorRgb; c.ltype = l.ltype; c.weight = l.weight; c.sourceName=l.sourceName;c.sourceBoundary=l.sourceBoundary;
        for (double[] d : l.pts) c.pts.add(d.clone());
        c.hatchSolid = l.hatchSolid; c.hatchPattern = l.hatchPattern; c.hatchAngle = l.hatchAngle; c.hatchScale = l.hatchScale;
        for (java.util.List<double[]> ring : l.islands) { java.util.List<double[]> r2 = new java.util.ArrayList<>(); for (double[] v : ring) r2.add(v.clone()); c.islands.add(r2); }
        for (double[] row : l.hatchDefs) c.hatchDefs.add(row.clone());
        return c;
    }

    /** Copy: duplicates the shape (same layer and colour) and lets the user drag a provisional copy by its handle. Only Done records the edit. */
    void startCopy(Store.SLine l) {
        Store.SLine c = cloneLine(l); store.lines.add(c); selSet.clear(); selPts.clear(); selTxts.clear(); selIns.clear(); copyShape = c; store.transientLine = c; selKind = 1; selIdx = store.lines.size() - 1; mode = SELECT;
        changed();
    }

    private void dropCopy() {
        if(copyShape!=null) { store.lines.remove(copyShape); if(store.transientLine==copyShape) store.transientLine=null; }
        copyShape=null;
    }

    boolean cancelCopy() {
        if(!copyActive()) return false;
        clearSel(); changed(); return true;
    }

    void confirmCopy() {
        if(!copyActive()) return;
        Store.SLine committed=copyShape; dropCopy(); store.pushUndo(); store.lines.add(committed);
        store.edited(); clearSel(); changed();
    }

    private void copyCard() {
        setCardVisibility(View.VISIBLE);
        card.addView(t(ui.t("Drag the copy to its place by the arrows handle.", "اسحب النسخة إلى مكانها من مقبض الأسهم."), 13, ui.sub, false), ui.lp(-1, -2, 0, 23, 0, 8));
        Button done = btn(ui.t("Done", "تم"), true, v -> confirmCopy()); done.setTextSize(13);
        actionRow(card, 46, 0, done);
    }

    /** Centre of a shape in its own CRS (circle centre, mean of the vertices otherwise). */
    static double[] centreOf(Store.SLine l) {
        if (l.isCircle()) return new double[]{l.pts.get(0)[0], l.pts.get(0)[1]};
        if (l.isArc() && l.pts.size() >= 3) {   // the handle of an arc sits ON the curve at half its sweep, not at the vertex average (Dec 9)
            double[] m = DrawGeo.arcMid(l.pts.get(0)[0], l.pts.get(0)[1], l.pts.get(1)[0], l.pts.get(1)[1], l.pts.get(2)[0], l.pts.get(2)[1]);
            if (m != null) return m;
        }
        double x = 0, y = 0; for (double[] d : l.pts) { x += d[0]; y += d[1]; } return new double[]{x / l.pts.size(), y / l.pts.size()};
    }

    /** Offset: a parallel shape at a typed distance. Closed shapes and circles go outward/inward; open lines and arcs go left/right of their direction.
     *  Returns null on success or the reason it could not be made. {@code first} = outward (closed) or left (open). */
    String doOffset(Store.SLine l, double dist, boolean first, boolean keep) {
        if (!(dist > 0) || Double.isInfinite(dist)) return ui.t("Distance must be more than zero", "المسافة يجب أن تكون أكبر من صفر");
        if (l.isCloud() || l.isLeader()) return ui.t("Offset is not available for revision clouds or leaders", "الإزاحة غير متاحة للسحابة أو خط الإشارة");
        String tooBig = ui.t("The distance is too large for this shape", "المسافة كبيرة جدًا على هذا الشكل");
        Store.SLine c = cloneLine(l);
        if (l.isCircle()) { double r2 = OffsetGeo.offsetRadius(l.param, dist, first); if (r2 < 0) return tooBig; c.param = r2; }
        else {
            List<double[]> g = lls(l); double[] base = g.get(0); List<double[]> xy = new ArrayList<>();
            for (double[] p : g) xy.add(Geo.local(base, p));
            List<double[]> o;
            if (l.isArc() && xy.size() >= 3) o = OffsetGeo.offsetArc(xy.get(0), xy.get(1), xy.get(2), dist, first);
            else if (l.closed) o = OffsetGeo.offsetClosed(xy, dist, first);
            else o = OffsetGeo.offsetPoly(xy, first ? dist : -dist, false);
            if (o == null) return tooBig;
            List<double[]> back = new ArrayList<>(); for (double[] p : o) back.add(Geo.unlocal(base, p[0], p[1]));
            writeBack(c, back);
        }
        store.pushUndo();
        if (keep) { store.lines.add(c); selKind = 1; selIdx = store.lines.size() - 1; }
        else { l.pts = c.pts; l.param = c.param; }
        store.edited(); changed(); return null;
    }

    private void offsetDialog(Store.SLine l) {
        final boolean closed = l.isCircle() || l.closed;
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        EditText de = a.edit(ui.t("Distance (m)", "المسافة (م)"), true); de.setText("1"); field(box,fieldLabel(ui.t("Distance (m)", "المسافة (م)")),de);
        box.addView(ui.label(ui.t("Side", "الجهة"), 12, ui.sub, false), ui.lp(-2, -2, 0, 10, 0, 4));
        final boolean[] first = {true}, keep = {true};
        LinearLayout sides = ui.hbox();
        TextView s1 = chip(closed ? ui.t("Outward", "للخارج") : ui.t("Left", "يسار")), s2 = chip(closed ? ui.t("Inward", "للداخل") : ui.t("Right", "يمين"));
        TextView k = chip(ui.t("Keep the original", "الاحتفاظ بالأصل"));
        Runnable paint = () -> { styleChip(s1, first[0]); styleChip(s2, !first[0]); styleChip(k, keep[0]); };
        s1.setOnClickListener(v -> { first[0] = true; paint.run(); }); s2.setOnClickListener(v -> { first[0] = false; paint.run(); }); k.setOnClickListener(v -> { keep[0] = !keep[0]; paint.run(); });
        sides.addView(s1, new LinearLayout.LayoutParams(0, ui.dp(40), 1f)); sides.addView(s2, ui.lp(0, ui.dp(40), 8, 0, 0, 0)); ((LinearLayout.LayoutParams) s2.getLayoutParams()).weight = 1;
        box.addView(sides);
        if (!closed) box.addView(ui.label(ui.t("Left and right follow the drawing direction.", "اليمين واليسار حسب اتجاه الرسم."), 12, ui.sub, false), ui.lp(-2, -2, 0, 4, 0, 0));
        box.addView(k, ui.lp(-2, ui.dp(40), 0, 10, 0, 0)); paint.run();
        ui.dlg(a).setTitle(ui.t("Offset", "إزاحة")).setView(box).setPositiveButton(ui.t("Create offset", "إنشاء الإزاحة"), (d, w) -> {
            double dist; try { dist = Double.parseDouble(de.getText().toString().trim()); } catch (Exception ex) { dist = 0; }
            String err = doOffset(l, dist, first[0], keep[0]); if (err != null) Toast.makeText(a, err, Toast.LENGTH_LONG).show();
        }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }
    private TextView chip(String s) { TextView t = ui.label(s, 13, ui.text, false); t.setGravity(Gravity.CENTER); t.setPadding(ui.dp(14), 0, ui.dp(14), 0); return t; }
    private void styleChip(TextView t, boolean on) { t.setBackground(ui.round(on ? ui.primary : ui.line, 20)); t.setTextColor(on ? ui.onPrimary : ui.text); t.setTypeface(null, on ? Typeface.BOLD : Typeface.NORMAL); }

    /** Four-direction move handle (blue disc, white arrows), used for text and copy handles (approved mockup, Dec 8). */
    private void moveHandle(Canvas c, float x, float y, float r) {
        Paint d = new Paint(Paint.ANTI_ALIAS_FLAG); d.setColor(0xFF4C88C8); c.drawCircle(x, y, r, d);
        Paint w = new Paint(Paint.ANTI_ALIAS_FLAG); w.setColor(Color.WHITE); w.setStrokeWidth(r * 0.14f); w.setStrokeCap(Paint.Cap.ROUND);
        float a0 = r * 0.5f, h = r * 0.2f;
        c.drawLine(x - a0, y, x + a0, y, w); c.drawLine(x, y - a0, x, y + a0, w);
        w.setStyle(Paint.Style.FILL);
        for (int[] q : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            float tx = x + q[0] * (a0 + h), ty = y + q[1] * (a0 + h); Path p = new Path(); p.moveTo(tx, ty);
            p.lineTo(tx - q[0] * h * 1.6f - q[1] * h, ty - q[1] * h * 1.6f - q[0] * h); p.lineTo(tx - q[0] * h * 1.6f + q[1] * h, ty - q[1] * h * 1.6f + q[0] * h); p.close(); c.drawPath(p, w);
        }
    }

    // ------------------------------------------------------------ edit
    void editSheet() {
        if (selKind != 1 || selIdx < 0) return;
        Store.SLine l = store.lines.get(selIdx);
        LinearLayout b = ui.vbox(); Dialog[] h = new Dialog[1];
        String[][] it = {{"move", "pin", ui.t("Move by distance", "تحريك بمسافة")}, {"copy", "copy", ui.t("Copy", "نسخ")}, {"offset", "offset", ui.t("Offset", "إزاحة")}, {"ltext", "edit", ui.t("Edit text", "تعديل النص")}, {"rot", "rot", ui.t("Rotate", "تدوير")}, {"scale", "scale", ui.t("Scale", "تكبير / تصغير")},
                {"len", "ruler", ui.t("Edit length", "تعديل الطول")}, {"join", "join", ui.t("Join", "دمج")}, {"explode", "explode", ui.t("Explode", "تفكيك")}, {"rad", "scale", ui.t("Edit radius", "تعديل نصف القطر")}, {"dims", "scale", ui.t("Edit dimensions", "تعديل الأبعاد")}, {"vert", "vert", ui.t("Edit vertices", "تعديل الرؤوس")}, {"copt", "cloud", ui.t("Cloud options", "خيارات السحابة")}, {"layer", "cad", ui.t("Change layer", "تغيير الطبقة")}, {"del", "trash", ui.t("Delete", "حذف")}};
        for (String[] x : it) {
            if (x[0].equals("vert") && !l.isPlain()) continue;
            if (x[0].equals("offset") && (l.isCloud() || l.isLeader())) continue;
            if (x[0].equals("ltext") && !l.isLeader()) continue;
            if (x[0].equals("rad") && !l.isCircle() && !l.isArc()) continue;
            if (x[0].equals("len") && !(l.isPlain() && !l.closed && l.pts.size() >= 2)) continue;
            if (x[0].equals("join") && !weldable(l)) continue;
            if (x[0].equals("explode") && l.isLeader()) continue;
            if (x[0].equals("dims") && !isRectShape(l)) continue;
            if (x[0].equals("copt") && !l.isCloud()) continue;
            LinearLayout r = ui.hbox(); r.setPadding(0, ui.dp(12), 0, ui.dp(12)); boolean red = x[0].equals("del"); int col = red ? 0xFFD64545 : ui.primary;
            r.addView(a.icon(x[1], 24, col)); TextView tv = ui.label(x[2], 15, red ? col : ui.text, false); tv.setPaddingRelative(ui.dp(14), 0, 0, 0); r.addView(tv);
            r.setOnClickListener(v -> { h[0].dismiss(); editAction(x[0], l); }); b.addView(r);
        }
        h[0] = a.sheet(ui.t("Edit shape", "تعديل الشكل"), null, b, null, null);
    }

    void editAction(String act, Store.SLine l) {
        switch (act) {
            case "copt": cloudEditOptions(l); break;
            case "copy": startCopy(l); break;
            case "offset": offsetDialog(l); break;
            case "ltext": leaderText(l); break;
            case "move": {
                LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
                EditText de = a.edit(ui.t("East (m, negative = west)", "شرق (م، سالب = غرب)"), true), dn = a.edit(ui.t("North (m, negative = south)", "شمال (م، سالب = جنوب)"), true); de.setText("0"); dn.setText("0");
                field(box,fieldLabel(ui.t("East (m, negative = west)", "شرق (م، سالب = غرب)")),de);
                field(box,fieldLabel(ui.t("North (m, negative = south)", "شمال (م، سالب = جنوب)")),dn);
                ui.dlg(a).setTitle(act.equals("move") ? ui.t("Move", "تحريك") : ui.t("Copy", "نسخ")).setView(box).setPositiveButton(ui.t("OK", "حسنًا"), (d, w) -> {
                    try { double e = Double.parseDouble(de.getText().toString()), n = Double.parseDouble(dn.getText().toString());
                        if (!Double.isFinite(e) || !Double.isFinite(n)) throw new NumberFormatException();
                        store.pushUndo(); List<double[]> m = Geo.move(lls(l), e, n);
                        if (act.equals("move")) writeBack(l, m); else { Store.SLine c = new Store.SLine(); c.crs = l.crs; c.layer = l.layer; c.closed = l.closed; c.pts = new ArrayList<>(l.pts); c.kind = l.kind; c.param = l.param; c.color = l.color; c.colorRgb = l.colorRgb; writeBack(c, m); store.lines.add(c); selIdx = store.lines.size() - 1; }
                        store.edited(); changed();
                    } catch (Exception ex) { Toast.makeText(a, ui.t("Invalid values", "قيم غير صحيحة"), Toast.LENGTH_SHORT).show(); }
                }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show(); break; }
            case "rot": case "scale": {
                boolean rot = act.equals("rot"); LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
                EditText v = a.edit(rot ? ui.t("Angle in degrees (clockwise)", "الزاوية بالدرجات (مع عقارب الساعة)") : ui.t("Factor (e.g. 2 doubles it)", "المعامل (مثلًا 2 يضاعفه)"), true); v.setText(rot ? "90" : "2"); field(box,fieldLabel(rot ? ui.t("Angle in degrees (clockwise)", "الزاوية بالدرجات (مع عقارب الساعة)") : ui.t("Factor (e.g. 2 doubles it)", "المعامل (مثلًا 2 يضاعفه)")),v);
                box.addView(ui.label(ui.t("Around the center of the shape.", "حول مركز الشكل."), 12, ui.sub, false));
                ui.dlg(a).setTitle(rot ? ui.t("Rotate", "تدوير") : ui.t("Scale", "تكبير / تصغير")).setView(box).setPositiveButton(ui.t("OK", "حسنًا"), (d, w) -> {
                    try { double x = Double.parseDouble(v.getText().toString()); if (!Double.isFinite(x) || (!rot && x <= 0)) throw new NumberFormatException();
                        store.pushUndo(); writeBack(l, rot ? Geo.rotate(lls(l), x) : Geo.scale(lls(l), x)); if (!rot && l.isCircle()) l.param *= x; store.edited(); changed();
                    } catch (Exception ex) { Toast.makeText(a, ui.t("Invalid values", "قيم غير صحيحة"), Toast.LENGTH_SHORT).show(); }
                }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show(); break; }
            case "len": { lengthDialog(l); break; }
            case "join": { joinSelected(); break; }
            case "explode": { explodeSelected(); break; }
            case "rad": {
                if (l.isArc()) { editArcRadius(l); break; }
                LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
                final boolean[] dia = {false};
                EditText v = a.edit(ui.t("Value (m)", "القيمة بالمتر"), true); v.setText(Geo.fmt(l.param));
                LinearLayout cr = ui.hbox(); final Runnable[] chips = new Runnable[1];
                chips[0] = () -> { cr.removeAllViews();
                    cr.addView(a.chipView(ui.t("Radius", "نصف القطر"), !dia[0], x -> { if (dia[0]) { dia[0] = false; try { v.setText(Geo.fmt(Double.parseDouble(v.getText().toString().trim()) / 2)); } catch (Exception ex) { } chips[0].run(); } }));
                    cr.addView(a.chipView(ui.t("Diameter", "القطر"), dia[0], x -> { if (!dia[0]) { dia[0] = true; try { v.setText(Geo.fmt(Double.parseDouble(v.getText().toString().trim()) * 2)); } catch (Exception ex) { } chips[0].run(); } })); };
                chips[0].run(); box.addView(cr); box.addView(v);
                TextView info = ui.label("", 12, ui.sub, false); box.addView(info);
                Runnable upd = () -> { try { double r = Double.parseDouble(v.getText().toString().trim()); if (dia[0]) r /= 2; info.setText(ui.t("Perimeter ", "المحيط ") + Geo.fmt(2 * Math.PI * r) + ui.t(" m", " م") + "  \u00B7  " + ui.t("Area ", "المساحة ") + Geo.fmt(Math.PI * r * r) + ui.t(" m\u00B2", " م\u00B2")); } catch (Exception ex) { info.setText(""); } };
                upd.run(); v.addTextChangedListener(new android.text.TextWatcher() { public void beforeTextChanged(CharSequence s, int x, int y, int z) { } public void onTextChanged(CharSequence s, int x, int y, int z) { upd.run(); } public void afterTextChanged(android.text.Editable s) { } });
                ui.dlg(a).setTitle(ui.t("Edit radius", "تعديل نصف القطر")).setView(box).setPositiveButton(ui.t("Apply", "تطبيق"), (d, w) -> {
                    try { double r = Double.parseDouble(v.getText().toString().trim()); if (dia[0]) r /= 2; if (!(r > 0) || Double.isInfinite(r)) throw new NumberFormatException();
                        store.pushUndo(); l.param = r; store.edited(); changed();
                    } catch (Exception ex) { Toast.makeText(a, ui.t("Radius must be more than zero", "نصف القطر يجب أن يكون أكبر من صفر"), Toast.LENGTH_SHORT).show(); }
                }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show(); break; }
            case "dims": {
                if (!isRectShape(l)) break;
                LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
                double[] p0 = l.pts.get(0), p1 = l.pts.get(1), p3 = l.pts.get(3);
                EditText ew = a.edit(ui.t("Width (m)", "العرض (م)"), true), eh = a.edit(ui.t("Length (m)", "الطول (م)"), true);
                ew.setText(Geo.fmt(Math.hypot(p1[0] - p0[0], p1[1] - p0[1]))); eh.setText(Geo.fmt(Math.hypot(p3[0] - p0[0], p3[1] - p0[1])));
                field(box,fieldLabel(ui.t("Width (m)", "العرض (م)")),ew); field(box,fieldLabel(ui.t("Length (m)", "الطول (م)")),eh); box.addView(ui.label(ui.t("The first corner stays fixed. The other corners move; the directions stay the same.", "الركن الأول ثابت. باقي الأركان تتحرك والاتجاهات كما هي."), 12, ui.sub, false));
                ui.dlg(a).setTitle(ui.t("Edit dimensions", "تعديل الأبعاد")).setView(box).setPositiveButton(ui.t("Apply", "تطبيق"), (d, w) -> {
                    double nw = num(ew.getText().toString()), nh = num(eh.getText().toString());
                    if (!(nw > 0) || !(nh > 0)) { Toast.makeText(a, ui.t("Width and length must be more than zero", "العرض والطول يجب أن يكونا أكبر من صفر"), Toast.LENGTH_SHORT).show(); return; }
                    store.pushUndo(); resizeRect(l, nw, nh); store.edited(); changed();
                }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show(); break; }
            case "vert": mode = VERTEX; vIdx = 0; draft.clear(); refreshBar(); focusVertex(); moved(); refreshCard(); break;
            case "layer": {
                LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0); EditText v = a.edit(ui.t("Layer name", "اسم الطبقة"), false); v.setText(l.layer == null ? "" : l.layer); box.addView(v);
                ui.dlg(a).setTitle(ui.t("Change layer", "تغيير الطبقة")).setView(box).setPositiveButton(ui.t("OK", "حسنًا"), (d, w) -> {
                    String nm = v.getText().toString().trim().replaceAll("[\\r\\n]", " "); if (nm.isEmpty()) return; store.pushUndo(); l.layer = nm; store.edited(); changed(); }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show(); break; }
            case "del":
                ui.dlg(a).setView(ui.msg(ui.t("Delete this shape?", "حذف هذا الشكل؟"))).setPositiveButton(ui.t("Delete", "حذف"), (d, w) -> { store.pushUndo(); store.lines.remove(l); store.edited(); clearSel(); changed(); }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show(); break;
        }
    }

    /** Midpoint of two line-CRS vertices; Z is interpolated only when both ends carry one. */
    static double[] midVertex(double[] a, double[] b) {
        if (a.length > 2 && b.length > 2) return new double[]{(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2};
        return new double[]{(a[0] + b[0]) / 2, (a[1] + b[1]) / 2};
    }

    private void focusVertex() { if (selKind == 1 && selIdx >= 0 && selIdx < store.lines.size()) { Store.SLine l = store.lines.get(selIdx); double[] q = ll(l, vIdx); map.getController().animateTo(new GeoPoint(q[0], q[1])); } }

    /** Vertex edit card: tap a numbered handle to select, drag it to move (approved mockup, Dec 8). */
    private void vertexCard() {
        if (selKind != 1 || selIdx < 0 || selIdx >= store.lines.size()) { mode = SELECT; refreshBar(); setCardVisibility(View.GONE); return; }
        final Store.SLine l = store.lines.get(selIdx); setCardVisibility(View.VISIBLE); final int n = l.pts.size(); if (vIdx >= n) vIdx = n - 1; if (vIdx < 0) vIdx = 0;
        card.addView(t((l.closed ? ui.t("Edit area", "تعديل المضلع") : ui.t("Edit line", "تعديل الخط")) + ui.t(" · Vertex ", " · رأس ") + (vIdx + 1) + ui.t(" of ", " من ") + n, 15, ui.text, true));
        double[] q = ll(l, vIdx); Crs vc = Crs.fromKey(store.crsKey()); double[] en = vc.fromLatLon(q[0], q[1]);
        String coords = vc.geographic ? String.format(java.util.Locale.US, "%.6f, %.6f", en[1], en[0]) : String.format(java.util.Locale.US, "E:%.3f · N:%.3f", en[0], en[1]);
        TextView cs = t(coords, 12, ui.sub, false); cs.setTextDirection(View.TEXT_DIRECTION_LTR); card.addView(cs, ui.lp(-2, -2, 0, 2, 0, 0));
        card.addView(t(ui.t("Drag a handle to move it. Tap + on any edge to add a vertex right there.", "اسحب مقبضًا لتحريكه. المس + على أي ضلع لإضافة رأس جديد في مكانه."), 12, ui.sub, false), ui.lp(-2, -2, 0, 6, 0, 0));
        Button ok = btn(ui.t("Done", "تم"), true, v -> { mode = SELECT; refreshBar(); moved(); refreshCard(); map.invalidate(); }); ok.setTextSize(13);
        // Insert after: new vertex exactly at the midpoint of the edge to the next vertex (wraps on closed shapes), selected and ready to drag.
        Button i = btn(ui.t("Insert after", "إدراج بعده"), false, v -> { store.pushUndo(); double[] cur = l.pts.get(vIdx), nxt = l.pts.get((vIdx + 1) % l.pts.size()); l.pts.add(vIdx + 1, midVertex(cur, nxt)); vIdx++; store.edited(); focusVertex(); changed(); }); i.setTextSize(13);
        Button d = btn(ui.t("Delete", "حذف"), false, v -> { int min = l.closed ? 3 : 2; if (l.pts.size() <= min) { Toast.makeText(a, ui.t("Shape needs at least ", "الشكل يحتاج ") + min + ui.t(" vertices", " رؤوس على الأقل"), Toast.LENGTH_SHORT).show(); return; } ui.confirmDelete(ui.t("Delete vertex", "حذف الرأس"), ui.t("Delete this vertex? You can undo until the project is closed.", "حذف الرأس؟ يمكن التراجع حتى إغلاق المشروع."), () -> { store.pushUndo(); l.pts.remove(vIdx); if (vIdx >= l.pts.size()) vIdx = l.pts.size() - 1; store.edited(); changed(); }); }); d.setTextSize(13); d.setTextColor(0xFFD64545); android.graphics.drawable.GradientDrawable dg = ui.round(ui.card, 12); dg.setStroke(ui.dp(2), 0xFFD64545); d.setBackground(dg);
        boolean canAfter = l.closed || vIdx < l.pts.size() - 1; i.setEnabled(canAfter); i.setAlpha(canAfter ? 1f : 0.4f);
        actionRow(card, 46, 8, ok, i, d);
    }

    // ------------------------------------------------------------ text
    void addText() {
        Store.SText x = new Store.SText(); x.crs = store.crsKey(); double[] en = toCrs(center()); x.e = en[0]; x.n = en[1]; x.layer = "TEXT"; x.text = "";
        textDialog(x);
    }
    private void textDialog(Store.SText x) {
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0); EditText v = a.edit(ui.t("Text", "النص"), false); v.setText(x.text); box.addView(v);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        ui.dlg(a).setTitle(store.texts.contains(x) ? ui.t("Edit text", "تعديل النص") : ui.t("Add text at map center", "إضافة نص في وسط الخريطة")).setView(box).setPositiveButton(ui.t("OK", "حسنًا"), (d, w) -> {
            String s = v.getText().toString().trim().replaceAll("[\\r\\n]", " "); if (s.isEmpty()) return;
            store.pushUndo(); x.text = s; if (!store.texts.contains(x)) { store.texts.add(x); selKind = 2; selIdx = store.texts.size() - 1; mode = SELECT; refreshBar(); }
            store.edited(); changed(); }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }

    // ------------------------------------------------------------ layers
    /** Add a layer definition (approved Dec 9). Returns false when the name is empty or already defined. */
    boolean addLayer(String name) {
        if (name == null) return false; name = name.trim();
        if (name.isEmpty() || store.layerDef(name) != null) return false;
        store.pushUndo(); store.layers.add(new Store.SLayer(name)); store.edited(); changed(); return true;
    }

    /** Rename a layer everywhere: definition plus every point, line and text on it. Returns false on clash or empty name. */
    boolean renameLayer(String key, String newName) {
        if (newName == null) return false; newName = newName.trim();
        if (newName.isEmpty() || newName.equals(key)) return false;
        if (store.layerDef(newName) != null) return false;
        for (Store.SPoint p : store.points) if (newName.equals(p.layer == null ? "" : p.layer)) return false;
        for (Store.SLine l : store.lines) if (newName.equals(l.layer == null ? "" : l.layer)) return false;
        for (Store.SText x : store.texts) if (newName.equals(x.layer == null ? "" : x.layer)) return false;
        store.pushUndo();
        Store.SLayer d = store.layerDef(key); if (d != null) d.name = newName;
        for (Store.SPoint p : store.points) if ((p.layer == null ? "" : p.layer).equals(key)) p.layer = newName;
        for (Store.SLine l : store.lines) if ((l.layer == null ? "" : l.layer).equals(key)) l.layer = newName;
        for (Store.SText x : store.texts) if ((x.layer == null ? "" : x.layer).equals(key)) x.layer = newName;
        store.edited(); changed(); return true;
    }

    /** Delete a layer: its definition goes and every entity on it moves to the default layer. One undo restores all. */
    void deleteLayer(String key) {
        store.pushUndo();
        Store.SLayer d = store.layerDef(key); if (d != null) store.layers.remove(d);
        for (Store.SPoint p : store.points) if ((p.layer == null ? "" : p.layer).equals(key)) p.layer = "";
        for (Store.SLine l : store.lines) if ((l.layer == null ? "" : l.layer).equals(key)) l.layer = "";
        for (Store.SText x : store.texts) if ((x.layer == null ? "" : x.layer).equals(key)) x.layer = "";
        store.hidden.remove(key); store.edited(); changed();
    }

    void setLayerProp(String key, int aci, String ltype, int weight) {
        store.pushUndo(); Store.SLayer d = store.layerDefOrAdd(key);
        if (aci >= 0) { d.color = aci; d.colorRgb = 0; }
        if (ltype != null) d.ltype = ltype;
        if (weight >= 0) d.weight = weight;
        store.edited(); changed();
    }

    void layersSheet() { layersSheet(layersBtn); }
    void layersSheet(View anchor) {
        if(ownsMapTaps()) return;
        hideDrawRow();
        Map<String, int[]> L = new TreeMap<>();
        for (Store.SPoint p : store.points) L.computeIfAbsent(layerOf(p), k -> new int[3])[0]++;
        for (Store.SLine l : store.lines) L.computeIfAbsent(l.layer == null || l.layer.isEmpty() ? "-" : l.layer, k -> new int[3])[1]++;
        for (Store.SText x : store.texts) L.computeIfAbsent(x.layer == null || x.layer.isEmpty() ? "TEXT" : x.layer, k -> new int[3])[2]++;
        LinearLayout b = ui.vbox(); Dialog[] h = new Dialog[1];
        b.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        if (L.isEmpty()) b.addView(ui.label(ui.t("No layers yet. Import a DXF or draw something.", "لا توجد طبقات بعد. استورد ملف DXF أو ارسم شيئًا."), 14, ui.sub, false));
        LinearLayout top = ui.hbox();   // approved layerfix25 (Dec 10): New layer / Show all / Hide all as three icon cells
        top.addView(iconCell("plus", null, ui.t("New layer", "طبقة جديدة"), ui.primary, true, v -> {
            LinearLayout bx = ui.vbox(); bx.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
            EditText ne = a.edit(ui.t("Layer name", "اسم الطبقة"), false); bx.addView(ne);
            ui.dlg(a).setTitle(ui.t("New layer", "طبقة جديدة")).setView(bx).setPositiveButton(ui.t("Add", "إضافة"), (d2, w2) -> {
                if (!addLayer(ne.getText().toString())) Toast.makeText(a, ui.t("Empty or duplicate name", "اسم فارغ أو مكرر"), Toast.LENGTH_SHORT).show();
                h[0].dismiss(); layersSheet();
            }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show(); }), new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(iconCell("eye", null, ui.t("Show all", "إظهار الكل"), ui.primary, !L.isEmpty(), v -> { store.hidden.clear(); store.saveView(); changedLayers(); h[0].dismiss(); layersSheet(); }), new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(iconCell("eyeoff", null, ui.t("Hide all", "إخفاء الكل"), ui.primary, !L.isEmpty(), v -> { store.hidden.addAll(L.keySet()); store.hidden.addAll(Arrays.asList("", "POINTS", "TEXT")); store.saveView(); changedLayers(); h[0].dismiss(); layersSheet(); }), new LinearLayout.LayoutParams(0, -2, 1f));
        uniformCaptions(top);
        b.addView(top, ui.lp(-1, -2, 0, 4, 0, 4));
        for (Map.Entry<String, int[]> en : L.entrySet()) {
            final String name = en.getKey(); final String key = name.equals("-") ? "" : name; int[] c = en.getValue(); boolean off = store.hidden.contains(key);
            LinearLayout r = ui.hbox(); r.setPadding(0, ui.dp(10), 0, ui.dp(10));
            View dot = new View(a); dot.setBackground(ui.round(off ? ui.line : layerColor(name), 6)); r.addView(dot, new LinearLayout.LayoutParams(ui.dp(14), ui.dp(14)));
            LinearLayout col = ui.vbox(); col.setPaddingRelative(ui.dp(12), 0, 0, 0);
            col.addView(ui.label(name, 15, off ? ui.sub : ui.text, true));
            List<String> parts = new ArrayList<>(); if (c[0] > 0) parts.add(c[0] + " " + ui.t(c[0] == 1 ? "point" : "points", "نقاط")); if (c[1] > 0) parts.add(c[1] + " " + ui.t(c[1] == 1 ? "line" : "lines", "خطوط")); if (c[2] > 0) parts.add(c[2] + " " + ui.t(c[2] == 1 ? "text" : "texts", "نصوص"));
            Store.SLayer ld = store.layerDef(key);
            if (ld != null) {
                List<String> extra = new ArrayList<>();
                if (ld.ltype != null && !ld.ltype.isEmpty() && !ld.ltype.equals("CONTINUOUS")) parts.add(ltypeLabel(ld.ltype));
                if (ld.weight > 0) parts.add(String.format(java.util.Locale.US, "%.2f", ld.weight / 100.0) + ui.t(" mm", " مم"));
            }
            col.addView(ui.label(android.text.TextUtils.join(" · ", parts), 12, ui.sub, false));
            col.setOnClickListener(v -> { h[0].dismiss(); layerOpsSheet(name, key); });
            r.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            r.addView(a.fab(off ? "eyeoff" : "eye", false, 40, v -> { if (store.hidden.contains(key)) store.hidden.remove(key); else store.hidden.add(key); store.saveView(); changedLayers(); h[0].dismiss(); layersSheet(); }), new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
            b.addView(r); b.addView(ui.divider());
        }
        b.addView(ui.label(ui.t("Tap a layer for options: rename, color, linetype, weight, zoom, delete.", "اضغط الطبقة للخيارات: إعادة تسمية، لون، نوع خط، سماكة، تقريب، حذف."), 11, ui.sub, false), ui.lp(-2, -2, 0, 8, 0, 0));
        h[0] = a.layerSheet(ui.t("Layers", "الطبقات"), store.projectName(), b, anchor);   // floating rounded panel with a pointer at its button (approved Dec 10)
    }

    private String ltypeLabel(String lt) {
        switch (lt == null ? "" : lt) {
            case "DASHED": return ui.t("Dashed", "متقطع");
            case "DOTTED": return ui.t("Dotted", "منقط");
            case "DASHDOT": return ui.t("Dashdot", "شرطة ونقطة");
            case "CENTER": return ui.t("Center", "محور");
            default: return ui.t("Continuous", "متصل");
        }
    }

    /** Layer options (approved Dec 9): one icon strip where every icon shows its function - visibility, color, linetype, weight, zoom, rename, delete.
        Color, linetype and weight expand INSIDE the sheet instead of opening another dialog (no menu opens a menu). */
    private void layerOpsSheet(String name, final String key) { layerOpsSheet(name, key, 0); }
    private void layerOpsSheet(final String name, final String key, final int expand) {
        LinearLayout b = ui.vbox();
        Store.SLayer d = store.layerDef(key);
        String sub = ui.t("Color ", "اللون ") + (d != null && d.color != 0 ? "ACI " + d.color : ui.t("Auto", "تلقائي")) + "  -  " + ltypeLabel(d == null ? "" : d.ltype) + "  -  " + (d != null && d.weight > 0 ? String.format(Locale.US, ui.t("%.2f mm", "%.2f مم"), d.weight / 100.0) : ui.t("Default weight", "سماكة افتراضية"));
        b.addView(ui.label(sub, 13, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 8));
        final Dialog[] h = new Dialog[1];
        final boolean hid = store.hidden.contains(key);
        LinearLayout strip = ui.hbox();   // two rows of big readable cells: captions stay full-size on one line (Basem, Dec 10: larger options, no mid-word breaks)
        strip.addView(iconCell("eye", null, hid ? ui.t("Show", "إظهار") : ui.t("Hide", "إخفاء"), ui.primary, true, v -> {
            if (hid) store.hidden.remove(key); else store.hidden.add(key); store.saveView(); changedLayers(); h[0].dismiss(); layerOpsSheet(name, key, expand); }, 26), new LinearLayout.LayoutParams(0, -2, 1f));
        strip.addView(iconCell("drop", null, ui.t("Color", "اللون"), ui.primary, true, v -> { h[0].dismiss(); layerOpsSheet(name, key, expand == 1 ? 0 : 1); }, 26), new LinearLayout.LayoutParams(0, -2, 1f));
        strip.addView(iconCell("dash", null, ui.t("Linetype", "نوع الخط"), ui.primary, true, v -> { h[0].dismiss(); layerOpsSheet(name, key, expand == 2 ? 0 : 2); }, 26), new LinearLayout.LayoutParams(0, -2, 1f));
        strip.addView(iconCell("wt", null, ui.t("Lineweight", "السماكة"), ui.primary, true, v -> { h[0].dismiss(); layerOpsSheet(name, key, expand == 3 ? 0 : 3); }, 26), new LinearLayout.LayoutParams(0, -2, ui.ar ? 1f : 1.35f));
        uniformCaptions(strip);
        b.addView(strip, ui.lp(-1, -2, 0, 0, 0, 2));
        View ldiv = new View(a); ldiv.setBackgroundColor(ui.dark ? 0x59FFFFFF : ui.line); b.addView(ldiv, new LinearLayout.LayoutParams(-1, ui.dp(1)));
        LinearLayout strip2 = ui.hbox();
        strip2.addView(iconCell("fit", null, ui.t("Zoom", "تقريب"), ui.primary, true, v -> { h[0].dismiss(); zoomLayer(key, name); }, 26), new LinearLayout.LayoutParams(0, -2, 1f));
        strip2.addView(iconCell("edit", null, ui.t("Rename", "إعادة تسمية"), ui.primary, true, v -> {
            LinearLayout bx = ui.vbox(); bx.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        bx.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
            EditText ne = a.edit("", false); ne.setText(name); field(bx,fieldLabel(ui.t("New name", "الاسم الجديد")),ne);
            ui.dlg(a).setTitle(ui.t("Rename layer", "إعادة تسمية الطبقة")).setView(bx).setPositiveButton(ui.t("Rename", "إعادة تسمية"), (d2, w2) -> {
                if (!renameLayer(key, ne.getText().toString())) Toast.makeText(a, ui.t("Name is empty or already used", "الاسم فارغ أو مستخدم"), Toast.LENGTH_SHORT).show();
                h[0].dismiss(); layersSheet();
            }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show(); }, 26), new LinearLayout.LayoutParams(0, -2, 1f));
        strip2.addView(iconCell("trash", null, ui.t("Delete", "حذف"), 0xFFD64545, true, v -> ui.dlg(a).setTitle(ui.t("Delete layer?", "حذف الطبقة؟")).setMessage(ui.t("Shapes on it move to the default layer. One undo brings them back.", "الأشكال عليها تنتقل للطبقة الافتراضية. تراجع واحد يعيدها."))
            .setPositiveButton(ui.t("Delete", "حذف"), (d2, w2) -> { deleteLayer(key); h[0].dismiss(); layersSheet(); }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show(), 26), new LinearLayout.LayoutParams(0, -2, 1f));
        uniformCaptions(strip2);
        b.addView(strip2, ui.lp(-1, -2, 0, 2, 0, 4));
        if (expand == 1) b.addView(layerColorRow(key, name, h), ui.lp(-1, -2, 0, 4, 0, 0));
        else if (expand == 2) b.addView(layerLtypeRow(key, name, h), ui.lp(-1, -2, 0, 4, 0, 0));
        else if (expand == 3) b.addView(layerWeightRow(key, name, h), ui.lp(-1, -2, 0, 4, 0, 0));
        h[0] = a.layerSheet(name, null, b, layersBtn);   // pointer keeps aiming at the Layers cell
    }

    /** Inline layer color swatches (approved mockups layers_inline23 / panel_icons23): the same real color ovals as the
        properties card - never text chips; a tap applies and collapses. */
    View layerColorRow(final String key, final String name, final Dialog[] h) {
        LinearLayout wrap = optionGrid("inlineColor");
        Store.SLayer d = store.layerDef(key); final int cur = d != null ? d.color : 0;
        swatchesInto(wrap, cur, aci -> { setLayerProp(key, aci, null, -1); h[0].dismiss(); layerOpsSheet(name, key, 0); });
        return wrap;
    }
    private View layerLtypeRow(final String key, final String name, final Dialog[] h) {
        Store.SLayer d = store.layerDef(key);
        return ltypeOptions(d == null || d.ltype == null ? "" : d.ltype,
                type -> { setLayerProp(key, -1, type, -1); h[0].dismiss(); layerOpsSheet(name, key, 0); });
    }
    private View layerWeightRow(final String key, final String name, final Dialog[] h) {
        Store.SLayer d = store.layerDef(key);
        return weightOptions(ui.t("Default", "افتراضي"), d != null ? d.weight : 0,
                weight -> { setLayerProp(key, -1, null, weight); h[0].dismiss(); layerOpsSheet(name, key, 0); });
    }

    private void changedLayers() { if (selKind == 1 && selIdx >= 0 && selIdx < store.lines.size() && store.hidden.contains(store.lines.get(selIdx).layer == null ? "" : store.lines.get(selIdx).layer)) clearSel(); a.afterEdit(); map.invalidate(); }

    private void zoomLayer(String key, String name) {
        List<GeoPoint> g = new ArrayList<>();
        for (Store.SPoint p : store.points) if (layerOf(p).equals(name)) { double[] q = p.latLon(); g.add(new GeoPoint(q[0], q[1])); }
        for (Store.SLine l : store.lines) if ((l.layer == null ? "" : l.layer).equals(key)) for (double[] d : lls(l)) g.add(new GeoPoint(d[0], d[1]));
        for (Store.SText x : store.texts) if ((x.layer == null || x.layer.isEmpty() ? "TEXT" : x.layer).equals(name)) { double[] q = x.latLon(); g.add(new GeoPoint(q[0], q[1])); }
        if (g.isEmpty()) return;
        if (g.size() == 1) { map.getController().setZoom(19.0); map.getController().setCenter(g.get(0)); }
        else { BoundingBox bb = BoundingBox.fromGeoPoints(g); map.post(() -> map.zoomToBoundingBox(bb.increaseByScale(1.3f), true)); }
    }

    // ------------------------------------------------------------ confirm dialogs
    /** Centered card dialog. styles: 0 filled, 1 outline, 2 plain text, 3 danger. */
    Dialog choice(String title, String msg, String[] labels, int[] styles, Runnable[] acts, boolean horizontal) {
        Dialog d = new Dialog(a); d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = ui.vbox(); box.setBackground(ui.round(ui.card, 22)); box.setPadding(ui.dp(20), ui.dp(20), ui.dp(20), ui.dp(16));
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        box.addView(ui.label(title, 20, ui.text, true));
        TextView m = ui.label(msg, 14, ui.sub, false); m.setLineSpacing(0, 1.2f); box.addView(m, ui.lp(-1, -2, 0, 10, 0, 14));
        LinearLayout row = horizontal ? ui.hbox() : ui.vbox();
        for (int i = 0; i < labels.length; i++) {
            final int k = i; View v;
            if (styles[i] == 2) { TextView t = ui.label(labels[i], 15, ui.sub, true); t.setGravity(Gravity.CENTER); t.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); t.setPadding(0, ui.dp(12), 0, ui.dp(6)); v = t; }
            else { Button b = ui.button(labels[i], styles[i] == 0 || styles[i] == 3); b.setMinHeight(0); b.setMinimumHeight(ui.dp(46)); if (styles[i] == 3) b.setBackground(ui.round(0xFFD64545, 12)); v = b; }
            v.setOnClickListener(x -> { d.dismiss(); if (acts[k] != null) acts[k].run(); });
            if (horizontal) row.addView(v, ui.lp(0, -2, i == 0 ? 0 : 4, 0, i == labels.length - 1 ? 0 : 4, 0)); else row.addView(v, ui.lp(-1, -2, 0, i == 0 ? 0 : 8, 0, 0));
            if (horizontal) ((LinearLayout.LayoutParams) v.getLayoutParams()).weight = 1;
        }
        box.addView(row);
        d.setContentView(box); Window w = d.getWindow(); w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT)); w.setLayout((int) (a.getResources().getDisplayMetrics().widthPixels * 0.9f), -2); w.setDimAmount(0.6f);
        d.show(); return d;
    }

    // ------------------------------------------------------------ overlay
    private final class DraftOverlay extends Overlay {
        final Paint ln = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG), dot = new Paint(Paint.ANTI_ALIAS_FLAG), tx = new Paint(Paint.ANTI_ALIAS_FLAG), halo = new Paint(Paint.ANTI_ALIAS_FLAG), pill = new Paint(Paint.ANTI_ALIAS_FLAG), pillS = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Point t0 = new Point(), t1 = new Point();
        DraftOverlay() {
            ln.setStyle(Paint.Style.STROKE); ln.setStrokeCap(Paint.Cap.ROUND); ln.setStrokeJoin(Paint.Join.ROUND); fill.setStyle(Paint.Style.FILL);
            tx.setTextSize(30); tx.setFakeBoldText(true); tx.setColor(Color.BLACK); halo.set(tx); halo.setStyle(Paint.Style.STROKE); halo.setStrokeWidth(7); halo.setColor(Color.WHITE);
            pill.setColor(Color.WHITE); pillS.setStyle(Paint.Style.STROKE); pillS.setStrokeWidth(3); pillS.setColor(0xFF4C88C8);
        }
        void label(Canvas c, float x, float y, String s) { label(c, x, y, s, false); }
        void label(Canvas c, float x, float y, String s, boolean sel) {
            Paint p = new Paint(tx); p.setTextSize(24); float w = p.measureText(s) + 20; RectF r = new RectF(x - w / 2, y - 18, x + w / 2, y + 18);
            if (store.prefs.getBoolean("labelBg", true)) {   // Text background setting (approved Dec 10)
                c.drawRoundRect(r, 18, 18, pill);
                Paint ring = new Paint(pillS); if (sel) ring.setColor(ORANGE);
                c.drawRoundRect(r, 18, 18, ring);
            } else { Paint h = new Paint(p); h.setStyle(Paint.Style.STROKE); h.setStrokeWidth(6); h.setColor(Color.WHITE); c.drawText(s, x - w / 2 + 10, y + 8, h); }   // bare text, light edge
            c.drawText(s, x - w / 2 + 10, y + 8, p);
        }
        final Paint textMarks = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path textCorners = new Path();
        void textSelectionCorners(Canvas c, Store.SText x, Projection pr) {
            double[] q = x.latLon(); pr.toPixels(new GeoPoint(q[0], q[1]), t0);
            // Match label() geometry: fixed 24px font, pill width +20 and baseline-centered height.
            float cx = t0.x + 6 + tx.measureText(x.text) / 2, cy = t0.y - 12;
            float saved = tx.getTextSize(); tx.setTextSize(24); float half = tx.measureText(x.text) / 2 + 10; tx.setTextSize(saved);
            float px = ui.dp(3), h = ui.dp(6), v = ui.dp(4);
            float left = cx - half - px, right = cx + half + px, top = cy - 18 - px, bottom = cy + 18 + px;
            Rect clip = c.getClipBounds();
            if (right < clip.left || left > clip.right || bottom < clip.top || top > clip.bottom) return;
            textCorners.rewind();
            for (int i = 0; i < 4; i++) {
                boolean l = (i & 1) == 0, t = i < 2;
                float sx = l ? left : right, sy = t ? top : bottom;
                textCorners.moveTo(sx, sy + (t ? v : -v)); textCorners.lineTo(sx, sy); textCorners.lineTo(sx + (l ? h : -h), sy);
            }
            textMarks.setStyle(Paint.Style.STROKE); textMarks.setStrokeJoin(Paint.Join.ROUND); textMarks.setStrokeCap(Paint.Cap.ROUND);
            textMarks.setStrokeWidth(ui.dp(3.4f)); textMarks.setColor(0xFF201518); c.drawPath(textCorners, textMarks);
            textMarks.setStrokeWidth(ui.dp(1.6f)); textMarks.setColor(0xFFFF9A45); c.drawPath(textCorners, textMarks);
        }
        /** The path alone, no point markers: for curves whose real vertices are only three. */
        void strokePath(Canvas c, Projection pr, List<double[]> p, int color, float w) {
            if (p.isEmpty()) return; Path path = new Path();
            for (int i = 0; i < p.size(); i++) { pr.toPixels(new GeoPoint(p.get(i)[0], p.get(i)[1]), t0); if (i == 0) path.moveTo(t0.x, t0.y); else path.lineTo(t0.x, t0.y); }
            ln.setColor(color); ln.setStrokeWidth(w); c.drawPath(path, ln);
        }
        /** Square anchors on the given points only. */
        void anchors(Canvas c, Projection pr, List<double[]> p, int color) {
            for (double[] q : p) { pr.toPixels(new GeoPoint(q[0], q[1]), t0); dot.setStyle(Paint.Style.FILL); dot.setColor(Color.WHITE); c.drawRect(t0.x - 11, t0.y - 11, t0.x + 11, t0.y + 11, dot); dot.setColor(color); c.drawRect(t0.x - 7, t0.y - 7, t0.x + 7, t0.y + 7, dot); }
        }
        /** True when the path actually turns at vertex i, so a joined arc keeps its line clean instead of a dot per segment. */
        private boolean corner(List<double[]> p, int i) { return DrawGeo.turnsAt(p, i); }
        void draw(Canvas c, Projection pr, List<double[]> p, boolean closed, int color, boolean sq, boolean lbl) {
            if (p.isEmpty()) return; Path path = new Path();
            for (int i = 0; i < p.size(); i++) { pr.toPixels(new GeoPoint(p.get(i)[0], p.get(i)[1]), t0); if (i == 0) path.moveTo(t0.x, t0.y); else path.lineTo(t0.x, t0.y); }
            if (closed && p.size() > 2) { path.close(); fill.setColor((color & 0x00FFFFFF) | 0x33000000); c.drawPath(path, fill); }
            ln.setColor(color); ln.setStrokeWidth(sq ? 8 : 6); c.drawPath(path, ln);
            boolean sparse = p.size() > 8;   // a joined arc is dozens of points: handles only on the real corners, not on every segment
            for (int i = 0; i < p.size(); i++) {
                if (sparse && !corner(p, i)) continue;
                pr.toPixels(new GeoPoint(p.get(i)[0], p.get(i)[1]), t0); dot.setStyle(Paint.Style.FILL); dot.setColor(Color.WHITE);
                if (sq) { c.drawRect(t0.x - 11, t0.y - 11, t0.x + 11, t0.y + 11, dot); dot.setColor(color); c.drawRect(t0.x - 7, t0.y - 7, t0.x + 7, t0.y + 7, dot); }
                else { c.drawCircle(t0.x, t0.y, 13, dot); dot.setColor(color); c.drawCircle(t0.x, t0.y, 9, dot); }
            }
            if (lbl) {
                int segs = closed ? p.size() : p.size() - 1;
                for (int i = 0; i < segs; i++) { double[] A = p.get(i), B = p.get((i + 1) % p.size());
                    pr.toPixels(new GeoPoint(A[0], A[1]), t0); pr.toPixels(new GeoPoint(B[0], B[1]), t1);
                    if (Math.hypot(t1.x - t0.x, t1.y - t0.y) > 90) label(c, (t0.x + t1.x) / 2f, (t0.y + t1.y) / 2f, Geo.fmt(Geo.segment(p, i)) + (ui.ar ? " م" : " m")); }
            }
        }
        /** Small "+" handles at edge midpoints: tap to insert a vertex there. */
        void midHandles(Canvas c, Projection pr, Store.SLine l) {
            Paint ring = new Paint(pillS); ring.setStrokeWidth(ui.dp(1.6f));
            Paint plus = new Paint(pillS); plus.setStrokeWidth(ui.dp(2)); plus.setStrokeCap(Paint.Cap.ROUND);
            int n = l.pts.size(); int segs = l.closed ? n : n - 1; float r = ui.dp(11);
            for (int k = 0; k < segs; k++) {
                double[] A = ll(l, k), B = ll(l, (k + 1) % n); pr.toPixels(new GeoPoint(A[0], A[1]), t0); pr.toPixels(new GeoPoint(B[0], B[1]), t1);
                if (Math.hypot(t1.x - t0.x, t1.y - t0.y) < ui.dp(48)) continue;
                float mx = (t0.x + t1.x) / 2f, my = (t0.y + t1.y) / 2f;
                dot.setStyle(Paint.Style.FILL); dot.setColor(Color.WHITE); c.drawCircle(mx, my, r, dot); c.drawCircle(mx, my, r, ring);
                c.drawLine(mx - r * 0.45f, my, mx + r * 0.45f, my, plus); c.drawLine(mx, my - r * 0.45f, mx, my + r * 0.45f, plus);
            }
        }
        /** Numbered vertex handles for edit mode: white with an accent ring, the selected one filled. */
        void handles(Canvas c, Projection pr, Store.SLine l) {
            Paint ring = new Paint(pillS); ring.setStrokeWidth(ui.dp(1.8f));
            Paint num = new Paint(tx); num.setTextSize(ui.dp(11)); num.setTextAlign(Paint.Align.CENTER); num.setColor(0xFF4C88C8);
            Paint numW = new Paint(num); numW.setColor(Color.WHITE);
            for (int i = 0; i < l.pts.size(); i++) {
                double[] q = ll(l, i); pr.toPixels(new GeoPoint(q[0], q[1]), t0); boolean selV = i == vIdx; float rr = ui.dp(selV ? 15 : 12);
                dot.setStyle(Paint.Style.FILL); dot.setColor(selV ? 0xFF4C88C8 : Color.WHITE);
                c.drawCircle(t0.x, t0.y, rr, dot); c.drawCircle(t0.x, t0.y, rr, ring);
                c.drawText(String.valueOf(i + 1), t0.x, t0.y + ui.dp(4), selV ? numW : num);
            }
        }
        /** Mid-edge "+" handles: tap inserts a vertex right there, ready to drag (approved mockup, Dec 8). */
        int hitMid(Store.SLine l, float x, float y) {
            Projection pr = map.getProjection(); int n = l.pts.size(); int segs = l.closed ? n : n - 1;
            for (int k = 0; k < segs; k++) {
                double[] A = ll(l, k), B = ll(l, (k + 1) % n); pr.toPixels(new GeoPoint(A[0], A[1]), t0); pr.toPixels(new GeoPoint(B[0], B[1]), t1);
                if (Math.hypot(t1.x - t0.x, t1.y - t0.y) < ui.dp(48)) continue;   // short edges get no handle
                double mx = (t0.x + t1.x) / 2.0, my = (t0.y + t1.y) / 2.0;
                if (Math.hypot(x - mx, y - my) < ui.dp(18)) return k;
            }
            return -1;
        }
        /** Insert a new vertex at the midpoint of edge k, select it. */
        void insertAtEdge(Store.SLine l, int k) {
            double[] cur = l.pts.get(k), nxt = l.pts.get((k + 1) % l.pts.size());
            l.pts.add(k + 1, midVertex(cur, nxt));
            vIdx = k + 1;
        }
        /** Nearest snap target (points and vertices, except the dragged one) within the snap distance of screen x,y, or null. */
        private double[] snapNear(float x, float y) {
            if (!snapOn) return null;
            Projection pr = map.getProjection(); double best = snapTolPx; double[] hit = null;
            if(a.projectPointsVisible())for (int i = 0; i < store.points.size(); i++) {
                Store.SPoint p = store.points.get(i); if (store.hidden.contains(layerOf(p))) continue;
                double[] q = p.latLon(); pr.toPixels(new GeoPoint(q[0], q[1]), t0); double d = Math.hypot(t0.x - x, t0.y - y);
                if (d < best) { best = d; hit = p.hasZ ? new double[]{q[0], q[1], p.z} : q; }
            }
            for (int li = 0; li < store.lines.size(); li++) {
                Store.SLine l = store.lines.get(li); if (store.hidden.contains(l.layer == null ? "" : l.layer)) continue;
                for (int k = 0; k < l.pts.size(); k++) {
                    if (selKind == 1 && li == selIdx && k == vIdx) continue;   // not onto itself
                    double[] q = ll(l, k); pr.toPixels(new GeoPoint(q[0], q[1]), t0); double d = Math.hypot(t0.x - x, t0.y - y);
                    if (d < best) { best = d; hit = l.pts.get(k).length > 2 ? new double[]{q[0], q[1], l.pts.get(k)[2]} : q; }
                }
            }
            return hit;
        }
        // ---- drag in select mode (approved mockup, Dec 8): text handle, arc anchors, circle centre and radius
        private double[] cpStart; private List<double[]> cpOrig; private int sdKind = 0, sdIdx = -1; private boolean sdUndo = false; private float sdDx, sdDy;
        /** Text box handle position in pixels: {handleX, handleY, anchorX, anchorY, boxRight}. */
        /** Break-at-point, two steps (approved Dec 9): step 1 picks the polyline, step 2 taps the split point on it; snap wins; one undo. */
        /** Step 2 candidate: the exact split point - a vertex when the tap lands on one, else an object snap, else the on-segment point. */
        void breakComputePoint(float x, float y, Projection pr, Point p0, Point p1) {
            Store.SLine l = store.lines.get(selIdx); int n = l.pts.size();
            breakVAt = -1; breakEN = null;
            if (breakT < 1e-9) breakVAt = breakSeg; else if (breakT > 1 - 1e-9 && !(l.closed && breakSeg == n - 1)) breakVAt = breakSeg + 1;
            if (breakVAt < 0) {
                double[] sn = snapNear(x, y);
                if (sn != null) {
                    double[] en = Crs.fromKey(l.crs).fromLatLon(sn[0], sn[1]);
                    for (int j = 0; j < n; j++) { double[] pt = l.pts.get(j); if (Math.hypot(pt[0] - en[0], pt[1] - en[1]) < 1e-6) { breakVAt = j; en = null; break; } }
                    if (breakVAt < 0) breakEN = en;
                }
                if (breakVAt < 0 && breakEN == null) {
                    double[] A = ll(l, breakSeg), B = ll(l, (breakSeg + 1) % n); pr.toPixels(new GeoPoint(A[0], A[1]), p0); pr.toPixels(new GeoPoint(B[0], B[1]), p1);
                    GeoPoint g = (GeoPoint) pr.fromPixels((int) Math.round(p0.x + breakT * (p1.x - p0.x)), (int) Math.round(p0.y + breakT * (p1.y - p0.y)));
                    breakEN = Crs.fromKey(l.crs).fromLatLon(g.getLatitude(), g.getLongitude());
                }
            }
        }

        private void breakTap(float x, float y) {
            Projection pr = map.getProjection(); Point p0 = new Point(), p1 = new Point();
            if (breakStage == 0 || selKind != 1 || selIdx < 0 || selIdx >= store.lines.size() || !store.lines.get(selIdx).isPlain()) {   // step 1: pick the polyline
                int bi = -1; double bd = ui.dp(28);
                for (int i = 0; i < store.lines.size(); i++) {
                    Store.SLine l = store.lines.get(i); if (!l.isPlain() || l.pts.size() < 2) continue;
                    if (store.hidden.contains(l.layer == null ? "" : l.layer)) continue;
                    int n = l.pts.size(), segs = l.closed ? n : n - 1;
                    for (int k = 0; k < segs; k++) {
                        double[] A = ll(l, k), B = ll(l, (k + 1) % n); pr.toPixels(new GeoPoint(A[0], A[1]), p0); pr.toPixels(new GeoPoint(B[0], B[1]), p1);
                        double dx = p1.x - p0.x, dy = p1.y - p0.y, len2 = dx * dx + dy * dy; if (len2 < 1e-6) continue;
                        double tt = ((x - p0.x) * dx + (y - p0.y) * dy) / len2; tt = Math.max(0, Math.min(1, tt));
                        double d = Math.hypot(x - (p0.x + tt * dx), y - (p0.y + tt * dy));
                        if (d < bd) { bd = d; bi = i; }
                    }
                }
                if (bi < 0) { Toast.makeText(a, ui.t("No polyline here", "لا يوجد بولي لاين هنا"), Toast.LENGTH_SHORT).show(); return; }
                selKind = 1; selIdx = bi; selSet.clear(); selPts.clear(); selTxts.clear(); selIns.clear();
                breakStage = 1; breakSeg = -1; breakVAt = -1; breakEN = null; refreshBar(); refreshCard(); map.invalidate();
                return;
            }
            int bi = selIdx, bk = -1; double bt = 0, bd = ui.dp(28);   // step 2: split the selected polyline at the tap
            Store.SLine l = store.lines.get(bi); int n = l.pts.size(), segs = l.closed ? n : n - 1;
            for (int k = 0; k < segs; k++) {
                double[] A = ll(l, k), B = ll(l, (k + 1) % n); pr.toPixels(new GeoPoint(A[0], A[1]), p0); pr.toPixels(new GeoPoint(B[0], B[1]), p1);
                double dx = p1.x - p0.x, dy = p1.y - p0.y, len2 = dx * dx + dy * dy; if (len2 < 1e-6) continue;
                double tt = ((x - p0.x) * dx + (y - p0.y) * dy) / len2; tt = Math.max(0, Math.min(1, tt));
                double d = Math.hypot(x - (p0.x + tt * dx), y - (p0.y + tt * dy));
                if (d < bd) { bd = d; bk = k; bt = tt; }
            }
            if (bk < 0) { Toast.makeText(a, ui.t("Tap on the selected polyline", "المس البولي لاين المحدد"), Toast.LENGTH_SHORT).show(); return; }
            breakSeg = bk; breakT = bt; breakComputePoint(x, y, pr, p0, p1);   // drop the marker - the cut waits for Cut here (approved breakfix25, Dec 10)
            refreshCard(); map.invalidate();
        }

        float[] textHandle(Store.SText x, Projection pr) {
            double[] q = x.latLon(); Point t = new Point(); pr.toPixels(new GeoPoint(q[0], q[1]), t);
            float w = tx.measureText(x.text); return new float[]{t.x + 6 + w / 2, t.y - tx.getTextSize() / 2, t.x, t.y, t.x + 6 + w};
        }
        private boolean selDrag(MotionEvent e, MapView mv) {
            Projection pr = mv.getProjection(); float x = e.getX(), y = e.getY(); Point t = new Point();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    sdKind = 0; sdIdx = -1; sdUndo = false;
                    if (selKind == 2 && selIdx >= 0 && selIdx < store.texts.size()) {
                        float[] h = textHandle(store.texts.get(selIdx), pr);
                        if (Math.hypot(x - h[0], y - h[1]) < ui.dp(26)) { sdKind = 1; sdDx = h[2] - x; sdDy = h[3] - y; return true; }
                    } else if (selKind == 1 && selIdx >= 0 && selIdx < store.lines.size()) {
                        Store.SLine l = store.lines.get(selIdx);
                        if (copyActive() && !l.pts.isEmpty()) {
                            double[] ce = centreOf(l), q = Crs.fromKey(l.crs).toLatLon(ce[0], ce[1]); pr.toPixels(new GeoPoint(q[0], q[1]), t);
                            if (Math.hypot(x - t.x, y - t.y) < ui.dp(32)) {
                                GeoPoint g0 = (GeoPoint) pr.fromPixels((int) x, (int) y); cpStart = Crs.fromKey(l.crs).fromLatLon(g0.getLatitude(), g0.getLongitude());
                                cpOrig = new ArrayList<>(); for (double[] d : l.pts) cpOrig.add(d.clone()); sdKind = 5; return true;
                            }
                        }
                        if (l.isArc() && l.pts.size() >= 3) {
                            int best = -1; double bd = ui.dp(26);
                            for (int i = 0; i < 3; i++) { double[] q = ll(l, i); pr.toPixels(new GeoPoint(q[0], q[1]), t); double d = Math.hypot(x - t.x, y - t.y); if (d < bd) { bd = d; best = i; } }
                            if (best >= 0) { sdKind = 2; sdIdx = best; vIdx = best; return true; }
                        } else if (l.isCloud() && !l.pts.isEmpty()) {   // cloud disc: drag the whole cloud like a text (approved Dec 9)
                            double[] ce = centreOf(l), q = Crs.fromKey(l.crs).toLatLon(ce[0], ce[1]); pr.toPixels(new GeoPoint(q[0], q[1]), t);
                            if (Math.hypot(x - t.x, y - t.y) < ui.dp(26)) {
                                GeoPoint g0 = (GeoPoint) pr.fromPixels((int) x, (int) y); cpStart = Crs.fromKey(l.crs).fromLatLon(g0.getLatitude(), g0.getLongitude());
                                cpOrig = new ArrayList<>(); for (double[] d : l.pts) cpOrig.add(d.clone()); sdKind = 6; return true;
                            }
                        } else if (l.isCircle() && !l.pts.isEmpty()) {
                            double[] q = ll(l, 0); pr.toPixels(new GeoPoint(q[0], q[1]), t); float rp = pr.metersToPixels((float) l.param);
                            if (Math.hypot(x - (t.x + rp), y - t.y) < ui.dp(26)) { sdKind = 4; return true; }
                            if (Math.hypot(x - t.x, y - t.y) < ui.dp(26)) { sdKind = 3; return true; }
                        }
                    }
                    return false;
                }
                case MotionEvent.ACTION_MOVE: {
                    if (sdKind == 0) return false;
                    if (sdKind == 5) {
                        Store.SLine l5 = store.lines.get(selIdx); GeoPoint g5 = (GeoPoint) pr.fromPixels((int) x, (int) y); double[] e5 = Crs.fromKey(l5.crs).fromLatLon(g5.getLatitude(), g5.getLongitude());
                        for (int i = 0; i < l5.pts.size(); i++) { double[] o = cpOrig.get(i); l5.pts.get(i)[0] = o[0] + e5[0] - cpStart[0]; l5.pts.get(i)[1] = o[1] + e5[1] - cpStart[1]; }
                        mv.invalidate(); return true;
                    }
                    if (!sdUndo) { store.pushUndo(); sdUndo = true; }
                    if (sdKind == 6) {   // cloud drag: move every vertex by the finger delta, one undo step
                        Store.SLine l6 = store.lines.get(selIdx); GeoPoint g6 = (GeoPoint) pr.fromPixels((int) x, (int) y); double[] e6 = Crs.fromKey(l6.crs).fromLatLon(g6.getLatitude(), g6.getLongitude());
                        for (int i = 0; i < l6.pts.size(); i++) { double[] o = cpOrig.get(i); l6.pts.get(i)[0] = o[0] + e6[0] - cpStart[0]; l6.pts.get(i)[1] = o[1] + e6[1] - cpStart[1]; }
                        mv.invalidate(); return true;
                    }
                    if (sdKind == 1) {
                        Store.SText tx0 = store.texts.get(selIdx); GeoPoint g = (GeoPoint) pr.fromPixels((int) (x + sdDx), (int) (y + sdDy));
                        double[] en = Crs.fromKey(store.crsKey()).fromLatLon(g.getLatitude(), g.getLongitude()); tx0.crs = store.crsKey(); tx0.e = en[0]; tx0.n = en[1];
                    } else {
                        Store.SLine l = store.lines.get(selIdx);
                        double[] sn = sdKind == 4 ? null : snapNear(x, y);
                        GeoPoint g = sn != null ? new GeoPoint(sn[0], sn[1]) : (GeoPoint) pr.fromPixels((int) x, (int) y);
                        double[] en = Crs.fromKey(l.crs).fromLatLon(g.getLatitude(), g.getLongitude());
                        if (sdKind == 2) { double[] pt = l.pts.get(sdIdx); pt[0] = en[0]; pt[1] = en[1]; }
                        else if (sdKind == 3) { double[] pt = l.pts.get(0); pt[0] = en[0]; pt[1] = en[1]; }
                        else { double[] c0 = l.pts.get(0); double r = Math.hypot(en[0] - c0[0], en[1] - c0[1]); if (r > 0.001) l.param = r; }
                    }
                    mv.invalidate(); return true;
                }
                case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: {
                    if (sdKind == 0) return false;
                    boolean moved = sdUndo; sdKind = 0; sdIdx = -1; sdUndo = false;
                    if (moved) { store.edited(); changed(); } else mv.invalidate();
                    return true;
                }
                default: return sdKind != 0;
            }
        }
        /** Drag a vertex handle to move it (snap + loupe while dragging). One undo step covers insert-plus-drag or the whole drag. */
        @Override public boolean onTouchEvent(MotionEvent e, MapView mv) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) hideDrawRow();
            if(joinPreview!=null || cornerOp!=0) return false; // no edit handles or selection changes during preview/picks
            if (mode == SELECT && breakOp && breakStage == 1 && breakSeg >= 0 && breakDrag(e, mv)) return true;   // drag the cut marker (breakfix25)
            if (mode == SELECT && selKind == 1 && selIdx >= 0 && selIdx < store.lines.size() && selSet.isEmpty() && cornerOp == 0 && !copyActive()) {   // pinch to scale the selected shape (approved Dec 9)
                Store.SLine sl = store.lines.get(selIdx);
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_POINTER_DOWN:
                        if (e.getPointerCount() == 2 && nearShape(e.getX(0), e.getY(0), sl, ui.dp(48)) && nearShape(e.getX(1), e.getY(1), sl, ui.dp(48))) {
                            pinchScale = true; cancelBoxPending(); boxArm = false; boxActive = false;
                            pinchLastDist = (float) Math.hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0));
                            store.pushUndo();   // one undo restores the shape as it was before the gesture
                            return true;
                        }
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if (pinchScale && e.getPointerCount() >= 2) {
                            float d = (float) Math.hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0));
                            if (pinchLastDist > 1 && d > 1) { pinchScaleBy(sl, d / pinchLastDist); pinchLastDist = d; mv.invalidate(); }
                            return true;
                        }
                        break;
                    case MotionEvent.ACTION_POINTER_UP:
                        if (pinchScale) { pinchScale = false; store.edited(); changed(); refreshCard(); return true; }
                        break;
                    case MotionEvent.ACTION_CANCEL:
                        if (pinchScale) { pinchScale = false; return true; }
                        break;
                    default: break;
                }
            }
            if (mode == SELECT && selDrag(e, mv)) return true;   // handle drags (incl. a circle's centre) win over box select
            if (mode == SELECT && cornerOp == 0 && !copyActive()) {   // box select lives in Select (merged, approved Dec 10): LONG PRESS on empty space, then drag; a quick drag never arms, so pans always pan
                // Gesture arbitration (device bug Dec 9): the overlay NEVER consumes ACTION_DOWN while merely arming the box.
                // A consumed DOWN starves the map's own pan detector of the gesture start, so a plain drag stopped panning
                // (the view only jumped on later events) and empty-space taps never reached pick(). The overlay only starts
                // consuming once the long press has actually armed; everything before that falls through to the map.
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        boxActive = false; boxArm = false; boxX0 = boxX1 = e.getX(); boxY0 = boxY1 = e.getY();
                        boxPending = e.getPointerCount() == 1 && selKind != 2 && !hitShape(e.getX(), e.getY());
                        if (boxPending) mv.postDelayed(boxArmRun, android.view.ViewConfiguration.getLongPressTimeout());
                        return false;   // the map owns the gesture until the box actually arms
                    case MotionEvent.ACTION_POINTER_DOWN:
                        cancelBoxPending();
                        if (boxArm) { boxArm = false; boxActive = false; mv.invalidate(); }
                        return false;   // two fingers always mean the map's pan/zoom
                    case MotionEvent.ACTION_MOVE:
                        if (boxPending && !boxArm && Math.hypot(e.getX() - boxX0, e.getY() - boxY0) > ui.dp(10)) cancelBoxPending();   // moved before the long press: a pan, not a box
                        if (boxArm) {
                            boxX1 = e.getX(); boxY1 = e.getY();
                            if (!boxActive && Math.hypot(boxX1 - boxX0, boxY1 - boxY0) > ui.dp(8)) boxActive = true;
                            if (boxActive) mv.invalidate();
                            return true;   // armed: the rubber band owns the rest of the gesture
                        }
                        return false;   // still arming: the map keeps its gesture (a still finger pans nothing)
                    case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                        cancelBoxPending();
                        if (boxArm) {
                            boolean was = boxActive; boxArm = false; boxActive = false;
                            if (was) {   // right drag = window (fully inside), left drag = crossing (touched)
                                applyBoxSelect(Math.min(boxX0, boxX1), Math.min(boxY0, boxY1), Math.max(boxX0, boxX1), Math.max(boxY0, boxY1), boxX1 >= boxX0, mv);
                                mv.invalidate();
                            } else {
                                openSpotCard(boxX0, boxY0);   // press and release without dragging: the location card (Basem, Dec 27)
                            }
                            return true;
                        }
                        return false;   // a plain tap: the map's detector completes it and pick() runs
                    default: break;
                }
            }
            if (mode == VERTEX && selKind == 1 && selIdx >= 0 && selIdx < store.lines.size()) {
                Store.SLine l = store.lines.get(selIdx);
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: {
                        int hit = hitVertex(l, e.getX(), e.getY());
                        if (hit >= 0) { vDrag = true; vUndo = false; if (hit != vIdx) { vIdx = hit; refreshCard(); } mv.invalidate(); return true; }
                        int mid = hitMid(l, e.getX(), e.getY());
                        if (mid >= 0) { store.pushUndo(); insertAtEdge(l, mid); vDrag = true; vUndo = true; refreshCard(); mv.invalidate(); return true; }
                        break;
                    }
                    case MotionEvent.ACTION_MOVE:
                        if (vDrag) {
                            if (!vUndo) { store.pushUndo(); vUndo = true; }
                            double[] sn = snapNear(e.getX(), e.getY());
                            dragSnap = sn != null; dragX = e.getX(); dragY = e.getY();
                            GeoPoint g;
                            if (sn != null) g = new GeoPoint(sn[0], sn[1]);
                            else g = (GeoPoint) mv.getProjection().fromPixels((int) e.getX(), (int) e.getY());
                            double[] en = Crs.fromKey(l.crs).fromLatLon(g.getLatitude(), g.getLongitude());
                            if (sn != null && sn.length > 2) l.pts.set(vIdx, new double[]{en[0], en[1], sn[2]});
                            else { double[] pt = l.pts.get(vIdx); pt[0] = en[0]; pt[1] = en[1]; }
                            if (loupe != null) { loupe.setVisibility(loupeOn ? View.VISIBLE : View.GONE); loupe.invalidate(); }
                            mv.invalidate(); return true;
                        }
                        break;
                    case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                        if (vDrag) { vDrag = false; if (loupe != null) loupe.setVisibility(View.GONE); if (vUndo) { store.edited(); changed(); } else { refreshCard(); mv.invalidate(); } return true; }
                        break;
                    default: break;
                }
            }
            return super.onTouchEvent(e, mv);
        }
        @Override public void draw(Canvas c, MapView mv, boolean shadow) {
            if (shadow) return; Projection pr = mv.getProjection();
            // texts
            for (int i = 0; i < store.texts.size(); i++) {
                Store.SText x = store.texts.get(i); if (store.hidden.contains(x.layer == null || x.layer.isEmpty() ? "TEXT" : x.layer)) continue;
                double[] q = x.latLon(); pr.toPixels(new GeoPoint(q[0], q[1]), t0); boolean s = selKind == 2 && selIdx == i;
                if (mv.getZoomLevelDouble() < 14 && !s) continue;
                label(c, t0.x + 6 + tx.measureText(x.text) / 2, t0.y - 12, x.text, s);   // dark text on a solid white pill on ANY base map and theme (device feedback Dec 9)
                if (s) {   // selected text: blue box and a drag handle (move it with the finger)
                    float[] hh = textHandle(x, pr); Paint bx = new Paint(Paint.ANTI_ALIAS_FLAG); bx.setStyle(Paint.Style.STROKE); bx.setStrokeWidth(ui.dp(1.5f)); bx.setColor(0xFF4C88C8);
                    c.drawRect(t0.x + 2, t0.y - tx.getTextSize() - ui.dp(2), hh[4] + 4, t0.y + ui.dp(4), bx);
                    moveHandle(c, hh[0], hh[1], ui.dp(15));
                }
            }
            if (!selTxts.isEmpty() && mv.getZoomLevelDouble() >= 14) {
                for (int i : selTxts) {
                    if (i < 0 || i >= store.texts.size()) continue;
                    Store.SText x = store.texts.get(i);
                    if (store.hidden.contains(x.layer == null || x.layer.isEmpty() ? "TEXT" : x.layer)) continue;
                    textSelectionCorners(c, x, pr);
                }
            }
            if (joinPreview==null && !selSet.isEmpty()) {   // box-select members all highlighted (approved Dec 9)
                for (int mi : selSet) {
                    if (mi < 0 || mi >= store.lines.size()) continue; Store.SLine ml = store.lines.get(mi);
                    if (ml.isArc() && ml.pts.size() >= 3) { strokePath(c, pr, tessellated(ml), ORANGE, 6); anchors(c, pr, java.util.Arrays.asList(ll(ml, 0), ll(ml, 1), ll(ml, 2)), ORANGE); }   // the curve, with its three real points only (Basem, Dec 29)
                    else if (ml.isCloud()) strokePath(c, pr, cloudPath(ml), ORANGE, 6);
                    else if (ml.isCircle() && !ml.pts.isEmpty()) { double[] q = ll(ml, 0); pr.toPixels(new GeoPoint(q[0], q[1]), t0); ln.setColor(ORANGE); ln.setStrokeWidth(6); c.drawCircle(t0.x, t0.y, pr.metersToPixels((float) ml.param), ln); }
                    else draw(c, pr, lls(ml), ml.closed, ORANGE, false, true);
                }
            }
            if (!selIns.isEmpty()) {   // tapped or boxed blocks: an orange frame around each (Basem, Dec 10)
                Paint ib = new Paint(Paint.ANTI_ALIAS_FLAG); ib.setStyle(Paint.Style.STROKE); ib.setStrokeWidth(5); ib.setColor(ORANGE);
                for (int mi : selIns) {
                    if (mi < 0 || mi >= store.inserts.size()) continue;
                    float[] bb = insScreenBounds(store.inserts.get(mi), pr); if (bb == null) continue;
                    c.drawRoundRect(new android.graphics.RectF(bb[0] - 8, bb[1] - 8, bb[2] + 8, bb[3] + 8), 10, 10, ib);
                }
            }
            if (spotLat != null) { Point sp = new Point(); pr.toPixels(new GeoPoint(spotLat, spotLon), sp); SpotCard.marker(c, sp.x, sp.y, ui); }
            if (boxActive) {   // rubber band: blue window / green crossing, tinted (AutoCAD colours, approved Dec 9)
                Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG); boolean win = boxX1 >= boxX0;
                float rx0 = Math.min(boxX0, boxX1), ry0 = Math.min(boxY0, boxY1), rx1 = Math.max(boxX0, boxX1), ry1 = Math.max(boxY0, boxY1);
                bp.setStyle(Paint.Style.FILL); bp.setColor(win ? 0x334C88C8 : 0x332FA84F); c.drawRect(rx0, ry0, rx1, ry1, bp);
                bp.setStyle(Paint.Style.STROKE); bp.setStrokeWidth(3); bp.setColor(win ? 0xFF4C88C8 : 0xFF2FA84F); c.drawRect(rx0, ry0, rx1, ry1, bp);
            }
            if (joinPreview==null && selKind == 1 && selIdx >= 0 && selIdx < store.lines.size()) { Store.SLine l = store.lines.get(selIdx);
                if (l.isCircle() && !l.pts.isEmpty()) {
                    double[] q = ll(l, 0); pr.toPixels(new GeoPoint(q[0], q[1]), t0);
                    ln.setColor(ORANGE); ln.setStrokeWidth(6); c.drawCircle(t0.x, t0.y, pr.metersToPixels((float) l.param), ln);
                    dot.setStyle(Paint.Style.FILL); dot.setColor(Color.WHITE); c.drawCircle(t0.x, t0.y, 13, dot); dot.setColor(ORANGE); c.drawCircle(t0.x, t0.y, 9, dot);
                    label(c, t0.x, t0.y - pr.metersToPixels((float) l.param) - 26, ui.ar ? "نق " + Geo.fmt(l.param) + " م" : "R " + Geo.fmt(l.param) + " m");
                    float rpx = pr.metersToPixels((float) l.param); dot.setStyle(Paint.Style.FILL); dot.setColor(Color.WHITE); c.drawRect(t0.x + rpx - 11, t0.y - 11, t0.x + rpx + 11, t0.y + 11, dot); dot.setColor(ORANGE); c.drawRect(t0.x + rpx - 7, t0.y - 7, t0.x + rpx + 7, t0.y + 7, dot);   // radius handle
                } else if (l.isArc() && l.pts.size() >= 3) {
                    Point qa = new Point(), qm = new Point(), qb = new Point();
                    pr.toPixels(new GeoPoint(ll(l, 0)[0], ll(l, 0)[1]), qa); pr.toPixels(new GeoPoint(ll(l, 1)[0], ll(l, 1)[1]), qm); pr.toPixels(new GeoPoint(ll(l, 2)[0], ll(l, 2)[1]), qb);
                    List<double[]> seg = DrawGeo.arcTessellate(qa.x, qa.y, qm.x, qm.y, qb.x, qb.y);   // pixel space = same circle the map draws
                    Path ap = new Path(); for (int k = 0; k < seg.size(); k++) { if (k == 0) ap.moveTo((float) seg.get(k)[0], (float) seg.get(k)[1]); else ap.lineTo((float) seg.get(k)[0], (float) seg.get(k)[1]); }
                    ln.setColor(ORANGE); ln.setStrokeWidth(8); c.drawPath(ap, ln);
                    Point[] an = {qa, qm, qb};   // three anchors only: start, on-arc, end
                    for (Point q : an) { dot.setStyle(Paint.Style.FILL); dot.setColor(Color.WHITE); c.drawRect(q.x - 11, q.y - 11, q.x + 11, q.y + 11, dot); dot.setColor(ORANGE); c.drawRect(q.x - 7, q.y - 7, q.x + 7, q.y + 7, dot); }
                } else {
                    // The selected shape keeps its own colour inside an orange halo, so a colour change is visible at once (Basem, Dec 29)
                    strokePath(c, pr, lls(l), 0x66CF5E12, 11);
                    draw(c, pr, lls(l), l.closed, Aci.lineColor(l, ui.dark), mode != VERTEX && l.isPlain(), true);
                }
                if (mode == VERTEX) { handles(c, pr, l); midHandles(c, pr, l); }
                if (l.isCloud() && !l.pts.isEmpty() && !copyActive()) { double[] ce = centreOf(l); double[] q = Crs.fromKey(l.crs).toLatLon(ce[0], ce[1]); pr.toPixels(new GeoPoint(q[0], q[1]), t0); moveHandle(c, t0.x, t0.y, ui.dp(15)); }   // cloud move disc (approved Dec 9)
                if (copyActive() && l == copyShape && !l.pts.isEmpty()) { double[] ce = centreOf(l); double[] q = Crs.fromKey(l.crs).toLatLon(ce[0], ce[1]); pr.toPixels(new GeoPoint(q[0], q[1]), t0); moveHandle(c, t0.x, t0.y, ui.dp(18)); } }
            if (drawing() && mode != VERTEX && !draft.isEmpty()) {
                if (mode == CIRCLE) {
                    double[] q = draft.get(0); pr.toPixels(new GeoPoint(q[0], q[1]), t0);
                    double[] tg = target(); pr.toPixels(new GeoPoint(tg[0], tg[1]), t1);
                    float rr = (float) Math.hypot(t1.x - t0.x, t1.y - t0.y);
                    ln.setColor(ORANGE); ln.setStrokeWidth(6); c.drawCircle(t0.x, t0.y, rr, ln);
                    dot.setStyle(Paint.Style.FILL); dot.setColor(Color.WHITE); c.drawCircle(t0.x, t0.y, 13, dot); dot.setColor(ORANGE); c.drawCircle(t0.x, t0.y, 9, dot);
                    if (rr > 90) label(c, t0.x, t0.y - rr - 26, ui.ar ? "نق " + Geo.fmt(Geo.length(java.util.Arrays.asList(draft.get(0), target()), false)) + " م" : "R " + Geo.fmt(Geo.length(java.util.Arrays.asList(draft.get(0), target()), false)) + " m");
                } else if (mode == RECT) {
                    Crs rc = Crs.fromKey(store.crsKey()); double[] tg = target(); List<double[]> k = DrawGeo.rectCorners(rc.fromLatLon(draft.get(0)[0], draft.get(0)[1]), rc.fromLatLon(tg[0], tg[1]));
                    if (k != null) { List<double[]> kk = new ArrayList<>(); for (double[] d : k) kk.add(rc.toLatLon(d[0], d[1])); draw(c, pr, kk, true, ORANGE, false, true); }
                    double[] q0 = draft.get(0); pr.toPixels(new GeoPoint(q0[0], q0[1]), t0); dot.setStyle(Paint.Style.FILL); dot.setColor(Color.WHITE); c.drawCircle(t0.x, t0.y, 13, dot); dot.setColor(ORANGE); c.drawCircle(t0.x, t0.y, 9, dot);
                } else if (mode == ARC && arcSidePreview() != null) {
                    draw(c, pr, arcSidePreview(), false, ORANGE, false, true);
                    for (double[] q : new double[][]{draft.get(0), draft.get(1)}) {
                        pr.toPixels(new GeoPoint(q[0], q[1]), t0); dot.setStyle(Paint.Style.FILL); dot.setColor(Color.WHITE); c.drawCircle(t0.x, t0.y, 13, dot); dot.setColor(ORANGE); c.drawCircle(t0.x, t0.y, 9, dot);
                    }
                } else {
                    List<double[]> p = new ArrayList<>(draft); boolean live = !measured; if (live) p.add(target());
                    if (curveDraw && mode == LINE && p.size() >= 3) draw(c, pr, smoothPath(p, 12), false, ORANGE, false, true);
                    else draw(c, pr, p, mode == AREA, ORANGE, false, true);
                }
            }
            if(joinPreview!=null) {
                JoinPreview p=joinPreview; List<double[]> path=new ArrayList<>();
                for(double[] q:p.plan.points) path.add(p.crs.toLatLon(q[0],q[1]));
                Path outline=new Path();
                for(int i=0;i<path.size();i++) { double[] q=path.get(i); pr.toPixels(new GeoPoint(q[0],q[1]),t0); if(i==0) outline.moveTo(t0.x,t0.y); else outline.lineTo(t0.x,t0.y); }
                if(p.plan.closed) outline.close();
                ln.setColor(0xFF178747); ln.setStrokeWidth(ui.dp(2)); c.drawPath(outline,ln);
                Paint mark=new Paint(Paint.ANTI_ALIAS_FLAG); mark.setStyle(Paint.Style.STROKE); mark.setStrokeWidth(ui.dp(2)); mark.setColor(0xFFCF5E12);
                for(Weld.Joint j:p.plan.joints) if(j.gap>Weld.SAME || j.zStep()) {
                    double[] q=p.crs.toLatLon((j.a[0]+j.b[0])/2,(j.a[1]+j.b[1])/2);
                    pr.toPixels(new GeoPoint(q[0],q[1]),t0); c.drawCircle(t0.x,t0.y,ui.dp(9),mark);
                }
            }
            if (cornerOp != 0 && cornerFirst >= 0 && cornerFirst < store.lines.size()) {   // two-object edit: first object highlighted, live preview until confirmed (Dec 9)
                Store.SLine lf = store.lines.get(cornerFirst);
                draw(c, pr, lls(lf), lf.closed, ORANGE, false, true);
                if (cornerPrev != null) {
                    Crs cc = Crs.fromKey(lf.crs); List<double[]> pll = new ArrayList<>();
                    for (double[] en : cornerPrev) pll.add(cc.toLatLon(en[0], en[1]));
                    draw(c, pr, pll, false, 0xFF2FA84F, false, true);
                }
            }
            if (breakOp && breakStage == 1 && selKind == 1 && selIdx >= 0 && selIdx < store.lines.size() && breakSeg >= 0) {   // the draggable cut marker (approved breakfix25, Dec 10)
                Store.SLine bl = store.lines.get(selIdx); double[] mp = breakMarkerEN(bl);
                if (mp != null) {
                    double[] q = Crs.fromKey(bl.crs).toLatLon(mp[0], mp[1]); pr.toPixels(new GeoPoint(q[0], q[1]), t0);
                    Paint mk = new Paint(Paint.ANTI_ALIAS_FLAG); mk.setStyle(Paint.Style.STROKE);
                    mk.setStrokeWidth(ui.dp(3)); mk.setColor(Color.WHITE); c.drawCircle(t0.x, t0.y, ui.dp(14), mk);
                    mk.setStrokeWidth(ui.dp(2)); mk.setColor(0xFFE8590C); c.drawCircle(t0.x, t0.y, ui.dp(12), mk);
                    c.drawLine(t0.x - ui.dp(18), t0.y, t0.x + ui.dp(18), t0.y, mk); c.drawLine(t0.x, t0.y - ui.dp(18), t0.x, t0.y + ui.dp(18), mk);
                }
            }
        }
    }

    /** Where the loupe looks: the dragged vertex handle during vertex drag, or the CUT MARKER during a break drag
        (Basem, Dec 10: العدسه ملهاش علاقه بالاداه - it magnified the finger spot while the marker sat elsewhere). */
    float[] loupeSamplePx() {
        if (breakDragOn && selKind == 1 && selIdx >= 0 && selIdx < store.lines.size()) {
            Store.SLine l = store.lines.get(selIdx); double[] mp = breakMarkerEN(l);
            if (mp != null) {
                double[] q = Crs.fromKey(l.crs).toLatLon(mp[0], mp[1]); android.graphics.Point px = new android.graphics.Point();
                map.getProjection().toPixels(new GeoPoint(q[0], q[1]), px);
                return new float[]{px.x, px.y};
            }
        }
        return new float[]{dragX, dragY};
    }

    // ------------------------------------------------------------ loupe
    /** Magnifier above the finger while a vertex handle is dragged: x3 vector content around the finger spot,
     *  crosshair (green when snap has caught a target), clamped clear of the button rail (approved mockup, Dec 8). */
    private final class LoupeView extends View {
        LoupeView() { super(a); }
        @Override protected void onDraw(Canvas c) {
            if (!vDrag && !breakDragOn) return;   // the cut-marker drag gets the loupe too (Basem, Dec 10: فين مرايه الزوم فى اداه بريك)
            float R = ui.dp(56), Z = 3f;
            float w = getWidth();
            float[] smp = loupeSamplePx(); float sx = smp[0], sy = smp[1];
            float cx = sx, cy = sy - R - ui.dp(70);
            float minCx = R + ui.dp(66), maxCx = w - R - ui.dp(66);
            float rl = a.railLeftPx(), rr = a.railRightPx();
            if (rl > w / 2f) maxCx = Math.min(maxCx, rl - R - ui.dp(10));        // rail on the right: stay left of it
            else if (rr > 0) minCx = Math.max(minCx, rr + R + ui.dp(10));        // rail on the left: stay right of it
            if (cx < minCx) cx = minCx; if (cx > maxCx) cx = maxCx;
            if (cy < R + ui.dp(8)) cy = R + ui.dp(8);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.FILL); p.setColor(0xCC12171C); c.drawCircle(cx, cy, R, p);
            c.save();
            Path clip = new Path(); clip.addCircle(cx, cy, R, Path.Direction.CW); c.clipPath(clip);
            Projection pr = map.getProjection(); Point t = new Point();
            for (int i = 0; i < store.lines.size(); i++) {
                Store.SLine l = store.lines.get(i); if (store.hidden.contains(l.layer == null ? "" : l.layer)) continue;
                boolean sel = selKind == 1 && i == selIdx;
                Paint lp = new Paint(Paint.ANTI_ALIAS_FLAG); lp.setStyle(Paint.Style.STROKE); lp.setStrokeCap(Paint.Cap.ROUND);
                lp.setColor(sel ? ORANGE : Aci.lineColor(l, a.darkMap())); lp.setStrokeWidth(sel ? 9 : 6);
                Path path = new Path();
                for (int k = 0; k < l.pts.size(); k++) {
                    double[] q = ll(l, k); pr.toPixels(new GeoPoint(q[0], q[1]), t);
                    float x = cx + (t.x - sx) * Z, y = cy + (t.y - sy) * Z;
                    if (k == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                if (l.closed) path.close();
                c.drawPath(path, lp);
            }
            if(a.projectPointsVisible())for (int i = 0; i < store.points.size(); i++) {
                Store.SPoint sp = store.points.get(i); if (store.hidden.contains(layerOf(sp))) continue;
                double[] q = sp.latLon(); pr.toPixels(new GeoPoint(q[0], q[1]), t);
                float x = cx + (t.x - sx) * Z, y = cy + (t.y - sy) * Z;
                p.setColor(Color.WHITE); c.drawCircle(x, y, 12, p);
                p.setColor(0xFF14532D); c.drawCircle(x, y, 8, p);
            }
            if (selKind == 1 && selIdx >= 0 && selIdx < store.lines.size()) {
                Store.SLine l = store.lines.get(selIdx); Paint hp = new Paint(Paint.ANTI_ALIAS_FLAG);
                for (int k = 0; k < l.pts.size(); k++) {
                    double[] q = ll(l, k); pr.toPixels(new GeoPoint(q[0], q[1]), t);
                    float x = cx + (t.x - sx) * Z, y = cy + (t.y - sy) * Z;
                    boolean selV = k == vIdx;
                    hp.setStyle(Paint.Style.FILL); hp.setColor(selV ? 0xFF4C88C8 : Color.WHITE); c.drawCircle(x, y, selV ? 15 : 11, hp);
                    hp.setStyle(Paint.Style.STROKE); hp.setStrokeWidth(ui.dp(1.5f)); hp.setColor(0xFF4C88C8); c.drawCircle(x, y, selV ? 15 : 11, hp);
                }
            }
            c.restore();
            if (breakDragOn) {   // the cut marker itself at the loupe center; green when the snap has caught a vertex
                Paint mk = new Paint(Paint.ANTI_ALIAS_FLAG); mk.setStyle(Paint.Style.STROKE);
                mk.setStrokeWidth(ui.dp(3)); mk.setColor(Color.WHITE); c.drawCircle(cx, cy, ui.dp(20), mk);
                mk.setStrokeWidth(ui.dp(2)); mk.setColor(dragSnap ? 0xFF2F9E44 : 0xFFE8590C); c.drawCircle(cx, cy, ui.dp(17), mk);
                c.drawLine(cx - ui.dp(24), cy, cx + ui.dp(24), cy, mk); c.drawLine(cx, cy - ui.dp(24), cx, cy + ui.dp(24), mk);
            } else {
                Paint xh = new Paint(Paint.ANTI_ALIAS_FLAG); xh.setStyle(Paint.Style.STROKE); xh.setStrokeWidth(ui.dp(1.6f));
                xh.setColor(dragSnap ? 0xFF2F9E44 : Color.WHITE);
                float r1 = ui.dp(14);
                c.drawLine(cx - r1 * 1.6f, cy, cx - r1 * 0.5f, cy, xh); c.drawLine(cx + r1 * 0.5f, cy, cx + r1 * 1.6f, cy, xh);
                c.drawLine(cx, cy - r1 * 1.6f, cx, cy - r1 * 0.5f, xh); c.drawLine(cx, cy + r1 * 0.5f, cx, cy + r1 * 1.6f, xh);
                if (dragSnap) { xh.setStrokeWidth(ui.dp(2.4f)); c.drawRect(cx - r1 * 0.55f, cy - r1 * 0.55f, cx + r1 * 0.55f, cy + r1 * 0.55f, xh); }
            }
            Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG); ring.setStyle(Paint.Style.STROKE);
            ring.setColor(Color.WHITE); ring.setStrokeWidth(ui.dp(3)); c.drawCircle(cx, cy, R, ring);
            ring.setColor(dragSnap ? 0xFF2F9E44 : 0xFF4C88C8); ring.setStrokeWidth(ui.dp(1.5f)); c.drawCircle(cx, cy, R - ui.dp(2), ring);
        }
    }
}
