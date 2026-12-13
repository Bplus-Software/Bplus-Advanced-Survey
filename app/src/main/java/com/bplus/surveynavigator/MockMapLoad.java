// B+ Advanced Survey - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.os.Handler;
import java.io.*;
import java.net.*;
import java.util.*;
import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.modules.TileWriter;
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase;
import org.osmdroid.util.*;

/** Explicit, one-viewport request. No network tile provider is ever attached to the picker. */
final class MockMapLoad {
    private static final int CAP=24, MAX_BYTES=2_000_000;
    private static final long WINDOW_MS=20_000;
    private volatile boolean canceled;
    private HttpURLConnection active;
    private final Handler handler;
    private final List<OnlineTileSourceBase> layers;
    private final BoundingBox area;
    private final double zoom;
    private final java.util.function.IntConsumer done;
    MockMapLoad(Handler h,List<OnlineTileSourceBase> layers,BoundingBox area,double zoom,java.util.function.IntConsumer done){
        this.handler=h;this.layers=layers;this.area=area.clone();this.zoom=zoom;this.done=done;
    }
    void start(){new Thread(this::run,"survey-setup-tiles").start();}
    synchronized void cancel(){canceled=true;if(active!=null)active.disconnect();}
    static List<Long> visible(BoundingBox box,double zoom,int min,int max){
        int z=Math.max(min,Math.min(max,(int)Math.floor(zoom))); int n=1<<z;
        TileSystem system=org.osmdroid.views.MapView.getTileSystem();
        int west=index(system.getX01FromLongitude(box.getLonWest(),false),n), east=index(system.getX01FromLongitude(box.getLonEast(),false),n);
        int north=index(system.getY01FromLatitude(box.getLatNorth(),false),n), south=index(system.getY01FromLatitude(box.getLatSouth(),false),n);
        boolean wrap=box.getLonWest()>box.getLonEast();
        if(!wrap && Math.abs(box.getLonEast()-box.getLonWest())>=359.999){west=0;east=n-1;}
        int cols=wrap&&east<west?n-west+east+1:Math.abs(east-west)+1;
        if((long)cols*(south-north+1)>CAP || south<north)return Collections.emptyList();
        ArrayList<Long> result=new ArrayList<>();
        for(int y=north;y<=south;y++)for(int i=0;i<cols;i++)result.add(MapTileIndex.getTileIndex(z,(west+i)%n,y));
        return result;
    }
    private static int index(double p,int n){return Math.max(0,Math.min(n-1,(int)Math.floor(p*n)));}
    private void run(){
        int ready=0;long deadline=android.os.SystemClock.elapsedRealtime()+WINDOW_MS;TileWriter cache=new TileWriter();
        try{
            for(OnlineTileSourceBase source:layers)for(long id:visible(area,zoom,source.getMinimumZoomLevel(),source.getMaximumZoomLevel())){
                if(canceled || android.os.SystemClock.elapsedRealtime()>=deadline)break;
                if(cache.exists(source,id)){ready++;continue;}
                try{if(fetch(cache,source,id,deadline))ready++;}catch(IOException|RuntimeException ignored){ }
            }
        }finally{cache.onDetach();int count=ready;handler.post(()->done.accept(count));}
    }
    private boolean fetch(TileWriter cache,OnlineTileSourceBase source,long id,long deadline)throws IOException{
        URL url=new URL(source.getTileURLString(id));if(!"https".equals(url.getProtocol()))return false;
        HttpURLConnection conn=(HttpURLConnection)url.openConnection();
        synchronized(this){if(canceled)return false;active=conn;}
        try{
            int timeout=(int)Math.max(1,Math.min(5000,deadline-android.os.SystemClock.elapsedRealtime()));
            conn.setConnectTimeout(timeout);conn.setReadTimeout(timeout);conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", Configuration.getInstance().getUserAgentValue());
            if(conn.getResponseCode()!=200 || conn.getContentLength()>MAX_BYTES)return false;
            String type=conn.getContentType();if(type==null || !type.startsWith("image/"))return false;
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];for(int len;(len=in.read(b))!=-1;){
                    if(canceled || android.os.SystemClock.elapsedRealtime()>=deadline || bytes.size()+len>MAX_BYTES)return false;
                    bytes.write(b,0,len);
                }
                if(canceled || bytes.size()==0)return false;
                org.osmdroid.tileprovider.modules.TileDownloader expiration=new org.osmdroid.tileprovider.modules.TileDownloader();
                long expires=expiration.computeExpirationTime(conn.getHeaderField("Expires"),conn.getHeaderField("Cache-Control"),System.currentTimeMillis());
                return cache.saveFile(source,id,new ByteArrayInputStream(bytes.toByteArray()),expires);
            }
        }finally{conn.disconnect();synchronized(this){if(active==conn)active=null;}}
    }
}
