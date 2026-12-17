package com.bplus.surveynavigator;

import android.app.*;
import android.content.*;
import android.database.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class EarthworkFlowTest {
    public static final class Fixture extends ContentProvider {
        File pointFile;
        public boolean onCreate(){return true;}
        public Cursor query(Uri u,String[] p,String s,String[] x,String o){MatrixCursor c=new MatrixCursor(new String[]{"_display_name"});c.addRow(new Object[]{"base_points.csv"});return c;}
        public String getType(Uri u){return "text/csv";}
        public ParcelFileDescriptor openFile(Uri u,String m)throws FileNotFoundException{return ParcelFileDescriptor.open(pointFile,ParcelFileDescriptor.MODE_READ_ONLY);}
        public Uri insert(Uri u,ContentValues c){throw new UnsupportedOperationException();}public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}public int update(Uri u,ContentValues c,String s,String[] a){throw new UnsupportedOperationException();}
    }
    private static final String CSV="point,E,N,Z\n1,524180,2373650,8.4\n2,524220,2373650,12.4\n3,524220,2373680,12.4\n4,524180,2373680,8.4\n";
    String key;int width=1080,height=2210;
    private View find(View v,String text){if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View f=find(g.getChildAt(i),text);if(f!=null)return f;}}return null;}
    private void tap(View root,String text){View v=find(root,text);assertNotNull(text,v);while(!v.isClickable()&&v.getParent() instanceof View)v=(View)v.getParent();assertTrue(text,v.performClick());idle();}
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
    private void waitFor(View v,String text)throws Exception{for(int tries=0;tries<160;tries++){idle();if(find(v,text)!=null)return;Thread.sleep(20);}AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();fail("Missing after worker: "+text+"; alert="+(d==null?"none":Shadows.shadowOf(d).getMessage()));}
    private void shot(View root,String name)throws Exception{
        for(int i=0;i<3;i++){root.forceLayout();root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));root.layout(0,0,width,height);root.getViewTreeObserver().dispatchOnPreDraw();idle();}
        Bitmap image=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);root.draw(new Canvas(image));File dir=new File("/tmp/earthwork/android-screens");dir.mkdirs();
        try(FileOutputStream out=new FileOutputStream(new File(dir,key+"-"+name+".png"))){assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,out));}image.recycle();
    }
    private void yes(){AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(d);assertTrue(d.getButton(DialogInterface.BUTTON_POSITIVE).performClick());idle();}
    @Test public void arabicActualViewsAndAllModes()throws Exception{flow(true,1f);}
    @Test public void englishNarrowLargeType()throws Exception{flow(false,1.3f);}
    private void flow(boolean ar,float font)throws Exception{
        RuntimeEnvironment.setFontScale(font);key=ar?"ar":"en-large";if(!ar)width=960;
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang",ar?"ar":"en").putString("theme","light").putString("map","nomap").commit();
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get();a.store.points.clear();a.store.setCrs("UTM:38");
            int id=0;for(double x:new double[]{524180,524220})for(double y:new double[]{2373650,2373680}){
                Store.SPoint p=new Store.SPoint();p.name=String.valueOf(++id);p.e=x;p.n=y;p.z=10;p.hasZ=true;p.crs="UTM:38";p.code="DES";a.store.points.add(p);}
            assertTrue(a.store.save());String before=a.store.csv();
            File saved=new File(new File(a.getFilesDir(),"projects"),a.store.currentId()+".json");byte[] original=Files.readAllBytes(saved.toPath());
            Method tab=MainActivity.class.getDeclaredMethod("showTab",int.class);tab.setAccessible(true);tab.invoke(a,2);idle();
            View tools=a.getWindow().getDecorView();shot(a.findViewById(android.R.id.content),"01-tools");tap(tools,ar?"كميات الحفر والردم":"Cut and fill volumes");
            Dialog dlg=ShadowDialog.getLatestDialog();View root=dlg.getWindow().getDecorView();assertNotNull(root);
            ((EditText)root.findViewWithTag("earth-from-0")).setText("1");((EditText)root.findViewWithTag("earth-to-0")).setText("4");
            View range2=root.findViewWithTag("earth-from-1");ViewGroup card2=(ViewGroup)range2.getParent().getParent().getParent();tap(card2,ar?"كود":"Code");
            tap(root,ar?"اختر كودًا من المشروع":"Choose project code");AlertDialog chooser=ShadowAlertDialog.getLatestAlertDialog();assertTrue(chooser.getListView().performItemClick(null,0,0));idle();
            shot(root,"02-surfaces");assertTrue(find(root,ar?"احسب الكميات":"Calculate volumes").isEnabled());
            tap(root,ar?"ملف نقاط":"Point file");tap(root,ar?"اختر ملف نقاط":"Choose point file");
            Intent request=Shadows.shadowOf(a).getNextStartedActivityForResult().intent;assertEquals(Intent.ACTION_OPEN_DOCUMENT,request.getAction());
            Fixture provider=new Fixture();provider.pointFile=new File(a.getCacheDir(),"fixture-earthwork.csv");Files.write(provider.pointFile.toPath(),CSV.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            android.content.pm.ProviderInfo info=new android.content.pm.ProviderInfo();info.authority="earthwork-fixture";info.exported=true;provider.attachInfo(a,info);
            ShadowContentResolver.registerProviderInternal("earthwork-fixture",provider);
            Uri uri=Uri.parse("content://earthwork-fixture/fixture");
            Shadows.shadowOf(a.getContentResolver()).registerInputStreamSupplier(uri,()->new ByteArrayInputStream(CSV.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
            a.onActivityResult(EarthworkUi.REQUEST_FILE,Activity.RESULT_OK,new Intent().setData(uri));
            waitFor(root,ar?"مراجعة ملف النقاط":"Review point file");
            tap(root,ar?"نظام الإحداثيات":"Coordinate system");yes();tap(root,ar?"مرجع المنسوب":"Elevation reference");yes();
            shot(root,"03-file");tap(root,ar?"استخدم الملف للسطح":"Use this file for the surface");
            assertNotNull(find(root,"base_points.csv"));assertNotNull(find(root,"DES"));
            tap(root,ar?"احسب الكميات":"Calculate volumes");yes();waitFor(root,ar?"نتيجة الحفر والردم":"Cut and fill result");
            assertNotNull(root.findViewWithTag("earth-mesh"));
            assertNotNull(find(root,ar?"\u2068٨٦٤٫٠\u2069\u00a0م³":"\u2068864.0\u2069\u00a0m³"));
            assertNotNull(find(root,ar?"\u2068٣٨٤٫٠\u2069\u00a0م³":"\u2068384.0\u2069\u00a0m³"));shot(root,"04-result");
            tap(root,ar?"العودة إلى السطحين":"Back to surfaces");assertNotNull(find(root,"base_points.csv"));assertNotNull(find(root,"DES"));dlg.onBackPressed();
            assertEquals(before,a.store.csv());assertArrayEquals(original,Files.readAllBytes(saved.toPath()));assertFalse(a.store.dirty);
            Store savedAgain=new Store(a);assertEquals(before,savedAgain.csv());
        }
    }
}
