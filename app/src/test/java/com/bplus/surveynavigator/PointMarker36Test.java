// GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w320dp-h700dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PointMarker36Test {
    private static final int RED=0xFFE03131;
    MainActivity activity;
    void setup(String lang,String theme,String map) {
        RuntimeEnvironment.getApplication().getSharedPreferences("sn",0).edit().clear().putString("lang",lang).putString("theme",theme).putString("map",map).putString("ptShape","x").putInt("ptSize",0).commit();
        activity=Robolectric.buildActivity(MainActivity.class).setup().get();
    }
    View card() throws Exception {
        Field f=MainActivity.class.getDeclaredField("panels");f.setAccessible(true);
        View card=((View[])f.get(activity))[3].findViewWithTag("point-marker-settings");
        card.measure(View.MeasureSpec.makeMeasureSpec(888,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2100,View.MeasureSpec.AT_MOST));
        card.layout(0,0,card.getMeasuredWidth(),card.getMeasuredHeight());return card;
    }
    static View find(View v,String text) {
        if(v instanceof TextView && ((TextView)v).getText().toString().equals(text))return v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++) {View r=find(((ViewGroup)v).getChildAt(i),text);if(r!=null)return r;}
        return null;
    }
    static void click(View v) { assertNotNull(v); assertTrue(v.performClick()); }
    static Bitmap pixels(View v) {Bitmap b=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));return b;}
    static int count(Bitmap m,int ink) {int n=0;for(int y=0;y<m.getHeight();y++)for(int x=0;x<m.getWidth();x++)if(m.getPixel(x,y)==ink)n++;return n;}
    int[] glyphs(View c,int ink) {
        int[] counts=new int[5];
        for(int i=0;i<5;i++) {View v=c.findViewWithTag("marker-glyph-"+i);Bitmap b=pixels(v);counts[i]=count(b,ink);assertTrue("ink in marker " + i,counts[i]>30);b.recycle();}
        return counts;
    }
    void palette(View c,boolean dark) {
        int edge=dark?0xFFB7C5D4:0xFF526477;
        View sw=c.findViewWithTag("marker-auto-sample");Bitmap b=pixels(sw);
        assertTrue(count(b,Color.BLACK)>300);assertTrue(count(b,Color.WHITE)>300);assertTrue(count(b,edge)>70);b.recycle();
        for(int i=0;i<8;i++) {
            View v=c.findViewWithTag("marker-color-"+i);assertNotNull(v);assertTrue(v.getWidth()>=activity.ui.dp(44));assertTrue(v.getHeight()>=activity.ui.dp(44));
            Bitmap s=pixels(v.findViewWithTag("marker-sample"));assertTrue(count(s,edge)>70);s.recycle();
        }
    }
    void save(View v,String suffix) throws Exception {Bitmap b=pixels(v);try(FileOutputStream f=new FileOutputStream("/tmp/survey-36-marker-"+suffix+".png")){b.compress(Bitmap.CompressFormat.PNG,100,f);}b.recycle();}
    @Test public void redAndSizeUpdateEveryGlyphInRtl() throws Exception {
        setup("ar","dark","nomap"); View c=card();
        assertEquals(View.LAYOUT_DIRECTION_RTL,c.getLayoutDirection());
        assertTrue(c.findViewWithTag("marker-color-0").getLeft()>c.findViewWithTag("marker-color-3").getLeft());
        glyphs(c,Color.WHITE);palette(c,true);
        click(c.findViewWithTag("marker-color-4"));c=card();int[] small=glyphs(c,RED);
        assertTrue(c.findViewWithTag("marker-color-4").isSelected());assertFalse(c.findViewWithTag("marker-auto").isSelected());
        assertEquals(RED,PtMarker.resolve(activity.store.prefs,true));assertEquals("x",PtMarker.shape(activity.store.prefs));
        save(c,"dark-ar");
        click(find(c,"عادي"));c=card();int[] normal=glyphs(c,RED);
        click(find(c,"كبير"));c=card();int[] large=glyphs(c,RED);
        for(int i=0;i<5;i++){assertTrue(normal[i]>small[i]);assertTrue(large[i]>normal[i]);}
        click(c.findViewWithTag("marker-auto")); c=card(); glyphs(c,Color.WHITE);assertEquals(2,PtMarker.size(activity.store.prefs));
    }
    @Test public void autoAndWhiteStayVisibleOnLightAndDarkMapModes() throws Exception {
        setup("en","light","nomap");View c=card();palette(c,false);
        click(c.findViewWithTag("marker-color-7"));c=card();glyphs(c,Color.WHITE);
        click(c.findViewWithTag("marker-auto"));c=card();glyphs(c,Color.BLACK);assertTrue(c.findViewWithTag("marker-auto").isSelected());
        click(find(c,"Large"));c=card();glyphs(c,Color.BLACK);save(c,"light-en");
        activity.store.prefs.edit().putString("map","sat").commit();
        click(c.findViewWithTag("marker-auto"));c=card();glyphs(c,Color.WHITE);assertEquals(Color.WHITE,PtMarker.resolve(activity.store.prefs,true));
    }
}
