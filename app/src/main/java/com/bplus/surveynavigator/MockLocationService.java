// B+ Advanced Survey - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.*;
import android.service.notification.StatusBarNotification;


/** Uses documented Android and Google test APIs. Never removes the platform mock flag. */
public class MockLocationService extends Service {
    static final String GPS=LocationManager.GPS_PROVIDER;
    static final String CHANNEL="location_test", STOP="stop-location-test";
    static final int NOTIFICATION=401;
    static final String GPS_DIRTY="possible_provider", FUSED_DIRTY="possible_fused_provider";
    private static final long IPC_LIMIT_MS=4000;
    enum State { OFF, STARTING, ACTIVE, COMPLETED, TIMEOUT, STOPPED, FAILED, RESET_NEEDED }
    // Service and UI run on the same main looper, with no exported entry points.
    static State state=State.OFF;
    static long generation, endedNs, startedMs;
    static long fusedAcceptedMs=-1;
    static volatile long lastSentMs=-1;
    static volatile long maxSentGapMs, maxAcceptGapMs;
    private static final long STALL_LIMIT_MS=10_000;
    static boolean fusedActive;
    static MockRoute route;
    static MockRoute.Sample current;
    private static boolean arabic, stopping, recoveryPending;
    static Runnable fieldListener;
    private static void notifyField(){ if(fieldListener!=null)fieldListener.run(); }
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable worker=this::tick;
    private boolean owns, closing, fused, pendingFused, resetStarted;
    private State ending;
    private MockFused fusedClient;
    private final Runnable ipcTimeout=()->end(State.FAILED);
    private final Runnable cleanupTimeout=()->finishEnd(false);
    private final Runnable cap=()->end(route!=null&&route.completes(MockRoute.LIMIT_MS)?State.COMPLETED:State.TIMEOUT);
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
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
        Context app=c.getApplicationContext();
        SharedPreferences j=journal(app);
        if(inFlight()||stopping||recoveryPending)return;
        boolean gps=j.getBoolean(GPS_DIRTY,false), fused=j.getBoolean(FUSED_DIRTY,false);
        if(!gps&&!fused)return;
        state=State.RESET_NEEDED;
        boolean gpsCleared=!gps||resetGps(app,()->app.getSystemService(LocationManager.class).removeTestProvider(GPS));
        if(!fused){if(gpsCleared)recovered();return;}
        recoveryPending=true;
        // Do not overlap another reset with an outstanding request: a late disable
        // could hit a new session. Retain the journal and field guard until confirmed.
        MockFused.recover(app,ok->{
            recoveryPending=false;
            boolean cleared=ok&&journal(app).edit().remove(FUSED_DIRTY).commit();
            if(cleared&&gpsCleared)recovered();else notifyField();
        });
    }
    private static void recovered(){ generation++; endedNs=SystemClock.elapsedRealtimeNanos(); state=State.STOPPED; notifyField(); }
    private static boolean resetGps(Context c,Runnable remove) {
        try { remove.run(); }
        catch (IllegalArgumentException absent) { /* No test provider to clear. */ }
        catch (RuntimeException denied) { return false; }
        return journal(c).edit().remove(GPS_DIRTY).commit();
    }
    static void begin(Context c,MockRoute plan,boolean ar) {
        if(stopping||blocks()||!allowed(c)||!notifications(c))return;
        if(journal(c).getBoolean(GPS_DIRTY,false)||journal(c).getBoolean(FUSED_DIRTY,false)){recover(c);return;}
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
            if(closing)return START_NOT_STICKY;
            if(inFlight())end(State.STOPPED); else { recover(this); stopSelf(); }
            return START_NOT_STICKY;
        }
        if(state==State.ACTIVE||pendingFused||closing)return START_NOT_STICKY;
        try {
            startForeground(NOTIFICATION,notification());
            if(state!=State.STARTING||route==null||!allowed(this)||!notifications(this)){end(State.FAILED);return START_NOT_STICKY;}
            MockFused.Availability mode=fusedAvailability();
            if(mode==MockFused.Availability.UNAVAILABLE){end(State.FAILED);return START_NOT_STICKY;}
            fused=mode==MockFused.Availability.READY;
            SharedPreferences.Editor journal=journal(this).edit().putBoolean(GPS_DIRTY,true).putBoolean("fresh_fix_needed",true);
            if(fused)journal.putBoolean(FUSED_DIRTY,true);
            if(!journal.commit()){end(State.FAILED);return START_NOT_STICKY;}
            owns=true;
            addProvider(); holdAwake();
            if(fused){
                pendingFused=true;handler.postDelayed(ipcTimeout,IPC_LIMIT_MS);
                fusedMode(true,ok->{
                    pendingFused=false;handler.removeCallbacks(ipcTimeout);
                    if(closing){resetOwned();return;}
                    if(ok)activate();else end(State.FAILED);
                });
            }else activate();
        } catch(RuntimeException x){pendingFused=false;end(State.FAILED);}
        return START_NOT_STICKY;
    }
    private void activate(){
        if(!allowed(this)||!notifications(this)){end(State.FAILED);return;}
        startedMs=SystemClock.elapsedRealtime();fusedAcceptedMs=-1;lastSentMs=-1;maxSentGapMs=0;maxAcceptGapMs=0;stallMark=-2;stallTicks=0;nextTick=0;fusedActive=fused;state=State.ACTIVE;
        handler.postDelayed(cap,MockRoute.LIMIT_MS);notifyField();tick();
    }
    MockFused.Availability fusedAvailability(){return MockFused.availability(this);}
    private MockFused fusedClient(){if(fusedClient==null)fusedClient=new MockFused(this);return fusedClient;}
    void fusedMode(boolean enabled,MockFused.Result cb){
        try{fusedClient().mode(enabled,cb);}catch(RuntimeException denied){cb.done(false);}
    }
    void fusedWrite(Location fix,MockFused.Result cb){fusedClient().fix(fix,cb);}
    void addProvider(){
        LocationManager lm=getSystemService(LocationManager.class);
        lm.addTestProvider(GPS,false,true,false,false,false,true,true,Criteria.POWER_LOW,Criteria.ACCURACY_FINE);
        lm.setTestProviderEnabled(GPS,true);
    }
    void writeFix(Location l){getSystemService(LocationManager.class).setTestProviderLocation(GPS,l);}
    void removeProvider(){getSystemService(LocationManager.class).removeTestProvider(GPS);}
    void holdAwake(){
        wake=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,getPackageName()+":location-test");
        wake.setReferenceCounted(false); wake.acquire(route.stopMs+2*IPC_LIMIT_MS+1000);
    }
    boolean stopVisible(){
        NotificationManager n=getSystemService(NotificationManager.class);
        if(n==null)return false;
        for(StatusBarNotification x:n.getActiveNotifications())if(x.getId()==NOTIFICATION)return true;
        return false;
    }
    private long nextTick, stallMark; private int stallTicks;
    private void tick() {
        if(state!=State.ACTIVE)return;
        long now=SystemClock.elapsedRealtime(),elapsed=now-startedMs;
        if(!allowed(this)||!notifications(this)||(elapsed>2000&&!stopVisible())) { end(State.FAILED); return; }
        if(elapsed>=route.stopMs && !route.completes(elapsed)) { end(State.TIMEOUT); return; }
        if(elapsed>MockRoute.LIMIT_MS) { end(State.TIMEOUT); return; }
        // Bounded stall, counted in live ticks so a suspended phone cannot falsely trip it:
        // never leave a session running while Google stays silent across real sends.
        if(fused){
            if(fusedAcceptedMs!=stallMark){stallMark=fusedAcceptedMs;stallTicks=0;}
            else { stallTicks++; if(stallTicks*(route.moving()?500:1000)>STALL_LIMIT_MS){end(State.FAILED);return;} }
        }
        try {
            MockRoute.Sample sample=route.at(elapsed);
            Location l=new Location(GPS);
            l.setLatitude(sample.point().lat()); l.setLongitude(sample.point().lon());
            l.setAccuracy(5); l.setTime(System.currentTimeMillis()); l.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
            l.setSpeed((float)(route.speedKmh/3.6)); if(route.moving())l.setBearing((float)sample.bearing());
            writeFix(l);
            long sent=SystemClock.elapsedRealtime();
            if(lastSentMs>0)maxSentGapMs=Math.max(maxSentGapMs,sent-lastSentMs);
            lastSentMs=sent; current=sample;
            // One fused write at a time, fired on the clock rather than chaining off its
            // callback: a stalled callback pauses fused writes but never the GPS write or
            // the schedule. Both APIs mark the test fix; do not mask that flag.
            if(fused&&!pendingFused){
                pendingFused=true;
                fusedWrite(new Location(l),ok->{
                    pendingFused=false;
                    if(closing){resetOwned();return;}
                    if(ok){long t=SystemClock.elapsedRealtime();maxAcceptGapMs=Math.max(maxAcceptGapMs,t-sent);fusedAcceptedMs=t;}
                    else end(State.FAILED);
                });
            }
            if(elapsed>=route.stopMs){end(State.COMPLETED);return;}
            // Absolute cadence: after any pause, sample at current elapsed time instead
            // of queuing or replaying older locations.
            long interval=fused&&route.moving()?500:1000;
            nextTick=Math.max(nextTick+interval,elapsed+1);
            handler.postDelayed(worker,Math.max(1,Math.min(nextTick-elapsed,route.stopMs-elapsed)));
        } catch(RuntimeException x){pendingFused=false;end(State.FAILED);}
    }
    private boolean gpsCleared;
    private void end(State why) {
        if(closing)return;
        closing=true;stopping=true;ending=why;handler.removeCallbacks(worker);handler.removeCallbacks(ipcTimeout);handler.removeCallbacks(cap);
        gpsCleared=!owns||resetGps(this,this::removeProvider);
        owns=false; route=null; current=null; fusedActive=false; fusedAcceptedMs=-1;
        // Do not clear a test provider until its outstanding Play services operation could
        // not arrive after that clear. Stop framework GPS now and keep field GPS blocked.
        endedNs=SystemClock.elapsedRealtimeNanos();state=State.RESET_NEEDED;notifyField();
        if(fused){handler.postDelayed(cleanupTimeout,IPC_LIMIT_MS);if(!pendingFused)resetOwned();}
        else finishEnd(gpsCleared);
    }
    private void resetOwned(){
        if(resetStarted)return;
        resetStarted=true;
        fusedMode(false,ok->{
            boolean clear=ok&&journal(this).edit().remove(FUSED_DIRTY).commit();
            finishEnd(clear&&gpsCleared);
            stopping=false;
        });
    }
    private boolean finishedEnd;
    private void finishEnd(boolean cleared){
        handler.removeCallbacks(cleanupTimeout);
        endedNs=SystemClock.elapsedRealtimeNanos();
        state=cleared?ending:State.RESET_NEEDED;
        // On a timeout retain the field guard and deny restarts until pending IPC settles.
        if(!fused||resetStarted&&!pendingFused&&cleared)stopping=false;
        if(wake!=null&&wake.isHeld())wake.release();
        notifyField();
        if(!finishedEnd){finishedEnd=true;stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
    }

    @Override public void onDestroy(){ if(!closing)end(State.STOPPED); super.onDestroy(); }
}
