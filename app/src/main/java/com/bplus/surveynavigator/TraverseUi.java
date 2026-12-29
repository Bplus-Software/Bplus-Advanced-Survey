// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.app.Dialog;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Traverse adjustment screens (approved mockups, Dec 7-8): inputs, results, save as new points, map view. */
final class TraverseUi {
    private final MainActivity a; private final Ui ui; private final Store store;
    private int type = 0;                 // 0 closed loop, 1 between two known points
    private int inputMode = 0;            // 0 angles + lengths, 1 station coordinates
    private boolean ccw = false;          // manual mode: walking counterclockwise (angles read on the left)
    private boolean pickedCcw = false;    // coordinates mode: stations picked counterclockwise (angles derived on the left)
    private final List<Traverse.Obs> obs = new ArrayList<>();
    private final List<Store.SPoint> picked = new ArrayList<>();   // coordinates mode, tap order
    private double startE = 0, startN = 0, startAz = 0;
    private double endE = 0, endN = 0, endAz = 0;
    private String startName = "A", endName = "E";
    private int method = Traverse.COMPASS;
    private Traverse.Result res;
    private Dialog current;

    TraverseUi(MainActivity act) { a = act; ui = act.ui; store = act.store; }

    private String t(String en, String ar) { return ui.t(en, ar); }
    private static String f3(double v) { return String.format(Locale.US, "%.3f", v); }

    // ------------------------------------------------------------ input screen
    void open() {
        LinearLayout body = ui.vbox();
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> { body.removeAllViews(); buildInputs(body, draw[0]); };
        draw[0].run();
        current = a.sheet(t("Traverse adjustment", "تصحيح الترافيرس"), null, body, null, null);
    }
    private void redrawInputs() { if (current != null) { current.dismiss(); open(); } }

    private TextView chip(String label, boolean on, View.OnClickListener cb) {
        TextView tv = ui.label(label, 13, on ? ui.onPrimary : ui.primaryInk, false);
        tv.setBackground(on ? ui.round(ui.primary, 16) : ui.round(ui.chip, 16));
        tv.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMarginEnd(ui.dp(6)); lp.topMargin = ui.dp(4); lp.bottomMargin = ui.dp(4); tv.setLayoutParams(lp);
        tv.setOnClickListener(cb);
        return tv;
    }
    private void addRow(LinearLayout body, View v) { LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = ui.dp(6); body.addView(v, lp); }
    private TextView head(String s, float w) { TextView tv = ui.label(s, 12, ui.primaryInk, true); tv.setLayoutParams(new LinearLayout.LayoutParams(0, -2, w)); return tv; }
    private TextView cell(String s, float w) { TextView tv = ui.fitLine(s, 13, ui.text); tv.setTextDirection(View.TEXT_DIRECTION_LTR); tv.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); tv.setLayoutParams(new LinearLayout.LayoutParams(0, -2, w)); return tv; }
    private LinearLayout pickRow(String value, View.OnClickListener cb) {
        LinearLayout r = ui.hbox(); r.setBackground(ui.round(ui.chip, 12)); r.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
        TextView v = ui.fitLine(value, 14, ui.text, true); v.setTextDirection(View.TEXT_DIRECTION_LTR); v.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        r.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(a.icon(ui.ar ? "prev" : "next", 18, ui.sub)); r.setOnClickListener(cb);
        return r;
    }
    private String nextName() {
        String base = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        for (int i = 0; i < base.length(); i++) {
            String c = String.valueOf(base.charAt(i)); boolean used = false;
            for (Traverse.Obs o : obs) if (o.name.equals(c)) used = true;
            if (!used) return c;
        }
        return "S" + (obs.size() + 1);
    }

    private void buildInputs(LinearLayout body, Runnable redraw) {
        LinearLayout ty = ui.hbox();
        ty.addView(chip(t("Closed (loop)", "مقفل (حلقة)"), type == 0, v -> { type = 0; redraw.run(); }));
        ty.addView(chip(t("Linked (two known points)", "مربوط (نقطتين معلومتين)"), type == 1, v -> { type = 1; redraw.run(); }));
        addRow(body, ty);
        LinearLayout im = ui.hbox();
        im.addView(chip(t("Angles + lengths", "زوايا + أطوال"), inputMode == 0, v -> { inputMode = 0; redraw.run(); }));
        im.addView(chip(t("Station coordinates", "إحداثيات المحطات"), inputMode == 1, v -> { inputMode = 1; redraw.run(); }));
        addRow(body, im);

        if (inputMode == 0) {
            addRow(body, ui.label(t("Start point (known)", "نقطة البداية (معلومة)"), 11, ui.sub, false));
            addRow(body, pickRow(startName + "   E:" + f3(startE) + " N:" + f3(startN), v -> pickPoint(0, null)));
            addRow(body, ui.label(t("Start azimuth", "اتجاه البداية"), 11, ui.sub, false));
            addRow(body, pickRow(Traverse.fmtAz(startAz), v -> azDialog(0, null)));
            addRow(body, ui.label(t("Walking direction", "اتجاه المشي"), 11, ui.sub, false));
            LinearLayout dc = ui.hbox();
            dc.addView(chip(t("Clockwise", "مع عقارب الساعة"), !ccw, v -> { ccw = false; redraw.run(); }));
            dc.addView(chip(t("Counterclockwise", "عكس عقارب الساعة"), ccw, v -> { ccw = true; redraw.run(); }));
            addRow(body, dc);
            addRow(body, ui.label(t("Angles are read to the right of this direction.", "الزوايا تُقرأ على يمين هذا الاتجاه."), 11, ui.sub, false));
            if (type == 1) {
                addRow(body, ui.label(t("End point (known)", "نقطة النهاية (معلومة)"), 11, ui.sub, false));
                addRow(body, pickRow(endName + "   E:" + f3(endE) + " N:" + f3(endN), v -> pickPoint(1, null)));
                addRow(body, ui.label(t("Closing azimuth", "اتجاه القفل"), 11, ui.sub, false));
                addRow(body, pickRow(Traverse.fmtAz(endAz), v -> azDialog(1, null)));
            }
            addRow(body, ui.label(t("Observations (tap a row to edit)", "القراءات (اضغط الصف للتعديل)"), 11, ui.sub, false));
            LinearLayout tbl = ui.vbox(); tbl.setBackground(ui.round(ui.chip, 12)); tbl.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
            LinearLayout hd = ui.hbox();
            hd.addView(head(t("Stn", "المحطة"), 1f)); hd.addView(head(t("Angle", "الزاوية الداخلية"), 1.4f)); hd.addView(head(t("Dist (m)", "الطول (م)"), 1f));
            tbl.addView(hd);
            for (int i = 0; i < obs.size(); i++) {
                final int k = i; Traverse.Obs o = obs.get(i);
                boolean isStart = type == 1 && i == 0, isEnd = type == 1 && i == obs.size() - 1 && obs.size() > 1;
                LinearLayout r = ui.hbox(); r.setPadding(0, ui.dp(8), 0, ui.dp(8));
                r.addView(cell(o.name, 1f)); r.addView(cell(isStart ? "-" : Traverse.fmtDms(o.angleSec, false), 1.4f)); r.addView(cell(isEnd ? "-" : f3(o.dist), 1f));
                r.setOnClickListener(v -> editObs(k, redraw));
                tbl.addView(r);
            }
            addRow(body, tbl);
            LinearLayout btns = ui.hbox();
            btns.addView(chip("+ " + t("Station", "محطة"), false, v -> { obs.add(new Traverse.Obs(nextName(), Traverse.dmsToSec(90, 0, 0), 100)); redraw.run(); }));
            btns.addView(chip(t("Import from points", "استيراد من النقاط"), false, v -> { inputMode = 1; redraw.run(); }));
            addRow(body, btns);
        } else {
            addRow(body, ui.label(t("Stations in order (tap to add, tap a row to remove)", "المحطات بالترتيب (اضغط للإضافة، واضغط صفًا للحذف)"), 11, ui.sub, false));
            LinearLayout tbl = ui.vbox(); tbl.setBackground(ui.round(ui.chip, 12)); tbl.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
            for (int i = 0; i < picked.size(); i++) {
                Store.SPoint p = picked.get(i);
                LinearLayout r = ui.hbox(); r.setPadding(0, ui.dp(8), 0, ui.dp(8));
                r.addView(cell((i + 1) + ". " + p.name, 1.4f)); r.addView(cell("E:" + f3(p.e), 1f)); r.addView(cell("N:" + f3(p.n), 1f));
                final int k = i; r.setOnClickListener(v -> { picked.remove(k); redraw.run(); });
                tbl.addView(r);
            }
            addRow(body, tbl);
            LinearLayout btns = ui.hbox();
            btns.addView(chip("+ " + t("Station", "محطة"), false, v -> pickPoint(2, redraw)));
            if (!picked.isEmpty()) btns.addView(chip(t("Remove last", "حذف الأخيرة"), false, v -> { picked.remove(picked.size() - 1); redraw.run(); }));
            addRow(body, btns);
        }

        addRow(body, ui.label(t("Method: Compass (Bowditch) - Unit: metres - Angles: d d' s\"", "الطريقة: Compass (Bowditch) - الوحدة: متر - الزوايا: درجة ودقائق وثواني"), 11, ui.sub, false));
        Button go = ui.button(t("Compute", "احسب"), true);
        go.setOnClickListener(v -> compute());
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-1, ui.dp(50)); gp.topMargin = ui.dp(10); body.addView(go, gp);
    }

    // ---- pickers and editors
    private void pickPoint(int which, Runnable redraw) {
        if (store.points.isEmpty()) { Toast.makeText(a, t("No points in the project", "لا توجد نقاط في المشروع"), Toast.LENGTH_SHORT).show(); return; }
        String[] nm = new String[store.points.size()];
        for (int i = 0; i < nm.length; i++) nm[i] = store.points.get(i).name;
        ui.dlg(a).setTitle(t("Choose a point", "اختر نقطة")).setItems(nm, (d, w) -> {
            Store.SPoint p = store.points.get(w);
            double[] en = Crs.fromKey(store.crsKey()).fromLatLon(p.latLon()[0], p.latLon()[1]);
            if (which == 0) { startE = en[0]; startN = en[1]; startName = p.name; }
            else if (which == 1) { endE = en[0]; endN = en[1]; endName = p.name; }
            else picked.add(p);
            if (redraw != null) redraw.run(); else redrawInputs();
        }).setNegativeButton(t("Cancel", "إلغاء"), null).show();
    }

    private void azDialog(int which, Runnable redraw) {
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        EditText d = a.edit(t("Degrees", "درجة"), true), mm = a.edit(t("Minutes", "دقائق"), true), ss = a.edit(t("Seconds", "ثواني"), true);
        double cur = which == 0 ? startAz : endAz;
        long tot = Math.round(cur * 3600); d.setText(String.valueOf(tot / 3600)); mm.setText(String.valueOf((tot % 3600) / 60)); ss.setText(String.valueOf(tot % 60));
        box.addView(d); box.addView(mm); box.addView(ss);
        ui.dlg(a).setTitle(which == 0 ? t("Start azimuth", "اتجاه البداية") : t("Closing azimuth", "اتجاه القفل")).setView(box)
                .setPositiveButton(t("OK", "حسنًا"), (dd, w) -> {
                    try {
                        double v = Traverse.dmsToSec(Integer.parseInt(d.getText().toString()), Integer.parseInt(mm.getText().toString()), SurveyInput.finite(ss.getText().toString())) / 3600.0;
                        if (v < 0 || v >= 360) throw new NumberFormatException();
                        if (which == 0) startAz = v; else endAz = v;
                    } catch (Exception ex) { Toast.makeText(a, t("Invalid values", "قيم غير صحيحة"), Toast.LENGTH_SHORT).show(); }
                    if (redraw != null) redraw.run(); else redrawInputs();
                }).setNegativeButton(t("Cancel", "إلغاء"), null).show();
    }

    private void editObs(int k, Runnable redraw) {
        Traverse.Obs o = obs.get(k);
        boolean isStart = type == 1 && k == 0, isEnd = type == 1 && k == obs.size() - 1 && obs.size() > 1;
        LinearLayout box = ui.vbox(); box.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), 0);
        box.setLayoutDirection(ui.ar ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);   // Arabic reads from the right (Basem, Dec 29)
        EditText nm = a.edit(t("Station", "المحطة"), false); nm.setText(o.name);
        EditText d = a.edit(t("Degrees", "درجة"), true), mm = a.edit(t("Minutes", "دقائق"), true), ss = a.edit(t("Seconds", "ثواني"), true), di = a.edit(t("Distance (m)", "الطول (م)"), true);
        long tot = Math.round(o.angleSec); d.setText(String.valueOf(tot / 3600)); mm.setText(String.valueOf((tot % 3600) / 60)); ss.setText(String.valueOf(tot % 60));
        di.setText(f3(o.dist));
        if (isStart) { d.setEnabled(false); mm.setEnabled(false); ss.setEnabled(false); }
        if (isEnd) di.setEnabled(false);
        box.addView(nm); box.addView(d); box.addView(mm); box.addView(ss); box.addView(di);
        ui.dlg(a).setTitle(t("Edit station", "تعديل المحطة")).setView(box)
                .setPositiveButton(t("OK", "حسنًا"), (dd, w) -> {
                    try {
                        String nm2 = nm.getText().toString().trim();
                        double angle = isStart ? o.angleSec : Traverse.dmsToSec(Integer.parseInt(d.getText().toString()), Integer.parseInt(mm.getText().toString()), SurveyInput.finite(ss.getText().toString()));
                        double distance = isEnd ? o.dist : SurveyInput.finite(di.getText().toString());
                        if (!isEnd && distance <= 0) throw new NumberFormatException();
                        if (!nm2.isEmpty()) o.name = nm2;
                        o.angleSec = angle; o.dist = distance;
                    } catch (Exception ex) { Toast.makeText(a, t("Invalid values", "قيم غير صحيحة"), Toast.LENGTH_SHORT).show(); }
                    redraw.run();
                })
                .setNeutralButton(t("Delete", "حذف"), (dd, w) -> { obs.remove(k); redraw.run(); })
                .setNegativeButton(t("Cancel", "إلغاء"), null).show();
    }

    // ------------------------------------------------------------ compute
    private void compute() {
        if (inputMode == 1 && !fromCoordinates()) return;
        if (obs.size() < (type == 0 ? 3 : 2)) { Toast.makeText(a, t("Add more stations first", "أضف محطات أكثر أولًا"), Toast.LENGTH_SHORT).show(); return; }
        boolean cc = inputMode == 0 ? ccw : pickedCcw;
        res = type == 0 ? Traverse.closed(obs, startE, startN, startAz, method, cc)
                        : Traverse.linked(obs, startE, startN, startAz, endE, endN, endAz, method, cc);
        if (!res.ok) { Toast.makeText(a, t("Check the stations and distances", "راجع المحطات والأطوال"), Toast.LENGTH_SHORT).show(); return; }
        if (current != null) current.dismiss();
        results();
    }

    /** Coordinates mode: derive interior angles and distances from the picked points (traverse order). */
    private boolean fromCoordinates() {
        int n = picked.size();
        if (n < (type == 0 ? 3 : 2)) { Toast.makeText(a, t("Add more stations first", "أضف محطات أكثر أولًا"), Toast.LENGTH_SHORT).show(); return false; }
        Crs c = Crs.fromKey(store.crsKey());
        List<double[]> en = new ArrayList<>();
        for (Store.SPoint p : picked) { double[] ll = p.latLon(); en.add(c.fromLatLon(ll[0], ll[1])); }
        obs.clear();
        boolean mirror = type == 0 && Traverse.ringArea(en) > 0;   // closed loop picked counterclockwise
        pickedCcw = mirror;
        for (int i = 0; i < n; i++) {
            double[] cur = en.get(i);
            double ang;
            if (type == 1 && i == 0) ang = 0;   // linked: start angle unused
            else if (type == 1 && i == n - 1) ang = 180.0 * 3600.0;   // closing angle against the last leg's own azimuth
            else {
                double[] prev = en.get((i - 1 + n) % n), next = en.get((i + 1) % n);
                double azBack = Math.toDegrees(Math.atan2(prev[0] - cur[0], prev[1] - cur[1]));
                double azFwd = Math.toDegrees(Math.atan2(next[0] - cur[0], next[1] - cur[1]));
                ang = ((azBack - azFwd + 360) % 360) * 3600.0;   // interior angle, right-hand
                if (mirror) ang = Traverse.mirrorAngle(ang);   // points picked counterclockwise: interior is on the left
            }
            double dist = 0;
            if (i < n - 1 || type == 0) { double[] nx = en.get((i + 1) % n); dist = Math.hypot(nx[0] - cur[0], nx[1] - cur[1]); }
            obs.add(new Traverse.Obs(picked.get(i).name, ang, dist));
        }
        double[] first = en.get(0); startE = first[0]; startN = first[1]; startName = picked.get(0).name;
        double[] second = en.get(1 % n);
        startAz = Math.toDegrees(Math.atan2(second[0] - first[0], second[1] - first[1]));
        if (type == 1) {
            double[] last = en.get(n - 1), before = en.get(n - 2);
            endE = last[0]; endN = last[1]; endName = picked.get(n - 1).name;
            endAz = Math.toDegrees(Math.atan2(last[0] - before[0], last[1] - before[1]));
        }
        return true;
    }
    private void recompute() {
        boolean cc = inputMode == 0 ? ccw : pickedCcw;
        res = type == 0 ? Traverse.closed(obs, startE, startN, startAz, method, cc)
                        : Traverse.linked(obs, startE, startN, startAz, endE, endN, endAz, method, cc);
    }

    // ------------------------------------------------------------ results screen
    private void results() {
        LinearLayout body = ui.vbox();
        final Runnable[] draw = new Runnable[1];
        draw[0] = () -> { body.removeAllViews(); buildResults(body, draw[0]); };
        draw[0].run();
        current = a.sheet(t("Traverse adjustment", "تصحيح الترافيرس") + " - " + t("Result", "النتيجة"), null, body, null, null);
    }

    private LinearLayout card(String label, String big, String small, boolean good) {
        LinearLayout c = ui.vbox(); c.setBackground(ui.round(ui.chip, 14)); c.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        c.addView(ui.label(label, 11, ui.sub, false));
        TextView b = ui.label(big, 18, good ? 0xFF2F9E44 : ui.text, true); b.setTextDirection(View.TEXT_DIRECTION_LTR); b.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); c.addView(b);
        if (small != null) { TextView s = ui.label(small, 11, ui.sub, false); s.setTextDirection(View.TEXT_DIRECTION_LTR); s.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START); c.addView(s); }
        return c;
    }

    private void buildResults(LinearLayout body, Runnable redraw) {
        boolean angOk = Math.abs(res.angMisSec) <= res.angAllowSec;
        LinearLayout g = ui.hbox();
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, -2, 1f);
        g.addView(card(t("Angular misclosure", "خطأ الزوايا"), Traverse.fmtDms(res.angMisSec, true), t("Allowed ", "المسموح ") + (int) Math.round(res.angAllowSec) + "\"" + (angOk ? " ✓" : " ✗"), angOk), half);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(0, -2, 1f); half2.setMarginStart(ui.dp(8));
        g.addView(card(t("Linear misclosure", "خطأ الإقفال الخطي"), f3(res.linMis) + " m", "ΔE " + f3(res.eE) + " ΔN " + f3(res.eN) + " · " + String.format(Locale.US, "%.1f", res.linMisBrg) + "°", true), half2);
        addRow(body, g);
        addRow(body, card(t("Precision (perimeter / misclosure)", "الدقة النسبية (المحيط ÷ خطأ الإقفال)"), res.precision == Long.MAX_VALUE ? "1 : ∞" : "1 : " + String.format(Locale.US, "%,d", res.precision), t("Perimeter ", "المحيط ") + f3(res.sumLen) + " m", true));

        LinearLayout mc = ui.hbox();
        String[] mn = {"Compass", "Transit", t("Angles only", "زوايا فقط")};
        int[] mv = {Traverse.COMPASS, Traverse.TRANSIT, Traverse.ANGLES_ONLY};
        for (int i = 0; i < 3; i++) { final int k = i; mc.addView(chip(mn[i], method == mv[i], v -> { method = mv[k]; recompute(); redraw.run(); })); }
        addRow(body, mc);

        addRow(body, ui.label(t("Adjusted coordinates", "الإحداثيات بعد التصحيح"), 11, ui.sub, false));
        LinearLayout tbl = ui.vbox(); tbl.setBackground(ui.round(ui.chip, 12)); tbl.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        LinearLayout hd = ui.hbox();
        hd.addView(head(t("Pt", "النقطة"), 0.8f)); hd.addView(head("E", 1.2f)); hd.addView(head("N", 1.2f)); hd.addView(head(t("Corr (m)", "التصحيح (م)"), 0.9f));
        tbl.addView(hd);
        for (Traverse.AdjPoint p : res.points) {
            LinearLayout row = ui.hbox(); row.setPadding(0, ui.dp(7), 0, ui.dp(7));
            row.addView(cell(p.name, 0.8f)); row.addView(cell(f3(p.e), 1.2f)); row.addView(cell(f3(p.n), 1.2f));
            row.addView(cell(p.corr == 0 ? t("fixed", "ثابتة") : f3(p.corr), 0.9f));
            tbl.addView(row);
        }
        addRow(body, tbl);

        Button save = ui.button(t("Save as new points (name + adj_)", "حفظ كنقاط جديدة (اسم + adj_)"), true);
        save.setOnClickListener(v -> savePoints());
        addRow(body, save);
        LinearLayout r2 = ui.hbox();
        Button rep = ui.button(t("Report", "تقرير"), false); rep.setOnClickListener(v -> reportChoice());
        Button mapB = ui.button(t("Show on map", "عرض على الخريطة"), false); mapB.setOnClickListener(v -> showOnMap());
        r2.addView(rep, new LinearLayout.LayoutParams(0, ui.dp(48), 1f));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, ui.dp(48), 1f); mp.setMarginStart(ui.dp(8)); r2.addView(mapB, mp);
        addRow(body, r2);
        addRow(body, ui.label(t("Original points are not modified.", "لا يتم تعديل النقاط الأصلية."), 11, ui.sub, false));
    }

    private void savePoints() {
        store.pushUndo();
        int added = 0;
        for (Traverse.AdjPoint p : res.points) {
            if (p.corr == 0) continue;   // fixed points already exist
            Store.SPoint s = new Store.SPoint(); s.name = "adj_" + p.name; s.e = p.e; s.n = p.n; s.crs = store.crsKey(); s.layer = ""; s.code = "";
            store.points.add(s); added++;
        }
        store.edited(); a.afterEdit();
        Toast.makeText(a, added + " " + t("points added", "نقطة تمت إضافتها"), Toast.LENGTH_SHORT).show();
    }

    private void showOnMap() {
        store.pushUndo();
        Store.SLine l = new Store.SLine(); l.crs = store.crsKey(); l.layer = "TRAVERSE"; l.closed = type == 0;
        for (Traverse.AdjPoint p : res.points) l.pts.add(new double[]{p.e, p.n});
        store.lines.add(l); store.edited();
        if (current != null) current.dismiss();
        a.goToMap(); a.afterEdit();
        Toast.makeText(a, t("Adjusted traverse drawn on the map (layer TRAVERSE)", "رُسم الترافيرس المصحح على الخريطة (طبقة TRAVERSE)"), Toast.LENGTH_LONG).show();
    }

    // ------------------------------------------------------------ report
    private void reportChoice() {
        String[] opts = {t("PDF report (with drawing)", "تقرير PDF (مع الرسم)"), t("Text report (CSV-friendly .txt)", "تقرير نصي (txt)")};
        ui.dlg(a).setTitle(t("Report", "تقرير")).setItems(opts, (d, w) -> {
            if (w == 0) {
                byte[] pdf = ReportPdf.traverse(obs, res, type == 0, method, store.crsKey());
                a.saveBytes(pdf, "application/pdf", "traverse-report.pdf");
            } else {
                a.saveBytes(reportText().getBytes(), "text/plain", "traverse-report.txt");
            }
        }).setNegativeButton(t("Cancel", "إلغاء"), null).show();
    }

    /** Plain-text report (English numbers; headers follow the app language). */
    String reportText() {
        StringBuilder s = new StringBuilder();
        String mn = method == Traverse.COMPASS ? "Compass" : method == Traverse.TRANSIT ? "Transit" : t("Angles only", "زوايا فقط");
        s.append(t("Traverse adjustment report", "تقرير تصحيح الترافيرس")).append('\n');
        s.append(t("Type", "النوع")).append(": ").append(type == 0 ? t("Closed (loop)", "مقفل (حلقة)") : t("Linked (two known points)", "مربوط (نقطتين معلومتين)")).append('\n');
        s.append(t("Method", "الطريقة")).append(": ").append(mn).append('\n');
        s.append(t("Angular misclosure", "خطأ الزوايا")).append(": ").append(Traverse.fmtDms(res.angMisSec, true)).append("  (").append(t("allowed", "المسموح")).append(' ').append((int) Math.round(res.angAllowSec)).append("\")\n");
        s.append(t("Linear misclosure", "خطأ الإقفال الخطي")).append(": ").append(f3(res.linMis)).append(" m  ΔE ").append(f3(res.eE)).append(" ΔN ").append(f3(res.eN)).append(" @ ").append(String.format(Locale.US, "%.1f", res.linMisBrg)).append("°\n");
        s.append(t("Precision", "الدقة النسبية")).append(": ").append(res.precision == Long.MAX_VALUE ? "1 : ∞" : "1 : " + res.precision).append("   ").append(t("Perimeter", "المحيط")).append(' ').append(f3(res.sumLen)).append(" m\n\n");
        s.append(t("Pt", "النقطة")).append('\t').append('E').append('\t').append('N').append('\t').append(t("Corr (m)", "التصحيح (م)")).append('\n');
        for (Traverse.AdjPoint p : res.points)
            s.append(p.name).append('\t').append(f3(p.e)).append('\t').append(f3(p.n)).append('\t').append(p.corr == 0 ? "0.000" : f3(p.corr)).append('\n');
        s.append('\n').append(t("Compass rule, not a least-squares adjustment.", "طريقة Compass، وليست تصحيحًا بأقل المربعات.")).append('\n');
        return s.toString();
    }

    // Accessors for ReportPdf (English-only PDF).
    String startName() { return startName; }
    String endName() { return endName; }
}
