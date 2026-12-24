package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import java.io.File;
import java.lang.reflect.*;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowActivity.IntentForResult;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, shadows=DwgExportFlowTest.NativeWriter.class)
public class DwgExportFlowTest {
    @Implements(DwgNative.class)
    public static class NativeWriter {
        static AtomicInteger calls;
        static CountDownLatch entered, go;
        static int code;
        @Implementation public static boolean available() { return true; }
        @Implementation public static int write(String path, byte[] spec, int version, int mode, double size) {
            calls.incrementAndGet(); entered.countDown();
            try {
                assertTrue(go.await(6, TimeUnit.SECONDS));
                if (code != 0) return code;
                assertTrue(new String(spec, StandardCharsets.UTF_8).contains("500000"));
                assertEquals(34,mode); assertEquals(2.,size,0.);
                Files.write(new File(path).toPath(), payload(version));
                return 0;
            } catch (Exception ex) { throw new AssertionError(ex); }
        }
    }
    @Before public void reset() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("map","nomap").putString("lang","en").commit();
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION);
        NativeWriter.calls = new AtomicInteger(); NativeWriter.entered = new CountDownLatch(1); NativeWriter.go = new CountDownLatch(1); NativeWriter.code = 0;
    }
    private static byte[] payload(int ver) { byte[] bytes = new byte[2048]; Arrays.fill(bytes, (byte)(51+ver)); return bytes; }
    private static void start(MainActivity a,String name,int ver) throws Exception {
        Class<?> t=Class.forName(MainActivity.class.getName()+"$ExportCfg"); Constructor<?> c=t.getDeclaredConstructor();c.setAccessible(true);Object o=c.newInstance();
        for (Object[] v:new Object[][]{{"format","dwg"},{"name",name},{"ver",ver},{"crs",Crs.fromKey("UTM:38")}}) {
            Field f=t.getDeclaredField((String)v[0]);f.setAccessible(true);f.set(o,v[1]);
        }
        Method m=MainActivity.class.getDeclaredMethod("doExport",t);m.setAccessible(true);m.invoke(a,o);
    }
    private static void seed(MainActivity a) {
        Store.SPoint p=new Store.SPoint();p.e=500000;p.n=2700000;p.z=4;p.name="Test";p.crs="UTM:38";a.store.points.add(p);
    }
    private static IntentForResult picker(MainActivity a,String filename) throws Exception {
        for(int i=0;i<180;i++) {
            shadowOf(Looper.getMainLooper()).idle();
            IntentForResult x=shadowOf(a).getNextStartedActivityForResult();
            if(x!=null){ assertEquals(Intent.ACTION_CREATE_DOCUMENT,x.intent.getAction()); assertEquals(filename,x.intent.getStringExtra(Intent.EXTRA_TITLE)); return x; }
            Thread.sleep(20);
        }
        throw new AssertionError("No create-document picker for "+filename);
    }
    private static void result(MainActivity a,IntentForResult picker,int code,Intent data) {
        a.onActivityResult(picker.requestCode,code,data); shadowOf(Looper.getMainLooper()).idle();
    }
    @Test public void overlapDoesNotReplacePendingBytesAndCancelAllowsRetry() throws Exception {
        try (var ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=ctl.get();seed(a); start(a,"first",0);
            assertTrue(NativeWriter.entered.await(4,TimeUnit.SECONDS));
            start(a,"overlap",2);a.saveBytes(new byte[]{100},"application/pdf","overlap.pdf");
            assertEquals(1,NativeWriter.calls.get()); assertNull(shadowOf(a).getNextStartedActivityForResult());
            NativeWriter.go.countDown();IntentForResult first=picker(a,"first.dwg");
            assertEquals("application/octet-stream",first.intent.getType());
            start(a,"overlap-picker",2);a.saveBytes(new byte[]{99},"application/pdf","overlap-picker.pdf");
            assertEquals(1,NativeWriter.calls.get()); assertNull(shadowOf(a).getNextStartedActivityForResult());
            File saved=File.createTempFile("dwg-saved-", ".dwg",a.getCacheDir());
            result(a,first,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(saved)));
            assertArrayEquals(payload(0),Files.readAllBytes(saved.toPath()));
            start(a,"second",2);IntentForResult second=picker(a,"second.dwg");
            result(a,second,Activity.RESULT_CANCELED,null);
            result(a,second,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(saved)));
            assertArrayEquals(payload(0),Files.readAllBytes(saved.toPath()));
            start(a,"retry",2);IntentForResult retry=picker(a,"retry.dwg");
            result(a,retry,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(saved)));
            assertArrayEquals(payload(2),Files.readAllBytes(saved.toPath()));
            assertEquals(3,NativeWriter.calls.get());
            assertArrayEquals(new String[0],a.getCacheDir().list((d,n)->n.startsWith("dwg-export-")));
            a.saveBytes(new byte[]{11},"application/pdf","after.pdf");
            IntentForResult report=picker(a,"after.pdf");
            result(a,report,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(saved)));
            assertArrayEquals(new byte[]{11},Files.readAllBytes(saved.toPath()));
        }
    }
    @Test public void writerFailureLeavesNoPickerOrScratchAndCanRetry() throws Exception {
        try (var ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=ctl.get();seed(a);NativeWriter.code=81;NativeWriter.go.countDown();start(a,"bad",0);
            Field busy=MainActivity.class.getDeclaredField("exportPreparing");busy.setAccessible(true);
            for(int i=0;i<180 && busy.getBoolean(a);i++) { shadowOf(Looper.getMainLooper()).idle();Thread.sleep(20); }
            assertFalse(busy.getBoolean(a));assertNull(shadowOf(a).getNextStartedActivityForResult());
            assertArrayEquals(new String[0],a.getCacheDir().list((d,n)->n.startsWith("dwg-export-")));
            NativeWriter.code=0;start(a,"retry",2); result(a,picker(a,"retry.dwg"),Activity.RESULT_CANCELED,null);
        }
    }
}
