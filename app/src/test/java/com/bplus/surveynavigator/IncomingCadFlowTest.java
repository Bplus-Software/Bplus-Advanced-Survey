package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.*;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33, qualifiers="w360dp-h760dp-xxhdpi", shadows=IncomingCadFlowTest.HostBridge.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class IncomingCadFlowTest {
    private static final String GENERIC="application/octet-stream";
    private static final Uri OPAQUE=Uri.parse("content://cad-fixture/document/42");
    private static final Uri NAMED=Uri.parse("content://cad-fixture/share/site.plan.revision.3.DxF");
    @Implements(DwgReader.class)
    public static class HostBridge {
        @Implementation public static DwgReader.Out read(File f) throws IOException {
            // Runtime Android routing test only, with a stand-in for the arm64 library on x86.
            assertArrayEquals(IncomingCadTest.sampleDwg(),Files.readAllBytes(f.toPath()));
            DwgReader.Out out=new DwgReader.Out();out.r=DwgImportFlowTest.fixture();return out;
        }
    }
    private static Intent view(Uri u,String type) { return new Intent(Intent.ACTION_VIEW).setDataAndType(u,type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); }
    private static long matches(Intent i) {
        return RuntimeEnvironment.getApplication().getPackageManager().queryIntentActivities(i,PackageManager.MATCH_DEFAULT_ONLY).stream()
                .filter(r->"com.bplus.advancedsurvey".equals(r.activityInfo.packageName)).count();
    }
    @Test public void resolverMatchesBothCadFormatsButNotAllFilesOrShareTargets() {
        for(String t:new String[]{"image/vnd.dxf","image/vnd.dwg",GENERIC}) assertEquals(t,1,matches(view(OPAQUE,t)));
        // Robolectric 4.11 models pathPattern but not API 31 pathSuffix in manifest registration.
        assertEquals(1,matches(view(Uri.parse("content://cad-fixture/site.DXF"),"application/zip")));
        assertEquals(1,matches(view(Uri.parse("content://cad-fixture/site.DWG"),"application/zip")));
        assertEquals(1,matches(view(NAMED,GENERIC)));
        assertEquals(0,matches(view(OPAQUE,"application/pdf")));
        assertEquals(0,matches(view(OPAQUE,"image/jpeg")));
        assertEquals(0,matches(view(OPAQUE,"audio/mpeg")));
        assertEquals(0,matches(view(OPAQUE,"application/zip")));
        assertEquals(0,matches(view(Uri.parse("https://example.test/drawing.dxf"),GENERIC)));
        assertEquals(0,matches(new Intent(Intent.ACTION_SEND).setType(GENERIC).putExtra(Intent.EXTRA_STREAM,OPAQUE)));
        assertEquals(1,matches(new Intent(Intent.ACTION_SEND).setType("image/vnd.dxf").putExtra(Intent.EXTRA_STREAM,OPAQUE)));
    }
    @Test public void coldDxfAndWarmDwgOpenExistingOptionsWithoutAddingOrChangingProjects() throws Exception {
        var ctx=RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("sn",0).edit().clear().putString("lang","en").putString("map","nomap").putString("theme","light").commit();
        provide(ctx,OPAQUE,"Drawing from chat",GENERIC,IncomingCadTest.bytes("\uFEFF"+IncomingCadTest.ASCII));
        try(var ctl=Robolectric.buildActivity(MainActivity.class,view(OPAQUE,GENERIC)).setup()) {
            MainActivity a=ctl.get(); Dialog dx=await("Open the whole drawing"); assertNotNull(find(dx.getWindow().getDecorView(),"Drawing from chat")); shot(dx,"opened-from-provider-dxf"); dx.dismiss();
            String active=a.store.currentId(); int projects=a.store.projects().size(); assertEquals(0,a.store.lines.size());
            provide(ctx,OPAQUE,"Drawing from chat",GENERIC,IncomingCadTest.sampleDwg());
            ctl.newIntent(view(OPAQUE,GENERIC)); Dialog dw=await("Open DWG"); assertNotNull(find(dw.getWindow().getDecorView(),"Save to a new project")); shot(dw,"opened-from-provider-dwg"); dw.dismiss();
            provide(ctx,NAMED,"site.plan.revision.3.DxF","image/vnd.dxf",IncomingCadTest.bytes(IncomingCadTest.ASCII));
            ctl.newIntent(view(NAMED,"image/vnd.dxf")); await("Open the whole drawing").dismiss();
            provide(ctx,OPAQUE,"named.DWG","image/vnd.dwg",IncomingCadTest.sampleDwg());
            ctl.newIntent(view(OPAQUE,"image/vnd.dwg")); await("Open DWG").dismiss();
            assertEquals(0,a.store.lines.size()); assertEquals(0,a.store.points.size());
            assertEquals(active,a.store.currentId()); assertEquals(projects,a.store.projects().size());
        }
    }
    @Test public void nonCadAndMislabeledFileAreRejectedWithoutProjectWrite() throws Exception {
        var ctx=RuntimeEnvironment.getApplication();ctx.getSharedPreferences("sn",0).edit().putString("lang","en").putString("map","nomap").commit();
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=ctl.get();String id=a.store.currentId(); int count=a.store.projects().size();
            for(String name:new String[]{"unrelated.zip","misleading.dxf"}) {
                provide(ctx,OPAQUE,name,GENERIC,IncomingCadTest.bytes("This is not a CAD file."));
                ctl.newIntent(view(OPAQUE,GENERIC)); await("not a supported DXF or DWG").dismiss();
            }
            provide(ctx,OPAQUE,"binary.dxf",GENERIC,IncomingCadTest.bytes("AutoCAD Binary DXF\r\n\u001a\u0000"));
            ctl.newIntent(view(OPAQUE,GENERIC)); await("Binary DXF is not supported");
            assertEquals(id,a.store.currentId()); assertEquals(count,a.store.projects().size()); assertEquals(0,a.store.lines.size());
        }
    }
    @Test public void aStaleDxfSheetCannotImportIntoAnotherProject() throws Exception {
        var ctx=RuntimeEnvironment.getApplication();ctx.getSharedPreferences("sn",0).edit().putString("lang","en").putString("map","nomap").commit();
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=ctl.get();String original=a.store.currentId();
            provide(ctx,OPAQUE,"drawing.dxf",GENERIC,IncomingCadTest.bytes(IncomingCadTest.ASCII));
            ctl.newIntent(view(OPAQUE,GENERIC));Dialog choice=await("Open the whole drawing");
            String other = a.store.create("A different project", "UTM:38"); assertNotEquals(original,other);
            View row = find(choice.getWindow().getDecorView(),"Open the whole drawing"); assertNotNull(row);
            while(!row.isClickable() && row.getParent() instanceof View) row=(View)row.getParent();
            assertTrue(row.performClick());Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertFalse(choice.isShowing());assertEquals(other,a.store.currentId());assertEquals(0,a.store.lines.size());
        }
    }
    private static void provide(android.content.Context c,Uri u,String name,String mime,byte[] bytes) throws Exception {
        android.content.ContentProvider p=new android.content.ContentProvider(){
            @Override public boolean onCreate(){return true;}
            @Override public String getType(Uri uri){return mime;}
            @Override public android.database.Cursor query(Uri u,String[] pr,String sel,String[] args,String sort){
                var rows=new android.database.MatrixCursor(new String[]{android.provider.OpenableColumns.DISPLAY_NAME}); rows.addRow(new Object[]{name});return rows;
            }
            @Override public Uri insert(Uri u,android.content.ContentValues c){throw new UnsupportedOperationException();}
            @Override public int update(Uri u,android.content.ContentValues c,String s,String[] a){throw new UnsupportedOperationException();}
            @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
        };
        android.content.pm.ProviderInfo info=new android.content.pm.ProviderInfo();info.authority=u.getAuthority();p.attachInfo(c,info);
        ShadowContentResolver.registerProviderInternal(info.authority,p);
        Shadows.shadowOf(c.getContentResolver()).registerInputStreamSupplier(u,()->new ByteArrayInputStream(bytes));
    }
    private static Dialog await(String v) throws Exception {
        for(int j=0;j<140;j++) { Shadows.shadowOf(Looper.getMainLooper()).idle(); Dialog d=ShadowDialog.getLatestDialog();
            if(d!=null&&d.isShowing()&&find(d.getWindow().getDecorView(),v)!=null)return d; Thread.sleep(25); }
        throw new AssertionError("Expected UI: "+v);
    }
    private static View find(View v,String text) {
        if(v instanceof TextView && ((TextView)v).getText().toString().contains(text)) return v;
        if(v instanceof ViewGroup)for(int j=0;j<((ViewGroup)v).getChildCount();j++){View found=find(((ViewGroup)v).getChildAt(j),text);if(found!=null)return found;}
        return null;
    }
    private static void shot(Dialog d,String name) throws Exception {
        String out=System.getProperty("shots",""); if(out.isEmpty())return;
        View root=d.getWindow().getDecorView();root.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2040,View.MeasureSpec.AT_MOST));
        root.layout(0,0,1080,root.getMeasuredHeight());Bitmap b=Bitmap.createBitmap(1080,root.getMeasuredHeight(),Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));
        File dir=new File(out);dir.mkdirs();try(FileOutputStream o=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,o);}b.recycle();
    }
}
