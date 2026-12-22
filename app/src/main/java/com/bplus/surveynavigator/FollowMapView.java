// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import org.osmdroid.tileprovider.MapTileProviderBase;
import org.osmdroid.views.MapView;

/** The camera yields to the entire touch stream, including overlay-consumed events. */
class FollowMapView extends MapView {
    private MapFollow follow;
    private boolean touching, moved;
    private float x, y;
    private final int slop;

    FollowMapView(Context c) { super(c); slop=ViewConfiguration.get(c).getScaledTouchSlop(); }
    FollowMapView(Context c, MapTileProviderBase provider) { super(c,provider); slop=ViewConfiguration.get(c).getScaledTouchSlop(); }
    void cameraFollow(MapFollow follow) { this.follow=follow; }
    boolean touching() { return touching; }
    void clearTouch() { touching=false; moved=false; }
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        int action=event.getActionMasked();
        if (action==MotionEvent.ACTION_DOWN) {
            touching=true; moved=false; x=event.getX(); y=event.getY();
            getController().stopAnimation(false); // stop a one-off map animation already in flight
        } else if (touching && !moved && (action==MotionEvent.ACTION_POINTER_DOWN
                || (action==MotionEvent.ACTION_MOVE && Math.hypot(event.getX()-x,event.getY()-y)>slop))) {
            moved=true;
            if (follow!=null) follow.userMovedMap();
        }
        try { return super.dispatchTouchEvent(event); }
        finally {
            if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) {
                boolean restore=touching && moved;
                clearTouch();
                if (restore && follow!=null) follow.afterGesture();
            }
        }
    }
}
