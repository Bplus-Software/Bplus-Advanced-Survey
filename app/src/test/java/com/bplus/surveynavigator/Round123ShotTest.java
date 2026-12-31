package com.bplus.surveynavigator;

// Survey Navigator - GPLv3-or-later. See LICENSE.
import android.app.AlertDialog;
import android.graphics.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowLooper;
import static org.junit.Assert.*;

/** Dec 31: the layer picker opened from the layer value on his own file, and the settings sections in their new style. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round123ShotTest {
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
            .putString("lang","ar").putString("theme","dark").putString("map","sat").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.lines.clear(); a.store.points.clear(); layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }
    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280);
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks();
    }
    private static void collect(View v, List<TextView> out) {
        if (v instanceof TextView) out.add((TextView)v);
        if (v instanceof ViewGroup) { ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++) collect(g.getChildAt(i), out); }
    }
    private void shot(View v, String name) throws Exception {
        v.getViewTreeObserver().dispatchOnPreDraw();
        Bitmap b=Bitmap.createBitmap(Math.max(1,v.getWidth()),Math.max(1,v.getHeight()),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File dir=new File(System.getProperty("shots","/tmp/shots")); dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))) { b.compress(Bitmap.CompressFormat.PNG,100,out); }
        b.recycle();
    }
    private void clickStarts(String label) {
        List<TextView> ts=new ArrayList<>(); collect(a.getWindow().getDecorView(), ts);
        for (TextView t : ts) if (t.getText() != null && (t.getText().toString().startsWith(label) || t.getText().toString().contains(label)) && t.isShown()) {
            View v=t; while (v != null && !v.hasOnClickListeners()) { if (!(v.getParent() instanceof View)) { v=null; break; } v=(View)v.getParent(); }
            if (v != null) { v.performClick(); layout(); return; }
        }
        fail(label + " not found");
    }

    @Test public void theLayerPickerFromTheLayerValue() throws Exception {
        File f=new File(System.getProperty("dxf","/tmp/private/case.dxf"));
        Assume.assumeTrue("his DXF is not on this machine", f.isFile());
        String text=IncomingCad.removeBom(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8));
        Importer.Result r=Importer.parseDxf(text);
        Method m=MainActivity.class.getDeclaredMethod("finishImport", Importer.Result.class, String.class, java.util.Set.class, Crs.class);
        m.setAccessible(true); m.invoke(a, r, "his.dxf", null, Crs.fromKey("UTM:38"));
        layout();
        a.store.layers.add(new Store.SLayer("PARCEL")); a.store.layers.add(new Store.SLayer("BUILDING"));
        int idx=0; for (int i=0;i<a.store.lines.size();i++) if (a.store.lines.get(i).pts.size() >= 80) idx=i;
        a.cad.selKind=1; a.cad.selIdx=idx; a.cad.refreshCard(); layout();
        clickStarts("SVY_Default");
        AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("the layer picker opened from the layer value", d);
        View dv=d.getWindow().getDecorView();
        dv.measure(View.MeasureSpec.makeMeasureSpec(a.ui.dp(340),View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(a.ui.dp(420),View.MeasureSpec.EXACTLY));
        dv.layout(0,0,dv.getMeasuredWidth(),dv.getMeasuredHeight());
        shot(dv, "round123-layer-picker");
    }

    @Test public void theSettingsSectionsInTheirNewStyle() throws Exception {
        clickStarts("الإعدادات");
        shot(a.getWindow().getDecorView(), "round123-settings-closed");
        clickStarts("التحرير");
        shot(a.getWindow().getDecorView(), "round123-settings-open");
    }
}
