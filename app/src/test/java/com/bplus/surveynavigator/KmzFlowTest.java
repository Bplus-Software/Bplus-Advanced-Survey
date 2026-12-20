package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.database.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.Method;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class KmzFlowTest {
    public static final class Source extends ContentProvider {
        File data;
        public boolean onCreate(){return true;}
        public String getType(Uri u){return "application/octet-stream";}
        public Cursor query(Uri u,String[] p,String s,String[] v,String o){
            MatrixCursor c=new MatrixCursor(new String[]{"_display_name"}); c.addRow(new Object[]{"site-42.KMZ"});return c;
        }
        public ParcelFileDescriptor openFile(Uri u,String m)throws FileNotFoundException{return ParcelFileDescriptor.open(data,ParcelFileDescriptor.MODE_READ_ONLY);}
        public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
        public Uri insert(Uri u,ContentValues c){throw new UnsupportedOperationException();}
        public int update(Uri u,ContentValues c,String s,String[] a){throw new UnsupportedOperationException();}
    }
    private static final Uri OPAQUE=Uri.parse("content://kmz-fixture/document/42");
    private static void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
    private static TextView find(View root,String s){
        if(root instanceof TextView&&((TextView)root).getText().toString().contains(s))return (TextView)root;
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){
            TextView v=find(((ViewGroup)root).getChildAt(i),s);if(v!=null)return v;
        }return null;
    }
    private static String contents(View root){
        if(root instanceof TextView)return ((TextView)root).getText().toString();
        StringBuilder out=new StringBuilder();
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++)out.append(contents(((ViewGroup)root).getChildAt(i))).append('|');
        return out.toString();
    }
    private static View await(String text) throws Exception {
        for(int i=0;i<180;i++){
            idle();Dialog dlg=ShadowDialog.getLatestDialog();
            if(dlg!=null&&dlg.isShowing()){
                View root=dlg.getWindow().getDecorView();if(find(root,text)!=null)return root;
            }Thread.sleep(20);
        }
        Dialog dlg=ShadowDialog.getLatestDialog();
        throw new AssertionError("Missing UI: "+text+"; latest="+(dlg==null ? "none" : contents(dlg.getWindow().getDecorView())));
    }
    private static void shot(View root,String name)throws Exception{
        String dir=System.getenv("BPLUS_KMZ_PROOF_DIR");if(dir==null)return;
        int w=1080,h=2232;
        for(int i=0;i<3;i++){
            root.forceLayout();root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
            root.layout(0,0,w,h);root.getViewTreeObserver().dispatchOnPreDraw();idle();
        }
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));}b.recycle();
    }
    private static boolean ourApp(Intent i){
        PackageManager pm=RuntimeEnvironment.getApplication().getPackageManager();
        return pm.queryIntentActivities(i,PackageManager.MATCH_DEFAULT_ONLY).stream().anyMatch(r->"com.bplus.advancedsurvey".equals(r.activityInfo.packageName));
    }
    @Test public void resolverRegistersSpecificViewAndShareButNotGenericArchives(){
        assertTrue(ourApp(new Intent(Intent.ACTION_VIEW).setDataAndType(OPAQUE,KmzImport.MIME)));
        assertTrue(ourApp(new Intent(Intent.ACTION_SEND).setType(KmzImport.MIME).putExtra(Intent.EXTRA_STREAM,OPAQUE)));
        assertTrue(ourApp(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://kmz-fixture/site.42.KMZ"),"application/zip")));
        assertFalse(ourApp(new Intent(Intent.ACTION_VIEW).setDataAndType(OPAQUE,"application/zip")));
        assertFalse(ourApp(new Intent(Intent.ACTION_SEND).setType("application/zip")));
    }
    @Test public void externalOpenShareAndPickerUseSameGeometryReview()throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang","ar").putString("theme","light").putString("map","nomap").commit();
        try(ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=ctl.get(); byte[] source=KmzImportTest.archive("doc.kml",KmzImportTest.KML,"asset.png","inactive");
            Source provider=new Source();provider.data=new File(a.getCacheDir(),"original.kmz");Files.write(provider.data.toPath(),source);
            ProviderInfo info=new ProviderInfo();info.authority=OPAQUE.getAuthority();provider.attachInfo(a,info);
            ShadowContentResolver.registerProviderInternal(info.authority,provider);
            Shadows.shadowOf(a.getContentResolver()).registerInputStreamSupplier(OPAQUE,()->new ByteArrayInputStream(source));
            int p=a.store.points.size(),l=a.store.lines.size();
            Intent open=new Intent(Intent.ACTION_VIEW).setDataAndType(OPAQUE,KmzImport.MIME).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.onNewIntent(open);
            View review=await("استيراد KMZ");assertNotNull(find(review,"site-42.KMZ"));assertNotNull(find(review,"WGS 84"));
            shot(review,"ar-external-open");assertEquals(p,a.store.points.size());assertEquals(l,a.store.lines.size());
            assertTrue(find(review,"إلغاء").performClick()); idle(); assertEquals(p,a.store.points.size());
            a.onNewIntent(new Intent(Intent.ACTION_SEND).setType(KmzImport.MIME).putExtra(Intent.EXTRA_STREAM,OPAQUE));
            review=await("استيراد KMZ");assertTrue(find(review,"إلغاء").performClick());idle();
            Method picker=MainActivity.class.getDeclaredMethod("pickFile");picker.setAccessible(true);picker.invoke(a);
            ShadowActivity.IntentForResult req=Shadows.shadowOf(a).getNextStartedActivityForResult();assertEquals(Intent.ACTION_OPEN_DOCUMENT,req.intent.getAction());
            a.onActivityResult(req.requestCode,Activity.RESULT_OK,new Intent().setData(OPAQUE));
            review=await("استيراد KMZ");assertTrue(find(review,"استيراد النقاط والخطوط").performClick());idle();
            assertEquals(p+1,a.store.points.size());assertEquals(l+1,a.store.lines.size());
            Store.SPoint point=a.store.points.get(p);assertEquals("BM-42",point.name);assertEquals(620,point.z,0);assertTrue(point.hasZ);
            assertEquals(Crs.geo().key,point.crs);assertTrue(a.store.lines.get(l).closed);assertArrayEquals(source,Files.readAllBytes(provider.data.toPath()));
            assertTrue(a.store.save());Store reloaded=new Store(a);assertEquals(p+1,reloaded.points.size());assertEquals(l+1,reloaded.lines.size());
        }
    }
}
