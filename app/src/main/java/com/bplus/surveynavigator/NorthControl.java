// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

/** A fixed clock dial with four marks, a rotating geographic-north needle and a mode badge. */
final class NorthControl extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path north = new Path(), south = new Path();
    private final Ui ui;
    private final int ticks, rim;
    private float orientation;
    private MapHeading.Mode mode=MapHeading.Mode.FREE;

    NorthControl(Context c, Ui ui) {
        super(c); this.ui=ui;
        ticks=ui.dark?0xffadc0d1:0xff697f93; rim=ui.dark?0xff536474:0xffd6e2ed;
        setBackground(ui.round(ui.card,23)); setElevation(ui.dp(3)); setFocusable(true);
        setTag("map-compass-mode"); mode(MapHeading.Mode.FREE);
        north.moveTo(0,-11);north.lineTo(5.5f,0);north.lineTo(0,2);north.lineTo(-5.5f,0);north.close();
        south.moveTo(0,11);south.lineTo(5.5f,0);south.lineTo(0,2);south.lineTo(-5.5f,0);south.close();
    }
    static TextView resetButton(Ui ui) {
        TextView r=ui.label(ui.t("Reset","إعادة"),11,ui.dark?ui.text:0xff2f6faa,true);
        GradientDrawable box=ui.round(ui.card,5); box.setStroke(ui.dp(1),ui.dark?0xff536474:0xffd6e2ed);
        r.setBackground(new InsetDrawable(box,0,0,0,ui.dp(17)));
        r.setPadding(0,0,0,ui.dp(17)); r.setGravity(Gravity.CENTER);r.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);r.setSingleLine(true);
        // Match the visual preview and keep the touch target taller than its visible face.
        if (Build.VERSION.SDK_INT>=26) r.setAutoSizeTextTypeUniformWithConfiguration(8,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        r.setContentDescription(ui.t("Reset map orientation and allow manual rotation", "إعادة اتجاه الخريطة والسماح بالتدوير اليدوي"));
        r.setFocusable(true); r.setTag("map-north-reset"); return r;
    }
    void mode(MapHeading.Mode mode) {
        this.mode=mode;
        String current,next;
        if(mode==MapHeading.Mode.LOCK_NORTH) {
            current=ui.t("North locked", "اتجاه الشمال مثبت");next=ui.t("Follow phone heading", "متابعة اتجاه الهاتف");
        } else if(mode==MapHeading.Mode.FOLLOW_PHONE) {
            current=ui.t("Following phone heading", "متابعة اتجاه الهاتف مفعلة");next=ui.t("Lock north up", "تثبيت اتجاه الشمال للأعلى");
        } else {
            current=ui.t("Manual map rotation", "تدوير الخريطة يدويًا");next=ui.t("Lock north up", "تثبيت اتجاه الشمال للأعلى");
        }
        setContentDescription(current+". "+next); invalidate();
    }
    MapHeading.Mode mode() { return mode; }
    void orientation(float angle) { orientation=angle; invalidate(); }
    float orientation() { return orientation; }
    @Override public CharSequence getAccessibilityClassName() { return android.widget.Button.class.getName(); }
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        float diameter=Math.min(getWidth(),getHeight());
        c.save();c.translate(getWidth()/2f,getHeight()/2f);c.scale(diameter/46f,diameter/46f);
        p.setStyle(Paint.Style.STROKE);p.setColor(rim);p.setStrokeWidth(1);c.drawCircle(0,0,22.3f,p);
        p.setColor(ticks);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(1.65f);
        c.drawLine(0,-18,0,-14.7f,p);c.drawLine(18,0,14.7f,0,p);
        c.drawLine(0,18,0,14.7f,p);c.drawLine(-18,0,-14.7f,0,p);
        c.save();c.rotate(orientation);
        p.setStyle(Paint.Style.FILL);p.setColor(0xffd1424b);c.drawPath(north,p);
        p.setColor(0xff7d92a7);c.drawPath(south,p);c.restore();
        if(mode!=MapHeading.Mode.FREE) drawBadge(c);
        c.restore();
    }
    private void drawBadge(Canvas c) {
        p.setStyle(Paint.Style.FILL);p.setColor(ui.card);c.drawCircle(15,-15,7.1f,p);
        p.setColor(0xff337ec3);c.drawCircle(15,-15,6,p);
        p.setColor(0xffffffff);
        if(mode==MapHeading.Mode.LOCK_NORTH){
            c.drawRoundRect(11.6f,-15.2f,18.4f,-11.3f,.7f,.7f,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.15f);c.drawArc(12.9f,-18.6f,17.1f,-13.9f,180,180,false,p);
            c.drawLine(12.9f,-16.25f,12.9f,-15,p);c.drawLine(17.1f,-16.25f,17.1f,-15,p);
            p.setStyle(Paint.Style.FILL);p.setColor(0xff337ec3);c.drawCircle(15,-13.3f,.55f,p);
        }else{
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.95f);c.drawRoundRect(12,-19.4f,18,-10.6f,1.25f,1.25f,p);
            c.drawLine(14,-12.1f,16,-12.1f,p);
        }
    }
}
