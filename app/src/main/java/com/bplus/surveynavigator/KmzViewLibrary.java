// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.util.AtomicFile;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;

/** Local, no-backup preview geometry. Never holds provider URIs or project objects. */
final class KmzViewLibrary {
    private static final int OLD_MAGIC = 0x42564B31, GEOMETRY_MAGIC = 0x42564B32, MAGIC = 0x42564B33, MAX_ENTRIES = 50, MAX_VERTICES = 100_000;
    private static final long MAX_BYTES = 25_000_000L, MAX_ITEM = 4_000_000L;
    private final File dir;
    KmzViewLibrary(File privateDir) { dir = new File(privateDir,"kmz-views-v1"); }
    static final class Full extends IOException {}
    static final class Entry {
        final String key,name;
        final int points,lines;
        final boolean legacy,oldGeometry;
        Entry(String key,String name,int points,int lines,int format) {this.key=key;this.name=name;this.points=points;this.lines=lines;legacy=format!=MAGIC;oldGeometry=format==OLD_MAGIC;}
    }
    static final class Scene {
        final Entry info;
        final List<Importer.Pt> points;
        final List<Importer.Line> lines;
        final List<KmzFeature> features;
        Scene(Entry info,List<Importer.Pt> points,List<Importer.Line> lines,List<KmzFeature> features) {
            this.info=info;this.points=points;this.lines=lines;this.features=features;
            for(KmzFeature feature:features)feature.measure(lines);
        }
    }
    static Scene transientScene(String name,List<Importer.Pt> points,List<Importer.Line> lines,List<KmzFeature> features,int pointCount,int lineCount){
        return new Scene(new Entry("",label(name),pointCount,lineCount,MAGIC),points,lines,features);
    }
    static boolean valid(double x,double y) {return Double.isFinite(x)&&Double.isFinite(y)&&Math.abs(x)<=180&&Math.abs(y)<=90;}
    static String label(String value) {
        if(value==null)return "";
        StringBuilder b=new StringBuilder();
        for(int i=0;i<value.length()&&b.length()<180;) {
            int cp=value.codePointAt(i);i+=Character.charCount(cp);
            if(!Character.isISOControl(cp)&&Character.getType(cp)!=Character.FORMAT)b.appendCodePoint(cp);
        }
        return b.toString().trim();
    }
    private File file(String key) throws IOException {
        if(key==null||!key.matches("[0-9a-f]{64}"))throw new IOException("Bad preview identifier");
        return new File(dir,key+".view");
    }
    private File[] files() {
        File[] f=dir.listFiles((parent,name)->name.matches("[0-9a-f]{64}\\.view"));return f==null?new File[0]:f;
    }
    private static String key(File f){return f.getName().substring(0,64);}
    private static Entry header(DataInputStream in,String key) throws IOException {
        int magic=in.readInt();if(magic!=MAGIC&&magic!=GEOMETRY_MAGIC&&magic!=OLD_MAGIC)throw new IOException("Invalid preview");
        String name=in.readUTF();int points=in.readInt(),lines=in.readInt();
        if(points<0||lines<0||points>MAX_VERTICES||lines>MAX_VERTICES)throw new IOException("Invalid preview");
        return new Entry(key,name,points,lines,magic);
    }
    synchronized List<Entry> list() {
        List<Entry> out=new ArrayList<>();File[] all=files();
        Arrays.sort(all,Comparator.comparingLong(File::lastModified).reversed().thenComparing(File::getName));
        for(File f:all)if(f.length()<=MAX_ITEM){
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(new AtomicFile(f).openRead()))){out.add(header(in,key(f)));}
            catch(IOException ignored){}
        }
        return out;
    }
    synchronized Scene save(String name,Importer.Result input) throws IOException {
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create view folder");
        name=label(name);if(name.isEmpty())name="KMZ";
        List<Importer.Pt> points=new ArrayList<>(); List<Importer.Line> lines=new ArrayList<>();int vertices=0;
        for(Importer.Pt p:input.points)if(valid(p.e,p.n)){
            if(++vertices>MAX_VERTICES)throw new Full();
            points.add(new Importer.Pt(label(p.name),p.e,p.n,0));
        }
        for(Importer.Line l:input.lines){
            if(l.pts.size()<2||!l.pts.stream().allMatch(p->p.length>=2&&valid(p[0],p[1])))continue;
            if(l.pts.size()>MAX_VERTICES-vertices)throw new Full();vertices+=l.pts.size();
            Importer.Line line=new Importer.Line();line.closed=l.closed;
            for(double[] p:l.pts)line.pts.add(new double[]{p[0],p[1]});
            lines.add(line);
        }
        if(vertices==0)throw new IOException("Nothing to view");
        List<KmzFeature> features=input.kmzFeatures;
        if(!features.isEmpty()&&(points.size()!=input.points.size()||lines.size()!=input.lines.size()))throw new IOException("Invalid KMZ geometry");
        int format=features.isEmpty()?GEOMETRY_MAGIC:MAGIC;
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(buffer)){
            out.writeInt(format);out.writeUTF(name);out.writeInt(points.size());out.writeInt(lines.size());
            for(Importer.Pt p:points){out.writeUTF(p.name);out.writeDouble(p.e);out.writeDouble(p.n);if(buffer.size()>MAX_ITEM)throw new Full();}
            for(Importer.Line l:lines){out.writeBoolean(l.closed);out.writeInt(l.pts.size());for(double[] p:l.pts){out.writeDouble(p[0]);out.writeDouble(p[1]);}}
            if(format==MAGIC)writeFeatures(out,buffer,features);
        }
        byte[] bytes=buffer.toByteArray();if(bytes.length>MAX_ITEM)throw new Full();
        String key;
        try {StringBuilder hash=new StringBuilder();for(byte x:MessageDigest.getInstance("SHA-256").digest(bytes))hash.append(String.format(Locale.ROOT,"%02x",x&255));key=hash.toString();}
        catch(java.security.NoSuchAlgorithmException impossible){throw new IOException(impossible);}
        File target=file(key);File[] current=files();long used=0;for(File f:current)if(!f.equals(target))used+=f.length();
        if((!target.isFile()&&current.length>=MAX_ENTRIES)||used+bytes.length>MAX_BYTES)throw new Full();
        AtomicFile atomic=new AtomicFile(target); FileOutputStream out=atomic.startWrite();
        try{out.write(bytes);atomic.finishWrite(out);}catch(IOException e){atomic.failWrite(out);throw e;}
        return new Scene(new Entry(key,name,points.size(),lines.size(),format),points,lines,features);
    }
    synchronized Scene read(String key) throws IOException {
        File f=file(key);if(f.length()>MAX_ITEM)throw new IOException("Invalid preview");
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new AtomicFile(f).openRead()))){
            Entry head=header(in,key);List<Importer.Pt> points=new ArrayList<>();List<Importer.Line> lines=new ArrayList<>();
            int n=head.points;
            for(int i=0;i<head.points;i++){String s=in.readUTF();double x=in.readDouble(),y=in.readDouble();if(!valid(x,y))throw new IOException("Invalid preview");points.add(new Importer.Pt(s,x,y,0));}
            for(int i=0;i<head.lines;i++){
                Importer.Line l=new Importer.Line();l.closed=in.readBoolean();int count=in.readInt();
                if(count<2||count>MAX_VERTICES-n)throw new IOException("Invalid preview");n+=count;
                for(int j=0;j<count;j++){double x=in.readDouble(),y=in.readDouble();if(!valid(x,y))throw new IOException("Invalid preview");l.pts.add(new double[]{x,y});}
                lines.add(l);
            }
            List<KmzFeature> features=head.legacy?Collections.emptyList():readFeatures(in,points.size(),lines.size());
            if(n==0||in.read()!=-1)throw new IOException("Invalid preview");
            return new Scene(head,points,lines,features);
        }
    }
    private static void writeText(DataOutputStream out,String s)throws IOException{
        byte[] bytes=s.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        out.writeInt(bytes.length);out.write(bytes);
    }
    private static String readText(DataInputStream in)throws IOException{
        int n=in.readInt();if(n<0||n>in.available()||n>MAX_ITEM)throw new IOException("Invalid preview text");
        byte[] b=new byte[n];in.readFully(b);return new String(b,java.nio.charset.StandardCharsets.UTF_8);
    }
    private static void writeFeatures(DataOutputStream out,ByteArrayOutputStream buf,List<KmzFeature> features)throws IOException{
        Map<KmzFeature.Source,Integer> ids=new IdentityHashMap<>();List<KmzFeature.Source> sources=new ArrayList<>();
        for(KmzFeature f:features)if(!ids.containsKey(f.source)){ids.put(f.source,ids.size());sources.add(f.source);}
        out.writeInt(sources.size());
        for(KmzFeature.Source s:sources){
            out.writeBoolean(s.name!=null);if(s.name!=null)writeText(out,s.name);
            out.writeInt(s.fields.size());for(KmzFeature.Field f:s.fields){writeText(out,f.key);writeText(out,f.title);writeText(out,f.value);if(buf.size()>MAX_ITEM)throw new Full();}
        }
        out.writeInt(features.size());
        for(KmzFeature f:features){
            out.writeByte(f.type.ordinal());out.writeInt(ids.get(f.source));out.writeInt(f.start);out.writeInt(f.count);out.writeBoolean(f.complete);
            if(f.type==KmzFeature.Type.POINT){out.writeDouble(f.altitude);writeText(out,f.altitudeMode);}
            if(buf.size()>MAX_ITEM)throw new Full();
        }
    }
    private static List<KmzFeature> readFeatures(DataInputStream in,int points,int lines)throws IOException{
        int size=in.readInt();if(size<1||size>points+lines)throw new IOException("Invalid source count");
        List<KmzFeature.Source> sources=new ArrayList<>();
        for(int i=0;i<size;i++){
            KmzFeature.Source s=new KmzFeature.Source();if(in.readBoolean())s.name=readText(in);
            int fields=in.readInt();if(fields<0||fields>in.available()/12)throw new IOException("Invalid field count");
            for(int j=0;j<fields;j++)s.fields.add(new KmzFeature.Field(readText(in),readText(in),readText(in)));sources.add(s);
        }
        int count=in.readInt();if(count<size||count>points+lines)throw new IOException("Invalid feature count");
        List<KmzFeature> features=new ArrayList<>();boolean[] usedPoints=new boolean[points],usedLines=new boolean[lines];int remaining=points+lines;
        KmzFeature.Type[] types=KmzFeature.Type.values();
        for(int i=0;i<count;i++){
            int t=in.readUnsignedByte(),id=in.readInt(),start=in.readInt(),n=in.readInt();boolean complete=in.readBoolean();
            if(t>=types.length||id<0||id>=size||start<0||n<1)throw new IOException("Invalid feature");
            KmzFeature.Type type=types[t];boolean point=type==KmzFeature.Type.POINT;boolean[] used=point?usedPoints:usedLines;
            if(n>used.length-start||(type!=KmzFeature.Type.POLYGON&&n!=1))throw new IOException("Invalid feature geometry");
            for(int j=start;j<start+n;j++){if(used[j])throw new IOException("Duplicate feature geometry");used[j]=true;remaining--;}
            features.add(new KmzFeature(type,sources.get(id),start,n,complete,point?in.readDouble():Double.NaN,point?readText(in):""));
        }
        if(remaining!=0)throw new IOException("Missing feature geometry");return features;
    }
    synchronized void remove(String key) throws IOException {
        File f=file(key);new AtomicFile(f).delete();if(f.exists())throw new IOException("Could not remove preview");
    }
}
