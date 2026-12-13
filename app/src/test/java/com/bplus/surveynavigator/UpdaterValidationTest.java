package com.bplus.surveynavigator;

import android.app.Activity;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.robolectric.Shadows.shadowOf;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
public class UpdaterValidationTest {
    private static final String PKG="com.bplus.advancedsurvey";
    private static final Signature[] SIG={new Signature(new byte[]{9,7,5})};
    private static final Signature[] OTHER={new Signature(new byte[]{1,2,3})};
    private Activity activity; private File part; private Method verify;
    @Before public void setup()throws Exception{
        activity=Robolectric.buildActivity(Activity.class).setup().get();
        assertEquals(PKG,activity.getPackageName());
        part=File.createTempFile("candidate-",".part.apk");part.deleteOnExit();
        verify=Updater.class.getDeclaredMethod("verifyCandidate",Activity.class,File.class,UpdateRules.Offer.class);
        verify.setAccessible(true);
    }
    private static PackageInfo pkg(String name,String version,int code,Signature[] sigs){
        PackageInfo p=new PackageInfo();p.packageName=name;p.versionName=version;p.versionCode=code;p.signatures=sigs;return p;
    }
    private void installed(PackageInfo p){shadowOf(RuntimeEnvironment.getApplication().getPackageManager()).installPackage(p);}
    private void candidate(PackageInfo p){shadowOf(RuntimeEnvironment.getApplication().getPackageManager()).setPackageArchiveInfo(part.getAbsolutePath(),p);}
    private void check(String offerVersion)throws Exception{
        try{verify.invoke(null,activity,part,new UpdateRules.Offer(offerVersion,"https://example.invalid/a.apk","https://example.invalid/s.txt","",true));}
        catch(java.lang.reflect.InvocationTargetException e){if(e.getCause()instanceof IOException)throw (IOException)e.getCause();throw e;}
    }
    @Test public void acceptsNewerSameSignerPackage()throws Exception{
        installed(pkg(PKG,"1.0.51",52,SIG));candidate(pkg(PKG,"1.0.52",53,SIG));check("1.0.52");
    }
    @Test public void rejectsEqualOrLowerVersionCode()throws Exception{
        installed(pkg(PKG,"1.0.52",53,SIG));candidate(pkg(PKG,"1.0.52",53,SIG));
        try{check("1.0.52");fail("equal versionCode accepted");}catch(IOException expected){}
        candidate(pkg(PKG,"1.0.52",52,SIG));
        try{check("1.0.52");fail("lower versionCode accepted");}catch(IOException expected){}
    }
    @Test public void rejectsForeignPackage()throws Exception{
        installed(pkg(PKG,"1.0.51",52,SIG));candidate(pkg("com.example.other","1.0.52",53,SIG));
        try{check("1.0.52");fail("foreign package accepted");}catch(IOException expected){}
    }
    @Test public void rejectsVersionNameNotMatchingOffer()throws Exception{
        installed(pkg(PKG,"1.0.51",52,SIG));candidate(pkg(PKG,"1.0.53",53,SIG));
        try{check("1.0.52");fail("versionName not matching the offered version accepted");}catch(IOException expected){}
    }
    @Test public void rejectsDifferentSigner()throws Exception{
        installed(pkg(PKG,"1.0.51",52,SIG));candidate(pkg(PKG,"1.0.52",53,OTHER));
        try{check("1.0.52");fail("different signer accepted");}catch(IOException expected){}
    }
    @Test public void rejectsUnparseableOrMissingArchive()throws Exception{
        installed(pkg(PKG,"1.0.51",52,SIG));
        try{check("1.0.52");fail("missing archive info accepted");}catch(IOException expected){}
    }
}
