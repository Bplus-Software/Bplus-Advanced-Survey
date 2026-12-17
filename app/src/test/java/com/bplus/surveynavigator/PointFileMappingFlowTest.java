package com.bplus.surveynavigator;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PointFileMappingFlowTest {
    private static final String DATA="\n102,535640.123,2370620.456,98.233,007\n104,535650.321,2370630.654,97.720,\"BM,2\"\n110,535655.213,2370640.765,97.603,ردم\n";
    @Test public void arabicHeadingsPreviewImportAndReopen() throws Exception { flow(true); }
    @Test public void englishHeadingsPreviewImportAndReopen() throws Exception { flow(false); }
    private static void idle(){ Shadows.shadowOf(Looper.getMainLooper()).idle(); }
    private static TextView find(View v, String text){
        if(v instanceof TextView && text.contentEquals(((TextView)v).getText())) return (TextView)v;
        if(v instanceof ViewGroup){ ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++){ TextView found=find(g.getChildAt(i),text); if(found!=null)return found; } }
        return null;
    }
    private static View findPrefix(View v,String prefix){
        if(v instanceof TextView && ((TextView)v).getText().toString().startsWith(prefix))return v;
        if(v instanceof ViewGroup){ ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++){ View found=findPrefix(g.getChildAt(i),prefix);if(found!=null)return found; } }
        return null;
    }
    private static void shot(View root,String name)throws Exception {
        int w=1080,h=2210;
        for(int i=0;i<3;i++){
            root.forceLayout(); root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
            root.layout(0,0,w,h);root.getViewTreeObserver().dispatchOnPreDraw();idle();
        }
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));
        File dir=new File("/tmp/earthwork/import-proof");dir.mkdirs();
        try(FileOutputStream f=new FileOutputStream(new File(dir,name+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,f));}
        b.recycle();
    }
    private static void flow(boolean ar)throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang",ar?"ar":"en").putString("theme",ar?"light":"dark").putString("map","nomap").commit();
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get(); a.store.points.clear();a.store.setCrs("UTM:38");
            Method picker=MainActivity.class.getDeclaredMethod("pickFile");picker.setAccessible(true);picker.invoke(a);
            ShadowActivity.IntentForResult req=Shadows.shadowOf(a).getNextStartedActivityForResult();assertEquals(Intent.ACTION_OPEN_DOCUMENT,req.intent.getAction());
            byte[] csv=((ar?"رقم,شرقي,شمالي,منسوب,كود":"Point Number,E,N,Height,Code")+(ar?DATA:DATA.replace("ردم","FILL"))).getBytes(StandardCharsets.UTF_8);
            EarthworkFlowTest.Fixture provider=new EarthworkFlowTest.Fixture();
            android.content.pm.ProviderInfo info=new android.content.pm.ProviderInfo();info.authority="point-import-fixture";info.exported=true;provider.attachInfo(a,info);
            ShadowContentResolver.registerProviderInternal(info.authority,provider);
            Uri uri=Uri.parse("content://point-import-fixture/points.csv");
            Shadows.shadowOf(a.getContentResolver()).registerInputStreamSupplier(uri,()->new ByteArrayInputStream(csv));
            a.onActivityResult(req.requestCode,Activity.RESULT_OK,new Intent().setData(uri));
            Dialog dlg=null; for(int i=0;i<180;i++){idle();dlg=ShadowDialog.getLatestDialog(); if(dlg!=null)break;Thread.sleep(18);}
            assertNotNull(dlg);View root=dlg.getWindow().getDecorView();
            assertNotNull(find(root,ar?"الاسم ▾":"Name ▾"));assertNotNull(find(root,ar?"كود ▾":"Code ▾"));
            assertNotNull(find(root,ar?"نقاط لها كود: 3":"Points with code: 3"));
            assertNotNull(find(root,"102"));assertNotNull(find(root,"007"));assertNotNull(find(root,"BM,2"));
            shot(root,ar?"ar-01-preview":"en-01-preview");
            TextView accept=find(root,ar?"استيراد 3 نقطة":"Import 3 points");assertNotNull(accept);assertTrue(accept.performClick());idle();
            verify(a.store,ar);
            assertTrue(a.store.save()); verify(new Store(a),ar);
            Method tab=MainActivity.class.getDeclaredMethod("showTab",int.class);tab.setAccessible(true);tab.invoke(a,1);idle();
            View points=a.findViewById(android.R.id.content);
            assertNotNull(findPrefix(points,"007"));assertNotNull(findPrefix(points,"BM,2"));
            shot(points,ar?"ar-02-imported":"en-02-imported");
        }
    }
    private static void verify(Store s, boolean ar){
        assertEquals(3,s.points.size());
        assertEquals("102",s.points.get(0).name);assertEquals("007",s.points.get(0).code);
        assertEquals(535640.123,s.points.get(0).e,0);assertEquals(2370620.456,s.points.get(0).n,0);assertEquals(98.233,s.points.get(0).z,0);
        assertEquals("104",s.points.get(1).name);assertEquals("BM,2",s.points.get(1).code);
        assertEquals("110",s.points.get(2).name);assertEquals(ar?"ردم":"FILL",s.points.get(2).code);
    }
}
