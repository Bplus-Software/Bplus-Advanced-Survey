// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** The long-press location card, shared by the project map and the view-only map: numbers, copy, directions and the pressed-spot marker. */
final class SpotCard {
    private SpotCard() {}

    /** Seven decimals: the precision the coordinates are shown and copied with. */
    static String coord(double v) { return String.format(Locale.US, "%.7f", v); }
    /** Two decimals with a thousands separator, for projected metres. */
    static String meters(double v) { return String.format(Locale.US, "%,.2f", v); }

    static void copy(Context ctx, String text, String toast) {
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("coordinates", text));
        Toast.makeText(ctx, toast, Toast.LENGTH_SHORT).show();
    }

    static void directions(Context ctx, double lat, double lon, String missing) {
        String url = "https://www.google.com/maps/dir/?api=1&destination="
                + String.format(Locale.US, "%.6f", lat) + "," + String.format(Locale.US, "%.6f", lon);
        try { ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (ActivityNotFoundException ex) { Toast.makeText(ctx, missing, Toast.LENGTH_LONG).show(); }
    }

    /** An open ring with a short arrow whose tip sits exactly on the pressed point. */
    static void marker(Canvas c, float x, float y, Ui ui) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(ui.primary);
        float r = ui.dp(15), cy = y - ui.dp(42);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(ui.dp(3)); c.drawCircle(x, cy, r, p);
        p.setStyle(Paint.Style.FILL);
        c.drawRect(x - ui.dp(1.6f), cy + r - ui.dp(1), x + ui.dp(1.6f), y - ui.dp(13), p);
        Path a = new Path();
        a.moveTo(x - ui.dp(7), y - ui.dp(14)); a.lineTo(x + ui.dp(7), y - ui.dp(14)); a.lineTo(x, y - ui.dp(1)); a.close();
        c.drawPath(a, p);
    }

    /** Fills the caller's card: the project's own system first, then WGS 84, each with a copy button, then directions. */
    static void fill(MainActivity a, LinearLayout card, double lat, double lon, String crsKey, Runnable onClose) {
        Ui ui = a.ui;
        if (onClose != null) {
            LinearLayout head = ui.hbox();
            head.addView(ui.label(ui.t("Location", "الموقع"), 17, ui.text, true), new LinearLayout.LayoutParams(0, -2, 1f));
            View x = a.icon("x", 20, ui.sub);
            x.setContentDescription(ui.t("Close", "إغلاق"));
            x.setOnClickListener(v -> onClose.run());
            head.addView(x, new LinearLayout.LayoutParams(ui.dp(32), ui.dp(32)));
            card.addView(head);
        }
        Crs crs = Crs.fromKey(crsKey);
        double[] en = crs.fromLatLon(lat, lon);
        card.addView(ui.label(crs.label, 12, ui.sub, false), ui.lp(-1, -2, 0, 2, 0, 6));
        card.addView(row(a, "E " + meters(en[0]) + " m", "N " + meters(en[1]) + " m"));
        card.addView(ui.label("WGS 84", 12, ui.sub, false), ui.lp(-1, -2, 0, 8, 0, 4));
        card.addView(row(a, coord(lat) + "° N", coord(lon) + "° E"));
        Button dir = ui.button(ui.t("Directions in Google Maps", "الاتجاهات في خرائط Google"), true);
        dir.setOnClickListener(v -> directions(a, lat, lon, ui.t("No app can open Google Maps", "لا يوجد تطبيق يفتح خرائط Google")));
        card.addView(dir, ui.lp(-1, -2, 0, 10, 0, 0));
    }

    /** Two values with a hairline between them instead of a wide gap, and one copy button for the pair. */
    private static View row(MainActivity a, String left, String right) {
        Ui ui = a.ui;
        LinearLayout r = ui.hbox();
        r.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);   // E before N and the copy button last, the same in both languages
        r.setPadding(0, ui.dp(4), 0, ui.dp(4));
        TextView l = ui.label(left, 14, ui.text, true), rr = ui.label(right, 14, ui.text, true);
        l.setTextDirection(View.TEXT_DIRECTION_LTR); rr.setTextDirection(View.TEXT_DIRECTION_LTR);
        l.setTextIsSelectable(true); rr.setTextIsSelectable(true);
        r.addView(l, new LinearLayout.LayoutParams(-2, -2));
        View sep = new View(a);
        sep.setBackgroundColor(ui.line);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ui.dp(1), ui.dp(16));
        sp.setMargins(ui.dp(8), 0, ui.dp(8), 0);
        r.addView(sep, sp);
        r.addView(rr, new LinearLayout.LayoutParams(-2, -2));
        r.addView(new View(a), new LinearLayout.LayoutParams(0, ui.dp(1), 1f));   // 1dp tall: a bare View would fill the height spec
        View cp = a.icon("copy", 18, ui.primary);
        cp.setContentDescription(ui.t("Copy", "نسخ"));
        cp.setOnClickListener(v -> copy(a, left + "  " + right, ui.t("Coordinates copied", "تم نسخ الإحداثيات")));
        r.addView(cp, new LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)));
        return r;
    }
}
