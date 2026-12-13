package com.bplus.surveynavigator;

import android.app.*;
import android.content.*;
import android.location.Location;
import android.os.Looper;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;
import java.time.Duration;
import java.util.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class MockServiceLifecycleTest {
    public static class TestService extends MockLocationService {
        int installed,removed; boolean show=true,failRemoval,google,holdFused,failReset,holdStartup,failStartup;
        MockFused.Result outstanding;
        final List<Boolean> modes=new ArrayList<>();
        final List<Location> fusedFixes=new ArrayList<>();
        @Override MockFused.Availability fusedAvailability(){return google?MockFused.Availability.READY:MockFused.Availability.ABSENT;}
        @Override void fusedMode(boolean enabled,MockFused.Result cb){modes.add(enabled);if(enabled&&holdStartup){outstanding=cb;return;}cb.done(enabled?!failStartup:!failReset);}
        @Override void fusedWrite(Location l,MockFused.Result cb){fusedFixes.add(l);if(holdFused)outstanding=cb;else cb.done(true);}
        final List<Location> fixes=new ArrayList<>();
        @Override void addProvider(){installed++;}
        @Override void writeFix(Location l){fixes.add(l);}
        @Override void removeProvider(){removed++;if(failRemoval)throw new SecurityException();}
        @Override void holdAwake(){}
        @Override boolean stopVisible(){return show;}
    }
    private TestService service;
    private org.robolectric.android.controller.ServiceController<TestService> c;
    @Before public void prepare(){
        Application app=RuntimeEnvironment.getApplication();
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
        shadowOf(app.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_MOCK_LOCATION,android.os.Process.myUid(),app.getPackageName(),AppOpsManager.MODE_ALLOWED);
        MockLocationService.state=MockLocationService.State.OFF;
        app.getSharedPreferences("mock_test_recovery",0).edit().clear().commit();
        c=Robolectric.buildService(TestService.class).create();service=c.get();
    }
    @After public void cleanup(){c.destroy();}
    private static MockRoute.Point p(double x,double y){return new MockRoute.Point(x,y);}
    private void launch(MockRoute r){
        MockLocationService.state=MockLocationService.State.STARTING;MockLocationService.route=r;
        service.onStartCommand(new Intent(),0,1);assertEquals(MockLocationService.State.ACTIVE,MockLocationService.state);
        assertEquals(1,service.installed);assertEquals(1,service.fixes.size());
    }
    private void waitMs(long ms){shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));}
    private void verifyStop(MockLocationService.State expected){
        assertEquals(expected,MockLocationService.state);assertEquals(1,service.removed);assertNull(MockLocationService.current);
        int writes=service.fixes.size();waitMs(2000);assertEquals(writes,service.fixes.size());
    }
    @Test public void fixedEmitsSamePointAndNotificationActionResets(){
        launch(MockRoute.fixed(p(24.5,46.1)));waitMs(2500);assertTrue(service.fixes.size()>=3);
        for(Location x:service.fixes){assertEquals(24.5,x.getLatitude(),0);assertEquals(46.1,x.getLongitude(),0);}
        Notification n=shadowOf(service).getLastForegroundNotification();assertNotNull(n);assertEquals("Stop simulation",n.actions[0].title);
        service.onStartCommand(new Intent().setAction(MockLocationService.STOP),0,2);verifyStop(MockLocationService.State.STOPPED);
    }
    @Test public void movingEndsAndDoesNotLoop(){
        MockRoute r=MockRoute.moving(Arrays.asList(p(0,0),p(0,.00003),p(.00003,.00003)),18);launch(r);waitMs(r.tripMs);
        verifyStop(MockLocationService.State.COMPLETED);Location last=service.fixes.get(service.fixes.size()-1);
        assertEquals(.00003,last.getLatitude(),0);assertEquals(.00003,last.getLongitude(),0);
    }
    @Test public void timeLimitStopsLongRoute(){
        launch(MockRoute.moving(Arrays.asList(p(0,0),p(0,1)),1));waitMs(MockRoute.LIMIT_MS);verifyStop(MockLocationService.State.TIMEOUT);
    }
    @Test public void lossOfVisibleStopTriggersReset(){launch(MockRoute.fixed(p(0,0)));service.show=false;waitMs(3100);verifyStop(MockLocationService.State.FAILED);}
    @Test public void cleanupFailureStaysBlocked(){
        launch(MockRoute.fixed(p(0,0)));service.failRemoval=true;
        service.onStartCommand(new Intent().setAction(MockLocationService.STOP),0,2);verifyStop(MockLocationService.State.RESET_NEEDED);
        assertTrue(MockLocationService.blocks());assertTrue(service.getSharedPreferences("mock_test_recovery",0).getBoolean("possible_provider",false));
    }
    @Test public void googleReceivesSameFixAndResetsAfterStop(){
        service.google=true;launch(MockRoute.fixed(p(24.5,46.1)));waitMs(2000);
        assertEquals(service.fixes.size(),service.fusedFixes.size());
        for(int i=0;i<service.fixes.size();i++){
            Location gps=service.fixes.get(i),fused=service.fusedFixes.get(i);
            assertEquals(gps.getLatitude(),fused.getLatitude(),0);
            assertEquals(gps.getLongitude(),fused.getLongitude(),0);
            assertEquals(gps.getElapsedRealtimeNanos(),fused.getElapsedRealtimeNanos());
            if(i>0)assertTrue(fused.getElapsedRealtimeNanos()>service.fusedFixes.get(i-1).getElapsedRealtimeNanos());
        }
        service.onStartCommand(new Intent().setAction(MockLocationService.STOP),0,2);verifyStop(MockLocationService.State.STOPPED);
        assertEquals(Arrays.asList(true,false),service.modes);
        assertFalse(service.getSharedPreferences("mock_test_recovery",0).getBoolean(MockLocationService.FUSED_DIRTY,false));
    }
    @Test public void waitsForInFlightWriteBeforeDisablingGoogle(){
        service.google=true;service.holdFused=true;launch(MockRoute.fixed(p(0,0)));
        service.onStartCommand(new Intent().setAction(MockLocationService.STOP),0,2);
        assertEquals(1,service.removed);assertEquals(Collections.singletonList(true),service.modes);assertTrue(MockLocationService.blocks());
        service.outstanding.done(true);verifyStop(MockLocationService.State.STOPPED);assertEquals(Arrays.asList(true,false),service.modes);
    }
    @Test public void heldGoogleWriteNeitherQueuesNorBlocksGps(){
        service.google=true;service.holdFused=true;launch(MockRoute.fixed(p(0,0)));waitMs(3200);
        assertEquals(1,service.fusedFixes.size());assertTrue(service.fixes.size()>=3);
        assertEquals(MockLocationService.State.ACTIVE,MockLocationService.state);
        assertTrue(MockLocationService.maxSentGapMs>=900&&MockLocationService.maxSentGapMs<=1200);
        service.outstanding.done(true);waitMs(1200);assertTrue(service.fusedFixes.size()>=2);
        assertTrue(MockLocationService.maxAcceptGapMs>=3000);
        service.outstanding.done(true);
        service.onStartCommand(new Intent().setAction(MockLocationService.STOP),0,2);verifyStop(MockLocationService.State.STOPPED);
    }
    @Test public void suspendedResumePreservesSendGapAndDoesNotTripStall(){
        service.google=true;launch(MockRoute.fixed(p(0,0)));waitMs(1500);
        org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofSeconds(60));
        waitMs(1500);
        assertEquals(MockLocationService.State.ACTIVE,MockLocationService.state);
        assertTrue("gap "+MockLocationService.maxSentGapMs,MockLocationService.maxSentGapMs>=59_000);
        assertTrue(MockLocationService.maxAcceptGapMs<=2_000);
        service.onStartCommand(new Intent().setAction(MockLocationService.STOP),0,2);verifyStop(MockLocationService.State.STOPPED);
    }
    @Test public void silentGoogleWritesEndWithinBound(){
        service.google=true;service.holdFused=true;launch(MockRoute.fixed(p(0,0)));waitMs(9500);
        assertEquals(MockLocationService.State.ACTIVE,MockLocationService.state);
        waitMs(2500);
        assertEquals(MockLocationService.State.RESET_NEEDED,MockLocationService.state);assertEquals(1,service.removed);
        assertEquals(1,service.fusedFixes.size());
        int writes=service.fixes.size();waitMs(1500);assertEquals(writes,service.fixes.size());
    }
    @Test public void failedGoogleWriteStopsBoth(){
        service.google=true;service.holdFused=true;launch(MockRoute.fixed(p(0,0)));
        service.outstanding.done(false);verifyStop(MockLocationService.State.FAILED);assertEquals(Arrays.asList(true,false),service.modes);
    }
    @Test public void failedGoogleResetRetainsDurableFieldGuard(){
        service.google=true;service.failReset=true;launch(MockRoute.fixed(p(0,0)));
        service.onStartCommand(new Intent().setAction(MockLocationService.STOP),0,2);verifyStop(MockLocationService.State.RESET_NEEDED);
        SharedPreferences p=service.getSharedPreferences("mock_test_recovery",0);
        assertFalse(p.getBoolean(MockLocationService.GPS_DIRTY,false));assertTrue(p.getBoolean(MockLocationService.FUSED_DIRTY,false));
        assertTrue(MockLocationService.blocks());
    }
    @Test public void lateEnableAfterStopIsFollowedByDisableWithoutAnyFix(){
        service.google=true;service.holdStartup=true;
        MockLocationService.state=MockLocationService.State.STARTING;MockLocationService.route=MockRoute.fixed(p(0,0));
        service.onStartCommand(new Intent(),0,1);
        assertEquals(MockLocationService.State.STARTING,MockLocationService.state);assertTrue(service.fixes.isEmpty());
        service.onStartCommand(new Intent().setAction(MockLocationService.STOP),0,2);
        assertTrue(MockLocationService.blocks());waitMs(4500);
        assertEquals(MockLocationService.State.RESET_NEEDED,MockLocationService.state);
        assertEquals(Collections.singletonList(true),service.modes);
        service.outstanding.done(true);verifyStop(MockLocationService.State.STOPPED);assertEquals(Arrays.asList(true,false),service.modes);
        assertTrue(service.fixes.isEmpty());
    }
    @Test public void refusedGoogleStartupDoesNotSilentlyUseAndroidOnly(){
        service.google=true;service.failStartup=true;
        MockLocationService.state=MockLocationService.State.STARTING;MockLocationService.route=MockRoute.fixed(p(0,0));
        service.onStartCommand(new Intent(),0,1);verifyStop(MockLocationService.State.FAILED);
        assertEquals(Arrays.asList(true,false),service.modes);assertTrue(service.fixes.isEmpty());
    }
    @Test public void movingGoogleUsesHalfSecondTarget(){
        service.google=true;launch(MockRoute.moving(Arrays.asList(p(0,0),p(0,1)),30));
        waitMs(499);assertEquals(1,service.fixes.size());
        waitMs(1);assertEquals(2,service.fixes.size());
        waitMs(500);assertEquals(3,service.fixes.size());
        for(int i=1;i<3;i++)assertEquals(500_000_000L,service.fusedFixes.get(i).getElapsedRealtimeNanos()-service.fusedFixes.get(i-1).getElapsedRealtimeNanos());
    }
    @Test public void stalledGoogleWriteSkipsFusedWithoutPausingGps(){
        service.google=true;service.holdFused=true;
        MockRoute r=MockRoute.moving(Arrays.asList(p(0,0),p(0,1)),30);launch(r);
        assertEquals(-1,MockLocationService.fusedAcceptedMs);waitMs(1700);
        assertEquals(4,service.fixes.size());assertEquals(1,service.fusedFixes.size());
        service.outstanding.done(true);assertEquals(android.os.SystemClock.elapsedRealtime(),MockLocationService.fusedAcceptedMs);
        waitMs(600);assertTrue(service.fusedFixes.size()>=2);
        service.onStartCommand(new Intent().setAction(MockLocationService.STOP),0,2);
        assertFalse(MockLocationService.fusedActive);assertEquals(-1,MockLocationService.fusedAcceptedMs);
        service.outstanding.done(true);verifyStop(MockLocationService.State.STOPPED);
    }
    @Test public void fixedGoogleKeepsOneSecondCadence(){
        service.google=true;launch(MockRoute.fixed(p(0,0)));waitMs(999);assertEquals(1,service.fixes.size());waitMs(1);assertEquals(2,service.fixes.size());
    }
    @Test public void movingAndroidOnlyKeepsOneSecondCadence(){
        launch(MockRoute.moving(Arrays.asList(p(0,0),p(0,1)),30));waitMs(999);assertEquals(1,service.fixes.size());waitMs(1);assertEquals(2,service.fixes.size());assertTrue(service.fusedFixes.isEmpty());
    }
}
