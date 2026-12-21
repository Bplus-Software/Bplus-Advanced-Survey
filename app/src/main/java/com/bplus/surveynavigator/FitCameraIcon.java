// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.Point;
import android.view.View;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;

/** Shows the framed glyph only while this map is still at its last actual fit. */
final class FitCameraIcon {
    private final MapView map;
    private final View button;
    private final Icon glyph;
    private final Ui ui;
    private final Point centerPx = new Point();
    private final String actionEn, actionAr;
    private GeoPoint fittedCenter;
    private double fittedZoom;
    private int width, height;
    private boolean framed;

    FitCameraIcon(MapView map, View button, Icon glyph, Ui ui, String en, String ar) {
        this.map = map; this.button = button; this.glyph = glyph; this.ui = ui; actionEn=en; actionAr=ar;
        button.setContentDescription(ui.t(en, ar));
        button.getViewTreeObserver().addOnPreDrawListener(() -> { update(); return true; });
    }
    void capture() {
        if (map.getWidth() <= 0 || map.getHeight() <= 0) return;
        fittedCenter = new GeoPoint(map.getMapCenter().getLatitude(), map.getMapCenter().getLongitude());
        fittedZoom = map.getZoomLevelDouble(); width = map.getWidth(); height = map.getHeight();
        update();
    }
    void clear() { fittedCenter = null; update(); }
    private void update() {
        boolean atFit = fittedCenter != null && map.getWidth() == width && map.getHeight() == height
                && Math.abs(map.getZoomLevelDouble() - fittedZoom) < .015;
        if (atFit) {
            map.getProjection().toPixels(fittedCenter, centerPx);
            atFit = Math.hypot(centerPx.x - width * .5, centerPx.y - height * .5) <= ui.dp(7);
        }
        if (atFit == framed) return;
        framed = atFit;
        glyph.set(framed ? "fit-framed" : "fit");
        button.setSelected(framed);
        if (android.os.Build.VERSION.SDK_INT >= 30) button.setStateDescription(framed ? ui.t("Framed", "العرض ملائم") : null);
    }
}
