// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/** Per-geometry choices. The old mode is a read-only fallback on upgrade. */
final class ElementLabelChoices {
    enum Point {
        LEGACY, NAME, NAME_CODE, NAME_Z_CODE, HIDE, NAME_Z, HIDE_POINTS, CODE;
        boolean labelsVisible(){return this!=HIDE&&this!=HIDE_POINTS;}
        boolean pointsVisible(){return this!=HIDE_POINTS;}
        String title(Ui u) {
            switch(this){
                case LEGACY:return u.t("Current point settings", "إعدادات النقاط الحالية");
                case NAME_CODE:return u.t("Name and code", "الاسم والكود");
                case NAME_Z:return u.t("Name and elevation", "الاسم والمنسوب");
                case NAME_Z_CODE:return u.t("Name, elevation and code", "الاسم والمنسوب والكود");
                case CODE:return u.t("Code only","الكود فقط");
                case HIDE:return u.t("Point only","النقطة فقط");
                case HIDE_POINTS:return u.t("Hide points completely","إخفاء النقاط بالكامل");
                default:return ElementLabelMode.NAME.title(u);
            }
        }
        List<String> parts(Store.SPoint p,SharedPreferences prefs){
            if(this==LEGACY)return MapLabels.parts(p,prefs);
            List<String> out=new ArrayList<>(3);
            if(!labelsVisible())return out;
            String name=KmzPointLabels.shortName(p.name),code=KmzPointLabels.shortName(p.code);
            if(this==CODE){if(!code.isEmpty())out.add(code);return out;}   // the code alone (Basem, Dec 30)
            if(!name.isEmpty())out.add(name);
            if((this==NAME_Z||this==NAME_Z_CODE)&&p.hasZ&&Double.isFinite(p.z))out.add(NumberDisplay.decimal(p.z,NumberDisplay.places(prefs.getInt(NumberDisplay.ELEVATION,2),2)));
            if((this==NAME_CODE||this==NAME_Z_CODE)&&!code.isEmpty())out.add(code);
            return out;
        }
        String preview(KmzFeature.Source src,double altitude,int places){
            if(src==null||!labelsVisible())return "";
            List<String> out=new ArrayList<>(3);
            String name=KmzPointLabels.shortName(src.name);
            if(this==CODE){String code=KmzPointLabels.shortName(src.code());if(!code.isEmpty())out.add(code);return String.join("\n",out);}
            if(!name.isEmpty())out.add(name);
            if((this==NAME_Z||this==NAME_Z_CODE)&&Double.isFinite(altitude))out.add(NumberDisplay.decimal(altitude,places));
            if(this==NAME_CODE||this==NAME_Z_CODE){String code=KmzPointLabels.shortName(src.code());if(!code.isEmpty())out.add(code);}
            return String.join("\n",out);
        }
    }
    final Point points;
    final ElementLabelMode lines,polygons;
    enum Group { POINTS, LINES, POLYGONS }
    private ElementLabelChoices(Point p,ElementLabelMode l,ElementLabelMode a){points=p;lines=l;polygons=a;}
    private static String pref(String key,Group g){return key+"."+g.name();}
    private static <T extends Enum<T>> T read(SharedPreferences p,String key,T fallback,Class<T> type){
        try{return Enum.valueOf(type,p.getString(key,fallback.name()));}catch(IllegalArgumentException|ClassCastException e){return fallback;}
    }
    static ElementLabelChoices read(SharedPreferences p,String key){
        ElementLabelMode old=ElementLabelMode.read(p,key);
        boolean project=ElementLabelMode.PROJECT.equals(key),named=old.names();
        Point points=Point.HIDE;
        if(named){
            if(!project)points=Point.NAME;
            else if(MapLabels.num(p)&&!MapLabels.z(p))points=MapLabels.code(p)?Point.NAME_CODE:Point.NAME;
            else if(MapLabels.num(p)&&MapLabels.z(p))points=MapLabels.code(p)?Point.NAME_Z_CODE:Point.NAME_Z;
            else points=Point.LEGACY;
        }
        ElementLabelMode lines=old==ElementLabelMode.LENGTH?old:(named&&p.contains(key)?ElementLabelMode.NAME:ElementLabelMode.HIDE);
        ElementLabelMode polygons=p.contains(key)?old:ElementLabelMode.HIDE;
        return new ElementLabelChoices(read(p,pref(key,Group.POINTS),points,Point.class),
            read(p,pref(key,Group.LINES),lines,ElementLabelMode.class),read(p,pref(key,Group.POLYGONS),polygons,ElementLabelMode.class));
    }
    static void save(SharedPreferences p,String key,Group g,Enum<?> option){p.edit().putString(pref(key,g),option.name()).apply();}
    boolean allHidden(){return !points.labelsVisible()&&lines==ElementLabelMode.HIDE&&polygons==ElementLabelMode.HIDE;}
    boolean hasShapes(){return lines!=ElementLabelMode.HIDE||polygons!=ElementLabelMode.HIDE;}
    ElementLabelMode shape(boolean closed){return closed?polygons:lines;}
    String title(Ui ui,Group g){
        if(g==Group.POINTS)return points.title(ui);
        if(g==Group.POLYGONS&&polygons==ElementLabelMode.LENGTH)return ui.t("Perimeter","المحيط");
        return (g==Group.LINES?lines:polygons).title(ui);
    }
}
