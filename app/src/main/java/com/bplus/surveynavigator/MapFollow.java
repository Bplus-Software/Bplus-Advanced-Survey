// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.location.Location;
import android.os.Build;
import android.os.SystemClock;
import android.widget.FrameLayout;
import org.osmdroid.util.GeoPoint;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Foreground map camera state, independent of the location provider, project and file. */
final class MapFollow {
    enum Mode { OFF, NORMAL, LOCKED }
    private static final long FIT_PREVIEW_MS=3_000L;
    private final FollowMapView map;
    private final FrameLayout button;
    private final Ui ui;
    private final BooleanSupplier foreground;
    private final Supplier<Location> latestFix;
    private final Runnable requestFix;
    private Mode mode=Mode.OFF;
    private boolean zoomOnNextFix;
    private long holdUntil;

    MapFollow(FollowMapView map, FrameLayout button, Ui ui, BooleanSupplier foreground,
              Supplier<Location> latestFix, Runnable requestFix) {
        this.map=map; this.button=button; this.ui=ui; this.foreground=foreground;
        this.latestFix=latestFix; this.requestFix=requestFix;
        map.cameraFollow(this);
        paint();
    }
    Mode mode() { return mode; }
    boolean active() { return mode!=Mode.OFF; }
    boolean wantsCenter() {
        return active() && foreground.getAsBoolean() && !map.touching() && !map.isAnimating()
                && SystemClock.uptimeMillis()>=holdUntil;
    }
    void tap() {
        if (mode==Mode.LOCKED) { change(Mode.OFF); return; }
        change(Mode.NORMAL);
        zoomOnNextFix=true;
        startOrWait();
    }
    void hold() { change(Mode.LOCKED); startOrWait(); }
    private void startOrWait() {
        Location fix=latestFix.get();
        if (fix==null) requestFix.run(); else onFix(fix);
    }
    private void change(Mode next) {
        if (mode!=next) {
            mode=next;
            // A locked gesture ends at the finger, not at a later inertial frame.
            map.setFlingEnabled(mode!=Mode.LOCKED);
            paint();
        }
        holdUntil=0; zoomOnNextFix=false;
    }
    void userMovedMap() { if (mode==Mode.NORMAL) change(Mode.OFF); }
    void afterGesture() {
        if (mode==Mode.LOCKED) { holdUntil=0; onFix(latestFix.get()); }
    }
    void manualFraming(boolean canFrame) {
        if (mode==Mode.NORMAL) change(Mode.OFF);
        else if (mode==Mode.LOCKED && canFrame) holdUntil=SystemClock.uptimeMillis()+FIT_PREVIEW_MS;
    }
    void onFix(Location fix) {
        if (fix==null || !wantsCenter()) return;
        if (zoomOnNextFix) { zoomOnNextFix=false; map.getController().setZoom(19.0); }
        // Do not launch a scroller for every location update. The camera cannot fight touch.
        double lat=Math.max(-85.05112878,Math.min(85.05112878,fix.getLatitude()));
        map.getController().setCenter(new GeoPoint(lat,fix.getLongitude()));
    }
    void paint() {
        Icon glyph=(Icon)button.getChildAt(0);
        glyph.set(mode==Mode.LOCKED ? "loc-locked" : "loc");
        glyph.setColor(active()?MainActivity.FOLLOW_RED:ui.primary);
        button.setSelected(active());
        String state=mode==Mode.LOCKED ? ui.t("Follow locked","التتبع مقفل")
                : mode==Mode.NORMAL ? ui.t("Following","التتبع مفعّل") : ui.t("Follow off","التتبع متوقف");
        String action=mode==Mode.LOCKED ? ui.t("Tap to stop follow","اضغط لإيقاف التتبع")
                : ui.t("Tap to follow. Hold to lock follow","اضغط للتتبع أو اضغط مطولًا لقفله");
        if (Build.VERSION.SDK_INT>=30) button.setStateDescription(state);
        button.setContentDescription(Build.VERSION.SDK_INT>=30 ? action : state+". "+action);
    }
}
