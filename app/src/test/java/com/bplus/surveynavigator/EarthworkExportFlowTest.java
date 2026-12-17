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
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class EarthworkExportFlowTest {
    @Test public void arabicFixedElevationAndSavedPdf()throws Exception{flow(true);}
    @Test public void englishFixedElevationAndSavedPdf()throws Exception{flow(false);}
    private static void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
    private static TextView find(View v,String s){
        if(v instanceof TextView&&s.contentEquals(((TextView)v).getText()))return (TextView)v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){TextView o=find(g.getChildAt(i),s);if(o!=null)return o;}}
        return null;
    }
    private static View clickable(View root,String s){View v=find(root,s);assertNotNull(s,v);while(!v.isClickable()&&v.getParent() instanceof View)v=(View)v.getParent();return v;}
    private static void click(View v){assertTrue(v.performClick());idle();}
    private static void set(View root,String tag,String text){EditText e=root.findViewWithTag(tag);assertNotNull(tag,e);e.setText(text);idle();}
    private static void waitFor(View root,String title)throws Exception{for(int i=0;i<200;i++){idle();if(find(root,title)!=null)return;Thread.sleep(15);}fail(title);}
    private static File f(String prefix,String name){File dir=new File("/tmp/earthwork/reports-058-proof");dir.mkdirs();return new File(dir,prefix+"-"+name);}
    private static void shot(View root,String prefix,String title)throws Exception{
        int w=1080,h=2210;
        for(int i=0;i<3;i++){root.forceLayout();root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));root.layout(0,0,w,h);root.getViewTreeObserver().dispatchOnPreDraw();idle();}
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));
        try(FileOutputStream out=new FileOutputStream(f(prefix,title+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));}b.recycle();
    }
    private static void flow(boolean ar)throws Exception{
        String lang=ar?"ar":"en",tool=ar?"كميات الحفر والردم":"Cut and fill volumes",fixed=ar?"منسوب ثابت":"Fixed level",calc=ar?"احسب الكميات":"Calculate volumes";
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang",lang).putString("theme","light").putString("map","nomap").commit();
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();a.store.points.clear();a.store.setCrs("UTM:38");int n=0;
            for(int dx:new int[]{0,40})for(int dy:new int[]{0,30}){
                Store.SPoint p=new Store.SPoint();p.name=""+(++n);p.e=524180+dx;p.n=2373650+dy;p.z=8.4+dx*.1;p.hasZ=true;p.crs="UTM:38";a.store.points.add(p);
            }
            assertTrue(a.store.save());String saved=a.store.csv();
            Method tab=MainActivity.class.getDeclaredMethod("showTab",int.class);tab.setAccessible(true);tab.invoke(a,2);idle();
            click(clickable(a.getWindow().getDecorView(),tool));Dialog d=ShadowDialog.getLatestDialog();assertNotNull(d);View root=d.getWindow().getDecorView();
            View baseInput=root.findViewWithTag("earth-from-0"),cmpInput=root.findViewWithTag("earth-from-1");
            assertNotNull(baseInput);assertNotNull(cmpInput);
            View cmpCard=(View)cmpInput.getParent().getParent().getParent(); click(clickable(cmpCard,fixed));
            assertFalse(find(root,calc).isEnabled());set(root,"earth-level-1",ar?"١٠٫٠٠٠":"10.000");
            set(root,"earth-from-0","1");set(root,"earth-to-0","4");assertTrue(find(root,calc).isEnabled());shot(root,lang,"cut-fill-setup");
            click(clickable(root,calc));AlertDialog confirm=ShadowAlertDialog.getLatestAlertDialog();click(confirm.getButton(DialogInterface.BUTTON_POSITIVE));
            waitFor(root,ar?"نتيجة الحفر والردم":"Cut and fill result");
            assertNotNull(find(root,ar?"\u2068٨٦٤٫٠\u2069\u00a0م³":"\u2068864.0\u2069\u00a0m³"));
            assertNotNull(find(root,ar?"\u2068٣٨٤٫٠\u2069\u00a0م³":"\u2068384.0\u2069\u00a0m³"));
            assertNotNull(find(root,ar?"\u2068٤٨٠٫٠\u2069\u00a0م³":"\u2068480.0\u2069\u00a0m³"));
            String report=ar?"حفظ تقرير PDF":"Save PDF report";
            shot(root,lang,"cut-fill-result");long clicked=System.currentTimeMillis();click(clickable(root,report));
            ShadowActivity.IntentForResult save=null;for(int i=0;i<200;i++){idle();save=Shadows.shadowOf(a).getNextStartedActivityForResult();if(save!=null&&Intent.ACTION_CREATE_DOCUMENT.equals(save.intent.getAction()))break;save=null;Thread.sleep(15);}
            assertNotNull("PDF save picker",save);assertEquals(Intent.ACTION_CREATE_DOCUMENT,save.intent.getAction());
            assertEquals("application/pdf",save.intent.getType());SurveyReportNameTest.assertActualTitle(save.intent.getStringExtra(Intent.EXTRA_TITLE),SurveyReportName.Format.CUT_FILL_PDF,clicked,System.currentTimeMillis());
            assertTrue(find(root,report).isEnabled());Uri u=Uri.parse("content://report-fixture/cut-fill");
            ByteArrayOutputStream delivered=new ByteArrayOutputStream();Shadows.shadowOf(a.getContentResolver()).registerOutputStream(u,delivered);
            a.onActivityResult(save.requestCode,Activity.RESULT_OK,new Intent().setData(u));idle();byte[] bytes=delivered.toByteArray();
            assertTrue(bytes.length>10000);assertEquals("%PDF-1.4",new String(bytes,0,8,StandardCharsets.US_ASCII));
            assertTrue(new String(bytes,StandardCharsets.ISO_8859_1).contains("/Annots [6 0 R]"));
            Files.write(f(lang,"cut-fill.pdf").toPath(),bytes);assertEquals(saved,a.store.csv());assertFalse(a.store.dirty);
            d.onBackPressed();idle();assertEquals(ar?"١٠٫٠٠٠":"10.000",((EditText)root.findViewWithTag("earth-level-1")).getText().toString());
            View baseCard=(View)root.findViewWithTag("earth-from-0").getParent().getParent().getParent();click(clickable(baseCard,fixed));set(root,"earth-level-0","10");
            assertFalse(find(root,calc).isEnabled());assertNotNull(find(root,ar?"يلزم سطح نقاط لحساب الحجم":"A point surface is required"));shot(root,lang,"both-fixed-blocked");
            d.onBackPressed();idle();Method about=MainActivity.class.getDeclaredMethod("aboutDialog");about.setAccessible(true);about.invoke(a);idle();
            View aboutRoot=ShadowDialog.getLatestDialog().getWindow().getDecorView();assertNotNull(find(aboutRoot,"B+ Advanced Survey  "+BuildConfig.VERSION_NAME));shot(aboutRoot,lang,"about");
        }
    }
}
