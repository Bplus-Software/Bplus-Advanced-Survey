// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

/** The map camera's rotation mode is independent of GPS position follow. */
final class MapHeading {
    enum Mode { FREE, LOCK_NORTH, FOLLOW_PHONE }
    private Mode mode=Mode.FREE;
    Mode mode() { return mode; }
    boolean allowsTwist() { return mode==Mode.FREE; }
    Mode next() { return mode==Mode.LOCK_NORTH ? Mode.FOLLOW_PHONE : Mode.LOCK_NORTH; }
    void tap() { mode=next(); }
    void reset() { mode=Mode.FREE; }
    static float wrap(float angle) { return (angle%360+360)%360; }
    static float delta(float to,float from) { return wrap(to-from+180)-180; }
    static float mapAngle(float heading) { return wrap(-heading); }
}
