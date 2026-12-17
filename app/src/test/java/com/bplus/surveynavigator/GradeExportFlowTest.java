package com.bplus.surveynavigator;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GradeExportFlowTest {
    @Test public void arabicActualUiAndBothDocumentExports() throws Exception { flow(true); }
    @Test public void englishNarrowLargeTextAndMultipageReport() throws Exception { flow(false); }
    private static void idle() { Shadows.shadowOf(Looper.getMainLooper()).idle(); }
    private static TextView find(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView)v).getText())) return (TextView)v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup)v).getChildCount(); i++) {
            TextView found = find(((ViewGroup)v).getChildAt(i), text); if (found != null) return found;
        }
        return null;
    }
    private static void tap(View target) {
        assertNotNull(target);
        while (!target.isClickable() && target.getParent() instanceof View) target = (View)target.getParent();
        assertTrue(target.performClick()); idle();
    }
    private static File file(String name) { File dir = new File("/tmp/earthwork/reports-058-proof"); dir.mkdirs(); return new File(dir,name); }
    private static void shot(View root, String name, int width) throws Exception {
        int height = 2110;
        for (int i = 0; i < 3; i++) {
            root.forceLayout(); root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
            root.layout(0,0,width,height); root.getViewTreeObserver().dispatchOnPreDraw(); idle();
        }
        Bitmap b = Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888); root.draw(new Canvas(b));
        try (FileOutputStream out = new FileOutputStream(file(name + ".png"))) { assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out)); }
        b.recycle();
    }
    private static EditText field(View root, int i) { return root.findViewWithTag("grade-field-" + i); }
    private static ShadowActivity.IntentForResult picker(MainActivity a, String mime, String extension, long clicked) throws Exception {
        for (int i = 0; i < 430; i++) {
            idle(); ShadowActivity.IntentForResult pending = Shadows.shadowOf(a).getNextStartedActivityForResult();
            if (pending != null && Intent.ACTION_CREATE_DOCUMENT.equals(pending.intent.getAction())) {
                assertEquals(mime,pending.intent.getType()); SurveyReportNameTest.assertActualTitle(pending.intent.getStringExtra(Intent.EXTRA_TITLE),
                        "pdf".equals(extension) ? SurveyReportName.Format.STATIONS_PDF : SurveyReportName.Format.STATIONS_CSV, clicked, System.currentTimeMillis());
                assertTrue(pending.intent.hasCategory(Intent.CATEGORY_OPENABLE)); return pending;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("Save picker did not open: " + mime);
    }
    private static byte[] complete(MainActivity a, ShadowActivity.IntentForResult request, String path) {
        Uri u = Uri.parse("content://grade-fixture/" + path);
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        Shadows.shadowOf(a.getContentResolver()).registerOutputStream(u,stream);
        a.onActivityResult(request.requestCode, Activity.RESULT_OK, new Intent().setData(u)); idle(); return stream.toByteArray();
    }
    private static void flow(boolean ar) throws Exception {
        String lang = ar ? "ar" : "en", calc = ar ? "احسب المحطات" : "Calculate stations";
        String tool = ar ? "حساب الميول" : "Grade calculator";
        int width = ar ? 1080 : 960;
        RuntimeEnvironment.setFontScale(ar ? 1f : 1.3f);
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang",lang)
                .putString("theme","light").putString("map","nomap").commit();
        try (ActivityController<MainActivity> ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a = ctl.get(); a.store.points.clear(); a.store.setCrs("UTM:38");
            Store.SPoint p = new Store.SPoint(); p.name="KEEP"; p.e=524180; p.n=2373650; p.z=8.4; p.hasZ=true; p.crs="UTM:38"; a.store.points.add(p);
            assertTrue(a.store.save()); String initial=a.store.csv();
            File json = new File(new File(a.getFilesDir(),"projects"),a.store.currentId()+".json");
            byte[] original=Files.readAllBytes(json.toPath());
            Method tab=MainActivity.class.getDeclaredMethod("showTab",int.class); tab.setAccessible(true); tab.invoke(a,2); idle();
            tap(find(a.getWindow().getDecorView(),tool)); Dialog dialog=ShadowDialog.getLatestDialog();
            View root=dialog.getWindow().getDecorView();
            for (int i=0;i<4;i++) assertEquals("",field(root,i).getText().toString());
            tap(find(root,calc)); assertNotNull(field(root,0).getError());
            String[] vals=ar ? new String[]{"١٠٠٫٠٠٠","٩٨٫٧٤٠","١٠٥","٢٥"} : new String[]{"100.000","98.740","105","25"};
            for (int i=0;i<4;i++) field(root,i).setText(vals[i]);
            field(root,2).setText("0"); tap(find(root,calc)); assertNotNull(field(root,2).getError());
            field(root,2).setText(vals[2]); field(root,2).setError(null);
            shot(root,lang+"-setup",width); tap(find(root,calc)); shot(root,lang+"-result",width);
            assertNotNull(find(root,GradePdf.identifier(ar?"−١٫٢٠٪":"−1.20%")));
            ListView rows = root.findViewWithTag("grade-station-list"); assertNotNull(rows); assertEquals(8,rows.getCount());
            assertNotNull(find(root,GradePdf.identifier(ar?"٠+١٠٥":"0+105")));
            long clickTime=System.currentTimeMillis(); tap(root.findViewWithTag("grade-csv")); ShadowActivity.IntentForResult csv=picker(a,"text/csv","csv",clickTime);
            a.onActivityResult(csv.requestCode,Activity.RESULT_CANCELED,null); idle();
            clickTime=System.currentTimeMillis(); tap(root.findViewWithTag("grade-csv")); csv=picker(a,"text/csv","csv",clickTime);
            byte[] csvBytes=complete(a,csv,lang+"-csv");
            assertEquals("\ufeff"+(ar?"المحطة,المنسوب (م)":"Station,Elevation (m)")+"\r\n0+000,100.000\r\n0+025,99.700\r\n0+050,99.400\r\n0+075,99.100\r\n0+100,98.800\r\n0+105,98.740\r\n",new String(csvBytes,StandardCharsets.UTF_8));
            Files.write(file(lang+"-app.csv").toPath(),csvBytes);
            clickTime=System.currentTimeMillis(); tap(root.findViewWithTag("grade-pdf")); assertFalse(root.findViewWithTag("grade-pdf").isEnabled());
            byte[] pdf=complete(a,picker(a,"application/pdf","pdf",clickTime),lang+"-pdf");
            assertTrue(pdf.length>10000); String structure=new String(pdf,StandardCharsets.ISO_8859_1);
            assertTrue(structure.startsWith("%PDF-1.4")); assertTrue(structure.contains("/Count 1 >>"));
            assertTrue(structure.contains("/Annots [6 0 R]")); assertTrue(structure.contains("/URI (https://"+SurveyReportFooter.SITE+")"));
            Files.write(file(lang+"-app.pdf").toPath(),pdf);
            tap(find(root,ar?"العودة إلى المدخلات":"Back to inputs")); for(int i=0;i<4;i++) assertEquals(vals[i],field(root,i).getText().toString());
            if(!ar) {
                field(root,3).setText("2"); tap(find(root,calc)); clickTime=System.currentTimeMillis(); tap(root.findViewWithTag("grade-pdf"));
                byte[] longPdf=complete(a,picker(a,"application/pdf","pdf",clickTime),"multipage");
                String longStructure=new String(longPdf,StandardCharsets.ISO_8859_1);
                assertTrue(longStructure.contains("/Count 3 >>")); assertEquals(1,longStructure.split("/Annots",-1).length-1);
                assertTrue(longStructure.contains("/Contents 11 0 R /Annots [12 0 R]"));
                Files.write(file("en-53-intervals-app.pdf").toPath(),longPdf);
                tap(find(root,"Back to inputs")); assertEquals("2",field(root,3).getText().toString());
            }
            assertEquals(initial,a.store.csv()); assertArrayEquals(original,Files.readAllBytes(json.toPath())); assertFalse(a.store.dirty);
        }
    }
}
