// B+ Advanced Survey - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.List;

/** Immutable, project-independent test path. Time is monotonic and measured from explicit Start. */
final class MockRoute {
    static final long LIMIT_MS = 15 * 60_000L;
    static final int MAX_POINTS = 250;
    private static final double R = 6371008.8;
    record Point(double lat, double lon) {
        Point {
            if (!Double.isFinite(lat) || !Double.isFinite(lon) || Math.abs(lat)>85.05112878 || Math.abs(lon)>180)
                throw new IllegalArgumentException("Out of bounds");
        }
    }
    record Sample(Point point, int segment, double metres, double bearing) {}
    private final List<Point> points;
    private final double[] ends;
    final double speedKmh, metres;
    final long tripMs, stopMs;

    static MockRoute fixed(Point p) { return new MockRoute(java.util.Collections.singletonList(p),0); }
    static MockRoute moving(List<Point> points, double speed) {
        if (points.size()<2 || !Double.isFinite(speed) || speed < .1 || speed > 300)
            throw new IllegalArgumentException("Invalid route or speed");
        return new MockRoute(points,speed);
    }
    private MockRoute(List<Point> p,double speed) {
        if (p.isEmpty() || p.size()>MAX_POINTS) throw new IllegalArgumentException("Route size");
        points=java.util.Collections.unmodifiableList(new java.util.ArrayList<>(p)); ends=new double[p.size()]; speedKmh=speed;
        for (int i=1;i<ends.length;i++) {
            double angle=angle(p.get(i-1),p.get(i)), dist=angle*R;
            if (dist<.25 || angle>Math.PI-1e-5) throw new IllegalArgumentException("Invalid segment");
            ends[i]=ends[i-1]+dist;
        }
        metres=ends[ends.length-1]; tripMs= moving() ? Math.max(1, (long)Math.ceil(metres*3600/speed)) : LIMIT_MS;
        stopMs=Math.min(LIMIT_MS,tripMs);
    }
    boolean moving() { return points.size()>1; }
    int segments() { return points.size()-1; }
    boolean completes(long elapsed) { return moving() && tripMs<=LIMIT_MS && elapsed>=tripMs; }
    Point first() { return points.get(0); }
    List<Point> points() { return points; }
    Sample at(long elapsed) {
        if (!moving()) return new Sample(first(),0,0,0);
        double dist=elapsed>=tripMs ? metres : Math.min(metres,Math.max(0,elapsed)*speedKmh/3600);
        int i=1; while (i<ends.length-1 && dist>=ends[i]) i++;
        Point a=points.get(i-1), b=points.get(i);
        double f=Math.min(1, (dist-ends[i-1])/(ends[i]-ends[i-1]));
        double heading=bearing(a,b);
        Point point=f<=0 ? a : f>=1 ? b : toward(a,heading,f*(ends[i]-ends[i-1])/R);
        return new Sample(point,i,dist,f>=1 ? heading : bearing(point,b));
    }
    static double gap(Point a,Point b) { return angle(a,b)*R; }
    private static double rad(double d) { return Math.toRadians(d); }
    private static double angle(Point a,Point b) {
        double d=rad(b.lat-a.lat),dl=rad(b.lon-a.lon);
        double h=Math.pow(Math.sin(d/2),2)+Math.cos(rad(a.lat))*Math.cos(rad(b.lat))*Math.pow(Math.sin(dl/2),2);
        return 2*Math.asin(Math.sqrt(Math.min(1,h)));
    }
    private static double bearing(Point a,Point b) {
        double x=rad(a.lat),y=rad(b.lat),delta=rad(b.lon-a.lon);
        return (Math.toDegrees(Math.atan2(Math.sin(delta)*Math.cos(y),Math.cos(x)*Math.sin(y)-Math.sin(x)*Math.cos(y)*Math.cos(delta)))+360)%360;
    }
    private static Point toward(Point a,double heading,double dist) {
        double p=rad(a.lat), l=rad(a.lon), h=rad(heading);
        double q=Math.asin(Math.sin(p)*Math.cos(dist)+Math.cos(p)*Math.sin(dist)*Math.cos(h));
        double lon=l+Math.atan2(Math.sin(h)*Math.sin(dist)*Math.cos(p),Math.cos(dist)-Math.sin(p)*Math.sin(q));
        // A great-circle arc can pass beyond Web Mercator's tile limit. Coordinates remain valid.
        double lat=Math.max(-85.05112878,Math.min(85.05112878,Math.toDegrees(q)));
        return new Point(lat, ((Math.toDegrees(lon)+540)%360)-180);
    }
}
