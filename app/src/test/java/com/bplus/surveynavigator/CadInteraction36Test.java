// GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.Dialog;
import android.graphics.*;
import android.os.SystemClock;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.overlay.Overlay;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w320dp-h700dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CadInteraction36Test {
    MainActivity a;
    View root;
    void start(String lang) {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang",lang).putString("theme","dark").putString("map","nomap").putBoolean("snap",false).commit();
        a=Robolectric.buildActivity(MainActivity.class).setup().get(); root=a.getWindow().getDecorView(); size(root,960,2100);
        a.map.getController().setZoom(20.0); a.map.getController().setCenter(new GeoPoint(24.70,46.70)); size(root,960,2100);
    }
    static void size(View v,int w,int h) { v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY)); v.layout(0,0,w,h); }
    static View find(View v,String s) {
        if (s.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()) || v instanceof TextView && s.contentEquals(((TextView)v).getText())) return v;
        if (v instanceof ViewGroup) for (int i=0;i<((ViewGroup)v).getChildCount();i++) { View r=find(((ViewGroup)v).getChildAt(i),s); if(r!=null)return r; }
        return null;
    }
    static void press(View v) { assertNotNull(v); assertTrue(v.performClick()); }
    static Object field(Object o,String n) throws Exception { Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o); }
    static void save(Bitmap b,String name) throws Exception { try(FileOutputStream f=new FileOutputStream("/tmp/survey-36-"+name+".png")){b.compress(Bitmap.CompressFormat.PNG,100,f);} }
    static void save(View v,String name) throws Exception { Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));save(b,name);b.recycle(); }
    static void hit(ViewGroup row,View child) {
        long t=SystemClock.uptimeMillis(); float x=child.getLeft()+child.getWidth()/2f,y=child.getTop()+child.getHeight()/2f;
        for(int action:new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent e=MotionEvent.obtain(t,t,action,x,y,0); assertTrue(row.dispatchTouchEvent(e)); e.recycle();
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
    void measure(String lang) throws Exception {
        start(lang);
        for(int k=0;k<4;k++) {
            a.cad.setMode(CadUi.MEASURE);
            LinearLayout kinds=a.cad.card.findViewWithTag("measure-kinds"); press(kinds.getChildAt(k));
            size(root,960,2100);
            assertEquals(k,a.cad.mKind); assertEquals(View.GONE,((View)field(a.cad,"cardX")).getVisibility());
            View snap=a.cad.card.findViewWithTag("measure-snap"), close=a.cad.card.findViewWithTag("measure-close");
            ViewGroup head=(ViewGroup)snap.getParent();
            assertSame(head,close.getParent()); assertEquals(a.ui.dp(48),snap.getWidth()); assertEquals(a.ui.dp(48),close.getWidth());
            assertEquals(a.ui.dp(48),snap.getHeight()); assertEquals(a.ui.dp(48),close.getHeight());
            if(lang.equals("ar")) assertEquals(a.ui.dp(8),snap.getLeft()-close.getRight()); else assertEquals(a.ui.dp(8),close.getLeft()-snap.getRight());
            kinds=a.cad.card.findViewWithTag("measure-kinds");
            for(int i=0;i<4;i++) { TextView tab=(TextView)kinds.getChildAt(i); assertTrue(Math.abs(tab.getWidth()-kinds.getChildAt(0).getWidth())<=1); assertTrue(tab.getPaint().measureText(tab.getText().toString()) <= tab.getWidth()); }
            Bitmap pixels=Bitmap.createBitmap(kinds.getWidth(),kinds.getHeight(),Bitmap.Config.ARGB_8888); kinds.draw(new Canvas(pixels));
            for(int i=0;i<4;i++) {
                View tab=kinds.getChildAt(i);int ink=i==k?a.ui.onPrimary:a.ui.sub,hits=0;
                for(int y=tab.getTop()+a.ui.dp(5);y<tab.getBottom()-a.ui.dp(5);y++) for(int x=tab.getLeft()+a.ui.dp(3);x<tab.getRight()-a.ui.dp(3);x++) if(pixels.getPixel(x,y)==ink)hits++;
                assertTrue("Fully rendered caption " + lang + " tab " + i + ": " + hits, hits>40);
            }
            pixels.recycle();
            if(k==1) save(a.cad.card,"measure-"+lang);
            boolean old=a.store.prefs.getBoolean("snap",false);
            hit(head,snap); assertEquals(!old,a.store.prefs.getBoolean("snap",false)); assertEquals(CadUi.MEASURE,a.cad.mode);
            size(root,960,2100);
            close=a.cad.card.findViewWithTag("measure-close"); hit((ViewGroup)close.getParent(),close);
            assertEquals(CadUi.SELECT,a.cad.mode); assertEquals(!old,a.store.prefs.getBoolean("snap",false));
        }
    }
    @Test public void measureEnglish() throws Exception {measure("en");}
    @Test public void measureArabic() throws Exception {measure("ar");}

    Store.SText label(String name,String layer,int x,int y) {
        org.osmdroid.api.IGeoPoint at=a.map.getProjection().fromPixels(x,y);
        Store.SText s=new Store.SText(); s.crs="GEO"; s.text=name;s.layer=layer;s.e=at.getLongitude();s.n=at.getLatitude();s.h=1.1;s.color=5;s.colorRgb=0x123456;a.store.texts.add(s);return s;
    }
    Bitmap overlay(int color) throws Exception {
        Bitmap b=Bitmap.createBitmap(960,1200,Bitmap.Config.ARGB_8888); b.eraseColor(color);
        ((Overlay)field(a.cad,"overlay")).draw(new Canvas(b),a.map,false);return b;
    }
    Bitmap fullMap(int color) throws Exception {
        Bitmap b=Bitmap.createBitmap(960,1200,Bitmap.Config.ARGB_8888); b.eraseColor(color);
        Canvas canvas=new Canvas(b);
        ((Overlay)field(a,"mapOverlay")).draw(canvas,a.map,false);
        ((Overlay)field(a.cad,"overlay")).draw(canvas,a.map,false);
        return b;
    }
    static int orange(Bitmap b) { int sum=0; for(int y=0;y<b.getHeight();y++)for(int x=0;x<b.getWidth();x++)if(b.getPixel(x,y)==0xFFFF9A45)sum++; return sum; }
    void box(float x0,float y0,float x1,float y1) { a.cad.applyBoxSelect(x0,y0,x1,y1,true,a.map); }
    @Test public void cadTextSingleBoxSimilarClearAndDarkLight() throws Exception {
        start("en");
        Store.SText t=label("MH-A","UTIL",150,200); label("MH-B","UTIL",480,320); label("MH-C","UTIL",215,480); label("Other","OTHER",600,490);
        label("Hidden","HIDDEN",600,620); a.store.hidden.add("HIDDEN"); label("Off screen","UTIL",1400,500);
        for(boolean pill:new boolean[]{true,false}) {
            int bg=pill?0xff383b33:0xffededeb;
            a.store.prefs.edit().putBoolean("labelBg",pill).commit();
            Bitmap before=overlay(bg); assertEquals(0,orange(before));
            box(130,180,170,220); assertEquals(2,a.cad.selKind); assertTrue(a.cad.selTxts.isEmpty());
            Bitmap single=overlay(bg); assertFalse(before.sameAs(single)); assertEquals(0,orange(single));
            press(find(a.cad.card,"Select similar")); assertEquals(4,a.cad.selTxts.size()); assertTrue(a.cad.selTxts.contains(0));
            Bitmap similar=overlay(bg); assertTrue(orange(similar)>20); save(similar,pill?"text-pill":"text-bare");
            press(find(a.cad.card,"Clear")); Bitmap cleared=overlay(bg); assertTrue(cleared.sameAs(before));
            box(100,170,300,520); assertEquals(Arrays.asList(0,2),a.cad.selTxts);
            Bitmap multi=overlay(bg); assertTrue(orange(multi)>10); assertTrue(orange(multi)<orange(similar));
            a.cad.closeCard(); Bitmap closed=overlay(bg); assertTrue(closed.sameAs(before));
            assertEquals(0x123456,t.colorRgb);assertEquals(5,t.color);assertEquals("UTIL",t.layer);assertFalse(a.store.canUndo());
            before.recycle();single.recycle();similar.recycle();cleared.recycle();multi.recycle();closed.recycle();
        }
    }

    Store.SLine line(String layer,int color,int rgb,int weight,String type) {
        Store.SLine l=new Store.SLine();l.crs="GEO";l.layer=layer;l.color=color;l.colorRgb=rgb;l.weight=weight;l.ltype=type;
        l.pts.add(new double[]{46.70,24.70});l.pts.add(new double[]{46.701,24.701});a.store.lines.add(l);return l;
    }
    View dialog() { return ShadowDialog.getLatestDialog().getWindow().getDecorView(); }
    void setBatch(int field,String value) { View v=dialog();press(v.findViewWithTag("batch-field-"+field));
        View options=v.findViewWithTag("batch-options"); assertNotNull("options for " + field, options);
        View pick=find(options,value); assertNotNull("Missing option " + value + " for field " + field, pick);
        assertTrue("Option not clickable " + value + " " + pick.getClass(),pick.performClick());
    }
    @Test public void batchCancelApplyUndoMixedAndByLayer() throws Exception {
        start("en");
        Store.SLine l0=line("SHARED",2,0x123456,13,"CENTER"), l1=line("B",5,0,70,"DOTTED"), other=line("SHARED",3,0,25,"CONTINUOUS");
        Store.SLayer layer=new Store.SLayer("SHARED");layer.color=5;layer.ltype="CONTINUOUS";layer.weight=25;a.store.layers.add(layer);
        Store.SText tx=label("same layer text","SHARED",400,400);
        a.cad.selTxts.add(0); a.cad.selKind=1; a.cad.selIdx=-1; a.cad.refreshCard(); assertNull(find(a.cad.card,"Properties"));
        a.cad.selSet.add(0);a.cad.selSet.add(1);a.cad.selIdx=0;a.cad.refreshCard();
        assertNotNull(find(a.cad.card,"Layer"));
        press(find(a.cad.card,"Properties")); assertFalse(dialog().findViewWithTag("batch-apply").isEnabled());
        setBatch(0,"ACI 4"); assertEquals(0x123456,l0.colorRgb); press(dialog().findViewWithTag("batch-cancel"));assertFalse(a.store.canUndo());assertEquals(Arrays.asList(0,1),a.cad.selSet);assertEquals(Arrays.asList(0),a.cad.selTxts);
        press(find(a.cad.card,"Properties")); setBatch(1,"0.35 mm");setBatch(2,"Dashed");
        View screen=dialog(); screen.measure(View.MeasureSpec.makeMeasureSpec(912,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2100,View.MeasureSpec.AT_MOST)); screen.layout(0,0,screen.getMeasuredWidth(),screen.getMeasuredHeight()); save(screen,"batch-en");
        Bitmap before=overlay(0xffededeb); assertTrue(orange(before)>0); before.recycle(); Bitmap mapBefore=fullMap(0xffededeb);save(mapBefore,"37-apply-highlight");mapBefore.recycle();
        press(screen.findViewWithTag("batch-apply"));
        assertTrue(a.cad.selSet.isEmpty() && a.cad.selTxts.isEmpty() && a.cad.selPts.isEmpty() && a.cad.selIns.isEmpty());
        Bitmap after=overlay(0xffededeb); assertEquals(0,orange(after)); after.recycle(); Bitmap mapAfter=fullMap(0xffededeb);save(mapAfter,"37-applied-clear");mapAfter.recycle();
        assertEquals(35,l0.weight);assertEquals(35,l1.weight);assertEquals("DASHED",l0.ltype);assertEquals("DASHED",l1.ltype);assertEquals(0x123456,l0.colorRgb);assertEquals(5,l1.color);assertEquals(25,other.weight);assertEquals("CONTINUOUS",other.ltype);assertEquals(25,layer.weight);assertEquals(0x123456,tx.colorRgb);
        assertTrue(a.store.undo());assertFalse(a.store.canUndo());assertEquals(13,a.store.lines.get(0).weight);assertEquals("CENTER",a.store.lines.get(0).ltype);
        assertTrue(a.cad.selSet.isEmpty()); a.cad.selKind=1; a.cad.selIdx=0; a.cad.selSet.addAll(Arrays.asList(0,1));
        a.cad.refreshCard();press(find(a.cad.card,"Properties"));
        setBatch(0,"Auto");setBatch(1,"ByLayer");setBatch(2,"ByLayer");press(dialog().findViewWithTag("batch-apply"));
        assertEquals(0,a.store.lines.get(0).color);assertEquals(0,a.store.lines.get(0).colorRgb);assertEquals(0,a.store.lines.get(0).weight);assertEquals("",a.store.lines.get(0).ltype);
        assertEquals(25,a.store.lines.get(2).weight);assertEquals(25,a.store.layers.get(0).weight);
    }
    @Test public void batchArabicAtNarrowWidth() throws Exception {
        start("ar");line("A",4,0,25,"CONTINUOUS");line("B",3,0,50,"DOTTED");a.cad.selKind=1;a.cad.selIdx=0;a.cad.selSet.add(0);a.cad.selSet.add(1);a.cad.refreshCard();size(root,960,2100);
        save(a.cad.card,"batch-card-ar");
        press(find(a.cad.card,"خصائص"));setBatch(1,"0.35 مم");
        View screen=dialog();screen.measure(View.MeasureSpec.makeMeasureSpec(912,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2100,View.MeasureSpec.AT_MOST));screen.layout(0,0,screen.getMeasuredWidth(),screen.getMeasuredHeight());save(screen,"batch-ar");
        assertNotNull(find(screen,"تُطبّق التغييرات على الخصائص التي تعدّلها فقط."));
    }
}
