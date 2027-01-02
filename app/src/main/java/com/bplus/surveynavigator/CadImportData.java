// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import java.util.*;

/** Common conversion from a parsed document into either the current or a detached project model. */
final class CadImportData {
    private CadImportData() {}
    static final class Counts {
        int points, lines, texts, bad, replaced;
    }

    /** Copies hatch fields from an imported line to a stored line; definition base points shift by (ox,oy). */
    private static void copyHatch(Importer.Line from, Store.SLine to, double ox, double oy) {
        if (!"H".equals(from.kind)) return;
        to.hatchSolid = from.hatchSolid; to.hatchPattern = from.hatchPattern == null ? "" : from.hatchPattern;
        to.hatchAngle = from.hatchAngle; to.hatchScale = from.hatchScale;
        for (java.util.List<double[]> ring : from.islands) {
            java.util.List<double[]> r2 = new java.util.ArrayList<>();
            for (double[] v : ring) r2.add(new double[]{v[0] - ox, v[1] - oy});
            to.islands.add(r2);
        }
        for (double[] row : from.hatchDefs) { double[] r2 = row.clone(); r2[1] -= ox; r2[2] -= oy; to.hatchDefs.add(r2); }
    }


    private static void adoptLayerStyles(Store store, Importer.Result r) {
        for (Map.Entry<String, Importer.LayerSt> en : r.layerStyles.entrySet()) {
            Store.SLayer d = store.layerDef(en.getKey());
            if (d != null) continue;   // an existing project layer keeps its settings
            d = store.layerDefOrAdd(en.getKey());
            Importer.LayerSt ls = en.getValue(); if (ls.ltype != null) d.ltype = ls.ltype; d.weight = ls.weight;
        }
    }

    /** Choose DWG content without changing the parsed source. Scale all file-space coordinates once. */
    static Importer.Result dwgSelection(Importer.Result src, Set<String> layers, double f) {
        Importer.Result dst = new Importer.Result(); dst.skipped = src.skipped;
        for (Importer.Pt p : src.points) if(picked(layers,p.layer)) {
            Importer.Pt q = new Importer.Pt(p.name,p.e*f,p.n*f,p.z*f).hasZ(p.hz);q.layer=p.layer;q.code=p.code;q.cadNameFromDrawingText=p.cadNameFromDrawingText;q.pdId=p.pdId;dst.points.add(q);
        }
        for (Importer.Line l : src.lines) if(picked(layers,l.layer)) dst.lines.add(dwgLine(l,f));
        for (Importer.Txt t : src.texts) if(picked(layers,t.layer)) {
            Importer.Txt q=new Importer.Txt();q.e=t.e*f;q.n=t.n*f;q.h=t.h*f;q.layer=t.layer;q.text=t.text;q.color=t.color;q.colorRgb=t.colorRgb;dst.texts.add(q);
        }
        for (Importer.Ins i : src.inserts) if(picked(layers,i.layer)) dst.inserts.add(dwgInsert(i,f));
        // Block visibility follows the insertion layer. Member geometry retains its layers and styles.
        if(!dst.inserts.isEmpty()) for(Importer.Block b : src.blocks) {
            Importer.Block q=new Importer.Block();q.name=b.name;q.baseRelative=b.baseRelative;q.bx=b.bx*f;q.by=b.by*f;
            for(Importer.Line l : b.lines)q.lines.add(dwgLine(l,f));
            for(Importer.Ins i : b.inserts)q.inserts.add(dwgInsert(i,f));dst.blocks.add(q);
        }
        if(layers==null)dst.layouts.addAll(src.layouts);
        for(Map.Entry<String,Importer.LayerSt> e : src.layerStyles.entrySet())if(picked(layers,e.getKey())||!dst.blocks.isEmpty())dst.layerStyles.put(e.getKey(),e.getValue());
        return dst;
    }

    private static boolean picked(Set<String> layers,String layer){return layers==null||layers.contains(layer);}
    private static Importer.Ins dwgInsert(Importer.Ins i,double f){
        Importer.Ins q=new Importer.Ins();q.name=i.name;q.layer=i.layer;q.x=i.x*f;q.y=i.y*f;q.sx=i.sx;q.sy=i.sy;q.rot=i.rot;
        q.nr=i.nr;q.nc=i.nc;q.cs=i.cs*f;q.rs=i.rs*f;return q;
    }
    private static Importer.Line dwgLine(Importer.Line l,double f){
        if(f==1)return l;   // the same object keeps its pdId with it
        Importer.Line q=new Importer.Line();q.layer=l.layer;q.closed=l.closed;q.sourceName=l.sourceName;q.sourceBoundary=l.sourceBoundary;
        q.kind=l.kind;q.param="C".equals(l.kind)?l.param*f:l.param;q.ltype=l.ltype;q.weight=l.weight;q.color=l.color;q.colorRgb=l.colorRgb;
        q.hatchSolid=l.hatchSolid;q.hatchPattern=l.hatchPattern;q.hatchAngle=l.hatchAngle;q.hatchScale=l.hatchScale*f;q.pdId=l.pdId;
        for(double[] pt:l.pts)q.pts.add(scaledVertex(pt,f));
        for(List<double[]> ring:l.islands){List<double[]> rr=new ArrayList<>();for(double[] pt:ring)rr.add(scaledVertex(pt,f));q.islands.add(rr);}
        for(double[] def:l.hatchDefs)q.hatchDefs.add(def.clone()); // renderer applies hatchScale
        return q;
    }
    private static double[] scaledVertex(double[] p,double f){return p.length==2?new double[]{p[0]*f,p[1]*f}:new double[]{p[0]*f,p[1]*f,p[2]*f};}

    static Counts populate(Store store, Importer.Result r, String name, Set<String> layers, Crs crs, boolean replace) {
        int np = 0, nl = 0, bad = 0, nt = 0, replaced = 0;
        for (Importer.Txt x : r.texts) {
            if (layers != null && !layers.contains(x.layer)) continue;
            Store.SText t = new Store.SText(); t.crs = crs.key; t.e = x.e; t.n = x.n; t.h = x.h; t.text = x.text; t.layer = x.layer == null || x.layer.isEmpty() ? "TEXT" : x.layer; t.color = x.color; t.colorRgb = x.colorRgb;
            double[] ll = t.latLon(); if (Double.isNaN(ll[0]) || Math.abs(ll[0]) > 90) { bad++; continue; }
            store.texts.add(t); nt++;
        }
        List<Store.SPoint> validPoints = new ArrayList<>();
        for (Importer.Pt p : r.points) {
            if (layers != null && !layers.contains(p.layer)) continue;
            Store.SPoint s = new Store.SPoint(); s.name = p.name; s.e = p.e; s.n = p.n; s.z = p.z; s.hasZ = p.hz; s.crs = crs.key; s.layer = p.layer == null || p.layer.equals("0") ? "" : p.layer; s.code = p.code == null ? "" : p.code; s.zs = "file"; s.cadNameFromDrawingText=p.cadNameFromDrawingText; s.pdId = p.pdId;   // keeps the SurPad row it came from (Jan 2)
            double[] ll = s.latLon();
            if (!Double.isFinite(ll[0]) || !Double.isFinite(ll[1]) || Math.abs(ll[0]) > 90 || Math.abs(ll[1]) > 180) { bad++; continue; }
            validPoints.add(s);
        }
        if (replace) {
            Set<Integer> nums = ImportDup.existingNums(validPoints);
            for (int i = store.points.size() - 1; i >= 0; i--) {
                String pointName = store.points.get(i).name;
                if (ImportDup.isNum(pointName) && nums.contains(Integer.parseInt(pointName))) { store.points.remove(i); replaced++; }
            }
        }
        store.points.addAll(validPoints); np = validPoints.size();
        if (!r.layouts.isEmpty()) {
            store.layouts.clear();
            for (Importer.Layout lo : r.layouts) { Store.SLayout sl = new Store.SLayout(); sl.name = lo.name; sl.paperW = lo.paperW; sl.paperH = lo.paperH; sl.paperName = lo.paperName == null ? "" : lo.paperName; store.layouts.add(sl); }
        }
        adoptLayerStyles(store, r);
        for (Importer.Block b : r.blocks) {   // block definitions: member coordinates relative to the base point (approved Dec 9)
            Store.SBlk bk = new Store.SBlk(b.name);
            double obx = b.baseRelative ? 0 : b.bx, oby = b.baseRelative ? 0 : b.by;
            for (Importer.Line ml : b.lines) {
                Store.SLine sl = new Store.SLine(); sl.crs = crs.key; sl.layer = ml.layer; sl.closed = ml.closed; sl.color = ml.color; sl.colorRgb = ml.colorRgb;
                sl.kind = ml.kind == null ? "" : ml.kind; sl.param = ml.param; sl.ltype = ml.ltype == null ? "" : ml.ltype; sl.weight = ml.weight;
                for (double[] d : ml.pts) sl.pts.add(d.length > 2 ? new double[]{d[0] - obx, d[1] - oby, d[2]} : new double[]{d[0] - obx, d[1] - oby});
                copyHatch(ml, sl, obx, oby);
                bk.members.add(sl);
            }
            for (Importer.Ins ni : b.inserts) {   // nested inserts stay base-relative
                Store.SIns ins = new Store.SIns(); ins.name = ni.name; ins.crs = ""; ins.e = ni.x - obx; ins.n = ni.y - oby; ins.sx = ni.sx; ins.sy = ni.sy; ins.rot = ni.rot;
                bk.inserts.add(ins);
            }
            store.blocks.add(bk);
        }
        for (Importer.Ins i2 : r.inserts) {   // INSERT placements from the file; MINSERT grids expand (approved Dec 9)
            double ca = Math.cos(Math.toRadians(i2.rot)), sa = Math.sin(Math.toRadians(i2.rot));
            for (int row = 0; row < i2.nr; row++) for (int col = 0; col < i2.nc; col++) {
                double gx = col * i2.cs, gy = row * i2.rs;
                Store.SIns ins = new Store.SIns(); ins.name = i2.name; ins.crs = crs.key;
                ins.e = i2.x + gx * ca - gy * sa; ins.n = i2.y + gx * sa + gy * ca;
                ins.sx = i2.sx; ins.sy = i2.sy; ins.rot = i2.rot;
                store.inserts.add(ins);
            }
        }
        for (Importer.Line l : r.lines) {
            if (layers != null && !layers.contains(l.layer)) continue;
            if (l.pts.isEmpty()) { bad++; continue; }
            Store.SLine s = new Store.SLine(); s.crs = crs.key; s.layer = l.layer; s.closed = l.closed; s.pts = l.pts; s.color = l.color; s.colorRgb = l.colorRgb; s.pdId = l.pdId; s.kind = l.kind == null ? "" : l.kind; s.param = l.param; s.ltype = l.ltype == null ? "" : l.ltype; s.weight = l.weight;
            s.sourceName=l.sourceName;s.sourceBoundary=l.sourceBoundary;
            copyHatch(l, s, 0, 0);
            double[] ll = crs.toLatLon(l.pts.get(0)[0], l.pts.get(0)[1]);
            if (Double.isNaN(ll[0]) || Math.abs(ll[0]) > 90) { bad++; continue; }
            store.lines.add(s); nl++;
        }
        if (layers == null && !r.originalUri.isEmpty() && np + nl + nt + r.inserts.size() > 0) {
            store.srcUri = r.originalUri;
            store.srcName = name;
        }
        Counts result = new Counts();
        result.points=np; result.lines=nl; result.texts=nt; result.bad=bad; result.replaced=replaced;
        return result;
    }
}
