// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.Locale;

/** Language, theme and small view helpers. Every screen is in one language only. */
public final class Ui {
    public final Context ctx;
    public final boolean ar, dark;
    public final int bg, card, text, sub, primary, primaryInk, line, onPrimary, chip;
    private final float d;

    public Ui(Context c, Store s) {
        ctx = c; d = c.getResources().getDisplayMetrics().density;
        String l = s.lang();
        ar = l.equals("ar") || (l.equals("system") && Locale.getDefault().getLanguage().equals("ar"));
        String t = s.theme();
        boolean sysDark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        dark = t.equals("dark") || (t.equals("system") && sysDark);
        bg = dark ? 0xFF12171C : 0xFFF2F4F7;
        int pa = Math.max(40, Math.min(100, s.prefs.getInt("panelAlpha", 85)));   // panel transparency, % opaque: the map shows through cards and sheets (Basem Dec 10)
        int bc = dark ? 0xFF1B232B : 0xFFFFFFFF;
        card = (bc & 0xFFFFFF) | (Math.round(pa * 255 / 100f) << 24);
        text = dark ? 0xFFE8EEF3 : 0xFF1B2733;
        sub = dark ? 0xFF93A1AD : 0xFF778899;
        int[] ac = accent(s.prefs.getString("menuAccent", "blue"));   // menu accent he picks in Settings (Basem, Dec 28): the icons, buttons, sliders and switches inside every menu, card and sheet. The panel background itself stays the theme's light or dark panel.
        primary = ac[0];                           // the accent (filled buttons, icons)
        onPrimary = ac[1];                         // ink on a filled accent button
        primaryInk = dark ? ac[3] : ac[2];         // the accent as text or outline on a dark or light panel
        chip = dark ? 0xFF26313B : 0xFFE8EDF3;
        line = dark ? 0xFF2A343D : 0xFFE3E8EE;
    }

    /** Menu accent choices (Basem, Dec 28): the colour of the icons, buttons, sliders and switches inside the menus. */
    public static final String[] ACCENT_KEYS = {"blue", "yellow", "green", "orange", "purple"};

    /** {accent, ink on the accent, accent as text/outline on a light panel, the same on a dark panel}. Yellow is the app's own approved accent. */
    public static int[] accent(String key) {
        switch (key == null ? "yellow" : key) {
            case "blue":   return new int[]{0xFF4C88C8, 0xFFFFFFFF, 0xFF4C88C8, 0xFF7FB0E0};   // the app's own blue, its accent before the yellow of 1.0.83 (Basem, Dec 28: back as the default)
            case "green":  return new int[]{0xFF2E9E5B, 0xFFFFFFFF, 0xFF1E7A44, 0xFF6FD69B};
            case "orange": return new int[]{0xFFE8590C, 0xFFFFFFFF, 0xFFB8430A, 0xFFFF9A5C};
            case "purple": return new int[]{0xFF9C36B5, 0xFFFFFFFF, 0xFF7A2691, 0xFFD9A0E8};
            default:       return new int[]{0xFFF1C11C, 0xFF2B2400, 0xFF8A6A00, 0xFFF1C11C};
        }
    }

    /** A switch takes the accent: the platform theme only carries the yellow one. */
    public void tint(android.widget.Switch sw) {
        if (sw == null) return;
        sw.setThumbTintList(android.content.res.ColorStateList.valueOf(primary));
        sw.setTrackTintList(android.content.res.ColorStateList.valueOf((primary & 0xFFFFFF) | 0x66000000));
    }

    /** A slider takes the accent for its filled part and its thumb; the unfilled track stays neutral. */
    public void tint(android.widget.SeekBar sb) {
        if (sb == null) return;
        sb.setProgressTintList(android.content.res.ColorStateList.valueOf(primary));
        sb.setThumbTintList(android.content.res.ColorStateList.valueOf(primary));
    }

    public String t(String en, String arabic) { return ar ? arabic : en; }
    public int dp(float v) { return Math.round(v * d); }

    public GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(radiusDp)); return g;
    }

    /** One line that shrinks to fit its own width (start sp, 8sp floor): never wraps, never clips - same fit rule as the icon captions (approved Dec 10). */
    public TextView fitLine(String s, float sp, int color) { return fitLine(s, sp, color, false); }
    public TextView fitLine(String s, float sp, int color, boolean bold) {
        final TextView t = label(s, sp, color, bold); final float start = sp;
        t.setMaxLines(1); t.setSingleLine(true);
        t.addOnLayoutChangeListener((v, l, tp, r, b, ol, ot, or, ob) -> {
            int w = v.getWidth() - v.getPaddingLeft() - v.getPaddingRight(); if (w <= 0) return;
            android.util.DisplayMetrics dm = v.getResources().getDisplayMetrics();
            float floor = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 8, dm);
            float fs = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, start, dm);
            t.getPaint().setTextSize(fs);
            while (fs > floor && t.getPaint().measureText(t.getText().toString()) > w) { fs -= dm.scaledDensity * 0.5f; t.getPaint().setTextSize(fs); }
            if (Math.abs(t.getTextSize() - fs) > 0.5f) t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, fs);
        });
        return t;
    }

    public TextView label(String s, float sp, int color, boolean bold) {
        TextView v = new TextView(ctx); v.setText(s); v.setTextSize(sp); v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        v.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        return v;
    }

    public LinearLayout vbox() { LinearLayout l = new LinearLayout(ctx); l.setOrientation(LinearLayout.VERTICAL); return l; }
    public LinearLayout hbox() { LinearLayout l = new LinearLayout(ctx); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }

    public LinearLayout cardBox() {
        LinearLayout l = vbox(); l.setBackground(round(card, 14)); l.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.setMargins(dp(12), dp(6), dp(12), dp(6)); l.setLayoutParams(p);
        return l;
    }

    public Button button(String s, boolean filled) {
        Button b = new Button(ctx); b.setText(s); b.setAllCaps(false); b.setTextSize(15); b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(filled ? onPrimary : primary);
        GradientDrawable g = round(filled ? primary : card, 12);
        if (!filled) g.setStroke(dp(2), primary);
        if (!filled) { android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{round(primary, 12), round(card, 10)}); ld.setLayerInset(1, dp(2), dp(2), dp(2), dp(2)); b.setBackground(ld); } else b.setBackground(g); b.setPadding(dp(14), dp(10), dp(14), dp(10)); b.setStateListAnimator(null); b.setElevation(0); b.setClipToOutline(false); b.setOutlineProvider(null);
        return b;
    }

    /** Dialog builder that follows the app theme (card background, readable text, accent buttons). */
    public android.app.AlertDialog.Builder dlg(Context c) {
        int th = dark ? android.R.style.Theme_Material_Dialog_Alert : android.R.style.Theme_Material_Light_Dialog_Alert;
        return new android.app.AlertDialog.Builder(c, th) {
            @Override public android.app.AlertDialog show() {
                android.app.AlertDialog d = super.show();
                if (d.getWindow() != null) d.getWindow().setBackgroundDrawable(round(card, 16));
                int[] ids = {android.R.id.button1, android.R.id.button2, android.R.id.button3};
                for (int id : ids) { Button b = d.getButton(id == android.R.id.button1 ? android.app.AlertDialog.BUTTON_POSITIVE : id == android.R.id.button2 ? android.app.AlertDialog.BUTTON_NEGATIVE : android.app.AlertDialog.BUTTON_NEUTRAL); if (b != null) { b.setTextColor(primary); b.setAllCaps(false); b.setTextSize(15); } }
                TextView t = d.findViewById(android.R.id.message); if (t != null) t.setTextColor(text);
                int tid = c.getResources().getIdentifier("alertTitle", "id", "android"); TextView tt = d.findViewById(tid);
                if (tt != null) {
                    tt.setTextColor(text);
                    if (ar) {   // Arabic titles start from the right like the body (Basem, Dec 29)
                        tt.setGravity(android.view.Gravity.RIGHT | android.view.Gravity.CENTER_VERTICAL);
                        tt.setTextAlignment(TextView.TEXT_ALIGNMENT_VIEW_END);
                        tt.setTextDirection(TextView.TEXT_DIRECTION_RTL);
                    }
                }
                if (ar) d.getWindow().getDecorView().setLayoutDirection(android.view.View.LAYOUT_DIRECTION_RTL);
                return d;
            }
        };
    }

    /** Shared destructive confirmation: title, one-line message, red filled Delete button. Undo stays available after. */
    public void confirmDelete(String title, String body, Runnable onYes) {
        android.app.AlertDialog d = dlg(ctx).setTitle(title).setView(msg(body))
            .setPositiveButton(t("Delete", "حذف"), (x, w) -> onYes.run()).setNegativeButton(t("Cancel", "إلغاء"), null).show();
        Button b = d.getButton(android.app.AlertDialog.BUTTON_POSITIVE);
        if (b != null) { b.setTextColor(Color.WHITE); b.setBackground(round(0xFFE03131, 10)); b.setPadding(dp(16), dp(8), dp(16), dp(8)); }
    }

    /** Unicode isolates keep numbers and Latin fragments tidy inside RTL text. */
    public String iso(String s) { return "\u2066" + s + "\u2069"; }

    /** Body for a plain message dialog: padded so text never touches the dialog edges. */
    public TextView msg(CharSequence s) {
        TextView t = new TextView(ctx); t.setText(s); t.setTextSize(15); t.setTextColor(text);
        t.setPadding(dp(22), dp(14), dp(22), dp(4));
        return t;
    }

    public LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h); p.setMargins(dp(l), dp(t), dp(r), dp(b)); return p;
    }

    public View divider() { View v = new View(ctx); v.setBackgroundColor(line); v.setLayoutParams(new LinearLayout.LayoutParams(-1, 1)); return v; }
}
