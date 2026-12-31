// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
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

    static void copy(Context ctx, String text, String toast) {
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("coordinates", text));
        Toast.makeText(ctx, toast, Toast.LENGTH_SHORT).show();
    }

    /** The plain Google Maps link for a position: what «Share location» sends and what the point card opens. */
    static String mapLink(double lat, double lon) {
        return "https://maps.google.com/?q=" + String.format(Locale.US, "%.6f", lat) + "," + String.format(Locale.US, "%.6f", lon);
    }

    /** Open the position itself in Google Maps (the point card's small Maps button, Basem Dec 31). */
    static void openMap(Context ctx, double lat, double lon, String missing) {
        try { ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(mapLink(lat, lon)))); }
        catch (ActivityNotFoundException ex) { Toast.makeText(ctx, missing, Toast.LENGTH_LONG).show(); }
    }

    /** The system share sheet with the Google link, so WhatsApp and the rest are offered (Basem, Dec 31). */
    static void share(Context ctx, double lat, double lon, String title) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_TEXT, mapLink(lat, lon));
        Intent chooser = Intent.createChooser(send, title);
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { ctx.startActivity(chooser); }
        catch (ActivityNotFoundException ex) { Toast.makeText(ctx, title, Toast.LENGTH_LONG).show(); }
    }

    static void directions(Context ctx, double lat, double lon, String missing) {
        String url = "https://www.google.com/maps/dir/?api=1&destination="
                + String.format(Locale.US, "%.6f", lat) + "," + String.format(Locale.US, "%.6f", lon);
        try { ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
        catch (ActivityNotFoundException ex) { Toast.makeText(ctx, missing, Toast.LENGTH_LONG).show(); }
    }

    /** Marker option 1, approved by Basem (Dec 28): the classic pin, solid red with a white centre dot,
        its tip exactly on the pressed point. */
    static void marker(Canvas c, float x, float y, Ui ui) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        float r = ui.dp(12), cy = y - ui.dp(25);
        p.setColor(0x33000000);   // a soft shadow on the ground, so the pin reads as standing on the spot
        c.drawOval(new RectF(x - ui.dp(7), y - ui.dp(4), x + ui.dp(7), y + ui.dp(3)), p);
        Path pin = new Path();
        pin.addCircle(x, cy, r, Path.Direction.CW);
        Path tail = new Path();
        tail.moveTo(x - r * 0.48f, cy + r * 0.62f);
        tail.lineTo(x + r * 0.48f, cy + r * 0.62f);
        tail.lineTo(x, y);
        tail.close();
        pin.op(tail, Path.Op.UNION);
        p.setColor(0xFFFFFFFF);   // a white outline keeps the pin readable on any map colour
        Path halo = new Path(pin);
        Matrix m = new Matrix();
        m.setScale(1.12f, 1.12f, x, cy);
        halo.transform(m);
        c.drawPath(halo, p);
        p.setColor(0xFFD32F2F);
        c.drawPath(pin, p);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(x, cy, r * 0.33f, p);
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
        Crs shown = crs.geographic ? utmFor(lat, lon) : crs;   // a lat/lon project still gets real UTM here, never degrees printed as metres (Basem, Dec 28)
        double[] en = shown.fromLatLon(lat, lon);
        card.addView(ui.label(shown.label, 12, ui.sub, false), ui.lp(-1, -2, 0, 2, 0, 6));
        card.addView(line(a, String.format(Locale.US, "%.3f E,%.3f N", en[0], en[1]), ui.t("Coordinates copied", "تم نسخ الإحداثيات")));
        card.addView(ui.label("WGS 84", 12, ui.sub, false), ui.lp(-1, -2, 0, 8, 0, 4));
        card.addView(line(a, String.format(Locale.US, "%.7f° N,%.7f° E", lat, lon), ui.t("Coordinates copied", "تم نسخ الإحداثيات")));
        Button dir = ui.button(ui.t("Directions in Google Maps", "الاتجاهات في خرائط Google"), true);
        dir.setOnClickListener(v -> directions(a, lat, lon, ui.t("No app can open Google Maps", "لا يوجد تطبيق يفتح خرائط Google")));
        // the share button sits beside the directions button, in the same row (Basem, Dec 31)
        Button shareBtn = ui.button(ui.t("Share location", "شارك الموقع"), false);
        shareBtn.setContentDescription(ui.t("Share location", "شارك الموقع"));
        shareBtn.setOnClickListener(v -> share(a, lat, lon, ui.t("Share location", "شارك الموقع")));
        LinearLayout actions = ui.hbox();
        dir.setMinWidth(0); shareBtn.setMinWidth(0);
        dir.setTextSize(13); shareBtn.setTextSize(13);
        LinearLayout.LayoutParams dpl = new LinearLayout.LayoutParams(0, -2, 1f);
        LinearLayout.LayoutParams spl = new LinearLayout.LayoutParams(0, -2, 1f); spl.setMarginStart(ui.dp(8));
        dir.setMinimumHeight(ui.dp(48)); shareBtn.setMinimumHeight(ui.dp(48));
        actions.addView(dir, dpl); actions.addView(shareBtn, spl);
        card.addView(actions, ui.lp(-1, -2, 0, 10, 0, 0));
    }

    /** UTM zone of a WGS84 position: 6 degree belts from 180W, with the standard Norway and Svalbard exceptions. */
    static int utmZone(double lat, double lon) {
        double l = ((lon % 360) + 540) % 360 - 180;   // normalise to -180..180
        int z = (int) Math.floor((l + 180) / 6) + 1;
        if (z < 1) z = 1;
        if (z > 60) z = 60;
        if (lat >= 56 && lat < 64 && l >= 3 && l < 12) z = 32;
        if (lat >= 72 && lat < 84) {
            if (l >= 0 && l < 9) z = 31;
            else if (l >= 9 && l < 21) z = 33;
            else if (l >= 21 && l < 33) z = 35;
            else if (l >= 33 && l < 42) z = 37;
        }
        return z;
    }

    /** The UTM system that holds this position, labelled with its EPSG code. */
    static Crs utmFor(double lat, double lon) {
        int z = utmZone(lat, lon);
        boolean north = lat >= 0;
        return Crs.utm(z, north, "UTM " + z + (north ? "N" : "S") + " - WGS84 (EPSG:" + (north ? 32600 + z : 32700 + z) + ")");
    }

    /** One coordinate on one line with its own copy button: the row shows exactly the text it copies (Basem, Dec 28). */
    private static View line(MainActivity a, String value, String copied) {
        Ui ui = a.ui;
        LinearLayout r = ui.hbox();
        r.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);   // value then letter, the same in both languages
        r.setPadding(0, ui.dp(4), 0, ui.dp(4));
        TextView v = ui.label(value, 14, ui.text, true);
        v.setTextDirection(View.TEXT_DIRECTION_LTR);
        v.setTextIsSelectable(true);
        r.addView(v, new LinearLayout.LayoutParams(0, -2, 1f));
        View cp = a.icon("copy", 18, ui.primaryInk);
        cp.setContentDescription(ui.t("Copy", "نسخ"));
        cp.setOnClickListener(x -> copy(a, value, copied));
        r.addView(cp, new LinearLayout.LayoutParams(ui.dp(26), ui.dp(26)));
        return r;
    }
}
