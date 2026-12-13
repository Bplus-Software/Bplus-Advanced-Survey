// B+ Advanced Survey - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.*;
import android.service.notification.StatusBarNotification;


/** Only uses the documented Android test GPS provider. Never removes the platform mock flag. */
public class MockLocationService extends Service {
    static final String GPS=LocationManager.GPS_PROVIDER;
    static final String CHANNEL="location_test", STOP="stop-location-test";
    static final int NOTIFICATION=401;
    enum State { OFF, STARTING, ACTIVE, COMPLETED, TIMEOUT, STOPPED, FAILED, RESET_NEEDED }
    // Service and UI run on the same main looper, with no exported entry points.
    static State state=State.OFF;
    static long generation, endedNs, startedMs;
    static MockRoute route;
    static MockRoute.Sample current;
    private static boolean arabic, stopping;
    static Runnable fieldListener;
    private static void notifyField(){ if(fieldListener!=null)fieldListener.run(); }
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable worker=this::tick;
    private boolean owns, closing;
    private PowerManager.WakeLock wake;

    static boolean allowed(Context c) {
        AppOpsManager ops=c.getSystemService(AppOpsManager.class);
        if(ops==null)return false;
        try {
            int mode=Build.VERSION.SDK_INT>=29
                    ? ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION,android.os.Process.myUid(),c.getPackageName())
                    : ops.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION,android.os.Process.myUid(),c.getPackageName());
            return mode==AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException x) { return false; }
    }
    static boolean notifications(Context c) {
        NotificationManager n=c.getSystemService(NotificationManager.class);
        if(n==null || !n.areNotificationsEnabled() || (Build.VERSION.SDK_INT>=33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED))return false;
        return Build.VERSION.SDK_INT<26 || n.getNotificationChannel(CHANNEL)==null || n.getNotificationChannel(CHANNEL).getImportance()>NotificationManager.IMPORTANCE_NONE;
    }
    static boolean blocks() { return state==State.STARTING || state==State.ACTIVE || state==State.RESET_NEEDED; }
    static boolean inFlight() { return state==State.STARTING || state==State.ACTIVE; }
    private static SharedPreferences journal(Context c) { return c.getSharedPreferences("mock_test_recovery",MODE_PRIVATE); }
    static boolean awaitsFresh(Context c){ return journal(c).getBoolean("fresh_fix_needed",false); }
    static void freshReceived(Context c){ if(awaitsFresh(c))journal(c).edit().remove("fresh_fix_needed").apply(); }
    static void recover(Context c) {
        if(!inFlight() && journal(c).getBoolean("possible_provider",false)) {
            if (reset(c)) { generation++; endedNs=SystemClock.elapsedRealtimeNanos(); state=State.STOPPED; }
            else state=State.RESET_NEEDED;
        }
    }
    private static boolean reset(Context c) { return reset(c,()->c.getSystemService(LocationManager.class).removeTestProvider(GPS)); }
    private static boolean reset(Context c,Runnable remove) {
        try { remove.run(); }
        catch (IllegalArgumentException absent) { /* No test provider to clear. */ }
        catch (RuntimeException denied) { return false; }
        return journal(c).edit().remove("possible_provider").commit();
    }
    static void begin(Context c,MockRoute plan,boolean ar) {
        if(stopping || blocks() || !allowed(c) || !notifications(c))return;
        route=plan; arabic=ar; generation++; state=State.STARTING;
        try {
            Intent i=new Intent(c,MockLocationService.class);
            if (Build.VERSION.SDK_INT>=26)c.startForegroundService(i); else c.startService(i);
        } catch (RuntimeException x) { route=null; endedNs=SystemClock.elapsedRealtimeNanos(); state=State.FAILED; }
    }
    static void requestStop(Context c) {
        if(!inFlight()) { recover(c); return; }
        try { c.startService(new Intent(c,MockLocationService.class).setAction(STOP)); }
        catch (RuntimeException x) { c.stopService(new Intent(c,MockLocationService.class)); }
    }
    @Override public IBinder onBind(Intent i){return null;}
    private String text(String en,String ar){return arabic?ar:en;}
    private Notification notification() {
        NotificationManager n=getSystemService(NotificationManager.class);
        Notification.Builder b;
        if(Build.VERSION.SDK_INT>=26) {
            n.createNotificationChannel(new NotificationChannel(CHANNEL,text("Location simulation","محاكاة الموقع"),NotificationManager.IMPORTANCE_LOW));
            b=new Notification.Builder(this,CHANNEL);
        } else b=new Notification.Builder(this);
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,MockLocationService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return b.setContentTitle(text("Location simulation active","محاكاة الموقع نشطة"))
                .setContentText(text("Test location, not field GPS","موقع تجريبي، وليس موقعًا ميدانيًا"))
                .setSmallIcon(android.R.drawable.ic_menu_mylocation).setOngoing(true).setVisibility(Notification.VISIBILITY_PRIVATE)
                .addAction(new Notification.Action.Builder(null,text("Stop simulation","إيقاف المحاكاة"),stop).build()).build();
    }
    @Override public int onStartCommand(Intent i,int flags,int id) {
        if(i!=null && STOP.equals(i.getAction())) {
            if(inFlight())end(State.STOPPED); else { recover(this); stopSelf(); }
            return START_NOT_STICKY;
        }
        if (state==State.ACTIVE) return START_NOT_STICKY;
        try {
            // Promote before any provider changes. Do not run if Stop cannot be shown.
            startForeground(NOTIFICATION,notification());
            if(state!=State.STARTING || route==null || !allowed(this)||!notifications(this)) { end(State.FAILED); return START_NOT_STICKY; }
            if(!journal(this).edit().putBoolean("possible_provider",true).putBoolean("fresh_fix_needed",true).commit()) { end(State.FAILED); return START_NOT_STICKY; }
            // Set ownership before the IPC; if an error is ambiguous, cleanup must still be attempted.
            owns=true;
            addProvider();
            holdAwake();
            startedMs=SystemClock.elapsedRealtime(); state=State.ACTIVE; notifyField(); tick();
        } catch (RuntimeException x) { end(State.FAILED); }
        return START_NOT_STICKY;
    }
    void addProvider(){
        LocationManager lm=getSystemService(LocationManager.class);
        lm.addTestProvider(GPS,false,true,false,false,false,true,true,Criteria.POWER_LOW,Criteria.ACCURACY_FINE);
        lm.setTestProviderEnabled(GPS,true);
    }
    void writeFix(Location l){getSystemService(LocationManager.class).setTestProviderLocation(GPS,l);}
    void removeProvider(){getSystemService(LocationManager.class).removeTestProvider(GPS);}
    void holdAwake(){
        wake=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,getPackageName()+":location-test");
        wake.setReferenceCounted(false); wake.acquire(route.stopMs+1000);
    }
    boolean stopVisible(){
        NotificationManager n=getSystemService(NotificationManager.class);
        if(n==null)return false;
        for(StatusBarNotification x:n.getActiveNotifications())if(x.getId()==NOTIFICATION)return true;
        return false;
    }
    private void tick() {
        if(state!=State.ACTIVE)return;
        long elapsed=SystemClock.elapsedRealtime()-startedMs;
        if(!allowed(this)||!notifications(this)||(elapsed>2000&&!stopVisible())) { end(State.FAILED); return; }
        if(elapsed>=route.stopMs && !route.completes(elapsed)) { end(State.TIMEOUT); return; }
        if(elapsed>MockRoute.LIMIT_MS) { end(State.TIMEOUT); return; }
        try {
            current=route.at(elapsed);
            Location l=new Location(GPS);
            l.setLatitude(current.point().lat()); l.setLongitude(current.point().lon());
            l.setAccuracy(5); l.setTime(System.currentTimeMillis()); l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
            l.setSpeed((float)(route.speedKmh/3.6)); if(route.moving())l.setBearing((float)current.bearing());
            // Android flags all fixes emitted by the test provider as mock.
            writeFix(l);
        } catch (RuntimeException x) { end(State.FAILED); return; }
        if(elapsed>=route.stopMs) { end(State.COMPLETED); return; }
        handler.postDelayed(worker,Math.max(1,Math.min(1000,route.stopMs-elapsed)));
    }
    private void end(State why) {
        if(closing)return;
        closing=true; stopping=true; handler.removeCallbacks(worker);
        boolean cleared=!owns || reset(this,this::removeProvider);
        if(wake!=null && wake.isHeld())wake.release();
        owns=false; route=null; current=null;
        endedNs=SystemClock.elapsedRealtimeNanos(); state=cleared?why:State.RESET_NEEDED;
        notifyField(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf();
    }
    @Override public void onDestroy(){ if(!closing)end(State.STOPPED); stopping=false; super.onDestroy(); }
}
