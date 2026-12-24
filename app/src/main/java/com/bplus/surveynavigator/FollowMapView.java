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
    private MapTwist twist;
    private boolean mapPinchOwnsMove;
    private java.util.function.BooleanSupplier rotationAvailable;
    private java.util.function.Consumer<Float> orientationChanged;

    FollowMapView(Context c) { super(c); slop=ViewConfiguration.get(c).getScaledTouchSlop(); }
    FollowMapView(Context c, MapTileProviderBase provider) { super(c,provider); slop=ViewConfiguration.get(c).getScaledTouchSlop(); }
    void cameraFollow(MapFollow follow) { this.follow=follow; }
    boolean touching() { return touching; }
    void clearTouch() { touching=false; moved=false; if (twist!=null) twist.clear(); }
    void enableTwist(java.util.function.BooleanSupplier enabled, java.util.function.Consumer<Float> listener) {
        twist=new MapTwist(32f*getResources().getDisplayMetrics().density);
        rotationAvailable=enabled; orientationChanged=listener;
    }
    void resetNorth() {
        if (twist!=null) twist.clear();
        setMapOrientation(0);
    }
    @Override public void setMapOrientation(float angle,boolean invalidate) {
        float prior=getMapOrientation();
        super.setMapOrientation(angle,invalidate);
        if (prior!=getMapOrientation()) {
            setProjection(null); // touches and overlays must use the new angle before the next frame
            if (orientationChanged!=null) orientationChanged.accept(getMapOrientation());
        }
    }
    @Override public boolean setPositionAndScale(Object target,
            org.metalev.multitouch.controller.MultiTouchController.PositionAndScale transform,
            org.metalev.multitouch.controller.MultiTouchController.PointInfo pointers) {
        mapPinchOwnsMove=true; // CAD-owned gestures never reach this camera callback
        if (twist!=null && twist.rotationOnly()) return true;
        return super.setPositionAndScale(target,transform,pointers);
    }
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
        boolean rotate=twist!=null && rotationAvailable.getAsBoolean();
        if (rotate) twist.observe(event);
        else if (twist!=null) twist.clear();
        mapPinchOwnsMove=false;
        try {
            boolean handled=super.dispatchTouchEvent(event);
            if (rotate && mapPinchOwnsMove && action==MotionEvent.ACTION_MOVE) {
                float turn=twist.takeTurn();
                if (turn!=0) setMapOrientation(getMapOrientation()+turn);
            }
            return handled;
        }
        finally {
            if (action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) {
                boolean restore=touching && moved;
                clearTouch();
                if (restore && follow!=null) follow.afterGesture();
            }
        }
    }
}
