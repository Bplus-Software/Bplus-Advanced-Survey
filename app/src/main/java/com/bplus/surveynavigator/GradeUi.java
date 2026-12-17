// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.app.Dialog;
import android.content.Context;
import android.content.ActivityNotFoundException;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.method.DigitsKeyListener;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

/** Calculator and export session only; there are no reads from or writes to survey points. */
final class GradeUi {
    private final MainActivity a;
    private final Ui u;
    private final String[] values = {"", "", "", ""};
    private final EditText[] fields = new EditText[4];
    private Dialog dialog;
    private GradeStations result;
    private Thread writer;
    private Button pdf, csv;
    private TextView status;

    GradeUi(MainActivity a) { this.a = a; u = a.ui; }
    private String t(String en, String ar) { return u.t(en, ar); }
    private int d(int v) { return u.dp(v); }
    private int panel() { return u.dark ? 0xff1b232b : Color.WHITE; }
    private int sub() { return u.dark ? 0xffb6c5d3 : 0xff526577; }
    private int accent() { return u.dark ? 0xff9ac7f2 : 0xff275e98; }
    private int tint() { return u.dark ? 0xff26394c : 0xffedf3fa; }
    private String n(String s) { return GradePdf.identifier(s); }
    private String metres(java.math.BigDecimal value, boolean fixed, boolean sign) {
        return n(GradeStations.metres(value, fixed, sign, u.ar));
    }
    private GradientDrawable box(int color, int radius, int edge) {
        GradientDrawable b = u.round(color, radius);
        if (edge != 0) b.setStroke(d(1), edge);
        return b;
    }
    private TextView text(String s, int sp, int color, boolean bold) { return u.label(s, sp, color, bold); }
    private void add(LinearLayout host, View child, int top) { host.addView(child, u.lp(-1, -2, 0, top, 0, 0)); }
    private LinearLayout card() {
        LinearLayout group = u.vbox(); group.setPadding(d(12), d(9), d(12), d(9));
        group.setBackground(box(panel(), 14, u.line)); return group;
    }
    private Button button(String caption, boolean primary, Runnable action) {
        Button b = u.button(caption, primary);
        b.setBackground(box(primary ? 0xff326eaa : panel(), 10, primary ? 0 : accent()));
        b.setTextColor(primary ? Color.WHITE : accent()); b.setMinimumHeight(d(46));
        b.setPadding(d(8), d(6), d(8), d(6)); b.setOnClickListener(v -> action.run());
        return b;
    }

    void open() {
        if (dialog != null) return;
        dialog = new Dialog(a) { @Override public void onBackPressed() { back(); } };
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(v -> { cancelExport(); dialog = null; });
        setup(); dialog.show();
        Window w = dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(u.bg)); w.setLayout(-1, -1);
        w.setStatusBarColor(panel()); w.setNavigationBarColor(panel());
        if (!u.dark) w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }
    void close() { cancelExport(); if (dialog != null) dialog.dismiss(); }
    private void back() {
        if (result == null) close();
        else { cancelExport(); result = null; setup(); }
    }
    private void cancelExport() { if (writer != null) writer.interrupt(); writer = null; }
    private LinearLayout page(String title) {
        LinearLayout root = u.vbox(); root.setBackgroundColor(u.bg);
        root.setLayoutDirection(u.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        root.setFocusableInTouchMode(true);
        LinearLayout head = u.hbox(); head.setBackgroundColor(panel()); head.setPaddingRelative(d(4), d(4), d(13), d(4));
        android.widget.FrameLayout back = new android.widget.FrameLayout(a);
        back.setContentDescription(t("Back", "رجوع")); back.setFocusable(true);
        back.addView(new Icon(a, u.ar ? "next" : "prev", accent()), new android.widget.FrameLayout.LayoutParams(d(24), d(24), Gravity.CENTER));
        back.setOnClickListener(v -> back()); head.addView(back, new LinearLayout.LayoutParams(d(46), d(46)));
        TextView tag = text(title, 22, u.text, true); if (android.os.Build.VERSION.SDK_INT >= 28) tag.setAccessibilityHeading(true);
        head.addView(tag, new LinearLayout.LayoutParams(0, -2, 1)); add(root, head, 0); root.addView(u.divider());
        return root;
    }
    private LinearLayout footer(LinearLayout root) {
        root.addView(u.divider()); LinearLayout f = u.vbox(); f.setBackgroundColor(panel()); f.setPadding(d(13), d(8), d(13), d(7)); add(root, f, 0); return f;
    }
    private void show(LinearLayout root) { dialog.setContentView(root); root.requestFocus(); }

    private void setup() {
        LinearLayout root = page(t("Grade calculator", "حساب الميول"));
        ScrollView scroll = new ScrollView(a); scroll.setFillViewport(true);
        LinearLayout body = u.vbox(); body.setPadding(d(13), d(11), d(13), d(10));
        scroll.addView(body); root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        add(body, text(t("Calculate station elevations along a constant grade.", "احسب مناسيب المحطات على ميل ثابت بين البداية والنهاية."), 13, sub(), false), 0);
        LinearLayout elevations = card(); add(body, elevations, 10);
        add(elevations, text(t("Elevations", "المناسيب"), 16, u.text, true), 0);
        field(elevations, GradeStations.START, t("Start elevation", "منسوب البداية"));
        field(elevations, GradeStations.END, t("End elevation", "منسوب النهاية"));
        LinearLayout distances = card(); add(body, distances, 10);
        add(distances, text(t("Horizontal distances", "المسافات الأفقية"), 16, u.text, true), 0);
        field(distances, GradeStations.LENGTH, t("Total horizontal length", "الطول الأفقي الكلي"));
        field(distances, GradeStations.INTERVAL, t("Station interval", "المسافة بين المحطات"));
        String start = n(GradeStations.local("0+000", u.ar));
        add(body, text(t("Stations start at " + start + ". The end station is always included.",
                "تبدأ المحطات من " + start + "، وتُدرج محطة النهاية دائمًا."), 13, sub(), false), 9);
        add(footer(root), button(t("Calculate stations", "احسب المحطات"), true, this::calculate), 0);
        show(root);
    }
    private void field(LinearLayout host, int index, String name) {
        TextView label = text(name, 13, sub(), false); add(host, label, 4);
        LinearLayout row = u.hbox(); row.setBackground(box(u.dark ? 0xff25313d : 0xfff0f4f9, 8, 0));
        row.setPaddingRelative(d(7), 0, d(8), 0);
        EditText e = new EditText(a); fields[index] = e; e.setId(View.generateViewId()); e.setTag("grade-field-" + index);
        label.setLabelFor(e.getId()); e.setTextColor(u.text); e.setTextSize(16); e.setSingleLine(true);
        e.setBackgroundColor(Color.TRANSPARENT); e.setPaddingRelative(d(3), d(5), d(4), d(5));
        e.setGravity((u.ar ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL); e.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY); e.setTextDirection(View.TEXT_DIRECTION_LTR);
        e.setKeyListener(DigitsKeyListener.getInstance("0123456789٠١٢٣٤٥٦٧٨٩۰۱۲۳۴۵۶۷۸۹+−-.٫"));
        e.setRawInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | (index < GradeStations.LENGTH ? InputType.TYPE_NUMBER_FLAG_SIGNED : 0));
        e.setMinimumHeight(d(42)); e.setText(values[index]); row.addView(e, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(text(t("m", "متر"), 12, sub(), false)); add(host, row, 2);
    }
    private void calculate() {
        for (int i = 0; i < values.length; i++) { fields[i].setError(null); values[i] = fields[i].getText().toString(); }
        GradeStations ready;
        try { ready = GradeStations.calculate(values); }
        catch (GradeStations.InputError e) {
            EditText field = fields[e.field]; field.requestFocus();
            String msg;
            if (e.reason == GradeStations.NON_POSITIVE) msg = t("Enter a distance greater than zero.", "أدخل مسافة أكبر من الصفر.");
            else if (e.reason == GradeStations.TOO_MANY) msg = t("Use a larger interval (up to 1,001 stations).", "زِد المسافة بين المحطات (الحد الأقصى ١٠٠١ محطة).");
            else msg = t("Enter a number with up to 9 whole digits and 3 decimal places.", "أدخل رقمًا بحد أقصى ٩ خانات قبل الفاصلة و٣ بعدها.");
            field.setError(msg); return;
        }
        View focus = dialog.getCurrentFocus();
        if (focus != null) ((InputMethodManager)a.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(focus.getWindowToken(), 0);
        result = ready; results();
    }
    private void metric(LinearLayout band, String title, String value, String detail) {
        LinearLayout col = u.vbox(); col.setPaddingRelative(0, 0, d(5), 0);
        add(col, text(title, 12, sub(), false), 0);
        add(col, text(value, 22, accent(), true), 1);
        if (!detail.isEmpty()) add(col, text(detail, 13, sub(), false), 0);
        band.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
    }
    private LinearLayout listSection(int top, int bottom) {
        LinearLayout v = u.vbox(); v.setPadding(d(13), d(top), d(13), d(bottom)); return v;
    }
    private void results() {
        GradeStations g = result; String unit = t(" m", " م");
        LinearLayout root = page(t("Station sheet", "جدول المحطات"));
        ListView list = new ListView(a); list.setDivider(null); list.setTag("grade-station-list");
        list.setClipToPadding(false); list.setVerticalScrollBarEnabled(false);
        LinearLayout header = listSection(11, 0);
        LinearLayout summary = card(); LinearLayout band = u.hbox(); band.setGravity(Gravity.TOP);
        metric(band, t("Grade", "الميل"), n(g.grade(u.ar)), g.direction(u.ar));
        metric(band, t("Elevation difference", "فرق المنسوب"), metres(g.difference, true, true) + unit, "");
        add(summary, band, 0);
        add(summary, text(t("Length: ", "الطول: ") + metres(g.length, false, false) + unit
                + t(" · Interval: ", " · المسافة بين المحطات: ") + metres(g.interval, false, false) + unit, 12, sub(), false), 4);
        add(header, summary, 0);
        LinearLayout columnHead = u.vbox(); columnHead.setBackground(box(panel(), 10, 0));
        TextView sheet = text(t("Stations and elevations", "المحطات والمناسيب"), 16, u.text, true);
        sheet.setPaddingRelative(d(12), d(6), d(12), d(5)); add(columnHead, sheet, 0);
        add(columnHead, row(t("Station", "المحطة"), t("Elevation (m)", "المنسوب (م)"), "", true, true), 0);
        add(header, columnHead, 9); list.addHeaderView(header, null, false);
        LinearLayout notes = listSection(0, 9);
        if (g.lastInterval.compareTo(g.interval) < 0) {
            TextView shortSpan = text(t("Shorter final interval: ", "المسافة الأقصر إلى محطة النهاية: ")
                    + metres(g.lastInterval, false, false) + unit, 12, sub(), false);
            shortSpan.setBackground(box(panel(), 0, 0)); shortSpan.setPaddingRelative(d(12), d(4), d(12), d(5)); add(notes, shortSpan, 0);
        }
        add(notes, text(t("Calculated elevations, not surveyed points.", "مناسيب محسوبة، وليست نقاطًا مرفوعة."), 12, sub(), false), 6);
        list.addFooterView(notes, null, false);
        list.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return g.size; }
            @Override public Object getItem(int i) { return g.station(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public boolean isEnabled(int i) { return false; }
            @Override public View getView(int i, View old, ViewGroup parent) {
                LinearLayout outer = old == null ? listSection(0, 0) : (LinearLayout)old;
                if (old != null) outer.removeAllViews();
                String mark = i == 0 ? t("Start", "البداية") : i == g.size - 1 ? t("End", "النهاية") : "";
                add(outer, row(n(g.chainage(i, u.ar)), metres(g.elevation(i), true, false), mark, !mark.isEmpty(), false), 0);
                outer.addView(u.divider()); return outer;
            }
        });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout foot = footer(root), actions = u.hbox();
        pdf = button(t("Save PDF", "حفظ PDF"), true, this::exportPdf); pdf.setTag("grade-pdf");
        csv = button(t("Save CSV", "حفظ CSV"), false, () -> save(g.csv(u.ar), "text/csv", SurveyReportName.now(SurveyReportName.Format.STATIONS_CSV))); csv.setTag("grade-csv");
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -2, 1); right.setMarginEnd(d(8));
        actions.addView(pdf, right); actions.addView(csv, new LinearLayout.LayoutParams(0, -2, 1)); add(foot, actions, 0);
        status = text("", 13, sub(), false); status.setVisibility(View.GONE); add(foot, status, 3);
        Button back = button(t("Back to inputs", "العودة إلى المدخلات"), false, this::back);
        back.setBackgroundColor(Color.TRANSPARENT); back.setMinimumHeight(d(38)); add(foot, back, 1);
        show(root);
    }
    private LinearLayout row(String station, String height, String mark, boolean bold, boolean header) {
        LinearLayout r = u.hbox(); r.setBackgroundColor(header ? tint() : panel());
        r.setPaddingRelative(d(12), d(1), d(12), d(1)); r.setMinimumHeight(d(30));
        LinearLayout stationGroup = u.vbox(); stationGroup.setPaddingRelative(0, 0, d(4), 0);
        int color = header || bold ? accent() : u.text;
        TextView chain = text(station, header ? 13 : 14, color, bold); add(stationGroup, chain, 0);
        if (!mark.isEmpty()) add(stationGroup, text(mark, 10, sub(), false), 0);
        r.addView(stationGroup, new LinearLayout.LayoutParams(0, -2, 1));
        TextView z = text(height, header ? 13 : 14, color, bold); z.setGravity(Gravity.END | Gravity.CENTER_VERTICAL); z.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_END);
        r.addView(z, new LinearLayout.LayoutParams(0, -2, 1)); return r;
    }
    private void save(byte[] data, String format, String name) {
        try { a.saveBytes(data, format, name); }
        catch (ActivityNotFoundException e) { message(t("No file picker is available on this device.", "لا يتوفر منتقي ملفات على هذا الجهاز.")); }
    }
    private void message(String s) { status.setText(s); status.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE); }
    private void exportPdf() {
        if (result == null || writer != null) return;
        GradeStations g = result;
        String filename = SurveyReportName.now(SurveyReportName.Format.STATIONS_PDF);
        Dialog target = dialog;
        message(t("Preparing PDF…", "جارٍ تجهيز PDF…")); pdf.setEnabled(false); csv.setEnabled(false);
        writer = new Thread(() -> {
            byte[] payload = null;
            try { payload = GradePdf.build(g, u.ar); } catch (java.io.IOException | RuntimeException ignored) { }
            byte[] report = payload;
            Thread work = Thread.currentThread();
            a.runOnUiThread(() -> {
                if (writer != work) return;
                writer = null;
                if (dialog != target || result != g) return;
                pdf.setEnabled(true); csv.setEnabled(true);
                if (report == null) message(t("Could not prepare the PDF. Try again.", "تعذّر تجهيز PDF. حاول مرة أخرى."));
                else { message(""); save(report, "application/pdf", filename); }
            });
        }, "survey-grade-pdf");
        writer.start();
    }
}
