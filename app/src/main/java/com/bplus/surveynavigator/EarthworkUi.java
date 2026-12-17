// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.app.Dialog;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.text.NumberFormat;
import java.util.*;

/** Read-only tool. File selections and calculation state belong to this dialog only. */
final class EarthworkUi {
    static final int REQUEST_FILE=2273;
    final MainActivity a;
    final Ui u;
    final String crs;
    static final int FILE=0,CODE=1,RANGE=2,LEVEL=3;
    static final class Choice {
        int mode=RANGE;
        String code="", from="", to="", fileName="", level="";
        EarthworkInputs.Selection file;
    }
    final Choice[] source={new Choice(),new Choice()};
    final TextView[] counts=new TextView[2];
    private Dialog dialog;
    private LinearLayout content;
    private Button action;
    private Thread job;
    private int screen, slot=-1;
    private boolean advanced,details,reference, busy;
    private String cell="1";
    private FileReview file;
    private Earthwork.Result result;
    private EarthworkPdf.Report report;
    private Thread pdfJob;
    private static final class FileReview {
        final String name,text;
        final int slot;
        PointsImport data;
        boolean xyFeet,zFeet,sameCrs,sameRef;
        FileReview(String n,String t,int s,PointsImport p){name=n;text=t;slot=s;data=p;}
    }
    EarthworkUi(MainActivity a){this.a=a;u=a.ui;crs=a.store.crsKey();}
    private String t(String en,String ar){return u.t(en,ar);}
    private int d(int n){return u.dp(n);}
    private int panel(){return u.dark?0xff1b232b:Color.WHITE;}
    private int secondary(){return u.dark?0xffb6c5d3:0xff526577;}
    private int accent(){return u.dark?0xff9ac7f2:0xff275e98;}
    private int cut(){return u.dark?0xfff5aa80:0xff9b421a;}
    private int fill(){return u.dark?0xff85c9fa:0xff1b5b8c;}
    private int good(){return u.dark?0xffa4dfca:0xff24624f;}
    private String n(double v,int digits){NumberFormat f=NumberFormat.getNumberInstance(u.ar?new Locale("ar"):Locale.US);f.setGroupingUsed(false);f.setMinimumFractionDigits(digits);f.setMaximumFractionDigits(digits);return f.format(v);}
    private String num(double v,int digits,String unit){return "\u2068"+n(v,digits)+"\u2069\u00a0"+unit;}
    private void add(LinearLayout l,View v,int top){l.addView(v,u.lp(-1,v.getClass()==View.class&&v.getLayoutParams()!=null?v.getLayoutParams().height:-2,0,top,0,0));}
    private TextView label(String s,int size,boolean bold){return u.label(s,size,u.text,bold);}
    private TextView note(String s){return u.label(s,13,secondary(),false);}
    private GradientDrawable box(int color,int radius,int stroke){GradientDrawable g=u.round(color,radius);if(stroke!=0)g.setStroke(d(1),stroke);return g;}
    private LinearLayout card(){LinearLayout c=u.vbox();c.setPadding(d(12),d(10),d(12),d(10));c.setBackground(box(panel(),14,u.line));return c;}
    private View iconButton(String name,String desc,Runnable click){
        FrameLayout f=new FrameLayout(a); f.setMinimumWidth(d(44));f.setMinimumHeight(d(44));f.setContentDescription(desc);f.setFocusable(true);
        Icon i=new Icon(a,name,accent());FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(d(21),d(21),Gravity.CENTER);f.addView(i,p);f.setOnClickListener(v->click.run());return f;
    }
    void open(){
        if(dialog!=null)return;
        dialog=new Dialog(a){@Override public void onBackPressed(){back();}};
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnDismissListener(v->{cancelJob();dialog=null;});
        renderSetup(); dialog.show();
        Window w=dialog.getWindow();w.setBackgroundDrawable(new ColorDrawable(u.bg));w.setLayout(-1,-1);
        w.setStatusBarColor(panel());w.setNavigationBarColor(panel());
        if(!u.dark)w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }
    void close(){cancelJob();if(dialog!=null)dialog.dismiss();}
    private void cancelJob(){if(job!=null)job.interrupt();if(pdfJob!=null)pdfJob.interrupt();pdfJob=null;job=null;busy=false;slot=-1;}
    private void hideKeyboard(){if(dialog!=null && dialog.getCurrentFocus()!=null){View v=dialog.getCurrentFocus();InputMethodManager im=(InputMethodManager)a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE);if(im!=null)im.hideSoftInputFromWindow(v.getWindowToken(),0);v.clearFocus();}}
    private void back(){
        if(pdfJob!=null){pdfJob.interrupt();pdfJob=null;}
        if(busy){cancelJob();renderSetup();return;}
        if(screen==3){renderResult();return;}
        if(screen!=0){file=null;renderSetup();return;}
        close();
    }
    private void page(String title,String button,Runnable click){
        LinearLayout base=u.vbox();base.setBackgroundColor(u.bg);base.setLayoutDirection(u.ar?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);
        base.setFocusableInTouchMode(true);
        LinearLayout header=u.hbox();header.setBackgroundColor(panel());header.setPaddingRelative(d(5),d(4),d(14),d(4));
        header.addView(iconButton(u.ar?"earth-forward":"earth-back",t("Back","رجوع"),this::back),new LinearLayout.LayoutParams(d(44),-2));
        TextView heading=label(title,20,true);if(android.os.Build.VERSION.SDK_INT>=28)heading.setAccessibilityHeading(true);header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));add(base,header,0);add(base,u.divider(),0);
        ScrollView scroll=new ScrollView(a);scroll.setFillViewport(false);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(false);
        content=u.vbox();content.setPadding(d(13),d(12),d(13),d(12));scroll.addView(content,new ScrollView.LayoutParams(-1,-2));base.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        action=null;
        if(button!=null){add(base,u.divider(),0);LinearLayout foot=u.vbox();foot.setBackgroundColor(panel());foot.setPadding(d(13),d(8),d(13),d(8));
            action=u.button(button,true);action.setBackground(box(u.dark?0xff366da4:0xff326eaa,11,0));action.setMinHeight(d(48));
            action.setOnClickListener(v->click.run()); add(foot,action,0);add(base,foot,0);}
        dialog.setContentView(base);base.requestFocus();
    }
    private TextView chip(String s,boolean on,Runnable pick){
        TextView x=u.label(s,13,on?accent():secondary(),on);x.setMinimumHeight(d(46));x.setPadding(d(3),d(4),d(3),d(4));x.setGravity(Gravity.CENTER);x.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        x.setBackground(box(on?(u.dark?0xff223b55:0xffeaf3fc):(u.dark?0xff202a33:0xfff2f5f8),8,on?accent():0));
        x.setSelected(on);x.setFocusable(true);x.setOnClickListener(v->pick.run());return x;
    }
    private TextView row(LinearLayout c,String title,String sub,Runnable run){
        LinearLayout r=u.hbox();r.setMinimumHeight(d(48));r.setPadding(d(1),d(4),d(1),d(4));
        LinearLayout txt=u.vbox();TextView l=label(title,14,true);add(txt,l,0);if(sub!=null)add(txt,note(sub),0);
        r.addView(txt,new LinearLayout.LayoutParams(0,-2,1));if(run!=null){Icon i=new Icon(a,u.ar?"earth-back":"earth-forward",accent());r.addView(i,new LinearLayout.LayoutParams(d(15),d(15)));r.setOnClickListener(v->run.run());r.setFocusable(true);}
        add(c,r,0);return l;
    }
    private EditText field(LinearLayout box,String title,String value,boolean decimal,java.util.function.Consumer<String> edit){
        TextView l=note(title);add(box,l,0);
        EditText x=new EditText(a);x.setInputType(decimal?android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL:android.text.InputType.TYPE_CLASS_NUMBER);
        if(decimal&&"earth-level".equals(box.getTag())){
            x.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789٠١٢٣٤٥٦٧٨٩۰۱۲۳۴۵۶۷۸۹+−-.٫"));
            x.setRawInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL|android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        }
        x.setTextSize(16);x.setTextColor(u.text);x.setHintTextColor(secondary());x.setSingleLine();x.setText(value);x.setMinimumHeight(d(43));x.setContentDescription(title);
        x.setBackground(u.round(u.dark?0xff242f39:0xfff1f5f9,8));x.setPaddingRelative(d(9),0,d(9),0);x.setTextDirection(View.TEXT_DIRECTION_LTR);x.setGravity((u.ar?Gravity.RIGHT:Gravity.LEFT)|Gravity.CENTER_VERTICAL);x.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        x.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int count,int after){} public void onTextChanged(CharSequence s,int st,int before,int count){edit.accept(s.toString());}public void afterTextChanged(Editable e){}});
        add(box,x,2);return x;
    }
    private void choose(String title,String[] options,java.util.function.IntConsumer chosen){u.dlg(a).setTitle(title).setItems(options,(dlg,i)->chosen.accept(i)).setNegativeButton(t("Cancel","إلغاء"),null).show();}
    private void confirm(String title,String msg,Runnable yes){u.dlg(a).setTitle(title).setMessage(msg).setPositiveButton(t("Confirm","تأكيد"),(v,w)->yes.run()).setNegativeButton(t("Cancel","إلغاء"),null).show();}
    private void say(String msg){u.dlg(a).setMessage(msg).setPositiveButton(t("OK","حسنًا"),null).show();}
    void renderSetup(){
        if(dialog==null)return;screen=0;result=null;report=null;
        page(t("Cut and fill volumes","كميات الحفر والردم"),t("Calculate volumes","احسب الكميات"),this::calculate);
        add(content,note(t("Choose a source for each surface. The elevation reference must match.","اختر مصدر كل سطح. يجب أن يتطابق مرجع المناسيب.")),0);
        for(int i=0;i<source.length;i++)surface(i);
        if(bothLevels()){
            LinearLayout warning=card();add(warning,label(t("A point surface is required","يلزم سطح نقاط لحساب الحجم"),15,true),0);
            add(warning,note(error("footprint")),4);add(content,warning,9);
        }
        LinearLayout opts=card();row(opts,t("Calculation settings","إعدادات الحساب"),t("Grid ","شبكة ")+(spacing()>0?n(spacing(),Math.abs(Math.rint(spacing())-spacing())<1e-9?0:2):cell)+" "+t("m","م"),()->{hideKeyboard();advanced=!advanced;renderSetup();});
        if(advanced){
            field(opts,t("Grid spacing (m)","حجم خلية الشبكة (م)"),cell,true,s->{cell=s;updateCounts();});
            add(opts,note(t("Smaller cells take longer. The grid may grow to keep the calculation within its limit.","الخلايا الأصغر تستغرق وقتًا أطول. قد يزيد حجم الخلية عند بلوغ حد الحساب.")),4);
        }
        add(content,opts,9);updateCounts();
    }
    private void surface(int i){
        Choice s=source[i];LinearLayout c=card();add(c,label((i==0?t("1  Base surface","١  السطح الأساسي"):t("2  Comparison surface","٢  سطح المقارنة")),16,true),0);
        LinearLayout tabs=u.hbox();String[] names={t("Point file","ملف نقاط"),t("Code","كود"),t("Point range","مدى نقاط"),t("Fixed level","منسوب ثابت")};
        for(int j=0;j<names.length;j++){final int pick=j;TextView b=chip(names[j],s.mode==j,()->{hideKeyboard();s.mode=pick;reference=false;renderSetup();});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.setMarginEnd(j==names.length-1?0:d(4));tabs.addView(b,lp);}
        add(c,tabs,7);
        if(s.mode==RANGE){LinearLayout fields=u.hbox();LinearLayout from=u.vbox(),to=u.vbox();LinearLayout.LayoutParams p1=new LinearLayout.LayoutParams(0,-2,1);p1.setMarginEnd(d(7));fields.addView(from,p1);fields.addView(to,new LinearLayout.LayoutParams(0,-2,1));
            field(from,t("From number","من رقم"),s.from,false,v->{s.from=v;reference=false;updateCounts();}).setTag("earth-from-"+i);
            field(to,t("To number","إلى رقم"),s.to,false,v->{s.to=v;reference=false;updateCounts();}).setTag("earth-to-"+i);add(c,fields,8);
        }else if(s.mode==CODE){
            row(c,s.code.isEmpty()?t("Choose project code","اختر كودًا من المشروع"):s.code,t("Code from the project","كود من المشروع"),()->pickCode(i)).setTag("earth-code-"+i);
        }else if(s.mode==LEVEL){
            LinearLayout level=u.vbox();level.setTag("earth-level");
            field(level,t("Fixed elevation (m)","المنسوب الثابت (متر)"),s.level,true,v->{s.level=v;reference=false;updateCounts();}).setTag("earth-level-"+i);
            add(c,level,7);
        }else row(c,s.file==null?t("Choose point file","اختر ملف نقاط"):s.fileName,t("CSV or TXT","CSV أو TXT"),()->pickFile(i)).setTag("earth-file-"+i);
        counts[i]=note("");add(c,counts[i],5);add(content,c,9);
    }
    private boolean bothLevels(){return source[0].mode==LEVEL&&source[1].mode==LEVEL;}
    private EarthworkInputs.Selection selection(Choice s){
        if(s.mode==LEVEL)return s.level.trim().isEmpty()?null:EarthworkInputs.level(s.level);
        if(s.mode==FILE)return s.file;
        if(s.mode==CODE&&s.code.isEmpty())return null;
        if(s.mode==RANGE&&(s.from.trim().isEmpty()||s.to.trim().isEmpty()))return null;
        return EarthworkInputs.project(a.store.points,s.mode==CODE?EarthworkInputs.code(s.code):EarthworkInputs.range(s.from,s.to),crs);
    }
    private boolean status(int i){
        TextView count=counts[i];if(count==null)return false;count.setTextColor(secondary());
        try{EarthworkInputs.Selection s=selection(source[i]);if(s==null){count.setText(source[i].mode==LEVEL?error("level"):t("No points selected","لم تُحدد نقاط بعد"));return false;}
            if(s.level!=null){count.setText(t("The point surface defines the calculation area.","يُحسب الحجم داخل تغطية سطح النقاط فقط."));return true;}
            if(s.crsConflict){count.setText(error("crs"));return false;}
            count.setText(summary(s));if(s.points.size()>=3)count.setTextColor(good());return s.points.size()>=3;
        }catch(Earthwork.Problem e){count.setText(error(e.code));return false;}
    }
    private String summary(EarthworkInputs.Selection s){
        String text=n(s.points.size(),0)+t(" points with elevation"," نقطة بمنسوب");
        if(s.missing>0)text+=" · "+n(s.missing,0)+t(" without elevation"," بدون منسوب");
        if(s.skipped>0)text+=" · "+n(s.skipped,0)+t(" skipped"," متخطاة");
        return text;
    }
    private double spacing(){StringBuilder s=new StringBuilder();for(char c:cell.toCharArray()){int v=Character.digit(c,10);if(v>=0)s.append(v);else s.append(c=='٫'||c==','?'.':c);}try{return Double.parseDouble(s.toString());}catch(NumberFormatException e){return -1;}}
    private void updateCounts(){if(screen!=0||action==null)return;boolean ready=status(0)&status(1);double c=spacing();action.setEnabled(!busy && !bothLevels() && ready && c>=.01 && c<=1000);action.setAlpha(action.isEnabled()?1f:.47f);}
    private void pickCode(int i){
        TreeSet<String> opts=new TreeSet<>();for(Store.SPoint p:a.store.points)if(p.code!=null&&!p.code.trim().isEmpty())opts.add(p.code);
        if(opts.isEmpty()){say(t("No project points have a code.","لا توجد نقاط بكود في المشروع."));return;}
        String[] list=opts.toArray(new String[0]);choose(t("Project code","كود من المشروع"),list,j->{source[i].code=list[j];reference=false;renderSetup();});
    }
    private void pickFile(int i){
        if(busy)return;hideKeyboard();slot=i;
        Intent in=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{a.startActivityForResult(in,REQUEST_FILE);}catch(android.content.ActivityNotFoundException e){slot=-1;say(error("file"));}
    }
    void onFile(Uri uri){
        int i=slot;slot=-1;if(i<0||dialog==null||uri==null)return;
        run(t("Reading the point file…","جارٍ قراءة ملف النقاط…"),()->{
            String name=null;try(Cursor c=a.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                if(c!=null&&c.moveToFirst()&&!c.isNull(0))name=c.getString(0);
            }
            if(name==null)throw new Earthwork.Problem("format");
            String suffix=name.toLowerCase(Locale.ROOT);if(!suffix.endsWith(".csv")&&!suffix.endsWith(".txt"))throw new Earthwork.Problem("format");
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=a.getContentResolver().openInputStream(uri)){
                if(in==null)throw new Earthwork.Problem("file");byte[] buf=new byte[8192];int k;
                while((k=in.read(buf))!=-1){if(Thread.currentThread().isInterrupted())return null;if(out.size()+k>EarthworkInputs.MAX_BYTES)throw new Earthwork.Problem("filelimit");out.write(buf,0,k);}
            }
            String text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(out.toByteArray())).toString();
            return makeFile(name,text,i);
        },v->{file=v;renderFile();},"file");
    }
    private FileReview makeFile(String name,String text,int i){return new FileReview(name,text,i,EarthworkInputs.parse(text,guessDelimiter(text,name)));}
    private static String guessDelimiter(String text,String name){
        // Mask quoted text for separator detection; semicolon and tab files can contain quoted commas.
        String sample=text.substring(0,Math.min(8192,text.length())).replaceAll("\"(?:\"\"|[^\"\\r\\n])*\"","Q");
        String del=PointsImport.detectDelimiter(sample);return del.equals(" ")&&name.toLowerCase(Locale.ROOT).endsWith(".csv")?",":del;
    }
    private void renderFile(){
        if(dialog==null||file==null)return;screen=1;FileReview f=file;
        page(t("Review point file","مراجعة ملف النقاط"),t("Use this file for the surface","استخدم الملف للسطح"),()->{
            try{EarthworkInputs.Selection s=EarthworkInputs.file(f.data,f.xyFeet,f.zFeet);if(s.points.size()<3){say(error("points"));return;}
                if(!f.sameCrs){say(error("crs"));return;}if(!f.sameRef){say(error("refconfirm"));return;}
                source[f.slot].file=s;source[f.slot].fileName=f.name;reference=false;file=null;renderSetup();
            }catch(Earthwork.Problem e){say(error(e.code));}
        });
        add(content,note(f.slot==0?t("For the base surface only. The project is not changed.","تُستخدم النقاط للسطح الأساسي فقط. لا يُعدّل المشروع."):t("For the comparison surface only. The project is not changed.","تُستخدم النقاط لسطح المقارنة فقط. لا يُعدّل المشروع.")),0);
        LinearLayout c=card();TextView name=label(f.name,15,true);name.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_LTR);add(c,name,0);
        try{add(c,note(summary(EarthworkInputs.file(f.data,f.xyFeet,f.zFeet))),1);}catch(Earthwork.Problem e){add(c,note(error(e.code)),1);}
        add(c,note(t("File sample","عينة من الملف")),9);preview(c,f.data);
        add(c,u.divider(),5);
        row(c,t("Coordinate system","نظام الإحداثيات"),(f.sameCrs?t("Same as the project: ","نفس نظام المشروع: "):t("Confirm project system: ","أكد نظام المشروع: "))+projectLabel(),()->{
            if(!projectCrsUsable()){say(error("projectcrs"));return;}
            confirm(t("Coordinate system","نظام الإحداثيات"),t("Confirm that the file and project use the same projected system. No transformation is applied.","أكد أن الملف والمشروع بنفس نظام الإحداثيات المسقط. لا يتم أي تحويل."),()->{f.sameCrs=true;renderFile();});
        });add(c,u.divider(),0);
        row(c,t("Units","الوحدات"),t("Horizontal: ","الأفقي: ")+unit(f.xyFeet)+t(" · Elevation: "," · المنسوب: ")+unit(f.zFeet),()->choose(t("File units","وحدات الملف"),new String[]{t("Horizontal units","الوحدة الأفقية"),t("Elevation units","وحدة المنسوب")},j->choose(t("Units","الوحدات"),new String[]{unit(false),unit(true)},k->{if(j==0)f.xyFeet=k==1;else f.zFeet=k==1;renderFile();})));
        add(c,u.divider(),0);
        row(c,t("Elevation reference","مرجع المنسوب"),f.sameRef?t("Same reference as the other surface","نفس مرجع السطح الآخر"):t("Confirm the file’s elevation reference","أكد مرجع المنسوب في الملف"),()->confirm(t("Elevation reference","مرجع المنسوب"),t("Only confirm if this file uses the same elevation reference as the other surface. No height conversion is applied.","أكد فقط إذا كان الملف بنفس مرجع منسوب السطح الآخر. لا يتم تحويل المناسيب."),()->{f.sameRef=true;renderFile();}));
        add(c,u.divider(),0);
        row(c,t("Column mapping","ترتيب الأعمدة"),t("If needed, change the roles or separator","غيّر الأعمدة أو الفاصل إذا لزم"),()->mapping(f));
        add(content,c,8);
    }
    private String unit(boolean ft){return ft?t("international foot","قدم دولية"):t("metre","متر");}
    private String[] roles(){return new String[]{t("Ignore","تجاهل"),t("ID","رقم"),t("Easting","شرقي"),t("Northing","شمالي"),t("Elevation","منسوب"),t("Code","كود")};}
    private void preview(LinearLayout c,PointsImport p){
        String[] titles=roles();int[] order={PointsImport.NAME,PointsImport.EAST,PointsImport.NORTH,PointsImport.HEIGHT};
        int[] cols={-1,-1,-1,-1};for(int i=0;i<cols.length;i++)for(int k=0;k<p.roles.length;k++)if(p.roles[k]==order[i]){cols[i]=k;break;}
        boolean showId=cols[0]>=0;
        LinearLayout grid=u.vbox();grid.setPadding(d(4),d(4),d(4),d(4));grid.setBackground(box(u.dark?0xff242f39:0xfff2f5f8,8,0));
        for(int r=-1;r<3;r++){int idx=r+(p.header?1:0);if(r>=0&&idx>=p.rows.size())break;LinearLayout line=u.hbox();
            for(int m=showId?0:1;m<4;m++){int col=cols[m];String value=r<0?titles[order[m]]:col<0||col>=p.rows.get(idx).length||p.rows.get(idx)[col].isEmpty()?"—":p.rows.get(idx)[col];
                TextView x=label(value,12,r<0);x.setPadding(d(2),d(3),d(2),d(3));x.setMinLines(1);x.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
                line.addView(x,new LinearLayout.LayoutParams(0,-2,m==0?.72f:1f));}
            add(grid,line,0);}
        add(c,grid,2);
    }
    private void mapping(FileReview f){
        int cols=f.data.cols;String[] choices=new String[cols+2];String[] r=roles();
        for(int i=0;i<cols;i++)choices[i]=t("Column ","عمود ")+n(i+1,0)+": "+r[f.data.roles[i]]+(f.data.rows.get(0).length>i?" · "+f.data.rows.get(0)[i]:"");
        choices[cols]=f.data.header?t("First row is a header ✓","الصف الأول عناوين ✓"):t("First row is data ✓","الصف الأول بيانات ✓");choices[cols+1]=t("Separator","الفاصل");
        choose(t("Column mapping","ترتيب الأعمدة"),choices,k->{
            if(k<cols)choose(choices[k],r,j->{f.data.roles[k]=j;renderFile();});
            else if(k==cols){f.data.header=!f.data.header;renderFile();}
            else choose(t("Separator","الفاصل"),new String[]{t("Comma","فاصلة"),t("Semicolon","فاصلة منقوطة"),t("Tab","علامة جدولة"),t("Space","مسافة")},j->{try{f.data=EarthworkInputs.parse(f.text,new String[]{",",";","\t"," "}[j]);renderFile();}catch(Earthwork.Problem e){say(error(e.code));}});
        });
    }
    private String projectLabel(){try{return Crs.fromKey(crs).label;}catch(RuntimeException e){return t("Unknown","غير معروف");}}
    private boolean projectCrsUsable(){try{return crs!=null&&!Crs.fromKey(crs).geographic&&Crs.fromKey(crs).key.equals(crs);}catch(IllegalArgumentException|IndexOutOfBoundsException e){return false;}}
    private void calculate(){
        if(busy)return;hideKeyboard();
        try{
            if(!projectCrsUsable())throw new Earthwork.Problem("projectcrs");
            if(bothLevels())throw new Earthwork.Problem("footprint");
            EarthworkInputs.Selection ex=selection(source[0]),cmp=selection(source[1]);
            if(ex==null||cmp==null||!ex.usable()||!cmp.usable())throw new Earthwork.Problem("points");
            if(ex.crsConflict||cmp.crsConflict)throw new Earthwork.Problem("crs");
            EarthworkInputs.sameReference(ex,cmp);
            if(!reference){confirm(t("Check elevation references","راجع مرجع المناسيب"),t("The two surfaces must share an elevation reference. Continue only if that is true.","يجب أن يتطابق مرجع المناسيب للسطحين. أكّد فقط إذا كان المرجع واحدًا."),()->{reference=true;calculate();});return;}
            double grid=spacing();if(grid<.01||grid>1000)throw new Earthwork.Problem("cell");
            final String project=a.store.projectName(), base=sourceLabel(source[0],ex), comparison=sourceLabel(source[1],cmp);
            TreeSet<String> refs=new TreeSet<>(ex.refs);refs.addAll(cmp.refs);
            String ref=refs.isEmpty()?t("Same reference confirmed; name not recorded","أكّد المستخدم تطابق المرجع؛ الاسم غير مسجّل"):refs.first();
            boolean oneLevel=ex.level!=null||cmp.level!=null;
            run(t("Calculating cut and fill…","جارٍ حساب الحفر والردم…"),()->Earthwork.compute(ex.points,ex.level,cmp.points,cmp.level,grid),r->{
                result=r;details=false;
                report=new EarthworkPdf.Report(u.ar,project,base,comparison,projectLabel(),ref,oneLevel,r,gridDigits(r.cell));
                renderResult();
            },"data");
        }catch(Earthwork.Problem e){say(error(e.code));}
    }
    interface Work<T>{T get() throws Exception;}
    private <T> void run(String message,Work<T> work,java.util.function.Consumer<T> done,String fallback){
        if(busy)return;busy=true;page(t("Cut and fill volumes","كميات الحفر والردم"),t("Cancel","إلغاء"),this::back);add(content,note(message),0);
        job=new Thread(()->{try{T r=work.get();Thread th=Thread.currentThread();a.runOnUiThread(()->{if(job!=th||dialog==null)return;job=null;busy=false;if(r!=null)done.accept(r);else renderSetup();});}
            catch(Exception e){Thread th=Thread.currentThread();String code=e instanceof Earthwork.Problem?((Earthwork.Problem)e).code:fallback;
                a.runOnUiThread(()->{if(job!=th||dialog==null)return;job=null;busy=false;renderSetup();say(error(code));});}},"survey-earthwork");job.start();
    }
    private String sourceLabel(Choice s,EarthworkInputs.Selection v){
        if(s.mode==LEVEL)return t("Fixed elevation: ","منسوب ثابت: ")+"\u2068"+s.level.trim()+"\u2069 "+t("m","متر");
        if(s.mode==FILE)return t("Point file: ","ملف نقاط: ")+s.fileName;
        if(s.mode==CODE)return t("Project code: ","كود من المشروع: ")+s.code;
        return t("Point range: ","مدى النقاط: ")+s.from+t(" to "," إلى ")+s.to;
    }
    private void exportReport(Button button){
        if(pdfJob!=null||report==null)return;
        EarthworkPdf.Report snapshot=report;Dialog target=dialog;
        String filename=SurveyReportName.now(SurveyReportName.Format.CUT_FILL_PDF);
        Bitmap preview=Bitmap.createBitmap(900,300,Bitmap.Config.ARGB_8888);
        EarthworkMesh printMesh=new EarthworkMesh(a,u,result,false,false);
        printMesh.layout(0,0,900,300);printMesh.draw(new Canvas(preview));
        button.setEnabled(false);
        pdfJob=new Thread(()->{
            byte[] data=null;
            try{data=EarthworkPdf.build(snapshot,preview);}catch(IOException|RuntimeException ignored){}finally{preview.recycle();}
            byte[] ready=data;Thread worker=Thread.currentThread();
            a.runOnUiThread(()->{
                if(pdfJob!=worker)return;
                pdfJob=null;if(dialog!=target||screen!=2||report!=snapshot)return;
                button.setEnabled(true);
                if(ready==null){say(error("pdf"));return;}
                try{a.saveBytes(ready,"application/pdf", filename);}catch(android.content.ActivityNotFoundException e){say(error("pdf"));}
            });
        },"survey-earthwork-pdf");pdfJob.start();
    }
    private void renderResult(){
        if(result==null||dialog==null)return;screen=2;Earthwork.Result r=result;
        page(t("Cut and fill result","نتيجة الحفر والردم"),t("Back to surfaces","العودة إلى السطحين"),this::back);
        LinearLayout totals=card(),pair=u.hbox();pair.setBaselineAligned(false);
        total(pair,t("Cut","الحفر"),r.cut,cut());total(pair,t("Fill","الردم"),r.fill,fill());add(totals,pair,0);add(totals,u.divider(),6);
        double net=r.cut-r.fill;String netLabel=Math.abs(net)<.05?t("Net: balanced","الصافي: متوازن"):net>=0?t("Net: surplus cut","الصافي: فائض حفر"):t("Net: fill needed","الصافي: ردم مطلوب");
        LinearLayout netRow=u.hbox();netRow.addView(label(netLabel,14,false),new LinearLayout.LayoutParams(0,-2,1));TextView v=label(num(Math.abs(net),1,t("m³","م³")),15,true);netRow.addView(v,new LinearLayout.LayoutParams(-2,-2));add(totals,netRow,6);add(content,totals,0);
        if(report!=null&&report.oneLevel){
            LinearLayout refs=card();add(refs,label(t("Surface sources","مصدر السطحين"),14,true),0);
            add(refs,note(t("Base: ","الأساسي: ")+report.base),2);
            add(refs,note(t("Comparison: ","المقارنة: ")+report.comparison),2);add(content,refs,9);
        }
        Button pdf=u.button(t("Save PDF report","حفظ تقرير PDF"),false);pdf.setMinHeight(d(46));
        pdf.setOnClickListener(ignored->exportReport(pdf));add(content,pdf,8);
        LinearLayout map=card(),h=u.hbox();h.addView(label(t("3D elevation difference","فرق المناسيب ثلاثي الأبعاد"),16,true),new LinearLayout.LayoutParams(0,-2,1));h.addView(iconButton("earth-expand",t("Expand preview","تكبير المعاينة"),this::expand));add(map,h,0);
        EarthworkMesh m=new EarthworkMesh(a,u,r,false);m.setTag("earth-mesh");m.setOnClickListener(w->expand());map.addView(m,new LinearLayout.LayoutParams(-1,d(166)));
        legend(map);add(map,note(t("Height shows the difference, exaggerated for clarity.","ارتفاع الشكل يوضح الفرق، ومكبّر للتوضيح.")),3);add(content,map,9);
        LinearLayout info=card();row(info,t("Calculated area: ","مساحة الحساب: ")+num(r.area(),1,t("m²","م²")),(report!=null&&report.oneLevel?t("Point coverage only · Estimated volumes · Grid ","تغطية سطح النقاط فقط · أحجام تقديرية · شبكة "):t("Overlap only · Estimated volumes · Grid ","التداخل فقط · أحجام تقديرية · شبكة "))+num(r.cell,gridDigits(r.cell),t("m","م")),()->{details=!details;renderResult();});
        if(r.cell>spacing()+1e-9)add(info,note(t("The grid was enlarged to limit the calculation size.","تم تكبير خلية الشبكة للحد من حجم الحساب.")),3);
        if(details){
            String m2=t("m²","م²"),metre=t("m","م");
            add(info,note(t("Cut area: ","مساحة الحفر: ")+num(r.cutArea(),1,m2)+" · "+t("Mean depth: ","متوسط العمق: ")+num(r.cutArea()>0?r.cut/r.cutArea():0,2,metre)),4);
            add(info,note(t("Fill area: ","مساحة الردم: ")+num(r.fillArea(),1,m2)+" · "+t("Mean depth: ","متوسط العمق: ")+num(r.fillArea()>0?r.fill/r.fillArea():0,2,metre)),3);
            add(info,note(t("Long triangles can bridge gaps between surveyed points. Review the coverage before relying on the quantities.","المثلثات الطويلة ممكن توصل بين نقاط متباعدة. راجع التغطية قبل الاعتماد على الكميات.")),4);
        }
        add(content,info,9);
    }
    private int gridDigits(double size){for(int i=0;i<=3;i++){double m=Math.pow(10,i);if(Math.abs(Math.rint(size*m)-size*m)<1e-8)return i;}return 4;}
    private void total(LinearLayout row,String title,double value,int color){LinearLayout y=u.vbox();add(y,u.label("●  "+title,14,color,true),0);add(y,label(num(value,1,t("m³","م³")),23,true),0);row.addView(y,new LinearLayout.LayoutParams(0,-2,1));}
    private void legend(LinearLayout p){LinearLayout g=u.hbox();g.setGravity(Gravity.CENTER);String[] labels={t("Cut","حفر"),t("Fill","ردم"),t("No difference","بدون فرق")};int[] colors={cut(),fill(),secondary()};
        for(int i=0;i<3;i++){TextView l=u.label("● "+labels[i],12,colors[i],true);l.setGravity(Gravity.CENTER);g.addView(l,new LinearLayout.LayoutParams(0,-2,i==2?1.25f:1));}add(p,g,6);}
    private void expand(){screen=3;page(t("3D elevation difference","فرق المناسيب ثلاثي الأبعاد"),t("Back to result","رجوع للنتيجة"),this::back);LinearLayout c=card();
        c.addView(new EarthworkMesh(a,u,result,true),new LinearLayout.LayoutParams(-1,d(330)));legend(c);add(c,note(t("Drag to rotate. Height is exaggerated for clarity.","اسحب للتدوير. الارتفاع مكبّر للتوضيح.")),7);add(content,c,0);}
    private String error(String code){switch(code){
        case "level":return t("Enter a valid fixed elevation in metres.","أدخل منسوبًا ثابتًا صالحًا بالمتر.");
        case "footprint":return t("Two fixed elevations do not define an area. Select points for one surface.","منسوبان ثابتان لا يحددان مساحة للحساب. اختر نقاطًا لأحد السطحين.");
        case "pdf":return t("Could not create the PDF report.","تعذر إنشاء تقرير PDF.");
        case "range":return t("Enter a valid start and end point number.","أدخل بداية ونهاية صحيحتين لمدى أرقام النقاط.");
        case "projectcrs":return t("Use a project with a projected coordinate system in metres, not latitude/longitude.","استخدم مشروعًا بنظام إحداثيات مسقط بالمتر، وليس خطوط طول وعرض.");
        case "crs":return t("Use points in the same coordinate system as the project.","استخدم نقاطًا بنفس نظام إحداثيات المشروع.");
        case "reference":return t("The points have different recorded elevation references.","النقاط لها مراجع مناسيب مختلفة مسجّلة.");
        case "refconfirm":return t("Confirm the file’s elevation reference first.","أكد مرجع منسوب الملف أولًا.");
        case "duplicate":return t("A surface has points at the same location with different elevations.","أحد السطحين فيه نقاط بنفس الموقع ومناسيب مختلفة.");
        case "limit":return t("Use at most 8000 distinct points per surface.","استخدم ٨٠٠٠ نقطة مختلفة كحد أقصى لكل سطح.");
        case "points":return t("Each surface needs at least three distinct points with elevations, not on one line.","كل سطح يحتاج ثلاث نقاط مختلفة بمنسوب على الأقل، لا تقع على خط واحد.");
        case "overlap":return t("The two surfaces do not overlap.","مفيش تداخل بين السطحين.");
        case "coverage":return t("No shared grid samples. Check overlap or try a smaller grid.","لا توجد عينات مشتركة. راجع التداخل أو جرّب شبكة أصغر.");
        case "cell":return t("Enter grid spacing from 0.01 to 1000 m.","أدخل حجم خلية من ٠٫٠١ إلى ١٠٠٠ م.");
        case "mapping":return t("Map exactly one easting, one northing and one elevation column.","حدد عمودًا واحدًا لكل من الشرقي والشمالي والمنسوب.");
        case "format":return t("Choose a CSV or TXT point file.","اختر ملف نقاط بصيغة CSV أو TXT.");
        case "filelimit":return t("This file exceeds the size, row or column limit.","الملف يتجاوز الحد المسموح للحجم أو الصفوف أو الأعمدة.");
        case "file":return t("Unable to read this file as a UTF-8 point file.","تعذر قراءة الملف كملف نقاط نصّي.");
        default:return t("Could not calculate safely with these points.","تعذر الحساب بشكل آمن من هذه النقاط.");
    }}
}
