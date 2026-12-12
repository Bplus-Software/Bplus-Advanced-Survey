package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class CleanSearchDeviceTest {
    static final String KEY="placesSearchEnabled";
    static Dialog open(MainActivity a) {
        try { Method m=MainActivity.class.getDeclaredMethod("searchSheet");m.setAccessible(true);m.invoke(a);Field f=MainActivity.class.getDeclaredField("openSheet");f.setAccessible(true);return (Dialog)f.get(a); }
        catch(Exception e) {throw new AssertionError(e);}
    }
    static TextView text(View r,String target) {
        if(r instanceof TextView && target.contentEquals(((TextView)r).getText()))return (TextView)r;
        if(r instanceof ViewGroup)for(int i=0;i<((ViewGroup)r).getChildCount();i++){TextView x=text(((ViewGroup)r).getChildAt(i),target);if(x!=null)return x;}
        return null;
    }
    static void shot(MainActivity a,View v,String name){
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
        try(FileOutputStream f=new FileOutputStream(new File(a.getExternalFilesDir(null),name))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,f));}
        catch(Exception e){throw new AssertionError(e);}finally{b.recycle();}
    }
    @Test public void cleanInstallLaunchDefaultsToPointsOnly() {
        Context c=ApplicationProvider.getApplicationContext();
        assertFalse(c.getSharedPreferences("sn",0).contains(KEY));
        c.getSharedPreferences("sn",0).edit().putString("lang","en").putString("map","nomap").commit();
        try(ActivityScenario<MainActivity> s=ActivityScenario.launch(MainActivity.class)){
            s.onActivity(a->{Dialog d=open(a);View decor=d.getWindow().getDecorView();assertNotNull(decor.findViewWithTag("pointSearchQuery"));assertNull(text(decor,"Places"));assertFalse(a.store.prefs.contains(KEY));});
        }
    }
}
