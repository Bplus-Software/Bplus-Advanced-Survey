// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.net.Uri;

/** Only the explicitly selected destination is passed to the external directions handler. */
final class PointDirections {
    private PointDirections() {}
    static Uri destination(Store.SPoint point) {
        if(point==null||!Double.isFinite(point.e)||!Double.isFinite(point.n))return null;
        final double[] latLon;
        try {
            Crs crs=Crs.fromKey(point.crs);
            // Crs.fromKey silently falls back to GEO for an unknown key. Never send a guessed destination.
            if(!crs.key.equals(point.crs)||!Double.isFinite(crs.lon0)||Math.abs(crs.lon0)>180
                    ||!Double.isFinite(crs.k0)||crs.k0<=0||!Double.isFinite(crs.fe)||!Double.isFinite(crs.fn))return null;
            latLon=crs.toLatLon(point.e,point.n);
        } catch(IllegalArgumentException|IndexOutOfBoundsException|ArithmeticException ex){return null;}
        if(!KmzViewLibrary.valid(latLon[1],latLon[0]))return null;
        return new Uri.Builder().scheme("https").authority("www.google.com").path("/maps/dir/")
                .appendQueryParameter("api","1")
                .appendQueryParameter("destination",latLon[0]+","+latLon[1])
                .build();
    }
}
