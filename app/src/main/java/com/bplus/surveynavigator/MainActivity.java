// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.Manifest;
import android.app.Activity;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.UriPermission;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.hardware.*;
import android.location.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.MapTileProviderArray;
import org.osmdroid.tileprovider.MapTileProviderBasic;
import org.osmdroid.tileprovider.modules.TileWriter;
import org.osmdroid.tileprovider.modules.MapTileApproximater;
import org.osmdroid.tileprovider.modules.MapTileDownloader;
import org.osmdroid.tileprovider.modules.MapTileFilesystemProvider;
import org.osmdroid.tileprovider.modules.MapTileModuleProviderBase;
import org.osmdroid.tileprovider.modules.NetworkAvailabliltyCheck;
import org.osmdroid.tileprovider.tilesource.*;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.util.MapTileIndex;
import org.osmdroid.views.MapView;
import org.osmdroid.views.Projection;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Overlay;
import org.osmdroid.views.overlay.TilesOverlay;

import java.io.*;
import java.util.*;

public class MainActivity extends Activity implements LocationListener, SensorEventListener {
    private static final int REQ_LOC = 11, REQ_IMPORT = 12, REQ_SAVE = 13, REQ_CONV_FILE = 14, REQ_GEOID_FILE = 15, REQ_KMZ_VIEW = 16;
    private KmzViewerUi kmzViewer;
    private byte[] pendingBytes;
    private String pendingExport, pendingMime;
    // Both flags and the picker payload belong to the UI thread.
    private boolean exportPreparing, exportPickerOpen;
    Store store; Ui ui;
    private FrameLayout content; private final View[] panels = new View[4]; private View guidePanel; private int tab = 0;
    private LinearLayout nav;
    private static final int SETTINGS_TAB = 3;
    /** The Mode choices stay open under their row while the user is in Settings. */
    private boolean modeOpen;
    /** Simple mode hides the Select and Edit tools and the lower half of the shape card. */
    boolean simple() { return store.prefs.getBoolean("simpleMode", false); }
    private ScrollView settingsScroll;
    private LinearLayout settingsCards;
    private boolean settingsAdvanced;
    int settingsAnchorForTest() { return settingsAnchor; }
    int settingsOffsetForTest() { return settingsOffset; }
    private int settingsAnchor = -1;
    private int settingsOffset;
    private boolean guiding = false, guideMap = false;
    FrameLayout locFab; private LinearLayout mapPositionCol; android.widget.PopupWindow addPopup, attrPopup; View attrSegBtn;
    final Rect addMenuBounds = new Rect();
    ElementLabelMenu elementLabelMenu;
    private List<Rect> elementLabelObstacles = java.util.Collections.emptyList();
    List<String> displayedElementLabels(){return mapOverlay.elementLabels.names();}
    List<Point> displayedLineLeaderTips(){return mapOverlay.elementLabels.leaderTips();}
    private MapFollow mapFollow;
    private boolean mapForeground;
    int workItems = 0;   // how many things workBounds() found (points + shape vertices + texts)
    // map
    MapView map; private MapOverlay mapOverlay; private TilesOverlay labelOverlay;
    private View mapNormalTop, mapNormalFabs, mapGuideTop, mapGuideBottom, mapGuideFabs, emptyCard; View selCard;   // selCard package-visible for tests
    private TextView selTitle, mapDistChip, mapGuideInfo, mapGuideTitle; LinearLayout selSub;   // selSub package-visible for tests
    LinearLayout styleSeg;
    private boolean fitted = false;
    // The camera survives a recreate. Without this the map fell back to the whole-country default
    // every time a setting rebuilt the activity (Basem, Dec 28: الزوم بيرجع لبعيد).
    private double restoreLat = Double.NaN, restoreLon = Double.NaN, restoreZoom = Double.NaN;
    private FitCameraIcon mainFitIcon;
    int selected = -1; private Location loc; private float heading = 0; private boolean hasHeading = false;
    private LocationManager lm; private SensorManager sm;
    private MockLocationUi mockUi;
    private EarthworkUi earthwork;
    private GradeUi gradeUi;
    private TextView fieldMapBanner;
    private long fieldMockGeneration=-1, fieldMinFixNs;
    private boolean foreignMock;
    private final Runnable fieldMonitor=this::refreshFieldSimulation;
    private boolean arrivedNotified = false;
    private View compassDirections, mapDirections;
    private StakeView stakeView; private TextView stakeDist, stakeNE, stakeAcc, stakeName, stakeMsg; TextView stakeTarget, mapGuideTarget;   // package-visible for tests
    private LinearLayout pointsList; private String pointFilter = ""; private EditText filterBox;
    private boolean msMode = false; private final java.util.LinkedHashSet<Integer> msSel = new java.util.LinkedHashSet<>(); private LinearLayout msBar;
    CadUi cad;
    private final List<TextView> chipLabels = new ArrayList<>();
    private static final int LIGHT_STATUS = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTaskDescription(new android.app.ActivityManager.TaskDescription("B+ GeoCAD Studio"));
        store = new Store(this); ui = new Ui(this, store); kmzViewer = new KmzViewerUi(this);
        store.onProblem = k -> runOnUiThread(() -> problemNotice(k));
        if (store.dirty && store.projects().isEmpty()) new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> problemNotice("save"), 900);
        if (store.badProject) { store.badProject = false; new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> problemNotice("bad"), 900); }
        Configuration.getInstance().setUserAgentValue(getPackageName() + "/" + BuildConfig.VERSION_NAME);
        File base = new File(getFilesDir(), "osm"); base.mkdirs();
        Configuration.getInstance().setOsmdroidBasePath(base);
        Configuration.getInstance().setOsmdroidTileCache(new File(base, "tiles"));
        lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        MockLocationService.recover(this);
        if(MockLocationService.awaitsFresh(this))fieldMinFixNs=android.os.SystemClock.elapsedRealtimeNanos();
        mockUi=new MockLocationUi(this);
        sm = (SensorManager) getSystemService(SENSOR_SERVICE);
        getWindow().setStatusBarColor(ui.bg); getWindow().setNavigationBarColor(ui.dark ? ui.bg : ui.card);
        getWindow().getDecorView().setSystemUiVisibility(ui.dark ? 0 : (LIGHT_STATUS | (Build.VERSION.SDK_INT >= 26 ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0)));
        if (b != null) {
            tab = Math.max(0, Math.min(panels.length - 1, b.getInt("activeTab", 0)));
            settingsAdvanced = b.getBoolean("settingsAdvanced");
            settingsAnchor = b.getInt("settingsAnchor", -1);
            settingsOffset = b.getInt("settingsOffset");
            restoreLat = b.getDouble("mapLat", Double.NaN); restoreLon = b.getDouble("mapLon", Double.NaN); restoreZoom = b.getDouble("mapZoom", Double.NaN);
        }
        buildUi();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQ_LOC);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        rememberSettingsPlace();
        out.putInt("activeTab", tab);
        out.putBoolean("settingsAdvanced", settingsAdvanced);
        out.putInt("settingsAnchor", settingsAnchor);
        out.putInt("settingsOffset", settingsOffset);
        if (map != null) { out.putDouble("mapLat", map.getMapCenter().getLatitude()); out.putDouble("mapLon", map.getMapCenter().getLongitude()); out.putDouble("mapZoom", map.getZoomLevelDouble()); }
    }

    @Override public void onBackPressed() {
        if (msMode) { msMode = false; msSel.clear(); refreshPoints(); return; }
        if (guiding) { setGuiding(false); return; }
        if (tab != 0) { showTab(0); return; }
        if (cad != null && cad.mode != CadUi.SELECT) { cad.setMode(CadUi.SELECT); return; }
        if (cad != null && cad.propsCard) { cad.closePropsCard(); return; }   // Back leaves the Properties card for the shape card (Basem, Dec 31)
        if (cad != null && cad.cancelPendingEdit()) return;
        if (cad != null && cad.selKind != 0) { cad.clearSel(); return; }
        if (store.dirty) { leaveGuard(() -> finish()); return; }
        super.onBackPressed();
    }

    /** If there are unsaved edits, asks Save / Don't save / Back, then runs next. */
    void leaveGuard(Runnable next) {
        if(cad!=null) cad.cancelPendingEdit();
        if (!store.dirty) { next.run(); return; }
        cad.choice(ui.t("Save changes?", "حفظ التعديلات؟"),
                ui.t("You have changes in the project \u201c", "عندك تعديلات في المشروع \u00ab") + store.projectName() + ui.t("\u201d. If you save, they stay in the project every time you open it.", "\u00bb. لو حفظت تبقى في المشروع كل ما تفتحه."),
                new String[]{ui.t("Save", "حفظ"), ui.t("Don't save", "عدم الحفظ"), ui.t("Back to map", "رجوع للخريطة")}, new int[]{0, 1, 2},
                new Runnable[]{() -> { if (store.save()) { updateChips(); next.run(); } }, () -> { if (store.discard()) { cad.clearSel(); afterEdit(); next.run(); } }, null}, false);
    }

    void afterEdit() { if (mainFitIcon != null) mainFitIcon.clear(); refreshAll(); updateChips(); if (cad != null) cad.updateUndo(); }
    void deselectPoint() { selected = -1; updateSelCard(); if (map != null) map.invalidate(); }
    /** Fix the map point selection after points were removed from the store by index (e.g. a CAD bar delete). */
    void pointsRemoved(java.util.List<Integer> removed) { if (selected < 0) return; if (removed.contains(Integer.valueOf(selected))) { deselectPoint(); return; } int shift = 0; for (int r : removed) if (r < selected) shift++; selected -= shift; updateSelCard(); }
    // ------------------------------------------------------------ small view helpers
    Icon icon(String n, int sizeDp, int color) { Icon i = new Icon(this, n, color); i.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp))); return i; }
    FrameLayout fab(String ic, boolean accent, int sizeDp, View.OnClickListener l) {
        FrameLayout f = new FrameLayout(this); f.setBackground(ui.round(accent ? ui.primary : ui.card, sizeDp / 2f)); f.setElevation(ui.dp(3));
        Icon i = new Icon(this, ic, accent ? ui.onPrimary : ui.primary);
        f.addView(i, new FrameLayout.LayoutParams(ui.dp(sizeDp * 0.5f), ui.dp(sizeDp * 0.5f), Gravity.CENTER));
        f.setOnClickListener(l); return f;
    }
    private interface IntCb { void on(int i); }
    private LinearLayout segmented(String[] labels, int active, IntCb cb) {
        LinearLayout s = ui.hbox(); s.setBackground(ui.round(ui.card, 14)); s.setElevation(ui.dp(2)); s.setPadding(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(3));
        for (int i = 0; i < labels.length; i++) {
            TextView t = ui.label(labels[i], 13, i == active ? ui.onPrimary : ui.sub, true); t.setGravity(Gravity.CENTER); t.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            t.setPadding(ui.dp(14), ui.dp(7), ui.dp(14), ui.dp(7));
            if (i == active) t.setBackground(ui.round(ui.primary, 11));
            final int k = i; t.setOnClickListener(v -> cb.on(k));
            s.addView(t);
        }
        return s;
    }
    private LinearLayout settingRow(String ic, String title, String value, View.OnClickListener l) {
        LinearLayout r = ui.hbox(); r.setPadding(0, ui.dp(13), 0, ui.dp(13));
        r.addView(icon(ic, 22, ui.primaryInk)); r.addView(ui.label(title, 15, ui.text, false), new LinearLayout.LayoutParams(0, -2, 1f));
        ((LinearLayout.LayoutParams) r.getChildAt(1).getLayoutParams()).setMarginStart(ui.dp(14)); ((LinearLayout.LayoutParams) r.getChildAt(1).getLayoutParams()).setMarginEnd(ui.dp(8));
        if (value != null) r.addView(ui.label(value, 13, ui.sub, false));
        Icon ch = icon("prev", 16, ui.sub); ((LinearLayout.LayoutParams) ch.getLayoutParams()).setMarginStart(ui.dp(6)); if (ui.ar) { } else ch.set("next");
        r.addView(ch);
        r.setOnClickListener(l); return r;
    }
    /** Panel transparency slider (Basem Dec 10): 40-100% opaque in steps of 5, live percent; applies to every card, panel and sheet. */
    private LinearLayout alphaRow() {
        LinearLayout col = ui.vbox(); col.setPadding(0, ui.dp(10), 0, ui.dp(6));
        LinearLayout top = ui.hbox();
        top.addView(icon("eye", 22, ui.primaryInk));
        TextView lab = ui.label(ui.t("Panel transparency", "شفافية القوائم"), 15, ui.text, false);
        top.addView(lab, new LinearLayout.LayoutParams(0, -2, 1f));
        ((LinearLayout.LayoutParams) lab.getLayoutParams()).setMarginStart(ui.dp(14));
        final TextView val = ui.label("", 13, ui.sub, false); top.addView(val);
        col.addView(top);
        final int cur = Math.max(40, Math.min(100, store.prefs.getInt("panelAlpha", 85)));
        val.setText(cur + "%");
        android.widget.SeekBar sb = new android.widget.SeekBar(this); sb.setMax(12); sb.setProgress((cur - 40) / 5); ui.tint(sb);
        sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar s2, int pr, boolean fromUser) { val.setText((40 + pr * 5) + "%"); }
            @Override public void onStartTrackingTouch(android.widget.SeekBar s2) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar s2) { store.prefs.edit().putInt("panelAlpha", 40 + s2.getProgress() * 5).apply(); recreate(); }
        });
        col.addView(sb, new LinearLayout.LayoutParams(-1, -2));
        return col;
    }

    /** The menu accent he picked in Settings (Basem, Dec 28): "yellow" is the app's own approved accent. */
    private String menuAccent() {
        String k = store.prefs.getString("menuAccent", "blue");
        return java.util.Arrays.asList(Ui.ACCENT_KEYS).contains(k) ? k : "blue";
    }

    private String menuAccentLabel(String k) {
        if ("blue".equals(k)) return ui.t("Blue", "أزرق");
        if ("green".equals(k)) return ui.t("Green", "أخضر");
        if ("orange".equals(k)) return ui.t("Orange", "برتقالي");
        if ("purple".equals(k)) return ui.t("Purple", "بنفسجي");
        return ui.t("Yellow", "أصفر");
    }

    /** The menu colour as the app's own dropdown: a list of colours, each with its swatch and name, ticked where it is in use (Basem, Dec 28). */
    private Dialog menuAccentSheet() {
        LinearLayout body = ui.vbox();
        final String cur = menuAccent();
        for (int i = 0; i < Ui.ACCENT_KEYS.length; i++) {
            final String k = Ui.ACCENT_KEYS[i];
            int[] ac = Ui.accent(k);
            LinearLayout r = ui.hbox(); r.setPadding(ui.dp(4), ui.dp(12), ui.dp(4), ui.dp(12)); r.setTag("menu-accent-" + k);
            View sw = new View(this); sw.setBackground(ui.round(ac[0], 8));
            r.addView(sw, new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)));
            TextView t = ui.label(menuAccentLabel(k), 15, k.equals(cur) ? ui.primaryInk : ui.text, k.equals(cur));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f); tp.setMarginStart(ui.dp(14)); r.addView(t, tp);
            if (k.equals(cur)) r.addView(icon("check", 18, ui.primaryInk));
            r.setOnClickListener(v -> { store.prefs.edit().putString("menuAccent", k).apply(); if (accentSheet != null) accentSheet.dismiss(); recreate(); });
            body.addView(r);
            if (i != Ui.ACCENT_KEYS.length - 1) body.addView(ui.divider());
        }
        accentSheet = sheet(ui.t("Menu colour", "لون القوائم"), null, body, null, null);
        return accentSheet;
    }

    private View title(String s, View right) {
        LinearLayout r = ui.hbox(); r.setPadding(ui.dp(16), ui.dp(30), ui.dp(16), ui.dp(8));
        r.addView(ui.label(s, 20, ui.text, true), new LinearLayout.LayoutParams(0, -2, 1f));
        if (right != null) r.addView(right);
        return r;
    }

    /** Bottom sheet with a title and content. */
    Dialog sheet(String titleText, String subText, View body, String okText, Runnable ok) { return sheet(titleText, subText, body, okText, ok, false); }

    /** Bottom sheet; floating = rounded panel hovering above the bottom bar with the map visible above it (approved layerfix25, Dec 10). */
    Dialog sheet(String titleText, String subText, View body, String okText, Runnable ok, boolean floating) {
        return sheet(titleText, subText, body, okText, ok, floating, false);
    }
    Dialog layerSheet(String title, String subtitle, View body) { return layerSheet(title, subtitle, body, null); }
    Dialog layerSheet(String title, String subtitle, View body, View anchor) { return sheet(title, subtitle, body, null, null, true, true, anchor); }
    private Dialog sheet(String titleText, String subText, View body, String okText, Runnable ok, boolean floating, boolean preserveSelection) { return sheet(titleText, subText, body, okText, ok, floating, preserveSelection, null); }
    /** Floating sheet wrap: reserves bottom space and draws a pointer triangle at the button that opened the sheet (approved Dec 10: كل قائمة يطلع منها مثلث على زرارها). */
    private final class PointerWrap extends FrameLayout {
        View anchor;
        boolean pointUp;
        private final int[] buttonOrigin = new int[2], wrapOrigin = new int[2];
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path path = new android.graphics.Path();
        PointerWrap() { this(ui.card); }
        PointerWrap(int color) { super(MainActivity.this); paint.setColor(color); }
        @Override protected void dispatchDraw(Canvas c) {
            super.dispatchDraw(c);
            if (anchor == null || !anchor.isShown()) return;
            anchor.getLocationOnScreen(buttonOrigin); getLocationOnScreen(wrapOrigin);
            float half = ui.dp(11), base = pointUp ? getPaddingTop() : getHeight() - getPaddingBottom();
            float tipY = pointUp ? ui.dp(1) : getHeight() - ui.dp(1);
            float tipX = Math.max(0, Math.min(getWidth(), buttonOrigin[0] + anchor.getWidth() / 2f - wrapOrigin[0]));
            float center = Math.max(half, Math.min(getWidth() - half, tipX));
            path.reset(); path.moveTo(center - half, base); path.lineTo(center + half, base); path.lineTo(tipX, tipY); path.close(); c.drawPath(path, paint);
        }
    }
    private Dialog sheet(String titleText, String subText, View body, String okText, Runnable ok, boolean floating, boolean preserveSelection, View anchor) {
        return sheet(titleText, subText, body, okText, ok, floating, preserveSelection, anchor, null);
    }

    private Dialog sheet(String titleText, String subText, View body, String okText, Runnable ok, boolean floating, boolean preserveSelection, View anchor, Dialog parentSheet) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = ui.vbox(); box.setBackground(floating ? ui.round(ui.card, 22) : new TopRound(ui.card, ui.dp(22))); box.setPadding(ui.dp(18), ui.dp(floating ? 22 : 14), ui.dp(18), ui.dp(16));   // ui.round takes dp (the double conversion bulged the corners, Dec 10)
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        if (!floating) {
            View grip = new View(this); grip.setBackground(ui.round(ui.line, 2));
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(ui.dp(40), ui.dp(4)); gp.gravity = Gravity.CENTER_HORIZONTAL; gp.bottomMargin = ui.dp(12); box.addView(grip, gp);
        }
        box.addView(ui.label(titleText, 17, ui.text, true));
        if (subText != null) box.addView(ui.label(subText, 12, ui.sub, false));
        ScrollView sv = new ScrollView(this); sv.addView(body);
        box.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        if (okText != null) {
            Button b = ui.button(okText, true); b.setOnClickListener(v -> { d.dismiss(); if (ok != null) ok.run(); });
            box.addView(b, ui.lp(-1, -2, 0, 10, 0, 0));
        }
        if (floating) {
            PointerWrap wrap = new PointerWrap();
            wrap.anchor = anchor;
            wrap.pointUp = preserveSelection && anchor != null && anchor != cad.layersBtn;
            int side = preserveSelection ? 0 : ui.dp(12), pointer = ui.dp(anchor != null ? 8 : 10);
            wrap.setPadding(side, wrap.pointUp ? pointer : 0, side, wrap.pointUp ? 0 : pointer);
            wrap.addView(box); d.setContentView(wrap);
        }
        else d.setContentView(box);
        Window w = d.getWindow(); w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        if (floating) {   // centered card of the same width as the selection cards (approved Dec 10)
            int sw = getResources().getDisplayMetrics().widthPixels;
            w.setLayout(preserveSelection ? cad.primaryMenuWidth() : Math.min(sw - ui.dp(76), ui.dp(360)), -2);
            w.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        } else { w.setLayout(-1, -2); w.setGravity(Gravity.BOTTOM); }
        if (preserveSelection) {
            // Layers and its options should leave the map at its normal brightness.
            // Keep the same modal window, dismissal, and covered-control handling.
            w.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0f);
        } else w.setDimAmount(0.45f);
        android.view.WindowManager.LayoutParams lp = w.getAttributes(); lp.y = (cad.zoomBaseMargin > 0 ? cad.zoomBaseMargin : ui.dp(84)) + ui.dp(62); w.setAttributes(lp);   // first guess: nav bar + CAD bar; corrected after layout below
        // Unrelated sheets still replace previous ones. A field picker is part of its parent form.
        dismissSheetsAbove(parentSheet);
        if (parentSheet != null) sheetParents.put(d, parentSheet);
        if (parentSheet == null && !preserveSelection && cad.mode == CadUi.SELECT) cad.closeCard();   // selection cards close; an in-progress drawing (draft, cloud) survives behind the modal sheet and resumes on dismiss
        d.show();
        if (floating) {   // the nav bar is measured only after layout: re-position above nav + CAD bar and aim the pointer (device feedback Dec 10: sheets were clipped into the bar)
            final Window ww = w;
            ww.getDecorView().post(() -> {
                if (!d.isShowing()) return;
                int below = 0;
                if (nav != null && nav.getVisibility() == View.VISIBLE) below = nav.getHeight() > 0 ? nav.getHeight() : ui.dp(62);
                android.view.WindowManager.LayoutParams lp2 = ww.getAttributes();
                lp2.y = below + (cad.zoomBaseMargin > 0 ? cad.zoomBaseMargin : ui.dp(84));
                ww.setAttributes(lp2);
            });
        }
        openSheet = d;
        if (preserveSelection) {
            selectionOwningSheet = d;
            layerSheetCover = box;
            // Dialog and map are separate windows. Recheck after its real content is placed.
            box.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                private final Rect last = new Rect();
                private final int[] origin = new int[2];
                @Override public boolean onPreDraw() {
                    box.getLocationOnScreen(origin);
                    int l = origin[0], t = origin[1], r = l + box.getWidth(), b = t + box.getHeight();
                    if (last.left != l || last.top != t || last.right != r || last.bottom != b) {
                        last.set(l, t, r, b);
                        map.postInvalidateOnAnimation();
                    }
                    return true;
                }
            });
            cad.refreshBar(); cad.refreshCard(); updateSelCard();
        }
        d.setOnDismissListener(x -> {
            if(mockUi!=null)mockUi.dismissed(d);
            Dialog parent = sheetParents.remove(d);
            if (openSheet == d) {
                if (d.getWindow().getDecorView().findViewWithTag("placesPanel") != null) stopPlaceSearch();
                openSheet = parent != null && parent.isShowing() ? parent : null;
            }
            if (selectionOwningSheet == d) {
                selectionOwningSheet = null;
                layerSheetCover = null;
                map.postInvalidateOnAnimation();
                map.post(() -> { if (openSheet == null) { cad.refreshBar(); cad.refreshCard(); updateSelCard(); } });
            }
        });
        return d;
    }

    private static final class TopRound extends android.graphics.drawable.Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final float r;
        TopRound(int color, float r) { p.setColor(color); this.r = r; }
        @Override public void draw(Canvas c) { Rect b = getBounds(); c.drawRoundRect(new RectF(b.left, b.top, b.right, b.bottom + r), r, r, p); }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    // ------------------------------------------------------------ coordinate system sheet
    private static final String[][] CRS_COMMON = {{"UTM:38", "UTM 38N", "الرياض · القصيم · EPSG:32638", "Riyadh · Qassim · EPSG:32638"},
            {"UTM:37", "UTM 37N", "جدة · مكة · المدينة · KSA-GRF17 / NGN · EPSG:32637", "Jeddah · Makkah · Madinah · KSA-GRF17 / NGN · EPSG:32637"},
            {"UTM:39", "UTM 39N", "الدمام · الأحساء · EPSG:32639", "Dammam · Al-Ahsa · EPSG:32639"},
            {"GEO", "WGS84", "خط الطول / العرض", "Longitude / latitude"}};
    private static final String[][] CRS_ADV = {{"UTM:36", "UTM 36N", "EPSG:32636", "EPSG:32636"}, {"UTM:40", "UTM 40N", "EPSG:32640", "EPSG:32640"}};

    private interface CrsCb { void on(Crs c); }

    String country() {
        String c = store.prefs.getString("country", null);
        if (c != null) return c;
        String loc = java.util.Locale.getDefault().getCountry();
        for (String x : CrsCatalog.COUNTRY_CODES) if (x.equals(loc)) return x;
        return "SA";
    }

    private View crsSheetBody(String title, String current, Dialog[] holder, Dialog parentSheet, CrsCb cb) {
        LinearLayout body = ui.vbox();
        String ctry = country();
        int ci = java.util.Arrays.asList(CrsCatalog.COUNTRY_CODES).indexOf(ctry);
        LinearLayout cr = ui.hbox(); cr.setPadding(0, ui.dp(6), 0, ui.dp(10));
        LinearLayout ct = ui.vbox();
        ct.addView(ui.label(ui.t("Country", "الدولة"), 12, ui.sub, false));
        ct.addView(ui.label(ui.ar ? CrsCatalog.COUNTRY_AR[ci] : CrsCatalog.COUNTRY_EN[ci], 16, ui.text, true));
        cr.addView(ct, new LinearLayout.LayoutParams(0, -2, 1f));
        cr.addView(ui.label("\u25BE", 16, ui.primaryInk, true));
        cr.setOnClickListener(v -> {
            if (parentSheet == null && holder[0] != null) holder[0].dismiss();
            optionSheet(ui.t("Country", "الدولة"), CrsCatalog.COUNTRY_CODES, ui.ar ? CrsCatalog.COUNTRY_AR : CrsCatalog.COUNTRY_EN, ctry,
                    parentSheet == null ? null : holder[0], x -> {
                store.prefs.edit().putString("country", x).apply();
                crsSheet(title, current, parentSheet, cb);
            });
        });
        body.addView(cr);
        EditText q = new EditText(this); q.setSingleLine(true);
        q.setHint(ui.t("Search name or EPSG number", "ابحث بالاسم أو رقم EPSG")); q.setTextDirection(View.TEXT_DIRECTION_LTR); q.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        q.setTextColor(ui.text); q.setHintTextColor(ui.sub); q.setTextSize(14);
        q.setBackground(ui.round(ui.chip, 10)); q.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        body.addView(q);
        LinearLayout list = ui.vbox(); body.addView(list);
        Runnable fill = () -> {
            list.removeAllViews();
            String qs = q.getText().toString();
            int shown = 0;
            boolean first = true;
            for (CrsCatalog.Item it : CrsCatalog.list(ctry, qs)) {
                if (shown++ >= 150) break;
                list.addView(crsRow(new String[]{it.key, it.name(false), it.sub(false), it.sub(false)}, current, holder, cb));
            }
            if (shown == 0) { TextView n = ui.label(ui.t("No match", "لا توجد نتائج"), 14, ui.sub, false); n.setPadding(0, ui.dp(14), 0, ui.dp(14)); list.addView(n); }
            else if (qs.trim().isEmpty()) {
                TextView n = ui.label(ui.t("All UTM zones are below. Type to search.", "كل مناطق UTM في الأسفل. اكتب للبحث."), 12, ui.sub, false); n.setPadding(0, ui.dp(8), 0, 0); list.addView(n, 0);
            }
        };
        q.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { fill.run(); }
            public void afterTextChanged(android.text.Editable s) { }
        });
        fill.run();
        LinearLayout cust = ui.vbox(); cust.setPadding(0, ui.dp(12), 0, ui.dp(12));
        cust.addView(ui.label(ui.t("Custom system (Transverse Mercator)...", "نظام مخصص (Transverse Mercator)..."), 15, ui.text, true));
        cust.addView(ui.label(ui.t("Enter central meridian, scale and false origin, for example Aramco zones", "أدخل خط الطول المركزي والمقياس والإزاحة، مثل مناطق أرامكو"), 12, ui.sub, false));
        cust.setOnClickListener(v -> {
            if (parentSheet == null && holder[0] != null) holder[0].dismiss();
            customCrs(c -> { if (parentSheet != null && holder[0] != null) holder[0].dismiss(); cb.on(c); });
        });
        body.addView(cust);
        body.addView(ui.label(ui.t("Systems that need a datum shift without published parameters are not supported yet.", "الأنظمة اللي محتاجة تحويل مرجعي بدون معاملات منشورة غير مدعومة حاليًا."), 11, ui.sub, false));
        return body;
    }
    private View crsRow(String[] c, String current, Dialog[] holder, CrsCb cb) {
        LinearLayout r = ui.hbox(); r.setPadding(0, ui.dp(12), 0, ui.dp(12));
        LinearLayout col = ui.vbox(); col.addView(ui.label(c[1], 15, ui.text, true)); col.addView(ui.label(c[3], 12, ui.sub, false));
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        boolean on = c[0].equals(current);
        FrameLayout dot = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable g = ui.round(Color.TRANSPARENT, 11); g.setStroke(ui.dp(2), ui.primaryInk); dot.setBackground(g);
        if (on) { View in = new View(this); in.setBackground(ui.round(ui.primary, 6)); dot.addView(in, new FrameLayout.LayoutParams(ui.dp(12), ui.dp(12), Gravity.CENTER)); }
        r.addView(dot, new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
        r.setOnClickListener(v -> { if (holder[0] != null) holder[0].dismiss(); cb.on(Crs.fromKey(c[0])); });
        View wrap = r; return wrap;
    }

    private void crsSheet(String titleText, String current, CrsCb cb) {
        crsSheet(titleText, current, null, cb);
    }

    private void crsSheet(String titleText, String current, Dialog parentSheet, CrsCb cb) {
        Dialog[] h = new Dialog[1];
        h[0] = sheet(titleText, ui.t("Used for manual entry, imports and saved files", "يُستخدم للإدخال اليدوي والاستيراد وحفظ الملفات"),
                crsSheetBody(titleText, current, h, parentSheet, cb), null, null, false, false, null, parentSheet);
    }

    private void chooseCrsFor(Importer.Result r, String name, Set<String> layers) {
        chooseCrsFor(r, name, layers, store.currentId());
    }

    private void chooseCrsFor(Importer.Result r, String name, Set<String> layers, String destinationProject) {
        if (!sameImportProject(destinationProject)) return;
        if (r.geographic) { finishImportChecked(r, name, layers, Crs.geo()); return; }
        crsSheet(ui.t("Coordinate system of this file", "نظام إحداثيات الملف"), store.crsKey(), c -> {
            if (sameImportProject(destinationProject)) finishImportChecked(r, name, layers, c);
        });
    }

    // ------------------------------------------------------------ build
    private void buildUi() {
        LinearLayout root = ui.vbox(); root.setBackgroundColor(ui.bg);
        root.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));
        nav = ui.hbox(); nav.setBackgroundColor(ui.card); nav.setElevation(ui.dp(6)); nav.setPadding(0, ui.dp(6), 0, ui.dp(6));
        root.addView(nav, new LinearLayout.LayoutParams(-1, ui.dp(62)));
        panels[0] = buildMap(); panels[1] = buildPoints(); panels[2] = buildTools(); panels[3] = buildSettings(); guidePanel = buildGuide();
        for (View p : panels) content.addView(p, new FrameLayout.LayoutParams(-1, -1));
        content.addView(guidePanel, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        applyMode();
        refreshAll();
        getWindow().getDecorView().post(() -> handleIncoming(getIntent()));
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); handleIncoming(i); }

    private void showTab(int t) {
        if (t != 0 && addPopup != null) addPopup.dismiss();
        if (t != 0 && elementLabelMenu != null) elementLabelMenu.close();
        if(t!=0 && cad!=null) cad.cancelPendingEdit();
        tab = t; guiding = false; applyMode();
        if (t == 1) refreshPoints();
        else if (t == SETTINGS_TAB) refreshSettingsView();
    }

    private void setGuiding(boolean g) { guiding = g; if (g) { guideMap = false; arrivedNotified = false; } applyMode(); if (g) updateGuide(); else refreshMap(); }

    private void applyMode() {
        String[] names = {ui.t("Map", "الخريطة"), ui.t("Points", "النقاط"), ui.t("Tools", "الأدوات"), ui.t("Settings", "الإعدادات")};
        String[] icons = {"map", "list", "tools", "set"};
        nav.removeAllViews();
        for (int i = 0; i < 4; i++) {
            final int k = i; boolean on = i == tab && !guiding;
            LinearLayout it = ui.vbox(); it.setGravity(Gravity.CENTER);
            Icon ic = icon(icons[i], 23, on ? ui.primaryInk : ui.sub); it.addView(ic);
            TextView tv = ui.label(names[i], 11, on ? ui.primaryInk : ui.sub, on); tv.setGravity(Gravity.CENTER); tv.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); it.addView(tv, new LinearLayout.LayoutParams(-1, -2));
            it.setOnClickListener(x -> showTab(k));
            nav.addView(it, new LinearLayout.LayoutParams(0, -1, 1f));
        }
        nav.setVisibility(guiding ? View.GONE : View.VISIBLE);
        for (int i = 0; i < 4; i++) panels[i].setVisibility(!guiding && i == tab ? View.VISIBLE : View.GONE);
        if (guiding && guideMap) panels[0].setVisibility(View.VISIBLE);
        guidePanel.setVisibility(guiding && !guideMap ? View.VISIBLE : View.GONE);
        mapNormalTop.setVisibility(guiding ? View.GONE : View.VISIBLE);
        northRow.setVisibility(guiding ? View.GONE : View.VISIBLE);
        mapNormalFabs.setVisibility(guiding ? View.GONE : View.VISIBLE);
        mapPositionCol.setVisibility(guiding ? View.GONE : View.VISIBLE);
        mapGuideTop.setVisibility(guiding ? View.VISIBLE : View.GONE);
        mapGuideBottom.setVisibility(guiding ? View.VISIBLE : View.GONE);
        if (mapGuideFabs != null) mapGuideFabs.setVisibility(guiding && guideMap ? View.VISIBLE : View.GONE);
        if (cad != null) cad.setVisible(!guiding);
        updateSelCard();
        updateEmptyCard();
    }

    /** "No points yet" card: only for a truly empty project (no points, shapes or text), never while a drawing tool is active or guiding. */
    private boolean emptyCardDismissed;
    void updateEmptyCard() {
        if (emptyCard == null) return;
        boolean empty = store.points.isEmpty() && store.lines.isEmpty() && store.texts.isEmpty();
        emptyCard.setVisibility(!emptyCardDismissed && !guiding && empty && !(cad != null && cad.drawing()) && !(cad != null && cad.card != null && cad.card.getVisibility() == View.VISIBLE) ? View.VISIBLE : View.GONE);   // one panel at a time (Basem, Dec 10)
    }
    boolean emptyCardShown() { return emptyCard != null && emptyCard.getVisibility() == View.VISIBLE; }

    void refreshAll() { refreshMap(); refreshPoints(); updateGuide(); }

    // ------------------------------------------------------------ map screen
    private FrameLayout northRow;
    private NorthControl northControl;
    private final MapHeading mapHeading=new MapHeading();
    private boolean headingSensorRegistered;
    private long trueMapHeadingAt;
    private float trueMapHeading;
    private void tapMapHeading() {
        if(mapHeading.next()==MapHeading.Mode.FOLLOW_PHONE && !headingSensorRegistered) {
            Toast.makeText(this,ui.t("Phone heading sensor unavailable", "مستشعر اتجاه الهاتف غير متاح"),Toast.LENGTH_SHORT).show();return;
        }
        mapHeading.tap();northControl.mode(mapHeading.mode());
        if(mapHeading.mode()==MapHeading.Mode.LOCK_NORTH) ((FollowMapView)map).resetNorth();
        else if(trueMapHeadingAt>0 && SystemClock.elapsedRealtime()-trueMapHeadingAt<=3000) applyPhoneHeading(trueMapHeading);
        else Toast.makeText(this,ui.t("Waiting for phone heading and GPS", "بانتظار اتجاه الهاتف وإشارة GPS"),Toast.LENGTH_SHORT).show();
    }
    private void resetMapHeading() {
        mapHeading.reset();northControl.mode(mapHeading.mode());((FollowMapView)map).resetNorth();
    }
    void applyPhoneHeading(float heading) {
        if(!Float.isFinite(heading)||mapHeading.mode()!=MapHeading.Mode.FOLLOW_PHONE||!mapForeground||guiding||tab!=0
                ||(kmzViewer!=null&&kmzViewer.isOpen()))return;
        float angle=MapHeading.mapAngle(heading);
        if(Math.abs(MapHeading.delta(angle,map.getMapOrientation()))>=.8f)map.setMapOrientation(angle);
    }
    private View buildMap() {
        FrameLayout f = new FrameLayout(this);
        map = new FollowMapView(this);
        // The view contributes a keep-screen-on request only while the map is visible.
        map.setKeepScreenOn(true);
        map.setMultiTouchControls(true);
        map.setMinZoomLevel(4.0);   // the map never goes out to world level with repeating tiles (Basem, Dec 28)
        map.getZoomController().setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER);   // app-styled zoom buttons replace the library's white squares (Basem, Dec 10)
        map.setTilesScaleFactor(Math.max(1f, getResources().getDisplayMetrics().density / 2f));
        if (!Double.isNaN(restoreLat) && !Double.isNaN(restoreLon) && !Double.isNaN(restoreZoom)) {
            map.getController().setZoom(restoreZoom); map.getController().setCenter(new GeoPoint(restoreLat, restoreLon)); fitted = true;
        } else { map.getController().setZoom(5.0); map.getController().setCenter(new GeoPoint(24.7, 46.7)); }
        mapOverlay = new MapOverlay();
        f.addView(map, new FrameLayout.LayoutParams(-1, -1));
        // normal top: search pill + layers + style switch
        LinearLayout top = ui.vbox(); top.setPadding(ui.dp(12), ui.dp(28), ui.dp(12), 0);
        LinearLayout row = ui.hbox();
        row.addView(projectChip(true), new LinearLayout.LayoutParams(0, ui.dp(46), 1f));
        row.addView(fab("search", false, 46, v -> searchSheet()), ui.lp(ui.dp(46), ui.dp(46), 8, 0, 0, 0));
        row.addView(fab("image", false, 46, v -> styleSeg.setVisibility(styleSeg.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE)), ui.lp(ui.dp(46), ui.dp(46), 8, 0, 0, 0));
        row.addView(fab("layers", false, 46, v -> cad.layersSheet(v)), ui.lp(ui.dp(46), ui.dp(46), 8, 0, 0, 0));
        top.addView(row);
        fieldMapBanner=ui.label("",14,0xff633b00,true);
        fieldMapBanner.setPadding(ui.dp(10),ui.dp(6),ui.dp(10),ui.dp(6));
        fieldMapBanner.setBackground(ui.round(0xffffebba,9)); fieldMapBanner.setVisibility(View.GONE);
        fieldMapBanner.setOnClickListener(v->mockUi.open());
        top.addView(fieldMapBanner,ui.lp(-1,-2,0,5,0,0));
        styleSeg = new LinearLayout(this); styleSeg.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(styleSeg, ui.lp(-1, -2, 0, 10, 0, 0));
        rebuildStyleSeg();
        northRow=new FrameLayout(this);
        northControl=new NorthControl(this,ui);
        northControl.setOnClickListener(v -> tapMapHeading());
        northRow.addView(northControl,new FrameLayout.LayoutParams(ui.dp(46),ui.dp(46),Gravity.LEFT));
        TextView resetHeading=NorthControl.resetButton(ui);
        resetHeading.setOnClickListener(v -> resetMapHeading());
        FrameLayout.LayoutParams resetBounds=new FrameLayout.LayoutParams(ui.dp(46),ui.dp(44),Gravity.TOP|Gravity.LEFT);
        resetBounds.topMargin=ui.dp(52);northRow.addView(resetHeading,resetBounds);
        ((FollowMapView)map).enableTwist(() -> !guiding&&mapHeading.allowsTwist(), northControl::orientation);
        f.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP)); mapNormalTop = top; top.setTag("map-normal-header");
        // Physical left in both languages: locate/follow, fit, zoom in, zoom out.
        LinearLayout left=ui.vbox();left.setTag("map-left-shortcuts");
        mapPositionCol=ui.vbox();
        locFab=fab("loc",false,46,v->mapFollow.tap());locFab.setTag("map-locate-follow");
        mapFollow=new MapFollow((FollowMapView)map,locFab,ui,this::mainFollowAvailable,
                this::previewLocation,this::waitForMapFix);
        locFab.setOnLongClickListener(v->{mapFollow.hold();return true;});
        mapPositionCol.addView(locFab,ui.lp(ui.dp(46),ui.dp(46),0,0,0,10));
        FrameLayout fit=fab("fit",false,46,v->fitToWork());fit.setTag("map-fit-work");
        mainFitIcon = new FitCameraIcon(map, fit, (Icon)fit.getChildAt(0), ui, "Fit drawing", "عرض الرسم كاملًا");
        mapPositionCol.addView(fit,ui.lp(ui.dp(46),ui.dp(46),0,0,0,10));
        left.addView(mapPositionCol);
        mapZoomCol=ui.vbox();
        View more=fab("zoomin",false,46,v->map.getController().zoomIn());more.setTag("map-zoom-in");more.setContentDescription(ui.t("Zoom in","تكبير"));
        View less=fab("zoomout",false,46,v->map.getController().zoomOut());less.setTag("map-zoom-out");less.setContentDescription(ui.t("Zoom out","تصغير"));
        mapZoomCol.addView(more,ui.lp(ui.dp(46),ui.dp(46),0,0,0,10));
        mapZoomCol.addView(less,ui.lp(ui.dp(46),ui.dp(46),0,0,0,0));
        left.addView(mapZoomCol);
        FrameLayout.LayoutParams zp=new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER_VERTICAL|Gravity.LEFT);zp.leftMargin=ui.dp(12);f.addView(left,zp);
        // Separate lower right Add button. Never rides with the history stack.
        LinearLayout add=ui.vbox();
        View plus=fab("plus",true,46,v->addMenu(v));plus.setTag("map-add");plus.setContentDescription(ui.t("Add", "إضافة"));
        add.addView(plus,ui.lp(ui.dp(46),ui.dp(46),0,0,0,0));
        FrameLayout.LayoutParams ap=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT);ap.rightMargin=ui.dp(12);ap.bottomMargin=ui.dp(108);
        f.addView(add,ap);mapNormalFabs=add;
        // selected card
        // opaque, with real padding: the title and the readouts used to sit on the card's edge (Basem, Dec 31)
        LinearLayout sc = ui.vbox(); sc.setBackground(ui.round((ui.card & 0xFFFFFF) | 0xFF000000, 16));
        sc.setElevation(ui.dp(4));
        sc.setPadding(ui.dp(16), ui.dp(12), ui.dp(12), ui.dp(12));   // stacked: title row, full-width readouts, buttons row - buttons never squeeze the text (device screenshot Dec 10)
        LinearLayout trow = ui.hbox(); selTitle = ui.label("", 17, ui.text, true); trow.addView(selTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        FrameLayout xb = new FrameLayout(this); xb.setBackground(ui.round(ui.chip, 10));
        xb.addView(icon("x", 14, ui.sub), new FrameLayout.LayoutParams(ui.dp(14), ui.dp(14), Gravity.CENTER));
        xb.setContentDescription(ui.t("Close", "إغلاق")); xb.setOnClickListener(v -> deselectPoint());   // every panel dismisses with an X (Basem Dec 10)
        trow.addView(xb, new LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)));
        sc.addView(trow);
        selSub = ui.vbox(); sc.addView(selSub, ui.lp(-1, -2, 0, 2, 0, 0));
        LinearLayout brow = ui.hbox();   // Delete | Maps | Guide, one row with an icon each (Basem, Dec 31)
        brow.setMinimumWidth(0);
        View pdel = cardButton("trash", ui.t("Delete", "حذف"), 0xFFD64545, false);
        pdel.setOnClickListener(v -> { int k = selected; if (k < 0 || k >= store.points.size()) return; Store.SPoint p = store.points.get(k);
            ui.confirmDelete(ui.t("Delete point", "حذف النقطة"), ui.t("Delete ", "حذف ") + ui.iso(p.name) + ui.t("? You can undo until the project is closed.", "؟ يمكن التراجع حتى إغلاق المشروع."), () -> { store.pushUndo(); store.points.remove(k); selected = -1; store.edited(); afterEdit(); }); });
        brow.addView(pdel, new LinearLayout.LayoutParams(0, ui.dp(44), 1f));
        View pmaps = cardButton("map", ui.t("Maps", "خرائط"), ui.primaryInk, false);   // short enough to sit in the row with its icon (Basem, Dec 31)
        pmaps.setContentDescription(ui.t("Open in Google Maps", "افتح في خرائط Google"));
        pmaps.setOnClickListener(v -> { if (selected < 0 || selected >= store.points.size()) return; double[] ll = store.points.get(selected).latLon();
            SpotCard.openMap(this, ll[0], ll[1], ui.t("No app can open Google Maps", "لا يوجد تطبيق يفتح خرائط Google")); });
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ui.dp(44), 1f); mlp.setMarginStart(ui.dp(8)); brow.addView(pmaps, mlp);
        View gbtn = guideButton(); ((LinearLayout) gbtn).setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0, ui.dp(44), 1f); glp.setMarginStart(ui.dp(8)); brow.addView(gbtn, glp);
        sc.addView(brow, ui.lp(-1, -2, 0, 10, 0, 0));
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM); sp.setMargins(ui.dp(10), 0, ui.dp(10), ui.dp(78));
        f.addView(sc, sp); selCard = sc;
        // guide-on-map overlays
        LinearLayout gt = ui.vbox(); gt.setPadding(ui.dp(14), ui.dp(28), ui.dp(14), 0);
        LinearLayout gr = ui.hbox(); mapGuideTitle = ui.label("", 16, ui.text, true); mapGuideTitle.setBackground(ui.round(ui.card, 14)); mapGuideTitle.setElevation(ui.dp(3)); mapGuideTitle.setPadding(ui.dp(14), ui.dp(6), ui.dp(14), ui.dp(6)); gr.addView(mapGuideTitle, new LinearLayout.LayoutParams(-2, -2)); gr.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        mapDistChip = ui.label("", 16, ui.primaryInk, true); mapDistChip.setBackground(ui.round(ui.card, 14)); mapDistChip.setElevation(ui.dp(3)); mapDistChip.setPadding(ui.dp(14), ui.dp(6), ui.dp(14), ui.dp(6)); gr.addView(mapDistChip);
        gt.addView(gr);
        LinearLayout tg = segmented(new String[]{ui.t("Compass", "بوصلة"), ui.t("Map", "خريطة")}, 1, i -> { if (i == 0) { guideMap = false; applyMode(); updateGuide(); } });
        gt.addView(tg, ui.lp(-2, -2, 0, 8, 0, 0));
        f.addView(gt, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP)); mapGuideTop = gt;
        LinearLayout gb = ui.vbox(); gb.setPadding(ui.dp(12), 0, ui.dp(12), ui.dp(20));   // stacked: the guide readout gets the full width, Done below (same squeeze class as the point card, device screenshot Dec 10)
        LinearLayout gCard = ui.vbox(); gCard.setBackground(ui.round(ui.card, 18)); gCard.setElevation(ui.dp(3)); gCard.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));   // one polished card: bearing line, hairline divider, coords line (approved mockup v5, Dec 10)
        mapGuideInfo = ui.fitLine("", 13, ui.text); mapGuideInfo.setPadding(0, ui.dp(2), 0, ui.dp(6));
        gCard.addView(mapGuideInfo, new LinearLayout.LayoutParams(-1, -2));
        gCard.addView(ui.divider(), ui.lp(-1, 1, 0, 0, 0, 6));   /* explicit 1dp: a bare View with wrap height fills the AT_MOST spec and blows the card up (render test caught it) */
        mapGuideTarget = ui.fitLine("", 12, ui.sub); mapGuideTarget.setPadding(0, 0, 0, ui.dp(2));   // target coordinate + elevation, its own line (Basem, Dec 10: بيظهر الاحداثي والمنسوب)
        gCard.addView(mapGuideTarget, new LinearLayout.LayoutParams(-1, -2));
        mapDirections=directionsButton("guide-map-google-maps");
        LinearLayout.LayoutParams md=ui.lp(ui.dp(152),ui.dp(44),0,0,0,6);md.gravity=Gravity.END;
        gb.addView(mapDirections,md);
        gb.addView(gCard, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout grow = ui.hbox();
        Button done = ui.button(ui.t("Done", "تمت"), true); done.setOnClickListener(v -> donePoint());
        done.setMinimumHeight(ui.dp(48));   // wrap height, same size at normal font (Basem, Dec 12)
        grow.addView(done, new LinearLayout.LayoutParams(0, -2, 1f));   // Done alone, full width (Basem approved the marked screenshot, Dec 10): the Compass toggle above still reaches the stakeout screen
        gb.addView(grow, ui.lp(-1, -2, 0, 8, 0, 0));
        FrameLayout.LayoutParams gbp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM); f.addView(gb, gbp); mapGuideBottom = gb;
        // guide-on-map controls, right edge opposite the zoom lenses: locate me (keeps zoom), guidance fit (frames me + target) - approved mockup v5, Dec 10
        LinearLayout gz = ui.vbox();
        gz.addView(fab("loc", false, 46, v -> guideLocateMe()), ui.lp(ui.dp(46), ui.dp(46), 0, 0, 0, 10));
        gz.addView(fab("fit", false, 46, v -> guideFit()), ui.lp(ui.dp(46), ui.dp(46), 0, 0, 0, 0));
        FrameLayout.LayoutParams gzp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_VERTICAL | Gravity.RIGHT); gzp.setMargins(ui.dp(12), 0, ui.dp(12), 0);
        f.addView(gz, gzp); mapGuideFabs = gz;
        // empty state
        LinearLayout ec = ui.vbox();
        int border = ui.dark ? 0xff435362 : 0xffd3dce5;
        android.graphics.drawable.GradientDrawable emptyBackground=ui.round(ui.card,16);
        emptyBackground.setStroke(ui.dp(1),border);
        ec.setBackground(emptyBackground); ec.setElevation(ui.dp(2));
        ec.setPadding(ui.dp(14),ui.dp(8),ui.dp(14),ui.dp(12));
        ec.setLayoutDirection(ui.ar?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);
        LinearLayout emptyHeader=ui.hbox(); emptyHeader.setGravity(Gravity.CENTER_VERTICAL);
        emptyHeader.addView(ui.label(ui.t("No points yet", "لا توجد نقاط بعد"),16,ui.text,true),new LinearLayout.LayoutParams(0,-2,1f));
        ImageButton emptyClose=new ImageButton(this);
        emptyClose.setTag("emptyPointCardClose"); emptyClose.setScaleType(ImageView.ScaleType.CENTER);
        emptyClose.setImageResource(R.drawable.ic_empty_card_close); emptyClose.setColorFilter(ui.text);
        emptyClose.setPadding(0,0,0,0); emptyClose.setMinimumWidth(0); emptyClose.setMinimumHeight(0);
        emptyClose.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x334c88c8),
                new android.graphics.drawable.InsetDrawable(ui.round(ui.chip,15),ui.dp(7)),ui.round(0xffffffff,22)));
        emptyClose.setContentDescription(ui.t("Close point-entry card", "إغلاق بطاقة إدخال النقاط"));
        emptyClose.setOnClickListener(v -> { emptyCardDismissed=true; updateEmptyCard(); });
        emptyHeader.addView(emptyClose,new LinearLayout.LayoutParams(ui.dp(44),ui.dp(44))); ec.addView(emptyHeader);
        Button ib=ui.button(ui.t("Import CAD / points file", "استيراد ملف كاد / نقاط"),true); ib.setOnClickListener(v -> pickFile());
        Button mb=ui.button(ui.t("Add point manually", "إدخال نقطة يدويًا"),false); mb.setOnClickListener(v -> addManual());
        android.graphics.drawable.GradientDrawable emptySecondary=ui.round(ui.chip,10);
        emptySecondary.setStroke(ui.dp(1), ui.primaryInk);
        mb.setBackground(emptySecondary); mb.setTextColor(ui.dark?ui.text:0xff245882);
        ib.setMinHeight(ui.dp(44)); mb.setMinHeight(ui.dp(44));
        ec.addView(ib,ui.lp(-1,-2,0,6,0,0)); ec.addView(mb,ui.lp(-1,-2,0,6,0,0));
        f.addView(ec,new FrameLayout.LayoutParams(ui.dp(290),-2,Gravity.CENTER)); emptyCard=ec;
        elementLabelMenu=new ElementLabelMenu(ui,store.prefs,ElementLabelMode.PROJECT,()->{applyProjectPointVisibility();f.invalidate();map.invalidate();});
        cad = new CadUi(this); cad.attach(f);
        FrameLayout.LayoutParams np=new FrameLayout.LayoutParams(ui.dp(46),ui.dp(96),Gravity.TOP|Gravity.LEFT);
        np.leftMargin=ui.dp(12); f.addView(northRow,np);
        Runnable placeCompass=() -> {
            if(northRow.getVisibility()==View.GONE||northRow.getHeight()==0||left.getHeight()==0)return;
            int x=np.leftMargin,y=top.getBottom()+ui.dp(7),height=northRow.getHeight(),gap=ui.dp(6);
            // Fit both complete touch targets together; compute from current child bounds.
            if(y+height>left.getTop()-gap){
                int afterZoom=left.getBottom()+gap;
                if(afterZoom+height<=cad.bar.getTop()-gap)y=afterZoom;
                else if(left.getBottom()+height<=cad.bar.getTop())y=left.getBottom();
                else x=left.getRight()+ui.dp(8); // avoid taking any legacy shortcut's touch area
            }
            northRow.offsetLeftAndRight(x-northRow.getLeft());
            northRow.offsetTopAndBottom(y-northRow.getTop());
        };
        f.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> placeCompass.run());
        installMapControlOcclusion(f,row,placeCompass);
        applyStyle();
        return f;
    }


    /** Hide each covered button without taking it out of the row or changing its touch bounds.
     * Checking after layout also handles a dragged rail, a resized card, and a card that just closed. */
    private void installMapControlOcclusion(FrameLayout mapFrame, LinearLayout headerRow, Runnable placeCompass) {
        Rect control = new Rect(), menuCover = new Rect(), addMenuCover = new Rect(), layerCover = new Rect(), headerCover = new Rect(), barCover = new Rect(), addCover = new Rect();
        int[] mapOrigin = new int[2], layerOrigin = new int[2];
        Rect[] cover = {new Rect(), new Rect(), new Rect(), new Rect(), new Rect(), new Rect()};
        View[] cards = {selCard, emptyCard, mapGuideTop, mapGuideBottom, cad.cardWrap, styleSeg};
        ViewGroup[] controls = {northRow, headerRow, (ViewGroup)mapNormalFabs, mapPositionCol, mapZoomCol, (ViewGroup)mapGuideFabs, (ViewGroup)cad.undoRedoBox};
        android.view.ViewTreeObserver.OnPreDrawListener listener = () -> {
            if (!mapFrame.isShown()) return true;
            placeCompass.run();
            for (int i = 0; i < cards.length; i++) {
                View v = cards[i]; Rect r = cover[i]; r.setEmpty();
                if (v.isShown() && (v != cad.cardWrap || cad.card.isShown())) {
                    r.set(0, 0, v.getWidth(), v.getHeight() - (v == cad.cardWrap ? v.getPaddingBottom() : 0));
                    mapFrame.offsetDescendantRectToMyCoords(v, r);
                }
            }
            menuCover.setEmpty();
            if (!cad.menuBounds.isEmpty()) {
                mapFrame.getLocationInWindow(mapOrigin);
                menuCover.set(cad.menuBounds);
                menuCover.offset(-mapOrigin[0], -mapOrigin[1]);
            }
            addMenuCover.setEmpty();
            if (!addMenuBounds.isEmpty()) {
                mapFrame.getLocationInWindow(mapOrigin);
                addMenuCover.set(addMenuBounds);
                addMenuCover.offset(-mapOrigin[0], -mapOrigin[1]);
            }
            layerCover.setEmpty();
            View layer = layerSheetCover;
            if (layerSheetOpen() && layer != null && layer.isShown() && layer.getWidth() > 0 && layer.getHeight() > 0) {
                mapFrame.getLocationOnScreen(mapOrigin);
                layer.getLocationOnScreen(layerOrigin);
                int left = layerOrigin[0] - mapOrigin[0], top = layerOrigin[1] - mapOrigin[1];
                layerCover.set(left, top, left + layer.getWidth(), top + layer.getHeight());
            }
            mapCover(mapFrame,mapNormalTop,headerCover);mapCover(mapFrame,cad.bar,barCover);mapCover(mapFrame,mapNormalFabs,addCover);
            Rect active=elementLabelMenu.bounds;
            List<Rect> obstacles=null;
            ElementLabelChoices choices=ElementLabelChoices.read(store.prefs,ElementLabelMode.PROJECT);
            if(choices.hasShapes()){
                obstacles=new ArrayList<>();
                for(Rect r:new Rect[]{headerCover,barCover,addCover,menuCover,addMenuCover,layerCover,active})if(!r.isEmpty())obstacles.add(new Rect(r));
                for(Rect r:cover)if(!r.isEmpty())obstacles.add(new Rect(r));
            }
            for (ViewGroup group : controls) {
                if (!group.isShown()) continue;
                for (int j = group == headerRow ? 1 : 0; j < group.getChildCount(); j++) {
                    View v = group.getChildAt(j);
                    if (v.getVisibility() == View.GONE) continue;
                    control.set(0, 0, v.getWidth(), v.getHeight());
                    mapFrame.offsetDescendantRectToMyCoords(v, control);
                    boolean covered = false;
                    for (Rect r : cover) if (!r.isEmpty() && Rect.intersects(r, control)) { covered = true; break; }
                    if (!covered) covered = Rect.intersects(menuCover, control) || Rect.intersects(addMenuCover, control) || Rect.intersects(layerCover, control) || Rect.intersects(active,control);
                    if(!covered&&group!=headerRow)covered=Rect.intersects(headerCover,control)||Rect.intersects(barCover,control);
                    if(!covered&&group==cad.undoRedoBox)covered=Rect.intersects(addCover,control);
                    int visibility = covered ? View.INVISIBLE : View.VISIBLE;
                    if (v.getVisibility() != visibility) v.setVisibility(visibility);
                    if(!covered && !control.isEmpty()) {
                        if (obstacles!=null) obstacles.add(new Rect(control));
                    }
                }
            }
            if(obstacles==null)obstacles=java.util.Collections.emptyList();
            if(!obstacles.equals(elementLabelObstacles)){elementLabelObstacles=obstacles;map.postInvalidateOnAnimation();}
            return true;
        };
        mapFrame.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { v.getViewTreeObserver().addOnPreDrawListener(listener); }
            @Override public void onViewDetachedFromWindow(View v) { v.getViewTreeObserver().removeOnPreDrawListener(listener); }
        });
    }

    private static void mapCover(FrameLayout map,View view,Rect target){
        target.setEmpty();if(view!=null&&view.isShown()&&view.getWidth()>0&&view.getHeight()>0){
            target.set(0,0,view.getWidth(),view.getHeight());map.offsetDescendantRectToMyCoords(view,target);
        }
    }

    // Retain obsolete saved rail preferences for rollback; the approved shortcuts use fixed positions.
    void openSavedKmzViews(){kmzViewer.list();}
    /** Rail edges in map-container pixels, for keeping the loupe clear. -1 when unknown. */
    LinearLayout mapZoomCol;   // the app-styled zoom in/out column (Dec 10)
    private Dialog selectionOwningSheet;
    private Dialog accentSheet;   // the open «لون القوائم» list
    private View layerSheetCover;
    boolean layerSheetOpen() { return selectionOwningSheet != null && selectionOwningSheet.isShowing(); }
    Dialog openSheet;   // topmost sheet; only explicit field pickers have a parent form
    private final Map<Dialog, Dialog> sheetParents = new java.util.IdentityHashMap<>();
    void dismissSheet() { dismissSheetsAbove(null); }
    private void dismissSheetsAbove(Dialog keep) {
        while (openSheet != null && openSheet != keep) {
            Dialog d = openSheet;
            openSheet = sheetParents.remove(d);
            if (d.isShowing()) {
                if (d.getWindow().getDecorView().findViewWithTag("placesPanel") != null) stopPlaceSearch();
                d.dismiss();
            }
        }
    }
    float railLeftPx() { return mapNormalFabs == null || mapNormalFabs.getWidth() == 0 ? -1 : mapNormalFabs.getLeft(); }
    float railRightPx() { return mapNormalFabs == null || mapNormalFabs.getWidth() == 0 ? -1 : mapNormalFabs.getRight(); }
    float railBottomPx() { return mapNormalFabs == null || mapNormalFabs.getHeight() == 0 ? -1 : mapNormalFabs.getBottom(); }
    int mapHeaderBottom() { return mapNormalTop == null ? 0 : mapNormalTop.getBottom(); }
    int railTopPx() { return mapNormalFabs == null ? -1 : mapNormalFabs.getTop(); }
    View mapRail() { return mapNormalFabs; }   // for tests

    /** A card button: its icon and label side by side, the same shape as Guide so a row of them lines up (Basem, Dec 31). */
    private View cardButton(String ic, String label, int ink, boolean filled) {
        LinearLayout b = ui.hbox(); b.setGravity(Gravity.CENTER);
        b.setBackground(ui.round(filled ? ui.primary : ui.chip, 12));
        b.setPadding(ui.dp(6), ui.dp(10), ui.dp(6), ui.dp(10));
        b.addView(icon(ic, 18, filled ? Color.WHITE : ink));
        TextView t = ui.label(label, 12, filled ? Color.WHITE : ink, true);
        t.setMinimumWidth(0); b.setMinimumWidth(0);   // the row must shrink to the card, never push it past the screen (Basem, Dec 31)
        t.setPaddingRelative(ui.dp(6), 0, 0, 0);
        t.setMaxLines(1); t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.addView(t);
        return b;
    }

    private View guideButton() {
        LinearLayout b = ui.hbox(); b.setBackground(ui.round(ui.primary, 12)); b.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10));
        b.addView(icon("nav", 20, Color.WHITE)); TextView t = ui.label(ui.t("Guide", "توجيه"), 15, Color.WHITE, true); t.setPaddingRelative(ui.dp(6), 0, 0, 0); b.addView(t);
        b.setOnClickListener(v -> { if (selected >= 0) setGuiding(true); });
        return b;
    }

    void rebuildStyleSeg() {
        styleSeg.removeAllViews();
        String[] keys = {"nomap", "street", "sat", "hybrid"}; int act = Arrays.asList(keys).indexOf(store.mapStyle()); if (act < 0) act = Arrays.asList(keys).indexOf("street");   // unknown/unset pref must still land on Street (Dec 9)
        LinearLayout seg = segmented(new String[]{ui.t("No Map", "بدون خريطة"), ui.t("Street", "تخطيط"), ui.t("Satellite", "واقعي"), ui.t("Hybrid", "هجين")}, act, i -> { store.prefs.edit().putString("map", keys[i]).apply(); applyStyle(); rebuildStyleSeg(); });
        for (int i = 0; i < seg.getChildCount(); i++) {
            TextView label = (TextView) seg.getChildAt(i);
            label.setPadding(ui.dp(4), ui.dp(7), ui.dp(4), ui.dp(7));
            label.setMaxLines(2); label.setHorizontallyScrolling(false);
            float weight = ui.ar ? (i == 0 ? 1.3f : 1f) : (i == 0 ? 1.28f : i == 2 ? 1.22f : 1f);
            label.setLayoutParams(new LinearLayout.LayoutParams(0, -2, weight));
        }
        seg.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout ib = new FrameLayout(this); ib.setTag("attrSeg");   // (i) merged INTO the map-types strip: last segment, credit card only, never a style (Basem, Dec 10: ادمجها مع الاختيارات)
        ib.addView(icon("info", 15, ui.sub), new FrameLayout.LayoutParams(ui.dp(15), ui.dp(15), Gravity.CENTER));
        ib.setContentDescription(ui.t("Map credits", "حقوق الخريطة")); ib.setOnClickListener(v -> attrCard(v));
        ib.setVisibility(store.mapStyle().equals("nomap") ? View.GONE : View.VISIBLE);
        attrSegBtn = ib;
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(ui.dp(30), -1); ilp.gravity = Gravity.CENTER_VERTICAL;
        seg.addView(ib, ilp);
        styleSeg.addView(seg, new LinearLayout.LayoutParams(-1, -2));
    }

    void styleDialog() {
        String[] keys = {"nomap", "street", "sat", "hybrid"};
        LinearLayout b = ui.vbox(); Dialog[] h = new Dialog[1];
        String[] names = {ui.t("No Map (blank background)", "بدون خريطة (خلفية فارغة)"), ui.t("Street plan", "تخطيط"), ui.t("Satellite (realistic)", "واقعي (أقمار صناعية)"), ui.t("Hybrid (satellite with labels)", "هجين (أقمار صناعية مع الأسماء)")};
        for (int i = 0; i < keys.length; i++) { final int k = i; LinearLayout r = ui.hbox(); r.setPadding(0, ui.dp(12), 0, ui.dp(12));
            TextView t = ui.label(names[i], 15, ui.text, keys[i].equals(store.mapStyle())); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            if (keys[i].equals(store.mapStyle())) r.addView(icon("check", 22, ui.primaryInk));
            r.setOnClickListener(v -> { store.prefs.edit().putString("map", keys[k]).apply(); applyStyle(); rebuildStyleSeg(); h[0].dismiss(); }); b.addView(r); }
        h[0] = sheet(ui.t("Map style", "نمط الخريطة"), null, b, null, null);
    }

    void waitForMapFix() {
        Toast.makeText(this, ui.t("Waiting for GPS", "بانتظار إشارة الموقع"), Toast.LENGTH_SHORT).show();
        preparePreviewLocation();
    }

    /** Guide > Map locate button: recenter on the fix, keep his zoom (approved Dec 10). */
    private void guideLocateMe() {
        if (loc != null) map.getController().animateTo(new GeoPoint(loc.getLatitude(), loc.getLongitude()));
        else Toast.makeText(this, ui.t("Waiting for GPS", "في انتظار الـGPS"), Toast.LENGTH_SHORT).show();
    }
    /** Guide > Map fit button: frame the fix and the target together (approved Dec 10). */
    private void guideFit() {
        if (loc == null || selected < 0 || selected >= store.points.size()) { Toast.makeText(this, ui.t("Waiting for GPS", "في انتظار الـGPS"), Toast.LENGTH_SHORT).show(); return; }
        java.util.List<GeoPoint> g = new java.util.ArrayList<>();
        g.add(new GeoPoint(loc.getLatitude(), loc.getLongitude()));
        double[] ll = store.points.get(selected).latLon(); g.add(new GeoPoint(ll[0], ll[1]));
        map.zoomToBoundingBox(BoundingBox.fromGeoPoints(g).increaseByScale(1.35f), false);
    }
    void guideFitForTest() { guideFit(); }

    boolean following() { return mapFollow.active(); }
    boolean followWantsRecenter() { return mapFollow.wantsCenter(); }
    boolean mainMapForeground() { return mapForeground; }
    boolean phoneHeadingAvailable(){return headingSensorRegistered;}
    float currentPhoneHeading(){return trueMapHeadingAt>0&&SystemClock.elapsedRealtime()-trueMapHeadingAt<=3000?trueMapHeading:Float.NaN;}
    private boolean mainFollowAvailable() {
        return mapForeground && !guiding && tab==0 && (kmzViewer==null || !kmzViewer.isOpen())
                && !(cad!=null && cad.drawing());
    }
    static final int FOLLOW_RED = 0xFFD63031; // approved static glyph; no pulse or background change

    // ---- zoom to fit all the work: points, shape vertices and texts
    /** Bounds of everything he has drawn or placed, in lat/lon. Null when the project is empty. */
    BoundingBox workBounds() {
        double n = -90, so = 90, e = -180, w = 180; int count = 0;
        java.util.List<double[]> all = new ArrayList<>();
        for (Store.SPoint p : store.points) { all.add(p.latLon()); }
        for (Store.SLine l : store.lines) { Crs c = Crs.fromKey(l.crs); for (double[] d : l.pts) all.add(c.toLatLon(d[0], d[1])); }
        for (Store.SText t : store.texts) { all.add(Crs.fromKey(t.crs).toLatLon(t.e, t.n)); }
        for (double[] ll : all) { n = Math.max(n, ll[0]); so = Math.min(so, ll[0]); e = Math.max(e, ll[1]); w = Math.min(w, ll[1]); count++; }
        workItems = count;
        return count == 0 ? null : new BoundingBox(n, e, so, w);
    }
    void fitToWork() {
        BoundingBox bb = workBounds();
        mapFollow.manualFraming(bb!=null);
        if (bb == null) { Toast.makeText(this, ui.t("Nothing to zoom to yet", "مفيش شغل لسه"), Toast.LENGTH_SHORT).show(); return; }
        if (workItems == 1) { map.getController().setZoom(18.0); map.getController().setCenter(new GeoPoint(bb.getLatNorth(), bb.getLonEast())); }
        else map.zoomToBoundingBox(bb.increaseByScale(1.3f), false);
        mainFitIcon.capture();
    }

    private static final String PLACES_ENABLED = "placesSearchEnabled";
    private final JeddahPlaces jeddahPlaces = new JeddahPlaces();
    private Places.Request pendingPlaces;
    private int placeGeneration;
    private boolean placesEnabled() { return store.prefs.getBoolean(PLACES_ENABLED, false); }
    private void stopPlaceSearch() {
        placeGeneration++;
        if (pendingPlaces != null) { pendingPlaces.cancel(); pendingPlaces = null; }
    }
    private void setPlacesEnabled(boolean enabled) {
        store.prefs.edit().putBoolean(PLACES_ENABLED, enabled).apply();
        if (!enabled) {
            stopPlaceSearch();
            if (openSheet != null && openSheet.getWindow().getDecorView().findViewWithTag("placesPanel") != null) dismissSheet();
            if (placeMarker != null) { map.getOverlays().remove(placeMarker); placeMarker = null; map.invalidate(); }
        }
        refreshSettingsView();
    }
    private LinearLayout searchModes(String[] labels, int active, IntCb action) {
        LinearLayout box=ui.vbox(); box.setBackground(ui.round(ui.chip,22)); box.setPadding(ui.dp(3),ui.dp(3),ui.dp(3),ui.dp(3));
        final boolean pointModes=labels.length==4;
        LinearLayout row = ui.hbox();
        if(pointModes) {
            // Keep all modes in a single row. At extreme display scales scroll instead of
            // truncating the names or reducing the user's preferred font size.
            android.widget.HorizontalScrollView strip=new android.widget.HorizontalScrollView(this);
            strip.setFillViewport(true);
            strip.addView(row,new FrameLayout.LayoutParams(-2,-2));
            box.addView(strip,new LinearLayout.LayoutParams(-1,-2));
        } else box.addView(row,new LinearLayout.LayoutParams(-1,-2));
        for(int i=0;i<labels.length;i++) {
            final int index=i; TextView t=ui.label(labels[i],pointModes&&!ui.ar?12:13,i==active?ui.onPrimary:ui.sub,true);
            t.setGravity(Gravity.CENTER); t.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            int inset=ui.dp(pointModes?(ui.ar?4:3):2);
            t.setPadding(inset,ui.dp(4),inset,ui.dp(4)); t.setMinHeight(ui.dp(pointModes?48:40));
            if(pointModes){
                t.setMaxLines(1); t.setMinWidth(ui.dp(48));
                if(!ui.ar)t.setTypeface(android.graphics.Typeface.create("sans-serif-condensed",android.graphics.Typeface.BOLD));
            }
            if(i==active)t.setBackground(ui.round(ui.primary,19));
            t.setOnClickListener(v->action.on(index));
            row.addView(t,new LinearLayout.LayoutParams(pointModes?-2:0,pointModes?-2:-1,1f));
        }
        return box;
    }
    /** Points are always available; enable Places separately in Settings. */
    private void searchSheet() {
        stopPlaceSearch();
        LinearLayout b=ui.vbox(), body=ui.vbox();
        LinearLayout tabs=ui.vbox();
        b.addView(tabs); b.addView(body);
        Dialog host=sheet(ui.t("Search", "بحث"),null,b,null,null);
        IntCb[] choose = new IntCb[1];
        choose[0]=i->{
            stopPlaceSearch(); tabs.removeAllViews(); body.removeAllViews();
            if (placesEnabled()) tabs.addView(searchModes(new String[]{ui.t("Points","النقط"),ui.t("Places","الأماكن")},i,choose[0]),ui.lp(-1,-2,0,4,0,8));
            if (i==1 && placesEnabled()) searchPlacesTab(body,host);
            else searchPointsTab(body,PointSearch.NAME);
        };
        choose[0].on(0);
        host.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
    private void searchPointsTab(LinearLayout body, int mode) {
        body.removeAllViews();
        body.setFocusableInTouchMode(true); body.requestFocus();
        final Crs active=Crs.fromKey(store.crsKey());
        LinearLayout modes=searchModes(new String[]{ui.t("Name","الاسم"),ui.t("Coordinates","الإحداثيات"),ui.t("Elevation","المنسوب"),ui.t("Code","الكود")},mode,i->searchPointsTab(body,i));
        modes.setTag("pointSearchModes"); body.addView(modes);
        String east=active.geographic?ui.t("Longitude","خط الطول"):ui.t("Easting","الشرقي");
        String north=active.geographic?ui.t("Latitude","خط العرض"):ui.t("Northing","الشمالي");
        String placeholder= mode==PointSearch.NAME ? ui.t("Point name","اسم النقطة") : mode==PointSearch.CODE ? ui.t("Point code","كود النقطة") : mode==PointSearch.Z ? ui.t("Elevation","المنسوب") : ui.t("Coordinates","الإحداثيات");
        EditText q=edit(placeholder,false);
        q.setTag("pointSearchQuery"); q.setSingleLine(true); q.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        final boolean numeric = mode == PointSearch.COORD || mode == PointSearch.Z;
        // Match the localized field's alignment without reordering digits or the decimal/minus sign.
        q.setGravity((ui.ar ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
        q.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        q.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        q.setHorizontallyScrolling(false);
        q.setTextDirection(numeric ? View.TEXT_DIRECTION_LTR : ui.ar ? View.TEXT_DIRECTION_FIRST_STRONG_RTL : View.TEXT_DIRECTION_FIRST_STRONG_LTR);
        if(mode!=PointSearch.NAME) {
            q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
            android.graphics.drawable.GradientDrawable field=ui.round(ui.chip,10);
            field.setStroke(ui.dp(1), ui.primaryInk); q.setBackground(field);
            q.setPaddingRelative(ui.dp(11),ui.dp(9),ui.dp(11),ui.dp(9)); q.setMinHeight(ui.dp(44));
        }
        body.addView(q,ui.lp(-1,-2,0,5,0,4));
        String hintText=ui.t("Current project only · works offline","داخل المشروع فقط · بدون إنترنت");
        if(mode==PointSearch.COORD) hintText=active.geographic ? ui.t("Type any part of the latitude or longitude","اكتب أي جزء من خط العرض أو خط الطول") : ui.t("Type any part of the easting or northing","اكتب أي جزء من الشرقي أو الشمالي");
        if(mode==PointSearch.Z) hintText=ui.t("Type any part of the elevation","اكتب أي جزء من المنسوب");
        if(mode==PointSearch.CODE) hintText=ui.t("Type any part of the code","اكتب أي جزء من الكود");
        body.addView(ui.label(hintText,11,ui.sub,false),ui.lp(-1,-2,0,3,0,4));
        TextView count=ui.label("",12,ui.sub,true); count.setTag("pointSearchCount"); body.addView(count,ui.lp(-1,-2,0,3,0,4));
        ListView lv=new ListView(this); lv.setTag("pointSearchList"); lv.setNestedScrollingEnabled(true);
        body.addView(lv,new LinearLayout.LayoutParams(-1,ui.dp(178)));
        class Rows extends android.widget.BaseAdapter {
            List<Store.SPoint> points=java.util.Collections.emptyList();
            @Override public int getCount(){return points.size();}
            @Override public Store.SPoint getItem(int i){return points.get(i);}
            @Override public long getItemId(int i){return i;}
            @Override public View getView(int i,View recycled,android.view.ViewGroup parent){
                Store.SPoint p=getItem(i); double[] en=PointSearch.inProject(p,active);
                int dp=coordPlaces(active.geographic);
                String ev=NumberDisplay.decimal(en[0],dp), nv=NumberDisplay.decimal(en[1],dp);
                String z=p.hasZ ? NumberDisplay.decimal(p.z,elevationPlaces()) : "";
                LinearLayout col=ui.vbox(); col.setPadding(ui.dp(7),ui.dp(6),ui.dp(7),ui.dp(8));
                col.addView(ui.label(p.name,15,ui.text,true));
                if(mode==PointSearch.COORD) {
                    LinearLayout pair=new LinearLayout(MainActivity.this) {
                        @Override protected void onMeasure(int w,int h) {
                            int available=View.MeasureSpec.getSize(w);
                            boolean stack=false;
                            if (available>0 && View.MeasureSpec.getMode(w)!=View.MeasureSpec.UNSPECIFIED) {
                                for(int j=0;j<getChildCount();j++) {
                                    LinearLayout valueRow=(LinearLayout)getChildAt(j); float need=0;
                                    for(int k=0;k<valueRow.getChildCount();k++) {
                                        TextView t=(TextView)valueRow.getChildAt(k);
                                        need+=android.text.Layout.getDesiredWidth(t.getText(),t.getPaint())+t.getPaddingStart()+t.getPaddingEnd()+2;
                                    }
                                    if (need>available/2f) stack=true;
                                }
                            }
                            setOrientation(stack?VERTICAL:HORIZONTAL);
                            for(int j=0;j<getChildCount();j++) {
                                LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)getChildAt(j).getLayoutParams();
                                lp.width=stack?LayoutParams.MATCH_PARENT:0; lp.weight=stack?0f:1f;
                            }
                            super.onMeasure(w,h);
                        }
                    };
                    View eValue=searchValue(east,localizedDigits(ev),PointSearch.showsFragment(ev,q.getText().toString())); eValue.setTag("result-easting");
                    View nValue=searchValue(north,localizedDigits(nv),PointSearch.showsFragment(nv,q.getText().toString())); nValue.setTag("result-northing");
                    pair.addView(eValue,new LinearLayout.LayoutParams(0,-2,1));
                    pair.addView(nValue,new LinearLayout.LayoutParams(0,-2,1));
                    col.addView(pair);
                } else if(mode==PointSearch.Z || mode==PointSearch.CODE) {
                    String value=mode==PointSearch.Z ? z : p.code;
                    if(value!=null && !value.isEmpty()) col.addView(searchValue(mode==PointSearch.Z ? ui.t("Elevation","المنسوب") : ui.t("Code","الكود"),mode==PointSearch.Z?localizedDigits(value):value,true));
                } else {
                    String xy=active.geographic ? "Lat: "+nv+"   Lon: "+ev : "E: "+ev+"   N: "+nv;
                    if(p.hasZ) xy+="   Z: "+z;
                    TextView pos=ui.label(xy,12,ui.sub,false); pos.setTextDirection(View.TEXT_DIRECTION_LTR); col.addView(pos);
                }
                return col;
            }
        }
        Rows rows=new Rows(); lv.setAdapter(rows);
        lv.setOnItemClickListener((av,v,i,id)->{int point=store.points.indexOf(rows.getItem(i)); if(point>=0){dismissSheet();select(point);focusSelected();}});
        Runnable apply=()->{
            String search=q.getText().toString();
            try {
                rows.points=PointSearch.findLive(store.points,active,mode,search,prec()+2);
                count.setText((search.trim().isEmpty()?ui.t("Points: ","عدد النقاط: "):ui.t("Matching points: ","عدد النقاط المطابقة: "))+localizedDigits(Integer.toString(rows.points.size())));
            } catch(IllegalArgumentException ex) {
                rows.points=java.util.Collections.emptyList();
                count.setText(ui.t("Matching points: ","عدد النقاط المطابقة: ")+localizedDigits("0"));
            }
            rows.notifyDataSetChanged(); lv.setSelection(0);
        };
        q.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count0,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count0){apply.run();}
            public void afterTextChanged(android.text.Editable s){}
        });
        apply.run();
    }
    private View searchValue(String label,String value,boolean matched) {
        LinearLayout row=ui.hbox();
        row.addView(ui.label(label,11,ui.sub,false));
        TextView v=ui.label(value,12,matched ? ui.primaryInk : ui.sub,matched);
        v.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        v.setPaddingRelative(ui.dp(5),0,ui.dp(5),0);
        v.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        row.addView(v,new LinearLayout.LayoutParams(0,-2,1));
        return row;
    }

    private void searchPlacesTab(LinearLayout body, Dialog host) {
        LinearLayout panel=ui.vbox(); panel.setTag("placesPanel"); body.addView(panel);
        panel.setFocusableInTouchMode(true); panel.requestFocus();
        EditText q = edit(ui.t("Street or neighborhood", "شارع أو حي"), false);
        q.setTag("placesQuery"); q.setSingleLine(true); q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH); q.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        q.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG); q.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        Button go=ui.button(ui.t("Search","بحث"),true); go.setTag("placesSubmit");
        LinearLayout res=ui.vbox(); res.setTag("placesResults");
        LinearLayout scope=ui.vbox(); final boolean[] world={false};
        TextView attr=ui.label("",11,ui.sub,false); attr.setTag("placesAttribution");
        IntCb[] scopeClick=new IntCb[1];
        scopeClick[0]=i->{
            stopPlaceSearch(); world[0]=i==1; res.removeAllViews(); scope.removeAllViews();
            scope.addView(searchModes(new String[]{ui.t("Jeddah · offline","جدة · بدون إنترنت"),ui.t("World · online","العالم · عبر الإنترنت")},i,scopeClick[0]));
            attr.setText(world[0] ? ui.t("Search by Geoapify · © OpenStreetMap contributors","البحث عبر Geoapify · © مساهمو OpenStreetMap") : ui.t("Local data © OpenStreetMap contributors · ODbL","البيانات المحلية: مساهمو OpenStreetMap · ODbL"));
        };
        scopeClick[0].on(0);
        attr.setOnClickListener(v->startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(world[0]?"https://www.geoapify.com/":"https://www.openstreetmap.org/copyright"))));
        panel.addView(scope); panel.addView(q); panel.addView(go,ui.lp(-1,-2,0,4,0,4));
        ScrollView results=new ScrollView(this); results.setNestedScrollingEnabled(true); results.setFillViewport(false); results.addView(res);
        panel.addView(results, new LinearLayout.LayoutParams(-1,ui.dp(182))); panel.addView(attr,ui.lp(-1,-2,0,8,0,0));
        Runnable fire=()->placeSearch(q.getText().toString().trim(),res,host,world[0]);
        q.setOnEditorActionListener((v,action,event)->{
            if(action==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH || (event!=null && event.getKeyCode()==android.view.KeyEvent.KEYCODE_ENTER && event.getAction()==android.view.KeyEvent.ACTION_UP)){fire.run();return true;} return false;
        });
        go.setOnClickListener(v->fire.run());
    }
    private void placeSearch(String q, LinearLayout res, Dialog host, boolean world) {
        if(!placesEnabled() || q.isEmpty() || q.length()>160 || !host.isShowing())return;
        stopPlaceSearch(); final int generation=placeGeneration;
        final String lang=ui.ar?"ar":"en"; final boolean ar=ui.ar;
        final Places.Request request=world ? new Places.Request() : null;
        pendingPlaces=request; res.removeAllViews(); res.addView(ui.label(ui.t("Searching…","جاري البحث…"),13,ui.sub,false));
        new Thread(()->{
            List<Places.R> hits=null; String error=null;
            if(world){
                Places.Resp r=request.get(Places.url(Places.ENDPOINT,q,lang));
                if(r!=null){ error=Places.errorOf(r.code,r.body); if(r.code==200 && error==null)hits=Places.parse(r.body); }
            } else try { hits=jeddahPlaces.search(getAssets(),q,ar); } catch(Exception ignored) { }
            final String err=error; final List<Places.R> got=hits;
            runOnUiThread(()->{
                if(!placesEnabled() || generation!=placeGeneration || !host.isShowing() || !res.isAttachedToWindow())return;
                pendingPlaces=null;
                if(got!=null)showPlaceResults(res,got,host);
                else { res.removeAllViews(); res.addView(ui.label("busy".equals(err)?ui.t("Search is busy right now","البحث مشغول الآن"):"daily_cap".equals(err)?ui.t("Daily search limit reached","وصلنا لحد البحث اليوم"):ui.t("Search unavailable right now","البحث غير متاح الآن"),13,ui.sub,false)); }
            });
        },"survey-place-search").start();
    }
    void showPlaceResults(LinearLayout res, java.util.List<Places.R> rs, Dialog host) {
        res.removeAllViews();
        if (rs.isEmpty()) { res.addView(ui.label(ui.t("No matches", "لا توجد نتائج"), 13, ui.sub, false)); return; }
        for (Places.R r : rs) {
            LinearLayout row = ui.hbox(); row.setPadding(0, ui.dp(10), 0, ui.dp(10));
            row.addView(icon("pin", 20, ui.primaryInk));
            LinearLayout col = ui.vbox(); col.setPaddingRelative(ui.dp(10), 0, 0, 0);
            col.addView(ui.label(r.name, 15, ui.text, true));
            if (!r.context.isEmpty()) col.addView(ui.label(r.context, 12, ui.sub, false));
            row.addView(col); res.addView(row);
            row.setOnClickListener(v -> { host.dismiss(); flyToPlace(r); });
        }
    }
    private Marker placeMarker;
    private void flyToPlace(Places.R r) {
        if (placeMarker != null) map.getOverlays().remove(placeMarker);
        placeMarker = new Marker(map); placeMarker.setPosition(new GeoPoint(r.lat, r.lon)); placeMarker.setTitle(r.name);
        placeMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        map.getOverlays().add(placeMarker);
        map.post(() -> {
            if (r.bbox != null) map.zoomToBoundingBox(r.bbox.increaseByScale(1.4f), false);
            else { map.getController().setZoom(17.0); map.getController().setCenter(new GeoPoint(r.lat, r.lon)); }
        });
    }

    private void pickPoint() {
        if (store.points.isEmpty()) { Toast.makeText(this, ui.t("No points yet", "لا توجد نقاط بعد"), Toast.LENGTH_SHORT).show(); return; }
        int n = Math.min(store.points.size(), 300); String[] names = new String[n];
        for (int i = 0; i < n; i++) names[i] = store.points.get(i).name;
        ui.dlg(this).setTitle(ui.t("Find a point", "ابحث عن نقطة")).setItems(names, (d, w) -> { select(w); focusSelected(); }).show();
    }

    /** All four current Add actions. Labels wrap instead of clipping at narrow widths or large fonts. */
    private LinearLayout addMenuBody(Runnable dismiss) {
        LinearLayout body = ui.vbox(); body.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        body.setTag("map-add-actions");
        String[][] items = {
                {"imp", ui.t("Import CAD or Points file", "استيراد ملف كاد أو نقاط"), "i"},
                {"pin", ui.t("Add point manually", "إدخال نقطة يدويًا"), "m"},
                {"text", ui.t("Add text at center", "إضافة نص في الوسط"), "t"},
                {"save", ui.t("Save points file", "حفظ ملف النقاط"), "s"}
        };
        for (String[] item : items) {
            LinearLayout row = ui.hbox(); row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ui.dp(4), ui.dp(10), ui.dp(4), ui.dp(10)); row.setMinimumHeight(ui.dp(48));
            row.addView(icon(item[0], 24, ui.primaryInk));
            TextView label = ui.label(item[1], 14, ui.text, false); label.setPaddingRelative(ui.dp(12), 0, 0, 0);
            row.addView(label, new LinearLayout.LayoutParams(0, -2, 1f));
            row.setOnClickListener(v -> {
                dismiss.run();
                if (item[2].equals("i")) pickFile(); else if (item[2].equals("m")) addManual();
                else if (item[2].equals("t")) cad.addText(); else exportFlow();
            });
            body.addView(row, new LinearLayout.LayoutParams(-1, -2));
        }
        return body;
    }

    /** Above the + anchor and app toolbar. Use only the safe visible map space; scroll the rows if needed. */
    void addMenu(View anchor) {
        if (addPopup != null && addPopup.isShowing()) { addPopup.dismiss(); return; }
        View mapFrame = (View)map.getParent();
        if (anchor.getWidth() == 0 || mapFrame.getWidth() == 0) return;
        int[] pos = new int[2], screen = new int[2], button = new int[2], bar = new int[2];
        mapFrame.getLocationInWindow(pos); mapFrame.getLocationOnScreen(screen);
        anchor.getLocationInWindow(button); cad.bar.getLocationInWindow(bar);
        Rect visible = new Rect(); mapFrame.getWindowVisibleDisplayFrame(visible);
        visible.offset(pos[0] - screen[0], pos[1] - screen[1]);
        Rect safe = new Rect(pos[0], pos[1], pos[0] + mapFrame.getWidth(), pos[1] + mapFrame.getHeight());
        if (!visible.isEmpty() && !safe.intersect(visible)) return;
        int side = ui.dp(12), pointerHeight = ui.dp(11);
        int width = Math.min(ui.dp(300), safe.width() - side * 2);
        int left = Math.max(safe.left + side, Math.min(safe.right - side - width, button[0] + anchor.getWidth() - width));
        int bottom = Math.min(safe.bottom, Math.min(button[1], cad.bar.isShown() && cad.bar.getHeight() > 0 ? bar[1] : safe.bottom)) - ui.dp(3);
        int minTop = safe.top + ui.dp(8);
        int headerTop = Math.max(minTop, pos[1] + mapHeaderBottom() + ui.dp(8));
        // Prefer the clear area below the header, but on very short windows leave enough room to scroll a full row.
        if (bottom - headerTop >= ui.dp(110)) minTop = headerTop;
        int maxBody = bottom - minTop - pointerHeight;
        if (width <= 0 || maxBody <= 0) return;

        LinearLayout body = addMenuBody(() -> { if (addPopup != null) addPopup.dismiss(); });
        body.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        body.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int bodyHeight = Math.min(body.getMeasuredHeight(), maxBody);
        int height = bodyHeight + pointerHeight;
        int top = bottom - height;
        // On extra-short displays the menu can cover header text. Keep that text from competing with the rows.
        int panelColor = top < headerTop && Color.alpha(ui.card) < 246 ? (ui.card & 0x00ffffff) | 0xf6000000 : ui.card;
        ScrollView scroll = new ScrollView(this); scroll.setTag("map-add-scroll");
        scroll.setBackground(ui.round(panelColor, 14)); scroll.setClipToOutline(true);
        scroll.setVerticalScrollBarEnabled(body.getMeasuredHeight() > bodyHeight);
        scroll.setScrollbarFadingEnabled(false);
        if (Build.VERSION.SDK_INT >= 29) {
            android.graphics.drawable.GradientDrawable thumb = ui.round(ui.primary, 2);
            thumb.setSize(ui.dp(3), ui.dp(24)); scroll.setVerticalScrollbarThumbDrawable(thumb);
        }
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        PointerWrap panel = new PointerWrap(panelColor); panel.anchor = anchor; panel.setPadding(0, 0, 0, pointerHeight);
        panel.addView(scroll, new FrameLayout.LayoutParams(-1, bodyHeight));
        android.widget.PopupWindow popup = new android.widget.PopupWindow(panel, width, height, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT)); popup.setElevation(ui.dp(8));
        popup.setOutsideTouchable(true); popup.setInputMethodMode(android.widget.PopupWindow.INPUT_METHOD_NOT_NEEDED);
        addPopup = popup; addMenuBounds.set(left, top, left + width, bottom);
        popup.setOnDismissListener(() -> {
            if (addPopup != popup) return;
            addPopup = null; addMenuBounds.setEmpty(); mapFrame.invalidate();
        });
        popup.showAtLocation(mapFrame, Gravity.TOP | Gravity.LEFT, left, top);
        mapFrame.invalidate();
    }

    private void refreshMap() {
        map.getOverlays().remove(mapOverlay); mapOverlay.rebuild(); map.getOverlays().add(mapOverlay);
        if (!fitted && !mapOverlay.pts.isEmpty()) {
            fitted = true; final BoundingBox bb = BoundingBox.fromGeoPoints(mapOverlay.pts);
            map.post(() -> { if (mapOverlay.pts.size() == 1) { map.getController().setZoom(18.0); map.getController().setCenter(mapOverlay.pts.get(0)); } else map.zoomToBoundingBox(bb.increaseByScale(1.3f), false); });
        }
        updateEmptyCard();
        if (cad != null) cad.reorder();
        updateSelCard(); map.invalidate();
    }

    private boolean projectPointsWereHidden;
    boolean projectPointsVisible(){return ElementLabelChoices.read(store.prefs,ElementLabelMode.PROJECT).points.pointsVisible();}
    private void applyProjectPointVisibility(){
        boolean hidden=!projectPointsVisible();
        if(projectPointsWereHidden==hidden)return;
        projectPointsWereHidden=hidden;
        if(cad!=null){
            if(hidden&&!cad.selPts.isEmpty()){cad.selPts.clear();cad.refreshBar();cad.refreshCard();}
            cad.moved();
        }
        updateSelCard();
    }

    void updateSelCard() {
        if (selCard == null) return;
        if (!projectPointsVisible() || guiding || layerSheetOpen() || (cad != null && (cad.hasFloatRow() || cad.drawing() || cad.selKind != 0)) || selected < 0 || selected >= store.points.size()) { selCard.setVisibility(View.GONE); return; }
        Store.SPoint p = store.points.get(selected);
        selTitle.setText(p.name);
        selSub.removeAllViews();   // each readout is its own shrink-to-fit line: coordinates never wrap mid-value (device screenshot Dec 10)
        String co = fmtCoord(p);
        selSub.addView(ui.fitLine(co, 12, ui.sub));
        if (p.code != null && !p.code.isEmpty()) selSub.addView(ui.fitLine(ui.t("Code: ", "الكود: ") + p.code, 12, ui.sub));
        double[] d = distTo(p);
        if (d != null) selSub.addView(ui.fitLine(ui.t("Distance ", "المسافة ") + fmtDist(d[0]) + " · " + ui.t("bearing ", "اتجاه ") + String.format(Locale.US, "%.0f°", d[1]), 12, ui.sub));
        selCard.setVisibility(View.VISIBLE);   // Google Maps lives in the button row below, between Delete and Guide (Basem, Dec 31)
    }

        private static final String ESRI = "https://server.arcgisonline.com/ArcGIS/rest/services/";
    static OnlineTileSourceBase esri(String name, String path, int maxZ) {
        return new OnlineTileSourceBase(name, 0, maxZ, 256, ".jpg", new String[]{ESRI + path + "/MapServer/tile/"}) {
            @Override public String getTileURLString(long idx) {
                return getBaseUrl() + MapTileIndex.getZoom(idx) + "/" + MapTileIndex.getY(idx) + "/" + MapTileIndex.getX(idx);
            }
        };
    }

    static org.osmdroid.tileprovider.tilesource.ITileSource surveyBaseTileSource(String style) {
        return "street".equals(style)||"nomap".equals(style) ? TileSourceFactory.MAPNIK
                : esri("EsriWorldImagery", "World_Imagery", 19);
    }
    static org.osmdroid.tileprovider.tilesource.ITileSource surveyLabelTileSource() {
        return esri("EsriLabels", "Reference/World_Boundaries_and_Places", 19);
    }

    /** Tile chain with graceful over-zoom (device feedback Dec 9): past the source's deepest level the deepest
        real tiles are upscaled (approximated) instead of 404 gray, so the map zoom can stay at 21 everywhere. */
    MapTileProviderArray approxProvider(org.osmdroid.tileprovider.tilesource.ITileSource ts) { return approxProvider(ts,true); }
    MapTileProviderArray approxProvider(org.osmdroid.tileprovider.tilesource.ITileSource ts,boolean online) {
        org.osmdroid.tileprovider.IRegisterReceiver rr = new org.osmdroid.tileprovider.util.SimpleRegisterReceiver(getApplicationContext());
        MapTileFilesystemProvider fs = new MapTileFilesystemProvider(rr, ts);
        MapTileApproximater ap = new MapTileApproximater(); ap.addProvider(fs);
        if(!online){MapTileProviderArray out=new MapTileProviderArray(ts,rr,new MapTileModuleProviderBase[]{fs,ap});out.setUseDataConnection(false);return out;}
        MapTileDownloader dl = new MapTileDownloader(ts, new TileWriter(), new NetworkAvailabliltyCheck(getApplicationContext()));
        ap.addProvider(dl);
        return new MapTileProviderArray(ts, rr, new MapTileModuleProviderBase[]{fs, dl, ap});
    }

    void applyStyle() {
        String s = store.mapStyle();
        if (labelOverlay != null) { map.getOverlays().remove(labelOverlay); labelOverlay = null; }
        if (s.equals("nomap")) {   // blank background without map tiles (approved mockup, Dec 9): no downloads, works offline; background follows the app theme
            if (map.getTileProvider().getTileSource() == null) map.setTileSource(TileSourceFactory.MAPNIK);   // unused while the tiles overlay is off
            map.getOverlayManager().getTilesOverlay().setEnabled(false);
            mapBg = ui.dark ? 0xFF23272D : 0xFFFFFFFF;   // approved lighter dark, Dec 9
            map.setBackgroundColor(mapBg);
            map.setMaxZoomLevel(24.0);   // no tile source to cap the zoom; raised 22 -> 24 (Basem, Dec 29: عايزين نزود الزوم)
        } else {
            map.getOverlayManager().getTilesOverlay().setEnabled(true);
            mapBg = Color.TRANSPARENT;
            map.setBackgroundColor(mapBg);
            org.osmdroid.tileprovider.tilesource.ITileSource ts = surveyBaseTileSource(s);
            map.setTileProvider(approxProvider(ts)); map.setTileSource(ts);
            if (!s.equals("street") && s.equals("hybrid")) {
                MapTileProviderArray p = approxProvider(surveyLabelTileSource());
                labelOverlay = new TilesOverlay(p, this); labelOverlay.setLoadingBackgroundColor(Color.TRANSPARENT); labelOverlay.setLoadingLineColor(Color.TRANSPARENT);
                map.getOverlays().add(0, labelOverlay);
            }
            map.setMaxZoomLevel(24.0);   // deep zoom for CAD precision on EVERY style (raised 21 -> 22 Dec 10, 22 -> 24 Dec 29 on Basem's request): past the source max the chain upscales the deepest real tiles instead of capping or going gray
        }
        if (attrSegBtn != null) attrSegBtn.setVisibility(View.VISIBLE);   // one (i) only, in the map-options bar, always visible - the credit lives in About when No Map (approved Dec 9)
        map.invalidate();
    }

    /** The (i) corner card: full provider credit, and the same text lives in About (settings). */
    void attrCard() { attrCard(attrSegBtn); }
    void attrCard(View anchor) {
        if (attrPopup != null && attrPopup.isShowing()) { attrPopup.dismiss(); return; }
        LinearLayout b = ui.vbox(); b.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
        b.addView(ui.label(ui.t("Maps: © OpenStreetMap contributors", "الخرائط: © مساهمو OpenStreetMap"), 14, ui.text, false));
        b.addView(ui.label(ui.t("Imagery: © Esri, Maxar, Earthstar Geographics", "الصور: © Esri, Maxar, Earthstar Geographics"), 14, ui.text, false));
        TextView ab = ui.label(ui.t("The full text is also in About", "النص الكامل موجود كمان في صفحة عن التطبيق"), 12, ui.sub, false); ab.setPadding(0, ui.dp(6), 0, 0); b.addView(ab);
        attrPopup = new android.widget.PopupWindow(b, -2, -2, true);
        attrPopup.setBackgroundDrawable(ui.round(ui.card, 14)); attrPopup.setElevation(ui.dp(6)); attrPopup.setOutsideTouchable(true);
        attrPopup.showAsDropDown(anchor == null ? attrSegBtn : anchor, 0, -ui.dp(8), Gravity.TOP | Gravity.LEFT);
    }

    /** Rendering darkness of the map canvas: every style follows the app theme (No Map included, approved Dec 9). */
    int mapBg = Color.TRANSPARENT;
    boolean darkMap() { return ui.dark; }
    /** Drawing-background darkness for the point-marker Auto color: No Map follows the theme, street tiles are light, satellite/hybrid read dark (Basem Dec 10). */
    boolean canvasDark() { String s = store.mapStyle(); return s.equals("nomap") ? ui.dark : !s.equals("street"); }

    /** Settings visibility treatment is separate from the map marker color and saved preference. */
    private int swatchEdge() { return ui.dark ? 0xFFB7C5D4 : 0xFF526477; }
    private int markerPreviewSurface(int color) {
        final int light = 0xFFD8DFE6, dark = 0xFF19222B;
        // Prefer the settings theme if it already gives the chosen ink a readable edge.
        int preferred = ui.dark ? dark : light, other = ui.dark ? light : dark;
        return androidx.core.graphics.ColorUtils.calculateContrast(color, preferred) >= 3.0 ? preferred : other;
    }
    private View markerColorSample(final Integer color) {
        return new View(this) {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            final RectF bounds = new RectF();
            @Override protected void onDraw(Canvas c) {
                paint.setStyle(Paint.Style.FILL);
                float ring = ui.dp(1.5f), radius = (Math.min(getWidth(), getHeight()) - ring) / 2f;
                if (radius <= 0) return;
                float x = getWidth()/2f, y = getHeight()/2f;
                bounds.set(x-radius, y-radius, x+radius, y+radius);
                if (color == null) {
                    paint.setColor(Color.BLACK); c.drawArc(bounds, 90, 180, true, paint);
                    paint.setColor(Color.WHITE); c.drawArc(bounds, -90, 180, true, paint);
                } else {
                    paint.setColor(color); c.drawCircle(x, y, radius, paint);
                }
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(ring); paint.setColor(swatchEdge());
                c.drawCircle(x, y, radius, paint);
            }
        };
    }
    private FrameLayout markerColorCheck() {
        FrameLayout badge = new FrameLayout(this); badge.setBackground(ui.round(ui.primary, 20));
        badge.addView(icon("check", 10, Color.WHITE), new FrameLayout.LayoutParams(ui.dp(10),ui.dp(10),Gravity.CENTER));
        badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return badge;
    }
    private View markerColorSwatch(int color, String name, boolean on, View.OnClickListener cb) {
        FrameLayout cell = new FrameLayout(this);
        if (on) { android.graphics.drawable.GradientDrawable fill = ui.round(ui.chip, 10); fill.setStroke(ui.dp(2), ui.primaryInk); cell.setBackground(fill); }
        cell.setContentDescription(name); cell.setSelected(on); cell.setOnClickListener(cb);
        View sw = markerColorSample(color); sw.setTag("marker-sample");
        cell.addView(sw,new FrameLayout.LayoutParams(ui.dp(28),ui.dp(28),Gravity.CENTER));
        if (on) {
            FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(ui.dp(14),ui.dp(14), Gravity.END | Gravity.BOTTOM);
            bp.setMarginEnd(ui.dp(7)); bp.bottomMargin=ui.dp(4); cell.addView(markerColorCheck(),bp);
        }
        return cell;
    }

    /** Display precision for distances (decimals, default 1) and geographic coordinate format (decimal / DMS) - settings, approved Dec 9. */
    int prec() { return store.prefs.getInt("prec", 1); }
    boolean dmsFmt() { return store.prefs.getInt("crdFmt", 0) == 1; }
    /** Degrees-minutes-seconds with a hemisphere letter, 0.1" resolution. */
    static String dms(double v, char pos, char neg) {
        char h = v < 0 ? neg : pos; double x = Math.abs(v);
        int d = (int) x; double rem = (x - d) * 60; int m = (int) rem; double sec = (rem - m) * 60;
        if (sec >= 59.95) { sec = 0; m++; if (m == 60) { m = 0; d++; } }
        return String.format(Locale.US, "%d\u00B0%02d'%04.1f\"%c", d, m, sec, h);
    }

    private String localizedDigits(String value) { return NumberDisplay.digits(value,ui.ar); }
    private int coordPlaces(boolean geographic) {
        return NumberDisplay.places(store.prefs.getInt(NumberDisplay.COORD,NumberDisplay.AUTO),geographic ? 7 : prec()+2);
    }
    private int elevationPlaces() { return NumberDisplay.places(store.prefs.getInt(NumberDisplay.ELEVATION,2),2); }
    private String fmtCoord(Store.SPoint p) {
        Crs c=Crs.fromKey(p.crs);
        int dp=coordPlaces(c.geographic);
        String e=NumberDisplay.decimal(p.e,dp), n=NumberDisplay.decimal(p.n,dp);
        String xy=c.geographic ? (dmsFmt() ? dms(p.n,'N','S') + "  " + dms(p.e,'E','W') : "lat "+n+"  lon "+e) : "E:"+e+"  N:"+n;
        return p.hasZ ? xy + "  Z:" + NumberDisplay.decimal(p.z,elevationPlaces()) : xy;
    }

    String fmtDist(double m) { return m >= 1000 ? String.format(Locale.US, "%.2f ", m / 1000) + ui.t("km", "كم") : String.format(Locale.US, "%1$." + prec() + "f ", m) + ui.t("m", "م"); }
    /** Guide-on-map arrow direction as a screen unit vector for a bearing relative to the map's rotation (bearing and rotation both clockwise from north/up; screen y points down). Basem's approved arrow (Dec 10). */
    static double[] guideArrowVec(double bearingDeg, float mapRotationDeg) {
        double a = Math.toRadians(bearingDeg - mapRotationDeg);
        return new double[]{Math.sin(a), -Math.cos(a)};
    }
    /** Distance text for the guide-on-map chip under the arrow; empty when no fix or no target. */
    String guideMapDistText() {
        if (selected < 0 || selected >= store.points.size()) return "";
        double[] d = distTo(store.points.get(selected));
        return d == null ? "" : fmtDist(d[0]);
    }

    /** Ring center offset along the guidance line: about midway when the target is near, a fixed step ahead when it is far, never past the target (Basem's approved ring mockup, Dec 10). */
    static float guideRingOffset(float linePx, float minOff, float maxOff) {
        float o = Math.min(Math.max(linePx * 0.55f, minOff), maxOff);
        return Math.min(o, linePx * 0.8f);
    }

    /** {distance, bearing, dE, dN} from current location to point, or null without a fix. */
    private double[] distTo(Store.SPoint p) {
        if (loc == null) return null;
        double[] ll = p.latLon();
        double[] o = Crs.offsetMeters(loc.getLatitude(), loc.getLongitude(), ll[0], ll[1]);
        return new double[]{Crs.distance(o[0], o[1]), Crs.bearing(o[0], o[1]), o[0], o[1]};
    }

    final class MapOverlay extends Overlay {
        final List<GeoPoint> pts = new ArrayList<>();
        final List<List<GeoPoint>> lines = new ArrayList<>();
        final List<Boolean> closed = new ArrayList<>();
        final KmzPointLabels elementLabels=new KmzPointLabels(ui);
        private final LineNameZoom lineNameZoom=new LineNameZoom();
        final java.util.Map<Integer,ElementLabelGeometry> labelGeometry=new java.util.HashMap<>();
        final Paint pp = new Paint(Paint.ANTI_ALIAS_FLAG), tp = new Paint(Paint.ANTI_ALIAS_FLAG), lp = new Paint(Paint.ANTI_ALIAS_FLAG), gp = new Paint(Paint.ANTI_ALIAS_FLAG), halo = new Paint(Paint.ANTI_ALIAS_FLAG), hfp = new Paint(Paint.ANTI_ALIAS_FLAG), selRing = new Paint(Paint.ANTI_ALIAS_FLAG), pwp = new Paint(Paint.ANTI_ALIAS_FLAG), prp = new Paint(Paint.ANTI_ALIAS_FLAG), mkSt = new Paint(Paint.ANTI_ALIAS_FLAG), mkSh = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint gRing = new Paint(Paint.ANTI_ALIAS_FLAG), gArrow = new Paint(Paint.ANTI_ALIAS_FLAG), gTxt = new Paint(Paint.ANTI_ALIAS_FLAG), gTxtH = new Paint(Paint.ANTI_ALIAS_FLAG), gChip = new Paint(Paint.ANTI_ALIAS_FLAG), gChipT = new Paint(Paint.ANTI_ALIAS_FLAG);   // guide-on-map ring/arrow (approved Dec 10)
        final RectF tmpR = new RectF();
        final float[] slotX = new float[4], slotY = new float[4];   // pointLabel slot scratch (no per-frame arrays, Dec 10)
        final Point tmp = new Point(), tmp2 = new Point();
        final java.util.HashMap<Integer, Object[]> labelCache = new java.util.HashMap<>();   // i -> {sp, name, z, hasZ, code, parts, one}: label strings build once per point, not once per frame (performance, approved Dec 10)
        int labelCacheSig = -1;
        final Store store;
        final boolean readOnly;
        boolean hideReadOnlyPoints;
        MapOverlay() { this(MainActivity.this.store, false); }
        MapOverlay(Store model, boolean readOnly) {
            store = model; this.readOnly = readOnly;
            lp.setStyle(Paint.Style.STROKE); lp.setStrokeWidth(4); lp.setColor(0xFF0B7285);
            gp.setStyle(Paint.Style.STROKE); gp.setStrokeWidth(6); gp.setColor(0xFFD9480F); gp.setPathEffect(new DashPathEffect(new float[]{24, 14}, 0));
            PointLabelInk.paints(tp,halo);
        }
        private GeoPoint pts0(Store.SLine l) { double[] ll = Crs.fromKey(l.crs).toLatLon(l.pts.get(0)[0], l.pts.get(0)[1]); return new GeoPoint(ll[0], ll[1]); }
        void rebuild() {
            labelCache.clear();labelGeometry.clear();
            pts.clear(); lines.clear(); closed.clear();
            for (Store.SPoint p : store.points) { double[] ll = p.latLon(); pts.add(new GeoPoint(ll[0], ll[1])); }
            for (Store.SLine l : store.lines) {
                Crs c = Crs.fromKey(l.crs); List<GeoPoint> g = new ArrayList<>();
                for (double[] d : l.pts) { double[] ll = c.toLatLon(d[0], d[1]); g.add(new GeoPoint(ll[0], ll[1])); }
                lines.add(g); closed.add(l.closed);
            }
        }
        private final java.util.IdentityHashMap<List<GeoPoint>, Object[]> cloudCache = new java.util.IdentityHashMap<>();
        final Paint gridp = new Paint(Paint.ANTI_ALIAS_FLAG);
        /** Metre grid step: a 1-2-5 round value keeping lines ~48-128 px apart at the current zoom (wider band, approved Dec 9). */
        static double gridStep(float pxPerMeter) {
            double target = 96.0 / Math.max(pxPerMeter, 1e-6);   // metres that would span 96 px
            double mag = Math.pow(10, Math.floor(Math.log10(target)));
            for (double m : new double[]{1, 2, 5, 10}) if (m * mag >= target * 0.5) { double st = m * mag; if (st * pxPerMeter >= 48) return st; }
            return 10 * mag;
        }
        /** Subtle metre grid under the work, only in the No Map style (approved mockup, Dec 9); aligned to the project CRS easting/northing near the screen center. */
        /** Draws one block placement: member shapes (and nested inserts, depth-guarded with a cycle
            guard) rotated/scaled about the insert point (approved Dec 9). Nested transforms compose by
            adding rotations and multiplying scales; a rotated non-uniform nested scale is approximate. */
        void drawIns(Canvas c, Projection pr, Store.SIns ins, int depth, java.util.Set<String> guard) {
            if (depth > 8 || !guard.add(ins.name)) return;
            Store.SBlk bk = store.blockDef(ins.name); if (bk == null) { guard.remove(ins.name); return; }
            Crs ic = ins.crs == null || ins.crs.isEmpty() ? Crs.fromKey(bk.members.isEmpty() ? "GEO" : bk.members.get(0).crs) : Crs.fromKey(ins.crs);
            double ca = Math.cos(Math.toRadians(ins.rot)), sa = Math.sin(Math.toRadians(ins.rot));
            for (Store.SLine ml : bk.members) {
                if (store.hidden.contains(ml.layer == null ? "" : ml.layer)) continue;
                /* the placement's own settings win over the member's (Basem, Dec 29: a block selected on its own gets the same card as a shape) */
                int mcol = ins.colorRgb != 0 ? (0xFF000000 | ins.colorRgb) : ins.color != 0 ? Aci.rgb(ins.color, darkMap()) : Aci.lineColor(ml, darkMap());
                String mlt = ins.ltype != null && !ins.ltype.isEmpty() ? ins.ltype : ml.ltype;
                int mlw = ins.weight != 0 ? ins.weight : ml.weight;
                float mlsw = mlw > 0 ? (float) (3 + mlw / 12.0) : 4;
                lp.setColor(mcol); lp.setStrokeWidth(mlsw); lp.setPathEffect(Store.dashFor(mlt, Math.max(1.5f, mlsw / 2f)));
                if (ml.isCircle() && !ml.pts.isEmpty()) {
                    double[] d = ml.pts.get(0); double dx = d[0] * ins.sx, dy = d[1] * ins.sy;
                    double[] ll2 = ic.toLatLon(ins.e + dx * ca - dy * sa, ins.n + dx * sa + dy * ca);
                    pr.toPixels(new GeoPoint(ll2[0], ll2[1]), tmp);
                    c.drawCircle(tmp.x, tmp.y, pr.metersToPixels((float) (ml.param * (Math.abs(ins.sx) + Math.abs(ins.sy)) / 2)), lp); continue;
                }
                if (ml.isHatch() && ml.pts.size() >= 3) { drawHatchX(c, pr, ml, ins.e, ins.n, ca, sa, ins.sx, ins.sy, ic, lp, mcol); continue; }
                Path bp = new Path(); boolean bf = true;
                for (double[] d : ml.pts) {
                    double dx = d[0] * ins.sx, dy = d[1] * ins.sy;
                    double[] ll2 = ic.toLatLon(ins.e + dx * ca - dy * sa, ins.n + dx * sa + dy * ca);
                    pr.toPixels(new GeoPoint(ll2[0], ll2[1]), tmp);
                    if (bf) { bp.moveTo(tmp.x, tmp.y); bf = false; } else bp.lineTo(tmp.x, tmp.y);
                }
                if (ml.closed) bp.close();
                c.drawPath(bp, lp);
            }
            for (Store.SIns ni : bk.inserts) {   // nested inserts (approved Dec 9)
                double dx = ni.e * ins.sx, dy = ni.n * ins.sy;
                Store.SIns w = new Store.SIns(); w.name = ni.name; w.crs = ins.crs;
                w.e = ins.e + dx * ca - dy * sa; w.n = ins.n + dx * sa + dy * ca;
                w.sx = ins.sx * ni.sx; w.sy = ins.sy * ni.sy; w.rot = ins.rot + ni.rot;
                drawIns(c, pr, w, depth + 1, guard);
            }
            guard.remove(ins.name);
        }

        /** Top-level hatch: fill (solid dense, pattern light) + clipped pattern segments (approved Dec 9). */
        void drawHatch(Canvas c, Projection pr, Store.SLine sl, List<GeoPoint> g, Paint p) {
            Crs hc = Crs.fromKey(sl.crs);
            Path path = new Path(); path.setFillType(Path.FillType.EVEN_ODD);
            boolean first = true;
            for (GeoPoint q : g) { pr.toPixels(q, tmp); if (first) { path.moveTo(tmp.x, tmp.y); first = false; } else path.lineTo(tmp.x, tmp.y); }
            path.close();
            for (List<double[]> ring : sl.islands) {
                boolean f2 = true;
                for (double[] v : ring) { double[] ll2 = hc.toLatLon(v[0], v[1]); pr.toPixels(new GeoPoint(ll2[0], ll2[1]), tmp);
                    if (f2) { path.moveTo(tmp.x, tmp.y); f2 = false; } else path.lineTo(tmp.x, tmp.y); }
                path.close();
            }
            int col = Aci.lineColor(sl, darkMap());
            int alpha = sl.hatchSolid ? 0x88 : 0x22;
            hfp.setStyle(Paint.Style.FILL); hfp.setColor((col & 0xFFFFFF) | (alpha << 24)); c.drawPath(path, hfp);
            c.drawPath(path, p);   // boundary stroke with the entity's own paint
            if (sl.hatchSolid) return;
            long key = Hatch.key(sl.pts, sl.islands);
            if (sl.hatchSegs == null || sl.hatchKey != key) { sl.hatchSegs = hatchSegs(sl); sl.hatchKey = key; }
            p.setPathEffect(null);
            for (double[] sg : sl.hatchSegs) {
                double[] a = hc.toLatLon(sg[0], sg[1]); double[] b2 = hc.toLatLon(sg[2], sg[3]);
                pr.toPixels(new GeoPoint(a[0], a[1]), tmp); float x1 = tmp.x, y1 = tmp.y;
                pr.toPixels(new GeoPoint(b2[0], b2[1]), tmp);
                c.drawLine(x1, y1, tmp.x, tmp.y, p);
            }
        }

        /** Block-member hatch: same as drawHatch but every file-space point passes the insert transform first. */
        void drawHatchX(Canvas c, Projection pr, Store.SLine ml, double e, double n, double ca, double sa, double sx, double sy, Crs ic, Paint p, int col) {
            Path path = new Path(); path.setFillType(Path.FillType.EVEN_ODD);
            boolean first = true;
            for (double[] d : ml.pts) {
                double dx = d[0] * sx, dy = d[1] * sy;
                double[] ll2 = ic.toLatLon(e + dx * ca - dy * sa, n + dx * sa + dy * ca);
                pr.toPixels(new GeoPoint(ll2[0], ll2[1]), tmp);
                if (first) { path.moveTo(tmp.x, tmp.y); first = false; } else path.lineTo(tmp.x, tmp.y);
            }
            path.close();
            for (List<double[]> ring : ml.islands) {
                boolean f2 = true;
                for (double[] v : ring) { double dx = v[0] * sx, dy = v[1] * sy;
                    double[] ll2 = ic.toLatLon(e + dx * ca - dy * sa, n + dx * sa + dy * ca);
                    pr.toPixels(new GeoPoint(ll2[0], ll2[1]), tmp);
                    if (f2) { path.moveTo(tmp.x, tmp.y); f2 = false; } else path.lineTo(tmp.x, tmp.y); }
                path.close();
            }
            hfp.setStyle(Paint.Style.FILL); hfp.setColor((col & 0xFFFFFF) | ((ml.hatchSolid ? 0x88 : 0x22) << 24)); c.drawPath(path, hfp);
            c.drawPath(path, p);
            if (ml.hatchSolid) return;
            long key = Hatch.key(ml.pts, ml.islands);
            if (ml.hatchSegs == null || ml.hatchKey != key) { ml.hatchSegs = hatchSegs(ml); ml.hatchKey = key; }
            p.setPathEffect(null);
            for (double[] sg : ml.hatchSegs) {
                double ax = sg[0] * sx, ay = sg[1] * sy, bx2 = sg[2] * sx, by2 = sg[3] * sy;
                double[] la = ic.toLatLon(e + ax * ca - ay * sa, n + ax * sa + ay * ca);
                double[] lb = ic.toLatLon(e + bx2 * ca - by2 * sa, n + bx2 * sa + by2 * ca);
                pr.toPixels(new GeoPoint(la[0], la[1]), tmp); float x1 = tmp.x, y1 = tmp.y;
                pr.toPixels(new GeoPoint(lb[0], lb[1]), tmp);
                c.drawLine(x1, y1, tmp.x, tmp.y, p);
            }
        }

        /** Clipped pattern segments for a hatch (file coordinates). Falls back to a 45-degree family
            (spacing 0.125 x scale, ANSI31-like) when the file carries no definition lines. */
        static List<double[]> hatchSegs(Store.SLine sl) {
            List<List<double[]>> rings = new ArrayList<>();
            List<double[]> outer = new ArrayList<>();
            for (double[] v : sl.pts) outer.add(new double[]{v[0], v[1]});
            rings.add(outer);
            rings.addAll(sl.islands);
            List<Hatch.Def> defs = new ArrayList<>();
            double sc = sl.hatchScale > 0 ? sl.hatchScale : 1;
            for (double[] row : sl.hatchDefs) {
                Hatch.Def d = new Hatch.Def();
                d.angle = row[0] + sl.hatchAngle; d.bx = row[1] * sc; d.by = row[2] * sc; d.dx = row[3] * sc; d.dy = row[4] * sc;
                int k = (int) row[5];
                if (k > 0 && row.length >= 6 + k) { d.dashes = new double[k]; for (int q = 0; q < k; q++) d.dashes[q] = row[6 + q] * sc; }
                defs.add(d);
            }
            if (defs.isEmpty()) {   // flagged fallback: definition lines missing from the file
                Hatch.Def d = new Hatch.Def(); d.angle = 45 + sl.hatchAngle;
                double sp = 0.125 * sc; d.dx = -sp * Math.sin(Math.toRadians(45)); d.dy = sp * Math.cos(Math.toRadians(45));
                defs.add(d);
            }
            return Hatch.segments(rings, defs);
        }

        void drawGrid(Canvas c, MapView mv, Projection pr) {
            float pxPerM = pr.metersToPixels(1f);
            if (pxPerM <= 0) return;
            double step = gridStep(pxPerM); float spx = (float) (step * pxPerM);
            if (spx < 20 || spx > 400) return;
            gridp.setStyle(Paint.Style.STROKE); gridp.setStrokeWidth(2); gridp.setColor(darkMap() ? 0xFF30353C : 0xFFE8EBF0);
            GeoPoint gc = (GeoPoint) pr.fromPixels(mv.getWidth() / 2, mv.getHeight() / 2);
            Crs crs = Crs.fromKey(store.crsKey());
            double[] en = crs.fromLatLon(gc.getLatitude(), gc.getLongitude());
            double mPerUnit = crs.geographic ? 111320.0 * Math.max(0.2, Math.cos(Math.toRadians(gc.getLatitude()))) : 1.0;
            float ox = (float) ((((en[0] * mPerUnit) % step) + step) % step * pxPerM);
            float oy = (float) ((((en[1] * mPerUnit) % step) + step) % step * pxPerM);
            int cx = mv.getWidth() / 2, cy = mv.getHeight() / 2, n = 0;
            Rect bounds = pr.getScreenRect(); // rotated viewport extends beyond the north-up width and height
            for (float x = cx - ox; x >= bounds.left-spx && n < 200; x -= spx, n++) c.drawLine(x, bounds.top, x, bounds.bottom, gridp);
            for (float x = cx - ox + spx; x <= bounds.right+spx && n < 400; x += spx, n++) c.drawLine(x, bounds.top, x, bounds.bottom, gridp);
            for (float y = cy + oy; y >= bounds.top-spx && n < 600; y -= spx, n++) c.drawLine(bounds.left, y, bounds.right, y, gridp);
            for (float y = cy + oy + spx; y <= bounds.bottom+spx && n < 800; y += spx, n++) c.drawLine(bounds.left, y, bounds.right, y, gridp);
        }
        @Override public void draw(Canvas c, MapView mv, boolean shadow) {
            if (shadow) return;
            Projection pr = mv.getProjection();
            if (store.mapStyle().equals("nomap") && store.prefs.getBoolean("grid", true)) drawGrid(c, mv, pr);
            for (int i = 0; i < lines.size(); i++) {
                if (store.hidden.contains(store.lines.get(i).layer == null ? "" : store.lines.get(i).layer)) continue;
                lp.setColor(Aci.lineColor(store.lines.get(i), darkMap()));   /* stored color, else closed red / open green, same as the CAD export (ACI 1 / ACI 3) */
                Store.SLine sl = store.lines.get(i);
                Store.SLayer ld = store.layerDef(sl.layer);   /* linetype/weight: entity setting wins, else the layer's (approved Dec 9) */
                String lt = sl.ltype != null && !sl.ltype.isEmpty() ? sl.ltype : (ld == null || ld.ltype == null ? "" : ld.ltype);
                int lw = sl.weight != 0 ? sl.weight : (ld == null ? 0 : ld.weight);
                float lsw = lw > 0 ? (float) (3 + lw / 12.0) : 4;
                lp.setStrokeWidth(lsw); lp.setPathEffect(Store.dashFor(lt, Math.max(1.5f, lsw / 2f)));
                if (sl.isCircle() && !sl.pts.isEmpty()) {   // circle: anchor is its center, param the radius
                    pr.toPixels(pts0(sl), tmp); c.drawCircle(tmp.x, tmp.y, pr.metersToPixels((float) sl.param), lp); continue;
                }
                List<GeoPoint> g = lines.get(i); Path path = new Path(); boolean first = true;
                if (sl.isLeader() && g.size() >= 3) {   // leader: line to the bend and the landing, filled arrowhead at the tip, text at the end
                    Point p0 = new Point(), p1 = new Point(), p2 = new Point(); pr.toPixels(g.get(0), p0); pr.toPixels(g.get(1), p1); pr.toPixels(g.get(2), p2);
                    path.moveTo(p0.x, p0.y); path.lineTo(p1.x, p1.y); path.lineTo(p2.x, p2.y); c.drawPath(path, lp);
                    double dx = p1.x - p0.x, dy = p1.y - p0.y, d = Math.hypot(dx, dy);
                    if (d > 1) { double ux = dx / d, uy = dy / d, L = Math.min(26, d * 0.9), W = 9; float bx = (float) (p0.x + ux * L), by = (float) (p0.y + uy * L);
                        Path ah = new Path(); ah.moveTo(p0.x, p0.y); ah.lineTo((float) (bx - uy * W), (float) (by + ux * W)); ah.lineTo((float) (bx + uy * W), (float) (by - ux * W)); ah.close();
                        Paint.Style st = lp.getStyle(); lp.setStyle(Paint.Style.FILL); c.drawPath(ah, lp); lp.setStyle(st); }
                    if (!readOnly && sl.text != null && !sl.text.isEmpty() && mv.getZoomLevelDouble() >= 14) { float w = tp.measureText(sl.text); if (store.prefs.getBoolean("labelBg", true)) labelPill(c, p2.x + 2, p2.y - 40, p2.x + 16 + w, p2.y - 4); else { halo.setTextSize(tp.getTextSize()); c.drawText(sl.text, p2.x + 9, p2.y - 12, halo); } c.drawText(sl.text, p2.x + 9, p2.y - 12, tp); }   // labelBg off = bare text with a light edge (approved Dec 10)
                    continue;
                }
                if (sl.isArc() && g.size() >= 3) {   // three-point arc through start / on-arc / end
                    Point pa = new Point(), pm = new Point(), pb = new Point();
                    pr.toPixels(g.get(0), pa); pr.toPixels(g.get(1), pm); pr.toPixels(g.get(2), pb);
                    double[] sa = DrawGeo.screenArc(pa.x, pa.y, pm.x, pm.y, pb.x, pb.y);   // angles clockwise from +x, as Canvas.drawArc expects
                    if (sa != null) {
                        float rr = (float) sa[2]; RectF ov = new RectF((float) sa[0] - rr, (float) sa[1] - rr, (float) sa[0] + rr, (float) sa[1] + rr);
                        c.drawArc(ov, (float) sa[3], (float) sa[4], false, lp); continue;
                    }
                }
                if (sl.isCloud() && g.size() >= 2) {   // revision cloud: bulged arcs between the boundary vertices
                    // Arc geometry is built once per shape and zoom level (relative to the first vertex) and only translated while panning.
                    double zoom = mv.getZoomLevelDouble(); Point o = new Point(); pr.toPixels(g.get(0), o);
                    Object[] ce = cloudCache.get(g);
                    if (ce == null || ((Double) ce[0]) != zoom || ((Double) ce[2]) != sl.param) {
                        int n = g.size(); Point p0 = new Point(), p1 = new Point(); Path cp = new Path(); boolean f1 = true;
                        for (int k = 0; k < n; k++) {
                            pr.toPixels(g.get(k), p0); pr.toPixels(g.get((k + 1) % n), p1);
                            List<double[]> seg = DrawGeo.bulgeSeg(p0.x - o.x, p0.y - o.y, p1.x - o.x, p1.y - o.y, -(sl.param != 0 ? sl.param : DrawGeo.CLOUD_BULGE), 6);   // pixel y points down, so the bulge sign flips to keep the cloud outward on screen
                            for (double[] q : seg) { if (f1) { cp.moveTo((float) q[0], (float) q[1]); f1 = false; } else cp.lineTo((float) q[0], (float) q[1]); } }
                        cp.close(); ce = new Object[]{zoom, cp, sl.param}; cloudCache.put(g, ce);
                        if (cloudCache.size() > 400) { cloudCache.clear(); cloudCache.put(g, ce); }
                    }
                    c.save(); c.translate(o.x, o.y); c.drawPath((Path) ce[1], lp); c.restore(); continue;
                }
                if (sl.isHatch() && g.size() >= 3) { drawHatch(c, pr, sl, g, lp); continue; }
                for (GeoPoint q : g) { pr.toPixels(q, tmp); if (first) { path.moveTo(tmp.x, tmp.y); first = false; } else path.lineTo(tmp.x, tmp.y); }
                if (closed.get(i)) path.close();
                c.drawPath(path, lp);
            }
            for (Store.SIns ins : store.inserts) {   // placed blocks: member shapes rotated/scaled about the insert point (approved Dec 9)
                drawIns(c, pr, ins, 0, new java.util.HashSet<String>());
            }
            boolean showNames = mv.getZoomLevelDouble() >= 15;
            if (!readOnly && loc != null) {
                GeoPoint me = new GeoPoint(loc.getLatitude(), loc.getLongitude());
                pr.toPixels(me, tmp2);
                float rad = pr.metersToPixels(Math.max(loc.getAccuracy(), 1f));
                pp.setStyle(Paint.Style.FILL); pp.setColor(0x331971C2); c.drawCircle(tmp2.x, tmp2.y, Math.min(rad, 400), pp);
                if (selected >= 0 && selected < pts.size()) {
                    pr.toPixels(pts.get(selected), tmp);
                    c.drawLine(tmp2.x, tmp2.y, tmp.x, tmp.y, gp);
                    if (guiding && guideMap) drawGuideRing(c, mv, tmp2, tmp);   // approved Dec 10: thin ring + cardinals on the guidance line, arrow toward the point, distance chip below
                }
                pp.setColor(Color.WHITE); c.drawCircle(tmp2.x, tmp2.y, 16, pp);
                pp.setColor(0xFF1971C2); c.drawCircle(tmp2.x, tmp2.y, 11, pp);
            }
            ElementLabelChoices choices=ElementLabelChoices.read(store.prefs,ElementLabelMode.PROJECT);
            boolean showPoints=readOnly?!hideReadOnlyPoints:choices.points.pointsVisible();
            final List<RectF> placed = new ArrayList<>();   // label boxes already on screen (declutter)
            Rect scr = pr.getScreenRect();   // enclosing rectangle of the rotated canvas
            int mgn = 90, scrW = mv.getWidth(), scrH = mv.getHeight();
            boolean rotated=mv.getMapOrientation()!=0;
            int onScreen = 0;
            selRing.setStyle(Paint.Style.STROKE); selRing.setStrokeWidth(5); selRing.setColor(0xFFD9480F);
            final String ptShape = PtMarker.shape(store.prefs); final int ptSize = PtMarker.size(store.prefs);
            if(showPoints)for (int i = 0; i < pts.size(); i++) {
                if (store.hidden.contains(ptLayer(store.points.get(i)))) continue;
                pr.toPixels(pts.get(i), tmp);
                if (tmp.x < scr.left-mgn || tmp.y < scr.top-mgn || tmp.x > scr.right+mgn || tmp.y > scr.bottom+mgn) continue;
                boolean sel = !readOnly && i == selected;
                boolean cadSel = !readOnly && cad != null && cad.selPts.contains(i);
                int pcol = sel ? 0xFFD9480F : (store.points.get(i).reached ? 0xFF2F9E44 : PtMarker.resolve(store.prefs, canvasDark()));
                PtMarker.draw(c, pp, mkSt, mkSh, ptShape, ptSize, tmp.x, tmp.y, pcol, sel);
                if (cadSel) c.drawCircle(tmp.x, tmp.y, 19, selRing);
                if (rotated) pr.rotateAndScalePoint(tmp.x,tmp.y,tmp);
                if (tmp.x < -mgn || tmp.y < -mgn || tmp.x > scrW+mgn || tmp.y > scrH+mgn) continue;
                onScreen++;
                if (choices.points.labelsVisible() && (sel||cadSel)) {
                    if (rotated) { c.save(); c.concat(pr.getInvertedScaleRotateCanvasMatrix()); }
                    pointLabel(c,i,tmp.x,tmp.y,placed,sel,choices.points);
                    if (rotated) c.restore();
                }
            }
            // Keep generated point and measurement labels upright. Their anchors, collisions and
            // exclusion zones use screen pixels from the same projection as the rotated geometry.
            if (rotated) { c.save(); c.concat(pr.getInvertedScaleRotateCanvasMatrix()); }
            if (!readOnly && choices.points.labelsVisible() && showNames && !labelsSuppressed(onScreen,scrW,scrH,tp.getTextSize(),labelHideMult())) {
                for (int i=0;i<pts.size();i++) {
                    if ((!readOnly&&(i==selected||(cad!=null&&cad.selPts.contains(i)))) || store.hidden.contains(ptLayer(store.points.get(i)))) continue;
                    pr.toPixels(pts.get(i),tmp);
                    if (rotated) pr.rotateAndScalePoint(tmp.x,tmp.y,tmp);
                    if (tmp.x < -mgn || tmp.y < -mgn || tmp.x > scrW+mgn || tmp.y > scrH+mgn) continue;
                    pointLabel(c,i,tmp.x,tmp.y,placed,false,choices.points);
                }
            }
            if (!readOnly) drawElementMeasurements(c,pr,mv,choices,placed,ptSize,rotated);
            if (rotated) c.restore();
        }
        private void drawElementMeasurements(Canvas c,Projection pr,MapView mv,ElementLabelChoices choices,List<RectF> placed,int ptSize,boolean rotated){
            double zoom=mv.getZoomLevelDouble();
            boolean showLineNames=lineNameZoom.update(zoom);
            if(!choices.hasShapes()||zoom<14){elementLabels.clear();return;}
            elementLabels.start(mv.getWidth(),mv.getHeight(),elementLabelObstacles);
            Rect ob=new Rect();for(RectF p:placed){p.roundOut(ob);elementLabels.reserve(ob);}
            if(choices.points.pointsVisible())for(int i=0;i<pts.size();i++){
                if(store.hidden.contains(ptLayer(store.points.get(i))))continue;
                pr.toPixels(pts.get(i),tmp);
                if (rotated) pr.rotateAndScalePoint(tmp.x,tmp.y,tmp);
                boolean highlighted=i==selected||(cad!=null&&cad.selPts.contains(i));
                elementLabels.marker(tmp.x,tmp.y,Math.max(ui.dp(7),highlighted?22:(int)PtMarker.radius(ptSize)+4));
            }
            for(int i=0;i<lines.size();i++){
                Store.SLine sl=store.lines.get(i);
                if(store.hidden.contains(sl.layer==null?"":sl.layer)||sl.isLeader()||lines.get(i).isEmpty())continue;
                boolean closedShape=sl.closed||sl.isCircle()||sl.isHatch()||sl.isCloud();
                ElementLabelMode mode=choices.shape(closedShape);
                if(!closedShape&&!showLineNames)mode=mode.withoutName();
                if(mode==ElementLabelMode.HIDE||sl.sourceBoundary==2)continue;
                if(mode==ElementLabelMode.NAME&&(sl.sourceName==null||sl.sourceName.trim().isEmpty()))continue;
                // The first/last vertices are not enough to cull a long shape; avoid expensive measurement until it nears this viewport.
                if(!labelGeometry.containsKey(i)){
                    boolean nearby=false;int wx=mv.getWidth(),hy=mv.getHeight();
                    int minX=Integer.MAX_VALUE,maxX=Integer.MIN_VALUE,minY=Integer.MAX_VALUE,maxY=Integer.MIN_VALUE;
                    for(GeoPoint p:lines.get(i)){pr.toPixels(p,tmp);if(rotated)pr.rotateAndScalePoint(tmp.x,tmp.y,tmp);minX=Math.min(minX,tmp.x);maxX=Math.max(maxX,tmp.x);minY=Math.min(minY,tmp.y);maxY=Math.max(maxY,tmp.y);}
                    nearby=maxX>=0&&maxY>=0&&minX<=wx&&minY<=hy;if(!nearby)continue;
                    labelGeometry.put(i,ElementLabelGeometry.project(sl,lines.get(i),cad));
                }
                ElementLabelGeometry g=labelGeometry.get(i);if(g.onShape==null)continue;
                pr.toPixels(g.onShape,tmp);
                if (rotated) pr.rotateAndScalePoint(tmp.x,tmp.y,tmp);
                if(tmp.x<0||tmp.y<0||tmp.x>=mv.getWidth()||tmp.y>=mv.getHeight())continue;
                // The source polygon's hole rings are independent outlines in the project.
                // Do not pass shell-only dimensions off as measurements of the source polygon.
                double area=sl.sourceBoundary==1?Double.NaN:g.area,length=sl.sourceBoundary==1?Double.NaN:g.length;
                String label=mode.text(ui,sl.sourceName,area,length,g.perimeter);
                Integer leaderColor=!g.perimeter&&mode.names()&&sl.sourceName!=null&&!sl.sourceName.trim().isEmpty()
                        ? Aci.lineColor(sl,darkMap()) : null;
                elementLabels.drawFeature(c,label,tmp.x,tmp.y,g,pr,leaderColor,rotated);
            }
        }
        /** Basem's approved guide-on-map indicator (Dec 10): thin unfilled ring on the guidance line with small bare N/E/S/W letters on its perimeter (map-relative: N follows the map's north), a blue arrow lying on the line toward the point, and the distance on a dark chip below. */
        void drawGuideRing(Canvas c, MapView mv, Point u, Point t) {
            float dx = t.x - u.x, dy = t.y - u.y, len = (float) Math.hypot(dx, dy); if (len < 1) return;
            float ux = dx / len, uy = dy / len;
            float r = ui.dp(46), off = guideRingOffset(len, ui.dp(70), ui.dp(150));
            float cx = u.x + ux * off, cy = u.y + uy * off;
            // MapView rotates the ring and its anchors. Keep the letters and distance upright.
            float rotation=mv.getMapOrientation();
            gRing.setStyle(Paint.Style.STROKE); gRing.setStrokeWidth(ui.dp(2)); gRing.setColor(ui.primaryInk);
            c.drawCircle(cx, cy, r, gRing);
            gTxt.setColor(Color.WHITE); gTxt.setTextSize(ui.dp(14)); gTxt.setTextAlign(Paint.Align.CENTER); gTxt.setFakeBoldText(true); gTxt.setStyle(Paint.Style.FILL);
            gTxtH.set(gTxt); gTxtH.setStyle(Paint.Style.STROKE); gTxtH.setStrokeWidth(ui.dp(2)); gTxtH.setColor(0xFF1E2228);
            String[] cards = {"N", "E", "S", "W"};
            for (int i = 0; i < 4; i++) {
                double[] v = guideArrowVec(i * 90, 0);
                float lx = cx + (float) v[0] * r, ly = cy + (float) v[1] * r;
                float ty = ly - (gTxt.descent() + gTxt.ascent()) / 2;
                if (rotation!=0) { c.save(); c.rotate(-rotation,lx,ly); }
                c.drawText(cards[i], lx, ty, gTxtH); c.drawText(cards[i], lx, ty, gTxt);
                if (rotation!=0) c.restore();
            }
            float back = r * 0.5f, shaft = r * 0.4f, hl = r * 0.45f, hw = r * 0.29f;   // head tip at 0.85r, inside the ring
            float bx = cx - ux * back, by = cy - uy * back, ax = cx + ux * shaft, ay = cy + uy * shaft;
            gArrow.setColor(ui.primaryInk); gArrow.setStrokeWidth(ui.dp(5)); gArrow.setStrokeCap(Paint.Cap.ROUND); gArrow.setStyle(Paint.Style.FILL);
            c.drawLine(bx, by, ax, ay, gArrow);
            Path head = new Path(); head.moveTo(ax + ux * hl, ay + uy * hl); head.lineTo(ax - uy * hw, ay + ux * hw); head.lineTo(ax + uy * hw, ay - ux * hw); head.close();
            c.drawPath(head, gArrow);
            String dt = guideMapDistText();
            if (!dt.isEmpty()) {
                if (rotation!=0) { c.save(); c.rotate(-rotation,cx,cy); }
                gChipT.setColor(ui.primaryInk); gChipT.setTextSize(ui.dp(15)); gChipT.setTextAlign(Paint.Align.CENTER); gChipT.setFakeBoldText(true); gChipT.setStyle(Paint.Style.FILL);
                float tw = gChipT.measureText(dt), pad = ui.dp(12), chh = ui.dp(34), top = cy + r + ui.dp(12);
                tmpR.set(cx - tw / 2 - pad, top, cx + tw / 2 + pad, top + chh);
                gChip.setColor(0xEB2B3138); gChip.setStyle(Paint.Style.FILL); c.drawRoundRect(tmpR, chh / 2, chh / 2, gChip);
                c.drawText(dt, cx, top + chh / 2 - (gChipT.descent() + gChipT.ascent()) / 2, gChipT);
                if (rotation!=0) c.restore();
            }
        }

        /** White pill with a thin ring behind on-map text: dark text stays readable over ANY base map and theme (device feedback Dec 9). */
        void labelPill(Canvas c, float l, float t, float rr, float b) {   // reused paints/rect: no per-label allocations every frame (performance, Dec 9)
            tmpR.set(l,t,rr,b); PointLabelInk.pill(c,tmpR,pwp,prp);
        }
        /** True when more points are on screen than could ever carry a readable label: a label needs roughly
            4x1.7 text-size cells, so beyond screen/cell the names would all collide anyway. */
        static boolean labelsSuppressed(int onScreen, int scrW, int scrH, float textSize) { return labelsSuppressed(onScreen, scrW, scrH, textSize, 1.0); }
        /** mult scales the capacity ("Hide earlier" 0.5, "Hide later" 2.0); mult <= 0 means "Always show" (Basem, Dec 10). */
        static boolean labelsSuppressed(int onScreen, int scrW, int scrH, float textSize, double mult) {
            if (mult <= 0) return false;
            double cell = (textSize * 4.0) * (textSize * 1.7);
            return onScreen > mult * (scrW * scrH) / cell;
        }
        double labelHideMult() { String lh = store.prefs.getString("labelHide", "auto"); return lh.equals("never") ? 0 : lh.equals("early") ? 0.5 : lh.equals("late") ? 2.0 : 1.0; }

        /** Point name label with declutter: tries above-right, below-right, above-left, below-left; hides when every slot
            overlaps an already drawn label. force (the selected point) draws the first slot regardless. */
        void pointLabel(Canvas c, int i, float x, float y, List<RectF> placed, boolean force, ElementLabelChoices.Point style) {
            int sig = (style.ordinal()<<16) | (MapLabels.num(store.prefs) ? 1 : 0) | (MapLabels.z(store.prefs) ? 2 : 0) | (MapLabels.code(store.prefs) ? 4 : 0) | (MapLabels.vertical(store.prefs) ? 8 : 0) | (elevationPlaces() << 4);
            if (sig != labelCacheSig) { labelCache.clear(); labelCacheSig = sig; }   // label settings changed: rebuild once
            Store.SPoint sp = store.points.get(i);
            Object[] e = labelCache.get(i);
            if (e == null || e[0] != sp || !sp.name.equals(e[1]) || sp.z != (Double) e[2] || sp.hasZ != (Boolean) e[3] || !java.util.Objects.equals(sp.code, e[4])) {
                boolean vert = MapLabels.vertical(store.prefs);
                List<String> fields=style.parts(sp,store.prefs);
                e = new Object[]{sp, sp.name, sp.z, sp.hasZ, sp.code,
                        vert ? fields : null,
                        vert ? null : String.join(" \u00b7 ",fields)};
                labelCache.put(i, e);
            }
            @SuppressWarnings("unchecked") List<String> parts = (List<String>) e[5];
            String one = (String) e[6];
            if (parts != null ? parts.isEmpty() : one.isEmpty()) return;   // every label field off: no label, no pill (device feedback Dec 10)
            int lines = parts != null ? parts.size() : 1;
            float w = 0;
            if (parts != null) for (String q : parts) w = Math.max(w, tp.measureText(q)); else w = tp.measureText(one);
            // candidate slots: {text-start x, topmost baseline}: above-right, below-right, above-left, below-left
            // slot scratch arrays are fields: no per-label allocations every frame (performance, Dec 10)
            float topAbove = y - 12 - (lines - 1) * 34, topBelow = y + 40;
            slotX[0] = x + 20;        slotY[0] = topAbove;
            slotX[1] = x + 20;        slotY[1] = topBelow;
            slotX[2] = x - 20 - w;    slotY[2] = topAbove;
            slotX[3] = x - 20 - w;    slotY[3] = topBelow;
            for (int k = 0; k < 4; k++) {
                tmpR.set(slotX[k] - 6, slotY[k] - 34, slotX[k] + w + 6, slotY[k] + (lines - 1) * 34 + 12);
                boolean hit = false;
                for (RectF q : placed) if (RectF.intersects(tmpR, q)) { hit = true; break; }
                if (hit && !(force && k == 0)) continue;
                boolean bg = store.prefs.getBoolean("labelBg", true);   // Text background setting (approved Dec 10): pill on by default
                if (bg) labelPill(c, tmpR.left, tmpR.top, tmpR.right, tmpR.bottom);   // solid white pill: readable over satellite on any theme (device feedback Dec 9)
                else halo.setTextSize(tp.getTextSize());
                if (parts != null) for (int q = 0; q < parts.size(); q++) { float ly = slotY[k] + q * 34; if (!bg) c.drawText(parts.get(q), slotX[k], ly, halo); c.drawText(parts.get(q), slotX[k], ly, tp); }
                else { if (!bg) c.drawText(one, slotX[k], slotY[k], halo); c.drawText(one, slotX[k], slotY[k], tp); }
                placed.add(new RectF(tmpR)); return;   // one allocation, only when a label actually places
            }
        }
        @Override public boolean onSingleTapConfirmed(MotionEvent e, MapView mv) {
            if (readOnly) return false;
            // A pending «على الخريطة» side pick owns the tap. Without this the tap went to the drawing path instead:
            // it added a third point (or did nothing) and the arc came out of the three-point path, not the radius (Basem, Dec 29).
            if (cad != null && cad.arcSidePick != 0) return cad.pick(e);
            if (cad != null && cad.drawing() && cad.mode != CadUi.VERTEX && cad.mode != CadUi.POINT) {
                String cm = store.prefs.getString("connect", "cross");
                if (cm.equals("cross")) return false;
                Projection pr = mv.getProjection();   // the map may be rotated: read the finger in the map's own space
                int best = -1; double bd = ui.dp(28);
                if(projectPointsVisible())for (int i = 0; i < pts.size(); i++) {
                    if (store.hidden.contains(ptLayer(store.points.get(i)))) continue;
                    pr.toPixels(pts.get(i), tmp);
                    double d = Math.hypot(tmp.x - e.getX(), tmp.y - e.getY());
                    if (d < bd) { bd = d; best = i; }
                }
                if (best >= 0) {
                    final java.util.List<Integer> cand = new java.util.ArrayList<>();
                    for (int i = 0; i < pts.size(); i++) {
                        if (i == best || store.hidden.contains(ptLayer(store.points.get(i)))) continue;
                        pr.toPixels(pts.get(i), tmp);
                        double d = Math.hypot(tmp.x - e.getX(), tmp.y - e.getY());
                        if (d < ui.dp(28) && Math.abs(d - bd) <= ui.dp(6)) cand.add(i);
                    }
                    if (cand.isEmpty()) cad.tapPoint(best);
                    else {
                        cand.add(0, best);
                        String[] nm = new String[cand.size()];
                        for (int i = 0; i < cand.size(); i++) nm[i] = store.points.get(cand.get(i)).name;
                        ui.dlg(MainActivity.this).setTitle(ui.t("Which point?", "أي نقطة؟")).setItems(nm, (d2, w) -> cad.tapPoint(cand.get(w))).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
                    }
                } else if (cm.equals("both")) {
                    GeoPoint g = (GeoPoint) pr.fromPixels((int) e.getX(), (int) e.getY());
                    cad.tapFree(g.getLatitude(), g.getLongitude());
                }
                return true;
            }
            if (cad != null && cad.mode == CadUi.VERTEX) return cad.pick(e);   // vertex edit owns taps; empty taps keep editing
            if (cad != null && cad.drawing()) return false;
            if (cad != null && cad.ownsMapTaps()) return cad.pick(e);   // a pending CAD op (break, fillet, trim...) owns taps, even near survey points (device feedback Dec 9)
            Projection pr = mv.getProjection(); int best = -1; double bd = ui.dp(32);
            if(projectPointsVisible())for (int i = 0; i < pts.size(); i++) {
                if (store.hidden.contains(ptLayer(store.points.get(i)))) continue;
                pr.toPixels(pts.get(i), tmp);
                double d = Math.hypot(tmp.x - e.getX(), tmp.y - e.getY());
                if (d < bd) { bd = d; best = i; }
            }
            if (best >= 0) { select(best); return true; }
            if (cad != null) {
                boolean hp = cad.pick(e);
                if (cad.selKind == 0 && cad.selTotal() == 0 && selected >= 0) { deselectPoint(); return true; }   // an empty tap clears a selected point and closes its card too (Basem, Dec 29: video)
                return hp;
            }
            return false;
        }
    }

    private static String ptLayer(Store.SPoint p) { return p.layer == null || p.layer.isEmpty() ? "POINTS" : p.layer; }

    private void select(int i) {
        if (cad != null) cad.clearSel();
        selected = i; arrivedNotified = false; updateSelCard(); updateGuide(); if (map != null) map.invalidate();
    }


    // ------------------------------------------------------------ projects
    private String safeName(String n) { String t = n.replaceAll("[\\\\/:*?\"<>|\\s]+", "_"); return t.isEmpty() ? "points" : t; }

    private View projectChip(boolean shadow) {
        LinearLayout c = ui.hbox(); c.setBackground(ui.round(ui.card, 22)); if (shadow) c.setElevation(ui.dp(3)); c.setPadding(ui.dp(14), 0, ui.dp(12), 0);
        c.addView(icon("folder", 18, ui.primaryInk));
        TextView t = ui.label(store.projectName(), 14, ui.text, true); t.setMaxLines(1); t.setEllipsize(android.text.TextUtils.TruncateAt.END); t.setHorizontallyScrolling(false);
        t.setPaddingRelative(ui.dp(8), 0, ui.dp(6), 0); chipLabels.add(t);
        c.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        c.addView(icon("chev", 16, ui.sub));
        c.setOnClickListener(v -> projectsSheet());
        return c;
    }

    private void updateChips() { for (TextView t : chipLabels) t.setText(store.projectName() + (store.dirty ? " \u25CF" : "")); }

    private String when(long ms) {
        if (ms <= 0) return "";
        Calendar a = Calendar.getInstance(), b = Calendar.getInstance(); b.setTimeInMillis(ms);
        int dd = a.get(Calendar.DAY_OF_YEAR) - b.get(Calendar.DAY_OF_YEAR) + 365 * (a.get(Calendar.YEAR) - b.get(Calendar.YEAR));
        if (dd == 0) return ui.t("today", "اليوم");
        if (dd == 1) return ui.t("yesterday", "أمس");
        return java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, ui.ar ? new Locale("ar") : Locale.getDefault()).format(new Date(ms));
    }

    private String crsShort(String key) { Crs c = Crs.fromKey(key); return c.geographic ? "WGS84" : c.label.split(" - ")[0].trim(); }

    private void afterProjectChange() {
        emptyCardDismissed=false;
        if (cad != null) { cad.setMode(CadUi.SELECT); cad.clearSel(); cad.updateUndo(); }
        if (mainFitIcon != null) mainFitIcon.clear();
        selected = -1; fitted = false; arrivedNotified = false; pointFilter = ""; if (filterBox != null) filterBox.setText("");
        updateChips(); refreshAll();
        refreshSettingsView();
        applyMode();
    }

    private void projectsSheet() {
        Dialog[] h = new Dialog[1]; LinearLayout b = ui.vbox();
        for (Store.Proj p : store.projects()) {
            boolean on = p.id.equals(store.currentId());
            LinearLayout r = ui.hbox(); r.setPadding(0, ui.dp(12), 0, ui.dp(12));
            FrameLayout dot = new FrameLayout(this); android.graphics.drawable.GradientDrawable g = ui.round(Color.TRANSPARENT, 11); g.setStroke(ui.dp(2), ui.primaryInk); dot.setBackground(g);
            if (on) { View in = new View(this); in.setBackground(ui.round(ui.primary, 6)); dot.addView(in, new FrameLayout.LayoutParams(ui.dp(12), ui.dp(12), Gravity.CENTER)); }
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)); dl.setMarginEnd(ui.dp(12)); r.addView(dot, dl);
            LinearLayout col = ui.vbox(); col.addView(ui.label(p.name, 15, ui.text, true));
            int cnt = on ? store.points.size() : p.count;
            col.addView(ui.label(cnt + " " + ui.t("points", "نقطة") + " · " + crsShort(p.crs) + " · " + when(p.modified), 12, ui.sub, false));
            r.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            FrameLayout more = new FrameLayout(this); more.addView(icon("more", 22, ui.sub), new FrameLayout.LayoutParams(ui.dp(22), ui.dp(22), Gravity.CENTER));
            more.setOnClickListener(v -> { h[0].dismiss(); projectMenu(p); });
            r.addView(more, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
            r.setOnClickListener(v -> { h[0].dismiss(); if (!on) leaveGuard(() -> { if (store.switchTo(p.id)) afterProjectChange(); }); });
            b.addView(r); b.addView(ui.divider());
        }
        Button nb = ui.button(ui.t("New project", "مشروع جديد"), true); nb.setOnClickListener(v -> { h[0].dismiss(); newProjectSheet("", store.crsKey()); });
        b.addView(nb, ui.lp(-1, -2, 0, 12, 0, 0));
        h[0] = sheet(ui.t("Projects", "المشاريع"), ui.t("Each project has its own points and coordinate system", "لكل مشروع نقاطه ونظام إحداثياته"), b, null, null);
    }

    private void projectMenu(Store.Proj p) {
        Dialog[] h = new Dialog[1]; LinearLayout b = ui.vbox();
        b.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        String[][] items = {{"check", ui.t("Open project", "فتح المشروع"), "o"}, {"edit", ui.t("Rename", "إعادة تسمية"), "r"}, {"copy", ui.t("Duplicate", "نسخ المشروع"), "d"}, {"save", ui.t("Export points", "تصدير النقاط"), "e"}, {"trash", ui.t("Delete project", "حذف المشروع"), "x"}};
        for (String[] it : items) {
            boolean red = it[2].equals("x"); int col = red ? 0xFFD94141 : ui.primary;
            LinearLayout r = ui.hbox(); r.setPadding(0, ui.dp(13), 0, ui.dp(13)); r.addView(icon(it[0], 22, col));
            TextView t = ui.label(it[1], 15, red ? col : ui.text, false); t.setPaddingRelative(ui.dp(14), 0, 0, 0); r.addView(t);
            r.setOnClickListener(v -> { h[0].dismiss(); projectAction(it[2], p); });
            b.addView(r);
        }
        h[0] = sheet(p.name, (p.id.equals(store.currentId()) ? store.points.size() : p.count) + " " + ui.t("points", "نقطة") + " · " + crsShort(p.crs), b, null, null);
    }

    private void projectAction(String a, Store.Proj p) {
        if (a.equals("o")) { if (!p.id.equals(store.currentId())) leaveGuard(() -> { if (store.switchTo(p.id)) afterProjectChange(); }); }
        else if (a.equals("r")) {
            EditText n = edit(ui.t("Project name", "اسم المشروع"), false); n.setText(p.name); LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0); box.addView(n);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
            ui.dlg(this).setTitle(ui.t("Rename", "إعادة تسمية")).setView(box).setPositiveButton(ui.t("OK", "حسنًا"), (d, w) -> { store.rename(p.id, n.getText().toString()); updateChips(); }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
        } else if (a.equals("d")) { Runnable dup = () -> { if (store.duplicate(p.id, p.name + (ui.ar ? " (نسخة)" : " (copy)")) != null) Toast.makeText(this, ui.t("Duplicated", "تم النسخ"), Toast.LENGTH_SHORT).show(); }; if (p.id.equals(store.currentId())) leaveGuard(dup); else dup.run(); }
        else if (a.equals("e")) { if (!p.id.equals(store.currentId())) leaveGuard(() -> { if (store.switchTo(p.id)) { afterProjectChange(); exportFlow(); } }); else exportFlow(); }
        else if (a.equals("x")) ui.dlg(this).setTitle(p.name).setView(ui.msg(ui.t("Delete this project and all its points? This cannot be undone.", "حذف هذا المشروع وكل نقاطه؟ لا يمكن التراجع.")))
                .setPositiveButton(ui.t("Delete", "حذف"), (d, w) -> { boolean was = p.id.equals(store.currentId()); if (store.delete(p.id) && was) afterProjectChange(); })
                .setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }

    private void newProjectSheet(String name0, String crs0) {
        final String[] crs = {crs0}; Dialog[] h = new Dialog[1];
        LinearLayout b = ui.vbox();
        EditText n = edit(ui.t("Project name", "اسم المشروع"), false); n.setText(name0);
        b.addView(ui.label(ui.t("Project name", "اسم المشروع"), 12, ui.sub, false)); b.addView(n);
        b.addView(ui.label(ui.t("Coordinate system", "نظام الإحداثيات"), 12, ui.sub, false), ui.lp(-2, -2, 0, 10, 0, 0));
        LinearLayout row = ui.hbox(); row.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12)); row.setBackground(ui.round(ui.chip, 12));
        row.addView(ui.label(Crs.fromKey(crs[0]).label, 14, ui.text, true), new LinearLayout.LayoutParams(0, -2, 1f)); row.addView(icon(ui.ar ? "prev" : "next", 18, ui.sub));
        row.setOnClickListener(v -> { String nm = n.getText().toString(); h[0].dismiss(); crsSheet(ui.t("Coordinate system", "نظام الإحداثيات"), crs[0], c -> newProjectSheet(nm, c.key)); });
        b.addView(row, ui.lp(-1, -2, 0, 4, 0, 0));
        LinearLayout btns = ui.hbox();
        Button c1 = ui.button(ui.t("Create and import file", "إنشاء واستيراد ملف"), false), c2 = ui.button(ui.t("Create", "إنشاء"), true);
        c1.setOnClickListener(v -> { h[0].dismiss(); leaveGuard(() -> { if (store.create(n.getText().toString(), crs[0]) != null) { afterProjectChange(); pickFile(); } }); });
        c2.setOnClickListener(v -> { h[0].dismiss(); leaveGuard(() -> { if (store.create(n.getText().toString(), crs[0]) != null) afterProjectChange(); }); });
        btns.addView(c1, ui.lp(0, -2, 5, 0, 5, 0)); btns.addView(c2, ui.lp(0, -2, 5, 0, 5, 0));
        ((LinearLayout.LayoutParams) c1.getLayoutParams()).weight = 1; ((LinearLayout.LayoutParams) c2.getLayoutParams()).weight = 1;
        b.addView(btns, ui.lp(-1, -2, 0, 16, 0, 0));
        h[0] = sheet(ui.t("New project", "مشروع جديد"), null, b, null, null);
    }


    // ------------------------------------------------------------ points tab
    private View buildPoints() {
        LinearLayout root = ui.vbox();
        LinearLayout.LayoutParams none = new LinearLayout.LayoutParams(-1, -2);
        LinearLayout tr = ui.hbox(); tr.setPadding(ui.dp(14), ui.dp(28), ui.dp(14), ui.dp(8));
        tr.addView(projectChip(false), new LinearLayout.LayoutParams(0, ui.dp(42), 1f));
        tr.addView(fab("search", false, 42, v -> { filterBox.setVisibility(filterBox.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE); }), new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)));
        tr.addView(fab("plus", true, 42, v -> addMenu(v)), ui.lp(ui.dp(42), ui.dp(42), 10, 0, 0, 0));
        root.addView(tr, none);
        // Export lives only in the Tools tab (user decision, Dec 8).
        filterBox = edit(ui.t("Filter by name", "تصفية بالاسم"), false); filterBox.setVisibility(View.GONE);
        filterBox.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { pointFilter = s.toString().trim().toLowerCase(Locale.ROOT); refreshPoints(); }
            public void afterTextChanged(Editable s) { }
        });
        root.addView(filterBox, ui.lp(-1, -2, 16, 0, 16, 4));
        ScrollView sv = new ScrollView(this); pointsList = ui.vbox(); sv.addView(pointsList);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        msBar = ui.vbox(); msBar.setVisibility(View.GONE); root.addView(msBar, none);
        return root;
    }

    private final java.util.HashMap<Integer, CheckBoxView> msChecks = new java.util.HashMap<>();

    /** Multi-select works on point positions, so it only lives while the point list is the very same list it started on. */
    private java.util.List<Store.SPoint> msSnap;
    void enterMultiSelect(int k) { msMode = true; msSel.clear(); msSel.add(k); msSnap = new java.util.ArrayList<>(store.points); refreshPoints(); }
    boolean multiSelectActive() { return msMode; }
    void msSelectForTest(int k) { msSel.add(k); }
    private void dropStaleMultiSelect() {
        if (!msMode) return;
        boolean same = msSnap != null && msSnap.size() == store.points.size() && !store.points.isEmpty();
        for (int i = 0; same && i < msSnap.size(); i++) if (msSnap.get(i) != store.points.get(i)) same = false;
        if (!same) { msMode = false; msSel.clear(); msSnap = null; }
    }

    private void refreshPoints() {
        dropStaleMultiSelect();
        if (pointsList == null) { refreshMsBar(); return; }
        pointsList.removeAllViews(); msChecks.clear();
        if (store.points.isEmpty()) {
            LinearLayout e = ui.cardBox(); e.addView(ui.label(ui.t("No points yet. Tap + to import a file or add a point.", "لا توجد نقاط. اضغط + لاستيراد ملف أو إضافة نقطة."), 14, ui.sub, false));
            pointsList.addView(e); refreshMsBar(); return;
        }
        LinearLayout card = ui.cardBox(); pointsList.addView(card);
        int shown = 0, matches = 0;
        for (int i = 0; i < store.points.size(); i++) {
            final int k = i; final Store.SPoint p = store.points.get(i);
            if (!pointVisible(p)) continue;
            matches++; if (shown >= 500) continue; shown++;
            LinearLayout row = ui.hbox(); row.setPadding(0, ui.dp(10), 0, ui.dp(10)); row.setGravity(Gravity.CENTER_VERTICAL);
            if (msMode) {
                boolean on = msSel.contains(k);
                CheckBoxView ck = new CheckBoxView(this, ui.primary, ui.sub, Color.WHITE, ui.dp(5), ui.dp(2)); ck.setChecked(on); msChecks.put(k, ck);
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)); cl.setMarginEnd(ui.dp(14)); row.addView(ck, cl);
            } else {
                View dot = new View(this); dot.setBackground(ui.round(p.reached ? 0xFF2F9E44 : (i == selected ? 0xFFD9480F : ui.primary), 6));
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ui.dp(12), ui.dp(12)); dl.setMarginEnd(ui.dp(14)); row.addView(dot, dl);
            }
            LinearLayout col = ui.vbox();
            LinearLayout nameRow = ui.hbox(); nameRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
            nameRow.addView(ui.label(p.name, 15, ui.text, true));
            if (p.code != null && !p.code.isEmpty()) { TextView chip = ui.label(p.code, 11, ui.onPrimary, true); chip.setBackground(ui.round(ui.primary, 8)); chip.setPadding(ui.dp(7), ui.dp(1), ui.dp(7), ui.dp(1)); LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2); clp.setMarginStart(ui.dp(6)); nameRow.addView(chip, clp); }
            double[] d = distTo(p);   // approved pointslist25 (Dec 10): distance on the name row, aligned right; E/N/Z one shrink-fit line
            if (d != null && !msMode) { View sp = new View(this); nameRow.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f)); nameRow.addView(ui.label(fmtDist(d[0]), 13, ui.primaryInk, true), new LinearLayout.LayoutParams(-2, -2)); }
            col.addView(nameRow); col.addView(ui.fitLine(fmtCoord(p), 12, ui.sub));
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            if (msMode) {
                row.setOnClickListener(v -> { boolean now = !msSel.contains(k); if (now) msSel.add(k); else msSel.remove(k); CheckBoxView cv = msChecks.get(k); if (cv != null) cv.setChecked(now); refreshMsBar(); });
            } else {
                Icon pen = new Icon(this, "edit", ui.sub);
                LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20)); pl.setMarginStart(ui.dp(10));
                row.addView(pen, pl);
                pen.setOnClickListener(v -> pointSheet(k));
                row.setOnClickListener(v -> { select(k); showTab(0); focusSelected(); });
                row.setOnLongClickListener(v -> {
                    ui.dlg(this).setTitle(p.name)
                            .setItems(new String[]{ui.t("Edit", "تعديل"), ui.t("Guide me here", "وجّهني إليها"), p.reached ? ui.t("Mark as not reached", "إلغاء علامة الوصول") : ui.t("Mark as reached", "علّمها كمنجزة"), ui.t("Select points", "تحديد النقاط"), ui.t("Delete", "حذف")}, (dd, w) -> {
                                if (w == 0) pointSheet(k);
                                else if (w == 1) { select(k); setGuiding(true); }
                                else if (w == 2) { p.reached = !p.reached; store.saveView(); refreshAll(); }
                                else if (w == 3) enterMultiSelect(k);
                                else ui.confirmDelete(ui.t("Delete point", "حذف النقطة"), ui.t("Delete ", "حذف ") + ui.iso(p.name) + ui.t("? You can undo until the project is closed.", "؟ يمكن التراجع حتى إغلاق المشروع."), () -> { store.pushUndo(); store.points.remove(k); if (selected == k) selected = -1; else if (selected > k) selected--; store.edited(); afterEdit(); });
                            }).show();
                    return true;
                });
            }
            if (shown > 1) card.addView(ui.divider());
            card.addView(row);
        }
        if (matches > shown) card.addView(ui.label(ui.t("Showing first 500. All points are on the map.", "عرض أول 500 نقطة. كل النقاط على الخريطة."), 12, ui.sub, false));
        if (matches == 0) card.addView(ui.label(ui.t("No match", "لا توجد نتائج"), 14, ui.sub, false));
        refreshMsBar();
    }

    private boolean pointVisible(Store.SPoint p) {
        return pointFilter.isEmpty() || p.name.toLowerCase(Locale.ROOT).contains(pointFilter) || (p.code != null && p.code.toLowerCase(Locale.ROOT).contains(pointFilter));
    }

    /** Selects every visible point; when all visible points are already selected, clears them instead. */
    private void msToggleAll() {
        boolean all = false;
        for (int i = 0; i < store.points.size(); i++) if (pointVisible(store.points.get(i))) { if (!msSel.contains(i)) { all = false; break; } all = true; }
        for (int i = 0; i < store.points.size(); i++) if (pointVisible(store.points.get(i))) { if (all) msSel.remove(i); else msSel.add(i); }
        for (java.util.Map.Entry<Integer, CheckBoxView> e : msChecks.entrySet()) e.getValue().setChecked(msSel.contains(e.getKey()));
        refreshMsBar();
    }

    /** Shared shaped destructive button: filled red, white text (point sheet, multi-select bar). */
    private Button dangerButton(String label) {
        Button b = ui.button(label, true); b.setBackground(ui.round(0xFFE03131, 12)); b.setTextColor(Color.WHITE);
        return b;
    }

    private TextView dangerChip(String label, View.OnClickListener cb) {
        TextView t = ui.label(label, 13, Color.WHITE, true);
        t.setBackground(ui.round(0xFFE03131, 16));
        t.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMarginEnd(ui.dp(6)); lp.topMargin = ui.dp(4); lp.bottomMargin = ui.dp(8); t.setLayoutParams(lp);
        t.setOnClickListener(cb);
        return t;
    }

    /** Bottom action bar shown while multi-select mode is on. */
    private void refreshMsBar() {
        if (msBar == null) return;
        msBar.removeAllViews();
        if (!msMode) { msBar.setVisibility(View.GONE); return; }
        msBar.setVisibility(View.VISIBLE);
        msBar.setBackground(ui.round(ui.card, 16)); msBar.setElevation(ui.dp(3));
        LinearLayout bar = ui.vbox(); bar.setPadding(ui.dp(14), ui.dp(4), ui.dp(14), ui.dp(2));
        LinearLayout top = ui.hbox(); top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(ui.label(msSel.size() + ui.t(" selected", " محددة"), 13, ui.text, true), new LinearLayout.LayoutParams(0, -2, 1f));
        boolean all = false; for (int i = 0; i < store.points.size(); i++) if (pointVisible(store.points.get(i))) { if (!msSel.contains(i)) { all = false; break; } all = true; }
        top.addView(chipView(all ? ui.t("Deselect all", "إلغاء الكل") : ui.t("Select all", "تحديد الكل"), all, v -> msToggleAll()));
        bar.addView(top);
        LinearLayout actions = ui.hbox(); actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.addView(dangerChip(ui.t("Delete", "حذف"), v -> msDelete()));
        actions.addView(chipView(ui.t("Edit code", "تعديل الكود"), true, v -> msCode()));
        actions.addView(chipView(ui.t("Rename", "إعادة تسمية"), true, v -> msRename()));
        actions.addView(chipView(ui.t("Export", "تصدير"), true, v -> msExport()));
        bar.addView(actions);
        msBar.addView(bar, ui.lp(-1, -2, 10, 4, 10, 8));
    }

    private java.util.List<Store.SPoint> msPoints() {
        java.util.List<Store.SPoint> sel = new java.util.ArrayList<>();
        for (int k : msSel) if (k >= 0 && k < store.points.size()) sel.add(store.points.get(k));
        return sel;
    }

    private void msDelete() {
        final java.util.List<Store.SPoint> sel = msPoints();
        if (sel.isEmpty()) return;
        ui.dlg(this).setTitle(ui.t("Delete points", "حذف نقاط"))
            .setMessage(ui.t("Delete ", "حذف ") + sel.size() + ui.t(" points? You can undo until the project is closed.", " نقطة؟ يمكن التراجع حتى إغلاق المشروع."))
            .setPositiveButton(ui.t("Delete", "حذف"), (dd, w) -> {
                store.pushUndo();
                Store.SPoint cur = (selected >= 0 && selected < store.points.size()) ? store.points.get(selected) : null;
                store.points.removeAll(sel);
                selected = cur != null ? store.points.indexOf(cur) : -1;
                msSel.clear(); msMode = false; store.edited(); afterEdit();
            }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }

    private void msCode() {
        final java.util.List<Store.SPoint> sel = msPoints();
        if (sel.isEmpty()) return;
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        box.addView(ui.label(ui.t("Applies to ", "سيُطبق على ") + sel.size() + ui.t(" points", " نقطة"), 12, ui.sub, false));
        final EditText code = edit(ui.t("New code (empty clears it)", "الكود الجديد (اتركه فارغًا لمسح الكود)"), false); box.addView(code);
        ui.dlg(this).setTitle(ui.t("Edit code", "تعديل الكود")).setView(box)
            .setPositiveButton(ui.t("Apply", "تطبيق"), (dd, w) -> {
                store.pushUndo();
                String c = code.getText().toString().trim().replaceAll("[\\r\\n,]", " ");
                for (Store.SPoint p : sel) p.code = c;
                store.edited(); afterEdit();
            }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }

    // ---- rename: prefix + start number, in list order (or tap order)
    java.util.List<Store.SPoint> msOrdered(boolean byTap) {
        if (byTap) return msPoints();
        java.util.List<Store.SPoint> out = new java.util.ArrayList<>(); java.util.TreeSet<Integer> idx = new java.util.TreeSet<>(msSel);
        for (int k : idx) if (k >= 0 && k < store.points.size()) out.add(store.points.get(k));
        return out;
    }
    /** New names: prefix + start, start+1, ... A start with leading zeros keeps its width (001, 002). Null when the start is not a whole number. */
    static java.util.List<String> renameNames(int count, String prefix, String startTxt) {
        String st = startTxt == null ? "" : startTxt.trim();
        if (!st.matches("[0-9]{1,9}")) return null;
        long start = Long.parseLong(st); int width = st.startsWith("0") ? st.length() : 0;
        String pre = prefix == null ? "" : prefix.trim().replaceAll("[\\r\\n,]", " ");
        java.util.List<String> out = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) { String n = String.valueOf(start + i); while (n.length() < width) n = "0" + n; out.add(pre + n); }
        return out;
    }
    /** How many new names equal the name of a point that is not being renamed. */
    int renameConflicts(java.util.List<Store.SPoint> sel, java.util.List<String> names) {
        java.util.Set<String> taken = new java.util.HashSet<>(); java.util.Set<Store.SPoint> in = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()); in.addAll(sel);
        for (Store.SPoint p : store.points) if (!in.contains(p) && p.name != null) taken.add(p.name.toLowerCase(Locale.ROOT));
        int c = 0; for (String n : names) if (taken.contains(n.toLowerCase(Locale.ROOT))) c++;
        return c;
    }
    String renameFirstConflict(java.util.List<Store.SPoint> sel, java.util.List<String> names) {
        java.util.Set<String> taken = new java.util.HashSet<>(); java.util.Set<Store.SPoint> in = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()); in.addAll(sel);
        for (Store.SPoint p : store.points) if (!in.contains(p) && p.name != null) taken.add(p.name.toLowerCase(Locale.ROOT));
        for (String n : names) if (taken.contains(n.toLowerCase(Locale.ROOT))) return n; return null;
    }
    void applyRename(java.util.List<Store.SPoint> ordered, java.util.List<String> names) {
        store.pushUndo();
        for (int i = 0; i < ordered.size(); i++) ordered.get(i).name = names.get(i);
        store.edited(); afterEdit();
    }
    private boolean renameByTap = false;
    void msRename() {
        if (msPoints().isEmpty()) { Toast.makeText(this, ui.t("No points selected", "لا توجد نقاط محددة"), Toast.LENGTH_SHORT).show(); return; }
        final int total = msPoints().size();
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        box.addView(ui.label(ui.t("Applies to ", "ستُطبق على ") + total + ui.t(" points", " نقطة"), 12, ui.sub, false));
        final EditText pre = edit(ui.t("Name", "اسم النقاط"), false), st = edit(ui.t("Start number", "رقم البداية"), false);
        pre.setText("P"); st.setText("1"); st.setInputType(InputType.TYPE_CLASS_NUMBER);
        box.addView(ui.label(ui.t("Name", "اسم النقاط"), 12, ui.sub, false), ui.lp(-1, -2, 0, 6, 0, 0)); box.addView(pre);
        box.addView(ui.label(ui.t("Start number", "رقم البداية"), 12, ui.sub, false), ui.lp(-1, -2, 0, 6, 0, 0)); box.addView(st);
        box.addView(ui.label(ui.t("Order", "الترتيب"), 12, ui.sub, false), ui.lp(-1, -2, 0, 6, 0, 0));
        final LinearLayout chips = ui.hbox(); box.addView(chips);
        final TextView prev = ui.label("", 15, ui.primaryInk, true); prev.setTextDirection(View.TEXT_DIRECTION_LTR); box.addView(prev, ui.lp(-2, -2, 0, 8, 0, 0));
        final TextView note = ui.label("", 12, 0xFFE03131, false); box.addView(note);
        final AlertDialog[] dl = new AlertDialog[1]; final Runnable[] upd = new Runnable[1];
        upd[0] = () -> {
            chips.removeAllViews();
            chips.addView(chipView(ui.t("List order", "حسب القائمة"), !renameByTap, v -> { renameByTap = false; upd[0].run(); }));
            chips.addView(chipView(ui.t("Tap order", "حسب اللمس"), renameByTap, v -> { renameByTap = true; upd[0].run(); }));
            java.util.List<Store.SPoint> ord = msOrdered(renameByTap); java.util.List<String> nn = renameNames(ord.size(), pre.getText().toString(), st.getText().toString());
            boolean ok = nn != null && !ord.isEmpty(); String msg = "";
            if (nn == null) { prev.setText(""); msg = ui.t("Type the start number (digits only)", "اكتب رقم البداية (أرقام فقط)"); }
            else {
                prev.setText(nn.size() <= 3 ? android.text.TextUtils.join(", ", nn) : nn.get(0) + ", " + nn.get(1) + " ... " + nn.get(nn.size() - 1));
                int c = renameConflicts(ord, nn);
                if (c > 0) { ok = false; msg = ui.t("Conflicts with a point that is not selected: ", "يوجد تعارض مع نقطة غير محددة: ") + ui.iso(renameFirstConflict(ord, nn)) + (c > 1 ? " +" + (c - 1) : "") + ui.t(". Change the name or the start number.", ". غيّر الاسم أو رقم البداية."); }
            }
            note.setText(msg); if (dl[0] != null) dl[0].getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(ok);
        };
        android.text.TextWatcher tw = new android.text.TextWatcher() { public void beforeTextChanged(CharSequence x, int y, int z, int w) { } public void onTextChanged(CharSequence x, int y, int z, int w) { upd[0].run(); } public void afterTextChanged(android.text.Editable x) { } };
        pre.addTextChangedListener(tw); st.addTextChangedListener(tw);
        dl[0] = ui.dlg(this).setTitle(ui.t("Rename points", "إعادة تسمية النقاط")).setView(box)
            .setPositiveButton(ui.t("Apply", "تطبيق"), (dd, w) -> {
                java.util.List<Store.SPoint> ord = msOrdered(renameByTap); java.util.List<String> nn = renameNames(ord.size(), pre.getText().toString(), st.getText().toString());
                if (nn == null || ord.isEmpty() || renameConflicts(ord, nn) > 0) return;
                applyRename(ord, nn);
            }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).create();
        dl[0].show(); upd[0].run();
    }

    private void msExport() {
        java.util.List<Store.SPoint> sel = msPoints();
        if (sel.isEmpty()) { Toast.makeText(this, ui.t("No points selected", "لا توجد نقاط محددة"), Toast.LENGTH_SHORT).show(); return; }
        exportFlow(sel);
    }

    private EditText labeledEdit(LinearLayout body, String label, String val, boolean num) {
        body.addView(ui.label(label, 12, ui.sub, false), ui.lp(-1, -2, 0, 8, 0, 0));
        EditText t = edit(label, num); t.setText(val);
        body.addView(t); return t;
    }

    /** Point sheet: everything about one point in one place (approved 1.0.9 design, entry via the row pencil). */
    void pointSheet(final int k) {
        if (k < 0 || k >= store.points.size()) return;
        final Store.SPoint p = store.points.get(k);
        final Crs crs = Crs.fromKey(p.crs);
        final Dialog[] h = new Dialog[1];
        LinearLayout body = ui.vbox();
        body.addView(ui.label(ui.t("System: ", "النظام: ") + crs.label, 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 4));
        final EditText name = labeledEdit(body, ui.t("Name", "الاسم"), p.name, false);
        final EditText code = labeledEdit(body, ui.t("Code (optional)", "الكود (اختياري)"), p.code != null ? p.code : "", false);
        final String eText = String.format(Locale.US, crs.geographic ? "%.7f" : "%.3f", p.e);
        final String nText = String.format(Locale.US, crs.geographic ? "%.7f" : "%.3f", p.n);
        final String zText = p.hasZ ? String.format(Locale.US, "%.3f", p.z) : "";
        final EditText ef = labeledEdit(body, crs.geographic ? "Longitude" : "Easting (E)", eText, true);
        final EditText nf = labeledEdit(body, crs.geographic ? "Latitude" : "Northing (N)", nText, true);
        final EditText zf = labeledEdit(body, ui.t("Elevation (optional)", "المنسوب (اختياري)"), zText, true);
        LinearLayout chips = ui.hbox(); chips.setPadding(0, ui.dp(6), 0, 0);
        chips.addView(chipView(ui.t("On the map", "على الخريطة"), false, v -> { h[0].dismiss(); select(k); showTab(0); focusSelected(); }));
        chips.addView(chipView(ui.t("Guide me", "وجّهني"), false, v -> { h[0].dismiss(); select(k); setGuiding(true); }));
        chips.addView(chipView(p.reached ? ui.t("Mark as not reached", "إلغاء علامة الوصول") : ui.t("Mark as reached", "علّمها كمنجزة"), false, v -> { p.reached = !p.reached; store.saveView(); h[0].dismiss(); refreshAll(); }));
        body.addView(chips);
        Button save = ui.button(ui.t("Save", "حفظ"), true);
        save.setOnClickListener(v -> {
            try {
                String es = ef.getText().toString().trim(), ns = nf.getText().toString().trim(), zs = zf.getText().toString().trim();
                double ne = es.equals(eText) ? p.e : SurveyInput.finite(es);
                double nn = ns.equals(nText) ? p.n : SurveyInput.finite(ns);
                double nz = zs.equals(zText) ? p.z : zs.isEmpty() ? 0 : SurveyInput.finite(zs);
                Store.SPoint tmp = new Store.SPoint(); tmp.e = ne; tmp.n = nn; tmp.crs = p.crs;
                double[] ll = tmp.latLon();
                if (!Double.isFinite(ll[0]) || !Double.isFinite(ll[1]) || Math.abs(ll[0]) > 90 || Math.abs(ll[1]) > 180) throw new NumberFormatException();
                store.pushUndo();
                String nm = name.getText().toString().trim(); if (!nm.isEmpty()) p.name = nm;
                p.code = code.getText().toString().trim().replaceAll("[\\r\\n,]", " ");
                p.e = ne; p.n = nn; p.z = nz;
                if (!zs.equals(zText)) { p.hasZ = !zs.isEmpty(); p.zs = p.hasZ ? "manual" : ""; p.zg = ""; }
                store.edited(); h[0].dismiss(); afterEdit();
            } catch (NumberFormatException ex) { Toast.makeText(this, ui.t("Invalid coordinates", "إحداثيات غير صحيحة"), Toast.LENGTH_LONG).show(); }
        });
        body.addView(save, ui.lp(-1, ui.dp(50), 0, 10, 0, 0));
        Button del = dangerButton(ui.t("Delete", "حذف"));
        del.setOnClickListener(v -> { h[0].dismiss(); ui.confirmDelete(ui.t("Delete point", "حذف النقطة"), ui.t("Delete ", "حذف ") + ui.iso(p.name) + ui.t("? You can undo until the project is closed.", "؟ يمكن التراجع حتى إغلاق المشروع."), () -> { store.pushUndo(); store.points.remove(k); if (selected == k) selected = -1; else if (selected > k) selected--; store.edited(); afterEdit(); }); });
        body.addView(del, ui.lp(-1, ui.dp(50), 0, 6, 0, 0));
        h[0] = sheet(p.name, null, body, null, null);
    }

    private void focusSelected() {
        if (selected >= 0 && selected < mapOverlay.pts.size()) { map.getController().animateTo(mapOverlay.pts.get(selected)); if (map.getZoomLevelDouble() < 17) map.getController().setZoom(18.0); }
    }

    private void addManual() {
        Crs crs = Crs.fromKey(store.crsKey());
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        EditText name = edit(ui.t("Name", "الاسم"), false), code = edit(ui.t("Code (optional)", "الكود (اختياري)"), false), e = edit(crs.geographic ? "Longitude" : "Easting (E)", true), n = edit(crs.geographic ? "Latitude" : "Northing (N)", true), z = edit(ui.t("Elevation (optional)", "المنسوب (اختياري)"), true);
        box.addView(ui.label(ui.t("System: ", "النظام: ") + crs.label, 12, ui.sub, false));
        box.addView(name); box.addView(code); box.addView(e); box.addView(n); box.addView(z);
        ui.dlg(this).setTitle(ui.t("Add point", "نقطة جديدة")).setView(box)
                .setPositiveButton(ui.t("Add", "إضافة"), (d, w) -> {
                    try {
                        Store.SPoint p = new Store.SPoint();
                        p.name = name.getText().toString().trim().isEmpty() ? String.valueOf(store.points.size() + 1) : name.getText().toString().trim();
                        p.e = SurveyInput.finite(e.getText().toString()); p.n = SurveyInput.finite(n.getText().toString());
                        p.z = z.getText().toString().trim().isEmpty() ? 0 : SurveyInput.finite(z.getText().toString());
                        p.hasZ = !z.getText().toString().trim().isEmpty(); p.zs = p.hasZ ? "manual" : "";   /* hasZ was never set here: manual elevations used to vanish */
                        p.code = code.getText().toString().trim().replaceAll("[\\r\\n,]", " ");
                        p.crs = crs.key;
                        double[] ll = p.latLon();
                        if (!Double.isFinite(ll[0]) || !Double.isFinite(ll[1]) || Math.abs(ll[0]) > 90 || Math.abs(ll[1]) > 180) throw new NumberFormatException();
                        store.pushUndo(); store.points.add(p); store.edited(); fitted = false; afterEdit();
                    } catch (NumberFormatException ex) { Toast.makeText(this, ui.t("Invalid coordinates", "إحداثيات غير صحيحة"), Toast.LENGTH_LONG).show(); }
                }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }

    EditText edit(String hint, boolean num) {
        EditText t = new EditText(this); t.setHint(hint); t.setSingleLine(true); t.setTextColor(ui.text); t.setHintTextColor(ui.sub); t.setHighlightColor((ui.primary & 0x00FFFFFF) | 0x55000000);
        if (num) t.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        return t;
    }

    // ------------------------------------------------------------ export sheets
    /** Everything an export needs, chosen in one sheet. */
    private static final class ExportCfg {
        String format = "csv";   // csv txt gsi sdr dxf dwg
        int ver = 0;             // 0 = AutoCAD 2000, 1 = 2010, 2 = 2018
        String order = "PENZ";
        boolean gsi16 = true;
        java.util.List<Store.SPoint> only;   // non-null: export just these points (multi-select)
        boolean withPoints = true, withLines = true;
        int pdmode = 34;         // AutoCAD point style: 0 dot, 35 X in circle, 34 plus in circle, 32 circle with dot
        double pdsize = 2.0;     // metres
        Crs crs;
        String name;
    }

    private String exportBaseName() { return safeName(store.projectName()) + "-" + store.crsKey().replace(':', '-').replace('.', '_'); }
    private String exportFileName(ExportCfg c) { return c.name + "." + c.format; }

    private void nameDialog(final ExportCfg c, final Runnable after) {
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        final EditText v = edit(ui.t("File name", "اسم الملف"), false); v.setText(c.name); box.addView(v);
        ui.dlg(this).setTitle(ui.t("File name", "اسم الملف")).setView(box).setPositiveButton(ui.t("OK", "حسنًا"), (d, w) -> {
            String nm = v.getText().toString().trim(); if (!nm.isEmpty()) c.name = safeName(nm); after.run();
        }).setNegativeButton(ui.t("Cancel", "إلغاء"), (d, w) -> after.run()).show();
    }

    /** Multi-select chip for the Map labels card: toggles a pref and redraws the map. */
    private View labelChip(String label, String key, boolean def) {
        boolean on = store.prefs.getBoolean(key, def);
        TextView t = ui.label(label, 14, on ? ui.onPrimary : ui.sub, true);
        t.setBackground(ui.round(on ? ui.primary : ui.bg, 19)); t.setPadding(ui.dp(16), ui.dp(9), ui.dp(16), ui.dp(9));
        t.setOnClickListener(v -> { store.prefs.edit().putBoolean(key, !store.prefs.getBoolean(key, def)).apply(); applySettingsChange(); });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMarginEnd(ui.dp(8)); t.setLayoutParams(lp);
        return t;
    }

    private View switchRow(String label, String sub, boolean on, Runnable flip) {
        LinearLayout r = ui.hbox(); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(ui.dp(14), ui.dp(6), ui.dp(14), ui.dp(6)); r.setBackground(ui.round(ui.chip, 14));
        LinearLayout t = ui.vbox(); t.addView(ui.label(label, 14, ui.text, false));
        if (sub != null) t.addView(ui.label(sub, 11, ui.sub, false));
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        android.widget.Switch sw = new android.widget.Switch(this); sw.setChecked(on); ui.tint(sw);
        sw.setOnCheckedChangeListener((b, x) -> flip.run());
        r.addView(sw);
        r.setLayoutParams(ui.lp(-1, -2, 0, 0, 0, 8)); return r;
    }

    private void exportFlow() { exportFlow(null); }
    private void exportFlow(final java.util.List<Store.SPoint> only) {
        if (only == null && store.points.isEmpty()) { Toast.makeText(this, ui.t("No points", "لا توجد نقاط"), Toast.LENGTH_SHORT).show(); return; }
        final ExportCfg c = new ExportCfg(); c.crs = Crs.fromKey(store.crsKey()); c.name = exportBaseName(); c.only = only;
        final LinearLayout body = ui.vbox(); final Dialog[] h = new Dialog[1]; final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            body.removeAllViews();
            int n = c.only != null ? c.only.size() : store.points.size();
            body.addView(ui.label(c.only != null ? (ui.t("Exporting only ", "سيتم تصدير ") + n + ui.t(" selected points", " نقطة محددة فقط")) : (n + (n == 1 ? ui.t(" point", " نقطة") : ui.t(" points", " نقاط"))), 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 6));
            body.addView(valueRow(ui.t("File name", "اسم الملف"), exportFileName(c), v -> nameDialog(c, draw[0])));
            body.addView(ui.label(ui.t("Format", "الصيغة"), 12, ui.sub, false), ui.lp(-1, -2, 0, 2, 0, 0));
            LinearLayout f = ui.hbox();
            final String[] fm = {"CSV", "TXT", "GSI", "SDR"}; final String[] fv = {"csv", "txt", "gsi", "sdr"};
            for (int i = 0; i < fm.length; i++) { final int k = i; f.addView(chipView(fm[i], c.format.equals(fv[k]), v -> { c.format = fv[k]; draw[0].run(); })); }
            body.addView(f);
            if (c.format.equals("csv") || c.format.equals("txt"))
                body.addView(valueRow(ui.t("Column order", "ترتيب الأعمدة"), c.order, v -> optionSheet(ui.t("Column order", "ترتيب الأعمدة"), Exporter.ORDERS, Exporter.ORDERS, c.order, x -> { c.order = x; draw[0].run(); })));
            if (c.format.equals("gsi"))
                body.addView(valueRow(ui.t("GSI size", "حجم GSI"), c.gsi16 ? "GSI16" : "GSI8", v -> optionSheet(ui.t("GSI size", "حجم GSI"), new String[]{"16", "8"}, new String[]{"GSI16 (large coordinates)", "GSI8"}, c.gsi16 ? "16" : "8", x -> { c.gsi16 = x.equals("16"); draw[0].run(); })));
            body.addView(valueRow(ui.t("Coordinate system", "نظام الإحداثيات"), c.crs.label, v -> crsSheet(ui.t("Save coordinates in system", "حفظ الإحداثيات بنظام"), c.crs.key, cc -> { c.crs = cc; draw[0].run(); })));
            body.addView(valueRow(ui.t("Save location", "مكان الحفظ"), ui.t("You choose it when saving", "تختاره عند الحفظ"), null));
            Button go = ui.button(ui.t("Export", "تصدير"), true);
            go.setOnClickListener(v -> { h[0].dismiss(); doExport(c); });
            body.addView(go, ui.lp(-1, ui.dp(50), 0, 8, 0, 0));
            body.addView(textButton(ui.t("Cancel", "إلغاء"), v -> h[0].dismiss()), new LinearLayout.LayoutParams(-1, -2));
        };
        draw[0].run();
        h[0] = sheet(ui.t("Export points", "تصدير النقاط"), null, body, null, null);
    }


    private void cadExportChoice() {
        if(cad!=null) cad.cancelPendingEdit();
        if (store.points.isEmpty() && store.lines.isEmpty() && store.texts.isEmpty()) { Toast.makeText(this, ui.t("Nothing to export", "لا يوجد ما يُصدَّر"), Toast.LENGTH_SHORT).show(); return; }
        final ExportCfg c = new ExportCfg(); c.format = "dxf"; c.crs = Crs.fromKey(store.crsKey()); c.name = exportBaseName(); c.withPoints = !store.points.isEmpty(); c.withLines = !store.lines.isEmpty() || !store.texts.isEmpty();
        final LinearLayout body = ui.vbox(); final Dialog[] h = new Dialog[1]; final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            body.removeAllViews();
            body.addView(ui.label(store.points.size() + ui.t(" points · ", " نقاط · ") + store.lines.size() + ui.t(" lines · ", " خطوط · ") + store.texts.size() + (store.texts.size() == 1 ? ui.t(" text", " نص") : ui.t(" texts", " نصوص")), 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 6));
            body.addView(valueRow(ui.t("File name", "اسم الملف"), exportFileName(c), v -> nameDialog(c, draw[0])));
            body.addView(ui.label(ui.t("Format", "الصيغة"), 12, ui.sub, false), ui.lp(-1, -2, 0, 2, 0, 0));
            LinearLayout f = ui.hbox();
            final String[] fm = {"DXF", "DWG", "SurPad PD"};
            for (int i = 0; i < fm.length; i++) { final String v2 = i == 2 ? "pd" : fm[i].toLowerCase(); f.addView(chipView(fm[i], c.format.equals(v2), v -> { c.format = v2; if (c.ver < 0) c.ver = 0; draw[0].run(); })); }
            body.addView(f);
            if (!c.format.equals("pd")) body.addView(ui.label(ui.t("CAD version", "إصدار أوتوكاد"), 12, ui.sub, false));
            LinearLayout vs = ui.hbox();
            if (c.format.equals("pd")) {
                // nothing to choose: the file is a SurPad project, its geometry in the coordinate system below
            } else if (c.format.equals("dxf")) {
                final String[] vn = {"2004", "R12"}; final int[] vv = {0, -1};
                for (int i = 0; i < 2; i++) { final int k = i; vs.addView(chipView(vn[i], c.ver == vv[k], v -> { c.ver = vv[k]; draw[0].run(); })); }
            } else {
                final String[] vn = {"2018", "2010", "2000"}; final int[] vv = {2, 1, 0};
                for (int i = 0; i < 3; i++) { final int k = i; vs.addView(chipView(vn[i], c.ver == vv[k], v -> { c.ver = vv[k]; draw[0].run(); })); }
            }
            body.addView(vs);
            if (c.format.equals("pd")) body.addView(ui.label(ui.t("SurPad project (.PD). Circles, arcs and hatches have no SurPad equivalent and are left out. The file stores no coordinate system: the one below is used for the conversion.", "مشروع SurPad (.PD). الدوائر والأقواس والهاتش ليس لها مقابل في SurPad فتُترك. الملف لا يخزن نظام إحداثيات: المستخدم أدناه هو الذي يُحوَّل به."), 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 8));
            if (!c.format.equals("pd")) body.addView(ui.label(c.format.equals("dwg")
                    ? ui.t("2000 opens in DWG FastView. 2010 and 2018 are experimental, not tested in AutoCAD.", "2000 يُفتح في DWG FastView. إصدارا 2010 و2018 تجريبيان ولم يُختبرا في أوتوكاد.")
                    : (c.ver == -1
                        ? ui.t("R12 (AC1009): the widest compatibility, colors as nearest ACI only.", "R12 (AC1009): أوسع توافق، الألوان بأقرب رقم ACI فقط.")
                        : ui.t("2004 (AC1018): exact 24-bit colors. For AutoCAD 2004 or newer.", "2004 (AC1018): ألوان 24-بت دقيقة. لأوتوكاد 2004 أو أحدث.")), 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 8));
            body.addView(valueRow(ui.t("Coordinate system", "نظام الإحداثيات"), c.crs.label, v -> crsSheet(ui.t("Save coordinates in system", "حفظ الإحداثيات بنظام"), c.crs.key, h[0], cc -> { c.crs = cc; draw[0].run(); })));
            if (!store.points.isEmpty()) body.addView(switchRow(ui.t("Export points", "تصدير النقاط"), ui.t("Points and their name labels", "النقاط مع أسمائها"), c.withPoints, () -> { c.withPoints = !c.withPoints; draw[0].run(); }));
            if (c.withPoints) {
                body.addView(ui.label(ui.t("Point shape", "شكل النقطة"), 12, ui.sub, false));
                LinearLayout shapes = ui.hbox();
                final String[] sic = {"pd_dot", "pd_xc", "pd_pc", "pd_cdot"}; final int[] spm = {0, 35, 34, 32};
                for (int i = 0; i < sic.length; i++) {
                    final int k = i; boolean on = c.pdmode == spm[k];
                    FrameLayout fr = new FrameLayout(this); fr.setBackground(ui.round(on ? ui.primary : ui.chip, 12));
                    fr.addView(icon(sic[k], 22, on ? ui.onPrimary : ui.text), new FrameLayout.LayoutParams(ui.dp(22), ui.dp(22), Gravity.CENTER));
                    fr.setOnClickListener(v -> { c.pdmode = spm[k]; draw[0].run(); });
                    shapes.addView(fr, ui.lp(ui.dp(46), ui.dp(38), 0, 0, 8, 8));
                }
                body.addView(shapes);
                body.addView(valueRow(ui.t("Point size", "حجم النقطة"), (c.pdsize == (int) c.pdsize ? String.valueOf((int) c.pdsize) : String.valueOf(c.pdsize)) + ui.t(" m", " م"),
                        v -> optionSheet(ui.t("Point size", "حجم النقطة"), new String[]{"0.5", "1", "2", "3", "5"}, new String[]{"0.5 m", "1 m", "2 m", "3 m", "5 m"}, String.valueOf(c.pdsize == (int) c.pdsize ? (int) c.pdsize : c.pdsize), h[0], x -> { c.pdsize = Double.parseDouble(x); draw[0].run(); })));
            }
            if (!store.lines.isEmpty() || !store.texts.isEmpty()) body.addView(switchRow(ui.t("Export lines and shapes", "تصدير الخطوط والأشكال"), ui.t("Lines, polylines, polygons, drawing texts", "خطوط، بوليلاين، مضلعات، نصوص الرسم"), c.withLines, () -> { c.withLines = !c.withLines; draw[0].run(); }));
            body.addView(valueRow(ui.t("Save location", "مكان الحفظ"), ui.t("You choose it when saving", "تختاره عند الحفظ"), null));
            if (pdSourceForCurrent() != null) {
                // the project came from a SurPad file: write the edits back into a copy of that same file
                body.addView(ui.divider(), ui.lp(-1, -2, 0, 6, 0, 6));
                body.addView(valueRow(ui.t("Update the SurPad file", "تحديث ملف SurPad"),
                        ui.t("Only the points and shapes you changed are written, into a copy of ", "تُكتب فقط النقاط والأشكال التي عدّلتها، في نسخة من ") + "\u2066" + pdNameForCurrent() + "\u2069",
                        null, v -> { h[0].dismiss(); updateSurPadFile(); }));
            }
            Button go = ui.button(ui.t("Export", "تصدير"), true);
            go.setEnabled(c.withPoints || c.withLines);
            go.setOnClickListener(v -> { h[0].dismiss(); doExport(c); });
            body.addView(go, ui.lp(-1, ui.dp(50), 0, 8, 0, 0));
            body.addView(textButton(ui.t("Cancel", "إلغاء"), v -> h[0].dismiss()), new LinearLayout.LayoutParams(-1, -2));
        };
        draw[0].run();
        h[0] = sheet(ui.t("Export CAD drawing", "تصدير رسم كاد"), null, body, null, null);
    }

    /** The project as the app's own import result, for writers that take one (SurPad PD). */
    private Importer.Result projectAsCad(Crs crs, boolean withPoints, boolean withLines) {
        Importer.Result r = new Importer.Result();
        if (withPoints) for (Store.SPoint p : store.points) {
            Importer.Pt q = new Importer.Pt(p.name, p.e, p.n, p.z);
            q.hz = p.hasZ; q.layer = p.layer == null ? "" : p.layer; q.code = p.code == null ? "" : p.code;
            r.points.add(q);
        }
        if (withLines) for (Store.SLine l : store.lines) {
            if (!l.isPlain() || l.pts.size() < 2) continue;   // a PD project holds polylines only
            Importer.Line line = new Importer.Line();
            line.layer = l.layer == null ? "" : l.layer; line.closed = l.closed;
            for (double[] p : l.pts) line.pts.add(new double[]{p[0], p[1], p.length > 2 ? p[2] : 0});
            r.lines.add(line);
        }
        return r;
    }

    private void doExport(final ExportCfg c) {
        if (exportBusy()) return;
        pendingBytes = null; pendingExport = null;
        final String fname = exportFileName(c);
        final java.util.List<Store.SPoint> pts = c.only != null ? c.only : store.points;
        switch (c.format) {
            case "csv": pendingExport = Exporter.csv(pts, c.crs, c.order); pendingMime = "text/csv"; break;
            case "txt": pendingExport = Exporter.txt(pts, c.crs, c.order); pendingMime = "text/plain"; break;
            case "gsi": pendingExport = Exporter.gsi(pts, c.crs, c.gsi16); pendingMime = "text/plain"; break;
            case "sdr": pendingExport = Exporter.sdr(pts, c.crs); pendingMime = "text/plain"; break;
            default: break;
        }
        if (pendingExport != null) { pendingName = fname; newFileDialog(); return; }
        if (c.format.equals("pd")) {   // a SurPad project file, written by the PD library on this project's CRS
            try {
                File tmp = new File(getCacheDir(), "surpad-export-" + System.currentTimeMillis() + ".pd");
                EsurveyPd.fromCad(tmp, projectAsCad(c.crs, c.withPoints, c.withLines), c.crs.key);
                byte[] data = java.nio.file.Files.readAllBytes(tmp.toPath());
                tmp.delete();
                saveBytes(data, "application/octet-stream", fname + ".pd");
            } catch (Exception ex) {
                toast(ui.t("Could not create the SurPad file: ", "تعذر إنشاء ملف SurPad: ") + ex.getMessage());
            }
            return;
        }
        if (c.format.equals("dxf")) {   // Java writers: AC1018 (exact 24-bit color, default) or R12 (ACI only)
            pendingExport = c.ver == -1 ? Exporter.dxf(store.points, store.lines, store.texts, c.crs, c.withPoints, c.withLines, c.pdmode, c.pdsize)
                                        : Exporter.dxf2000(store.points, store.lines, store.texts, c.crs, c.withPoints, c.withLines, c.pdmode, c.pdsize, store.layers);
            pendingMime = "application/dxf"; pendingName = fname;
            if (canReplace()) exportSheet(); else newFileDialog();
            return;
        }
        if (DwgNative.available()) {
            final byte[] spec;
            try { spec = Exporter.dwgSpec(store.points, store.lines, store.texts, c.crs, c.withPoints, c.withLines).getBytes("UTF-8"); }
            catch (Exception ex) { toast(ui.t("Could not create the file: ", "تعذر إنشاء الملف: ") + ex.getMessage()); return; }
            final int version = c.ver, pointMode = c.pdmode;
            final double pointSize = c.pdsize;
            final File cache = getCacheDir();
            exportPreparing = true;
            toast(ui.t("Creating the DWG file...", "جارٍ إنشاء ملف DWG..."));
            new Thread(() -> {
                byte[] out = null;
                String error = null;
                try { out = DwgExportFile.build(cache, spec, version, pointMode, pointSize, DwgNative::write); }
                catch (IOException | RuntimeException | LinkageError ex) { error = ex.getMessage(); }
                final byte[] result = out;
                final String failure = error;
                runOnUiThread(() -> {
                    exportPreparing = false;
                    if (isFinishing() || isDestroyed()) return;
                    if (result == null) {
                        toast(ui.t("Could not create the DWG file", "تعذر إنشاء ملف DWG") + (failure == null ? "" : ": " + failure));
                        return;
                    }
                    try { saveBytes(result, "application/octet-stream", fname); }
                    catch (android.content.ActivityNotFoundException ex) {
                        toast(ui.t("No app can save this file", "لا يوجد تطبيق لحفظ هذا الملف"));
                    }
                });
            }, "dwg-export").start();
            return;
        }
        toast(ui.t("DWG export is not available on this phone type. Use DXF.", "تصدير DWG غير متاح على هذا النوع من الهواتف. استخدم DXF."));
    }

    /** Write this project's edits back into a copy of its SurPad file and hand the copy to the save dialog. */
    private void updateSurPadFile() {
        final String src = pdSourceForCurrent();
        if (src == null) { toast(ui.t("This project did not come from a SurPad file", "هذا المشروع لم يأتِ من ملف SurPad")); return; }
        new Thread(() -> {
            try {
                File in = new File(src);
                if (!in.isFile()) throw new java.io.IOException(ui.t("The SurPad file is no longer on the phone", "ملف SurPad لم يعد موجودًا على الهاتف"));
                File copy = new File(getCacheDir(), "surpad-update-" + System.currentTimeMillis() + ".pd");
                java.nio.file.Files.copy(in.toPath(), copy.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                final int written = EsurveyPd.writeBack(copy, store.points, store.lines, store.crsKey());
                final byte[] data = java.nio.file.Files.readAllBytes(copy.toPath());
                copy.delete();
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    saveBytes(data, "application/octet-stream", pdNameForCurrent());
                    toast(written == 0 ? ui.t("No changes to write", "لا توجد تغييرات تُكتب")
                            : ui.t("Writing ", "جارٍ كتابة ") + written + ui.t(" changed rows", " صفًا معدّلًا"));
                });
            } catch (Exception ex) {
                runOnUiThread(() -> toast(ui.t("Could not update the SurPad file: ", "تعذر تحديث ملف SurPad: ") + ex.getMessage()));
            }
        }, "pd-writeback").start();
    }

    private String pendingName;

    /** Save arbitrary bytes through the system create-document dialog (used by reports). */
    void saveBytes(byte[] data, String mime, String name) {
        if (exportBusy()) return;
        pendingBytes = data; pendingExport = ""; pendingMime = mime; pendingName = name;
        newFileDialog();
    }

    private boolean exportBusy() {
        if (!exportPreparing && !exportPickerOpen) return false;
        toast(ui.t("Finish the current export first", "أكمل عملية التصدير الحالية أولًا"));
        return true;
    }

    private void clearExport() {
        exportPickerOpen = false; pendingBytes = null; pendingExport = null; pendingMime = null; pendingName = null;
    }

    void goToMap() { showTab(0); }

    ConvertUi activeConvert;   // set while the conversion sheet is open (for the file picker result)

    void openGeoidFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        startActivityForResult(i, REQ_GEOID_FILE);
    }

    private void importGeoid(Uri u) {
        new Thread(() -> {
            try {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                try (InputStream in = getContentResolver().openInputStream(u)) {
                    byte[] b = new byte[65536]; int k, tot = 0;
                    while ((k = in.read(b)) > 0) { tot += k; if (tot > 120_000_000) throw new IOException(ui.t("File is too large", "الملف كبير جدًا")); bo.write(b, 0, k); }
                }
                String err = Geoid.importGra(this, bo.toByteArray());
                runOnUiThread(() -> {
                    if (err != null) ui.dlg(this).setTitle(ui.t("Could not read the grid", "تعذرت قراءة الشبكة")).setView(ui.msg(ui.t("Expected a Gravsoft (.gra) or TNL (.ggf) grid file.", "المتوقع ملف شبكة Gravsoft (.gra) أو TNL (.ggf).") + "\n" + err)).setPositiveButton(ui.t("OK", "حسنًا"), null).show();
                    else { Geoid ga = Geoid.active(this); Toast.makeText(this, ga.label(ui) + " " + ui.t("active", "نشط") + " · " + ga.accuracy(ui), Toast.LENGTH_LONG).show(); applySettingsChange(); }
                });
            } catch (Exception ex) {
                runOnUiThread(() -> ui.dlg(this).setView(ui.msg(ui.t("Could not read the file", "تعذرت قراءة الملف"))).setPositiveButton(ui.t("OK", "حسنًا"), null).show());
            }
        }).start();
    }

    void openConvertFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/*", "application/csv", "application/vnd.ms-excel"});
        startActivityForResult(i, REQ_CONV_FILE);
    }

    private void newFileDialog() {
        if (exportBusy() || pendingExport == null) return;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(pendingMime).putExtra(Intent.EXTRA_TITLE, pendingName);
        exportPickerOpen = true;
        try { startActivityForResult(i, REQ_SAVE); }
        catch (RuntimeException ex) { clearExport(); throw ex; }
    }

    /** True when the system gave us write access to the DXF this project was imported from. */
    boolean canReplace() {
        if (store.srcUri == null || store.srcUri.isEmpty()) return false;
        try { for (UriPermission p : getContentResolver().getPersistedUriPermissions()) if (p.getUri().toString().equals(store.srcUri) && p.isWritePermission()) return true; } catch (Exception ignored) { }
        return false;
    }

    void exportSheet() {
        if(cad!=null) cad.cancelPendingEdit();
        final boolean[] replace = {false}; final Dialog[] h = new Dialog[1]; final LinearLayout b = ui.vbox();
        final String project = store.currentId(), original = store.srcUri, title = store.srcName, draft = pendingExport;
        Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            b.removeAllViews();
            LinearLayout fr = ui.hbox(); fr.addView(icon("folder", 18, ui.sub));
            TextView ft = ui.label(ui.t("Original file: ", "الملف الأصلي: ") + title, 13, ui.sub, false); ft.setPaddingRelative(ui.dp(8), 0, 0, 0); ft.setTextDirection(View.TEXT_DIRECTION_LOCALE); fr.addView(ft); b.addView(fr, ui.lp(-1, -2, 0, 4, 0, 10));
            String[][] o = {{"save", ui.t("Replace original file", "استبدال الملف الأصلي"), ui.t("Same name, same place", "نفس الاسم ونفس المكان")}, {"plus", ui.t("Save as new file", "حفظ كملف جديد"), ui.t("You pick name and place", "تختار الاسم والمكان")}};
            for (int i = 0; i < 2; i++) {
                final int k = i; boolean on = (i == 0) == replace[0];
                LinearLayout r = ui.hbox(); r.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
                android.graphics.drawable.GradientDrawable g = ui.round(on ? (ui.primary & 0x00FFFFFF | 0x22000000) : Color.TRANSPARENT, 16); g.setStroke(ui.dp(2), on ? ui.primary : ui.line); r.setBackground(g);
                r.addView(icon(o[i][0], 26, ui.primaryInk));
                LinearLayout c = ui.vbox(); c.setPaddingRelative(ui.dp(12), 0, 0, 0); c.addView(ui.label(o[i][1], 15, ui.text, true)); c.addView(ui.label(o[i][2], 12, ui.sub, false)); r.addView(c, new LinearLayout.LayoutParams(0, -2, 1f));
                FrameLayout dot = new FrameLayout(this); android.graphics.drawable.GradientDrawable dg = ui.round(Color.TRANSPARENT, 10); dg.setStroke(ui.dp(2), ui.primaryInk); dot.setBackground(dg);
                if (on) { View in = new View(this); in.setBackground(ui.round(ui.primary, 5)); dot.addView(in, new FrameLayout.LayoutParams(ui.dp(10), ui.dp(10), Gravity.CENTER)); }
                r.addView(dot, new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20)));
                r.setOnClickListener(v -> { replace[0] = k == 0; draw[0].run(); }); b.addView(r, ui.lp(-1, -2, 0, 0, 0, 8));
            }
            b.addView(ui.label(ui.t("If the original is read-only (for example a file received in WhatsApp) the system refuses and you can save a new file instead.", "لو الملف الأصلي للقراءة فقط (مثل ملف جاي من واتساب) النظام يرفض وتقدر تحفظ ملف جديد."), 12, ui.sub, false), ui.lp(-1, -2, 0, 2, 0, 10));
            Button ex = ui.button(ui.t("Export", "تصدير"), true); ex.setOnClickListener(v -> {
                h[0].dismiss();
                if (!sameExportDraft(draft)) return;
                if (replace[0]) {
                    if (sameOriginalForReplace(project, original)) confirmReplace();
                } else newFileDialog();
            });
            b.addView(ex, new LinearLayout.LayoutParams(-1, ui.dp(50)));
        };
        draw[0].run();
        h[0] = sheet(ui.t("Export DXF", "تصدير DXF"), null, b, null, null);
    }

    void confirmReplace() {
        final String project = store.currentId(), original = store.srcUri, draft = pendingExport;
        cad.choice(ui.t("Replace file?", "استبدال الملف؟"),
                ui.t("This overwrites ", "سيتم الكتابة فوق ") + ui.iso(store.srcName) + ui.t(". Only points, lines, shapes and texts are written. Anything else in the original (blocks, hatches, dimensions) is not kept. It cannot be undone.", ". يُكتب فقط النقاط والخطوط والأشكال والنصوص. أي شيء آخر في الأصل (بلوكات، تظليل، أبعاد) لا يُحفظ. لا يمكن التراجع."),
                new String[]{ui.t("Save as new", "حفظ كجديد"), ui.t("Replace", "استبدال")}, new int[]{1, 3}, new Runnable[]{() -> { if (sameExportDraft(draft)) newFileDialog(); }, () -> doReplace(project, original, draft)}, true);
    }

    private boolean sameExportDraft(String draft) {
        return draft != null && pendingExport == draft && !exportBusy();
    }

    private boolean sameOriginalForReplace(String project, String original) {
        if (project.equals(store.currentId()) && original != null && original.equals(store.srcUri) && canReplace()) return true;
        toast(ui.t("The original file changed or is no longer writable. Start the export again.", "تغيّر الملف الأصلي أو لم يعد قابلًا للكتابة. ابدأ التصدير مرة أخرى."));
        return false;
    }

    private void doReplace(String project, String original, String draft) {
        if (!sameExportDraft(draft) || !sameOriginalForReplace(project, original)) return;
        try {
            writeExport(Uri.parse(original), draft.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Toast.makeText(this, ui.t("Original file replaced", "تم استبدال الملف الأصلي"), Toast.LENGTH_LONG).show(); clearExport();
        } catch (Exception ex) {
            cad.choice(ui.t("Could not replace", "تعذر الاستبدال"), ui.t("Writing the original did not finish. The file provider may have made a partial change. Save a new copy instead?", "الكتابة على الملف الأصلي ما اكتملتش، وممكن يكون اتغير جزئيًا. تحفظ نسخة جديدة بدلًا منه؟"),
                    new String[]{ui.t("Cancel", "إلغاء"), ui.t("Save as new", "حفظ كجديد")}, new int[]{1, 0}, new Runnable[]{null, () -> { if (sameExportDraft(draft)) newFileDialog(); }}, true);
        }
    }

    private void writeExport(Uri u, byte[] bytes) throws IOException {
        try (OutputStream o = getContentResolver().openOutputStream(u, "wt")) {
            if (o == null) throw new IOException(ui.t("Could not open the destination", "تعذر فتح مكان الحفظ"));
            o.write(bytes);
        }
    }

    private void finishSave(Uri u) {
        try {
            writeExport(u, pendingBytes != null ? pendingBytes : pendingExport.getBytes("UTF-8"));
            Toast.makeText(this, ui.t("Saved", "تم الحفظ"), Toast.LENGTH_LONG).show();
        } catch (Exception ex) {
            Toast.makeText(this, ui.t("Could not save: ", "تعذر الحفظ: ") + ex.getMessage(), Toast.LENGTH_LONG).show();
        }
        finally { clearExport(); }
    }


    private void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, REQ_IMPORT);
    }

    void pickKmzForView() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(i, REQ_KMZ_VIEW);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if(req==EarthworkUi.REQUEST_FILE){if(earthwork!=null)earthwork.onFile(res==RESULT_OK && data!=null ? data.getData() : null);return;}
        if (req == REQ_SAVE) {
            if (!exportPickerOpen) return;
            if (res == RESULT_OK && data != null && data.getData() != null && pendingExport != null) finishSave(data.getData());
            else clearExport();
            return;
        }
        if (req == REQ_CONV_FILE && res == RESULT_OK && data != null && data.getData() != null) { if (activeConvert != null) activeConvert.onFile(data.getData()); return; }
        if (req == REQ_GEOID_FILE && res == RESULT_OK && data != null && data.getData() != null) { importGeoid(data.getData()); return; }
        if (req == REQ_KMZ_VIEW) {
            if (res == RESULT_OK && data != null && data.getData() != null) {
                Uri uri=data.getData();
                new Thread(()->{
                    try {
                        String name=uri.getLastPathSegment();
                        try (Cursor c=getContentResolver().query(uri,null,null,null,null)) {
                            if(c!=null && c.moveToFirst()) { int idx=c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if(idx>=0 && c.getString(idx)!=null)name=c.getString(idx); }
                        } catch (RuntimeException ignored) { }
                        if(!isKmz(uri,name,data.getType()))throw new IOException(ui.t("Choose a KMZ file", "اختر ملف KMZ"));
                        importKmz(uri,name,null,true);
                    } catch (Exception ex) {
                        runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())ui.dlg(this).setView(ui.msg(ex.getMessage())).setPositiveButton(ui.t("OK","حسنًا"),null).show();});
                    }
                },"kmz-view-picker").start();
            }
            return;
        }
        if (req != REQ_IMPORT || res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri u = data.getData();
        String sourceUri = "";
        try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); sourceUri = u.toString(); }
        catch (Exception e1) { try { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); sourceUri = u.toString(); } catch (Exception e2) { } }
        final String originalUri = sourceUri;
        final String destinationProject = store.currentId();
        new Thread(() -> {
            try {
                String name = "file";
                try (Cursor c = getContentResolver().query(u, null, null, null, null)) { if (c != null && c.moveToFirst()) { int ix = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (ix >= 0 && c.getString(ix) != null) name = c.getString(ix); } }
                if (isKmz(u, name, data.getType())) { importKmz(u, name, destinationProject, false); return; }
                if (isPlainKml(u, name, data.getType())) { openPlainKml(u, name, destinationProject); return; }
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                try (InputStream in = getContentResolver().openInputStream(u)) {
                    byte[] b = new byte[32768]; int k, tot = 0;
                    while ((k = in.read(b)) > 0) { tot += k; if (tot > 40_000_000) throw new IOException(ui.t("File is too large", "الملف كبير جدًا")); bo.write(b, 0, k); }
                }
                byte[] bytes = bo.toByteArray();
                String lower = name.toLowerCase(Locale.ROOT);
                if (lower.endsWith(".pd") || lower.endsWith(".db")) { final byte[] bb = bytes; final String nn = name; runOnUiThread(() -> openPdFile(bb, nn, destinationProject)); return; }
                if (Importer.looksLikeDwg(bytes) || lower.endsWith(".dwg")) { final byte[] bb = bytes; final String nn = name; runOnUiThread(() -> openedFromOutside(bb, nn, destinationProject)); return; }
                if (Importer.looksBinaryDxf(bytes)) throw new IOException(ui.t("Binary DXF is not supported. Save as ASCII DXF.", "DXF الثنائي غير مدعوم. احفظه بصيغة ASCII."));
                if (lower.endsWith(".pdf")) {
                    final Importer.Result pr = pdfResult(bytes); final String pn = name;
                    final String pkb = (bytes.length / 1024 + 1) + ui.t(" KB", " ك.ب");
                    runOnUiThread(() -> { if (pr.lines.isEmpty()) toast(ui.t("No vector lines found in this PDF", "لم يُعثر على خطوط متجهة في هذا الملف")); else cadSheet(pr, pn, pkb, destinationProject); });
                    return;
                }
                String text = new String(bytes, "UTF-8");
                Importer.Result r;
                if (lower.endsWith(".dxf")) r = Importer.parseDxf(IncomingCad.removeBom(text));
                else if (lower.endsWith(".gsi") || Importer.looksLikeGsi(text)) r = Importer.parseGsi(text);
                else if (lower.endsWith(".sdr") || Importer.looksLikeSdr(text)) r = Importer.parseSdr(text);
                else { final String tt = text; final String nn = name; runOnUiThread(() -> pointsDialog(tt, nn)); return; }
                if (PointsImport.nothingToImport(r) && (!lower.endsWith(".dxf") || r.inserts.isEmpty())) throw new IOException(ui.t("Nothing to import in this file", "لا يوجد ما يُستورد في الملف"));
                final Importer.Result rr = r; final String nm = name;
                if (lower.endsWith(".dxf")) rr.originalUri = originalUri;
                final String kbb = (bytes.length / 1024 + 1) + ui.t(" KB", " ك.ب"); final boolean isDxf = lower.endsWith(".dxf");
                runOnUiThread(() -> { if (isDxf) dxfDestinationSheet(rr, nm, kbb, destinationProject); else chooseLayers(rr, nm); });
            } catch (Exception ex) {
                runOnUiThread(() -> ui.dlg(this).setView(ui.msg(ex.getMessage())).setPositiveButton(ui.t("OK", "حسنًا"), null).show());
            }
        }).start();
    }

    // ------------------------------------------------------------ files opened from other apps
    private void handleIncoming(Intent in) {
        if (in == null || in.getBooleanExtra("sn_handled", false)) return;
        Uri u = null;
        if (Intent.ACTION_VIEW.equals(in.getAction())) u = in.getData();
        else if (Intent.ACTION_SEND.equals(in.getAction())) u = in.getParcelableExtra(Intent.EXTRA_STREAM);
        if (u == null) return;
        in.putExtra("sn_handled", true);
        final Uri uri = u;
        final String destinationProject = store.currentId();
        new Thread(() -> {
            try {
                String name = "file";
                try (Cursor c = getContentResolver().query(uri, null, null, null, null)) { if (c != null && c.moveToFirst()) { int ix = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (ix >= 0 && c.getString(ix) != null) name = c.getString(ix); } } catch (Exception ignored) { }
                if (name.equals("file") && uri.getLastPathSegment() != null) name = uri.getLastPathSegment();
                String mime = in.getType();
                boolean candidate = Intent.ACTION_VIEW.equals(in.getAction()) && "content".equals(uri.getScheme())
                        && !IncomingCad.existingNonCadPath(uri.getPath());
                if (candidate && mime == null) {
                    try { mime = getContentResolver().getType(uri); }
                    catch (RuntimeException ignored) { }
                }
                boolean cadOnly = candidate && IncomingCad.generic(mime, null);
                if (!cadOnly && isKmz(uri, name, mime)) { importKmz(uri, name, destinationProject, false); return; }
                if (!cadOnly && isPlainKml(uri, name, mime)) { openPlainKml(uri, name, destinationProject); return; }
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                IncomingCad.Kind kind = IncomingCad.Kind.NONE;
                try (InputStream raw = getContentResolver().openInputStream(uri)) {
                    if (raw == null) throw new IOException(ui.t("File not available", "الملف غير متاح"));
                    BufferedInputStream is = new BufferedInputStream(raw);
                    if (cadOnly) {
                        is.mark(IncomingCad.HEADER_LIMIT + 1);
                        kind = IncomingCad.sniff(is);
                        if (kind == IncomingCad.Kind.NONE) {
                            incomingDrawingNotice(ui.t("This file is not a supported DXF or DWG drawing.", "هذا الملف ليس رسم DXF أو DWG مدعومًا."));
                            return;
                        }
                        if (kind == IncomingCad.Kind.BINARY_DXF) { incomingBinaryDxfNotice(); return; }
                        is.reset();
                    }
                    byte[] b = new byte[32768]; int k, tot = 0;
                    while ((k = is.read(b)) > 0) { tot += k; if (tot > 40_000_000) throw new IOException(ui.t("File is too large", "الملف كبير جدًا")); bo.write(b, 0, k); }
                }
                final byte[] bytes = bo.toByteArray(); final String nm = name;
                String lowerName = nm.toLowerCase(Locale.ROOT);
                if (lowerName.endsWith(".pd") || lowerName.endsWith(".db")) { runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) openPdFile(bytes, nm, destinationProject); }); return; }
                if (kind == IncomingCad.Kind.DWG) {
                    runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) dwgChooser(bytes, nm, incomingKilobytes(bytes), destinationProject); });
                } else if (kind == IncomingCad.Kind.ASCII_DXF) {
                    Importer.Result r = Importer.parseDxf(IncomingCad.removeBom(new String(bytes, java.nio.charset.StandardCharsets.UTF_8)));
                    runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) dxfDestinationSheet(r, nm, incomingKilobytes(bytes), destinationProject); });
                } else {
                    runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) openedFromOutside(bytes, nm, destinationProject); });
                }
            } catch (Exception ex) {
                incomingDrawingNotice(ui.t("Could not open the file: ", "تعذر فتح الملف: ") + ex.getMessage());
            }
        }, "open-external-file").start();
    }

    private String incomingKilobytes(byte[] bytes) { return (bytes.length / 1024 + 1) + ui.t(" KB", " ك.ب"); }

    private void incomingDrawingNotice(String text) {
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed()) ui.dlg(this).setView(ui.msg(text)).setPositiveButton(ui.t("OK", "حسنًا"), null).show();
        });
    }

    private void incomingBinaryDxfNotice() {
        incomingDrawingNotice(ui.t("Binary DXF is not supported. Save as ASCII DXF.", "DXF الثنائي غير مدعوم. احفظه بصيغة ASCII."));
    }

    private boolean isKmz(Uri uri, String name, String intentMime) {
        if (KmzImport.matches(name, intentMime) || KmzImport.matches(uri.getLastPathSegment(), null)) return true;
        try { return KmzImport.matches(null, getContentResolver().getType(uri)); }
        catch (RuntimeException ignored) { return false; }
    }

    private boolean isPlainKml(Uri uri, String name, String intentMime) {
        if (KmzImport.matchesPlainKml(name, intentMime) || KmzImport.matchesPlainKml(uri.getLastPathSegment(), null)) return true;
        try { return KmzImport.matchesPlainKml(null, getContentResolver().getType(uri)); }
        catch (RuntimeException ignored) { return false; }
    }

    private void openPlainKml(Uri uri, String name, String projectId) throws IOException {
        final String xml;
        final Importer.Result geographic;
        try (InputStream stream = getContentResolver().openInputStream(uri)) {
            xml = KmzImport.readPlainKml(stream);
            geographic = KmzGeometry.read(xml);
        } catch (IOException e) {
            throw new IOException(e instanceof KmzImport.Failure && ((KmzImport.Failure)e).reason == KmzImport.Reason.LIMIT
                    ? ui.t("KML file is too large", "ملف KML كبير جدًا")
                    : ui.t("Invalid or unreadable KML", "ملف KML غير صالح أو تعذرت قراءته"), e);
        }
        if (PointsImport.nothingToImport(geographic)) throw new IOException(ui.t("No supported points or lines in this KML", "لا توجد نقاط أو خطوط مدعومة في ملف KML"));
        final String safeName = KmzViewLibrary.label(name);
        runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed()) geographicOpenSheet(safeName.isEmpty() ? "KML" : safeName, geographic, projectId, false);
        });
    }

    // Use the same worker-side path for the picker and external intents.
    private void importKmz(Uri uri, String name, String projectId, boolean onlyView) throws IOException {
        final Importer.Result result;
        try (InputStream stream = getContentResolver().openInputStream(uri)) {
            if (stream == null) throw new IOException(ui.t("Could not read the KMZ file", "تعذرت قراءة ملف KMZ"));
            result = KmzImport.read(stream, getCacheDir());
        } catch (KmzImport.Failure e) {
            String message;
            switch (e.reason) {
                case LIMIT: message = ui.t("KMZ is too large or contains too many files", "ملف KMZ كبير أو يحتوي على ملفات كثيرة"); break;
                case NO_KML: message = ui.t("No KML document inside this KMZ", "لا يوجد ملف KML داخل ملف KMZ"); break;
                case MULTIPLE: message = ui.t("This KMZ has several KML documents. Extract and import the one you need.", "يحتوي ملف KMZ على عدة ملفات KML. استخرج الملف المطلوب واستورده."); break;
                default: message = ui.t("Invalid or unreadable KMZ", "ملف KMZ غير صالح أو تعذرت قراءته"); break;
            }
            throw new IOException(message, e);
        }
        if (PointsImport.nothingToImport(result)) throw new IOException(ui.t("No supported points or lines in this KMZ", "لا توجد نقاط أو خطوط مدعومة في ملف KMZ"));
        final String cleanName=KmzViewLibrary.label(name).isEmpty()?"KMZ":KmzViewLibrary.label(name);
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            if (onlyView) { kmzViewer.saveAndOpen(cleanName,result); return; }
            geographicOpenSheet(cleanName, result, projectId, true);
        });
    }

    private void geographicOpenSheet(String file, Importer.Result geo, String projectId, boolean kmz) {
        LinearLayout body = ui.vbox();
        body.addView(ui.label(kmzViewer.counts(geo.points.size(), geo.lines.size()), 15, ui.text, true));
        body.addView(ui.label(ui.t("WGS 84. Images, styles and external links are not shown.",
                "إحداثيات WGS 84. لا تُعرض الصور أو التنسيقات أو الروابط الخارجية."), 13, ui.sub, false), ui.lp(-1, -2, 0, 8, 0, 8));
        Dialog[] dialog = new Dialog[1];
        if (kmz) {
            Button view = ui.button(ui.t("View only", "عرض فقط"), true);
            view.setOnClickListener(v -> { dialog[0].dismiss(); kmzViewer.saveAndOpen(file, geo); });
            body.addView(view, ui.lp(-1, -2, 0, 4, 0, 2));
            body.addView(ui.label(ui.t("Show on the map and keep a local preview. Nothing is added to the project.",
                    "اعرض الملف على الخريطة واحفظ معاينة محلية دون إضافته إلى المشروع."), 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 7));
        }
        Button add = ui.button(ui.t("Import to current project", "استيراد إلى المشروع الحالي"), !kmz);
        add.setOnClickListener(v -> {
            dialog[0].dismiss();
            if (!Objects.equals(projectId, store.currentId())) {
                toast(ui.t("The project changed. Open the file again to import it here.", "تغيّر المشروع. افتح الملف مجددًا لاستيراده إلى المشروع الحالي."));
                return;
            }
            if (kmz) finishImportChecked(geo, file, null, Crs.geo());
            else chooseLayers(geo, file);
        });
        body.addView(add, ui.lp(-1, -2, 0, 4, 0, 0));
        Button create = ui.button(ui.t("Save to a new project", "حفظ في مشروع جديد"), false);
        final String title = ui.t("Save to a new project", "حفظ في مشروع جديد");
        create.setOnClickListener(v -> { dialog[0].dismiss(); nameGeographicProject(title, file, geo); });
        body.addView(create, ui.lp(-1, -2, 0, 7, 0, 0));
        body.addView(textButton(ui.t("Cancel", "إلغاء"), v -> dialog[0].dismiss()));
        dialog[0] = sheet(kmz ? ui.t("Open KMZ", "فتح KMZ") : ui.t("Open KML", "فتح KML"), file, body, null, null);
    }

    private void nameGeographicProject(String title, String file, Importer.Result geo) {
        LinearLayout body = ui.vbox(); Dialog[] dialog = new Dialog[1];
        body.addView(ui.label(ui.t("Saves the file geometry in a separate project. Your current project stays open and unchanged.",
                "تُحفظ عناصر الملف في مشروع مستقل. يبقى المشروع الحالي مفتوحًا دون تغيير."), 13, ui.sub, false));
        body.addView(ui.label(ui.t("Project name", "اسم المشروع"), 12, ui.sub, false), ui.lp(-1, -2, 0, 12, 0, 0));
        EditText name = edit(ui.t("Project name", "اسم المشروع"), false); name.setSingleLine(true);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(180)});
        String suggested = file.replaceFirst("(?i)\\.km[zl]$", "").trim();
        name.setText(suggested.isEmpty() ? ui.t("New project", "مشروع جديد") : suggested);
        name.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        android.graphics.drawable.GradientDrawable input = ui.round(ui.chip, 10);
        input.setStroke(ui.dp(1), ui.primaryInk); name.setBackground(input);
        name.setPaddingRelative(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
        name.setMinHeight(ui.dp(44)); body.addView(name, ui.lp(-1, -2, 0, 4, 0, 0));
        body.addView(ui.label(ui.t("Coordinate system: WGS 84", "نظام الإحداثيات: WGS 84"), 12, ui.sub, false), ui.lp(-1, -2, 0, 8, 0, 0));
        LinearLayout buttons = ui.hbox();
        Button save = ui.button(ui.t("Save project", "حفظ المشروع"), true);
        Button cancel = ui.button(ui.t("Cancel", "إلغاء"), false);
        buttons.addView(save, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1); cp.setMarginStart(ui.dp(8)); buttons.addView(cancel, cp);
        body.addView(buttons, ui.lp(-1, -2, 0, 12, 0, 0));
        cancel.setOnClickListener(v -> dialog[0].dismiss());
        save.setOnClickListener(v -> {
            String entered = KmzViewLibrary.label(name.getText().toString());
            if (entered.isEmpty()) { name.setError(ui.t("Enter a project name", "أدخل اسم المشروع")); return; }
            save.setEnabled(false);cancel.setEnabled(false);name.setEnabled(false);dialog[0].setCancelable(false);
            new Thread(() -> {
                String made = null;
                try { made = store.saveNewGeographicProject(entered, geo); }
                catch (Exception e) { made = null; }
                final String newId = made;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !dialog[0].isShowing()) return;
                    if (newId != null) { dialog[0].dismiss(); openImportedProject(newId, entered); }
                    else { save.setEnabled(true);cancel.setEnabled(true);name.setEnabled(true);dialog[0].setCancelable(true);toast(ui.t("Could not save the new project", "تعذر حفظ المشروع الجديد")); }
                });
            }, "geographic-project-save").start();
        });
        dialog[0] = sheet(title, null, body, null, null);
    }

    // ------------------------------------------------------------ import sheets (cleaner layout)
    private View chevron() { return icon(ui.ar ? "prev" : "next", 18, ui.sub); }

    /** A tappable card: icon, title, one line of help, chevron. */
    private View optionRow(String ic, String title, String sub, View.OnClickListener cb) {
        LinearLayout r = ui.hbox(); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(14)); r.setBackground(ui.round(ui.chip, 14));
        r.addView(icon(ic, 24, ui.primaryInk));
        LinearLayout c = ui.vbox(); c.setPaddingRelative(ui.dp(14), 0, ui.dp(8), 0); c.addView(ui.label(title, 15, ui.text, true)); c.addView(ui.label(sub, 12, ui.sub, false));
        r.addView(c, new LinearLayout.LayoutParams(0, -2, 1f)); r.addView(chevron()); r.setOnClickListener(cb);
        r.setLayoutParams(ui.lp(-1, -2, 0, 0, 0, 8)); return r;
    }

    /** A setting card: small label on top, the current value below, chevron. */
    private View valueRow(String label, String value, View.OnClickListener cb) {
        LinearLayout r = ui.hbox(); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10)); r.setBackground(ui.round(ui.chip, 14));
        LinearLayout c = ui.vbox(); c.addView(ui.label(label, 12, ui.sub, false)); TextView v = ui.label(value, 15, ui.text, true); v.setTextDirection(View.TEXT_DIRECTION_LTR); c.addView(v);
        r.addView(c, new LinearLayout.LayoutParams(0, -2, 1f)); r.addView(chevron()); r.setOnClickListener(cb);
        r.setLayoutParams(ui.lp(-1, -2, 0, 0, 0, 8)); return r;
    }

    TextView textButton(String s, View.OnClickListener cb) {
        TextView t = ui.label(s, 15, ui.primaryInk, true); t.setGravity(Gravity.CENTER); t.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); t.setPadding(0, ui.dp(12), 0, ui.dp(4)); t.setOnClickListener(cb); return t;
    }

    private void unitsChooser(boolean[] feet, Runnable after) {
        String[] it = {ui.t("Metres", "متر"), ui.t("Feet (converted to metres)", "قدم (يتحول إلى متر)")};
        ui.dlg(this).setTitle(ui.t("Units in the file", "وحدة الملف")).setSingleChoiceItems(it, feet[0] ? 1 : 0, (d, w) -> { feet[0] = w == 1; d.dismiss(); after.run(); }).show();
    }

    /** Existing vector PDF options. DXF uses the drawing destination chooser. */
    private void cadSheet(final Importer.Result r, final String name, String kb, final String destinationProject) {
        if (!sameImportProject(destinationProject)) return;
        final boolean[] feet = {false}; final Dialog[] h = new Dialog[1]; final LinearLayout b = ui.vbox();
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            b.removeAllViews();
            if (!r.points.isEmpty()) b.addView(optionRow("pin", ui.t("Import points", "استيراد النقاط"), ui.t("Only the points go to your list", "النقاط فقط تُضاف إلى قائمتك"), v -> {
                h[0].dismiss(); if (!sameImportProject(destinationProject)) return;
                Importer.scale(r, feet[0] ? PointsImport.FOOT : 1);
                Importer.Result o = PointsImport.pointsOnly(r);
                if (o.points.isEmpty()) toast(ui.t("Nothing to import in this file", "لا يوجد ما يُستورد في الملف")); else chooseCrsFor(o, name, null, destinationProject); }));
            b.addView(optionRow("layers", ui.t("Open the whole drawing", "فتح الرسم كاملًا"), ui.t("Points, lines and layers", "النقاط والخطوط والطبقات"), v -> {
                h[0].dismiss(); if (!sameImportProject(destinationProject)) return;
                Importer.scale(r, feet[0] ? PointsImport.FOOT : 1);
                if (PointsImport.nothingToImport(r)) toast(ui.t("Nothing to import in this file", "لا يوجد ما يُستورد في الملف"));
                else pickImportLayers(r, name, false, chosen -> chooseCrsFor(r, name, chosen, destinationProject)); }));
            b.addView(valueRow(ui.t("Units in the file", "وحدة الملف"), feet[0] ? ui.t("Feet (converted to metres)", "قدم (يتحول إلى متر)") : ui.t("Metres", "متر"), v -> unitsChooser(feet, draw[0])));
            b.addView(textButton(ui.t("Cancel", "إلغاء"), v -> h[0].dismiss()), new LinearLayout.LayoutParams(-1, -2));
        };
        draw[0].run();
        h[0] = sheet(name, ui.t("CAD drawing", "رسم كاد") + " \u00B7 " + r.points.size() + ui.t(" points", " نقطة") + " \u00B7 " + r.lines.size() + ui.t(" lines", " خط") + " \u00B7 \u200F" + kb, b, null, null);
    }

    /** Vector PDF import (approved Dec 9): paths become lines on a "PDF" layer, paper millimetres read as drawing millimetres
        scaled to metres (best effort - paper scale is not georeferenced). */
    private Importer.Result pdfResult(byte[] bytes) {
        Importer.Result r = new Importer.Result();
        for (Importer.Line l : PdfImport.parse(bytes)) {
            for (int i = 0; i < l.pts.size(); i++) { double[] d = l.pts.get(i); l.pts.set(i, d.length > 2 ? new double[]{d[0] * 0.001, d[1] * 0.001, d[2]} : new double[]{d[0] * 0.001, d[1] * 0.001}); }
            r.lines.add(l);
        }
        return r;
    }

    private void openedFromOutside(byte[] bytes, String name, String destinationProject) {
        if (bytes.length > 15_000_000) toast(ui.t("Large file (" + bytes.length / 1_000_000 + " MB). Reading may be slow, and on a small phone it may fail. Keep the app open.", "ملف كبير (" + bytes.length / 1_000_000 + " ميجا). القراءة قد تكون بطيئة وقد تفشل على الهواتف الصغيرة. ابقَ في التطبيق."));
        String lower = name.toLowerCase(Locale.ROOT);
        String kb = (bytes.length / 1024 + 1) + ui.t(" KB", " ك.ب");
        if (Importer.looksLikeDwg(bytes) || lower.endsWith(".dwg")) { dwgChooser(bytes, name, kb, destinationProject); return; }
        if (Importer.looksBinaryDxf(bytes)) { ui.dlg(this).setView(ui.msg(ui.t("Binary DXF is not supported. Save as ASCII DXF.", "DXF الثنائي غير مدعوم. احفظه بصيغة ASCII."))).setPositiveButton(ui.t("OK", "حسنًا"), null).show(); return; }
        if (lower.endsWith(".pdf")) {
            Importer.Result pr = pdfResult(bytes);
            if (pr.lines.isEmpty()) toast(ui.t("No vector lines found in this PDF", "لم يُعثر على خطوط متجهة في هذا الملف")); else cadSheet(pr, name, kb, destinationProject);
            return;
        }
        final String text = IncomingCad.removeBom(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
        if (lower.endsWith(".dxf") || text.startsWith("  0\nSECTION") || text.startsWith("0\r\nSECTION") || text.startsWith("  0\r\nSECTION") || text.startsWith("0\nSECTION")) {
            final Importer.Result r = Importer.parseDxf(text);
            dxfDestinationSheet(r, name, kb, destinationProject);
            return;
        }
        pointsDialog(text, name);
    }

    /** A SurPad .PD/.DB project: read it with the project's coordinate system and hand it to the same destination
        sheet a drawing gets (view only, import to the current project, save to a new one). */
    private void openPdFile(byte[] bytes, String name, String destinationProject) {
        File dir = new File(getCacheDir(), "pd"); dir.mkdirs();
        // the working copy gets an ASCII name of our own: an Arabic file name (or a second ".pd") makes SQLite
        // refuse to open the path at all (caught by the Arabic-name test, Jan 2)
        final File copy = new File(dir, "surpad-" + System.currentTimeMillis() + ".pd");
        try (java.io.FileOutputStream out = new java.io.FileOutputStream(copy)) { out.write(bytes); }
        catch (Exception e) { incomingDrawingNotice(ui.t("Could not open the SurPad file: ", "تعذر فتح ملف SurPad: ") + e.getMessage()); return; }
        final String kb = (bytes.length / 1024 + 1) + ui.t(" KB", " ك.ب");
        new Thread(() -> {
            try {
                EsurveyPd.Project p = EsurveyPd.read(copy);
                final Importer.Result r = EsurveyPd.toResult(p, store.crsKey());
                if (PointsImport.nothingToImport(r)) throw new IOException(ui.t("No points or lines in this SurPad file", "لا توجد نقاط أو خطوط في ملف SurPad هذا"));
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    pdSourcePath = copy.getPath(); pdSourceName = name;   // kept until the import picks its project
                    drawingDestinationSheet(r, name, kb, 0, destinationProject, DrawingFormat.PD);
                });
            } catch (Exception ex) {
                runOnUiThread(() -> incomingDrawingNotice(ui.t("Could not read the SurPad file: ", "تعذرت قراءة ملف SurPad: ") + ex.getMessage()));
            }
        }, "pd-open").start();
    }

    private void dwgChooser(byte[] bytes, String name, String kb, String destinationProject) {
        toast(ui.t("Reading the drawing...", "جارٍ قراءة الرسم..."));
        new Thread(() -> {
            Importer.Result res = null; String err = null; int skippedObjs = 0;
            try {
                File tmp = File.createTempFile("dwg-read-", ".dwg", getCacheDir());
                DwgReader.Out o;
                try {
                    try (java.io.FileOutputStream fo = new java.io.FileOutputStream(tmp)) { fo.write(bytes); }
                    o = DwgReader.read(tmp);
                } finally { tmp.delete(); }
                if (o.error != 0 && drawingEmpty(o.r)) err = ui.t("This DWG could not be read (code " + o.error + ").", "تعذرت قراءة ملف DWG (الرمز " + o.error + ").");
                else { res = o.r; skippedObjs = o.skippedObjects; }
            } catch (IllegalStateException e) {
                err = ui.t("DWG reading is not available on this phone type. In AutoCAD use SAVEAS and pick DXF.", "قراءة DWG غير متاحة على هذا النوع من الهواتف. من أوتوكاد احفظ بصيغة DXF.");
            } catch (Throwable e) { err = String.valueOf(e.getMessage()); }
            final Importer.Result rr = res; final String ee = err; final int sk = skippedObjs;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (ee != null) { ui.dlg(this).setView(ui.msg(ee)).setPositiveButton(ui.t("OK", "حسنًا"), null).show(); return; }
                if (drawingEmpty(rr)) { toast(ui.t("No supported drawing elements were found", "لم يُعثر على عناصر رسم مدعومة")); return; }
                dwgDestinationSheet(rr, name, kb, sk, destinationProject);
            });
        }).start();
    }

    private enum DrawingDestination { VIEW, CURRENT, NEW }
    private enum DrawingFormat { DXF, DWG, PD }

    /** Where the SurPad file of the open project lives, so edits can go back to it (Jan 2). */
    private String pdSourcePath, pdSourceName;
    private String pdSourceKey(String projectId) { return "pdSource:" + projectId; }
    private String pdNameKey(String projectId) { return "pdName:" + projectId; }
    private void rememberPdSource(String projectId, String path, String name) {
        if (projectId == null || path == null) return;
        store.prefs.edit().putString(pdSourceKey(projectId), path).putString(pdNameKey(projectId), name == null ? "project.pd" : name).apply();
    }
    private String pdSourceForCurrent() { return store.prefs.getString(pdSourceKey(store.currentId()), null); }
    private String pdNameForCurrent() { return store.prefs.getString(pdNameKey(store.currentId()), "project.pd"); }

    private boolean sameImportProject(String id) {
        if (Objects.equals(id, store.currentId())) return true;
        toast(ui.t("The project changed. Open the file again to import it here.", "تغيّر المشروع. افتح الملف مجددًا لاستيراده إلى المشروع الحالي."));
        return false;
    }

    private static boolean drawingEmpty(Importer.Result r) {
        return r == null || (PointsImport.nothingToImport(r) && r.inserts.isEmpty());
    }

    private void dwgDestinationSheet(Importer.Result r, String file, String kb, int skipped, String projectId) {
        drawingDestinationSheet(r, file, kb, skipped, projectId, DrawingFormat.DWG);
    }

    private void dxfDestinationSheet(Importer.Result r, String file, String kb, String projectId) {
        if (drawingEmpty(r)) { toast(ui.t("Nothing to import in this file", "لا يوجد ما يُستورد في الملف")); return; }
        drawingDestinationSheet(r, file, kb, 0, projectId, DrawingFormat.DXF);
    }

    private void drawingDestinationSheet(Importer.Result r, String file, String kb, int skipped, String projectId, DrawingFormat format) {
        LinearLayout body = ui.vbox(); Dialog[] d = new Dialog[1];
        body.addView(ui.label(ui.t("Choose what to do with the drawing.", "اختر ما تريد فعله بالرسم."),13,ui.sub,false), ui.lp(-1,-2,0,0,0,8));
        body.addView(optionRow("eye", ui.t("View only", "عرض فقط"),
                ui.t("Show the drawing without adding it to any project.", "اعرض الرسم دون إضافته إلى أي مشروع."), v -> {
                    d[0].dismiss(); drawingSettings(r, file, projectId, DrawingDestination.VIEW, format);
                }));
        body.addView(optionRow("layers", ui.t("Import to current project", "استيراد إلى المشروع الحالي"),
                ui.t("Add the selected elements to the open project.", "أضف العناصر المحددة إلى المشروع المفتوح."), v -> {
                    d[0].dismiss(); if(sameImportProject(projectId)) drawingSettings(r, file, projectId, DrawingDestination.CURRENT, format);
                }));
        body.addView(optionRow("plus", ui.t("Save to a new project", "حفظ في مشروع جديد"),
                ui.t("Create a separate project without changing this one.", "أنشئ مشروعًا مستقلًا دون تعديل المشروع الحالي."), v -> {
                    d[0].dismiss(); drawingSettings(r, file, projectId, DrawingDestination.NEW, format);
                }));
        body.addView(ui.label(ui.t("Drawing settings", "إعدادات الرسم"),14,ui.text,true),ui.lp(-1,-2,0,8,0,1));
        body.addView(ui.label(ui.t("Choose file units and the coordinate system before viewing or saving. Layers and points-only import are still available.",
                "وحدة الملف ونظام الإحداثيات قبل العرض أو الحفظ. تبقى خيارات الطبقات واستيراد النقاط فقط متاحة."),12,ui.sub,false),ui.lp(-1,-2,0,1,0,4));
        if (skipped > 0) body.addView(ui.label(ui.t("Unsupported drawing objects: ", "كائنات رسم غير مدعومة: ") + skipped,12,ui.sub,false));
        body.addView(textButton(ui.t("Cancel", "إلغاء"), v -> d[0].dismiss()));
        String title = format == DrawingFormat.DXF ? ui.t("Open DXF", "فتح DXF")
                : format == DrawingFormat.DWG ? ui.t("Open DWG", "فتح DWG") : ui.t("Open SurPad project", "فتح مشروع SurPad");
        d[0] = sheet(title, "\u2066" + file + "\u2069 · " + kb, body, null, null);   // the file name keeps its own direction (Basem, Jan 2)
    }

    private void drawingSettings(Importer.Result r, String file, String projectId, DrawingDestination dest, DrawingFormat format) {
        final boolean[] feet={false}, points={false};
        final Crs[] crs={Crs.fromKey(store.crsKey())};
        final LinearLayout body=ui.vbox(); final Dialog[] d=new Dialog[1];
        final Runnable[] paint=new Runnable[1];
        paint[0]=()->{
            body.removeAllViews();
            body.addView(valueRow(ui.t("Units in the file", "وحدة الملف"), feet[0] ? ui.t("Feet (converted to metres)", "قدم (يُحوَّل إلى متر)") : ui.t("Metres", "متر"), v -> unitsChooser(feet, paint[0])));
            body.addView(valueRow(ui.t("Coordinate system", "نظام الإحداثيات"), crs[0].label, v -> crsSheet(ui.t("Coordinate system of this file", "نظام إحداثيات الملف"), crs[0].key, c -> { crs[0]=c; paint[0].run(); })));
            if (!r.points.isEmpty() && dest != DrawingDestination.VIEW) body.addView(switchRow(ui.t("Points only", "النقاط فقط"),ui.t("Leave drawings and annotations out.","لا تشمل الخطوط أو التعليقات."),points[0],()->{points[0]=!points[0];paint[0].run();}));
            Button next=ui.button(ui.t("Next", "التالي"),true);
            next.setOnClickListener(v->{
                if (feet[0] && crs[0].geographic) { toast(ui.t("Feet require a projected coordinate system.", "تتطلب وحدة القدم نظام إحداثيات مسقطًا.")); return; }
                if (dest==DrawingDestination.CURRENT && !sameImportProject(projectId)) { d[0].dismiss(); return; }
                d[0].dismiss();
                Importer.Result content=points[0]?PointsImport.pointsOnly(r):r;
                pickImportLayers(content,file,true, layers -> finishDrawingChoice(content, file, projectId, dest, crs[0], feet[0], layers, format));
            });
            body.addView(next,ui.lp(-1,-2,0,6,0,0));
            body.addView(textButton(ui.t("Cancel", "إلغاء"),v->d[0].dismiss()));
        };
        paint[0].run();d[0]=sheet(ui.t("Drawing settings", "إعدادات الرسم"),file,body,null,null);
    }

    private void finishDrawingChoice(Importer.Result source, String file, String projectId, DrawingDestination dest, Crs crs, boolean feet, Set<String> layers, DrawingFormat format) {
        if (dest==DrawingDestination.CURRENT && !sameImportProject(projectId)) return;
        Importer.Result r=CadImportData.dwgSelection(source,layers,feet ? PointsImport.FOOT : 1);
        if(drawingEmpty(r)) { toast(dest==DrawingDestination.VIEW?ui.t("No visible elements in the selected layers","لا توجد عناصر للعرض في الطبقات المحددة"):
                ui.t("Nothing to import in the selected layers", "لا يوجد ما يُستورد في الطبقات المحددة")); return; }
        if(dest==DrawingDestination.CURRENT) {
            // Preserve the existing original-DXF association only for a complete in-app import.
            if (format == DrawingFormat.DXF && layers == null) r.originalUri = source.originalUri;
            if (format == DrawingFormat.PD && pdSourcePath != null) rememberPdSource(store.currentId(), pdSourcePath, pdSourceName);
            finishImportChecked(r,file,null,crs); return;
        }
        if(dest==DrawingDestination.NEW) { nameDrawingProject(file,r,crs,format); return; }
        new Thread(()->{
            try {
                Store drawing=store.detachedDrawing(file,crs);
                CadImportData.populate(drawing,r,file,null,crs,false);
                CadPreviewData preview=new CadPreviewData(drawing,file,format==DrawingFormat.DXF?"dxf-preview-map":"dwg-preview-map",feet);
                runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()) kmzViewer.openDrawing(preview);});
            } catch(RuntimeException ex){
                runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())toast(ui.t("Could not open this drawing for viewing","تعذر فتح الرسم للعرض"));});
            }
        },"cad-view-prep").start();
    }

    private void nameDrawingProject(String file, Importer.Result r, Crs crs, DrawingFormat format) {
        LinearLayout body=ui.vbox(); final Dialog[] d=new Dialog[1];
        body.addView(ui.label(ui.t("The current project stays open and unchanged.", "يبقى المشروع الحالي مفتوحًا دون تغيير."),13,ui.sub,false));
        EditText name=edit(ui.t("Project name", "اسم المشروع"),false);
        name.setSingleLine(true);name.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(180)});
        String proposed=KmzViewLibrary.label(file.replaceFirst(format == DrawingFormat.DXF ? "(?i)\\.dxf$" : "(?i)\\.dwg$", ""));
        name.setText(proposed.isEmpty()?ui.t("New project", "مشروع جديد"):proposed);
        body.addView(name,ui.lp(-1,-2,0,10,0,8));
        Button save=ui.button(ui.t("Save project", "حفظ المشروع"),true);body.addView(save,ui.lp(-1,-2,0,6,0,0));
        TextView cancel=textButton(ui.t("Cancel", "إلغاء"),v->d[0].dismiss());body.addView(cancel);
        save.setOnClickListener(v->{
            String entered=KmzViewLibrary.label(name.getText().toString());
            if(entered.isEmpty()){name.setError(ui.t("Enter a project name", "أدخل اسم المشروع"));return;}
            save.setEnabled(false);cancel.setEnabled(false);d[0].setCancelable(false);
            new Thread(()->{
                String made=null;
                try {
                    Store drawing=store.detachedDrawing(entered,crs);
                    CadImportData.populate(drawing,r,file,null,crs,false);
                    made=drawing.saveDetachedDrawing();
                } catch(Exception e){made=null;}
                final String newId=made;
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed()||!d[0].isShowing())return;
                    if(newId!=null){d[0].dismiss();openImportedProject(newId,entered);}
                    else {save.setEnabled(true);cancel.setEnabled(true);d[0].setCancelable(true);toast(ui.t("Could not save the drawing as a new project", "تعذر حفظ الرسم في مشروع جديد"));}
                });
            },"cad-new-project").start();
        });
        d[0]=sheet(ui.t("Save to a new project", "حفظ في مشروع جديد"),file,body,null,null);
    }

    /** After a file was imported into a new project, open that project on the map, fitted to its content (Basem, Dec 28). */
    private void openImportedProject(String id, String name) {
        if (pdSourcePath != null) rememberPdSource(id, pdSourcePath, pdSourceName);   // a project made from a SurPad file keeps its link
        if (store.switchTo(id)) {
            afterProjectChange();
            if (tab != 0) showTab(0);
            toast(ui.t("Saved and opened: ", "تم الحفظ وفتح المشروع: ") + name);
        } else {
            toast(ui.t("Saved in Projects: ", "تم الحفظ في المشاريع: ") + name);
        }
    }

    private long lastSaveWarn;
    private void problemNotice(String k) {
        if (isFinishing()) return;
        if ("bad".equals(k)) ui.dlg(this).setTitle(ui.t("A project file could not be read", "تعذرت قراءة ملف مشروع")).setView(ui.msg(ui.t("The file's saved contents could not be read. The app keeps the original until it can make a recovery copy. If a draft is available, it can still open.", "تعذرت قراءة محتوى الملف المحفوظ. يحتفظ التطبيق بالأصل لحد ما يقدر يعمل نسخة استرداد. لو فيه مسودة، ممكن تفتح."))).setPositiveButton(ui.t("OK", "حسنًا"), null).show();
        else if (System.currentTimeMillis() - lastSaveWarn > 20000) { lastSaveWarn = System.currentTimeMillis(); toast(ui.t("Could not save your changes. Check the free storage space on the phone.", "تعذر حفظ تعديلاتك. تحقق من المساحة الفارغة في الهاتف.")); }
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    TextView chipView(String label, boolean on, View.OnClickListener cb) {
        TextView t = ui.label(label, 13, on ? ui.onPrimary : ui.primaryInk, false);
        t.setBackground(on ? ui.round(ui.primary, 16) : ui.round(ui.chip, 16));
        t.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMarginEnd(ui.dp(6)); lp.topMargin = ui.dp(4); lp.bottomMargin = ui.dp(8); t.setLayoutParams(lp);
        t.setOnClickListener(cb);
        return t;
    }

    /** Import points from a text/CSV file with a column mapping. */
    private void pointsDialog(String text, String name) {
        final PointsImport[] pi = {PointsImport.parse(text, PointsImport.detectDelimiter(text))};
        final boolean[] feet = {false}; final boolean[] auto = {true}; final boolean[] adv = {false};
        final String[] crsKey = {store.crsKey()};
        final LinearLayout body = ui.vbox();
        final Dialog[] dlg = new Dialog[1];
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            body.removeAllViews();
            PointsImport p = pi[0];
            PointsImport.Result res = p.build(feet[0] ? PointsImport.FOOT : 1);
            body.addView(ui.label(res.points.size() + ui.t(" points found", " نقطة تم العثور عليها") + (res.skipped > 0 ? " \u00B7 " + res.skipped + (res.skipped == 1 ? ui.t(" row skipped", " صف متخطى") : ui.t(" rows skipped", " صفوف متخطاة")) : ""), 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 8));
            int codeCount = 0; for (Importer.Pt pt : res.points) if (pt.code != null && !pt.code.isEmpty()) codeCount++;
            if (codeCount > 0) body.addView(ui.label(ui.t("Points with code: ", "نقاط لها كود: ") + codeCount, 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 4));
            // preview: first 3 rows, columns titled by role (tap a title to change it)
            String[] rn = {ui.t("Ignore", "تجاهل"), ui.t("Name", "الاسم"), "E", "N", ui.t("Height", "الارتفاع"), ui.t("Code", "كود")};
            TableLayout tl = new TableLayout(this); tl.setPadding(0, 0, 0, ui.dp(8)); tl.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
            TableRow hr = new TableRow(this);
            for (int c = 0; c < p.cols; c++) {
                final int ci = c;
                TextView h = ui.label(rn[p.roles[c]] + " \u25BE", 12, ui.primaryInk, true); h.setPadding(ui.dp(4), ui.dp(4), ui.dp(5), ui.dp(4)); h.setSingleLine(true);
                h.setOnClickListener(v -> ui.dlg(this).setItems(rn, (d2, w) -> { p.roles[ci] = w; draw[0].run(); }).show());
                hr.addView(h);
            }
            tl.addView(hr);
            for (int r = p.header ? 1 : 0, shown = 0; r < p.rows.size() && shown < 3; r++, shown++) {
                TableRow tr = new TableRow(this); String[] row = p.rows.get(r);
                for (int c = 0; c < p.cols; c++) { TextView cell = ui.label(c < row.length ? row[c] : "", 13, ui.text, false); cell.setPadding(ui.dp(4), ui.dp(5), ui.dp(5), ui.dp(5)); cell.setSingleLine(true); cell.setTextDirection(View.TEXT_DIRECTION_LTR); tr.addView(cell); }
                tl.addView(tr);
            }
            HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(true); hs.setScrollbarFadingEnabled(false); hs.addView(tl); body.addView(hs);
            TextView hint = ui.label(ui.t("Swipe the table to see all columns.", "اسحب الجدول لرؤية كل الأعمدة."), 11, ui.sub, false);
            hint.setVisibility(View.GONE); body.addView(hint);
            hs.addOnLayoutChangeListener((v, l, top, r, bottom, ol, ot, or, ob) ->
                    hint.setVisibility(tl.getMeasuredWidth() > r - l ? View.VISIBLE : View.GONE));
            body.addView(valueRow(ui.t("Coordinate system", "نظام الإحداثيات"), Crs.fromKey(crsKey[0]).label, v -> crsSheet(ui.t("Coordinate system of this file", "نظام إحداثيات الملف"), crsKey[0], c -> { crsKey[0] = c.key; draw[0].run(); })));
            body.addView(valueRow(ui.t("Units", "الوحدة"), feet[0] ? ui.t("Feet (converted to metres)", "قدم (يتحول إلى متر)") : ui.t("Metres", "متر"), v -> unitsChooser(feet, draw[0])));
            TextView at = ui.label((adv[0] ? "\u25B4 " : "\u25BE ") + ui.t("Advanced: columns, separator, header", "متقدم: الأعمدة، الفاصل، العناوين"), 13, ui.primaryInk, false); at.setPadding(0, ui.dp(6), 0, ui.dp(10));
            at.setOnClickListener(v -> { adv[0] = !adv[0]; draw[0].run(); }); body.addView(at);
            if (adv[0]) {
                body.addView(ui.label(ui.t("Separator", "الفاصل"), 12, ui.sub, false));
                LinearLayout r1 = ui.hbox();
                String[] dl = {",", ";", "\t", " "}; String[] dn = {ui.t("Comma", "فاصلة"), ";", ui.t("Tab", "تاب"), ui.t("Space", "مسافة")};
                String det = PointsImport.detectDelimiter(text);
                for (int i = 0; i < dl.length; i++) { final String d = dl[i]; r1.addView(chipView((auto[0] && d.equals(det) ? ui.t("Auto: ", "تلقائي: ") : "") + dn[i], d.equals(p.delimiter), v -> { auto[0] = d.equals(det); pi[0] = PointsImport.parse(text, d); draw[0].run(); })); }
                body.addView(r1);
                LinearLayout r2 = ui.hbox();
                r2.addView(chipView(ui.t("First row is a header", "الصف الأول عناوين"), p.header, v -> { p.header = !p.header; draw[0].run(); }));
                body.addView(r2);
                body.addView(ui.label(ui.t("Wrong column? Tap its title in the table.", "عمود غلط؟ اضغط على عنوانه في الجدول."), 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 10));
            }
            Button go = ui.button(ui.t("Import ", "استيراد ") + res.points.size() + ui.t(" points", " نقطة"), true); go.setEnabled(!res.points.isEmpty());
            go.setOnClickListener(v -> {
                dlg[0].dismiss();
                Importer.Result r = new Importer.Result(); r.points.addAll(res.points); r.skipped = res.skipped;
                pointsDestinationSheet(r, name, Crs.fromKey(crsKey[0]));   // the same three choices a drawing gets (Basem, Dec 28)
            });
            body.addView(go, ui.lp(-1, ui.dp(50), 0, 4, 0, 0));
            body.addView(textButton(ui.t("Cancel", "إلغاء"), v -> dlg[0].dismiss()), new LinearLayout.LayoutParams(-1, -2));
        };
        draw[0].run();
        dlg[0] = sheet(name, null, body, null, null);
    }

    /** A points file gets the same choices as a drawing: view only, the current project, or a new project that opens. */
    private void pointsDestinationSheet(Importer.Result r, String file, Crs crs) {
        LinearLayout body = ui.vbox(); Dialog[] d = new Dialog[1];
        body.addView(ui.label(ui.t("Choose what to do with the points.", "اختر ما تريد فعله بالنقاط."), 13, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 8));
        body.addView(optionRow("eye", ui.t("View only", "عرض فقط"),
                ui.t("Show the points without adding them to any project.", "اعرض النقاط دون إضافتها إلى أي مشروع."), v -> {
                    d[0].dismiss(); previewPoints(r, file, crs);
                }));
        body.addView(optionRow("layers", ui.t("Import to current project", "استيراد إلى المشروع الحالي"),
                ui.t("Add the points to the open project.", "أضف النقاط إلى المشروع المفتوح."), v -> {
                    d[0].dismiss(); finishImportChecked(r, file, null, crs);
                }));
        body.addView(optionRow("plus", ui.t("Save to a new project", "حفظ في مشروع جديد"),
                ui.t("Create a separate project and open it.", "أنشئ مشروعًا مستقلًا وافتحه."), v -> {
                    d[0].dismiss(); namePointsProject(r, file, crs);
                }));
        body.addView(textButton(ui.t("Cancel", "إلغاء"), v -> d[0].dismiss()));
        d[0] = sheet(ui.t("Import points", "استيراد نقاط"), file, body, null, null);
    }

    /** The file's points in a detached drawing, so they can be shown without touching any project. */
    private static void addPointsTo(Store drawing, Importer.Result r, Crs crs) {
        for (Importer.Pt p : r.points) {
            Store.SPoint s = new Store.SPoint();
            s.name = p.name; s.e = p.e; s.n = p.n; s.z = p.z; s.hasZ = p.hz; s.crs = crs.key; s.zs = "file";
            s.layer = p.layer == null ? "" : p.layer; s.code = p.code == null ? "" : p.code;
            drawing.points.add(s);
        }
    }

    private void previewPoints(Importer.Result r, String file, Crs crs) {
        new Thread(() -> {
            try {
                Store drawing = store.detachedDrawing(file, crs);
                addPointsTo(drawing, r, crs);
                CadPreviewData preview = new CadPreviewData(drawing, file, "points-preview-map", false);
                runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) kmzViewer.openDrawing(preview); });
            } catch (RuntimeException ex) {
                runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) toast(ui.t("Could not open these points for viewing", "تعذر فتح النقاط للعرض")); });
            }
        }, "points-view-prep").start();
    }

    private void namePointsProject(Importer.Result r, String file, Crs crs) {
        LinearLayout body = ui.vbox(); final Dialog[] d = new Dialog[1];
        body.addView(ui.label(ui.t("The current project stays open and unchanged.", "يبقى المشروع الحالي مفتوحًا دون تغيير."), 13, ui.sub, false));
        EditText name = edit(ui.t("Project name", "اسم المشروع"), false);
        name.setSingleLine(true); name.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(180)});
        String proposed = KmzViewLibrary.label(file.replaceFirst("(?i)\\.(csv|txt|asc|pts|gsi|sdr|dat)$", ""));
        name.setText(proposed.isEmpty() ? ui.t("New project", "مشروع جديد") : proposed);
        body.addView(name, ui.lp(-1, -2, 0, 10, 0, 8));
        Button save = ui.button(ui.t("Save project", "حفظ المشروع"), true); body.addView(save, ui.lp(-1, -2, 0, 6, 0, 0));
        TextView cancel = textButton(ui.t("Cancel", "إلغاء"), v -> d[0].dismiss()); body.addView(cancel);
        save.setOnClickListener(v -> {
            String entered = KmzViewLibrary.label(name.getText().toString());
            if (entered.isEmpty()) { name.setError(ui.t("Enter a project name", "أدخل اسم المشروع")); return; }
            save.setEnabled(false); cancel.setEnabled(false); d[0].setCancelable(false);
            new Thread(() -> {
                String made = null;
                try { Store drawing = store.detachedDrawing(entered, crs); addPointsTo(drawing, r, crs); made = drawing.saveDetachedDrawing(); }
                catch (Exception e) { made = null; }
                final String newId = made;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !d[0].isShowing()) return;
                    if (newId != null) { d[0].dismiss(); openImportedProject(newId, entered); }
                    else { save.setEnabled(true); cancel.setEnabled(true); d[0].setCancelable(true); toast(ui.t("Could not save the points as a new project", "تعذر حفظ النقاط في مشروع جديد")); }
                });
            }, "points-new-project").start();
        });
        d[0] = sheet(ui.t("Save to a new project", "حفظ في مشروع جديد"), file, body, null, null);
    }

    private void chooseLayers(Importer.Result r, String name) {
        pickImportLayers(r, name, false, chosen -> chooseCrsFor(r, name, chosen));
    }

    private void pickImportLayers(Importer.Result r, String name, boolean dwg, java.util.function.Consumer<Set<String>> done) {
        Map<String, int[]> layers = new TreeMap<>();
        for (Importer.Pt p : r.points) layers.computeIfAbsent(p.layer, k -> new int[3])[0]++;
        for (Importer.Line l : r.lines) layers.computeIfAbsent(l.layer, k -> new int[3])[1]++;
        if (dwg) {
            for (Importer.Txt t : r.texts) layers.computeIfAbsent(t.layer, k -> new int[3])[2]++;
            for (Importer.Ins t : r.inserts) layers.computeIfAbsent(t.layer, k -> new int[3])[2]++;
        }
        if (layers.size() <= 1) { done.accept(null); return; }
        final String[] keys = layers.keySet().toArray(new String[0]); final boolean[] on = new boolean[keys.length]; Arrays.fill(on, true);
        LinearLayout body = ui.vbox(); Dialog[] h = new Dialog[1]; TextView[] subTv = new TextView[1];
        Runnable[] upd = new Runnable[1];
        for (int i = 0; i < keys.length; i++) {
            final int k = i; int[] c = layers.get(keys[i]);
            LinearLayout row = ui.hbox(); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(ui.dp(14), ui.dp(11), ui.dp(14), ui.dp(11)); row.setBackground(ui.round(ui.chip, 14));
            CheckBoxView cb = new CheckBoxView(this, ui.primary, ui.sub, Color.WHITE, ui.dp(5), ui.dp(2));
            LinearLayout t = ui.vbox(); t.setPaddingRelative(ui.dp(12), 0, ui.dp(8), 0);
            t.addView(ui.label(keys[i].isEmpty() ? "-" : keys[i], 15, ui.text, true));
            t.addView(ui.label(c[0] + " " + ui.t("points", "نقطة") + " · " + c[1] + " " + ui.t("lines", "خط") + (dwg && c[2] > 0 ? " · " + c[2] + ui.t(" other", " أخرى") : ""), 12, ui.sub, false));
            row.addView(cb, new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22))); row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            Runnable paint = () -> cb.setChecked(on[k]);
            paint.run();
            row.setOnClickListener(v -> { on[k] = !on[k]; paint.run(); if (upd[0] != null) upd[0].run(); });
            row.setLayoutParams(ui.lp(-1, -2, 0, 0, 0, 8)); body.addView(row);
        }
        Button next = ui.button(ui.t("Next", "التالي"), true);
        upd[0] = () -> { int n = 0; for (boolean x : on) if (x) n++; next.setEnabled(n > 0); next.setAlpha(n > 0 ? 1f : 0.4f); };
        next.setOnClickListener(v -> { h[0].dismiss(); Set<String> sel = new HashSet<>(); for (int i = 0; i < keys.length; i++) if (on[i]) sel.add(keys[i]); done.accept(sel.size() == keys.length ? null : sel); });
        LinearLayout wrap = ui.vbox(); wrap.addView(body); wrap.addView(next, ui.lp(-1, -2, 0, 6, 0, 0));
        wrap.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        TextView cancel = textButton(ui.t("Cancel", "إلغاء"), v -> h[0].dismiss()); wrap.addView(cancel);
        h[0] = sheet(dwg ? ui.t("Drawing layers", "طبقات الرسم") : ui.t("Layers to import", "الطبقات المراد استيرادها"), name, wrap, null, null);
        upd[0].run();
    }


    private void customCrs(CrsCb cb) {
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        EditText l0 = edit(ui.t("Central meridian (deg)", "خط الطول المركزي (درجة)"), true), k0 = edit(ui.t("Scale factor (e.g. 0.9996)", "معامل المقياس (مثل 0.9996)"), true),
                fe = edit(ui.t("False easting (m)", "الإزاحة الشرقية (م)"), true), fn = edit(ui.t("False northing (m)", "الإزاحة الشمالية (م)"), true);
        k0.setText("0.9996"); fe.setText("500000"); fn.setText("0");
        box.addView(ui.label(ui.t("Transverse Mercator on WGS84. Use for systems such as Aramco zones when you know their parameters.", "مسقط ميركاتور المستعرض على WGS84. استخدمه لأنظمة مثل أرامكو إذا كنت تعرف معاملاتها."), 12, ui.sub, false));
        box.addView(l0); box.addView(k0); box.addView(fe); box.addView(fn);
        ui.dlg(this).setTitle(ui.t("Custom system", "نظام مخصص")).setView(box)
                .setPositiveButton(ui.t("OK", "حسنًا"), (d, w) -> {
                    try {
                        double meridian = SurveyInput.finite(l0.getText().toString()), scale = SurveyInput.finite(k0.getText().toString());
                        if (Math.abs(meridian) > 180 || scale <= 0) throw new NumberFormatException();
                        cb.on(Crs.custom(meridian, scale, SurveyInput.finite(fe.getText().toString()), SurveyInput.finite(fn.getText().toString())));
                    }
                    catch (Exception ex) { Toast.makeText(this, ui.t("Invalid values", "قيم غير صحيحة"), Toast.LENGTH_LONG).show(); }
                }).setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
    }

    /** Gate before finishImport: when imported numeric point names collide with existing ones, ask first (approved mockup, Dec 8). */
    private void finishImportChecked(Importer.Result r, String name, Set<String> layers, Crs crs) {
        final String confirmProject = store.currentId();
        Set<Integer> ex = ImportDup.existingNums(store.points);
        Importer.Result selectedPoints = new Importer.Result();
        for (Importer.Pt p : r.points) if (layers == null || layers.contains(p.layer)) selectedPoints.points.add(p);
        int coll = ImportDup.collisionCount(selectedPoints, ex);
        if (coll == 0) { finishImport(r, name, layers, crs, false, 0, 0, 0); return; }
        int total = ImportDup.numericCount(selectedPoints);
        int max = ImportDup.maxNum(store.points);
        int next = max == Integer.MAX_VALUE ? -1 : max + 1;
        boolean canContinue = ImportDup.validRange(next, total);
        final int[] choice = {canContinue ? 0 : 1};
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(ui.dp(24), ui.dp(8), ui.dp(24), 0);
        box.addView(ui.label(String.format(Locale.US, ui.t("The file has %d points whose numbers already exist in this project.", "الملف يحتوي على %d نقطة بأرقام موجودة مسبقًا في هذا المشروع."), coll), 14, ui.sub, false), ui.lp(-1, -2, 0, 4, 0, 12));
        android.widget.RadioGroup rg = new android.widget.RadioGroup(this); rg.setOrientation(android.widget.RadioGroup.VERTICAL);
        android.widget.RadioButton r1 = dupRadio(ui.t("Continue numbering from " + next, "متابعة الترقيم من " + next), ui.t("Imported points get new numbers after the last used number.", "النقاط المستوردة تأخذ أرقامًا جديدة بعد آخر رقم مستخدم."), ui.text, ui.sub);
        android.widget.RadioButton r2 = dupRadio(ui.t("Start from a number I choose", "البدء من رقم أحدده"), ui.t("Type the number the imported points start from.", "اكتب الرقم الذي يبدأ عنده ترقيم النقاط المستوردة."), ui.text, ui.sub);
        android.widget.RadioButton r3 = dupRadio(ui.t("Replace the existing points", "استبدال النقاط الموجودة"), ui.t("Existing points with the same number are deleted and replaced by the imported ones. This cannot be undone after the project is closed.", "تحذف النقاط الحالية التي تحمل الرقم نفسه وتحل محلها المستوردة. لا يمكن التراجع بعد إغلاق المشروع."), 0xFFC83C3C, 0xFFC83C3C);
        rg.addView(r1); rg.addView(r2); rg.addView(r3);
        if (canContinue) r1.setChecked(true); else { r1.setVisibility(View.GONE); r2.setChecked(true); }
        android.widget.EditText from = new android.widget.EditText(this);
        from.setInputType(android.text.InputType.TYPE_CLASS_NUMBER); from.setHint("200"); from.setVisibility(canContinue ? View.GONE : View.VISIBLE);
        from.setBackground(ui.round(ui.card, 12)); from.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8)); from.setTextColor(ui.text); from.setHintTextColor(ui.sub);
        TextView err = ui.label("", 13, 0xFFC83C3C, false); err.setVisibility(View.GONE);
        rg.setOnCheckedChangeListener((g, id) -> { choice[0] = id == r2.getId() ? 1 : id == r3.getId() ? 2 : 0; from.setVisibility(choice[0] == 1 ? View.VISIBLE : View.GONE); err.setVisibility(View.GONE); });
        box.addView(rg, ui.lp(-1, -2, 0, 4, 0, 4));
        box.addView(from, ui.lp(-1, -2, ui.dp(36), 4, 0, 4));
        box.addView(err, ui.lp(-1, -2, ui.dp(36), 2, 0, 4));
        box.addView(ui.label(ui.t("Non-numeric names stay unchanged.", "الأسماء غير الرقمية تبقى كما هي."), 12, ui.sub, false), ui.lp(-1, -2, 0, 8, 0, 4));
        android.app.AlertDialog dlg = ui.dlg(this).setTitle(ui.t("Duplicate numbers", "أرقام مكررة")).setView(box)
                .setPositiveButton(ui.t("Import", "استيراد"), null)
                .setNegativeButton(ui.t("Cancel", "إلغاء"), null).show();
        dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!sameImportProject(confirmProject)) { dlg.dismiss(); return; }
            if (choice[0] == 2) { finishImport(r, name, layers, crs, true, 0, 0, 0); dlg.dismiss(); return; }
            int start = next;
            if (choice[0] == 1) {
                String t = from.getText().toString().trim();
                try { start = Integer.parseInt(t); } catch (Exception e2) { start = 0; }
                if (start < 1) { err.setText(ui.t("Enter a whole number above zero.", "أدخل رقمًا صحيحًا أكبر من صفر.")); err.setVisibility(View.VISIBLE); return; }
                if (ImportDup.rangeCollides(start, total, ex)) { err.setText(ui.t("This range still overlaps existing numbers; choose another start.", "ما زال هذا النطاق يتداخل مع أرقام موجودة؛ اختر رقمًا آخر.")); err.setVisibility(View.VISIBLE); return; }
            }
            int n = ImportDup.renumber(selectedPoints.points, start);
            finishImport(r, name, layers, crs, false, start, n, 0); dlg.dismiss();
        });
    }

    /** Import result, one fact per row: filename, counts, renumber/replace/skipped, and the location check on its own LTR lines (approved layout, Dec 8). */
    private View importSummaryView(String name, int np, int nl, int nt, int renumStart, int renumCount, int replaced, int skipped) {
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(22), ui.dp(6), ui.dp(22), ui.dp(4));
        box.addView(ui.label(ui.t("File", "الملف"), 12, ui.sub, false), ui.lp(-1, -2, 0, 4, 0, 2));
        TextView fn = ui.label(name, 15, ui.text, true); fn.setTextDirection(View.TEXT_DIRECTION_LTR);
        box.addView(fn, ui.lp(-1, -2, 0, 0, 0, 8));
        box.addView(ui.divider());
        box.addView(sumRow(ui.t("Points", "النقاط"), String.valueOf(np)));
        box.addView(sumRow(ui.t("Lines", "الخطوط"), String.valueOf(nl)));
        box.addView(sumRow(ui.t("Texts", "النصوص"), String.valueOf(nt)));
        if (renumCount > 0) box.addView(sumRow(ui.t("Renumbered (start " + renumStart + ")", "رُقِّمت من جديد (البداية " + ui.iso(String.valueOf(renumStart)) + ")"), String.valueOf(renumCount)));
        if (replaced > 0) box.addView(sumRow(ui.t("Replaced", "استُبدلت"), String.valueOf(replaced)));
        if (skipped > 0) box.addView(sumRow(ui.t("Skipped", "تم تخطي"), String.valueOf(skipped)));
        if (np > 0) {
            double[] ll = store.points.get(store.points.size() - 1).latLon();
            box.addView(ui.divider());
            box.addView(ui.label(ui.t("Check: last point is at", "تحقق: آخر نقطة عند"), 12, ui.sub, false), ui.lp(-1, -2, 0, 8, 0, 2));
            TextView co = ui.label(String.format(Locale.US, "%.5f, %.5f", ll[0], ll[1]), 14, ui.text, false); co.setTextDirection(View.TEXT_DIRECTION_LTR);
            box.addView(co, ui.lp(-1, -2, 0, 0, 0, 2));
            box.addView(ui.label(ui.t("Wrong place? Re-import with another system.", "إن كان المكان خطأ أعد الاستيراد بنظام آخر."), 12, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 4));
        }
        return box;
    }

    private View sumRow(String label, String val) {
        LinearLayout row = ui.hbox();
        LinearLayout.LayoutParams lw = new LinearLayout.LayoutParams(0, -2, 1f); row.addView(ui.label(label, 15, ui.text, false), lw);
        row.addView(ui.label(ui.iso(val), 15, ui.primaryInk, true), ui.lp(-2, -2, 0, 6, 0, 6));
        return row;
    }

    private android.widget.RadioButton dupRadio(String title, String sub, int titleColor, int subColor) {
        android.widget.RadioButton rb = new android.widget.RadioButton(this);
        android.text.SpannableString ss = new android.text.SpannableString(title + "\n" + sub);
        ss.setSpan(new android.text.style.ForegroundColorSpan(titleColor), 0, title.length(), 0);
        ss.setSpan(new android.text.style.TextAppearanceSpan(null, 0, (int) (16 * getResources().getDisplayMetrics().scaledDensity), null, null), 0, title.length(), 0);
        ss.setSpan(new android.text.style.ForegroundColorSpan(subColor), title.length() + 1, ss.length(), 0);
        ss.setSpan(new android.text.style.TextAppearanceSpan(null, 0, (int) (13 * getResources().getDisplayMetrics().scaledDensity), null, null), title.length() + 1, ss.length(), 0);
        rb.setText(ss); rb.setPadding(ui.dp(8), ui.dp(10), ui.dp(8), ui.dp(10));
        return rb;
    }

    private void finishImport(Importer.Result r, String name, Set<String> layers, Crs crs) { finishImport(r, name, layers, crs, false, 0, 0, 0); }

    private void finishImport(Importer.Result r, String name, Set<String> layers, Crs crs, boolean replace, int renumStart, int renumCount, int replaced0) {
        store.pushUndo();
        CadImportData.Counts counts = CadImportData.populate(store, r, name, layers, crs, replace);
        if (counts.replaced > 0) selected = -1;
        store.edited(); fitted = false; afterEdit();
        ui.dlg(this).setTitle(ui.t("Import complete", "تم الاستيراد"))
            .setView(importSummaryView(name, counts.points, counts.lines, counts.texts, renumStart, renumCount, counts.replaced, counts.bad + r.skipped))
            .setPositiveButton(ui.t("OK", "حسنًا"), null).show();
    }

    // ------------------------------------------------------------ guide (compass page)
    private View buildGuide() {
        LinearLayout root = ui.vbox(); root.setBackgroundColor(ui.bg);
        LinearLayout col = ui.vbox(); col.setGravity(Gravity.CENTER_HORIZONTAL);
        ScrollView sv=new ScrollView(this) {
            @Override protected void onMeasure(int widthSpec,int heightSpec){
                super.onMeasure(widthSpec,heightSpec);
                if(stakeView==null||stakeView.getParent()!=col)return;
                // Reclaim some dial space first on short screens; keep text at the chosen font scale.
                // At extreme sizes the content still scrolls, while both actions remain reachable.
                ViewGroup.LayoutParams dial=stakeView.getLayoutParams();
                int other=col.getMeasuredHeight()-stakeView.getMeasuredHeight();
                int size=Math.max(ui.dp(132),Math.min(ui.dp(230),Math.min(getMeasuredWidth()-ui.dp(36),getMeasuredHeight()-other)));
                if(dial.width!=size||dial.height!=size){dial.width=size;dial.height=size;stakeView.forceLayout();col.forceLayout();super.onMeasure(widthSpec,heightSpec);}
            }
        };
        sv.addView(col);
        LinearLayout top = ui.hbox(); top.setPadding(ui.dp(14), ui.dp(28), ui.dp(14), 0);
        FrameLayout back = fab("x", false, 40, v -> setGuiding(false));
        top.addView(back, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
        stakeName = ui.label("", 17, ui.text, true); stakeName.setPaddingRelative(ui.dp(12), 0, 0, 0);
        top.addView(stakeName, new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(top, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout tg = segmented(new String[]{ui.t("Compass", "بوصلة"), ui.t("Map", "خريطة")}, 0, i -> { if (i == 1) { guideMap = true; applyMode(); updateGuide(); map.invalidate(); focusSelected(); } });
        col.addView(tg, ui.lp(-2, -2, 0, 12, 0, 0));
        stakeView = new StakeView(this); stakeView.setColors(ui.primary, ui.sub);
        col.addView(stakeView, new LinearLayout.LayoutParams(ui.dp(230), ui.dp(230)));
        stakeDist = ui.label("", 46, ui.primaryInk, true); stakeDist.setGravity(Gravity.CENTER); stakeDist.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        col.addView(stakeDist, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout card = ui.cardBox(); stakeNE = ui.fitLine("", 15, ui.text); stakeTarget = ui.fitLine("", 13, ui.sub); stakeAcc = ui.label("", 13, ui.sub, false);
        card.addView(stakeNE); card.addView(stakeTarget); card.addView(stakeAcc); col.addView(card);   // stakeTarget: the point's own coordinate + elevation under the offset line (Basem, Dec 10)
        stakeMsg = ui.label("", 15, ui.sub, false); stakeMsg.setGravity(Gravity.CENTER); stakeMsg.setTextAlignment(View.TEXT_ALIGNMENT_CENTER); stakeMsg.setPadding(ui.dp(16), ui.dp(4), ui.dp(16), ui.dp(4));
        col.addView(stakeMsg, new LinearLayout.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        compassDirections=directionsButton("guide-compass-google-maps");
        LinearLayout.LayoutParams cd=ui.lp(ui.dp(152),ui.dp(44),0,0,0,0);cd.gravity=Gravity.END;cd.setMarginEnd(ui.dp(12));
        root.addView(compassDirections,cd);
        LinearLayout bar = ui.hbox(); bar.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(16)); bar.setBackgroundColor(ui.card);
        bar.addView(fab(ui.ar ? "next" : "prev", false, 48, v -> step(-1)), new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        Button done = ui.button(ui.t("Point done", "تمت النقطة"), true); done.setOnClickListener(v -> donePoint());
        bar.addView(done, ui.lp(0, ui.dp(48), 10, 0, 10, 0)); ((LinearLayout.LayoutParams) done.getLayoutParams()).weight = 1;
        bar.addView(fab(ui.ar ? "prev" : "next", false, 48, v -> step(1)), new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        return root;
    }

    private View directionsButton(String tag) {
        int ink=ui.dark?0xffb5d9fa:0xff2c6599;
        android.graphics.drawable.GradientDrawable outline=ui.round(ui.card,10);
        outline.setStroke(ui.dp(1),ui.dark?0xff677c8f:0xffc6d8e8);
        LinearLayout btn=new LinearLayout(this){
            @Override public CharSequence getAccessibilityClassName(){return Button.class.getName();}
        };
        btn.setGravity(Gravity.CENTER);btn.setLayoutDirection(ui.ar?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);
        btn.setPadding(ui.dp(8),0,ui.dp(8),0);
        btn.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x334c88c8),
                new android.graphics.drawable.InsetDrawable(outline,0,ui.dp(3),0,ui.dp(3)),null));
        Icon route=icon(ui.ar?"directions-rtl":"directions",16,ink);btn.addView(route,new LinearLayout.LayoutParams(ui.dp(16),ui.dp(16)));
        TextView label=ui.label(ui.t("Google Maps","خرائط جوجل"),13,ink,true);
        label.setSingleLine(true);label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if(Build.VERSION.SDK_INT>=26) label.setAutoSizeTextTypeUniformWithConfiguration(9,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.setMarginStart(ui.dp(6));btn.addView(label,lp);
        btn.setContentDescription(ui.t("Open directions to this point in Google Maps", "فتح الاتجاهات إلى هذه النقطة في خرائط جوجل"));
        btn.setTag(tag);btn.setFocusable(true);btn.setOnClickListener(v -> openCurrentPointDirections());return btn;
    }
    private void openCurrentPointDirections() {
        if(!guiding||selected<0||selected>=store.points.size())return;
        Uri destination=PointDirections.destination(store.points.get(selected));
        if(destination==null){Toast.makeText(this,ui.t("This point has no valid map coordinates", "لا تتوفر إحداثيات صالحة لهذه النقطة"),Toast.LENGTH_SHORT).show();return;}
        Intent directions=new Intent(Intent.ACTION_VIEW,destination).addCategory(Intent.CATEGORY_BROWSABLE);
        try {startActivity(new Intent(directions).setPackage("com.google.android.apps.maps"));return;} catch(ActivityNotFoundException|SecurityException ignored) {}
        try {startActivity(directions);} catch(ActivityNotFoundException|SecurityException ignored) {
            Toast.makeText(this,ui.t("No app can open these directions", "لا يوجد تطبيق يمكنه فتح هذه الاتجاهات"),Toast.LENGTH_SHORT).show();
        }
    }

    private void step(int d) {
        if (store.points.isEmpty()) return;
        int n = store.points.size();
        select(selected < 0 ? 0 : ((selected + d) % n + n) % n);
        if (guideMap) focusSelected();
    }

    private void donePoint() {
        refreshFieldSimulation();
        if(fieldBlocked()) { Toast.makeText(this,fieldMessage(),Toast.LENGTH_SHORT).show(); return; }
        if (selected < 0 || selected >= store.points.size()) return;
        store.points.get(selected).reached = true; store.saveView();
        if (guideMap) {   // Guide > Map Done = mark reached + close the guidance window, no auto-advance (Basem approved ✅ Dec 10)
            boolean anyLeft = false;
            for (Store.SPoint q : store.points) if (!q.reached) { anyLeft = true; break; }
            if (!anyLeft) Toast.makeText(this, ui.t("All points done", "تمت كل النقاط"), Toast.LENGTH_LONG).show();
            setGuiding(false);
            return;
        }
        int n = store.points.size(), next = -1;   // Compass "Point done": unchanged - advance to the next unreached point
        for (int k = 1; k <= n; k++) { int j = (selected + k) % n; if (!store.points.get(j).reached) { next = j; break; } }
        if (next < 0) { Toast.makeText(this, ui.t("All points done", "تمت كل النقاط"), Toast.LENGTH_LONG).show(); refreshAll(); return; }
        select(next); refreshPoints();
    }

    private void updateGuide() {
        if (stakeView == null) return;
        boolean has = selected >= 0 && selected < store.points.size();
        if(compassDirections!=null)compassDirections.setVisibility(has?View.VISIBLE:View.GONE);
        if(mapDirections!=null)mapDirections.setVisibility(has?View.VISIBLE:View.GONE);
        if (!has) {
            stakeName.setText(ui.t("No point selected", "لم يتم اختيار نقطة"));
            stakeDist.setText("--"); stakeNE.setText(""); stakeAcc.setText(""); if (stakeTarget != null) stakeTarget.setText("");
            stakeMsg.setText(ui.t("Pick a point on the map or in the list.", "اختر نقطة من الخريطة أو القائمة."));
            stakeView.set(heading, 0, false, false);
            if (mapGuideTitle != null) { mapGuideTitle.setText(""); mapDistChip.setText("--"); mapGuideInfo.setText(""); if (mapGuideTarget != null) mapGuideTarget.setText(""); }
            return;
        }
        Store.SPoint p = store.points.get(selected);
        String title = p.name + "  ·  " + (selected + 1) + "/" + store.points.size();
        stakeName.setText(title); mapGuideTitle.setText(p.name);
        if (loc == null || fieldBlocked()) {
            stakeDist.setText("--"); stakeNE.setText(fmtCoord(p)); if (stakeTarget != null) stakeTarget.setText("");
            String off = lm != null && lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? ui.t("GPS: waiting for a fix", "GPS: في انتظار الإشارة") : ui.t("GPS is off. Turn on location.", "الـGPS مغلق. شغّل الموقع.");
            if(fieldBlocked())off=fieldMessage();
            stakeAcc.setText(off); stakeMsg.setText(""); stakeView.set(heading, 0, false, false);
            mapDistChip.setText("--"); mapGuideInfo.setText(off); if (mapGuideTarget != null) mapGuideTarget.setText(fmtCoord(p)); return;
        }
        double[] d = distTo(p);
        boolean arrived = d[0] <= store.tolerance();
        stakeDist.setText(fmtDist(d[0])); mapDistChip.setText(fmtDist(d[0]));
        String ns = d[3] >= 0 ? ui.t("North", "شمالًا") : ui.t("South", "جنوبًا"), ew = d[2] >= 0 ? ui.t("East", "شرقًا") : ui.t("West", "غربًا");
        String u = ui.t("m", "م");
        stakeNE.setText(String.format(Locale.US, "%s %.1f %s · %s %.1f %s · %s %.0f°", ns, Math.abs(d[3]), u, ew, Math.abs(d[2]), u, ui.t("Bearing", "الاتجاه"), d[1]));   // one shrink-fit line (approved Dec 10)
        if (stakeTarget != null) stakeTarget.setText(fmtCoord(p));   // target coordinate + elevation always visible while staking (Basem, Dec 10)
        mapGuideInfo.setText(String.format(Locale.US, "%.0f° · %s %.1f %s · %s %.1f %s", d[1], ns, Math.abs(d[3]), u, ew, Math.abs(d[2]), u));   // approved v5 card: bearing, offsets (Dec 10)
        if (mapGuideTarget != null) mapGuideTarget.setText(fmtCoord(p));
        stakeAcc.setText(String.format(Locale.US, ui.t("GPS accuracy ± %.1f m", "دقة الـGPS ± %.1f م"), loc.getAccuracy()));
        stakeMsg.setText(arrived ? ui.t("You have arrived", "وصلت") : (loc.getAccuracy() > 8 ? ui.t("GPS accuracy is low. Wait in the open for a better fix.", "دقة الـGPS ضعيفة. انتظر في مكان مكشوف.") : ""));
        stakeMsg.setTextColor(arrived ? 0xFF2F9E44 : ui.sub);
        stakeView.set(hasHeading ? heading : 0, (float) d[1], true, arrived);
        if (arrived && !arrivedNotified) {
            arrivedNotified = true; p.reached = true; store.saveView();
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE); if (v != null) v.vibrate(400);
            Toast.makeText(this, ui.t("Arrived at ", "وصلت إلى ") + p.name, Toast.LENGTH_LONG).show();
        } else if (!arrived && d[0] > store.tolerance() * 3) arrivedNotified = false;
    }

    // ------------------------------------------------------------ tools tab
    private View buildTools() {
        LinearLayout root = ui.vbox(); ScrollView sv = new ScrollView(this); LinearLayout col = ui.vbox(); sv.addView(col);
        root.addView(title(ui.t("Tools", "الأدوات"), null), new LinearLayout.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout c = ui.cardBox(); col.addView(c);
        c.addView(toolRow("pin", ui.t("Export points", "تصدير النقاط"), ui.t("CSV, TXT, GSI or SDR, in the system you choose", "CSV أو TXT أو GSI أو SDR بالنظام الذي تختاره"), false, v -> exportFlow()));
        c.addView(ui.divider());
        c.addView(toolRow("layers", ui.t("Export CAD drawing", "تصدير رسم كاد"), ui.t("DXF or DWG", "DXF أو DWG"), false, v -> cadExportChoice()));
        c.addView(ui.divider());
        c.addView(toolRow("trav", ui.t("Traverse adjustment", "تصحيح الترافيرس"), ui.t("Close the loop and spread the error", "قفل الترافيرس وتوزيع الخطأ"), true, v -> new TraverseUi(this).open()));
        c.addView(ui.divider());
        c.addView(toolRow("swap", ui.t("Coordinate conversion", "تحويل الاحداثيات"), ui.t("Convert points between two systems", "تحويل النقاط بين نظامين"), true, v -> new ConvertUi(this).open()));
        c.addView(ui.divider());
        c.addView(toolRow("earth-volumes", ui.t("Cut and fill volumes", "كميات الحفر والردم"), ui.t("Compare two surfaces from points", "مقارنة سطحين من نقاط الرفع"), false, v -> { earthwork=new EarthworkUi(this);earthwork.open(); }));
        c.addView(ui.divider());
        c.addView(toolRow("grade", ui.t("Grade calculator", "حساب الميول"), ui.t("Station elevations along a constant grade", "مناسيب المحطات على ميل ثابت"), false, v -> { gradeUi = new GradeUi(this); gradeUi.open(); }));
        c.addView(ui.divider());
        c.addView(toolRow("magnet", ui.t("Snap settings", "إعدادات الالتقاط"), ui.t("Choose which targets the snap catches", "اختر ما يلتقطه المغناطيس"), true, v -> { if (cad != null) cad.snapSheet(); }));
        c.addView(ui.divider());
        c.addView(toolRow("print", ui.t("Layouts and PDF print", "المخططات والطباعة PDF"), ui.t("Layouts of the imported drawing, print the map to PDF", "مخططات الرسم المستورد، وطباعة الخريطة PDF"), true, v -> layoutsSheet()));
        c.addView(ui.divider());
        c.addView(toolRow("pin",ui.t("Simulate location","محاكاة الموقع"),ui.t("Fixed point or moving route for testing","موقع ثابت أو مسار متحرك للاختبار"),false,v->mockUi.open()));
        return root;
    }

    /** Layouts of the imported CAD file plus PDF print of the drawing. */
    private void layoutsSheet() {
        if(cad!=null) cad.cancelPendingEdit();
        final LinearLayout b = ui.vbox(); final Dialog[] h = new Dialog[1];
        final int[] paper = {0}; final int[] scale = {0};   // scale index into SCALES, 0 = fit
        final int[] SCALES = {0, 500, 1000, 2000, 5000};
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            b.removeAllViews();
            b.addView(ui.label(ui.t("Layouts", "المخططات"), 15, ui.text, true), ui.lp(-1, -2, 0, 2, 0, 4));
            LinearLayout model = ui.hbox(); model.setGravity(Gravity.CENTER_VERTICAL); model.setPadding(0, ui.dp(6), 0, ui.dp(6));
            model.addView(icon("cad", 22, ui.sub));
            TextView mt = ui.label(ui.t("Model (drawing)", "Model"), 14, ui.text, false);   // Model is the real AutoCAD tab name
            mt.setPaddingRelative(ui.dp(12), 0, 0, 0); model.addView(mt);
            b.addView(model);
            if (store.layouts.isEmpty())
                b.addView(ui.label(ui.t("No paper-space layouts in the imported file.", "لا توجد مخططات في الملف المستورد."), 12, ui.sub, false), ui.lp(-1, -2, 0, 2, 0, 6));
            for (Store.SLayout lo : store.layouts) {
                LinearLayout r = ui.hbox(); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(0, ui.dp(6), 0, ui.dp(6));
                r.addView(icon("print", 22, ui.sub));
                String size = lo.paperW > 0 && lo.paperH > 0 ? String.format(java.util.Locale.US, "%.0f x %.0f " + ui.t("mm", "مم"), lo.paperW, lo.paperH)
                        : (lo.paperName == null || lo.paperName.isEmpty() ? "" : lo.paperName.replace('_', ' '));
                LinearLayout col2 = ui.vbox(); col2.setPaddingRelative(ui.dp(12), 0, 0, 0);
                col2.addView(ui.label(lo.name, 14, ui.text, false));
                if (!size.isEmpty()) col2.addView(ui.label(size, 11, ui.sub, false));
                r.addView(col2, new LinearLayout.LayoutParams(0, -2, 1f));
                b.addView(r);
            }
            b.addView(ui.divider());
            b.addView(ui.label(ui.t("Print the drawing to PDF", "طباعة الرسم إلى PDF"), 15, ui.text, true), ui.lp(-1, -2, 0, 6, 0, 4));
            b.addView(ui.label(ui.t("Paper", "الورق"), 12, ui.sub, false));
            LinearLayout pr = ui.hbox();
            String[] pn = {"A4", "A3", ui.t("A4 portrait", "A4 عمودي"), "A2"};
            for (int i = 0; i < pn.length; i++) { final int k = i; pr.addView(chipView(pn[i], paper[0] == k, v -> { paper[0] = k; draw[0].run(); })); }
            android.widget.HorizontalScrollView ps = new android.widget.HorizontalScrollView(this); ps.setHorizontalScrollBarEnabled(false); ps.addView(pr);
            b.addView(ps);
            b.addView(ui.label(ui.t("Scale", "المقياس"), 12, ui.sub, false), ui.lp(-1, -2, 0, 6, 0, 0));
            LinearLayout sr = ui.hbox();
            String[] sn = {ui.t("Fit", "ملاءمة"), "1:500", "1:1000", "1:2000", "1:5000"};
            for (int i = 0; i < sn.length; i++) { final int k = i; sr.addView(chipView(sn[i], scale[0] == k, v -> { scale[0] = k; draw[0].run(); })); }
            android.widget.HorizontalScrollView ss = new android.widget.HorizontalScrollView(this); ss.setHorizontalScrollBarEnabled(false); ss.addView(sr);
            b.addView(ss);
            b.addView(ui.label(ui.t("One page, the whole drawing extent. Arabic texts are not embedded yet and are left out.", "صفحة واحدة بحدود الرسم كاملة. النصوص العربية غير مضمّنة بعد وتُترك."), 11, ui.sub, false), ui.lp(-1, -2, 0, 6, 0, 6));
            Button go = ui.button(ui.t("Create PDF", "إنشاء PDF"), true);
            go.setOnClickListener(v -> {
                h[0].dismiss();
                byte[] pdf = PlanPdf.build(store.points, store.lines, store.texts, Crs.fromKey(store.crsKey()),   // PlanPdf: Arabic-capable platform emission (approved Dec 12)
                        PrintPdf.PAPERS[paper[0]][0], PrintPdf.PAPERS[paper[0]][1], SCALES[scale[0]], store.projectName());
                saveBytes(pdf, "application/pdf", exportBaseName() + ".pdf");
            });
            b.addView(go, ui.lp(-1, ui.dp(50), 0, 8, 0, 0));
            b.addView(textButton(ui.t("Cancel", "إلغاء"), v -> h[0].dismiss()), new LinearLayout.LayoutParams(-1, -2));
        };
        draw[0].run();
        h[0] = sheet(ui.t("Layouts and PDF print", "المخططات والطباعة PDF"), null, b, null, null);
    }

    /** Geoid model radio row (approved mockup geoid25, Dec 10). Tapping "Imported file" with no file yet opens the picker. */
    private View geoidRow(String key, String name, String sub, String acc, boolean on) {
        LinearLayout row = ui.hbox(); row.setGravity(android.view.Gravity.CENTER_VERTICAL); row.setPadding(0, ui.dp(8), 0, ui.dp(8));
        View dot = new View(this); android.graphics.drawable.GradientDrawable dg = ui.round(on ? 0xFF2F9E44 : 0x00000000, 9); dg.setStroke(ui.dp(2), on ? 0xFF2F9E44 : 0xFF9AA4AE); dot.setBackground(dg);
        row.addView(dot, new LinearLayout.LayoutParams(ui.dp(18), ui.dp(18)));
        LinearLayout tx = ui.vbox();
        tx.addView(ui.label(name, 15, ui.text, on));
        tx.addView(ui.label(sub, 12, ui.sub, false));
        tx.addView(ui.label(acc, 12, ui.sub, false));
        LinearLayout.LayoutParams txp = new LinearLayout.LayoutParams(0, -2, 1f); txp.setMarginStart(ui.dp(12)); row.addView(tx, txp);
        row.setOnClickListener(v -> {
            if ("custom".equals(key) && !new java.io.File(getFilesDir(), Geoid.CUSTOM_FILE).exists()) openGeoidFile();
            else { Geoid.setModel(this, key); applySettingsChange(); }
        });
        return row;
    }

    private View toolRow(String ic, String titleText, String sub, boolean isNew, View.OnClickListener l) {
        LinearLayout r = ui.hbox(); r.setGravity(Gravity.CENTER_VERTICAL); r.setPadding(0, ui.dp(13), 0, ui.dp(13));
        r.addView(icon(ic, 24, ui.primaryInk));
        LinearLayout t = ui.vbox(); t.setPaddingRelative(ui.dp(14), 0, ui.dp(8), 0);
        LinearLayout h = ui.hbox(); h.setGravity(Gravity.CENTER_VERTICAL); h.addView(ui.label(titleText, 15, ui.text, true), new LinearLayout.LayoutParams(0, -2, 1));
        if (isNew) { TextView b = ui.label(ui.t("New", "جديد"), 10, ui.onPrimary, true); b.setBackground(ui.round(ui.primary, 8)); b.setPadding(ui.dp(7), ui.dp(2), ui.dp(7), ui.dp(2)); h.addView(b, ui.lp(-2, -2, 8, 0, 8, 0)); }
        t.addView(h); t.addView(ui.label(sub, 12, ui.sub, false));
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f)); r.addView(chevron()); r.setOnClickListener(l); return r;
    }

    // ------------------------------------------------------------ settings
    private String langName() { String l = store.lang(); return l.equals("en") ? "English" : l.equals("ar") ? "العربية" : ui.t("System", "النظام"); }
    private String themeName() { String l = store.theme(); return l.equals("light") ? ui.t("Light", "فاتح") : l.equals("dark") ? ui.t("Dark", "داكن") : ui.t("System", "النظام"); }
    private String crsLabel() { Crs c = Crs.fromKey(store.crsKey()); return c.label; }

    /** Anchor the viewport to a settings card so translated text can change heights above it. */
    private void rememberSettingsPlace() {
        if (settingsScroll == null || settingsScroll.getHeight() <= 0
                || settingsCards == null || settingsCards.getChildCount() == 0) return;
        int y = settingsScroll.getScrollY();
        settingsAnchor = 0;
        for (int i = 1; i < settingsCards.getChildCount(); i++) {
            if (settingsCards.getChildAt(i).getTop() > y) break;
            settingsAnchor = i;
        }
        settingsOffset = y - settingsCards.getChildAt(settingsAnchor).getTop();
    }

    private void refreshSettingsView() {
        if (content == null || panels[SETTINGS_TAB] == null) return;
        rememberSettingsPlace();
        View old = panels[SETTINGS_TAB];
        int visibility = old.getVisibility();
        content.removeView(old);
        panels[SETTINGS_TAB] = buildSettings();
        panels[SETTINGS_TAB].setVisibility(visibility);
        content.addView(panels[SETTINGS_TAB], SETTINGS_TAB, new FrameLayout.LayoutParams(-1, -1));
    }

    /** Preference changes that don't alter the app theme/language stay in this activity and keep the user's project and viewport. */
    private void applySettingsChange() {
        if (cad != null) cad.reloadInteractionSettings();
        if (map != null) { refreshMap(); refreshPoints(); if (guiding) updateGuide(); }
        refreshSettingsView();
    }

    /** Advanced or Simple (Basem, Dec 27). The choices open in place under the row, never in a sheet. */
    private View modeRow() {
        LinearLayout box = ui.vbox();
        LinearLayout row = settingRow("set", ui.t("Mode", "الوضع"), simple() ? ui.t("Simple", "بسيط") : ui.t("Advanced", "متقدم"),
                v -> { modeOpen = !modeOpen; refreshSettingsView(); });
        if (modeOpen) { View ch = row.getChildAt(row.getChildCount() - 1); if (ch instanceof Icon) ((Icon) ch).set("up"); }
        box.addView(row);
        if (modeOpen) {
            box.addView(modeOption(ui.t("Advanced", "متقدم"), false));
            box.addView(modeOption(ui.t("Simple", "بسيط"), true));
        }
        return box;
    }
    /** One inline mode choice: the name, and a check on the mode in use. */
    private View modeOption(String name, boolean simple) {
        boolean on = simple() == simple;
        LinearLayout r = ui.hbox(); r.setPaddingRelative(ui.dp(36), ui.dp(11), 0, ui.dp(11));
        r.addView(ui.label(name, 15, on ? ui.primaryInk : ui.text, on), new LinearLayout.LayoutParams(0, -2, 1f));
        if (on) r.addView(icon("check", 18, ui.primaryInk));
        r.setOnClickListener(v -> { store.prefs.edit().putBoolean("simpleMode", simple).apply(); modeOpen = false; recreate(); });
        return r;
    }

    private View buildSettings() {
        LinearLayout root = ui.vbox(); ScrollView sv = new ScrollView(this); LinearLayout col = ui.vbox(); sv.addView(col);
        settingsScroll = sv; settingsCards = col;
        root.addView(title(ui.t("Settings", "الإعدادات"), null), new LinearLayout.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout c = ui.cardBox(); col.addView(c);
        c.addView(ui.label(ui.t("App", "التطبيق"), 13, ui.sub, true), ui.lp(-2, -2, 0, 4, 0, 4));
        c.addView(modeRow());
        c.addView(ui.divider());
        c.addView(settingRow("lang", ui.t("Language", "اللغة"), langName(), v -> optionSheet(ui.t("Language", "اللغة"), new String[]{"system", "en", "ar"}, new String[]{ui.t("System", "النظام"), "English", "العربية"}, store.lang(), x -> { store.prefs.edit().putString("lang", x).apply(); recreate(); })));
        c.addView(ui.divider());
        c.addView(settingRow("moon", ui.t("Theme", "المظهر"), themeName(), v -> optionSheet(ui.t("Theme", "المظهر"), new String[]{"system", "light", "dark"}, new String[]{ui.t("System", "النظام"), ui.t("Light", "فاتح"), ui.t("Dark", "داكن")}, store.theme(), x -> { store.prefs.edit().putString("theme", x).apply(); recreate(); })));
        c.addView(ui.divider());
        c.addView(alphaRow());
        c.addView(ui.divider());
        c.addView(settingRow("set", ui.t("Menu colour", "لون القوائم"), menuAccentLabel(menuAccent()), v -> menuAccentSheet()));
        // the map and surveying settings are their own section, never a «General» catch-all (Basem, Dec 31)
        LinearLayout cmap = ui.cardBox(); col.addView(cmap);
        cmap.addView(ui.label(ui.t("Map and surveying", "الخريطة والمساحة"), 13, ui.sub, true), ui.lp(-2, -2, 0, 4, 0, 4));
        cmap.addView(switchRow("search",ui.t("Places search","بحث الأماكن"),ui.t("Show the Places tab. Points search always works offline.","إظهار تبويب الأماكن. بحث النقط يعمل دائمًا بدون إنترنت."),placesEnabled(),v->setPlacesEnabled(!placesEnabled())));
        cmap.addView(ui.divider());
        cmap.addView(settingRow("globe", ui.t("Coordinate system", "نظام الإحداثيات"), crsLabel(), v -> crsSheet(ui.t("Coordinate system", "نظام الإحداثيات"), store.crsKey(), cc -> { store.setCrs(cc.key); applySettingsChange(); })));
        cmap.addView(ui.divider());
        { int ci = java.util.Arrays.asList(CrsCatalog.COUNTRY_CODES).indexOf(country());
          cmap.addView(settingRow("globe", ui.t("Country", "الدولة"), ui.ar ? CrsCatalog.COUNTRY_AR[ci] : CrsCatalog.COUNTRY_EN[ci], v -> optionSheet(ui.t("Country", "الدولة"), CrsCatalog.COUNTRY_CODES, ui.ar ? CrsCatalog.COUNTRY_AR : CrsCatalog.COUNTRY_EN, country(), x -> { store.prefs.edit().putString("country", x).apply(); applySettingsChange(); })));
          cmap.addView(ui.divider());
          boolean ac = store.prefs.getBoolean("autoCountry", true);
          cmap.addView(settingRow("globe", ui.t("Pick country from my location", "اختيار الدولة من موقعي"), ac ? ui.t("On", "يعمل") : ui.t("Off", "متوقف"), v -> { store.prefs.edit().putBoolean("autoCountry", !ac).apply(); applySettingsChange(); })); }
        cmap.addView(ui.divider());
        cmap.addView(settingRow("ruler", ui.t("Arrival distance", "مسافة الوصول"), trimTol(store.tolerance()) + " " + ui.t("m", "م"), v -> optionSheet(ui.t("Arrival distance", "مسافة الوصول"), new String[]{"0.5", "1", "2", "5"}, new String[]{"0.5 m", "1 m", "2 m", "5 m"}, trimTol(store.tolerance()), x -> { store.prefs.edit().putFloat("tol", Float.parseFloat(x)).apply(); applySettingsChange(); })));
        cmap.addView(ui.divider());
        { final String[] cmv = {"cross", "tap", "both"}; String[] cmn = {ui.t("Crosshair", "مؤشر التصويب"), ui.t("Tap on points", "الضغط على النقاط"), ui.t("Both", "كلاهما")};
          String cm = store.prefs.getString("connect", "cross"); int ci0 = java.util.Arrays.asList(cmv).indexOf(cm); final int ci = ci0 < 0 ? 0 : ci0;
          cmap.addView(settingRow("magnet", ui.t("Connect points by", "ربط النقاط بـ"), cmn[ci], v -> optionSheet(ui.t("Connect points by", "ربط النقاط بـ"), cmv, cmn, cmv[ci], x -> { store.prefs.edit().putString("connect", x).apply(); applySettingsChange(); }))); }
        // Editing card: snap, loupe, button rail (approved mockup, Dec 8)
        LinearLayout ce = ui.cardBox(); col.addView(ce);
        ce.addView(ui.label(ui.t("Editing", "التحرير"), 13, ui.sub, true), ui.lp(-2, -2, 0, 4, 0, 4));
        boolean grd = store.prefs.getBoolean("grid", true);
        ce.addView(switchRow("grid", ui.t("Background grid", "شبكة مربعات في الخلفية"), ui.t("Subtle metre grid in the No Map style", "خطوط خفيفة بالمتر في نمط بدون خريطة"), grd, v -> { store.prefs.edit().putBoolean("grid", !grd).apply(); applySettingsChange(); }));
        ce.addView(ui.divider());
        boolean snp = store.prefs.getBoolean("snap", true);
        ce.addView(switchRow("magnet", ui.t("Snap to nearby points", "التقاط النقاط القريبة"), ui.t("Magnet pulls to points and vertices while dragging", "المغناطيس يلتقط النقاط والرؤوس أثناء السحب"), snp, v -> { store.prefs.edit().putBoolean("snap", !snp).apply(); applySettingsChange(); }));
        ce.addView(ui.divider());
        int st = store.prefs.getInt("snapTol", 24);
        ce.addView(valueRow(ui.t("Snap distance", "مسافة الالتقاط"), ui.t("About 2 mm on screen", "حوالي 2 ملم على الشاشة"), st + " px", v -> optionSheet(ui.t("Snap distance", "مسافة الالتقاط"), new String[]{"12", "16", "24", "32", "48"}, new String[]{"12 px", "16 px", "24 px", "32 px", "48 px"}, String.valueOf(st), x -> { store.prefs.edit().putInt("snapTol", Integer.parseInt(x)).apply(); applySettingsChange(); })));
        ce.addView(ui.divider());
        int pr = store.prefs.getInt("prec", 1);
        ce.addView(ui.divider());
        float jt = store.prefs.getFloat("joinTol", 0.25f);
        ce.addView(valueRow(ui.t("Join tolerance", "حساسية الدمج"), ui.t("Line ends this close get welded when you join", "نهايات الخطوط اللي المسافة بينها كده أو أقل تتوصل عند الدمج"), joinTolLabel(jt), v -> optionSheet(ui.t("Join tolerance", "حساسية الدمج"), JOIN_TOL, joinTolNames(), joinTolKey(jt), x -> { store.prefs.edit().putFloat("joinTol", Float.parseFloat(x)).apply(); applySettingsChange(); })));
        ce.addView(ui.divider());
        float cgap = store.prefs.getFloat("closeGap", -1f);
        ce.addView(valueRow(ui.t("Closing gap", "فتحة القفل"), ui.t("A line that closes on itself within this gap is read as an area, with no Join", "الخط اللي قافل على نفسه بفتحة في الحدود دي يتحسب مساحة من غير دمج"), closeGapLabel(cgap), v -> optionSheet(ui.t("Closing gap", "فتحة القفل"), CLOSE_GAP, closeGapNames(), closeGapKey(cgap), x -> { store.prefs.edit().putFloat("closeGap", Float.parseFloat(x)).apply(); applySettingsChange(); })));
        ce.addView(ui.divider());
        ce.addView(valueRow(ui.t("Distance decimals", "الكسور العشرية للمسافات"), ui.t("Shown in every distance and length", "تظهر في كل المسافات والأطوال"), String.valueOf(pr), v -> optionSheet(ui.t("Distance decimals", "الكسور العشرية للمسافات"), new String[]{"0", "1", "2", "3"}, new String[]{"0", "1", "2", "3"}, String.valueOf(pr), x -> { store.prefs.edit().putInt("prec", Integer.parseInt(x)).apply(); applySettingsChange(); })));
        ce.addView(ui.divider());
        final String[] cfv = {"0", "1"}; final String[] cfn = {ui.t("Decimal degrees", "درجات عشرية"), ui.t("Degrees, minutes, seconds", "درجات ودقائق وثوانٍ")};
        int cf = store.prefs.getInt("crdFmt", 0);
        ce.addView(valueRow(ui.t("Geographic coordinates", "الإحداثيات الجغرافية"), ui.t("How latitudes and longitudes are shown", "كيفية عرض خطوط الطول والعرض"), cfn[cf], v -> optionSheet(ui.t("Geographic coordinates", "الإحداثيات الجغرافية"), cfv, cfn, cfv[cf], x -> { store.prefs.edit().putInt("crdFmt", Integer.parseInt(x)).apply(); applySettingsChange(); })));
        ce.addView(ui.divider());
        boolean lup = store.prefs.getBoolean("loupe", true);
        ce.addView(switchRow("search", ui.t("Magnifier loupe", "العدسة المكبرة"), ui.t("Shows above your finger while dragging", "تظهر فوق إصبعك أثناء السحب"), lup, v -> { store.prefs.edit().putBoolean("loupe", !lup).apply(); applySettingsChange(); }));
        ce.addView(ui.divider());
        col.addView(numberDisplayCard());
        // Show the effective marker setting on all five shapes, retaining actual map status colors.
        LinearLayout pm = ui.cardBox(); pm.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        pm.setTag("point-marker-settings"); col.addView(pm);
        pm.addView(ui.label(ui.t("Point marker", "علامة النقطة"), 15, ui.text, true), ui.lp(-2, -2, 0, 4, 0, 4));
        pm.addView(ui.label(ui.t("Shape of every survey point", "شكل كل نقطة مساحية"), 13, ui.sub, false), ui.lp(-2, -2, 0, 8, 0, 6));
        String curSh = PtMarker.shape(store.prefs); int curSz = PtMarker.size(store.prefs);
        int activeColor = PtMarker.resolve(store.prefs, canvasDark()), previewSurface = markerPreviewSurface(activeColor);
        String[] shNames = {ui.t("Circle", "دائرة"), ui.t("Plus", "زائد"), ui.t("X", "×"), ui.t("Circle + Plus", "دائرة وزائد"), ui.t("Circle + X", "دائرة و×")};
        LinearLayout shp = ui.hbox();
        for (int i = 0; i < PtMarker.SHAPES.length; i++) {
            final String sh = PtMarker.SHAPES[i]; boolean on = sh.equals(curSh);
            FrameLayout cell = new FrameLayout(this);
            android.graphics.drawable.GradientDrawable cb = ui.round(previewSurface, 10); cb.setStroke(ui.dp(on ? 2 : 1), on ? ui.primaryInk : swatchEdge()); cell.setBackground(cb);
            PtMarker.Glyph glyph = new PtMarker.Glyph(this, sh, curSz, activeColor); glyph.setTag("marker-glyph-"+i);
            cell.addView(glyph, new FrameLayout.LayoutParams(-1, ui.dp(40),Gravity.CENTER));
            cell.setContentDescription(shNames[i]); cell.setSelected(on);
            cell.setOnClickListener(v -> { store.prefs.edit().putString("ptShape", sh).apply(); applySettingsChange(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ui.dp(50), 1f); if (i != 0) p.setMarginStart(ui.dp(4)); shp.addView(cell,p);
        }
        pm.addView(shp, ui.lp(-1, -2, 0, 2, 0, 6));
        pm.addView(ui.label(ui.t("Size", "الحجم"), 15, ui.text, true), ui.lp(-2, -2, 0, 8, 0, 6));
        LinearLayout sseg = segmented(new String[]{ui.t("Small", "صغير"), ui.t("Normal", "عادي"), ui.t("Large", "كبير")}, curSz, i -> { store.prefs.edit().putInt("ptSize", i).apply(); applySettingsChange(); });
        pm.addView(sseg, ui.lp(-1, -2, 0, 2, 0, 6));
        pm.addView(ui.label(ui.t("Point color", "لون النقطة"), 15, ui.text, true), ui.lp(-2, -2, 0, 8, 0, 6));
        final boolean isAuto = PtMarker.autoColor(store.prefs); final int curCol = PtMarker.color(store.prefs);
        LinearLayout auto = ui.hbox(); auto.setTag("marker-auto"); auto.setSelected(isAuto);
        android.graphics.drawable.GradientDrawable ab = ui.round(ui.chip, 10); ab.setStroke(ui.dp(isAuto ? 2 : 1),isAuto ? ui.primaryInk : swatchEdge()); auto.setBackground(ab);
        auto.setPaddingRelative(ui.dp(10), ui.dp(7), ui.dp(10), ui.dp(7)); auto.setMinimumHeight(ui.dp(50));
        View split = markerColorSample(null); split.setTag("marker-auto-sample"); auto.addView(split,new LinearLayout.LayoutParams(ui.dp(24),ui.dp(24)));
        LinearLayout labels = ui.vbox(); labels.setPaddingRelative(ui.dp(8),0,ui.dp(8),0);
        labels.addView(ui.label(ui.t("Auto", "تلقائي"), 13, ui.text, true));
        labels.addView(ui.label(ui.t("Black on light, white on dark", "أسود على الفاتح، وأبيض على الداكن"), 11, ui.sub, false));
        auto.addView(labels, new LinearLayout.LayoutParams(0,-2,1f));
        if (isAuto) auto.addView(markerColorCheck(),new LinearLayout.LayoutParams(ui.dp(16),ui.dp(16)));
        auto.setOnClickListener(v -> { store.prefs.edit().putBoolean("ptColorAuto", true).apply(); applySettingsChange(); });
        pm.addView(auto, ui.lp(-1,-2,0,2,0,6));
        final int[] swCols = {PtMarker.NORMAL_GREEN, 0xFF14532D, 0xFF3B82F6, 0xFFE8590C, 0xFFE03131, 0xFFF59F00, 0xFF9C36B5, 0xFFFFFFFF};
        final String[] names = {ui.t("Green", "أخضر"), ui.t("Dark green", "أخضر داكن"), ui.t("Blue", "أزرق"), ui.t("Orange", "برتقالي"), ui.t("Red", "أحمر"), ui.t("Amber", "كهرماني"), ui.t("Purple", "بنفسجي"), ui.t("White", "أبيض")};
        for (int i = 0; i < swCols.length; i += 4) {
            LinearLayout row = ui.hbox();
            for (int j = i; j < i + 4; j++) {
                final int sc = swCols[j];
                View sw = markerColorSwatch(sc, names[j], !isAuto && curCol == sc,
                    v -> { store.prefs.edit().putBoolean("ptColorAuto", false).putInt("ptColor", sc).apply(); applySettingsChange(); });
                sw.setTag("marker-color-"+j);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,ui.dp(45),1f); if (j != i) p.setMarginStart(ui.dp(4)); row.addView(sw,p);
            }
            pm.addView(row,ui.lp(-1,-2,0,2,0,4));
        }
        pm.addView(ui.label(ui.t("Preview updates as you change the settings.", "تتحدّث المعاينة فور تغيير الإعدادات."), 11, ui.sub, false), ui.lp(-1,-2,0,5,0,2));
        // Map labels card: which parts a point label shows + layout (approved mockup, Dec 8)
        LinearLayout cl = ui.cardBox(); col.addView(cl);
        cl.addView(ui.label(ui.t("Map labels", "تسميات النقاط على الخريطة"), 13, ui.sub, true), ui.lp(-2, -2, 0, 4, 0, 4));
        cl.addView(ui.label(ui.t("Show next to each point", "تظهر بجانب كل نقطة"), 15, ui.text, true), ui.lp(-2, -2, 0, 8, 0, 6));
        LinearLayout chips = ui.hbox();
        chips.addView(labelChip(ui.t("Number", "الرقم"), "labNum", true));
        chips.addView(labelChip(ui.t("Elevation", "المنسوب"), "labZ", false));
        chips.addView(labelChip(ui.t("Code", "الكود"), "labCode", false));
        cl.addView(chips, ui.lp(-2, -2, 0, 2, 0, 4));
        cl.addView(ui.divider());
        cl.addView(ui.label(ui.t("Label layout", "شكل التسمية"), 15, ui.text, true), ui.lp(-2, -2, 0, 8, 0, 6));
        int lay = MapLabels.vertical(store.prefs) ? 1 : 0;
        LinearLayout lseg = segmented(new String[]{ui.t("Horizontal", "أفقي"), ui.t("Vertical", "رأسي")}, lay, i -> { store.prefs.edit().putBoolean("labVertical", i == 1).apply(); applySettingsChange(); });
        cl.addView(lseg, ui.lp(-1, -2, 0, 2, 0, 4));
        cl.addView(ui.divider());
        boolean lbg = store.prefs.getBoolean("labelBg", true);
        cl.addView(switchRow("text", ui.t("Text background", "خلفية نص التسميات"), ui.t("White pill behind point names and CAD text", "خلفية بيضاء خلف أسماء النقاط ونصوص الكاد"), lbg, v -> { store.prefs.edit().putBoolean("labelBg", !store.prefs.getBoolean("labelBg", true)).apply(); applySettingsChange(); }));   // approved mockup textbg25, Dec 10; live apply - an activity restart here read as an app crash on device (Dec 10)
        cl.addView(ui.divider());
        { final String[] lhv = {"auto", "early", "late", "never"};   // default = today's density guard (Basem, Dec 10: الافتراضي يبقي المسافه الحاليه)
          final String[] lhn = {ui.t("Auto - current", "تلقائي - الحالي"), ui.t("Hide earlier", "إخفاء أبكر"), ui.t("Hide later", "إخفاء متأخر"), ui.t("Always show", "إظهار دائمًا")};
          String lh = store.prefs.getString("labelHide", "auto"); int lhi = java.util.Arrays.asList(lhv).indexOf(lh); if (lhi < 0) lhi = 0; final int lhf = lhi;
          cl.addView(settingRow("eyeoff", ui.t("Hide names when crowded", "إخفاء الأسماء عند الزحمة"), lhn[lhf], v -> optionSheet(ui.t("Hide names when crowded", "إخفاء الأسماء عند الزحمة"), lhv, lhn, lhv[lhf], x -> { store.prefs.edit().putString("labelHide", x).apply(); applySettingsChange(); }))); }
        cl.addView(ui.divider());
        cl.addView(ui.label(ui.t("Labels appear when zoomed in. Anything a point does not have (elevation or code) is left out, never 0.", "تظهر التسميات عند التقريب الكافي، وما لا تملكه النقطة من منسوب أو كود يُترك تلقائيًا ولا يُكتب صفر أبدًا"), 12, ui.sub, false), ui.lp(-1, -2, 0, 6, 0, 4));
        // Elevation and geoid card (approved mockup, Dec 8)
        LinearLayout cg = ui.cardBox(); col.addView(cg);
        cg.addView(ui.label(ui.t("Elevation and geoid", "المنسوب والجيود"), 13, ui.sub, true), ui.lp(-2, -2, 0, 4, 0, 4));
        cg.addView(ui.label(ui.t("Geoid model", "نموذج الجيود"), 15, ui.text, true), ui.lp(-2, -2, 0, 8, 0, 6));
        String gmode = Geoid.model(this); Geoid gg = Geoid.active(this);
        boolean hasCustom = new java.io.File(getFilesDir(), Geoid.CUSTOM_FILE).exists();
        cg.addView(geoidRow("egmksa", "EGM-KSA 2.5 (Saudi)", ui.t("Built in · 2.5-minute grid · preferred for Saudi", "مدمج · شبكة 2.5 دقيقة · المفضل للسعودية"), ui.t("Accuracy not stated in the file", "الدقة غير مذكورة في الملف"), gmode.equals("egmksa")));
        cg.addView(geoidRow("egm2008", "EGM2008", ui.t("Built in · Saudi subset", "مدمج · جزء السعودية"), ui.t("approx ±0.3 m", "تقريبي ±0.3 م"), gmode.equals("egm2008")));
        cg.addView(geoidRow("custom", "custom".equals(gmode) && hasCustom ? gg.label(ui) : ui.t("Imported file", "ملف مستورد"), hasCustom ? ui.t("Imported grid", "شبكة مستوردة") : ui.t("KSA-GEOID21 from GEOSA (.gra) or any .ggf", "KSA-GEOID21 من الهيئة (.gra) أو أي ملف .ggf"), "custom".equals(gmode) ? gg.accuracy(ui) : ui.t("KSA-GEOID21: approx ±2 cm", "KSA-GEOID21: تقريبي ±2 سم"), gmode.equals("custom") && hasCustom));
        cg.addView(ui.divider());
        cg.addView(settingRow("imp", ui.t("Import geoid file (.gra / .ggf)", "استيراد ملف جيود (.gra / .ggf)"), null, v -> openGeoidFile()));
        cg.addView(ui.divider());
        cg.addView(ui.label(ui.t("EGM-KSA 2.5 comes from a receiver grid file; its origin and terms are unverified (bundled at the owner's request). The official Saudi model is GEOSA's KSA-GEOID21, by email: info@geosa.gov.sa", "نموذج EGM-KSA 2.5 من ملف شبكة جهاز استقبال؛ مصدره وشروطه غير موثقة (أُدرج بطلب المالك). النموذج السعودي الرسمي هو KSA-GEOID21 من الهيئة العامة للمساحة بالبريد: info@geosa.gov.sa"), 12, ui.sub, false), ui.lp(-1, -2, 0, 8, 0, 6));
        // Advanced is a section like the rest: its own heading and chevron, closed until he opens it (Basem, Dec 31)
        LinearLayout c3 = ui.cardBox(); col.addView(c3);
        c3.addView(ui.label(ui.t("Advanced", "متقدم"), 13, ui.sub, true), ui.lp(-2, -2, 0, 4, 0, 4));
        c3.addView(settingRow("ruler", ui.t("Custom system (Transverse Mercator)", "نظام مخصص (Transverse Mercator)"), null, v -> customCrs(cc -> { store.setCrs(cc.key); applySettingsChange(); })));
        c3.addView(settingRow("trash", ui.t("Clear this project", "مسح هذا المشروع"), null, v -> ui.dlg(this).setView(ui.msg(ui.t("Delete EVERYTHING in this project: all points, shapes, texts and placed blocks? One undo brings them back.", "حذف كل شيء في هذا المشروع: كل النقاط والأشكال والنصوص والبلوكات الموضوعة؟ تراجع واحد يعيدها.")))
                .setPositiveButton(ui.t("Clear", "مسح"), (d, w) -> { store.pushUndo(); store.points.clear(); store.lines.clear(); store.texts.clear(); store.inserts.clear(); selected = -1; if (cad != null) cad.clearSel(); store.edited(); fitted = false; afterEdit(); })
                .setNegativeButton(ui.t("Cancel", "إلغاء"), null).show()));
        // Updates and About stay main top-level items of their own, at the bottom (Basem, Dec 31)
        LinearLayout cu = ui.cardBox(); col.addView(cu);
        cu.addView(settingRow("upd", ui.t("Check for updates", "التحقق من التحديثات"), null, v -> checkUpdates()));
        LinearLayout ca = ui.cardBox(); col.addView(ca);
        ca.addView(settingRow("info", ui.t("About", "حول"), null, v -> aboutDialog()));
        if (settingsAnchor >= 0) {
            // Put him back where he was, after the rows above have their real heights: one pass on layout and one
            // posted behind it, so a theme or language change never moves the screen (Basem, Dec 31).
            final int anchor = settingsAnchor, offset = settingsOffset;
            final Runnable restore = () -> {
                if (sv.getHeight() <= 0 || col.getChildCount() <= anchor) return;
                sv.scrollTo(0, Math.max(0, col.getChildAt(anchor).getTop() + offset));
            };
            sv.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                    if (sv.getHeight() <= 0 || col.getChildCount() <= anchor) return;
                    sv.removeOnLayoutChangeListener(this);
                    restore.run();
                    sv.post(restore);
                }
            });
        }
        collapseSettingsSections(col);   // every section is a heading that opens its rows (Basem, Dec 31)
        return root;
    }

    /** Settings as sections: a heading opens its own rows, and the screen starts with them closed (Basem, Dec 31). */
    private void collapseSettingsSections(LinearLayout col) {
        int synth = 0;   // cards without a heading of their own get their own name, never a repeated one (Basem, Dec 31)
        for (int i = 0; i < col.getChildCount(); i++) {
            if (!(col.getChildAt(i) instanceof LinearLayout)) continue;
            final LinearLayout cardBox = (LinearLayout) col.getChildAt(i);
            if (cardBox.getChildCount() < 2) continue;
            // every card, Advanced and Number display included, is wrapped the same way (Basem, Dec 31:
            // «Advanced» opened nothing and «Number display» sat permanently open with no chevron)
            boolean headed = cardBox.getChildAt(0) instanceof TextView && ((TextView) cardBox.getChildAt(0)).getText().length() > 0;
            if (!headed && cardBox.getChildCount() <= 2) continue;
            final TextView head;
            if (cardBox.getChildAt(0) instanceof TextView && ((TextView) cardBox.getChildAt(0)).getText().length() > 0) {
                head = (TextView) cardBox.getChildAt(0);
            } else {   // the first card has no heading of its own: give it one so every section behaves the same
                String nm = synth == 0 ? ui.t("App and map", "التطبيق والخريطة") : synth == 1 ? ui.t("General", "عام") : ui.t("More", "المزيد");
                synth++;
                head = ui.label(nm, 15, ui.text, true);   // its own name, so it never repeats another section (Basem, Dec 31)
                cardBox.addView(head, 0);
            }
            final LinearLayout body = ui.vbox();
            body.setPaddingRelative(ui.dp(18), 0, 0, 0);   // a section's rows sit under it, never beside it (Basem, Jan 1)
            for (int k = cardBox.getChildCount() - 1; k >= 1; k--) {
                View ch = cardBox.getChildAt(k);
                cardBox.removeViewAt(k);
                body.addView(childRow(ch), 0);
            }
            stripEdgeDividers(body);   // a divider under the last row read as a thick stray line (Basem, Jan 1)
            cardBox.addView(body, ui.lp(-1, -2, 0, 4, 0, 4));
            final String key = "secOpen" + i;
            boolean open = store.prefs.getBoolean(key, false);
            final String title = head.getText().toString().replace("\u2002", "").replace("\u25b8", "").replace("\u25be", "").replace("\u25c2", "").replace("\u25bc", "").trim();
            // a clean chevron icon with a gap before it, turning down when the section is open (Basem, Dec 31)
            cardBox.removeView(head);
            final LinearLayout headRow = ui.hbox(); headRow.setGravity(Gravity.CENTER_VERTICAL);
            headRow.setPadding(0, ui.dp(8), 0, ui.dp(8)); headRow.setMinimumHeight(ui.dp(48));
            head.setText(title); head.setTextSize(15); head.setTextColor(ui.text); head.setTypeface(head.getTypeface(), android.graphics.Typeface.BOLD);
            // every section carries the icon of what it holds, sized and spaced like the row icons (Basem, Dec 31)
            String sic = sectionIcon(title);
            if (sic != null) {
                View sIcon = icon(sic, 22, ui.primaryInk);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22));
                ilp.setMarginEnd(ui.dp(14));
                headRow.addView(sIcon, ilp);
            }
            headRow.addView(head, new LinearLayout.LayoutParams(0, -2, 1f));
            final View chev = icon(ui.ar ? "prev" : "next", 18, ui.sub);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22));
            clp.setMarginStart(ui.dp(10)); clp.setMarginEnd(ui.dp(2));
            headRow.addView(chev, clp);
            cardBox.addView(headRow, 0);
            chev.setRotation(open ? 90f : 0f);
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            headRow.setContentDescription(title);
            headRow.setTag("sec-head"); body.setTag("sec-body");   // for tests: which row opens which rows
            final Runnable toggle = () -> {
                boolean nowOpen = body.getVisibility() != View.VISIBLE;
                body.setVisibility(nowOpen ? View.VISIBLE : View.GONE);
                store.prefs.edit().putBoolean(key, nowOpen).apply();
                chev.animate().rotation(nowOpen ? 90f : 0f).setDuration(140).start();
            };
            headRow.setOnClickListener(v -> toggle.run());
            head.setOnClickListener(v -> toggle.run());
            chev.setOnClickListener(v -> toggle.run());
        }
    }

    /** Dividers separate rows; one at the top or the bottom of a section's rows separates nothing. */
    private void stripEdgeDividers(LinearLayout body) {
        while (body.getChildCount() > 0 && isDivider(body.getChildAt(body.getChildCount() - 1))) body.removeViewAt(body.getChildCount() - 1);
        while (body.getChildCount() > 0 && isDivider(body.getChildAt(0))) body.removeViewAt(0);
    }
    private boolean isDivider(View v) {
        if (v instanceof ViewGroup) return false;
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        return lp != null && lp.height > 0 && lp.height <= ui.dp(3);
    }

    /** A row inside a section is a sub-item: a small dash before it, so it never reads as a main item (Basem, Jan 1). */
    private View childRow(View child) {
        if (!(child instanceof LinearLayout)) return child;      // dividers keep the full width of the card
        LinearLayout wrap = ui.hbox(); wrap.setGravity(Gravity.CENTER_VERTICAL);
        wrap.addView(child, new LinearLayout.LayoutParams(0, -2, 1f));   // the indent alone marks a child row (Basem, Jan 1)
        return wrap;
    }

    /** The icon each Settings section shows, by its own name in either language (Basem, Dec 31: «بقيت العناصر مالهاش ايقونات ليه»). */
    private String sectionIcon(String title) {
        switch (title) {
            case "App": case "التطبيق": return "set";
            case "Map and surveying": case "الخريطة والمساحة": return "map";
            case "Editing": case "التحرير": return "edit";
            case "Number display": case "عرض الأرقام": return "ruler";
            case "Point marker": case "علامة النقطة": return "pin";
            case "Map labels": case "تسميات النقاط": case "تسميات النقاط على الخريطة": return "element-labels";
            case "Elevation and geoid": case "المنسوب والجيود": return "globe";
            case "Advanced": case "متقدم": return "tools";
            default: return null;
        }
    }

    private View numberDisplayCard() {
        LinearLayout card=ui.cardBox(); card.setTag("number-display-settings");
        card.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        card.addView(ui.label(ui.t("Number display","عرض الأرقام"),15,ui.text,true),ui.lp(-2,-2,0,4,0,5));
        String detail=ui.t("Digits after the decimal point","عدد الخانات بعد العلامة العشرية");
        for(boolean coords:new boolean[]{true,false}) {
            String key=coords ? NumberDisplay.COORD : NumberDisplay.ELEVATION;
            String title=coords ? ui.t("Coordinate decimal places","خانات الإحداثيات") : ui.t("Elevation decimal places","خانات المنسوب");
            int selected=NumberDisplay.places(store.prefs.getInt(key,coords?NumberDisplay.AUTO:2),coords?NumberDisplay.AUTO:2);
            LinearLayout row=valueRow(title,detail,selected==NumberDisplay.AUTO ? ui.t("Auto","تلقائي") : localizedDigits(Integer.toString(selected)), v->{
                int start=coords ? NumberDisplay.AUTO : 0;
                String[] values=new String[NumberDisplay.MAX-start+1], names=values.clone();
                for(int j=0;j<values.length;j++) {
                    values[j]=Integer.toString(start+j);
                    names[j]=start+j==NumberDisplay.AUTO ? ui.t("Auto","تلقائي") : localizedDigits(values[j]);
                }
                optionSheet(title,values,names,Integer.toString(selected),x->{store.prefs.edit().putInt(key,Integer.parseInt(x)).apply(); applySettingsChange();});
            });
            row.setTag(key); card.addView(row); if(coords) card.addView(ui.divider());
        }
        LinearLayout preview=ui.vbox(); preview.setBackground(ui.round(ui.chip,12));
        preview.setPadding(ui.dp(12),ui.dp(9),ui.dp(12),ui.dp(9)); preview.setTag("number-display-preview");
        preview.addView(ui.label(ui.t("Display preview","معاينة العرض"),12,ui.sub,true));
        Crs active=Crs.fromKey(store.crsKey()); int dp=coordPlaces(active.geographic);
        preview.addView(searchValue(active.geographic?ui.t("Longitude","خط الطول"):ui.t("Easting","الشرقي"),localizedDigits(NumberDisplay.decimal(active.geographic?46.70123456:521234.12367,dp)),false));
        preview.addView(searchValue(active.geographic?ui.t("Latitude","خط العرض"):ui.t("Northing","الشمالي"),localizedDigits(NumberDisplay.decimal(active.geographic?24.70123456:2389123.78641,dp)),false));
        preview.addView(searchValue(ui.t("Elevation","المنسوب"),localizedDigits(NumberDisplay.decimal(145.8246,elevationPlaces())),false));
        if(active.geographic && dmsFmt()) preview.addView(ui.label(ui.t("This preview shows decimal degrees. The DMS format stays unchanged.","المعاينة بالدرجات العشرية. عرض الدرجات والدقائق والثواني لا يتغيّر."),11,ui.sub,false));
        card.addView(preview,ui.lp(-1,-2,0,7,0,6));
        card.addView(ui.label(ui.t("Display only. Original values are unchanged.","يتغيّر العرض فقط، والقيم الأصلية كما هي."),12,ui.sub,false),ui.lp(-1,-2,0,6,0,4));
        return card;
    }

    private LinearLayout switchRow(String ic, String title, String sub, boolean on, View.OnClickListener l) {
        LinearLayout r = ui.hbox(); r.setPadding(0, ui.dp(10), 0, ui.dp(10));
        if (ic != null) r.addView(icon(ic, 22, ui.primaryInk));
        LinearLayout cl = ui.vbox(); cl.addView(ui.label(title, 15, ui.text, false)); cl.addView(ui.label(sub, 12, ui.sub, false));   // a child title is never bold (Basem, Jan 1)
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f); cp.setMarginStart(ui.dp(14)); cp.setMarginEnd(ui.dp(8)); r.addView(cl, cp);
        android.widget.Switch sw = new android.widget.Switch(this); sw.setChecked(on); ui.tint(sw); sw.setOnClickListener(l); r.addView(sw);
        r.setOnClickListener(l); return r;
    }
    private LinearLayout valueRow(String title, String sub, String value, View.OnClickListener l) {
        LinearLayout r = ui.hbox(); r.setPadding(0, ui.dp(10), 0, ui.dp(10));
        LinearLayout cl = ui.vbox(); cl.addView(ui.label(title, 15, ui.text, false)); cl.addView(ui.label(sub, 12, ui.sub, false));   // same weight as every other child row (Basem, Jan 1)
        r.addView(cl, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView tv = ui.label(value, 14, ui.primaryInk, true); tv.setPaddingRelative(ui.dp(8), 0, 0, 0); r.addView(tv);
        r.setOnClickListener(l); return r;
    }

    private String trimTol(float f) { return f == (int) f ? String.valueOf((int) f) : String.valueOf(f); }
    /** Join endpoint tolerance in metres; 0.25 m is the app default (Basem, Dec 29). */
    private static final String[] JOIN_TOL = {"0", "0.01", "0.05", "0.1", "0.25", "0.5", "1"};
    private String[] joinTolNames() {
        return new String[]{ui.t("Exact only", "مطابق تمامًا"), "1 cm", "5 cm", "10 cm", "25 cm", "50 cm", "1 m"};
    }
    /** How wide a gap may be and the line still reads as closed; -1 means no limit, the default (Basem, Dec 31). */
    private static final String[] CLOSE_GAP = {"-1", "0.25", "0.5", "1", "2", "5", "10"};
    private String[] closeGapNames() {
        return new String[]{ui.t("No limit", "بدون حدود"), "25 cm", "50 cm", "1 m", "2 m", "5 m", "10 m"};
    }
    private static String closeGapKey(float v) {
        String best = "-1"; double near = Double.MAX_VALUE;
        for (String s : CLOSE_GAP) { double d = Math.abs(Double.parseDouble(s) - v); if (d < near) { near = d; best = s; } }
        return best;
    }
    private String closeGapLabel(float v) {
        if (v < 0) return ui.t("No limit", "بدون حدود");
        return v < 1 ? Math.round(v * 100) + " cm" : trimTol(v) + " m";
    }

    private static String joinTolKey(float v) {
        String best = "0.25"; double near = Double.MAX_VALUE;
        for (String s : JOIN_TOL) { double d = Math.abs(Double.parseDouble(s) - v); if (d < near) { near = d; best = s; } }
        return best;
    }
    private String joinTolLabel(float v) {
        if (v <= 0) return ui.t("Exact only", "مطابق تمامًا");
        return v < 1 ? Math.round(v * 100) + " cm" : trimTol(v) + " m";
    }

    private interface StrCb { void on(String v); }

    private void optionSheet(String titleText, String[] vals, String[] names, String cur, StrCb cb) {
        optionSheet(titleText, vals, names, cur, null, cb);
    }

    private void optionSheet(String titleText, String[] vals, String[] names, String cur, Dialog parentSheet, StrCb cb) {
        LinearLayout b = ui.vbox(); Dialog[] h = new Dialog[1];
        for (int i = 0; i < vals.length; i++) {
            final int k = i; LinearLayout r = ui.hbox(); r.setPadding(0, ui.dp(13), 0, ui.dp(13));
            boolean on = vals[i].equals(cur);
            r.addView(ui.label(names[i], 15, ui.text, on), new LinearLayout.LayoutParams(0, -2, 1f));
            if (on) r.addView(icon("check", 22, ui.primaryInk));
            r.setOnClickListener(v -> { h[0].dismiss(); if (!vals[k].equals(cur)) cb.on(vals[k]); });
            b.addView(r);
        }
        h[0] = sheet(titleText, null, b, null, null, false, false, null, parentSheet);
    }

    private void aboutDialog() {
        LinearLayout c = ui.vbox(); c.setPadding(ui.dp(20), ui.dp(12), ui.dp(20), 0);
        c.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        c.addView(ui.label("B+ GeoCAD Studio  " + BuildConfig.VERSION_NAME, 16, ui.text, true));
        c.addView(ui.label(ui.t("Bplus Software · Basem Helmy", "Bplus Software · باسم حلمي"), 13, ui.sub, false));
        String[][] links = {{ui.t("Email", "البريد"), "mailto:basem.sadoun@gmail.com"}, {"Facebook", "https://www.facebook.com/share/1Dc1WUNHUF/"}, {"YouTube", "https://youtube.com/@basem.sadoun"}, {"GitHub", "https://github.com/Bplus-Software"}};
        LinearLayout row = null;
        for (int li = 0; li < links.length; li++) {
            String[] l = links[li];
            if (li % 2 == 0) { row = ui.hbox(); c.addView(row); }
            Button b = ui.button(l[0], false); b.setTextSize(14); b.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));
            b.setOnClickListener(v -> { try { startActivity(new Intent(l[1].startsWith("mailto") ? Intent.ACTION_SENDTO : Intent.ACTION_VIEW, Uri.parse(l[1]))); } catch (Exception ex) { Toast.makeText(this, ui.t("No app to open this", "لا يوجد تطبيق لفتحه"), Toast.LENGTH_SHORT).show(); } });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ui.dp(46), 1f); p.setMargins(ui.dp(3), ui.dp(6), ui.dp(3), ui.dp(2)); b.setPadding(ui.dp(8), 0, ui.dp(8), 0); row.addView(b, p);
        }
        TextView dua = ui.label(ui.t("Please pray for my late father (Helmi Saadoun) for mercy and forgiveness.", "الرجاء الدعاء لوالدي (حلمي سعدون) بالرحمة والمغفرة."), 16, ui.text, true); dua.setGravity(android.view.Gravity.CENTER);
        LinearLayout duaCard = ui.vbox(); duaCard.setBackground(ui.round(ui.chip, 14)); duaCard.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(14)); duaCard.addView(dua, new LinearLayout.LayoutParams(-1, -2));
        duaCard.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        c.addView(duaCard, ui.lp(-1, -2, 0, 14, 0, 10));
        c.addView(ui.label(ui.t("Maps: © OpenStreetMap contributors; imagery © Esri, Maxar, Earthstar Geographics.", "الخرائط: © مساهمو OpenStreetMap؛ الصور © Esri, Maxar, Earthstar Geographics."), 11, ui.sub, false));
        c.addView(ui.label(ui.t("Open source: GNU GPL v3 or later. Source: github.com/Bplus-Software/Bplus-GeoCAD-Studio", "برنامج مفتوح المصدر: رخصة GNU GPL الإصدار 3 أو أحدث. الشيفرة: github.com/Bplus-Software/Bplus-GeoCAD-Studio"), 11, ui.sub, false));
        c.addView(ui.label(ui.t("KSA-GRF17 (new Saudi national system) is treated as WGS84 UTM (the difference is below GPS accuracy). Old NGN / Ain el Abd 1970 uses a published datum shift with 10 to 20 m accuracy: reference only, not for staking. Other local datums are not supported.", "نظام KSA-GRF17 (الوطني السعودي الجديد) يُعامل كـ WGS84 UTM (الفرق أقل من دقة الـGPS). أما NGN القديم / عين العبد 1970 فيستخدم تحويلًا مرجعيًا منشورًا بدقة 10 إلى 20 م: للاطلاع فقط وليس للتوقيع. باقي الأنظمة المحلية غير مدعومة."), 11, ui.sub, false));
        ui.dlg(this).setView(c).setPositiveButton(ui.t("OK", "حسنًا"), null).show();
    }

    private void updateMessage(String title, String text) {
        ui.dlg(this).setTitle(title).setView(ui.msg(text)).setPositiveButton(ui.t("OK", "حسنًا"), null).show();
    }

    private void checkUpdates() {
        Toast.makeText(this, ui.t("Checking for updates...", "جارٍ التحقق من التحديثات..."), Toast.LENGTH_SHORT).show();
        Updater.check(this, (ok, msg, offer) -> {
            if (!ok) { updateMessage(ui.t("Could not check for updates", "تعذر التحقق من التحديثات"), msg.equals("Network problem") ? ui.t("Network problem. Check your internet connection and try again.", "مشكلة في الشبكة. تأكد من الاتصال بالإنترنت وحاول مرة أخرى.") : msg); return; }
            if (offer == null) { updateMessage(ui.t("Up to date", "التطبيق محدّث"), ui.t("You have the latest version.", "لديك أحدث إصدار.")); return; }
            updateSheet(offer);
        });
    }

    /** Update sheet with live progress: available -> downloading % -> verifying -> ready / failed. */
    private void updateSheet(final UpdateRules.Offer offer) {
        final LinearLayout body = ui.vbox(); final Dialog[] h = new Dialog[1];
        final String[] state = {"available"}; final int[] pct = {0}; final String[] err = {null};
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            body.removeAllViews();
            if (state[0].equals("available")) {
                Button b = ui.button(ui.t("Download", "تنزيل"), true);
                b.setOnClickListener(v -> {
                    if (!Updater.canInstall(this)) { Toast.makeText(this, ui.t("Allow B+ GeoCAD Studio to install apps, then tap Check for updates again", "اسمح للتطبيق بتثبيت التطبيقات ثم اضغط التحقق من التحديثات مرة أخرى"), Toast.LENGTH_LONG).show(); return; }
                    if (Updater.busy()) return;
                    state[0] = "downloading"; pct[0] = 0; draw[0].run();
                    Updater.download(this, offer, (st, p) -> { state[0] = st; pct[0] = p; draw[0].run(); }, (ok2, m2, o2) -> {
                        state[0] = ok2 ? "ready" : "failed"; if (!ok2) err[0] = m2; draw[0].run();
                    });
                });
                body.addView(b, ui.lp(-1, ui.dp(50), 0, 6, 0, 0));
                body.addView(textButton(ui.t("Later", "لاحقًا"), v -> h[0].dismiss()), new LinearLayout.LayoutParams(-1, -2));
            } else if (state[0].equals("downloading") || state[0].equals("verifying")) {
                ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                pb.setMax(100); pb.setIndeterminate(state[0].equals("verifying")); if (!pb.isIndeterminate()) pb.setProgress(pct[0]);
                body.addView(pb, ui.lp(-1, -2, 0, 14, 0, 6));
                body.addView(ui.label(state[0].equals("verifying") ? ui.t("Verifying the file...", "التحقق من الملف...") : ui.t("Downloading... ", "جارٍ التنزيل... ") + pct[0] + "%", 13, ui.sub, false), ui.lp(-1, -2, 0, 0, 0, 8));
            } else if (state[0].equals("ready")) {
                body.addView(ui.label(ui.t("Ready to install. Confirm the install on the next screen.", "جاهز للتثبيت. أكّد التثبيت في الشاشة التالية."), 14, ui.text, false), ui.lp(-1, -2, 0, 8, 0, 10));
                Button b = ui.button(ui.t("Done", "تم"), true); b.setOnClickListener(v -> h[0].dismiss());
                body.addView(b, ui.lp(-1, ui.dp(50), 0, 4, 0, 0));
            } else {
                TextView m = ui.label(ui.t("Update failed: ", "فشل التحديث: ") + err[0], 14, 0xFFD64545, false); body.addView(m, ui.lp(-1, -2, 0, 8, 0, 10));
                Button b = ui.button(ui.t("Try again", "حاول مرة أخرى"), true); b.setOnClickListener(v -> { state[0] = "available"; draw[0].run(); });
                body.addView(b, ui.lp(-1, ui.dp(50), 0, 4, 0, 0));
                body.addView(textButton(ui.t("Cancel", "إلغاء"), v -> h[0].dismiss()), new LinearLayout.LayoutParams(-1, -2));
            }
        };
        draw[0].run();
        h[0] = sheet(ui.t("Update available", "تحديث متاح"), "B+ GeoCAD Studio " + offer.version, body, null, null);
    }

    // ---------------------------------------------------------------- location + sensors
    private void startLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        try {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this);
            else Toast.makeText(this, ui.t("Turn on location (GPS)", "شغّل الموقع (GPS)"), Toast.LENGTH_LONG).show();
            Location last = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if(last != null && isMockFix(last)) onLocationChanged(last);
            else if (!fieldBlocked() && last != null && System.currentTimeMillis() - last.getTime() < 60000) loc = last;
        } catch (SecurityException ignored) { }
    }

    private void startHeadingSensor() {
        Sensor rv=sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        headingSensorRegistered=rv!=null&&sm.registerListener(this,rv,SensorManager.SENSOR_DELAY_UI);
    }

    Location previewLocation() {
        if (loc == null || fieldBlocked() || isMockFix(loc) || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null;
        double lat = loc.getLatitude(), lon = loc.getLongitude();
        if (!KmzViewLibrary.valid(lon, lat)) return null;
        long age = android.os.SystemClock.elapsedRealtimeNanos() - loc.getElapsedRealtimeNanos();
        return loc.getElapsedRealtimeNanos() > 0 && age >= 0 && age <= 60_000_000_000L ? loc : null;
    }
    void preparePreviewLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQ_LOC);
    }
    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (rc == REQ_LOC) { if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) startLocation(); else Toast.makeText(this, ui.t("Location permission is needed for guidance", "إذن الموقع مطلوب للتوجيه"), Toast.LENGTH_LONG).show(); }
    }

    @Override protected void onResume() { super.onResume(); mapForeground=true; map.onResume(); if(kmzViewer!=null)kmzViewer.activityResumed(); MockLocationService.fieldListener=fieldMonitor; refreshFieldSimulation(); startHeadingSensor(); startLocation(); }
    @Override protected void onDestroy() { if(MockLocationService.fieldListener==fieldMonitor)MockLocationService.fieldListener=null; if(mockUi!=null)mockUi.close(); if(earthwork!=null)earthwork.close(); if(gradeUi!=null)gradeUi.close(); if(kmzViewer!=null)kmzViewer.close(); if(elementLabelMenu!=null)elementLabelMenu.close(); dismissSheet(); stopPlaceSearch(); super.onDestroy(); }
    @Override protected void onPause() { super.onPause(); mapForeground=false; ((FollowMapView)map).clearTouch(); if(MockLocationService.fieldListener==fieldMonitor)MockLocationService.fieldListener=null; map.onPause(); try { lm.removeUpdates(this); } catch (Exception ignored) { } sm.unregisterListener(this);headingSensorRegistered=false;trueMapHeadingAt=0; if (kmzViewer != null) kmzViewer.activityPaused(); }

    private static boolean isMockFix(Location l){ return Build.VERSION.SDK_INT>=31 ? l.isMock() : l.isFromMockProvider(); }
    private boolean fieldBlocked(){return MockLocationService.blocks() || foreignMock || fieldMinFixNs!=0;}
    private String fieldMessage(){
        if(MockLocationService.state==MockLocationService.State.RESET_NEEDED)return ui.t("Simulation reset not confirmed. Field GPS paused.","لم يتأكد استعادة الموقع. العمل الميداني متوقف.");
        if(MockLocationService.inFlight() || foreignMock)return ui.t("Simulated location. Field GPS paused.","موقع محاكى. العمل الميداني متوقف.");
        return ui.t("Waiting for a fresh real GPS fix.","بانتظار قراءة موقع حقيقية جديدة.");
    }
    void refreshFieldSimulation(){
        boolean was=loc!=null;
        if(fieldMockGeneration!=MockLocationService.generation){
            fieldMockGeneration=MockLocationService.generation;
            if(fieldMockGeneration!=0)fieldMinFixNs=Math.max(fieldMinFixNs,MockLocationService.endedNs);
        }
        if(MockLocationService.endedNs>0 && MockLocationService.endedNs>lastHandledMockEnd){
            fieldMinFixNs=Math.max(fieldMinFixNs,MockLocationService.endedNs);lastHandledMockEnd=MockLocationService.endedNs; foreignMock=false;
        }
        boolean block=fieldBlocked(); if(block)loc=null;
        if(fieldMapBanner!=null){
            fieldMapBanner.setVisibility(block?View.VISIBLE:View.GONE);
            if(block && !fieldMessage().contentEquals(fieldMapBanner.getText()))fieldMapBanner.setText(fieldMessage());
        }
        if (block && kmzViewer != null) kmzViewer.gps(null);
        if(was&&block){updateGuide();updateSelCard();if(map!=null)map.invalidate();}
    }
    private long lastHandledMockEnd;

    private String declinedCountry = "";
    private boolean askingCountry;
    private void maybeAutoCountry(Location l) {
        if (!store.prefs.getBoolean("autoCountry", true) || askingCountry || l.getAccuracy() > 200) return;
        String d = CrsCatalog.detect(l.getLatitude(), l.getLongitude());
        if (d == null || d.equals(country()) || d.equals(declinedCountry)) return;
        askingCountry = true;
        int i = java.util.Arrays.asList(CrsCatalog.COUNTRY_CODES).indexOf(d);
        ui.dlg(this).setTitle(ui.t("Country detected", "تم تحديد الدولة"))
                .setView(ui.msg(ui.t("Your location looks like ", "موقعك يبدو في ") + (ui.ar ? CrsCatalog.COUNTRY_AR[i] : CrsCatalog.COUNTRY_EN[i]) + ui.t(". Switch the country list to it? (Near borders this can be wrong.)", ". تغيير قائمة الدولة؟ (قرب الحدود ممكن يكون غير دقيق.)")))
                .setPositiveButton(ui.t("Switch", "تغيير"), (x, w) -> { store.prefs.edit().putString("country", d).apply(); askingCountry = false; })
                .setNegativeButton(ui.t("Keep current", "إبقاء الحالية"), (x, w) -> { declinedCountry = d; askingCountry = false; })
                .setOnCancelListener(x -> { declinedCountry = d; askingCountry = false; }).show();
    }

    @Override public void onLocationChanged(Location l) {
        if(l==null)return;
        refreshFieldSimulation();
        if(isMockFix(l)){
            if(MockLocationService.endedNs!=0 && l.getElapsedRealtimeNanos()<=MockLocationService.endedNs)return;
            foreignMock=true;fieldMinFixNs=Math.max(fieldMinFixNs,android.os.SystemClock.elapsedRealtimeNanos());refreshFieldSimulation();
            updateGuide();updateSelCard();if(map!=null)map.invalidate();return;
        }
        if(MockLocationService.blocks() || (fieldMinFixNs!=0 && l.getElapsedRealtimeNanos()<=fieldMinFixNs))return;
        foreignMock=false;fieldMinFixNs=0;MockLocationService.freshReceived(this);refreshFieldSimulation();
        loc = l; if (kmzViewer != null) kmzViewer.gps(previewLocation());
        if (kmzViewer == null || !kmzViewer.isOpen()) maybeAutoCountry(l);
        updateGuide(); updateSelCard(); if (map != null) map.invalidate();
        if (mapFollow != null && following()) mapFollow.onFix(previewLocation());
    }
    @Override public void onProviderEnabled(String p) { startLocation(); }
    @Override public void onProviderDisabled(String p) { if (LocationManager.GPS_PROVIDER.equals(p) && kmzViewer != null) kmzViewer.gps(null); }
    @Override public void onStatusChanged(String p, int s, Bundle b) { }

    private final float[] rot = new float[9], screenRot=new float[9], ori = new float[3];
    private long declinationFix;
    private float declination;
    @Override public void onSensorChanged(SensorEvent e) {
        if(!mapForeground||e.values.length<3)return;
        SensorManager.getRotationMatrixFromVector(rot,e.values);
        int rotation=getWindowManager().getDefaultDisplay().getRotation();
        boolean remapped=false;
        if(rotation==Surface.ROTATION_90)remapped=SensorManager.remapCoordinateSystem(rot,SensorManager.AXIS_Y,SensorManager.AXIS_MINUS_X,screenRot);
        else if(rotation==Surface.ROTATION_180)remapped=SensorManager.remapCoordinateSystem(rot,SensorManager.AXIS_MINUS_X,SensorManager.AXIS_MINUS_Y,screenRot);
        else if(rotation==Surface.ROTATION_270)remapped=SensorManager.remapCoordinateSystem(rot,SensorManager.AXIS_MINUS_Y,SensorManager.AXIS_X,screenRot);
        SensorManager.getOrientation(remapped?screenRot:rot,ori);
        float az=(float)Math.toDegrees(ori[0]);if(!Float.isFinite(az))return;
        Location fix=previewLocation();
        if(fix!=null && declinationFix!=fix.getElapsedRealtimeNanos()) {
            declination=new GeomagneticField((float)fix.getLatitude(),(float)fix.getLongitude(),(float)fix.getAltitude(),System.currentTimeMillis()).getDeclination();
            declinationFix=fix.getElapsedRealtimeNanos();
        }
        if(fix!=null && e.accuracy!=SensorManager.SENSOR_STATUS_UNRELIABLE) {
            // Do not claim a magnetic bearing is geographic north when true-north correction is unavailable.
            final long now=SystemClock.elapsedRealtime(); final float corrected=MapHeading.wrap(az+declination);
            trueMapHeading=now-trueMapHeadingAt>3000||trueMapHeadingAt==0?corrected:MapHeading.wrap(trueMapHeading+MapHeading.delta(corrected,trueMapHeading)*.35f);
            trueMapHeadingAt=now;applyPhoneHeading(trueMapHeading);if(kmzViewer!=null)kmzViewer.phoneHeading(trueMapHeading);
        }else trueMapHeadingAt=0;
        if(loc!=null)az+=fix!=null?declination:new GeomagneticField((float)loc.getLatitude(),(float)loc.getLongitude(),(float)loc.getAltitude(),System.currentTimeMillis()).getDeclination();
        az=MapHeading.wrap(az);
        if(!hasHeading){heading=az;hasHeading=true;}
        else heading=MapHeading.wrap(heading+MapHeading.delta(az,heading)*.2f);
        if(guiding)updateGuide();
    }
    @Override public void onAccuracyChanged(Sensor s, int a) { }
}
