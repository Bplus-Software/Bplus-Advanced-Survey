package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.Dialog;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class) @Config(sdk=33)
public class DxfReplaceGuardTest {
    private static final Uri ORIGINAL=Uri.parse("content://cad-test/first.dxf"), OTHER=Uri.parse("content://cad-test/other.dxf");
    private static final String APPROVED_DRAFT="synthetic DXF bytes from first project";
    private static final int WRITE=Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    @Test public void replaceRequiresSameProjectOriginalPermissionAndPayloadAtConfirmation() throws Exception {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().putString("map","nomap").putString("lang","en").commit();
        try(var ctl=Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity a=ctl.get();var r=a.getContentResolver();var provider=shadowOf(r);
            ByteArrayOutputStream first=new ByteArrayOutputStream(),other=new ByteArrayOutputStream();
            provider.registerOutputStream(ORIGINAL,first);provider.registerOutputStream(OTHER,other);
            r.takePersistableUriPermission(ORIGINAL,WRITE);r.takePersistableUriPermission(OTHER,WRITE);
            a.store.srcUri=ORIGINAL.toString();a.store.srcName="first.dxf";String project=a.store.currentId();
            Field pending=MainActivity.class.getDeclaredField("pendingExport");pending.setAccessible(true);pending.set(a,APPROVED_DRAFT);
            assertTrue(a.canReplace());
            a.confirmReplace();Dialog prompt=ShadowDialog.getLatestDialog();
            a.store.create("Another project","UTM:38");assertNotEquals(project,a.store.currentId());
            a.store.srcUri=OTHER.toString();a.store.srcName="other.dxf";confirm(prompt);
            assertEquals(0,first.size());assertEquals(0,other.size());
            a.store.switchTo(project);a.store.srcUri=ORIGINAL.toString();a.store.srcName="first.dxf";
            a.confirmReplace();prompt=ShadowDialog.getLatestDialog();a.store.srcUri=OTHER.toString();confirm(prompt);
            assertEquals(0,other.size());a.store.srcUri=ORIGINAL.toString();
            a.confirmReplace();prompt=ShadowDialog.getLatestDialog();r.releasePersistableUriPermission(ORIGINAL,WRITE);confirm(prompt);
            assertEquals(0,first.size());r.takePersistableUriPermission(ORIGINAL,WRITE);
            a.confirmReplace();prompt=ShadowDialog.getLatestDialog();pending.set(a,"different export after preview");confirm(prompt);
            assertEquals(0,first.size());pending.set(a,APPROVED_DRAFT);
            a.confirmReplace();confirm(ShadowDialog.getLatestDialog());
            assertArrayEquals(APPROVED_DRAFT.getBytes(StandardCharsets.UTF_8),first.toByteArray());assertEquals(0,other.size());
        }
    }
    private static void confirm(Dialog prompt) {
        Button replace=find(prompt.getWindow().getDecorView());assertNotNull(replace);assertTrue(replace.performClick());
    }
    private static Button find(View view) {
        if(view instanceof Button && "Replace".equals(((Button)view).getText().toString()))return (Button)view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++) {
            Button b=find(((ViewGroup)view).getChildAt(i));if(b!=null)return b;
        }
        return null;
    }
}
