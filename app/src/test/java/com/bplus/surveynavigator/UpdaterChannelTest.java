package com.bplus.surveynavigator;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.Switch;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.robolectric.Shadows.shadowOf;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w320dp-h680dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UpdaterChannelTest {
    private static final String ROOT="https://github.com/Bplus-Software/Bplus-Advanced-Survey/releases/";
    private JSONObject release(String version,boolean test,boolean draft)throws Exception{
        String tag="advanced-v"+version+(test?"-manual-test":"");
        String url=ROOT+"download/"+tag+"/";
        return new JSONObject().put("tag_name",tag).put("draft",draft).put("prerelease",true).put("assets",new JSONArray()
            .put(new JSONObject().put("name",UpdateRules.apkName(version,test)).put("browser_download_url",url+UpdateRules.apkName(version,test)))
            .put(new JSONObject().put("name",UpdateRules.sumsName(version,test)).put("browser_download_url",url+UpdateRules.sumsName(version,test))));
    }
    @Test public void stableDefaultAndOptInDoNotDowngrade()throws Exception{
        String feed=new JSONArray().put(release("1.0.50",true,false)).put(release("1.0.49",false,false)).toString();
        assertEquals("1.0.49",UpdateRules.pick(feed,"1.0.48").version);
        assertNull(UpdateRules.pick(feed,"1.0.49"));
        UpdateRules.Offer o=UpdateRules.pick(feed,"1.0.49",true);assertTrue(o.test);assertEquals("1.0.50",o.version);
        assertNull(UpdateRules.pick(feed,"1.0.50",true));assertNull(UpdateRules.pick(feed,"1.0.51",true));
    }
    @Test public void normalWinsTieAndDraftsAreNeverOffered()throws Exception{
        String feed=new JSONArray().put(release("1.0.51",true,true)).put(release("1.0.50",true,false)).put(release("1.0.50",false,false)).toString();
        assertFalse(UpdateRules.pick(feed,"1.0.49",true).test);
    }
    @Test public void refusesWrongAssetsOrUnsupportedTestSuffix()throws Exception{
        JSONObject wrong=release("1.0.50",true,false);wrong.optJSONArray("assets").optJSONObject(0).put("browser_download_url","https://example.invalid/app.apk");
        JSONObject other=release("1.0.51",true,false).put("tag_name","advanced-v1.0.51-other-test");
        JSONObject noBadge=release("1.0.52",true,false).put("prerelease",false);
        assertNull(UpdateRules.pick(new JSONArray().put(wrong).put(other).put(noBadge).toString(),"1.0.49",true));
    }
    @Test public void atomUsesCorrectTestNamesWithoutEnrollingAnyone()throws Exception{
        String parsed=Updater.fromAtom("<feed><entry><link href=\""+ROOT+"tag/advanced-v1.0.50-manual-test\"/></entry></feed>");
        assertNull(UpdateRules.pick(parsed,"1.0.49"));
        UpdateRules.Offer o=UpdateRules.pick(parsed,"1.0.49",true);
        assertTrue(o.apkUrl.endsWith("bplus-advanced-survey-1.0.50-manual-test.apk"));assertTrue(o.sumsUrl.endsWith("SHA256SUMS-manual-test-1.0.50.txt"));
    }
    @Test public void arabicDefaultAndOptInPersist()throws Exception{render(true);}
    @Test public void englishDefaultAndOptInPersist()throws Exception{render(false);}
    private void render(boolean ar)throws Exception{
        Application app=RuntimeEnvironment.getApplication();shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION);
        app.getSharedPreferences("sn",0).edit().clear().putString("lang",ar?"ar":"en").putString("theme","dark").putString("map","nomap").commit();
        try(var c=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=c.get();Method m=MainActivity.class.getDeclaredMethod("buildSettings");m.setAccessible(true);
            View card=((View)m.invoke(a)).findViewWithTag("updateSettingsCard");Switch sw=card.findViewWithTag("includeTestUpdates");assertFalse(sw.isChecked());
            shot(a,card,(ar?"ar":"en")+"-off");sw.performClick();assertTrue(a.store.prefs.getBoolean("includeTestUpdates",false));
            View next=((View)m.invoke(a)).findViewWithTag("updateSettingsCard");assertTrue(((Switch)next.findViewWithTag("includeTestUpdates")).isChecked());
            shot(a,next,(ar?"ar":"en")+"-on");((Switch)next.findViewWithTag("includeTestUpdates")).performClick();assertFalse(a.store.prefs.getBoolean("includeTestUpdates",true));
        }
    }
    private void shot(MainActivity a,View v,String name)throws Exception{
        int w=a.ui.dp(296);v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(a.ui.dp(600),View.MeasureSpec.AT_MOST));
        v.layout(0,0,w,v.getMeasuredHeight());Bitmap image=Bitmap.createBitmap(w,v.getHeight(),Bitmap.Config.ARGB_8888);Canvas cv=new Canvas(image);cv.drawColor(a.ui.bg);v.draw(cv);
        File dir=new File("/tmp/survey-beta-renders");assertTrue(dir.isDirectory()||dir.mkdirs());try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){image.compress(Bitmap.CompressFormat.PNG,100,out);}
    }
}
