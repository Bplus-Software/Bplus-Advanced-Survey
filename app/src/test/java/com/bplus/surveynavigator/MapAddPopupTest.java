package com.bplus.surveynavigator;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MapAddPopupTest {
    @Test public void englishMenuShowsEveryActionAbovePlusAndToolbar() throws Exception { verify("en",360,760,1.25f,false); }
    @Test @Config(qualifiers="w320dp-h390dp-xxhdpi") public void arabicShortMapWithLargeFontCanScrollAndReachSave() throws Exception {
        verify("ar",320,390,1.75f,true);
    }
    private void verify(String lang,int w,int h,float font,boolean needScroll)throws Exception {
        RuntimeEnvironment.setFontScale(font);
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("map","nomap").putString("theme","dark")
                .putString("lang",lang).putBoolean("grid",false).commit();
        try(var controller=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=controller.get(); View root=a.getWindow().getDecorView();
            Store.SLine line=new Store.SLine();line.crs=Crs.geo().key;line.closed=true;line.colorRgb=0x4c88c8;
            line.pts.add(new double[]{46.7,24.7});line.pts.add(new double[]{46.702,24.7});line.pts.add(new double[]{46.702,24.702});line.pts.add(new double[]{46.7,24.702});
            a.store.lines.add(line);
            Store.SPoint point=new Store.SPoint();point.name="Sample";point.crs=Crs.geo().key;point.e=46.702;point.n=24.702;a.store.points.add(point);
            a.refreshAll();settle(root,w*3,h*3); a.map.getController().setCenter(new org.osmdroid.util.GeoPoint(24.701,46.701));a.map.getController().setZoom(17.5);settle(root,w*3,h*3);
            View plus=root.findViewWithTag("map-add"); assertTrue(plus.isShown());assertTrue(plus.performClick());
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertNotNull(a.addPopup); View panel=a.addPopup.getContentView();
            LinearLayout list=panel.findViewWithTag("map-add-actions");ScrollView scroll=panel.findViewWithTag("map-add-scroll");
            assertEquals(4,list.getChildCount());
            String[] labels=lang.equals("ar") ? new String[]{"استيراد ملف كاد أو نقاط","إدخال نقطة يدويًا","إضافة نص في الوسط","حفظ ملف النقاط"}
                    : new String[]{"Import CAD or Points file","Add point manually","Add text at center","Save points file"};
            for(int i=0;i<labels.length;i++) assertEquals(labels[i],((TextView)((LinearLayout)list.getChildAt(i)).getChildAt(1)).getText().toString());
            Rect bounds=new Rect(a.addMenuBounds);assertTrue(bounds.top>=0); assertTrue(bounds.left>=0);assertTrue(bounds.right<=w*3);
            int[] xy=new int[2]; plus.getLocationInWindow(xy);assertTrue("must appear above +",bounds.bottom<xy[1]);
            a.cad.bar.getLocationInWindow(xy);assertTrue("toolbar stays clear",bounds.bottom<xy[1]);
            View popupRoot=panel.getRootView(); WindowManager.LayoutParams wm=(WindowManager.LayoutParams)popupRoot.getLayoutParams();
            assertEquals("window x",bounds.left,wm.x); assertEquals("window y",bounds.top,wm.y);
            settle(panel,bounds.width(),bounds.height());
            if(needScroll) {
                assertTrue("large text requires scroll",scroll.canScrollVertically(1));shot(root,panel,bounds,w,h,"ar-add-scroll-first");
                scroll.fullScroll(View.FOCUS_DOWN); Shadows.shadowOf(Looper.getMainLooper()).idle();
                scroll.scrollTo(0,list.getHeight()); assertTrue(scroll.getScrollY()>0);
                View save=list.getChildAt(3);assertTrue("end of last row is on screen",save.getBottom()-scroll.getScrollY()<=scroll.getHeight());
                shot(root,panel,bounds,w,h,"ar-add-scroll-last");assertTrue(save.performClick());
            } else {
                assertFalse("all actions shown with no scrolling",scroll.canScrollVertically(1));
                assertTrue(list.getChildAt(3).getBottom()<=scroll.getHeight());shot(root,panel,bounds,w,h,"en-all-add-actions");
                assertTrue(list.getChildAt(0).performClick());
                var intent=Shadows.shadowOf(a).getNextStartedActivityForResult();assertNotNull(intent);
                assertEquals(android.content.Intent.ACTION_OPEN_DOCUMENT,intent.intent.getAction());
            }
            assertNull(a.addPopup); assertTrue(a.addMenuBounds.isEmpty());
        }
    }
    private static void settle(View v,int w,int h) {
        for(int i=0;i<4;i++) { v.forceLayout();v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);v.getViewTreeObserver().dispatchOnPreDraw();Shadows.shadowOf(Looper.getMainLooper()).idle(); }
    }
    private static void shot(View root,View panel,Rect bounds,int w,int h,String name)throws Exception {
        String dir=System.getenv("BPLUS_ADD_MENU_PROOF_DIR");if(dir==null)return;
        root.getViewTreeObserver().dispatchOnPreDraw();
        Bitmap b=Bitmap.createBitmap(w*3,h*3,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);root.draw(c);c.translate(bounds.left,bounds.top);panel.draw(c);
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));} b.recycle();
    }
}
