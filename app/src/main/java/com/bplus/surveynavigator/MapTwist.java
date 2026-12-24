// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.view.MotionEvent;

/** Observe a stable pair of pointer IDs in screen coordinates. Pinch and pan still belong to MapView. */
final class MapTwist {
    private final float minSpan;
    private int first=-1, second=-1;
    private double previous, pending, initialSpan;
    private float initialX, initialY;
    private boolean hasAngle, active, pinchOrPan;


    MapTwist(float minSpan) { this.minSpan=minSpan; }

    void clear() { first=second=-1; initialSpan=0; pinchOrPan=false; resetAngle(); }
    private void resetAngle() { pending=0; hasAngle=false; active=false; }

    void observe(MotionEvent e) {
        int action=e.getActionMasked();
        if (action==MotionEvent.ACTION_POINTER_DOWN && e.getPointerCount()==2) {
            clear(); first=e.getPointerId(0); second=e.getPointerId(1);
        } else if (action!=MotionEvent.ACTION_MOVE || e.getPointerCount()!=2) {
            // A third finger or a lift/cancel invalidates the pair until a fresh second finger lands.
            clear(); return;
        }
        int i=e.findPointerIndex(first), j=e.findPointerIndex(second);
        if (i<0 || j<0) return;
        float dx=e.getX(j)-e.getX(i), dy=e.getY(j)-e.getY(i);
        double span=Math.hypot(dx,dy);
        float mx=(e.getX(i)+e.getX(j))/2, my=(e.getY(i)+e.getY(j))/2;
        if(initialSpan==0) { initialSpan=span; initialX=mx; initialY=my; }
        else if(Math.abs(span/initialSpan-1)>.025 || Math.hypot(mx-initialX,my-initialY)>minSpan/4) pinchOrPan=true;
        if (span<minSpan) { resetAngle(); return; }
        double next=Math.toDegrees(Math.atan2(dy,dx));
        if (hasAngle) pending+=Math.IEEEremainder(next-previous,360.0);
        previous=next; hasAngle=true;
    }

    /** Don't turn round-off in the pinch detector into unintended zoom and drift during a pure twist. */
    boolean rotationOnly() { return first>=0 && initialSpan>=minSpan && !pinchOrPan; }

    /** Called only after the map, not a CAD overlay, accepted the two-finger movement. */
    float takeTurn() {
        if (!active && Math.abs(pending)<6) return 0;
        active=true;
        float out=(float)pending; pending=0; return out;
    }
}
