// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.*;

final class EarthworkInputs {
    static final int MAX_BYTES=3*1024*1024, MAX_ROWS=24000, MAX_COLS=16;
    interface Match { boolean has(Store.SPoint p); }
    static long number(String name){
        String s=name==null?"":name.trim();if(s.isEmpty())return -1;
        long n=0;
        for(int i=0;i<s.length();i++){
            int d=Character.digit(s.charAt(i),10);if(d<0||n>(Long.MAX_VALUE-d)/10)return -1;
            n=n*10+d;
        }
        return n;
    }
    static Match range(String from,String to){
        long a=number(from),b=number(to);
        if(a<0||b<a)throw new Earthwork.Problem("range");
        return p->{long n=number(p.name);return n>=a&&n<=b;};
    }
    static Match code(String code){return p->code!=null&&!code.isEmpty()&&code.equals(p.code);}
    static final class Selection {
        final ArrayList<Earthwork.Point> points=new ArrayList<>();
        final Set<String> refs=new HashSet<>();
        int total,skipped,missing;boolean crsConflict;
        Double level;
        boolean usable(){return level!=null||points.size()>=3;}
    }
    static Selection level(String raw){
        StringBuilder text=new StringBuilder();
        for(char c:raw.trim().toCharArray()){
            int d=Character.digit(c,10);
            if(d>=0)text.append(d);else text.append(c=='٫'?'.':c=='−'?'-':c);
        }
        if(!text.toString().matches("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)"))throw new Earthwork.Problem("level");
        double z=Double.parseDouble(text.toString());
        if(!Double.isFinite(z)||Math.abs(z)>Float.MAX_VALUE)throw new Earthwork.Problem("level");
        Selection s=new Selection();s.level=z==0?0:z;return s;
    }
    static Selection project(List<Store.SPoint> pts,Match filter,String crs){
        Selection s=new Selection();
        for(Store.SPoint p:pts)if(filter.has(p)){
            s.total++;
            if(!p.hasZ||!Double.isFinite(p.z)){s.missing++;continue;}
            if(!Double.isFinite(p.e)||!Double.isFinite(p.n)){s.skipped++;continue;}
            if(!crs.equals(p.crs))s.crsConflict=true;
            if(p.zg!=null&&!p.zg.trim().isEmpty())s.refs.add(p.zg.trim());
            s.points.add(new Earthwork.Point(p.e,p.n,p.z));
        }
        return s;
    }
    static PointsImport parse(String text,String delim){
        if(text.startsWith("\uFEFF"))text=text.substring(1);
        if(text.indexOf('\0')>=0)throw new Earthwork.Problem("file");
        PointsImport p=new PointsImport();p.delimiter=delim;
        for(String raw:text.split("\\R")){
            if(Thread.currentThread().isInterrupted())throw new Earthwork.Problem("cancelled");
            String line=raw.trim();if(line.isEmpty()||line.startsWith("#"))continue;
            if(p.rows.size()>=MAX_ROWS)throw new Earthwork.Problem("filelimit");
            // Preserve trailing empty fields, including a missing Z.
            String[] row=delim.equals(" ")?line.split("\\s+"):split(raw,delim.charAt(0));
            if(row.length>MAX_COLS)throw new Earthwork.Problem("filelimit");
            p.rows.add(row);p.cols=Math.max(p.cols,row.length);
        }
        if(p.rows.isEmpty())throw new Earthwork.Problem("file");
        p.header=PointsImport.looksLikeHeader(p.rows.get(0));p.roles=PointsImport.guessRoles(p);
        if(!p.header&&p.cols==3){p.roles[0]=PointsImport.EAST;p.roles[1]=PointsImport.NORTH;p.roles[2]=PointsImport.HEIGHT;}
        return p;
    }
    private static String[] split(String line,char delim){
        List<String> a=new ArrayList<>();StringBuilder b=new StringBuilder();boolean quoted=false,closed=false;
        for(int i=0;i<line.length();i++){
            char c=line.charAt(i);
            if(quoted){
                if(c=='"'){
                    if(i+1<line.length()&&line.charAt(i+1)=='"'){b.append('"');i++;}
                    else {quoted=false;closed=true;}
                }else b.append(c);
            }else if(c==delim){a.add(b.toString().trim());b.setLength(0);closed=false;}
            else if(c=='"' && !closed && b.toString().trim().isEmpty()){b.setLength(0);quoted=true;}
            else if(c=='"'||(closed&&!Character.isWhitespace(c)))throw new Earthwork.Problem("file");
            else b.append(c);
        }
        if(quoted)throw new Earthwork.Problem("file");
        a.add(b.toString().trim());return a.toArray(new String[0]);
    }
    static void validateMapping(PointsImport p){
        for(int role:new int[]{PointsImport.EAST,PointsImport.NORTH,PointsImport.HEIGHT}){
            int n=0;for(int r:p.roles)if(r==role)n++;
            if(n!=1)throw new Earthwork.Problem("mapping");
        }
    }
    static Selection file(PointsImport p,boolean xyFeet,boolean zFeet){
        validateMapping(p);
        PointsImport.Result r=p.build(xyFeet?PointsImport.FOOT:1);
        Selection s=new Selection();s.skipped=r.skipped;s.total=Math.max(0,p.rows.size()-(p.header?1:0));
        for(Importer.Pt q:r.points){
            if(!q.hz){s.missing++;continue;}
            double z=q.z;
            if(xyFeet!=zFeet)z=xyFeet?z/PointsImport.FOOT:z*PointsImport.FOOT;
            if(!Double.isFinite(z)||!Double.isFinite(q.e)||!Double.isFinite(q.n)){s.skipped++;continue;}
            s.points.add(new Earthwork.Point(q.e,q.n,z));
        }
        return s;
    }
    static void sameReference(Selection a,Selection b){
        Set<String> refs=new HashSet<>(a.refs);refs.addAll(b.refs);
        if(refs.size()>1)throw new Earthwork.Problem("reference");
    }
}
