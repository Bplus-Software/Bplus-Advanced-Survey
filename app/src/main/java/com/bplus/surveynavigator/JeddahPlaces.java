// GPLv3-or-later. Dataset license: see data/jeddah/README.md.
package com.bplus.surveynavigator;

import android.content.res.AssetManager;
import org.json.JSONArray;
import org.osmdroid.util.BoundingBox;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

final class JeddahPlaces {
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");
    private static final Pattern DISTRICT = Pattern.compile("^حي\\s+");
    private static final Pattern ROAD = Pattern.compile("^(?:شارع|طريق)\\s+");
    private static final Pattern EN_TYPE = Pattern.compile("\\s+(?:street|road|district)$");
    private static final Pattern SEPARATORS = Pattern.compile("[^\\p{L}\\p{Nd}]+");
    private static String normalized(String s) {
        return MARKS.matcher(Normalizer.normalize(s,Normalizer.Form.NFKD)).replaceAll("").toLowerCase(Locale.ROOT).replace("ـ", "").replace('ى','ي').trim();
    }
    private static String key(String s, boolean street) {
        s = (street ? ROAD : DISTRICT).matcher(normalized(s)).replaceFirst("");
        s = EN_TYPE.matcher(s).replaceFirst("");
        if (s.endsWith("اء")) s = s.substring(0,s.length()-1);
        return SEPARATORS.matcher(s).replaceAll("");
    }
    private static final class Entry {
        String kind, ar, en; List<String> keys = new ArrayList<>(); double lat, lon; BoundingBox bounds;
        boolean road() { return "s".equals(kind); }
    }
    private ArrayList<Entry> entries;
    private synchronized List<Entry> index(AssetManager assets) throws Exception {
        if (entries != null) return entries;
        StringBuilder raw = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(assets.open("jeddah-osm.json"), StandardCharsets.UTF_8))) {
            char[] buf = new char[4096]; for (int n; (n=r.read(buf))!=-1;) raw.append(buf,0,n);
        }
        JSONArray all = new JSONArray(raw.toString()); ArrayList<Entry> result = new ArrayList<>(all.length());
        for (int i=0;i<all.length();i++) {
            JSONArray row = all.getJSONArray(i), names = row.getJSONArray(2); Entry e = new Entry(); e.kind = row.getString(0); e.ar = e.en = names.getString(0);
            boolean ar=false,en=false;
            for (int j=0;j<names.length();j++) for (String n : names.getString(j).split(";")) {
                e.keys.add(key(n,e.road()));
                if (n.matches(".*[\\u0600-\\u06ff].*")) { if (!ar) { e.ar=n; ar=true; } }
                else if (!en) { e.en=n; en=true; }
            }
            e.lat=row.getDouble(3); e.lon=row.getDouble(4);
            if(row.length()>5) { JSONArray b=row.getJSONArray(5); e.bounds=new BoundingBox(b.getDouble(2),b.getDouble(3),b.getDouble(0),b.getDouble(1)); }
            result.add(e);
        }
        entries = result;
        return result;
    }
    List<Places.R> search(AssetManager assets, String q, boolean arabic) throws Exception {
        String plain = normalized(q); boolean road=ROAD.matcher(plain).find() || plain.endsWith(" street") || plain.endsWith(" road");
        boolean district=DISTRICT.matcher(plain).find() || plain.endsWith(" district");
        String dk=key(q,false), rk=key(q,true);
        ArrayList<Entry> hits = new ArrayList<>();
        for (Entry e : index(assets)) {
            if ((road && !e.road()) || (district && e.road())) continue;
            String k=e.road()?rk:dk; if(k.length()<2) continue;
            if(e.keys.contains(k)) hits.add(e);
            else if(k.length()>=3 && e.keys.stream().anyMatch(s->s.startsWith(k))) hits.add(e);
        }
        hits.sort(java.util.Comparator.comparingInt(e -> (e.keys.contains(e.road()?rk:dk)?0:10) + ("D".equals(e.kind)?0:e.road()?2:1)));
        List<Places.R> found=new ArrayList<>();
        for (Entry e : hits) {
            String n = arabic ? e.ar : e.en;
            if (arabic && !e.road() && n.matches(".*[\\u0600-\\u06ff].*") && !n.startsWith("حي ")) n="حي "+n;
            boolean duplicate=false;
            for (Places.R shown:found) if (shown.name.equals(n) && ((shown.bbox!=null && e.lat>=shown.bbox.getLatSouth() && e.lat<=shown.bbox.getLatNorth() && e.lon>=shown.bbox.getLonWest() && e.lon<=shown.bbox.getLonEast()) || (e.road() && Math.hypot(e.lat-shown.lat,e.lon-shown.lon)<0.035))) {duplicate=true;break;}
            if (duplicate) continue;
            Places.R p=new Places.R(); p.name=n; p.lat=e.lat; p.lon=e.lon; p.bbox=e.bounds;
            p.context=arabic?(e.road()?"شارع، جدة، السعودية":"حي، جدة، السعودية"):(e.road()?"Street, Jeddah, Saudi Arabia":"District, Jeddah, Saudi Arabia");
            found.add(p); if(found.size()==5) break;
        }
        return found;
    }
}
