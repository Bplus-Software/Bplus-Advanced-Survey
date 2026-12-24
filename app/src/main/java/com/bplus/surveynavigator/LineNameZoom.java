// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

/** Per-camera zoom band for open-line names. Does not affect geometry or dimensions. */
final class LineNameZoom {
    private static final double INITIAL = 16.0;
    private static final double HIDE_BELOW = 15.90;
    private static final double SHOW_AT = 16.10;
    private boolean initialized;
    private boolean visible;

    boolean update(double zoom) {
        visible = zoom >= (!initialized ? INITIAL : visible ? HIDE_BELOW : SHOW_AT);
        initialized = true;
        return visible;
    }
}
