// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** Advanced (default) and Simple modes: the setting, the toolbar and the shape card (Basem, Dec 27). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ModeSettingsTest {
    private static final String NAME="عثمان بن الحويرث";
    private MainActivity a;
    private View root;

    @Test public void advancedIsTheDefaultAndKeepsEveryTool()throws Exception{
        start(false);
        assertFalse("advanced is the default",a.simple());
        assertTrue("Select stays",shown("Select"));
        assertTrue("Edit stays",shown("Edit"));
        selectLine();
        for(String k:new String[]{"Profile","Vertices as points","Offset","Copy","Move","Select similar","Clear"})assertTrue(k+" stays",shownIn(a.cad.card,k));
    }

    @Test public void simpleHidesSelectEditAndTheLowerIcons()throws Exception{
        start(true);
        assertFalse("Select is gone",shown("Select"));
        assertFalse("Edit is gone",shown("Edit"));
        assertTrue("Draw stays",shown("Draw"));
        assertTrue("Measure stays",shown("Measure"));
        assertTrue("Layers stays",shown("Layers"));
        selectLine();
        assertTrue("the name stays",shownIn(a.cad.card,NAME));
        assertTrue("the type and layer stay",(shownIn(a.cad.card,"Line")||shownIn(a.cad.card,"Polyline"))&&shownIn(a.cad.card,"KML"));   // more than two vertices reads Polyline (Dec 31)
        assertTrue("length stays",shownIn(a.cad.card,"Length"));
        for(String k:new String[]{"Color","Linetype","Lineweight","Layer","Zoom","Delete"})assertTrue(k+" stays",shownIn(a.cad.card,k));
        for(String k:new String[]{"Profile","Vertices as points","Offset","Copy","Move","Select similar","Clear"})assertFalse(k+" is gone",shownIn(a.cad.card,k));
        assertTrue("the divider under the values stays in Simple mode too (Basem, Dec 28)",hasDivider());
        shot("mode-impl-simple");
    }

    @Test public void modeRowOpensInlineAndSavesTheChoice()throws Exception{
        start(false);
        View settings=settingsView();
        assertNotNull("the mode row is in Settings",text(settings,"Mode"));
        assertNotNull("advanced shows as the value",text(settings,"Advanced"));
        assertNull("the choices are closed at first",text(settings,"Simple"));
        click(text(settings,"Mode"));
        View open=settingsView();
        assertNotNull("the choices open in place",text(open,"Simple"));
        assertNotNull("advanced is still listed",text(open,"Advanced"));
        shotSettings(open,"mode-impl-settings");
        click(text(open,"Simple"));
        assertTrue("the choice is saved",a.store.prefs.getBoolean("simpleMode",false));
    }

    // --- harness ---
    private void start(boolean simple){
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear()
                .putString("lang","en").putString("theme","light").putString("map","nomap").putBoolean("simpleMode",simple).commit();
        a=Robolectric.buildActivity(MainActivity.class).setup().get();
        root=a.getWindow().getDecorView();size(root,1080,2280);
        a.map.getController().setZoom(19.0);a.map.getController().setCenter(new GeoPoint(24.7010,46.7000));size(root,1080,2280);
    }
    private void selectLine(){
        Store.SLine l=new Store.SLine();l.crs="GEO";l.layer="KML";l.sourceName=NAME;
        l.pts.addAll(Arrays.asList(new double[]{46.6990,24.7012},new double[]{46.7002,24.7008},new double[]{46.7012,24.7016}));
        a.store.lines.add(l);a.cad.selKind=1;a.cad.selIdx=0;a.cad.refreshCard();size(root,1080,2280);
    }
    private boolean shown(String label){View v=text(root,label);return v!=null&&v.isShown();}
    private static boolean shownIn(View root,String label){View v=text(root,label);return v!=null&&v.isShown();}
    private boolean hasDivider(){
        LinearLayout card=a.cad.card;
        for(int i=0;i<card.getChildCount();i++){View c=card.getChildAt(i);
            if(!(c instanceof ViewGroup)&&c.getLayoutParams().height>0&&c.getLayoutParams().height<=a.ui.dp(2)&&c.isShown())return true;}
        return false;
    }
    private View settingsView()throws Exception{
        Method m=MainActivity.class.getDeclaredMethod("buildSettings");m.setAccessible(true);
        View v=(View)m.invoke(a);size(v,1080,2280);return v;
    }
    private void click(View v){
        assertNotNull(v);
        while(v!=null&&!v.isClickable()){ViewParent p=v.getParent();v=p instanceof View?(View)p:null;}
        assertNotNull("clickable row",v);v.performClick();
    }
    private static void size(View v,int w,int h){
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);
    }
    private static String plain(String s){return s.replace("\u2066","").replace("\u2069","").replace("\u200e","").replace("\u200f","");}
    private static View text(View v,String s){
        if(v instanceof TextView&&plain(((TextView)v).getText().toString()).equals(plain(s)))return v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){View r=text(((ViewGroup)v).getChildAt(i),s);if(r!=null)return r;}
        return null;
    }
    private void shot(String name){draw(root,name);}
    private void shotSettings(View v,String name){draw(v,name);}
    private void draw(View v,String name){
        String dir=System.getProperty("shots","");if(dir.isEmpty())return;
        Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}catch(Exception ignored){}
        b.recycle();
    }
}
