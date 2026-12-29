package com.bplus.surveynavigator;

import android.graphics.*;
import android.view.View;
import android.view.ViewGroup;
import java.io.*;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

/** Dec 29, after his 19:06 screenshot: an area already saved red by an older version must change colour
    from its Colour button, in the dark theme on satellite, and keep the new colour after reopening. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Round99bTest {
    static final double E=553000,N=2734000;
    static final Crs CRS=Crs.fromKey("UTM:38");
    private MainActivity a;
    private ActivityController<MainActivity> controller;

    @Before public void setUp() {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
                .putString("lang","en").putString("theme","dark").putString("map","satellite").commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get();
        a.store.lines.clear(); a.store.points.clear(); layout();
    }
    @After public void tearDown() { if(controller!=null) controller.pause().stop().destroy(); }

    private void layout() {
        View v=a.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2280,View.MeasureSpec.EXACTLY));
        v.layout(0,0,1080,2280);
    }
    private void map(double zoom,double e,double n) {
        double[] ll=CRS.toLatLon(e,n); a.map.setMaxZoomLevel(22.0);
        a.map.getController().setZoom(zoom); a.map.getController().setCenter(new GeoPoint(ll[0],ll[1])); layout();
    }
    private Bitmap screen() {
        layout(); View v=a.getWindow().getDecorView();
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b)); return b;
    }
    private void shot(String name) throws Exception {
        Bitmap b=screen();
        File dir=new File(System.getProperty("shots","/tmp/shots")); dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))) { b.compress(Bitmap.CompressFormat.PNG,100,out); } b.recycle();
    }
    private static int countNear(Bitmap b, int rgb, int tol) {
        int r=(rgb>>16)&0xFF, g=(rgb>>8)&0xFF, bl=rgb&0xFF, n=0;
        for (int y=0;y<b.getHeight();y+=2) for (int x=0;x<b.getWidth();x+=2) {
            int p=b.getPixel(x,y);
            if (Math.abs(((p>>16)&0xFF)-r)<=tol && Math.abs(((p>>8)&0xFF)-g)<=tol && Math.abs((p&0xFF)-bl)<=tol) n++;
        }
        return n;
    }
    private static View findDesc(View root, String desc) {
        if (root == null) return null;
        if (desc.equals(root.getContentDescription())) return root;
        if (root instanceof ViewGroup) { ViewGroup g=(ViewGroup)root; for(int i=0;i<g.getChildCount();i++){ View f=findDesc(g.getChildAt(i),desc); if(f!=null) return f; } }
        return null;
    }
    /** an area saved by an older version: closed, colour left on Auto, so it draws red */
    private Store.SLine oldSavedArea() {
        Store.SLine l=new Store.SLine(); l.crs=CRS.key; l.layer="DRAW"; l.closed=true; l.color=0; l.colorRgb=0;
        l.pts.add(new double[]{E-2,N-30}); l.pts.add(new double[]{E+2,N-30}); l.pts.add(new double[]{E+2,N+30}); l.pts.add(new double[]{E-2,N+30});
        a.store.lines.add(l); a.afterEdit(); map(19,E,N);
        return l;
    }

    @Test public void anAreaSavedRedByAnOlderVersionChangesColourInTheDarkTheme() throws Exception {
        Store.SLine l = oldSavedArea();
        assertEquals("it starts as the Auto red an older version left", 0xFFFF0000, Aci.lineColor(l, a.darkMap()));
        a.cad.setMode(CadUi.SELECT);
        a.cad.clearSel(); a.cad.selKind=1; a.cad.selIdx=0; a.cad.cardExpand=0; a.cad.refreshCard(); layout();
        Bitmap before=screen();
        int redBefore=countNear(before, 0xFFFF0000, 40);
        shot("dark-old-red-before");
        View cell=findDesc(a.cad.card,"Color");
        assertNotNull("the card carries a Colour cell", cell);
        cell.performClick(); layout();
        View grid=findDesc(a.cad.card,"inlineColor");
        assertNotNull("the palette opens", grid);
        View sw=findDesc(grid,"ACI 5");
        assertNotNull(sw); sw.performClick(); layout();
        assertEquals("the saved area takes the picked colour", 5, l.color);
        Bitmap after=screen();
        int blueAfter=countNear(after, Aci.rgb(5,false), 40);
        int redAfter=countNear(after, 0xFFFF0000, 40);
        System.out.println("OLD RED AREA: redBefore="+redBefore+" redAfter="+redAfter+" blueAfter="+blueAfter);
        shot("dark-old-red-after");
        assertTrue("it is blue on screen after the pick: "+blueAfter, blueAfter > 30);
        assertTrue("and the red is gone: "+redAfter, redAfter < redBefore / 2);
    }

    @Test public void theNewColourSurvivesReopening() throws Exception {
        Store.SLine l = oldSavedArea();
        a.cad.clearSel(); a.cad.selKind=1; a.cad.selIdx=0; a.cad.cardExpand=0; a.cad.refreshCard(); layout();
        findDesc(a.cad.card,"Color").performClick(); layout();
        findDesc(findDesc(a.cad.card,"inlineColor"),"ACI 5").performClick(); layout();
        java.lang.reflect.Method toJson = Store.class.getDeclaredMethod("toJson"); toJson.setAccessible(true);
        JSONObject o = (JSONObject) toJson.invoke(a.store);
        java.lang.reflect.Method apply = Store.class.getDeclaredMethod("apply", JSONObject.class); apply.setAccessible(true);
        a.store.lines.clear();
        apply.invoke(a.store, o);
        Store.SLine back = a.store.lines.get(0);
        assertEquals("the colour comes back after reopening", 5, back.color);
        assertEquals("and it is the same blue", Aci.rgb(5,false), Aci.lineColor(back, false));
        assertTrue("still an area", back.closed);
    }
}
