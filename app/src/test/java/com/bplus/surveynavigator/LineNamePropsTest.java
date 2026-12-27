// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.io.FileOutputStream;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.osmdroid.util.GeoPoint;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** The editing properties card must show the object's own name when the drawing carries one (Basem, Dec 27). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LineNamePropsTest {
    private static final String NAME="عثمان بن الحويرث";
    private MainActivity a;
    private View root;

    @Test public void namedLineLeadsWithItsNameAndKeepsTheTypeAndLayer()throws Exception{
        start("en","light");
        select(line(false,NAME,"KML"));
        assertNotNull("the line name is on the card",text(a.cad.card,NAME));
        assertNotNull("the shape type stays under the name",text(a.cad.card,"Line"));
        assertNotNull("the layer is a field with its value",text(a.cad.card,"KML"));
        assertNotNull("with its own label",text(a.cad.card,"Layer"));
        shot("line-name-en");
    }

    @Test public void namedAreaShapeLeadsWithItsName()throws Exception{
        start("en","light");
        select(line(true,NAME,"KML"));
        assertNotNull(text(a.cad.card,NAME));
        assertNotNull(text(a.cad.card,"Area shape"));
        assertNotNull(text(a.cad.card,"KML"));
        shot("area-name-en");
    }

    @Test public void unnamedLineKeepsTheTypeTitle()throws Exception{
        start("en","light");
        select(line(false,"","KML"));
        assertNotNull("the type title stays for an unnamed line",text(a.cad.card,"Line"));
        assertNotNull("the layer value is a field",text(a.cad.card,"KML"));
    }

    @Test public void arabicAppShowsTheSameName()throws Exception{
        start("ar","light");
        select(line(false,NAME,"KML"));
        assertNotNull(text(a.cad.card,NAME));
        assertNotNull("the type stays under the name",text(a.cad.card,"خط"));
        assertNotNull("the layer is a field",text(a.cad.card,"KML"));
        shot("line-name-ar");
    }

    private Store.SLine line(boolean closed,String name,String layer){
        Store.SLine l=new Store.SLine();l.crs="GEO";l.layer=layer;l.sourceName=name;l.closed=closed;
        l.pts.addAll(Arrays.asList(new double[]{46.6990,24.7012},new double[]{46.7002,24.7008},new double[]{46.7012,24.7016}));
        return l;
    }
    private void select(Store.SLine l){
        a.store.lines.add(l);
        a.cad.selKind=1;a.cad.selIdx=0;a.cad.refreshCard();
        size(root,1080,2280);
    }
    private void start(String lang,String theme){
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang",lang).putString("theme",theme).putString("map","nomap").commit();
        a=Robolectric.buildActivity(MainActivity.class).setup().get();
        root=a.getWindow().getDecorView();size(root,1080,2280);
        a.map.getController().setZoom(19.0);a.map.getController().setCenter(new GeoPoint(24.7010,46.7000));size(root,1080,2280);
    }
    private static void size(View v,int w,int h){
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);
    }
    /** The TextView whose text is this, ignoring the bidi isolates the card wraps names in. */
    private static View text(View v,String s){
        if(v instanceof TextView&&plain(((TextView)v).getText().toString()).equals(plain(s)))return v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){View r=text(((ViewGroup)v).getChildAt(i),s);if(r!=null)return r;}
        return null;
    }
    private static String plain(String s){return s.replace("\u2066","").replace("\u2069","").replace("\u200e","").replace("\u200f","");}
    private void shot(String name){
        String dir=System.getProperty("shots","");if(dir.isEmpty())return;
        Bitmap b=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(b));
        try(FileOutputStream out=new FileOutputStream(new File(dir,name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}catch(Exception ignored){}
        b.recycle();
    }
}
