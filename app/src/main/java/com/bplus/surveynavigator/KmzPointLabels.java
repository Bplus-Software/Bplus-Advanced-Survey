// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.*;
import android.text.*;
import java.util.*;

/** Screen-space collision checks. Markers and source names remain separate. */
final class KmzPointLabels {
    private final int padding,gap,marker;
    private final TextPaint text=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint leader=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path leaderPath=new Path();
    private final ArrayList<Point> leaderTips=new ArrayList<>();
    private final Paint background=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint pointInk=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pointHalo=new Paint(Paint.ANTI_ALIAS_FLAG),pointFill=new Paint(Paint.ANTI_ALIAS_FLAG),pointBorder=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF pointRect=new RectF();
    private final Map<String,StaticLayout> layouts=new LinkedHashMap<String,StaticLayout>(64,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,StaticLayout> e){return size()>256;}
    };
    private final ArrayList<Rect> boxes=new ArrayList<>();
    private final ArrayList<String> names=new ArrayList<>();
    private final Rect rect=new Rect();
    private boolean[] occupied=new boolean[0], leaderOccupied=new boolean[0];
    private final ArrayList<Rect> obstacles=new ArrayList<>();
    private final BitSet pointObstacles=new BitSet();
    private int obstacleCount;
    private int cols,rows,width,height;
    private final int cell,maxText,clearance,leaderStep,leaderLimit,tipLimit,headSize;
    private static final double[][] DIRECTIONS=new double[24][2];
    static {
        for(int i=0;i<DIRECTIONS.length;i++){
            double a=i*Math.PI*2/DIRECTIONS.length;
            DIRECTIONS[i][0]=Math.cos(a);DIRECTIONS[i][1]=Math.sin(a);
        }
    }
    private static final int[] CHIP_OFFSETS={0,-1,1,-2,2};
    KmzPointLabels(Ui ui){
        PointLabelInk.paints(pointInk,pointHalo);
        padding=ui.dp(5);gap=ui.dp(9);marker=ui.dp(7);cell=Math.max(2,ui.dp(5));maxText=ui.dp(156);
        clearance=Math.max(1,ui.dp(1.5f));leaderStep=Math.max(1,ui.dp(2));
        leaderLimit=ui.dp(44);tipLimit=ui.dp(15);headSize=Math.max(2,ui.dp(4));
        leader.setStyle(Paint.Style.STROKE);leader.setStrokeJoin(Paint.Join.ROUND);leader.setStrokeCap(Paint.Cap.ROUND);
        text.setTextSize(12*ui.ctx.getResources().getDisplayMetrics().scaledDensity);text.setColor(0xfff3f8ff);
        text.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));background.setColor(0xe818242e);
    }
    void clear(){names.clear();boxes.clear();leaderTips.clear();}
    void start(int w,int h,List<Rect> obstacles){
        width=w;height=h;cols=(w+cell-1)/cell;rows=(h+cell-1)/cell;
        if(occupied.length<cols*rows)occupied=new boolean[cols*rows];else Arrays.fill(occupied,0,cols*rows,false);
        if(leaderOccupied.length<cols*rows)leaderOccupied=new boolean[cols*rows];else Arrays.fill(leaderOccupied,0,cols*rows,false);
        obstacleCount=0;
        clear();for(Rect item:obstacles)mark(item);
    }
    void marker(int x,int y){
        marker(x,y,marker);
    }
    void marker(int x,int y,int radius){
        rect.set(x-radius,y-radius,x+radius+1,y+radius+1);mark(rect,true);
    }
    void reserve(Rect r){mark(r);}
    private void mark(Rect r){mark(r,false);}
    private void mark(Rect r,boolean point){
        if(r.left>=width||r.right<=0||r.top>=height||r.bottom<=0)return;
        if(obstacleCount==obstacles.size())obstacles.add(new Rect());
        obstacles.get(obstacleCount).set(r);pointObstacles.set(obstacleCount,point);obstacleCount++;
        cells(r,true,occupied);
    }
    private boolean cells(Rect r,boolean add){return cells(r,add,occupied)||(!add&&cells(r,false,leaderOccupied));}
    private boolean cells(Rect r,boolean add,boolean[] grid){
        int x1=Math.max(0,r.left),y1=Math.max(0,r.top),x2=Math.min(width,r.right),y2=Math.min(height,r.bottom);
        if(x1>=x2||y1>=y2)return false;
        for(int y=y1/cell;y<=(y2-1)/cell;y++)for(int x=x1/cell;x<=(x2-1)/cell;x++){
            int i=y*cols+x;if(add)grid[i]=true;else if(grid[i])return true;
        }
        return false;
    }
    private StaticLayout layout(String source){
        StaticLayout old=layouts.get(source);if(old!=null)return old;
        CharSequence clean=TextUtils.ellipsize(source,text,maxText,TextUtils.TruncateAt.END);
        int w=Math.max(1,(int)Math.ceil(Layout.getDesiredWidth(clean,text))+1);
        StaticLayout l=StaticLayout.Builder.obtain(clean,0,clean.length(),text,w).setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).setMaxLines(1).build();
        layouts.put(source,l);return l;
    }
    static String shortName(String name){
        if(name==null||name.isEmpty())return "";
        StringBuilder b=new StringBuilder();int i=0;
        while(i<name.length()&&i<256){
            int c=name.codePointAt(i);i+=Character.charCount(c);
            if(c=='\r'||c=='\n'||c=='\t')b.append(' ');
            else if(!Character.isISOControl(c)&&!(c>=0x202a&&c<=0x202e)&&!(c>=0x2066&&c<=0x2069))b.appendCodePoint(c);
        }
        if(i<name.length())b.append('…');return b.toString().trim();
    }
    void drawFeature(Canvas c,String source,int x,int y,ElementLabelGeometry g,org.osmdroid.views.Projection pr,Integer leaderColor){
        drawFeature(c,source,x,y,g,pr,leaderColor,false);
    }
    void drawFeature(Canvas c,String source,int x,int y,ElementLabelGeometry g,org.osmdroid.views.Projection pr,Integer leaderColor,boolean fromScreen){
        if(source.isEmpty()||x<0||x>=width||y<0||y>=height)return;
        int split=source.indexOf('\n');
        StaticLayout a=layout(split<0?source:source.substring(0,split));
        StaticLayout b=split<0?null:layout(source.substring(split+1));
        int w=Math.max(a.getWidth(),b==null?0:b.getWidth())+padding*3;
        int h=a.getHeight()+(b==null?0:b.getHeight()+padding/2)+padding*2;
        int left=x-w/2,top=g.perimeter?y-h/2:y-gap-h;
        boolean placed=false;
        if(g.hasInterior()){
            // Try adjacent interior space before drawing across a boundary or a hole.
            int dx=Math.max(gap,w/3),dy=h;
            for(int i=0;i<21&&!placed;i++){
                int layer=i/3,offset=i%3;
                int xx=x-w/2+(offset==0?0:offset==1?dx:-dx);
                int yy=y-h/2+(layer==0?0:layer==1?-dy:layer==2?dy:layer==3?-dy-gap:layer==4?dy+gap:layer==5?-dy/2:dy/2);
                if(fits(xx,yy,w,h)&&g.fits(pr,rect,fromScreen)){left=xx;top=yy;placed=true;}
            }
            // Narrow space (for example a shallow band above a hole) may fall between
            // the coarse offsets. Search nearby at finer spacing before falling back.
            for(int r=1;r<=9&&!placed;r++)for(int side=-1;side<=1&&!placed;side+=2){
                int yy=y-h/2+side*r*Math.max(2,h/6);
                for(int col=0;col<=8&&!placed;col++){
                    int offset=col%2==0?-col/2:(col+1)/2;
                    int xx=x-w/2+offset*Math.max(2,w/7);
                    if(fits(xx,yy,w,h)&&g.fits(pr,rect,fromScreen)){left=xx;top=yy;placed=true;}
                }
            }
        }
        if(!placed&&!fits(left,top,w,h)){
            if(g.perimeter)return;top=y+gap;
            if(!fits(left,top,w,h)){
                if(leaderColor==null||!placeLeader(c,x,y,w,h,leaderColor))return;
                left=rect.left+1;top=rect.top+1;
            }
        }
        mark(rect);boxes.add(new Rect(rect));names.add(source);
        c.drawRoundRect(left,top,left+w,top+h,padding,padding,background);
        c.save();c.translate(left+(w-a.getWidth())/2f,top+padding);a.draw(c);c.restore();
        if(b!=null){c.save();c.translate(left+(w-b.getWidth())/2f,top+padding+a.getHeight()+padding/2);b.draw(c);c.restore();}
    }
    /** Search near the fixed midpoint, closest first; don't send a leader across the map. */
    private boolean placeLeader(Canvas c,int x,int y,int w,int h,int color){
        int centerBlock=pointAt(x,y);
        if((centerBlock&2)!=0)return false; // UI/labels may never stand in for the midpoint
        for(int distance=headSize+clearance;distance<=leaderLimit;distance+=leaderStep)for(double[] dir:DIRECTIONS){
            double ux=dir[0],uy=dir[1];
            int jx=x+(int)Math.round(ux*distance),jy=y+(int)Math.round(uy*distance);
            if(jx==x&&jy==y)continue;
            // Use the actual rasterized direction for the arrowhead and clipped endpoint.
            double len=Math.hypot(jx-x,jy-y);ux=(jx-x)/len;uy=(jy-y)/len;
            boolean side=Math.abs(ux)>=Math.abs(uy);
            for(int shift:CHIP_OFFSETS){
                int l=side?(ux>0?jx:jx-w):jx-w/2+shift*w/5;
                int t=side?jy-h/2+shift*h/5:uy>0?jy:jy-h;
                if(!fitsLeaderChip(l,t,w,h))continue;
                int tx=x,ty=y;
                if((centerBlock&1)!=0){
                    // Step out of the marker(s) covering the real center, on this same ray.
                    // Never skip a control, label or previous leader, or cross a second obstruction.
                    boolean visible=false;
                    for(int k=1;k<=tipLimit&&k+headSize<len;k++){
                        tx=x+(int)Math.round(ux*k);ty=y+(int)Math.round(uy*k);
                        int blocked=pointAt(tx,ty);
                        if((blocked&2)!=0)break;
                        if(blocked==0){visible=true;break;}
                    }
                    if(!visible)break;
                }
                if(Math.hypot(jx-tx,jy-ty)<headSize)break;
                int hx=(int)Math.round(tx+headSize*(ux-uy*.53)),hy=(int)Math.round(ty+headSize*(uy+ux*.53));
                int kx=(int)Math.round(tx+headSize*(ux+uy*.53)),ky=(int)Math.round(ty+headSize*(uy-ux*.53));
                if(trace(tx,ty,jx,jy,false)&&trace(tx,ty,hx,hy,false)&&trace(tx,ty,kx,ky,false)){
                    leaderPath.rewind();leaderPath.moveTo(jx,jy);leaderPath.lineTo(tx,ty);
                    leaderPath.moveTo(hx,hy);leaderPath.lineTo(tx,ty);leaderPath.lineTo(kx,ky);
                    leader.setStrokeWidth(clearance*1.7f);leader.setColor(0xff18242e);c.drawPath(leaderPath,leader);
                    leader.setStrokeWidth(Math.max(1,clearance*.75f));leader.setColor(color);c.drawPath(leaderPath,leader);
                    trace(tx,ty,jx,jy,true);trace(tx,ty,hx,hy,true);trace(tx,ty,kx,ky,true);
                    leaderTips.add(new Point(tx,ty));return true;
                }
                break; // the attachment ray is identical for all shifts
            }
        }
        return false;
    }
    private boolean fitsLeaderChip(int l,int t,int w,int h){
        rect.set(l-1,t-1,l+w+1,t+h+1);
        return rect.left>=2&&rect.right<=width-2&&rect.top>=2&&rect.bottom<=height-2&&obstruction(rect)==0;
    }
    private int pointAt(int x,int y){
        strokeBox.set(x-clearance,y-clearance,x+clearance+1,y+clearance+1);
        if(strokeBox.left<0||strokeBox.top<0||strokeBox.right>width||strokeBox.bottom>height)return 2;
        return obstruction(strokeBox);
    }
    private int obstruction(Rect r){
        if(cells(r,false,leaderOccupied))return 2;
        if(!cells(r,false,occupied))return 0;
        int type=0;
        for(int i=0;i<obstacleCount;i++)if(Rect.intersects(r,obstacles.get(i))){
            if(!pointObstacles.get(i))return 2;
            type=1;
        }
        return type;
    }
    private final Rect strokeBox=new Rect();
    private boolean trace(int ax,int ay,int bx,int by,boolean add){
        int n=Math.max(1,(int)Math.ceil(Math.hypot(bx-ax,by-ay)/Math.max(1,cell/3.0)));
        int lastX=ax,lastY=ay;
        for(int i=0;i<=n;i++){
            int x=ax+(int)Math.round((bx-ax)*i/(double)n),y=ay+(int)Math.round((by-ay)*i/(double)n);
            strokeBox.set(Math.min(lastX,x)-clearance,Math.min(lastY,y)-clearance,
                    Math.max(lastX,x)+clearance+1,Math.max(lastY,y)+clearance+1);
            lastX=x;lastY=y;
            if(!add&&(strokeBox.left<0||strokeBox.top<0||strokeBox.right>width||strokeBox.bottom>height))return false;
            if(add){cells(strokeBox,true,leaderOccupied);continue;}
            // Check precise ink bounds; a coarse cell may have room for the thin stroke.
            if(obstruction(strokeBox)!=0)return false;
        }
        return true;
    }
    List<Point> leaderTips(){return new ArrayList<>(leaderTips);}
    private boolean fits(int left,int top,int w,int h){
        rect.set(left-1,top-1,left+w+1,top+h+1);
        return rect.left>=2&&rect.right<=width-2&&rect.top>=2&&rect.bottom<=height-2&&!cells(rect,false);
    }
    /** Anchored native drawing caption. Do not shift it to another feature to force a fit. */
    Rect drawAnnotation(Canvas c,String source,int x,int y){
        if(source.isEmpty())return null;
        StaticLayout layout=layout(source);
        int w=layout.getWidth()+padding*2,h=layout.getHeight()+padding*2;
        int l=x,t=y-h;if(!fits(l,t,w,h))return null;
        mark(rect);Rect box=new Rect(rect);boxes.add(box);names.add(source);
        c.drawRoundRect(l,t,l+w,t+h,padding,padding,background);
        c.save();c.translate(l+padding,t+padding);layout.draw(c);c.restore();return box;
    }
    void draw(Canvas c,String source,int x,int y){
        if(source.isEmpty()||x<0||x>=width||y<0||y>=height)return;
        String[] values=source.split("\n",3);
        StaticLayout[] rows=new StaticLayout[values.length];int w=0,h=padding;
        for(int i=0;i<rows.length;i++){rows[i]=layout(values[i]);w=Math.max(w,rows[i].getWidth());h+=rows[i].getHeight();}
        w+=2*padding;
        int top=y-h/2;
        for(int side=0;side<2;side++){
            int left=side==0?x+gap+cell:x-gap-cell-w;
            rect.set(left-1,top-1,left+w+1,top+h+1);
            if(rect.left<2||rect.right>width-2||rect.top<2||rect.bottom>height-2||cells(rect,false))continue;
            mark(rect);boxes.add(new Rect(rect));names.add(source);
            c.drawRoundRect(left,top,left+w,top+h,padding,padding,background);
            c.save();c.translate(left+padding,top+padding/2f);
            for(StaticLayout row:rows){row.draw(c);c.translate(0,row.getHeight());}
            c.restore();return;
        }
    }
    void drawProjectPoint(Canvas c,String source,int x,int y,boolean bg,boolean vertical,int markerRadius){
        if(source.isEmpty()||x<0||x>=width||y<0||y>=height)return;
        String[] rows=vertical?source.split("\n",3):new String[]{source.replace("\n"," · ")};
        float w=0;
        for(int i=0;i<rows.length;i++){
            if(pointInk.measureText(rows[i])>maxText)rows[i]=TextUtils.ellipsize(rows[i],pointInk,maxText,TextUtils.TruncateAt.END).toString();
            w=Math.max(w,pointInk.measureText(rows[i]));
        }
        for(int slot=0;slot<4;slot++){
            float gap=Math.max(20,markerRadius+cell+7);
            float sx=slot<2?x+gap:x-gap-w,sy=(slot&1)==0?y-12-(rows.length-1)*34:y+40;
            pointRect.set(sx-6,sy-34,sx+w+6,sy+(rows.length-1)*34+12);pointRect.roundOut(rect);
            if(rect.left<2||rect.right>width-2||rect.top<2||rect.bottom>height-2||cells(rect,false))continue;
            mark(rect);boxes.add(new Rect(rect));names.add(source);
            if(bg)PointLabelInk.pill(c,pointRect,pointFill,pointBorder);
            for(int i=0;i<rows.length;i++){float at=sy+i*34;if(!bg)c.drawText(rows[i],sx,at,pointHalo);c.drawText(rows[i],sx,at,pointInk);}return;
        }
    }
    List<String> names(){return new ArrayList<>(names);}
    List<Rect> boxes(){return new ArrayList<>(boxes);}
}
