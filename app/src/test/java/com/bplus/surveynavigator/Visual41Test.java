package com.bplus.surveynavigator;

import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.TextView;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Visual41Test {
    private ActivityController<MainActivity> controller;
    private MainActivity a;
    private View root;
    private boolean baseline;
    private String prefix;
    private int viewportWidth=1080, viewportHeight=2280;
    private final double[] pt = {24.7136,46.6753};
    private void setup(String lang, float font, boolean left) {
        baseline = !hasField("circleTyped"); prefix=baseline?"before-":lang+"-";
        RuntimeEnvironment.setFontScale(font);
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang",lang).putString("theme","dark").putString("map","nomap").putFloat("railX",left?0:1).putFloat("railY",.46f).commit();
        controller=Robolectric.buildActivity(MainActivity.class).setup(); a=controller.get(); root=a.getWindow().getDecorView();
        settle(); a.map.getController().setZoom(19.0); a.map.getController().setCenter(new org.osmdroid.util.GeoPoint(pt[0],pt[1])); settle();
    }
    private boolean hasField(String name) { try { CadUi.class.getDeclaredField(name); return true; } catch(NoSuchFieldException e){ return false; } }
    @After public void close(){ if(controller!=null) controller.pause().stop().destroy(); }
    private void settle(){ for(int i=0;i<4;i++){root.forceLayout(); root.measure(View.MeasureSpec.makeMeasureSpec(viewportWidth,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(viewportHeight,View.MeasureSpec.EXACTLY));root.layout(0,0,viewportWidth,viewportHeight); root.getViewTreeObserver().dispatchOnPreDraw(); Shadows.shadowOf(Looper.getMainLooper()).idle();} }
    private void shot(String key) throws Exception {
        settle(); Bitmap b=Bitmap.createBitmap(viewportWidth,viewportHeight,Bitmap.Config.ARGB_8888); root.draw(new Canvas(b));
        File dir=new File("/tmp/survey42-renders"); dir.mkdirs(); try(FileOutputStream out=new FileOutputStream(new File(dir,prefix+key+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);} b.recycle();
    }
    private Rect screenBounds(View v){ int[] loc=new int[2];v.getLocationOnScreen(loc);return new Rect(loc[0],loc[1],loc[0]+v.getWidth(),loc[1]+v.getHeight()); }
    private Rect bounds(View v){ int[] loc=new int[2];v.getLocationInWindow(loc);return new Rect(loc[0],loc[1],loc[0]+v.getWidth(),loc[1]+v.getHeight()); }
    private void geometry(){
        settle(); Rect card=bounds(a.cad.cardWrap); if (baseline) return;
        Rect panel=bounds(a.cad.card);
        for (ViewGroup group:new ViewGroup[]{(ViewGroup)a.mapRail(),a.mapZoomCol})
            for(int i=0;i<group.getChildCount();i++) {
                View control=group.getChildAt(i);
                if (control.getVisibility()==View.VISIBLE)
                    assertFalse("visible control intersects card: " + panel + " vs " + bounds(control),Rect.intersects(panel,bounds(control)));
            }
        View snap=a.cad.card.findViewWithTag("draw-snap");
        if(snap!=null) assertFalse("X intersects Snap",Rect.intersects(bounds(snap),bounds(a.cad.cardX)));
        assertTrue(card.bottom<=bounds(a.cad.bar).top);
        {
            int normalWidth=Math.max(1,Math.min(((View)a.cad.cardWrap.getParent()).getWidth()-a.ui.dp(76),a.ui.dp(360)));
            assertEquals("normal CAD card width",normalWidth,card.width());
        }
    }
    private View find(View v,String text){
        if(v.getVisibility()!=View.VISIBLE)return null;
        if(v instanceof TextView && text.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof ViewGroup) for(int i=0;i<((ViewGroup)v).getChildCount();i++){ View f=find(((ViewGroup)v).getChildAt(i),text);if(f!=null)return f; }
        return null;
    }
    private void drawState(int mode, int vertices, String key) throws Exception {
        a.cad.setMode(CadUi.SELECT); a.cad.setMode(mode);
        for(int i=0;i<vertices;i++) a.cad.tapFree(pt[0]+i*.0001,pt[1]+(i%2)*.00015);
        geometry(); shot(key);
    }
    private void circle(boolean ar) throws Exception { circle(ar,false); }
    private void circle(boolean ar, boolean narrow) throws Exception {
        if(narrow)viewportWidth=960;
        setup(ar?"ar":"en",ar?1.3f:1f,ar);
        a.cad.setMode(CadUi.SELECT); line(0,0,1,0);a.updateEmptyCard(); settle();
        Rect zoomBefore=bounds(a.mapZoomCol), railBefore=bounds(a.mapRail());
        if(!narrow)drawState(CadUi.CIRCLE,0,"circle-center");else a.cad.setMode(CadUi.CIRCLE);
        a.cad.tapFree(pt[0],pt[1]); geometry(); shot(narrow?"circle-radius-narrow":"circle-radius");
        if(baseline)return;
        for(String label : ar?new String[]{"اكتب المقاس","إعادة تحديد المركز","استخدم نصف القطر من الخريطة"}:new String[]{"Type a size","Reset center","Use map radius"}) {
            TextView action=(TextView)find(a.cad.card,label);assertNotNull(label,action);assertNotNull(action.getCompoundDrawablesRelative()[0]);
        }
        TextView mapChoice=(TextView)find(a.cad.card,ar?"استخدم نصف القطر من الخريطة":"Use map radius");
        TextView typedChoice=(TextView)find(a.cad.card,ar?"اكتب المقاس":"Type a size");
        TextView resetMap=(TextView)find(a.cad.card,ar?"إعادة تحديد المركز":"Reset center");
        verifyCirclePair(mapChoice,typedChoice);
        assertTrue(bounds(resetMap).top>=bounds(mapChoice).bottom);
        assertTrue(resetMap.performClick());assertTrue(a.cad.draft.isEmpty());
        a.cad.tapFree(pt[0],pt[1]);
        View type=find(a.cad.card,ar?"اكتب المقاس":"Type a size");assertNotNull(type);type.performClick();geometry();shot(narrow ? "circle-typed-narrow" : "circle-typed");
        assertEquals("zoom stays put with card open",zoomBefore,bounds(a.mapZoomCol));
        assertEquals("rail stays put with card open",railBefore,bounds(a.mapRail()));
        int hidden=0;
        for(ViewGroup group:new ViewGroup[]{(ViewGroup)a.mapRail(),a.mapZoomCol})
            for(int i=0;i<group.getChildCount();i++) {
                View icon=group.getChildAt(i);Rect spot=bounds(icon), panel=bounds(a.cad.card);
                if(!Rect.intersects(spot,panel)) { assertEquals(View.VISIBLE,icon.getVisibility());continue; }
                assertEquals(View.INVISIBLE,icon.getVisibility());hidden++;
                // Touch through the actual window, inside the covered icon's original rectangle.
                float x=spot.centerX(),y=spot.centerY();double oldZoom=a.map.getZoomLevelDouble();
                long now=android.os.SystemClock.uptimeMillis();
                MotionEvent down=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,x,y,0);
                MotionEvent up=MotionEvent.obtain(now,now+45,MotionEvent.ACTION_UP,x,y,0);
                root.dispatchTouchEvent(down);root.dispatchTouchEvent(up);down.recycle();up.recycle();settle();
                assertEquals(oldZoom,a.map.getZoomLevelDouble(),0);
                assertNull(a.openSheet);
            }
        assertTrue("fixture exercises an actually covered control",hidden>0);
        TextView reset=(TextView)find(a.cad.card,ar?"تراجع":"Undo");assertNotNull(reset);
        TextView create=(TextView)find(a.cad.card,ar?"إنشاء":"Create");assertNotNull(create);
        assertNull(find(a.cad.card,ar?"إرشاد":"Map help"));
        assertNull(find(a.cad.card,ar?"إنشاء الدائرة":"Create circle"));
        verifyCirclePair(reset,create);
        if(narrow){
            assertEquals(320,a.getResources().getConfiguration().screenWidthDp);
            assertTrue("rail fully inside viewport",bounds(a.mapRail()).right<=viewportWidth);
            assertTrue("zoom fully inside viewport",bounds(a.mapZoomCol).right<=viewportWidth);
        }
        assertNotNull(reset.getCompoundDrawablesRelative()[0]);assertNotNull(create.getCompoundDrawablesRelative()[0]);
        android.widget.EditText bad=a.cad.card.findViewWithTag("circle-size");bad.setText("0");
        assertTrue(create.performClick());assertEquals(1,a.cad.draft.size());assertEquals(1,a.store.lines.size());
        assertEquals(ar ? "اكتب قيمة أكبر من صفر" : "Type a value more than zero",
                org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        assertNull(find(a.cad.card,ar?"تحديد نصف القطر":"Set radius"));
        assertTrue(reset.performClick());assertEquals(0,a.cad.draft.size());
        a.cad.tapFree(pt[0],pt[1]);find(a.cad.card,ar?"اكتب المقاس":"Type a size").performClick();
        assertTrue(find(a.cad.card,ar?"القطر":"Diameter").performClick());
        android.widget.EditText size=a.cad.card.findViewWithTag("circle-size");assertNotNull(size);
        size.setText("20"); assertTrue(find(a.cad.card,ar?"إنشاء":"Create").performClick());
        assertEquals(2,a.store.lines.size());assertTrue(a.store.lines.get(1).isCircle());assertEquals(10,a.store.lines.get(1).param,.005);
        a.cad.setMode(CadUi.CIRCLE); a.cad.tapFree(pt[0],pt[1]);a.cad.tapFree(pt[0]+.0001,pt[1]);
        assertEquals(3,a.store.lines.size());assertTrue(a.store.lines.get(2).isCircle());
        a.cad.setMode(CadUi.CIRCLE);a.cad.tapFree(pt[0]+.001,pt[1]);
        find(a.cad.card,ar?"اكتب المقاس":"Type a size").performClick();
        assertTrue(find(a.cad.card,ar?"إنشاء":"Create").performClick());
        assertEquals(4,a.store.lines.size());assertTrue(a.store.lines.get(3).isCircle());
        assertTrue(a.store.lines.get(3).param>100);
        a.cad.setMode(CadUi.CIRCLE);a.cad.tapFree(pt[0]+.001,pt[1]);
        assertTrue(find(a.cad.card,ar?"استخدم نصف القطر من الخريطة":"Use map radius").performClick());
        assertEquals(5,a.store.lines.size());assertTrue(a.store.lines.get(4).isCircle());
        a.cad.clearSel();settle();
        assertEquals("zoom did not move",zoomBefore,bounds(a.mapZoomCol));
        assertEquals("rail did not move",railBefore,bounds(a.mapRail()));
        assertEquals("saved rail position intact",.46f,a.store.prefs.getFloat("railY",-1),0f);
        for(ViewGroup group:new ViewGroup[]{(ViewGroup)a.mapRail(),a.mapZoomCol})
            for(int i=0;i<group.getChildCount();i++)assertEquals(View.VISIBLE,group.getChildAt(i).getVisibility());
        shot(narrow?"circle-controls-restored-narrow":"circle-controls-restored");
    }
    private void verifyCirclePair(TextView arrow,TextView check){
        Rect l=bounds(arrow),r=bounds(check);
        assertEquals("same visual row",l.top,r.top);assertEquals("same height",l.bottom,r.bottom);
        assertTrue("equal half widths",Math.abs(l.width()-r.width())<=1);
        assertTrue("separate buttons",!Rect.intersects(l,r));
        for(TextView b:new TextView[]{arrow,check}) {
            assertEquals("balanced drawable insets for centered text",b.getCompoundPaddingLeft(),b.getCompoundPaddingRight());
            assertEquals(View.TEXT_ALIGNMENT_CENTER,b.getTextAlignment());
            android.text.Layout x=b.getLayout();assertNotNull(x);
            assertEquals(b.getText().length(),x.getLineEnd(x.getLineCount()-1));
            assertTrue(x.getHeight()<=b.getHeight()-b.getCompoundPaddingTop()-b.getCompoundPaddingBottom()+1);
            for(int i=0;i<x.getLineCount();i++){assertEquals(0,x.getEllipsisCount(i));assertTrue(b.getText()+" line "+i+" width "+x.getLineWidth(i)+" vs "+x.getWidth(),x.getLineWidth(i)<=x.getWidth()+1);}
        }
    }
    @Test public void circleEnglishLowRight() throws Exception { circle(false); }
    @Test public void circleArabicLargeTextLowLeft() throws Exception { circle(true); }
    @Config(qualifiers="w320dp-h760dp-xxhdpi")
    @Test public void mapStyleWordsStayIntactWithCreditsShown() throws Exception {
        viewportWidth=960;setup("en",1.3f,false);
        a.store.prefs.edit().putString("map","sat").commit(); a.rebuildStyleSeg(); settle();
        TextView sat=(TextView)find(a.styleSeg,"Satellite"); assertNotNull(sat);
        assertEquals(1,sat.getLineCount());
        assertNotNull(a.styleSeg.findViewWithTag("attrSeg"));
        shot("audit-map-styles");
    }
    @Config(qualifiers="w320dp-h760dp-xxhdpi")
    @Test public void circleEnglishNarrowViewport() throws Exception { circle(false,true); }
    @Config(qualifiers="w320dp-h760dp-xxhdpi")
    @Test public void circleArabicLargeTextNarrowViewport() throws Exception { circle(true,true); }
    @Config(qualifiers="w320dp-h760dp-xxhdpi")
    @Test public void areaCreateEnglishLargeNarrow() throws Exception { areaCreate(false); }
    @Config(qualifiers="w320dp-h760dp-xxhdpi")
    @Test public void areaCreateArabicLargeNarrow() throws Exception { areaCreate(true); }
    private void areaCreate(boolean ar) throws Exception {
        viewportWidth=960;setup(ar?"ar":"en",1.3f,ar);a.cad.setMode(CadUi.AREA);geometry();
        shot("area-create-empty");
        String label=ar?"إنشاء":"Create";
        TextView create=(TextView)find(a.cad.card,label);assertNotNull(create);
        assertNotNull(create.getCompoundDrawablesRelative()[0]);
        assertEquals(create.getCompoundPaddingLeft(),create.getCompoundPaddingRight());
        assertEquals(View.TEXT_ALIGNMENT_CENTER,create.getTextAlignment());assertEquals(1,create.getLineCount());
        assertEquals(label.length(),create.getLayout().getLineEnd(0));
        assertTrue(create.getLayout().getLineWidth(0)<=create.getLayout().getWidth()+1);
        assertTrue(bounds(create).bottom<bounds(find(a.cad.card,ar?"إضافة نقطة":"Add point")).top);
        assertTrue(create.performClick());assertTrue(a.store.lines.isEmpty());
        assertEquals(ar?"أضف ٣ نقاط أولًا":"Add 3 points first",org.robolectric.shadows.ShadowToast.getTextOfLatestToast());
        for(int i=0;i<3;i++) a.cad.tapFree(pt[0]+i*.0001,pt[1]+(i%2)*.00015);
        geometry();shot("area-create-ready");
        assertTrue(find(a.cad.card,label).performClick());assertEquals(1,a.store.lines.size());assertTrue(a.store.lines.get(0).closed);
        a.cad.startCloudDraw();settle();assertNull(find(a.cad.card,label));
        a.cad.setMode(CadUi.LINE);settle();assertNull(find(a.cad.card,label));
    }
    @Config(qualifiers="w320dp-h760dp-xxhdpi")
    @Test public void centerMenusEnglish() throws Exception { centeredMenus(false); }
    @Config(qualifiers="w320dp-h760dp-xxhdpi")
    @Test public void centerMenusArabic() throws Exception { centeredMenus(true); }
    private void centeredMenus(boolean ar) throws Exception {
        viewportWidth=960;setup(ar?"ar":"en",1.3f,ar);line(0,0,10,0);a.afterEdit();settle();
        a.cad.editRowToggle();shotMenu("center-edit",14);a.cad.hideDrawRow();
        a.cad.drawSheet();shotMenu("center-draw",9);a.cad.hideDrawRow();
        a.cad.measureRowToggle();shotMenu("center-measure",5);a.cad.hideDrawRow();
        a.cad.layersSheet();settle();
        android.app.Dialog layers=latestDialog("center-layers");
        View sheet=layers.getWindow().getDecorView();android.view.WindowManager.LayoutParams lp=layers.getWindow().getAttributes();
        assertEquals(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL,lp.gravity);assertTrue(lp.y>=a.cad.zoomBaseMargin);
        assertEquals(viewportWidth-2*a.ui.dp(12),lp.width);
        assertLayerWindowNotDimmed(lp);
        // Force the rail to overlap the centered dialog, then confirm the same controls return.
        View rail=a.mapRail();android.widget.FrameLayout.LayoutParams rp=(android.widget.FrameLayout.LayoutParams)rail.getLayoutParams();
        rp.gravity=Gravity.TOP|Gravity.LEFT;rp.leftMargin=(viewportWidth-rail.getWidth())/2;rp.topMargin=viewportHeight-lp.y-a.ui.dp(130);
        rail.setLayoutParams(rp);settle();
        overlayPreview(sheet,lp.width,0,"center-layers",true);
        View covered=((ViewGroup)rail).getChildAt(0);Rect hidden=bounds(covered);
        assertEquals("the centered layer window hides a covered rail icon",View.INVISIBLE,covered.getVisibility());
        View layerName=find(sheet,"SURVEY");assertNotNull(layerName);
        assertTrue(((View)layerName.getParent()).performClick());settle();
        android.app.Dialog options=latestDialog("layer-options");
        assertEquals(lp.width,options.getWindow().getAttributes().width);
        assertLayerWindowNotDimmed(options.getWindow().getAttributes());
        overlayPreview(options.getWindow().getDecorView(),lp.width,0,"layer-options",true);
        if (!ar) assertEquals(1, ((TextView)find(options.getWindow().getDecorView(),"Lineweight")).getLineCount());
        options.onBackPressed();settle();assertFalse(options.isShowing());
        assertEquals(View.VISIBLE,covered.getVisibility());assertEquals(hidden,bounds(covered));
    }
    private void assertLayerWindowNotDimmed(android.view.WindowManager.LayoutParams lp) {
        assertEquals(0,lp.flags & android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        assertEquals(0f,lp.dimAmount,0f);
        assertEquals("the menu still owns touch while open",0,lp.flags & android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
    }
    private void shotMenu(String key,int count) throws Exception {
        settle();View panel=a.cad.toolPopup.getContentView();Rect r=new Rect(a.cad.menuBounds);
        assertEquals("menu horizontal center",viewportWidth/2,r.centerX(),1);
        assertEquals("menu bottom remains above the same tool anchor",bounds(key.endsWith("edit")?a.cad.editBtn:key.endsWith("draw")?a.cad.drawBtn:a.cad.measBtn).top-a.ui.dp(3),r.bottom,1);
        assertEquals("all primary menus have the same width and margins",viewportWidth-2*a.ui.dp(12),r.width());
        overlayPreview(panel,r.width(),r.height(),key,false);
        ViewGroup content=(ViewGroup)((ViewGroup)((ViewGroup)panel).getChildAt(0)).getChildAt(0);int cells=0;
        for(int i=0;i<content.getChildCount();i++) if(content.getChildAt(i) instanceof ViewGroup) {
            ViewGroup row=(ViewGroup)content.getChildAt(i);
            for(int k=0;k<row.getChildCount();k++) if(row.getChildAt(k) instanceof ViewGroup) {
                cells++;ViewGroup cell=(ViewGroup)row.getChildAt(k);TextView label=(TextView)cell.getChildAt(1);
                assertTrue(cell.getHeight()>=a.ui.dp(48));
                assertEquals(label.getText().length(),label.getLayout().getLineEnd(label.getLineCount()-1));
                if (!label.getText().toString().contains(" ")) assertEquals(label.getText().toString(),1,label.getLineCount());
            }
        }
        assertEquals(count,cells);
    }
    private void overlayPreview(View panel,int width,int height,String key,boolean dialog) throws Exception {
        int hSpec=View.MeasureSpec.makeMeasureSpec(height>0?height:a.ui.dp(530),height>0?View.MeasureSpec.EXACTLY:View.MeasureSpec.AT_MOST);
        for(int i=0;i<3;i++){panel.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),hSpec);panel.layout(0,0,width,panel.getMeasuredHeight());Shadows.shadowOf(Looper.getMainLooper()).idle();}
        int x=dialog?(viewportWidth-width)/2:a.cad.menuBounds.left,y=dialog?viewportHeight-panel.getHeight()-a.openSheet.getWindow().getAttributes().y:a.cad.menuBounds.top;
        if(dialog) {
            // Robolectric does not place this separate window using platform gravity. Position its decor
            // as Android's bottom and center-horizontal gravity do before checking control collisions.
            Rect windowOrigin=screenBounds(panel);
            int offsetX=windowOrigin.left-panel.getLeft(),offsetY=windowOrigin.top-panel.getTop();
            panel.layout(x-offsetX,y-offsetY,x+width-offsetX,y+panel.getMeasuredHeight()-offsetY);
            root.getViewTreeObserver().dispatchOnPreDraw();
            ViewGroup content=(ViewGroup)panel.findViewById(android.R.id.content);
            View box=((ViewGroup)content.getChildAt(0)).getChildAt(0);
            for(int i=0;i<a.mapZoomCol.getChildCount();i++) {
                View zoom=a.mapZoomCol.getChildAt(i);
                Rect expected=new Rect(x,y,x+box.getWidth(),y+box.getHeight());
                if(Rect.intersects(expected,bounds(zoom)))
                    assertEquals("Covered zoom icon is hidden: window="+bounds(box)+" screen="+screenBounds(box)+" expected="+expected+" buttonScreen="+screenBounds(zoom)+" root="+screenBounds(root),View.INVISIBLE,zoom.getVisibility());
            }
        }
        Bitmap b=Bitmap.createBitmap(viewportWidth,viewportHeight,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);root.draw(c);
        if(dialog) {
            android.view.WindowManager.LayoutParams lp=a.openSheet.getWindow().getAttributes();
            if((lp.flags & android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)!=0)
                c.drawColor(Math.round(lp.dimAmount*255)<<24);
        }
        c.translate(x,y);panel.draw(c);
        File dir=new File("/tmp/survey42-renders");dir.mkdirs();try(FileOutputStream f=new FileOutputStream(new File(dir,prefix+key+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();
    }
    @Config(qualifiers="w320dp-h760dp-xxhdpi")
    @Test public void circleToPropertiesResizedArabic() throws Exception {circleToProperties(true);}
    @Config(qualifiers="w320dp-h760dp-xxhdpi")
    @Test public void circleToPropertiesResizedEnglish() throws Exception {circleToProperties(false);}
    private void circleToProperties(boolean ar) throws Exception {
        viewportWidth=960;setup(ar?"ar":"en",1.3f,ar);
        a.cad.setMode(CadUi.CIRCLE);a.cad.tapFree(pt[0],pt[1]);find(a.cad.card,ar?"اكتب المقاس":"Type a size").performClick();
        android.widget.EditText field=a.cad.card.findViewWithTag("circle-size");field.requestFocus();field.setText("540");
        View mapFrame=(View)a.cad.cardWrap.getParent();
        assertTrue(find(a.cad.card,ar?"إنشاء":"Create").performClick());settle();
        assertEquals(1,a.store.lines.size());assertTrue(a.store.lines.get(0).isCircle());assertEquals(1,a.cad.selKind);
        android.widget.ScrollView sv=(android.widget.ScrollView)a.cad.card.getParent();
        assertEquals(0,sv.getScrollY());assertTrue(sv.isVerticalScrollBarEnabled());
        assertTrue(bounds(sv).bottom<bounds(a.cad.bar).top);assertTrue(bounds(a.cad.cardX).top>=bounds(sv).top);
        geometry();assertEquals(0,range(sv));shot("circle-selection-full");
        // Re-measure the actual map frame as Android does when the IME or a short window reduces its height.
        int shortMap=a.ui.dp(455);
        mapFrame.forceLayout();mapFrame.measure(View.MeasureSpec.makeMeasureSpec(viewportWidth,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(shortMap,View.MeasureSpec.EXACTLY));
        mapFrame.layout(mapFrame.getLeft(),mapFrame.getTop(),mapFrame.getLeft()+viewportWidth,mapFrame.getTop()+shortMap);
        assertTrue("short viewport exercises scrolling: card "+a.cad.card.getHeight()+" viewport "+sv.getHeight(),range(sv)>0);
        assertTrue(bounds(sv).bottom<bounds(a.cad.bar).top);
        paintView(mapFrame,"circle-selection-short-top");
        sv.scrollTo(0,range(sv));paintView(mapFrame,"circle-selection-short-bottom");assertTrue(sv.getScrollY()>0);
        for(View v=mapFrame;v!=null;v=v.getParent() instanceof View?(View)v.getParent():null)v.forceLayout();settle();
        assertEquals(0,range(sv));
        a.cad.setMode(CadUi.AREA);for(int i=0;i<3;i++)a.cad.tapFree(pt[0]+i*.0001,pt[1]+(i%2)*.00015);
        assertTrue(find(a.cad.card,ar?"إنشاء":"Create").performClick());geometry();assertEquals(0,range(sv));shot("area-selection-full");
    }
    @Test public void drawCards() throws Exception {
        setup("en",1f,false);
        drawState(CadUi.POINT,0,"draw-point");drawState(CadUi.LINE,2,"draw-line");drawState(CadUi.AREA,2,"draw-area");
        drawState(CadUi.RECT,1,"draw-rectangle");drawState(CadUi.ARC,2,"draw-arc");drawState(CadUi.LEADER,2,"draw-leader");
        a.cad.startCloudDraw();a.cad.tapFree(pt[0],pt[1]);geometry();shot("draw-cloud");
    }
    private void renderView(View v,String key,int width) throws Exception {
        assertNotNull(key,v);
        int max=1900;
        v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(max,View.MeasureSpec.AT_MOST));
        v.layout(0,0,width,v.getMeasuredHeight());
        paintView(v,key);
    }
    private void paintView(View v,String key) throws Exception {
        Bitmap b=Bitmap.createBitmap(v.getWidth(),Math.max(1,v.getHeight()),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
        File dir=new File("/tmp/survey42-renders");dir.mkdirs();try(FileOutputStream f=new FileOutputStream(new File(dir,prefix+key+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();
    }
    private android.app.Dialog latestDialog(String key) {
        android.app.Dialog d=org.robolectric.shadows.ShadowDialog.getLatestDialog();assertNotNull(key,d);assertTrue(key,d.isShowing());return d;
    }
    private void dialog(String key) throws Exception {
        android.app.Dialog d=latestDialog(key);View v=d.getWindow().getDecorView();int width=key.startsWith("layer")?852:1008;
        renderView(v,key,width);
        if(key.equals("dialog-cadExportChoice") || key.equals("dialog-exportFlow")) {
            android.widget.ScrollView scroll=scroll(v);assertNotNull(scroll);
            assertNotNull(find(scroll,"Export")); assertNotNull(find(scroll,"Cancel"));
            scroll.scrollTo(0,range(scroll));
            if(scroll.getScrollY()>0) paintView(v,key+"-bottom");
            else if(key.equals("dialog-cadExportChoice")) {
                View content=scroll.getChildAt(0);
                assertTrue(content.getHeight()>0);
                Bitmap b=Bitmap.createBitmap(content.getWidth(),Math.min(content.getHeight(),a.ui.dp(270)),Bitmap.Config.ARGB_8888);
                Canvas canvas=new Canvas(b); canvas.drawColor(a.ui.card); canvas.translate(0,b.getHeight()-content.getHeight());content.draw(canvas);
                try(FileOutputStream f=new FileOutputStream(new File("/tmp/survey42-renders",prefix+key+"-footer-content.png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();
            }
        }
        d.dismiss();settle();
    }
    private android.widget.ScrollView scroll(View v) {
        android.widget.ScrollView best=v instanceof android.widget.ScrollView?(android.widget.ScrollView)v:null;
        if(v instanceof ViewGroup) for(int i=0;i<((ViewGroup)v).getChildCount();i++) {
            android.widget.ScrollView sv=scroll(((ViewGroup)v).getChildAt(i));if(range(sv)>range(best))best=sv;
        }
        return best;
    }
    private int range(android.widget.ScrollView v) {return v==null||v.getChildCount()==0?-1:Math.max(0,v.getChildAt(0).getHeight()-v.getHeight());}
    private View clickable(View text) { while(text!=null&&!text.isClickable())text=(View)text.getParent(); return text; }
    private void clickInDialog(String key,String text) {
        View v=clickable(find(latestDialog(key).getWindow().getDecorView(),text));assertNotNull(text,v);assertTrue(v.performClick());
    }
    private void invoke(Object target,String name,Class<?>[] types,Object... args) throws Exception {
        java.lang.reflect.Method m=target.getClass().getDeclaredMethod(name,types);m.setAccessible(true);m.invoke(target,args);
    }
    private Store.SLine line(double x,double y,double x2,double y2) {
        Store.SLine l=new Store.SLine(); l.crs="UTM:38";l.layer="SURVEY";l.pts.add(new double[]{669460+x,2734272+y,10});l.pts.add(new double[]{669460+x2,2734272+y2,12});a.store.lines.add(l);return l;
    }
    @Config(qualifiers="w320dp-h760dp-xxhdpi")
    @Test public void cancellationCardsArabicNarrow() throws Exception { cancellationCards(true); }
    @Config(qualifiers="w320dp-h760dp-xxhdpi")
    @Test public void cancellationCardsEnglishNarrow() throws Exception { cancellationCards(false); }
    private void cancellationCards(boolean ar) throws Exception {
        viewportWidth=960;setup(ar?"ar":"en",1.3f,ar);prefix+=("audit-");
        Store.SLine first=line(-30,0,0,0),second=line(.1,0,0,30);a.afterEdit();
        a.cad.startCopy(first);assertEquals(3,a.store.lines.size());auditCancel(ar,"copy");assertEquals(2,a.store.lines.size());
        a.cad.selKind=1;a.cad.selIdx=0;a.cad.selSet.add(0);a.cad.selSet.add(1);a.cad.joinSelected();
        auditCancel(ar,"join");assertEquals(2,a.store.lines.size());assertEquals(2,a.cad.selSet.size());a.cad.clearSel();
        a.cad.startBreak();auditCancel(ar,"break-pick");assertFalse(a.cad.breakOp);
        a.cad.startBreak();a.cad.selKind=1;a.cad.selIdx=0;a.cad.breakStage=1;a.cad.breakSeg=0;a.cad.breakT=.5;
        a.cad.breakEN=new double[]{669445,2734272};a.cad.refreshCard();auditCancel(ar,"break-cut");assertFalse(a.cad.breakOp);assertEquals(2,a.store.lines.size());
        for(int k=1;k<=4;k++){a.cad.startCornerOp(k,2);auditCancel(ar,"corner-"+k);assertEquals(0,a.cad.cornerOp);}
        second.pts.set(0,new double[]{669460,2734272,10});a.cad.startCornerOp(2,2);a.cad.cornerPick(0,true);a.cad.cornerPick(1,false);
        assertEquals(2,a.cad.cornerStage);auditCancel(ar,"corner-confirm");assertEquals(0,a.cad.cornerOp);assertEquals(2,a.store.lines.size());
        a.cad.setMode(CadUi.CLOUD);auditCancel(ar,"cloud-choice");assertEquals(CadUi.SELECT,a.cad.mode);
        a.cad.startCloudDraw();a.cad.tapFree(pt[0],pt[1]);auditCancel(ar,"cloud-draw");assertFalse(a.cad.cloudDraw);assertEquals(CadUi.SELECT,a.cad.mode);
    }
    private void auditCancel(boolean ar,String key) throws Exception {
        geometry();assertNull(find(a.cad.card,ar?"إلغاء":"Cancel"));assertTrue(a.cad.cardX.isShown());shot(key);assertTrue(a.cad.cardX.performClick());
    }
    @Test public void editCardsAndDialogs() throws Exception {
        setup("en",1f,false);
        Store.SLine l=line(-30,0,0,0), l2=line(.1,0,0,30);a.afterEdit();
        a.cad.selKind=1;a.cad.selIdx=0;a.cad.refreshCard();geometry();shot("edit-selection");a.cad.editRowToggle();
        renderView(a.cad.toolPopup.getContentView(),"edit-menu",a.cad.toolPopup.getWidth());a.cad.hideDrawRow();
        for(String op:new String[]{"move","rot","scale","offset"}){a.cad.editAction(op,l);dialog("edit-"+op);}
        a.cad.arrayDialog(l);dialog("edit-array");
        a.cad.arrayDialog(l);clickInDialog("polar","Polar");dialog("edit-array-polar");
        a.cad.startCopy(l);geometry();shot("edit-copy");a.cad.cancelCopy();
        for(int k=1;k<=4;k++){a.cad.startCornerOp(k,2);geometry();shot("edit-corner-"+k);a.cad.cancelPendingEdit();}
        for(boolean b:new boolean[]{false,true}){a.cad.cornerDialog(b);dialog(b?"edit-fillet-size":"edit-chamfer-size");}
        l2.pts.set(0,new double[]{669460,2734272,10});
        a.cad.startCornerOp(2,2);a.cad.cornerPick(0,true);a.cad.cornerPick(1,false);assertEquals(2,a.cad.cornerStage);geometry();shot("edit-fillet-review");a.cad.cancelPendingEdit();
        l2.pts.set(0,new double[]{669460.1,2734272,10});
        a.cad.selKind=1;a.cad.selIdx=0;a.cad.selSet.add(0);a.cad.selSet.add(1);a.cad.joinSelected();geometry();shot("edit-join");a.cad.cancelPendingEdit();a.cad.clearSel();
        a.cad.startBreak();geometry();shot("edit-break");
        a.cad.selKind=1;a.cad.selIdx=0;a.cad.breakStage=1;a.cad.breakSeg=0;a.cad.breakT=.5;a.cad.breakEN=new double[]{669445,2734272};a.cad.refreshCard();geometry();shot("edit-break-marker");a.cad.cancelPendingEdit();a.cad.selKind=1;a.cad.selIdx=0;a.cad.editAction("vert",l);geometry();shot("edit-vertex");
        a.cad.setMode(CadUi.SELECT);a.cad.selKind=1;a.cad.selIdx=0;a.cad.editSheet();dialog("edit-shape-menu");
        a.cad.selKind=1;a.cad.selIdx=0;a.cad.deleteSelected();dialog("edit-delete");
        Store.SLine c=line(0,0,0,0); c.pts.remove(1);c.kind="C";c.closed=true;c.param=10;
        a.cad.editAction("rad",c);dialog("edit-circle-radius");
        Store.SLine r=line(0,0,20,0);r.closed=true;r.pts.add(new double[]{669480,2734282});r.pts.add(new double[]{669460,2734282});
        a.cad.editAction("dims",r);dialog("edit-rectangle-dims");
        a.cad.selSet.add(0);a.cad.selSet.add(1);a.cad.refreshCard();geometry();shot("edit-multi");
        invoke(a.cad,"linePropertiesSheet",new Class<?>[0]);dialog("edit-properties");
        a.cad.clearSel();Store.SText text=new Store.SText();text.crs=l.crs;text.text="Survey stake";text.layer="TEXT";text.e=669470;text.n=2734285;text.h=2;a.store.texts.add(text);
        a.cad.selKind=2;a.cad.selIdx=0;a.cad.refreshCard();geometry();shot("edit-text-selected");
        invoke(a.cad,"textDialog",new Class<?>[]{Store.SText.class},text);dialog("edit-text-dialog");
        a.cad.clearSel();a.cad.selKind=1;a.cad.selIdx=a.store.lines.indexOf(c);int before=a.store.lines.size();a.cad.explodeSelected();assertEquals(before+35,a.store.lines.size());shot("edit-explode-result");
    }
    @Test public void measureAndLayers() throws Exception {
        setup("ar",1.3f,true);line(-15,0,12,0);a.afterEdit();
        a.cad.measureRowToggle();renderView(a.cad.toolPopup.getContentView(),"measure-menu",a.cad.toolPopup.getWidth());a.cad.hideDrawRow();
        for(int k=0;k<4;k++) { a.cad.setMode(CadUi.SELECT);a.cad.setMeasureKind(k);
            for(int n=0;n<3;n++)a.cad.tapFree(pt[0]+n*.0001,pt[1]+(n%2)*.00015);
            geometry();shot("measure-"+k+"-input");a.cad.done();geometry();shot("measure-"+k+"-result");
        }
        a.cad.setMode(CadUi.SELECT);a.cad.layersSheet();dialog("layer-list");
        for(int k=0;k<4;k++){invoke(a.cad,"layerOpsSheet",new Class<?>[]{String.class,String.class,int.class},"SURVEY","SURVEY",k);dialog("layer-option-"+k);}
        a.cad.snapSheet();dialog("snap-settings");a.cad.snapSheet();clickInDialog("advanced snap","متقدم");dialog("snap-advanced");
        a.cad.findDialog();dialog("measure-find");
        Store.SPoint point=new Store.SPoint();point.name="P1";point.crs="UTM:38";point.e=669460;point.n=2734272;a.store.points.add(point);
        a.cad.findDialog();dialog("measure-find-matches");
        a.cad.layersSheet();android.app.Dialog list=latestDialog("new layer");clickInDialog("new layer","طبقة جديدة");dialog("layer-create");list.dismiss();
        invoke(a.cad,"layerOpsSheet",new Class<?>[]{String.class,String.class,int.class},"SURVEY","SURVEY",0);
        android.app.Dialog layer=latestDialog("rename layer");clickInDialog("rename layer","إعادة تسمية");dialog("layer-rename");
        layer.dismiss();
        invoke(a.cad,"layerOpsSheet",new Class<?>[]{String.class,String.class,int.class},"SURVEY","SURVEY",0);
        layer=latestDialog("delete layer");clickInDialog("delete layer","حذف");dialog("layer-delete");layer.dismiss();
        drawState(CadUi.AREA,2,"draw-area");drawState(CadUi.RECT,1,"draw-rectangle");
        a.cad.setMode(CadUi.SELECT);a.cad.drawSheet();renderView(a.cad.toolPopup.getContentView(),"draw-menu",a.cad.toolPopup.getWidth());a.cad.hideDrawRow();
        searchPreview("الإحداثيات");
        a.store.prefs.edit().putString("map","street").commit();invoke(a,"rebuildStyleSeg",new Class<?>[0]);shot("map-style-credit");
    }
    private void verifySearchRow(View v, boolean ar) {
        String[] modes=ar ? new String[]{"الاسم","الإحداثيات","المنسوب","الكود"} : new String[]{"Name","Coordinates","Elevation","Code"};
        Integer top=null;
        for(String label:modes){
            TextView t=(TextView)find(v,label);assertNotNull(label,t);
            android.widget.HorizontalScrollView strip=(android.widget.HorizontalScrollView)t.getParent().getParent();
            assertTrue(label,t.getWidth()>0 && t.getHeight()>0);
            assertTrue(label,t.getLeft()>=strip.getScrollX() && t.getRight()<=strip.getScrollX()+strip.getWidth());
            int y=bounds(t).top;if(top==null)top=y;assertEquals(label,top.intValue(),y);
            assertEquals(label,1,t.getLineCount());
            assertTrue(label,android.text.Layout.getDesiredWidth(t.getText(),t.getPaint())<=t.getWidth()-t.getCompoundPaddingLeft()-t.getCompoundPaddingRight()+1);
        }
    }
    private void searchPreview(String name) throws Exception {
        invoke(a,"searchSheet",new Class<?>[0]);
        android.app.Dialog d=latestDialog("search");View v=d.getWindow().getDecorView();
        renderView(v,"dialog-searchSheet",1008);
        android.widget.EditText query=v.findViewWithTag("pointSearchQuery");
        boolean ar=name.equals("الإحداثيات");
        assertEquals(ar?Gravity.RIGHT:Gravity.LEFT,query.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK);
        assertNotNull(find(v,ar?"الاسم":"Name"));
        assertEquals(ar?"اسم النقطة":"Point name",query.getHint().toString());
        query.setText("1");
        assertEquals("numeric matching remains available with the Name label",1,((android.widget.ListView)v.findViewWithTag("pointSearchList")).getAdapter().getCount());
        query.setText("");
        if(ar){query.setText("نقطة");renderView(v,"dialog-search-name-typed",1008);query.setText("");}
        TextView tab=(TextView)find(v,name);assertNotNull(tab);assertEquals(1,tab.getLineCount());
        assertTrue(tab.performClick());
        renderView(v,"dialog-search-coordinates-narrow",850);
        tab=(TextView)find(v,name);assertNotNull(tab);assertEquals(1,tab.getLineCount());
        verifySearchRow(v,ar);
        android.widget.LinearLayout nv=v.findViewWithTag("result-northing");assertNotNull(nv);
        assertEquals("keep a coordinate value together",1,((TextView)nv.getChildAt(1)).getLineCount());
        query=v.findViewWithTag("pointSearchQuery");assertEquals(ar?Gravity.RIGHT:Gravity.LEFT,query.getGravity() & Gravity.HORIZONTAL_GRAVITY_MASK);
        assertEquals(View.TEXT_DIRECTION_LTR,query.getTextDirection());
        if(ar){
            query.setText("-123.45");renderView(v,"dialog-search-coordinates-typed",850);
            assertTrue(find(v,"المنسوب").performClick());renderView(v,"dialog-search-elevation-narrow",850);
            assertEquals(1,((TextView)find(v,"المنسوب")).getLineCount());
            assertTrue(find(v,"الكود").performClick());renderView(v,"dialog-search-code-narrow",850);
            assertEquals(1,((TextView)find(v,"الكود")).getLineCount());
        }
        d.dismiss();settle();
    }
    @Test public void searchEnglishLargeText() throws Exception {
        setup("en",1.3f,false); prefix="en-large-";
        Store.SPoint point=new Store.SPoint();point.name="P1";point.crs="UTM:38";point.e=669460;point.n=2734272;a.store.points.add(point);
        searchPreview("Coordinates");
    }
    @Test public void appDialogsAndDrawMenus() throws Exception {
        setup("en",1f,false);Store.SLine l=line(-15,0,12,0);Store.SPoint pt=new Store.SPoint();pt.name="P1";pt.crs=l.crs;pt.e=669460;pt.n=2734272;pt.hasZ=true;pt.z=12;a.store.points.add(pt);
        Store.SBlk block=new Store.SBlk("Stake");a.store.blocks.add(block);a.afterEdit();
        a.cad.drawSheet();renderView(a.cad.toolPopup.getContentView(),"draw-menu",a.cad.toolPopup.getWidth());a.cad.hideDrawRow();
        a.cad.addText();dialog("draw-text");invoke(a.cad,"placeBlockDialog",new Class<?>[0]);dialog("draw-block");
        a.pointSheet(0);dialog("point-editor");
        for(String name:new String[]{"projectsSheet","exportFlow","cadExportChoice","layoutsSheet","aboutDialog","addManual"}){invoke(a,name,new Class<?>[0]);dialog("dialog-"+name);}
        searchPreview("Coordinates");
        new TraverseUi(a).open();dialog("dialog-traverse"); new ConvertUi(a).open();dialog("dialog-conversion");
        a.cad.elevSheet(l);dialog("dialog-profile");
        invoke(a,"newProjectSheet",new Class<?>[]{String.class,String.class},"","UTM:38");dialog("dialog-new-project");
        invoke(a,"pointsDialog",new Class<?>[]{String.class,String.class},"name,e,n,z\nP1,669460,2734272,12\n", "survey.csv");dialog("dialog-import-points");
        Importer.Result ir=Importer.parseDxf("0\nSECTION\n2\nENTITIES\n0\nLINE\n8\nSURVEY\n10\n0\n20\n0\n11\n1\n21\n2\n0\nENDSEC\n0\nEOF\n");
        invoke(a,"cadSheet",new Class<?>[]{Importer.Result.class,String.class,String.class,String.class},ir,"drawing.dxf","10 KB",a.store.currentId());dialog("dialog-import-cad");
        a.cad.startCloudDraw();for(int n=0;n<3;n++)a.cad.tapFree(this.pt[0]+n*.0001,this.pt[1]+(n%2)*.00015);a.cad.done();dialog("draw-cloud-opts");a.cad.setMode(CadUi.SELECT);
        invoke(a,"updateSheet",new Class<?>[]{UpdateRules.Offer.class},new UpdateRules.Offer("1.0.41","https://example.invalid/app.apk","https://example.invalid/sums.txt",""));dialog("dialog-update");
        invoke(a,"select",new Class<?>[]{int.class},0);invoke(a,"setGuiding",new Class<?>[]{boolean.class},true);shot("guide-compass");
        View mapToggle=find(root,"Map");assertNotNull(mapToggle);clickable(mapToggle).performClick();shot("guide-map");
        invoke(a,"setGuiding",new Class<?>[]{boolean.class},false);
        invoke(a,"showTab",new Class<?>[]{int.class},2);shot("tab-tools");invoke(a,"showTab",new Class<?>[]{int.class},3);shot("tab-settings");
        android.widget.ScrollView settings=scroll(root);assertNotNull(settings);settings.scrollTo(0,range(settings));paintView(root,"tab-settings-bottom");
    }
}
