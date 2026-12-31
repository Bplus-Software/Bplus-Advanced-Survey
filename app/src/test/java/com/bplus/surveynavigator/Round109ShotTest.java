package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import android.graphics.*;
import android.graphics.Point;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.*;
import static org.junit.Assert.assertNotNull;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowLooper;

/** Dec 31: a picture of Basem's own DXF card, showing the area of his 87-vertex line before any Join.
    The file is read from -Ddxf and never stored in the repo. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round109ShotTest {
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","ar").putString("theme","dark").putString("map","street").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.lines.clear(); a.store.points.clear(); a.store.texts.clear();
        layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private void shot(String name) throws Exception {
        layout();
        a.getWindow().getDecorView().getViewTreeObserver().dispatchOnPreDraw();
        layout();
        View v=a.getWindow().getDecorView();
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File dir=new File(System.getProperty("shots","/tmp/shots")); dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))) { b.compress(Bitmap.CompressFormat.PNG,100,out); }
        b.recycle();
    }

    @Test public void hisOwnLineShowsItsArea() throws Exception {
        File f=new File(System.getProperty("dxf","/tmp/private/case.dxf"));
        Assume.assumeTrue("his DXF is not on this machine", f.isFile());
        String text=IncomingCad.removeBom(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        Importer.Result r=Importer.parseDxf(text);
        Method m=MainActivity.class.getDeclaredMethod("finishImport", Importer.Result.class, String.class, java.util.Set.class, Crs.class);
        m.setAccessible(true); m.invoke(a, r, "Al-Sanabel_Milling.dxf", null, Crs.fromKey("UTM:38"));
        layout();
        Store.SLine l=null;
        for (Store.SLine s : a.store.lines) if (s.pts.size() >= 80) l=s;
        assertNotNull("his polyline imported", l);
        Crs c=Crs.fromKey(l.crs==null?a.store.crsKey():l.crs);
        double e=0,n=0; for (double[] p : l.pts) { e+=p[0]; n+=p[1]; }
        e/=l.pts.size(); n/=l.pts.size();
        double[] ll=c.toLatLon(e,n);
        a.map.getController().setZoom(19.0); a.map.getController().setCenter(new GeoPoint(ll[0],ll[1])); layout();
        a.cad.setMode(CadUi.SELECT); layout();
        double[] p0=l.pts.get(0), p1=l.pts.get(1);
        double[] mid=c.toLatLon((p0[0]+p1[0])/2,(p0[1]+p1[1])/2);
        Point px=new Point(); a.map.getProjection().toPixels(new GeoPoint(mid[0],mid[1]), px);
        long t=SystemClock.uptimeMillis();
        a.cad.pick(MotionEvent.obtain(t,t,MotionEvent.ACTION_UP,px.x,px.y,0));
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks(); layout();
        a.cad.refreshCard(); layout();
        shot("round109-his-file-area");
    }
}
