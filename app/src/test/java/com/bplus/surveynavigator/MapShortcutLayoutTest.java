package com.bplus.surveynavigator;

import android.app.Dialog;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.TextView;
import java.io.*;
import java.nio.file.Files;
import org.junit.Test;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MapShortcutLayoutTest {
    private static final String[] LEFT={"map-locate-follow","map-fit-work","map-zoom-in","map-zoom-out"};
    private static final String[] RIGHT={"map-view-files","map-undo","map-redo","map-add"};
    @Test public void arabicAtNormalWidthAndExistingListRoute()throws Exception{verify("ar","dark",360,760,true);}
    @Test @Config(qualifiers="w320dp-h580dp-xxhdpi") public void englishAtCompactWidthWithLargeFont()throws Exception{verify("en","light",320,580,false);}
    private static void verify(String lang,String mode,int w,int h,boolean withList)throws Exception {
        RuntimeEnvironment.setFontScale(withList?1f:1.25f);
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("map","nomap").putString("lang",lang).putString("theme",mode).putFloat("railX",0f).putFloat("railY",.85f).putBoolean("grid",false).commit();
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get(); View root=a.getWindow().getDecorView();
            Store.SLine line=new Store.SLine();line.layer="";line.crs=Crs.geo().key;line.closed=true;line.colorRgb=0x4c88c8;
            line.pts.add(new double[]{.001,.001});line.pts.add(new double[]{.003,.001});line.pts.add(new double[]{.0033,.0026});line.pts.add(new double[]{.0011,.0029});
            a.store.lines.add(line);a.refreshAll();a.map.getController().setZoom(17.0);a.map.getController().setCenter(new org.osmdroid.util.GeoPoint(.002,.002));settle(root,w,h);
            Rect[] left=layout(root,LEFT),right=layout(root,RIGHT);Rect map=box(a.map),bar=box(a.cad.bar);
            assertEquals(a.ui.dp(12),left[0].left-map.left); assertEquals(map.centerY(),(left[0].top+left[3].bottom)/2,1);
            View north=root.findViewWithTag("map-compass-mode"), reset=root.findViewWithTag("map-north-reset");
            assertTrue(north.isShown()); assertTrue(reset.isShown());
            Rect n=box(north), r=box(reset);
            assertEquals(left[0].width(),n.width());
            Rect header=box(root.findViewWithTag("map-normal-header"));
            int stackHeight=r.bottom-n.top,gap=a.ui.dp(6);
            boolean inRail=header.bottom+a.ui.dp(7)+stackHeight<=left[0].top-gap||left[3].bottom+stackHeight<=bar.top;
            assertEquals(inRail?left[0].left:left[0].right+a.ui.dp(8),n.left);
            assertTrue(map.contains(n));assertTrue(map.contains(r));assertTrue(r.bottom<=bar.top);
            for(Rect button:right){assertFalse(Rect.intersects(n,button));assertFalse(Rect.intersects(r,button));}
            assertEquals(n.left,r.left);assertEquals(n.right,r.right);assertTrue(r.top>n.bottom);assertTrue(r.height()>=a.ui.dp(44));
            for(Rect button:left){assertFalse("north must not cover a fixed button",Rect.intersects(n,button));assertFalse("reset must not cover a fixed button",Rect.intersects(r,button));}
            assertEquals(a.ui.dp(12),map.right-right[0].right);assertEquals(a.ui.dp(12),map.right-right[3].right);
            assertTrue("add separated from redo",right[3].top-right[2].bottom>=a.ui.dp(12));
            assertTrue("add stays clear of tool bar",bar.top-right[3].bottom>=a.ui.dp(12));
            assertTrue("location locks tracking",a.locFab.performLongClick());assertTrue(a.following());
            a.locFab.performClick();assertFalse(a.following());
            shot(root,w,h,lang+"-main-map");
            View plus=root.findViewWithTag("map-add"); assertTrue(plus.performClick());Shadows.shadowOf(Looper.getMainLooper()).idle();assertTrue(a.addPopup.isShowing());a.addPopup.dismiss();
            if(withList){
                Importer.Result scene=KmzGeometry.read("<kml><Placemark><name>Marker</name><Point><coordinates>4,4</coordinates></Point></Placemark></kml>");
                KmzViewLibrary libraryStore=new KmzViewLibrary(a.getNoBackupFilesDir());
                var saved=libraryStore.save("sample-preview.kmz",scene);
                File viewFile=new File(a.getNoBackupFilesDir(),"kmz-views-v1/"+saved.info.key+".view");
                byte[] savedBytes=Files.readAllBytes(viewFile.toPath());
                var showTab=MainActivity.class.getDeclaredMethod("showTab",int.class);showTab.setAccessible(true);
                showTab.invoke(a,2);settle(root,w,h);
                assertTrue(find(root,"تصدير النقاط").isShown());
                assertTrue(find(root,"تصدير رسم كاد").isShown());
                assertNull(find(root,"ملفات العرض فقط"));
                shot(root,w,h,"ar-tools-no-duplicate");
                showTab.invoke(a,0);settle(root,w,h);
                String project=a.store.csv();int lineCount=a.store.lines.size();double zoom=a.map.getZoomLevelDouble();var center=a.map.getMapCenter();
                assertTrue(root.findViewWithTag("map-view-files").performClick());
                View library=await("sample-preview.kmz");assertNotNull(find(library,"ملفات العرض فقط"));assertNotNull(find(library,"اختيار ملف للعرض"));
                shot(library,w,h,"ar-files-shortcut");ShadowDialog.getLatestDialog().dismiss();settle(root,w,h);
                assertEquals(project,a.store.csv());assertEquals(lineCount,a.store.lines.size());assertEquals(zoom,a.map.getZoomLevelDouble(),0);assertEquals(center.getLatitude(),a.map.getMapCenter().getLatitude(),0);
                assertArrayEquals(left,layout(root,LEFT));assertArrayEquals(right,layout(root,RIGHT));
                assertArrayEquals(savedBytes,Files.readAllBytes(viewFile.toPath()));
                assertEquals(1,libraryStore.list().size());
                assertEquals("Marker",libraryStore.read(saved.info.key).points.get(0).name);
            }
        }
    }
    private static void settle(View root,int w,int h){for(int i=0;i<5;i++){
        root.forceLayout();root.measure(View.MeasureSpec.makeMeasureSpec(w*3,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h*3,View.MeasureSpec.EXACTLY));
        root.layout(0,0,w*3,h*3);root.getViewTreeObserver().dispatchOnPreDraw();Shadows.shadowOf(Looper.getMainLooper()).idle();
    }}
    private static Rect[] layout(View root,String[] tags){Rect[] r=new Rect[tags.length];for(int i=0;i<tags.length;i++){
        View v=root.findViewWithTag(tags[i]);assertNotNull(tags[i],v);assertEquals(tags[i],View.VISIBLE,v.getVisibility());r[i]=box(v);
        if(i>0)assertTrue(tags[i]+" order and gap",r[i].top-r[i-1].bottom>=20);
    }return r;}
    private static Rect box(View v){int[] p=new int[2];v.getLocationInWindow(p);return new Rect(p[0],p[1],p[0]+v.getWidth(),p[1]+v.getHeight());}
    private static TextView find(View v,String text){if(v instanceof TextView&&((TextView)v).getText().toString().contains(text))return (TextView)v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){TextView p=find(((ViewGroup)v).getChildAt(i),text);if(p!=null)return p;}return null;}
    private static View await(String text)throws Exception{for(int i=0;i<150;i++){
        Shadows.shadowOf(Looper.getMainLooper()).idle();Dialog d=ShadowDialog.getLatestDialog();
        if(d!=null&&d.isShowing()&&find(d.getWindow().getDecorView(),text)!=null)return d.getWindow().getDecorView();Thread.sleep(15);
    }throw new AssertionError("Missing "+text);}
    private static void shot(View root,int w,int h,String name)throws Exception{String dir=System.getenv("BPLUS_LAYOUT_PROOF_DIR");if(dir==null)return;settle(root,w,h);
        Bitmap b=Bitmap.createBitmap(w*3,h*3,Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));}b.recycle();}
}
