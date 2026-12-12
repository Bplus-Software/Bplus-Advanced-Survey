// GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import static org.junit.Assert.*;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w360dp-h760dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SearchRoundTest {
    private MainActivity app(boolean legacy) { return app(legacy,"dark"); }
    private MainActivity app(boolean legacy,String theme) {
        Context c=RuntimeEnvironment.getApplication();
        android.content.SharedPreferences.Editor p=c.getSharedPreferences("sn",0).edit().clear().putString("lang","ar").putString("theme",theme).putString("map","nomap");
        if(legacy)p.putString("crs","UTM:37").putInt("prec",1);
        p.commit();
        return Robolectric.buildActivity(MainActivity.class).setup().get();
    }
    private static Dialog open(MainActivity a) throws Exception {
        Method m=MainActivity.class.getDeclaredMethod("searchSheet");m.setAccessible(true);m.invoke(a);return ShadowDialog.getLatestDialog();
    }
    private static void enabled(MainActivity a,boolean b) throws Exception {
        Method m=MainActivity.class.getDeclaredMethod("setPlacesEnabled",boolean.class);m.setAccessible(true);m.invoke(a,b);
    }
    private static TextView text(View r,String str){
        if(r instanceof TextView && ((TextView)r).getText().toString().equals(str))return (TextView)r;
        if(r instanceof ViewGroup)for(int i=0;i<((ViewGroup)r).getChildCount();i++){TextView t=text(((ViewGroup)r).getChildAt(i),str);if(t!=null)return t;}return null;
    }
    private static void shot(View root,String name) throws Exception {
        root.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2200,View.MeasureSpec.AT_MOST));
        root.layout(0,0,root.getMeasuredWidth(),root.getMeasuredHeight());
        Bitmap b=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));
        try(FileOutputStream f=new FileOutputStream("search-round-"+name+".png")){b.compress(Bitmap.CompressFormat.PNG,100,f);}finally{b.recycle();}
    }
    private static Store.SPoint point(String n,double e,double y,String crs,Double z){Store.SPoint p=new Store.SPoint();p.name=n;p.crs=crs;p.e=e;p.n=y;p.hasZ=z!=null;p.z=z==null?0:z;return p;}
    @Test public void pointsPrecisionAndIdentity() {
        Crs active=Crs.fromKey("UTM:37");Store.SPoint p=point("241",521234.1253,2389123.4502,active.key,0.0), noZ=point("BM-07",521235,2389124,active.key,null), neg=point("Neg",521236,2389125,active.key,-1.237);
        List<Store.SPoint> all=new ArrayList<>();for(int i=0;i<305;i++)all.add(point("demo"+i,0,0,active.key,null));all.add(noZ);all.add(neg);all.add(p);
        assertSame(p,PointSearch.find(all,active,0,"٢٤١",3).get(0));
        assertEquals(List.of(noZ),PointSearch.find(all,active,0,"bm-07",3));
        assertEquals(List.of(p),PointSearch.find(all,active,2,"٠٫٠٠",3));
        assertEquals(List.of(neg),PointSearch.find(all,active,2,"−١٫٢٤",3));
        for(String q:List.of("521234.125 2389123.450","521,234.125; 2,389,123.450","٥٢١٬٢٣٤٫١٢٥؛ ٢٬٣٨٩٬١٢٣٫٤٥٠","521234.125,2389123.450"))assertEquals(q,List.of(p),PointSearch.find(all,active,1,q,3));
        assertTrue(PointSearch.find(all,active,1,"521234.1254 2389123.4502",3).isEmpty());
        for(String q:List.of("521234,125 2389123,450","521,234.125"))assertThrows(IllegalArgumentException.class,()->PointSearch.find(all,active,1,q,3));
        Crs geo=Crs.fromKey("GEO");double[] ll=p.latLon();String query=String.format(Locale.US,"%.7f %.7f",ll[0],ll[1]);assertEquals(List.of(p),PointSearch.find(all,geo,1,query,3));
        Store.SPoint other=point("same",ll[1],ll[0],geo.key,null);
        double[] en=active.fromLatLon(ll[0],ll[1]);String projected=String.format(Locale.US,"%.3f %.3f",en[0],en[1]);
        assertEquals(List.of(other),PointSearch.find(List.of(other),active,1,projected,3));
    }
    @Test public void offForFreshAndLegacyAndPointsTap() throws Exception {
        MainActivity fresh=app(false); assertNull(text(open(fresh).getWindow().getDecorView(),"الأماكن"));
        MainActivity a=app(true); Store.SPoint first=point("Missing",521235,2389124,a.store.crsKey(),null), target=point("001",521234.1253,2389123.4502,a.store.crsKey(),0.0);
        a.store.points.add(first);a.store.points.add(target);a.refreshAll();
        Dialog d=open(a);View root=d.getWindow().getDecorView();assertNull(text(root,"الأماكن"));
        assertNotNull(text(root,"المنسوب"));text(root,"المنسوب").performClick();EditText q=root.findViewWithTag("pointSearchQuery");q.setText("٠٫٠٠");
        ListView lv=root.findViewWithTag("pointSearchList");assertEquals(1,lv.getCount());assertSame(target,lv.getItemAtPosition(0));
        shot(root,"points-elevation");
        lv.performItemClick(lv.getAdapter().getView(0,null,lv),0,0);assertFalse(d.isShowing());
        Field field=MainActivity.class.getDeclaredField("selected");field.setAccessible(true);assertEquals(1,field.getInt(a));
        Dialog d2=open(a);View r2=d2.getWindow().getDecorView();text(r2,"الإحداثيات").performClick();((EditText)r2.findViewWithTag("pointSearchQuery")).setText("521234.125 ; 2389123.450");shot(r2,"points-coordinates");
        d2.dismiss();
        Method settings=MainActivity.class.getDeclaredMethod("buildSettings");settings.setAccessible(true);View settingsView=(View)settings.invoke(a);assertNotNull(text(settingsView,"بحث الأماكن"));shot(settingsView,"settings-off");
    }
    @Test public void realJeddahUiAndOptOut() throws Exception {
        MainActivity a=app(false); enabled(a,true);
        List<Places.R> direct=new JeddahPlaces().search(a.getAssets(),"حي الصفا",true);assertEquals("حي الصفاء",direct.get(0).name);assertNotNull(direct.get(0).bbox);
        for(String alias:List.of("الصفاء","Al Safa"))assertEquals("حي الصفاء",new JeddahPlaces().search(a.getAssets(),alias,true).get(0).name);
        assertTrue(new JeddahPlaces().search(a.getAssets(),"حي غير موجود",true).isEmpty());
        assertTrue(new JeddahPlaces().search(a.getAssets(),"شارع الصفا",true).get(0).context.startsWith("شارع"));
        Dialog d=open(a); View root=d.getWindow().getDecorView();text(root,"الأماكن").performClick();
        EditText q=root.findViewWithTag("placesQuery");LinearLayout rs=root.findViewWithTag("placesResults");q.setText("حي الصفا");assertEquals(0,rs.getChildCount());
        root.findViewWithTag("placesSubmit").performClick();
        for(int i=0;i<100 && text(rs,"حي الصفاء")==null;i++){Thread.sleep(25);Shadows.shadowOf(a.getMainLooper()).idle();}
        assertNotNull(text(rs,"حي الصفاء"));shot(root,"places-jeddah");
        text(root,"العالم · عبر الإنترنت").performClick();assertEquals(0,rs.getChildCount());
        enabled(a,false);assertFalse(d.isShowing()); assertNull(text(open(a).getWindow().getDecorView(),"الأماكن"));
        // A retained UI callback cannot send once the opt-in is off.
        root.findViewWithTag("placesSubmit").performClick();assertEquals(0,rs.getChildCount());
        Places.Request canceled=new Places.Request();canceled.cancel();assertNull(canceled.get("not-a-url"));
    }
    @Test public void networkOnlyOnExplicitWorldSubmitAndLateResultDiscarded() throws Exception {
        String original=Places.ENDPOINT;
        java.util.concurrent.atomic.AtomicInteger count=new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicReference<String> firstLine=new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.CountDownLatch arrived=new java.util.concurrent.CountDownLatch(1), finish=new java.util.concurrent.CountDownLatch(1);
        try(java.net.ServerSocket server=new java.net.ServerSocket(0,8,java.net.InetAddress.getByName("127.0.0.1"))) {
            Places.ENDPOINT="http://127.0.0.1:"+server.getLocalPort()+"/search";
            Thread receiver=new Thread(()->{
                while(!server.isClosed())try(java.net.Socket s=server.accept()){
                    count.incrementAndGet();s.setSoTimeout(3000);
                    java.io.BufferedReader in=new java.io.BufferedReader(new java.io.InputStreamReader(s.getInputStream(),java.nio.charset.StandardCharsets.US_ASCII));
                    firstLine.set(in.readLine());for(String line;(line=in.readLine())!=null&&!line.isEmpty(););arrived.countDown();
                    finish.await(5,java.util.concurrent.TimeUnit.SECONDS);
                    byte[] body="{\"results\":[{\"name\":\"Late fixture\",\"lat\":21.58,\"lon\":39.21}]}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    java.io.OutputStream out=s.getOutputStream();out.write(("HTTP/1.1 200 OK\r\nContent-Length: "+body.length+"\r\nConnection: close\r\n\r\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));out.write(body);out.flush();
                }catch(Exception ignored){}
            },"loopback-place-test"); receiver.setDaemon(true); receiver.start();
            MainActivity a=app(true);
            Dialog points=open(a);assertNull(text(points.getWindow().getDecorView(),"الأماكن"));points.dismiss();
            enabled(a,true);Dialog d=open(a); View root=d.getWindow().getDecorView();text(root,"الأماكن").performClick();
            EditText q=root.findViewWithTag("placesQuery"); q.setText("حي الصفا");root.findViewWithTag("placesSubmit").performClick();
            View results=root.findViewWithTag("placesResults");
            for(int i=0;i<100 && text(results,"حي الصفاء")==null;i++){Thread.sleep(20);Shadows.shadowOf(a.getMainLooper()).idle();}
            assertNotNull(text(results,"حي الصفاء"));
            text(root,"العالم · عبر الإنترنت").performClick();q.setText("synthetic-world"); assertEquals(0,count.get());
            root.findViewWithTag("placesSubmit").performClick();assertTrue(arrived.await(4,java.util.concurrent.TimeUnit.SECONDS));
            assertEquals("GET /search?q=synthetic-world&lang=ar HTTP/1.1",firstLine.get());
            enabled(a,false);finish.countDown();assertFalse(d.isShowing());
            // Dispatch every queued UI callback after the delayed backend result has been allowed to arrive.
            Thread.sleep(250);Shadows.shadowOf(a.getMainLooper()).idle();assertNull(text(results,"Late fixture"));
            root.findViewWithTag("placesSubmit").performClick();
            Dialog reopened=open(a);assertNull(text(reopened.getWindow().getDecorView(),"الأماكن"));
            Thread.sleep(100);assertEquals(1,count.get());
        } finally {finish.countDown();Places.ENDPOINT=original;}
    }

    @Test public void liveCoordinateElevationAndCode() throws Exception {
        MainActivity a=app(true,"light"); String crs=a.store.crsKey();
        Store.SPoint one=point("١٠٤",521234.125,2389056.710,crs,145.8), two=point("٠٦٧",520589.2,2389123.786,crs,45.0), three=point("١١٢",520311.017,2389650.05,crs,108.45), noZ=point("١٥١",520573,2389361,crs,null);
        one.code="CL-01"; two.code="EP-01";three.code="EP-04";noZ.code="ep";
        a.store.points.addAll(List.of(one,two,three,noZ)); a.refreshAll();
        Dialog d=open(a); View r=d.getWindow().getDecorView(); text(r,"الإحداثيات").performClick();
        // Tabs sit inside a scroll container on narrow displays. Assert the visible choices,
        // not the number of direct children in their layout wrapper.
        View modes=r.findViewWithTag("pointSearchModes");
        for(String label:List.of("الاسم","الإحداثيات","المنسوب","الكود")) assertNotNull(label,text(modes,label));
        assertNull(text(r,"الإحداثيان")); assertNull(text(r,"ينتهي بـ"));
        EditText q=r.findViewWithTag("pointSearchQuery"); ListView list=r.findViewWithTag("pointSearchList");
        q.setText("١٢"); assertEquals(2,list.getCount()); q.append("٣"); assertEquals(2,list.getCount());
        assertSame(one,list.getItemAtPosition(0));assertSame(two,list.getItemAtPosition(1));assertNotNull(text(r,"عدد النقاط المطابقة: ٢"));
        shot(r,"37-live-coordinates");
        q.setText("٫٧٨٦"); assertEquals(1,list.getCount()); assertSame(two,list.getItemAtPosition(0));
        q.setText("521234.125 ; 2389056.710"); assertEquals(1,list.getCount()); assertSame(one,list.getItemAtPosition(0));
        q.setText("99008"); assertEquals(0,list.getCount());assertNotNull(text(r,"عدد النقاط المطابقة: ٠"));
        text(r,"المنسوب").performClick(); q=r.findViewWithTag("pointSearchQuery");list=r.findViewWithTag("pointSearchList");q.setText("٤٥");
        assertEquals(3,list.getCount());assertSame(two,list.getItemAtPosition(0));assertNotNull(text(r,"عدد النقاط المطابقة: ٣"));shot(r,"37-live-elevation");
        q.setText("٫٤٥");assertEquals(1,list.getCount());assertSame(three,list.getItemAtPosition(0));
        text(r,"الكود").performClick();q=r.findViewWithTag("pointSearchQuery");list=r.findViewWithTag("pointSearchList");q.setText("EP");
        assertEquals(3,list.getCount());assertSame(noZ,list.getItemAtPosition(0));assertNotNull(text(r,"عدد النقاط المطابقة: ٣"));shot(r,"37-live-code");
        list.performItemClick(list.getAdapter().getView(0,null,list),0,0);assertFalse(d.isShowing());
        Field field=MainActivity.class.getDeclaredField("selected");field.setAccessible(true);assertEquals(3,field.getInt(a));
    }
    @Test public void geographicPairLegacyAndCodePartialOverLargeProjects() {
        Crs geo=Crs.fromKey("GEO");
        Store.SPoint one=point("A",39.2117534,21.5852280,"GEO",0.0), two=point("B",21.5852280,39.2117534,"GEO",null), neg=point("C",-39.216,-21.14,"GEO",-1.12345);
        assertEquals(List.of(one),PointSearch.findLive(List.of(two,one,neg),geo,1,"21.5852280 ; 39.2117534",3));
        assertEquals(List.of(neg),PointSearch.findLive(List.of(two,one,neg),geo,1,"−٣٩",3));
        assertEquals(List.of(one),PointSearch.findLive(List.of(two,one,neg),geo,2,"٠",3));
        assertEquals(List.of(neg),PointSearch.findLive(List.of(two,one,neg),geo,2,"2345",3));
        java.util.ArrayList<Store.SPoint> points=new java.util.ArrayList<>();
        for(int i=0;i<500;i++) {Store.SPoint p=point(Integer.toString(i),39,21,"GEO",null);p.code="EP-"+i;points.add(p);}
        Store.SPoint last=points.get(499);last.code="EP";
        assertEquals(500,PointSearch.findLive(points,geo,3,"ep",3).size());
        assertSame(last,PointSearch.findLive(points,geo,3,"ep",3).get(0));
    }
    @Test public void independentDisplaySettingsKeepDataAndSearch() throws Exception {
        MainActivity a=app(true,"light"); String crs=a.store.crsKey();
        a.store.prefs.edit().putInt("prec",2).putBoolean("labZ",true).commit();
        Store.SPoint p=point("A",521234.12367,2389123.78641,crs,145.8246), noZ=point("B",521220,2389120,crs,null);
        a.store.points.addAll(List.of(p,noZ));a.refreshAll();
        Method fmt=MainActivity.class.getDeclaredMethod("fmtCoord",Store.SPoint.class);fmt.setAccessible(true);
        assertEquals("E:521234.1237  N:2389123.7864  Z:145.82",fmt.invoke(a,p));
        assertFalse(fmt.invoke(a,noZ).toString().contains("Z:"));
        View root=a.getWindow().getDecorView();
        View coord=root.findViewWithTag(NumberDisplay.COORD);assertNotNull(coord); coord.performClick();
        View dialog=ShadowDialog.getLatestDialog().getWindow().getDecorView(); ((View)text(dialog,"٣").getParent()).performClick();
        View elev=root.findViewWithTag(NumberDisplay.ELEVATION); elev.performClick();
        dialog=ShadowDialog.getLatestDialog().getWindow().getDecorView(); ((View)text(dialog,"١").getParent()).performClick();
        assertEquals(2,a.store.prefs.getInt("prec",-1));assertEquals("E:521234.124  N:2389123.786  Z:145.8",fmt.invoke(a,p));
        assertEquals(145.8246,p.z,0);assertEquals(521234.12367,p.e,0);assertEquals(2389123.78641,p.n,0);assertFalse(noZ.hasZ);
        assertTrue(MapLabels.parts(p,a.store.prefs).contains("145.8")); assertFalse(MapLabels.parts(noZ,a.store.prefs).contains("0.0"));
        View settings=root.findViewWithTag("number-display-settings");assertNotNull(text(settings,"١٤٥٫٨"));shot(settings,"37-display-settings");
        Dialog d=open(a);View r=d.getWindow().getDecorView();text(r,"المنسوب").performClick();((EditText)r.findViewWithTag("pointSearchQuery")).setText("٫٨٢٤٦");
        ListView list=r.findViewWithTag("pointSearchList");assertEquals(1,list.getCount());assertSame(p,list.getItemAtPosition(0));
    }
}
