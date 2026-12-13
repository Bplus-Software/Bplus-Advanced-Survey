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
        int installed,removed; boolean show=true,failRemoval;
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
}
