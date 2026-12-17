// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.graphics.*;
import android.text.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.zip.DeflaterOutputStream;

/** One A4 page. Android shapes the text, then a lossless 216 dpi image embeds the page in PDF. */
final class EarthworkPdf {
    private static final int W=595,H=842,SCALE=3,M=38,CW=W-2*M;
    private static final int INK=0xff182a3a,SUB=0xff45596b,LINE=0xffd6e0ea,BLUE=0xff285e91,CUT=0xff93421d,FILL=0xff195787;
    static final class Report {
        final boolean ar,oneLevel;
        final String project,base,comparison,crs,ref;
        final double cut,fill,area,grid;
        final int digits;
        Report(boolean ar,String project,String base,String cmp,String crs,String ref,boolean oneLevel,Earthwork.Result result,int digits){
            this.ar=ar;this.project=project;this.base=base;comparison=cmp;this.crs=crs;this.ref=ref;this.oneLevel=oneLevel;
            cut=result.cut;fill=result.fill;area=result.area();grid=result.cell;this.digits=digits;
        }
        String t(String en,String ar){return this.ar?ar:en;}
        String num(double x,int digits,String unit){
            NumberFormat n=NumberFormat.getNumberInstance(ar?new Locale("ar"):Locale.US);
            n.setGroupingUsed(false);n.setMinimumFractionDigits(digits);n.setMaximumFractionDigits(digits);
            return "\u2068"+n.format(x)+"\u2069\u00a0"+unit;
        }
    }
    private static void text(Canvas c,Report r,String s,int x,int y,int w,int size,int color,boolean bold,int max){
        TextPaint p=new TextPaint(Paint.ANTI_ALIAS_FLAG);p.setColor(color);p.setTextSize(size);
        p.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        p.setTextLocale(r.ar?new Locale("ar"):Locale.US);
        if(s==null)s="";s=s.replace('\n',' ').replace('\r',' ').replace('\t',' ');
        StaticLayout block=StaticLayout.Builder.obtain(s,0,s.length(),p,w)
                .setTextDirection(r.ar?TextDirectionHeuristics.RTL:TextDirectionHeuristics.LTR)
                .setIncludePad(false).setMaxLines(max).setEllipsize(TextUtils.TruncateAt.END).build();
        c.save();c.translate(x,y);block.draw(c);c.restore();
    }
    private static void rect(Canvas c,Paint p,int col,int x,int y,int w,int h){p.setColor(col);c.drawRect(x,y,x+w,y+h,p);}
    private static void facts(Canvas c,Paint p,Report r,int y,String l,String v){
        rect(c,p,LINE,M,y+46,CW,1);
        text(c,r,l,M,y,CW,10,SUB,true,1);text(c,r,v,M,y+14,CW,12,INK,false,2);
    }
    private static void amount(Canvas c,Paint p,Report r,int y,String l,String v,int color){
        int labelX=r.ar?M+183:M, valueX=r.ar?M:M+338;
        text(c,r,l,labelX,y+5,333,12,color,true,1);text(c,r,v,valueX,y+5,181,12,INK,true,1);
        rect(c,p,LINE,M,y+24,CW,1);
    }
    private static void draw(Canvas c,Report r,Bitmap mesh){
        c.drawColor(Color.WHITE);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        text(c,r,"B+ Advanced Survey",M,35,CW,11,BLUE,true,1);
        rect(c,p,BLUE,M,51,CW,2);
        text(c,r,r.t("Cut and fill report","تقرير كميات الحفر والردم"),M,66,CW,26,INK,true,1);
        facts(c,p,r,110,r.t("Project","المشروع"),r.project.isEmpty()?r.t("Unnamed project","مشروع بلا اسم"):r.project);
        facts(c,p,r,161,r.t("Base surface","السطح الأساسي"),r.base);
        facts(c,p,r,212,r.t("Comparison surface","سطح المقارنة"),r.comparison);
        facts(c,p,r,263,r.t("Coordinate system and elevation reference (metres)","نظام الإحداثيات ومرجع المناسيب (بالمتر)"),r.crs+" · "+r.ref);
        rect(c,p,0xffeaf1f8,M,318,CW,28);
        text(c,r,r.t("Estimated quantities","الكميات التقديرية"),M+7,325,CW-14,13,BLUE,true,1);
        String vol=r.t("m³","م³"), area=r.t("m²","م²"), metre=r.t("m","متر");
        amount(c,p,r,350,r.t("Cut volume","حجم الحفر"),r.num(r.cut,1,vol),CUT);
        amount(c,p,r,377,r.t("Fill volume","حجم الردم"),r.num(r.fill,1,vol),FILL);
        double net=r.cut-r.fill;String netName=Math.abs(net)<.05?r.t("Net: balanced","الصافي: متوازن"):net>=0?r.t("Net: surplus cut","الصافي: فائض حفر"):r.t("Net: fill needed","الصافي: ردم مطلوب");
        amount(c,p,r,404,netName,r.num(Math.abs(net),1,vol),INK);
        amount(c,p,r,431,r.t("Calculated area","المساحة المحسوبة"),r.num(r.area,1,area),INK);
        amount(c,p,r,458,r.t("Actual grid spacing","حجم خلية الشبكة الفعلي"),r.num(r.grid,r.digits,metre),INK);
        if(mesh!=null){
            text(c,r,r.t("3D elevation difference preview","معاينة فرق المناسيب ثلاثية الأبعاد"),M,498,CW,15,INK,true,1);
            c.drawBitmap(mesh,null,new Rect(M,523,W-M,697),p);
            text(c,r,r.t("● Cut","● حفر"),r.ar?W-M-101:M,705,101,11,CUT,true,1);
            text(c,r,r.t("● Fill","● ردم"),r.ar?W-M-192:M+94,705,92,11,FILL,true,1);
            text(c,r,r.t("○ No difference","○ دون فرق"),r.ar?W-M-352:M+187,705,148,11,SUB,true,1);
        }
        text(c,r,r.oneLevel?r.t("Cell-centre estimates within the valid point surface only.","تقدير عند مراكز الخلايا داخل تغطية سطح النقاط فقط."):
                r.t("Cell-centre estimates within valid overlap only.","تقدير عند مراكز الخلايا في منطقة التداخل الصالح فقط."),M,738,CW,11,SUB,false,2);
        text(c,r,r.t("Heights are exaggerated in the preview; review coverage before relying on the quantities.","فروق المناسيب مكبّرة في المعاينة. راجع التغطية قبل الاعتماد على الكميات."),M,760,CW,10,SUB,false,2);
        rect(c,p,LINE,M,792,CW,1);text(c,r,r.t("Page 1 of 1","صفحة ١ من ١"),M,800,CW,10,SUB,false,1);
        SurveyReportFooter.draw(c,W,M);
    }
    static byte[] build(Report r,Bitmap mesh)throws IOException{
        Bitmap page=Bitmap.createBitmap(W*SCALE,H*SCALE,Bitmap.Config.ARGB_8888);
        try{
            Canvas c=new Canvas(page);c.scale(SCALE,SCALE);draw(c,r,mesh);
            ByteArrayOutputStream pixels=new ByteArrayOutputStream(220000);
            int width=page.getWidth(),height=page.getHeight();int[] row=new int[width];byte[] rgb=new byte[width*3];
            try(DeflaterOutputStream out=new DeflaterOutputStream(pixels)){
                for(int y=0;y<height;y++){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Report cancelled");
                    page.getPixels(row,0,width,0,y,width,1);
                    for(int x=0;x<width;x++){int v=row[x];rgb[3*x]=(byte)(v>>16);rgb[3*x+1]=(byte)(v>>8);rgb[3*x+2]=(byte)v;}
                    out.write(rgb);
                }
            }
            return wrap(pixels.toByteArray(),width,height);
        }finally{page.recycle();}
    }
    private static void ascii(ByteArrayOutputStream b,String s)throws IOException{b.write(s.getBytes(StandardCharsets.US_ASCII));}
    private static byte[] wrap(byte[] pixels,int width,int height)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream(pixels.length+1024);
        ascii(b,"%PDF-1.4\n");b.write(new byte[]{'%',(byte)0xe2,(byte)0xe3,(byte)0xcf,(byte)0xd3,'\n'});
        int[] offset=new int[7];
        offset[1]=b.size();ascii(b,"1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");
        offset[2]=b.size();ascii(b,"2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n");
        offset[3]=b.size();ascii(b,"3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 "+W+" "+H+"] /Resources << /XObject << /PageImage 4 0 R >> >> /Contents 5 0 R /Annots [6 0 R] >>\nendobj\n");
        offset[4]=b.size();ascii(b,"4 0 obj\n<< /Type /XObject /Subtype /Image /Width "+width+" /Height "+height+" /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /FlateDecode /Length "+pixels.length+" >>\nstream\n");b.write(pixels);ascii(b,"\nendstream\nendobj\n");
        String command="q "+W+" 0 0 "+H+" 0 0 cm /PageImage Do Q\n";
        offset[5]=b.size();ascii(b,"5 0 obj\n<< /Length "+command.length()+" >>\nstream\n"+command+"endstream\nendobj\n");
        offset[6]=b.size();ascii(b,"6 0 obj\n"+SurveyReportFooter.annotation(W,H,M));
        int start=b.size();ascii(b,"xref\n0 "+offset.length+"\n0000000000 65535 f \n");
        for(int i=1;i<offset.length;i++)ascii(b,String.format(Locale.ROOT,"%010d 00000 n \n",offset[i]));
        ascii(b,"trailer\n<< /Size "+offset.length+" /Root 1 0 R >>\nstartxref\n"+start+"\n%%EOF\n");return b.toByteArray();
    }
}
