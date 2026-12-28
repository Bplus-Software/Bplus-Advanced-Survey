// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.view.*;
import android.widget.*;
import java.util.Locale;

/** Read-only display; KML values are plain text, never HTML or links. */
final class KmzPropertiesCard extends LinearLayout {
    private static final int PAGE=24;
    private final Ui ui;
    private final TextView title,subtitle;
    private final ScrollView scroll;
    private final LinearLayout body;
    private final KmzViewLibrary.Scene scene;
    private final CadPreviewData drawing;
    private KmzFeature selected;
    private int page,maxHeight;
    private final int accent;
    KmzPropertiesCard(MainActivity a,KmzViewLibrary.Scene scene,CadPreviewData drawing,Runnable dismiss){
        super(a);ui=a.ui;this.scene=scene;this.drawing=drawing;accent=ui.dark?0xffacd6f5:ui.primary;
        setTag("kmz-properties-card");setOrientation(VERTICAL);setClickable(true);setBackground(ui.round(ui.card|0xff000000,14));setElevation(ui.dp(6));
        setPadding(ui.dp(14),ui.dp(5),ui.dp(14),ui.dp(10));
        LinearLayout header=ui.hbox();header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout text=ui.vbox();
        title=ui.label("",19,ui.text,true);subtitle=ui.label("",12,accent,false);
        text.addView(title);text.addView(subtitle);header.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        TextView x=ui.label("×",24,accent,true);x.setGravity(Gravity.CENTER);x.setContentDescription(t("Close properties","إغلاق الخصائص"));x.setOnClickListener(v->dismiss.run());
        header.addView(x,new LinearLayout.LayoutParams(ui.dp(48),ui.dp(48)));addView(header,ui.lp(-1,-2,0,0,0,5));
        scroll=new ScrollView(a);scroll.setFillViewport(false);body=ui.vbox();body.setPadding(0,0,ui.dp(10),0);scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        addView(scroll,new LinearLayout.LayoutParams(-1,-2));
        setVisibility(GONE);
    }
    void capHeight(int height){if(height>0&&height!=maxHeight){maxHeight=height;requestLayout();}}
    @Override protected void onMeasure(int width,int height){
        if(maxHeight>0)height=MeasureSpec.makeMeasureSpec(Math.min(maxHeight,MeasureSpec.getSize(height)),MeasureSpec.AT_MOST);
        super.onMeasure(width,height);
    }
    void show(KmzFeature feature){
        selected=feature;page=0;
        if(feature==null){setVisibility(GONE);return;}
        switch(feature.type){
            case POINT:title.setText(isAnnotation(feature)?t("Drawing text","نص الرسم"):t("Point properties","خصائص النقطة"));break;
            case LINE:
            case OUTLINE:
                if(drawing!=null&&drawing.blocks.contains(feature)){title.setText(t("Block properties","خصائص الكتلة"));break;}
                title.setText(feature.closedLine?t("Closed line properties","خصائص الخط المغلق"):
                    feature.type==KmzFeature.Type.OUTLINE?t("Boundary properties","خصائص الحدّ"):t("Line properties","خصائص الخط"));break;
            default:title.setText(t("Boundary properties","خصائص الحدّ"));
        }
        subtitle.setText(t("View only","عرض فقط"));
        render();setVisibility(VISIBLE);
    }
    private String t(String en,String ar){return ui.t(en,ar);}
    private boolean isAnnotation(KmzFeature f){return drawing!=null&&drawing.annotations.containsKey(f);}
    private void heading(String en,String ar){body.addView(ui.label(t(en,ar),15,accent,true),ui.lp(-1,-2,0,9,0,4));}
    private void note(String en,String ar){body.addView(ui.label(t(en,ar),12,ui.sub,false),ui.lp(-1,-2,0,7,0,3));}
    private String unavailable(){return t("Not available","غير متوفر");}
    private void row(String label,String value,boolean number){
        LinearLayout r=ui.hbox();r.setGravity(Gravity.TOP);
        TextView key=ui.label(label,13,ui.sub,false),v=ui.label(value,14,ui.text,true);
        v.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_END);v.setTextDirection(number?View.TEXT_DIRECTION_LTR:View.TEXT_DIRECTION_FIRST_STRONG);
        r.addView(key,new LinearLayout.LayoutParams(0,-2,1));
        View gap=new View(getContext());r.addView(gap,new LinearLayout.LayoutParams(ui.dp(10),1));
        r.addView(v,new LinearLayout.LayoutParams(0,-2,1));
        body.addView(r,ui.lp(-1,-2,0,5,0,5));
        View line=new View(getContext());line.setBackgroundColor(ui.chip);body.addView(line,new LinearLayout.LayoutParams(-1,ui.dp(1)));
    }
    private void render(){
        if(selected==null)return;
        KmzFeature f=selected;body.removeAllViews();
        if(f.source!=null){
            heading("Original file data","بيانات الملف الأصلية");
            if(isAnnotation(f))row(t("Original text","النص الأصلي"),drawing.annotations.get(f),false);
            else if(drawing!=null&&f.type==KmzFeature.Type.POINT&&f.source.name!=null)
                row(t("Name from nearby drawing text","الاسم من نص الرسم المجاور"),f.source.name,false);
            else row(t("Original name","الاسم الأصلي"),f.source.name==null?unavailable():f.source.name,false);
            if(f.type==KmzFeature.Type.POINT&&!isAnnotation(f)){
                String zLabel=drawing!=null&&drawing.convertedFeet?t("Elevation converted to metres","المنسوب محوّل إلى متر"):t("Altitude in file","المنسوب في الملف");
                row(zLabel,Double.isFinite(f.altitude)?Double.toString(f.altitude)+" m":unavailable(),Double.isFinite(f.altitude));
                if(drawing==null&&(Double.isFinite(f.altitude)||!f.altitudeMode.isEmpty()))row(t("Altitude reference","مرجع المنسوب"),altitudeReference(f.altitudeMode),false);
            }
            int total=f.source.fields.size();
            for(int i=page*PAGE;i<Math.min(total,(page+1)*PAGE);i++){
                KmzFeature.Field item=f.source.fields.get(i);
                String key=item.key.isEmpty()?t("Unnamed attribute","خاصية بلا اسم"):item.key;
                if(!item.title.isEmpty()&&!item.title.equals(item.key))key=item.title+" ("+key+")";
                if(drawing!=null){
                    switch(key){case "code":key=t("Code","الرمز");break;case "Layer":key=t("Layer","الطبقة");break;
                    case "Linetype":key=t("Linetype","نوع الخط");break;case "Hatch pattern":key=t("Hatch pattern","نمط التهشير");break;}
                }
                row(key,item.value,false);
            }
            if(total>PAGE){
                LinearLayout nav=ui.hbox();Button previous=ui.button(t("Previous","السابق"),false),next=ui.button(t("Next","التالي"),false);
                previous.setEnabled(page>0);next.setEnabled((page+1)*PAGE<total);
                previous.setOnClickListener(v->{page--;render();});next.setOnClickListener(v->{page++;render();});
                nav.addView(previous,new LinearLayout.LayoutParams(0,-2,1));nav.addView(next,new LinearLayout.LayoutParams(0,-2,1));body.addView(nav);
                body.addView(ui.label(t("Attributes · ","الخصائص · ")+(page+1)+" / "+((total+PAGE-1)/PAGE),12,ui.sub,false));
            }
        }else note("Open the original KMZ again to see its original names, attributes and geometry measurements.","افتح ملف KMZ الأصلي مجددًا لعرض الأسماء والخصائص والقياسات.");
        double[] en=drawing==null?null:drawing.drawingCoordinates.get(f);
        if(en!=null&&!drawing.crs.geographic){
            heading("Drawing coordinates · metres","إحداثيات الرسم · متر");
            row(t("Coordinate system","نظام الإحداثيات"),drawing.crs.key,false);
            row(t("Easting","الإحداثي الشرقي"),stored(en[0])+" m",true);
            row(t("Northing","الإحداثي الشمالي"),stored(en[1])+" m",true);
        }
        if(f.type==KmzFeature.Type.POINT){
            Importer.Pt p=scene.points.get(f.start);
            // A drawing whose coordinate system the app does not recognise is read as geographic numbers,
            // so a WGS84 position for it would be a guess: show the file's own numbers and offer no directions.
            boolean trusted=drawing==null?KmzViewLibrary.valid(p.e,p.n):drawing.directionsTrusted.contains(f);
            if(trusted){
                if(drawing==null)heading("Source coordinates · WGS 84","إحداثيات المصدر · WGS 84");
                else heading("Map coordinates · WGS 84","إحداثيات الخريطة · WGS 84");
                row(t("Latitude","خط العرض"),coord(p.n,7)+"°",true);
                row(t("Longitude","خط الطول"),coord(p.e,7)+"°",true);
                Button directions=ui.button(t("Directions in Google Maps","الاتجاهات في خرائط Google"),false);
                directions.setTag("kmz-point-directions");
                directions.setOnClickListener(v->openDirections(p.n,p.e));
                body.addView(directions,ui.lp(-1,-2,0,10,0,4));
            }else{
                heading("Original coordinates · not verified","الإحداثيات الأصلية · غير موثّقة");
                String key=drawing==null?null:drawing.drawing.crsKey();
                row(t("Coordinate system","نظام الإحداثيات"),key==null||key.trim().isEmpty()?t("Not specified","غير محدد"):key,false);
                double[] stored=drawing==null?null:drawing.drawingCoordinates.get(f);
                if(stored!=null){
                    row(t("Easting","الإحداثي الشرقي"),stored(stored[0]),true);
                    row(t("Northing","الإحداثي الشمالي"),stored(stored[1]),true);
                }
                note("The numbers stored in the file, as the file records them. The app cannot verify their coordinate system, so this card shows no map coordinates and offers no directions.","الأرقام كما وردت في الملف. لا يمكن التحقق من نظام إحداثياتها، لذلك لا تعرض هذه البطاقة إحداثيات الخريطة ولا الاتجاهات.");
            }
        }else if(drawing!=null&&drawing.blocks.contains(f)){
            note("The placement is read only. Length and area are not combined across block members.","موضع الكتلة للعرض فقط. لا يُجمع الطول أو المساحة لعناصر الكتلة.");
        }else if(f.source!=null){
            boolean estimate=drawing!=null&&drawing.sampled.contains(f);
            if(estimate)heading("Estimated measurements","قياسات تقديرية");else heading("Survey measurements","قياسات Survey");
            if(f.type==KmzFeature.Type.POLYGON){
                row(t("Horizontal area","المساحة الأفقية"),measure(f.area,"m²"),Double.isFinite(f.area));
                row(t("Horizontal perimeter","المحيط الأفقي"),measure(f.length,"m"),Double.isFinite(f.length));
                if(Double.isFinite(f.area)&&f.count>1)note("WGS 84. Holes are subtracted from the area; perimeter includes their edges.","بنظام WGS 84. تُطرح الفتحات من المساحة وتُحتسب حدودها ضمن المحيط.");
                else if(Double.isFinite(f.area))note("Calculated from the boundary on WGS 84.","حُسبت من الحدود بنظام WGS 84.");
                else note("The polygon geometry could not be validated for measurement.","تعذر التحقق من هندسة المضلع لإجراء القياس.");
            }else if(f.closedLine&&Double.isFinite(f.area)){
                row(t("Horizontal perimeter","المحيط الأفقي"),measure(f.length,"m"),true);
                row(t("Horizontal area","المساحة الأفقية"),measure(f.area,"m²"),true);
                note("Area calculated from the vertices of the closed line on WGS 84.","حُسبت المساحة من رؤوس الخط المغلق بنظام WGS 84.");
            }else{
                row(t("Horizontal length","الطول الأفقي"),measure(f.length,"m"),Double.isFinite(f.length));
                if(f.closedLine)note("The closed line could not be validated for measuring area.","تعذر التحقق من هندسة الخط المغلق لحساب مساحته.");
                else note("An open line has no calculated area.","الخط مفتوح، لذلك لا تُحسب له مساحة.");
            }
        }
        if(drawing!=null&&drawing.sampled.contains(f))note("Curve measurements are estimates from sampled vertices.","قياسات المنحنى تقديرية من نقاط مأخوذة على مساره.");
        if(f.source!=null)note("Names and attributes are displayed as written in the file. They are not calculated measurements.","تظهر الأسماء والخصائص كما وردت في الملف، ولا تُعدّ قياسات محسوبة.");
        scroll.scrollTo(0,0);scroll.post(()->scroll.scrollTo(0,0));
    }
    private void openDirections(double latitude,double longitude){
        String url="https://www.google.com/maps/dir/?api=1&destination="+String.format(Locale.US,"%.6f",latitude)+","+String.format(Locale.US,"%.6f",longitude);
        try{ui.ctx.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse(url)));}
        catch(android.content.ActivityNotFoundException ex){Toast.makeText(ui.ctx,t("No app can open Google Maps","لا يوجد تطبيق يفتح خرائط Google"),Toast.LENGTH_LONG).show();}
    }
    /** Coordinates shown with a fixed, readable precision instead of a full double. */
    private static String coord(double value,int decimals){return String.format(Locale.US,"%."+decimals+"f",value);}
    /** A value as it stands, up to six decimals with the trailing zeros removed, so a file's own numbers keep their digits. */
    private static String stored(double value){
        String s=String.format(Locale.US,"%.6f",value);
        while(s.contains(".")&&s.endsWith("0"))s=s.substring(0,s.length()-1);
        if(s.endsWith("."))s=s.substring(0,s.length()-1);
        return s;
    }
    private String measure(double value,String unit){return Double.isFinite(value)?String.format(Locale.US,"%,.2f %s",value,unit):unavailable();}
    private String altitudeReference(String mode){
        switch(mode){
            case "":return t("Not specified (KML defaults to ground-clamped)","غير محدد (افتراضيًا تُثبّت النقطة على سطح الأرض)");
            case "absolute":return t("Absolute altitude (KML)","منسوب مطلق (KML)");
            case "relativeToGround":return t("Relative to ground","نسبي إلى سطح الأرض");
            case "clampToGround":return t("Clamped to ground","مثبّت على سطح الأرض");
            case "relativeToSeaFloor":return t("Relative to sea floor","نسبي إلى قاع البحر");
            case "clampToSeaFloor":return t("Clamped to sea floor","مثبّت على قاع البحر");
            default:return mode;
        }
    }
}
