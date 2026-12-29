// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Coordinate conversion screen (approved mockup, Dec 8): single point and whole-project CSV. */
final class ConvertUi {
    private final MainActivity a; private final Ui ui; private final Store store;
    private String fromKey = "GEO", toKey;
    private EditText f1, f2, f3;                 // lat/lon or E/N input fields + optional elevation (ellipsoidal h)
    private TextView f1l, f2l;
    private double resE, resN, resZ; private boolean hasRes, hasZ;
    private int mode;                    // 0 single point, 1 point list (CSV), 2 all project points
    private final List<String[]> listRows = new ArrayList<>();   // converted list rows: name, c1, c2, z (z may be "")
    private int listTotal, listSkipped;
    private Dialog current;

    ConvertUi(MainActivity act) { a = act; ui = act.ui; store = act.store; toKey = store.crsKey(); if (toKey.equals("GEO")) toKey = "UTM:38"; }

    private String t(String en, String ar) { return ui.t(en, ar); }
    private static String f3(double v) { return String.format(Locale.US, "%.3f", v); }
    private static String f6(double v) { return String.format(Locale.US, "%.6f", v); }
    private boolean fromGeo() { return Crs.fromKey(fromKey).geographic; }
    private boolean toGeo() { return Crs.fromKey(toKey).geographic; }
    private String nameOf(String key) {
        for (CrsCatalog.Item i : CrsCatalog.list(a.country(), "")) if (i.key.equals(key)) return i.name(ui.ar);
        return key;
    }

    void open() {
        a.activeConvert = this;
        LinearLayout body = ui.vbox();
        build(body);
        current = a.sheet(t("Coordinate conversion", "تحويل الإحداثيات"), t("Between geographic, UTM and project systems", "بين الجغرافي و UTM وأنظمة المشروع"), body, null, null);
    }
    private void redraw() { if (current != null) { current.dismiss(); open(); } }

    private TextView chip(String label, boolean on, View.OnClickListener cb) {
        TextView tv = ui.label(label, 13, on ? ui.onPrimary : ui.primaryInk, false);
        tv.setBackground(on ? ui.round(ui.primary, 16) : ui.round(ui.chip, 16));
        tv.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMarginEnd(ui.dp(6)); lp.topMargin = ui.dp(4); lp.bottomMargin = ui.dp(4); tv.setLayoutParams(lp);
        tv.setOnClickListener(cb);
        return tv;
    }
    private void addRow(LinearLayout body, View v) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = ui.dp(6); body.addView(v, lp); }

    private LinearLayout pickRow(String value, View.OnClickListener cb) {
        LinearLayout r = ui.hbox(); r.setBackground(ui.round(ui.chip, 12)); r.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
        TextView v = ui.label(value, 14, ui.text, true);
        r.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(a.icon(ui.ar ? "prev" : "next", 18, ui.sub)); r.setOnClickListener(cb);
        return r;
    }

    /** Picker row with the height-type label under the system name (approved mockup, Dec 8). */
    private LinearLayout pickRowH(String value, boolean inputSide, View.OnClickListener cb) {
        LinearLayout r = ui.hbox(); r.setBackground(ui.round(ui.chip, 12)); r.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
        LinearLayout col = ui.vbox();
        col.addView(ui.label(value, 14, ui.text, true));
        col.addView(ui.label(inputSide ? t("Height: ellipsoidal (GPS)", "المنسوب: إهليجي (GPS)") : t("Height: above sea level (geoid ", "المنسوب: فوق سطح البحر (جيود ") + (inputSide ? "" : Geoid.active(a).label(ui) + ")"), 11, ui.sub, false));
        r.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(a.icon(ui.ar ? "prev" : "next", 18, ui.sub)); r.setOnClickListener(cb);
        return r;
    }

    private void build(LinearLayout body) {
        LinearLayout mc = ui.hbox();
        mc.addView(chip(t("Single point", "نقطة واحدة"), mode == 0, v -> { mode = 0; redraw(); }));
        mc.addView(chip(t("Point list (CSV)", "قائمة نقاط (CSV)"), mode == 1, v -> { mode = 1; redraw(); }));
        mc.addView(chip(t("All project points", "كل نقاط المشروع"), mode == 2, v -> { mode = 2; redraw(); }));
        addRow(body, mc);
        if (mode == 1) { buildList(body); return; }
        if (mode == 2) { buildBatch(body); return; }

        // from / to pickers with a swap row between
        addRow(body, ui.label(t("From (input system)", "من: نظام الإدخال"), 11, ui.sub, false));
        addRow(body, pickRowH(nameOf(fromKey), true, v -> pickSystem(true)));
        LinearLayout sw = ui.hbox(); sw.setGravity(android.view.Gravity.CENTER);
        TextView s = ui.label("⇅", 22, ui.primaryInk, true); s.setPadding(0, ui.dp(2), 0, ui.dp(2));
        s.setOnClickListener(v -> { String k = fromKey; fromKey = toKey; toKey = k; hasRes = false; listRows.clear(); listTotal = listSkipped = 0; redraw(); });
        sw.addView(s); addRow(body, sw);
        addRow(body, ui.label(t("To (output system)", "إلى: نظام الإخراج"), 11, ui.sub, false));
        addRow(body, pickRowH(nameOf(toKey), false, v -> pickSystem(false)));

        // input
        addRow(body, ui.label(t("Input", "الإدخال"), 11, ui.sub, false));
        LinearLayout card = ui.vbox(); card.setBackground(ui.round(ui.chip, 12)); card.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(10));
        LinearLayout fields = ui.hbox();
        LinearLayout c1 = ui.vbox(); f1l = ui.label(fromGeo() ? t("Latitude (deg)", "خط العرض بالدرجات") : t("Easting (m)", "الشرقيات (م)"), 11, ui.sub, false); c1.addView(f1l);
        f1 = a.edit("", true); f1.setTextDirection(View.TEXT_DIRECTION_LTR); c1.addView(f1);
        LinearLayout c2 = ui.vbox(); f2l = ui.label(fromGeo() ? t("Longitude (deg)", "خط الطول بالدرجات") : t("Northing (m)", "الشماليات (م)"), 11, ui.sub, false); c2.addView(f2l);
        f2 = a.edit("", true); f2.setTextDirection(View.TEXT_DIRECTION_LTR); c2.addView(f2);
        fields.addView(c1, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams c2p = new LinearLayout.LayoutParams(0, -2, 1f); c2p.setMarginStart(ui.dp(8)); fields.addView(c2, c2p);
        card.addView(fields);
        LinearLayout ez = ui.hbox(); ez.setPadding(0, ui.dp(6), 0, 0);
        f3 = a.edit("", true); f3.setTextDirection(View.TEXT_DIRECTION_LTR); ez.addView(f3, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView ezl = ui.label(t("Elevation (m, optional)", "المنسوب (م، اختياري)"), 11, ui.sub, false); ezl.setPaddingRelative(ui.dp(10), 0, 0, 0); ez.addView(ezl);
        card.addView(ez);
        TextView pick = chip(t("or pick a project point", "أو اختر نقطة من المشروع"), false, v -> pickPoint());
        card.addView(pick);
        addRow(body, card);

        Button go = ui.button(t("Convert", "حوّل"), true);
        go.setOnClickListener(v -> convert());
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, ui.dp(50)); gp.topMargin = ui.dp(8); body.addView(go, gp);

        // result
        if (hasRes) {
            addRow(body, ui.label(t("Result", "النتيجة"), 11, ui.sub, false));
            LinearLayout rc = ui.vbox(); rc.setBackground(ui.round(ui.chip, 12)); rc.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
            TextView sys = ui.label(nameOf(toKey), 13, ui.text, true); rc.addView(sys);
            TextView val = ui.fitLine(resultText(), 16, ui.text, true); val.setTextDirection(View.TEXT_DIRECTION_LTR); val.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); rc.addView(val);
            if (hasZ) {
                TextView zv = ui.label("Z:" + Geoid.fmt2(resZ) + t(" m above sea level", " م فوق سطح البحر"), 15, 0xFF2F9E44, true); zv.setTextDirection(View.TEXT_DIRECTION_LTR); zv.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); rc.addView(zv);
                Geoid g = Geoid.active(a);
                rc.addView(ui.label(t("Height converted with geoid ", "المنسوب محوّل بجيود ") + g.label(ui) + " · " + g.accuracy(ui) + t(", not for precise leveling", "، ليس للميزانية الدقيقة"), 11, ui.sub, false));
            }
            addRow(body, rc);
            LinearLayout r2 = ui.hbox();
            Button save = ui.button(t("Save as new point", "حفظ كنقطة جديدة"), false); save.setOnClickListener(v -> savePoint());
            Button copy = ui.button(t("Copy result", "نسخ النتيجة"), false); copy.setOnClickListener(v -> {
                ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("coordinates", nameOf(toKey) + "  " + resultText()));
                Toast.makeText(a, t("Copied", "تم النسخ"), Toast.LENGTH_SHORT).show();
            });
            r2.addView(save, new LinearLayout.LayoutParams(0, ui.dp(48), 1f));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ui.dp(48), 1f); cp.setMarginStart(ui.dp(8)); r2.addView(copy, cp);
            addRow(body, r2);
        }

    }

    // batch mode: every project point to one target system, exported as CSV (approved placement: top chip)
    private void buildBatch(LinearLayout body) {
        addRow(body, ui.label(t("Convert every point in the project to one system and export a CSV. Original points are not changed.", "تحويل كل نقاط المشروع إلى نظام واحد وتصديرها CSV. لا يتم تعديل النقاط الأصلية."), 12, ui.sub, false));
        addRow(body, ui.label(t("To (output system)", "إلى: نظام الإخراج"), 11, ui.sub, false));
        addRow(body, pickRow(nameOf(toKey), v -> pickSystem(false)));
        Button go = ui.button(t("Convert and export CSV", "حوّل وصدّر CSV"), true);
        go.setOnClickListener(v -> batch());
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, ui.dp(50)); gp.topMargin = ui.dp(10); body.addView(go, gp);
    }

    private String resultText() {
        if (toGeo()) return f6(resN) + ",  " + f6(resE) + "  " + t("(lat, lon)", "(عرض، طول)");
        return "E:" + f3(resE) + "   N:" + f3(resN);   // colon after the letter (Basem, Dec 10)
    }

    private void pickSystem(boolean isFrom) {
        List<CrsCatalog.Item> items = CrsCatalog.list(a.country(), "");
        String[] nm = new String[items.size()];
        for (int i = 0; i < nm.length; i++) nm[i] = items.get(i).name(ui.ar);
        ui.dlg(a).setTitle(isFrom ? t("From (input system)", "من: نظام الإدخال") : t("To (output system)", "إلى: نظام الإخراج"))
                .setItems(nm, (d, w) -> { setSystem(isFrom, items.get(w).key); })
                .setNegativeButton(t("Cancel", "إلغاء"), null).show();
    }

    void setSystem(boolean isFrom, String key) {
        if (key.equals(isFrom ? fromKey : toKey)) return;
        if (isFrom) fromKey = key; else toKey = key;
        hasRes = false;
        listRows.clear(); listTotal = listSkipped = 0;
        redraw();
    }

    private static double[] convertXY(Crs from, Crs to, double c1, double c2, double[] ll) {
        double[] source = from.geographic ? new double[]{c1, c2} : from.toLatLon(c1, c2);
        if (!Double.isFinite(source[0]) || !Double.isFinite(source[1]) || Math.abs(source[0]) > 90 || Math.abs(source[1]) > 180) throw new NumberFormatException();
        double[] en = to.fromLatLon(source[0], source[1]);
        if (!Double.isFinite(en[0]) || !Double.isFinite(en[1])) throw new NumberFormatException();
        ll[0] = source[0]; ll[1] = source[1];
        return en;
    }

    private void pickPoint() {
        if (store.points.isEmpty()) { Toast.makeText(a, t("No points in the project", "لا توجد نقاط في المشروع"), Toast.LENGTH_SHORT).show(); return; }
        String[] nm = new String[store.points.size()];
        for (int i = 0; i < nm.length; i++) nm[i] = store.points.get(i).name;
        ui.dlg(a).setTitle(t("Choose a point", "اختر نقطة")).setItems(nm, (d, w) -> {
            Store.SPoint p = store.points.get(w);
            double[] ll = p.latLon();
            double[] en = Crs.fromKey(fromKey).fromLatLon(ll[0], ll[1]);
            if (fromGeo()) { f1.setText(f6(en[1])); f2.setText(f6(en[0])); }   // geo: {lon, lat}
            else { f1.setText(f3(en[0])); f2.setText(f3(en[1])); }
        }).setNegativeButton(t("Cancel", "إلغاء"), null).show();
    }

    private void convert() {
        String x = f1.getText().toString(), y = f2.getText().toString(), height = f3.getText().toString();
        try {
            double[] ll = new double[2];
            double[] en = convertXY(Crs.fromKey(fromKey), Crs.fromKey(toKey),
                    SurveyInput.finite(x), SurveyInput.finite(y), ll);
            String zs = height.trim();
            double z = zs.isEmpty() ? 0 : geoidHeight(zs, ll);
            resE = en[0]; resN = en[1]; resZ = z; hasRes = true; hasZ = !zs.isEmpty();
        } catch (NumberFormatException ex) {
            Toast.makeText(a, t("Check the coordinates and elevation", "راجع الإحداثيات والمنسوب"), Toast.LENGTH_SHORT).show();
            if (!hasRes) return;
            hasRes = false;
        }
        redraw();
        f1.setText(x); f2.setText(y); f3.setText(height);
    }

    private double geoidHeight(String height, double[] ll) {
        double z = SurveyInput.finite(height) - Geoid.active(a).undulation(ll[0], ll[1]);
        if (!Double.isFinite(z)) throw new NumberFormatException();
        return z;
    }

    private void savePoint() {
        EditText nm = a.edit(t("Point name", "اسم النقطة"), false); nm.setText("CV" + (store.points.size() + 1));
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0); box.addView(nm);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        ui.dlg(a).setTitle(t("Save as new point", "حفظ كنقطة جديدة")).setView(box)
                .setPositiveButton(t("Save", "حفظ"), (dd, w) -> {
                    String name = nm.getText().toString().trim(); if (name.isEmpty()) name = "CV" + (store.points.size() + 1);
                    store.pushUndo();
                    Store.SPoint s = new Store.SPoint(); s.name = name; s.e = resE; s.n = resN; if (hasZ) { s.z = resZ; s.hasZ = true; } s.crs = toKey; s.layer = ""; s.code = "";
                    store.points.add(s); store.edited(); a.afterEdit();
                    Toast.makeText(a, t("Saved ", "تم حفظ ") + name, Toast.LENGTH_SHORT).show();
                }).setNegativeButton(t("Cancel", "إلغاء"), null).show();
    }


    // ------------------------------------------------------------ point list mode (approved Dec 8)
    private void buildList(LinearLayout body) {
        LinearLayout f = pickRow(t("Pick a CSV file from the device", "اختر ملف CSV من الجهاز"), v -> a.openConvertFile());
        addRow(body, f);
        addRow(body, ui.label(t("name, coord, coord, elevation (optional)", "الاسم، إحداثي، إحداثي، المنسوب (اختياري)"), 11, ui.sub, false));
        LinearLayout p = pickRow(t("Paste points from the clipboard", "الصق النقاط من الحافظة"), v -> paste());
        addRow(body, p);

        addRow(body, ui.label(t("From (input system)", "من: نظام الإدخال"), 11, ui.sub, false));
        addRow(body, pickRowH(nameOf(fromKey), true, v -> pickSystem(true)));
        addRow(body, ui.label(t("To (output system)", "إلى: نظام الإخراج"), 11, ui.sub, false));
        addRow(body, pickRowH(nameOf(toKey), false, v -> pickSystem(false)));

        if (!listRows.isEmpty()) {
            addRow(body, ui.label(t("Preview: first ", "معاينة: أول ") + Math.min(3, listRows.size()) + t(" of ", " من ") + listTotal + t(" rows", " صفًا")
                    + (listSkipped > 0 ? "  (" + listSkipped + " " + t("skipped", "تم تخطيه") + ")" : ""), 11, ui.sub, false));
            LinearLayout tbl = ui.vbox(); tbl.setBackground(ui.round(ui.chip, 12)); tbl.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
            LinearLayout hd = ui.hbox();
            hd.addView(lhead(t("Pt", "النقطة"), 0.8f)); hd.addView(lhead(toGeo() ? "lat" : "E", 1.2f)); hd.addView(lhead(toGeo() ? "lon" : "N", 1.2f)); hd.addView(lhead("Z", 0.8f));
            tbl.addView(hd);
            for (int i = 0; i < Math.min(3, listRows.size()); i++) {
                String[] r = listRows.get(i);
                LinearLayout row = ui.hbox(); row.setPadding(0, ui.dp(7), 0, ui.dp(7));
                row.addView(lcell(r[0], 0.8f)); row.addView(lcell(r[1], 1.2f)); row.addView(lcell(r[2], 1.2f)); row.addView(lcell(r[3], 0.8f));
                tbl.addView(row);
            }
            addRow(body, tbl);
            Button save = ui.button(t("Save CSV", "حفظ CSV"), true);
            save.setOnClickListener(v -> saveList());
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, ui.dp(50)); gp.topMargin = ui.dp(10); body.addView(save, gp);
        } else {
            addRow(body, ui.label(t("Lines look like: P1, 24.713600, 46.675300 (name, then the two coordinates; commas, spaces or tabs). Elevation is an optional 4th value (ellipsoidal GPS height).", "الأسطر تكون مثل: P1, 24.713600, 46.675300 (الاسم ثم الإحداثيين؛ فواصل أو مسافات أو tabs). المنسوب قيمة رابعة اختيارية (منسوب إهليجي GPS)."), 11, ui.sub, false));
        }
    }

    private TextView lhead(String s, float w) { TextView tv = ui.label(s, 12, ui.primaryInk, true); tv.setTextDirection(View.TEXT_DIRECTION_LTR); tv.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); tv.setLayoutParams(new LinearLayout.LayoutParams(0, -2, w)); return tv; }
    private TextView lcell(String s, float w) { TextView tv = ui.label(s, 13, ui.text, false); tv.setTextDirection(View.TEXT_DIRECTION_LTR); tv.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); tv.setLayoutParams(new LinearLayout.LayoutParams(0, -2, w)); return tv; }

    private void paste() {
        ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
        CharSequence cs = cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0 ? cm.getPrimaryClip().getItemAt(0).getText() : null;
        if (cs == null || cs.toString().trim().isEmpty()) { Toast.makeText(a, t("Clipboard is empty", "الحافظة فارغة"), Toast.LENGTH_SHORT).show(); return; }
        parseList(cs.toString());
    }

    /** Called from MainActivity when the user picked a CSV/TXT file. */
    void onFile(android.net.Uri u) {
        try {
            java.io.InputStream in = a.getContentResolver().openInputStream(u);
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192]; int n;
            while ((n = in.read(b)) > 0) buf.write(b, 0, n);
            in.close();
            parseList(new String(buf.toByteArray(), "UTF-8"));
        } catch (Exception ex) { Toast.makeText(a, t("Could not read the file", "تعذرت قراءة الملف"), Toast.LENGTH_SHORT).show(); }
    }

    /** Parse "name, c1, c2" lines (commas, semicolons, tabs or spaces), convert each to the To system. */
    void parseList(String text) {
        listRows.clear(); listTotal = 0; listSkipped = 0;
        Crs from = Crs.fromKey(fromKey), to = Crs.fromKey(toKey);
        for (String line : text.split("\r?\n")) {
            line = line.trim(); if (line.isEmpty()) continue;
            listTotal++;
            String[] parts = line.split("[,;\\t ]+");
            if (parts.length < 3) { listSkipped++; continue; }
            try {
                String name = parts[0];
                double[] ll = new double[2];
                double[] en = convertXY(from, to, SurveyInput.finite(parts[1]), SurveyInput.finite(parts[2]), ll);
                String z = parts.length >= 4 ? Geoid.fmt2(geoidHeight(parts[3], ll)) : "";
                if (to.geographic) listRows.add(new String[]{name, f6(en[1]), f6(en[0]), z});
                else listRows.add(new String[]{name, f3(en[0]), f3(en[1]), z});
            } catch (Exception ex) { listSkipped++; }
        }
        if (listRows.isEmpty()) Toast.makeText(a, t("No usable lines found", "لم يتم العثور على أسطر صالحة"), Toast.LENGTH_SHORT).show();
        redraw();
    }

    private void saveList() {
        StringBuilder sb = new StringBuilder();
        sb.append(toGeo() ? "name,lat,lon,Z" : "name,E,N,Z").append('\n');
        for (String[] r : listRows) sb.append(r[0]).append(',').append(r[1]).append(',').append(r[2]).append(',').append(r[3]).append('\n');
        a.saveBytes(sb.toString().getBytes(), "text/csv", "converted-" + toKey.replace(':', '_') + ".csv");
    }

    private void batch() {
        if (store.points.isEmpty()) { Toast.makeText(a, t("No points in the project", "لا توجد نقاط في المشروع"), Toast.LENGTH_SHORT).show(); return; }
        Crs target = Crs.fromKey(toKey);
        String csv = Exporter.csv(store.points, target);
        a.saveBytes(csv.getBytes(), "text/csv", "points-" + toKey.replace(':', '_') + ".csv");
    }
}
