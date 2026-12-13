// B+ Advanced Survey - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.Manifest;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Point;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Overlay;
import org.osmdroid.views.overlay.TilesOverlay;
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;

final class MockLocationUi {
    private final MainActivity a;
    private final Ui ui;
    private final ArrayList<MockRoute.Point> points=new ArrayList<>();
    private boolean moving, pickFixed, finished, writing;
    private Dialog dialog;
    private LinearLayout body;
    private EditText lat,lon,speed;
    private TextView summary,status,explain;
    private Button start,undo,clear,finish;
    private MapView preview;
    private GeoPoint pickerCenter;
    private double pickerZoom;
    private String pickerStyle;
    private boolean aboutFallback;
    private MockMapLoad mapLoad;
    private TextView mapStatus;
    private Button loadMap;
    private boolean loadFailed;
    private TilesOverlay labels;
    private MockLocationService.State shown;
    private String latText="",lonText="",speedText="";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable refresh=new Runnable(){@Override public void run(){
        if(dialog==null || !dialog.isShowing())return;
        if(shown!=MockLocationService.state)render(); else update();
        handler.postDelayed(this,500);
    }};
    MockLocationUi(MainActivity a) { this.a=a; this.ui=a.ui; }
    private String t(String en,String ar){return ui.t(en,ar);}
    void open(){
        if(dialog!=null && dialog.isShowing())return;
        MockLocationService.recover(a);
        aboutFallback=false;loadFailed=false;
        org.osmdroid.api.IGeoPoint c=a.map.getMapCenter();
        pickerCenter=new GeoPoint(c.getLatitude(),c.getLongitude()); pickerZoom=a.map.getZoomLevelDouble(); pickerStyle=a.store.mapStyle();
        body=ui.vbox(); render();
        dialog=a.sheet(t("Simulate location","محاكاة الموقع"),null,body,null,null);
        if(body.getParent() instanceof ScrollView){
            ScrollView scroll=(ScrollView)body.getParent();
            scroll.setScrollBarStyle(View.SCROLLBARS_INSIDE_INSET);
        }
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        handler.post(refresh);
    }
    void close(){ handler.removeCallbacks(refresh); if(dialog!=null)dialog.dismiss(); destroyMap(); }
    void dismissed(Dialog d){ if(d==dialog){handler.removeCallbacks(refresh);destroyMap();dialog=null;} }
    private void cancelLoad(){if(mapLoad!=null){mapLoad.cancel();mapLoad=null;}}
    private void destroyMap(){cancelLoad();if(preview!=null){preview.onPause();preview.onDetach();preview=null;}labels=null;mapStatus=null;loadMap=null;}
    private boolean trySettings(String action){try{a.startActivity(new Intent(action));return true;}catch(android.content.ActivityNotFoundException|SecurityException x){return false;}}
    private void developerSettings(){
        aboutFallback=!trySettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
        if(aboutFallback)render();
    }
    private void settingsCard(){
        LinearLayout card=ui.vbox();card.setPadding(ui.dp(10),ui.dp(8),ui.dp(10),ui.dp(4));
        android.graphics.drawable.GradientDrawable edge=ui.round(ui.card,11);
        edge.setStroke(ui.dp(1),ui.dark?0xff435362:0xffd3dce5);card.setBackground(edge);
        rowView(card,label(aboutFallback?t("Enable Developer options","تفعيل خيارات المطوّر"):t("Developer options","خيارات المطوّر"),15,true));
        rowView(card,label(aboutFallback?t("In About phone, tap Build number seven times. On some phones it is under Software information.","في «حول الهاتف»، اضغط على «رقم الإصدار» سبع مرات. في بعض الأجهزة، يوجد ضمن «معلومات البرنامج»."):t("Choose Survey under Select mock location app, then return here. Android settings are changed manually.","اختر تطبيق المسح ضمن «اختيار تطبيق الموقع الوهمي»، ثم عد إلى هنا. تُعدّل إعدادات أندرويد يدويًا."),13,false));
        Button primary=aboutFallback?button("Open About phone","فتح «حول الهاتف»",true,()->{if(!trySettings(Settings.ACTION_DEVICE_INFO_SETTINGS))showSettings(Settings.ACTION_SETTINGS);}):button("Open Developer options","فتح خيارات المطوّر",true,this::developerSettings);
        primary.setTag("mockDeveloperPrimary");rowView(card,primary);
        Button other=aboutFallback?button("Try Developer options again","إعادة فتح خيارات المطوّر",false,()->{aboutFallback=false;render();developerSettings();}):button("Developer options not visible?","خيارات المطوّر غير ظاهرة؟",false,()->{aboutFallback=true;render();});
        other.setTag("mockDeveloperOther");
        other.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x334c88c8),null,ui.round(0xffffffff,8)));
        other.setTextColor(ui.dark?ui.text:0xff20527e);other.setTextSize(13);
        other.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);other.setPaddingRelative(ui.dp(4),ui.dp(5),ui.dp(4),ui.dp(5));
        card.addView(other,ui.lp(-1,-2,0,2,0,0));rowView(body,card);
    }
    private void rowView(LinearLayout box,View v){box.addView(v,ui.lp(-1,-2,0,7,0,0));}
    private TextView label(String s,int n,boolean b){return ui.label(s,n,b?ui.text:ui.sub,b);}
    private Button button(String en,String ar,boolean primary,Runnable press){
        Button b=ui.button(t(en,ar),primary); b.setMinimumHeight(ui.dp(44)); b.setOnClickListener(v->press.run()); return b;
    }
    private void addLabel(String text,int n,boolean bold){rowView(body,label(text,n,bold));}
    private void setEnabled(Button b,boolean on){if(b!=null){b.setEnabled(on);b.setAlpha(on?1f:.48f);}}
    private void side(LinearLayout l,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1f);p.setMarginEnd(ui.dp(3));p.setMarginStart(ui.dp(3));l.addView(v,p);}
    private void showSettings(String action){
        try {a.startActivity(new Intent(action));}
        catch (RuntimeException x){Toast.makeText(a,t("Open this option in Android Settings.","افتح هذا الخيار من إعدادات أندرويد."),Toast.LENGTH_LONG).show();}
    }
    private void notifications(){
        if(Build.VERSION.SDK_INT>=33 && a.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},94);
        else {
            try{a.startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,a.getPackageName()));}
            catch(RuntimeException x){showSettings(Settings.ACTION_SETTINGS);}
        }
    }
    private void render(){
        if(preview!=null && shown!=MockLocationService.State.ACTIVE && shown!=MockLocationService.State.STARTING){
            org.osmdroid.api.IGeoPoint c=preview.getMapCenter();pickerCenter=new GeoPoint(c.getLatitude(),c.getLongitude());pickerZoom=preview.getZoomLevelDouble();
        }
        destroyMap(); body.removeAllViews(); start=null; undo=null; clear=null; finish=null; summary=null; status=null; explain=null; lat=null; lon=null; speed=null;
        shown=MockLocationService.state;
        if(shown==MockLocationService.State.RESET_NEEDED){
            addLabel(t("Location reset not confirmed","لم يتأكد استعادة الموقع"),16,true);
            addLabel(t("Field GPS remains paused. Check Android's mock location selection, then retry reset.","الموقع الميداني ما زال متوقفًا. راجع اختيار الموقع الوهمي في أندرويد ثم أعد محاولة الاستعادة."),14,false);
            rowView(body,button("Open Developer options","فتح خيارات المطوّر",false,()->showSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)));
            rowView(body,button("Retry reset","إعادة محاولة الاستعادة",true,()->{MockLocationService.recover(a);render();}));return;
        }
        if(MockLocationService.inFlight()){
            addLabel(t("Simulated location, not field GPS","موقع محاكى، وليس موقعًا ميدانيًا"),16,true);
            addLabel(t("Point capture and stakeout are paused until a fresh real fix.","تسجيل النقاط والتوقيع الميداني متوقفان حتى تصل قراءة حقيقية جديدة."),14,false);
            status=label("",15,true);rowView(body,status);
            insertMap(false);
            Button stop=button("Stop and reset location","إيقاف المحاكاة واستعادة الموقع",true,()->MockLocationService.requestStop(a));
            stop.setBackground(ui.round(0xff9b3031,10)); rowView(body,stop); update(); return;
        }
        status=label(stateText(),15,true);rowView(body,status);
        addLabel(t("Some apps may ignore the test location. It does not change your IP address.","قد تتجاهل بعض التطبيقات الموقع التجريبي. لا يتغيّر عنوان الإنترنت."),13,false);
        addLabel(t("On devices with Google Play services, simulation also affects all apps using Google's location service until stopped.",
                   "على الأجهزة المزودة بخدمات Google Play، تؤثر المحاكاة أيضًا على كل التطبيقات التي تستخدم خدمة الموقع من جوجل حتى إيقافها."),13,false);
        if(!MockLocationService.allowed(a))settingsCard();else aboutFallback=false;
        if(!MockLocationService.notifications(a)){
            addLabel(t("Allow the Stop notification before starting.","اسمح بإشعار الإيقاف قبل البدء."),13,false);
            rowView(body,button("Allow Stop notification","السماح بإشعار الإيقاف",false,this::notifications));
        }
        LinearLayout modes=ui.hbox();
        side(modes,button("Fixed point","موقع ثابت",!moving,()->{moving=false;pickFixed=false;render();}));
        side(modes,button("Moving route","مسار متحرك",moving,()->{moving=true;pickFixed=false;render();}));rowView(body,modes);
        if(moving){
            addLabel(t("Tap the start, then each turn in order.","اضغط على نقطة البداية، ثم على كل نقطة انعطاف بالترتيب."),14,false);
            insertMap(true);
            LinearLayout cmd=ui.hbox();
            undo=button("Undo last","تراجع",false,()->{if(!points.isEmpty()){points.remove(points.size()-1);edited();}});
            clear=button("Clear","مسح",false,()->{points.clear();edited();});
            finish=button("Finish route","إنهاء الرسم",false,()->{finished=true;update();});
            for(Button b:new Button[]{undo,clear,finish}){b.setPaddingRelative(ui.dp(5),ui.dp(8),ui.dp(5),ui.dp(8));b.setTextSize(13);}
            side(cmd,undo);side(cmd,clear);side(cmd,finish);rowView(body,cmd);
            speed=number(body,t("Speed (km/h)","السرعة (كم/ساعة)"),speedText, v->speedText=v);
            summary=label("",13,true);rowView(body,summary);
            addLabel(t("Stops at the last point or after 15 minutes, whichever comes first. No repeat.","تتوقف عند آخر نقطة أو بعد ١٥ دقيقة، أيهما أقرب. المسار لا يتكرر."),13,false);
        }else{
            LinearLayout coord=ui.hbox();LinearLayout la=ui.vbox(),lo=ui.vbox();side(coord,la);side(coord,lo);rowView(body,coord);
            lat=number(la,t("Latitude","خط العرض"),latText,v->latText=v);
            lon=number(lo,t("Longitude","خط الطول"),lonText,v->lonText=v);
            rowView(body,button(pickFixed?"Hide map":"Pick on map",pickFixed?"إخفاء الخريطة":"اختيار على الخريطة",false,()->{pickFixed=!pickFixed;render();}));
            if(pickFixed)insertMap(true);
            addLabel(t("Stops automatically after 15 minutes.","تتوقف تلقائيًا بعد ١٥ دقيقة."),13,false);
        }
        start=button("Start simulation","بدء المحاكاة",true,()->{
            MockRoute r=plan();if(r==null || (moving&&!finished))return;
            cancelLoad(); MockLocationService.begin(a,r,ui.ar);a.refreshFieldSimulation();render();
        });rowView(body,start);explain=label("",12,false);rowView(body,explain);update();
    }
    private interface Value { void accept(String s); }
    private EditText number(LinearLayout parent,String title,String initial,Value out){
        TextView l=label(title,12,false);rowView(parent,l);
        EditText e=new EditText(a);e.setId(View.generateViewId());l.setLabelFor(e.getId());e.setHint(title);
        e.setSingleLine(true);e.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);e.setTextSize(15);e.setTextColor(ui.text);e.setTextDirection(View.TEXT_DIRECTION_LTR);
        e.setHintTextColor(ui.sub);e.setHighlightColor((ui.primary&0x00FFFFFF)|0x55000000);
        e.setBackground(ui.round(ui.chip,10));e.setPadding(ui.dp(12),ui.dp(10),ui.dp(12),ui.dp(10));
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL|android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        e.setText(initial);e.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int f){} public void onTextChanged(CharSequence s,int st,int before,int c){out.accept(s.toString());if(!writing)update();} public void afterTextChanged(Editable s){}});
        rowView(parent,e);return e;
    }
    private String stateText(){
        switch(shown){
            case COMPLETED: return t("Route finished. Simulation stopped.","اكتمل المسار وتوقفت المحاكاة.");
            case TIMEOUT: return t("Time limit reached. Simulation stopped.","انتهت المهلة وتوقفت المحاكاة.");
            case STOPPED: return t("Simulation stopped.","توقفت المحاكاة.");
            case FAILED: return t("Simulation could not run. Check Android settings.","تعذّر تشغيل المحاكاة. راجع إعدادات أندرويد.");
            default: return t("Off","متوقفة");
        }
    }
    private static double parse(String s){
        StringBuilder q=new StringBuilder();for(char ch:s.trim().toCharArray()){
            int d=Character.digit(ch,10); q.append(d>=0?(char)('0'+d):(ch=='٫' || ch==','?'.':ch));}
        if(!q.toString().matches("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)"))throw new IllegalArgumentException();
        return Double.parseDouble(q.toString());
    }
    private MockRoute.Point fixed(){try{return new MockRoute.Point(parse(latText),parse(lonText));}catch(IllegalArgumentException e){return null;}}
    private MockRoute plan(){
        try{if(moving)return MockRoute.moving(points,parse(speedText));MockRoute.Point p=fixed();return p==null?null:MockRoute.fixed(p);}
        catch(IllegalArgumentException e){return null;}
    }
    private String fmt(String spec,Object... args){return String.format(ui.ar?new Locale("ar"):Locale.US,spec,args);}
    private void update(){
        if(MockLocationService.inFlight()){
            MockRoute r=MockLocationService.route;MockRoute.Sample s=MockLocationService.current;
            if(status!=null && r!=null){
                long left=shown==MockLocationService.State.ACTIVE?Math.max(0,r.stopMs-(SystemClock.elapsedRealtime()-MockLocationService.startedMs)):r.stopMs;
                String n=fmt(t("%d s left","متبقٍ %d ثانية"),(left+999)/1000);
                status.setText(s==null?t("Starting…","جارٍ البدء…"):r.moving()?fmt(t("Active · Segment %d of %d\n%.0f m of %.0f m · %.1f km/h","نشطة: المقطع %d من %d\n%.0f م من %.0f م. %.1f كم/ساعة"),s.segment(),r.segments(),s.metres(),r.metres,r.speedKmh)+"\n"+n:t("Active · Fixed point","نشطة: موقع ثابت")+"\n"+n);
                if(shown==MockLocationService.State.ACTIVE && MockLocationService.lastSentMs>=0)
                    status.append("\n"+fmt(t("Sent a test fix %.1f s ago · longest gap %.1f s","أُرسلت قراءة تجريبية منذ %.1f ث · أطول فاصل %.1f ث"),
                        Math.max(0,SystemClock.elapsedRealtime()-MockLocationService.lastSentMs)/1000.0,MockLocationService.maxSentGapMs/1000.0));
                if(shown==MockLocationService.State.ACTIVE && r.moving() && MockLocationService.fusedActive){
                    long accepted=MockLocationService.fusedAcceptedMs;
                    status.append("\n"+(accepted<0?t("Waiting for Google to accept the first test fix","بانتظار قبول جوجل أول قراءة تجريبية"):
                        fmt(t("Google accepted a test fix %.1f s ago","آخر قراءة تجريبية قبلها جوجل منذ %.1f ث"),
                            Math.max(0,SystemClock.elapsedRealtime()-accepted)/1000.0)));
                    if(MockLocationService.maxAcceptGapMs>0)
                        status.append("\n"+fmt(t("Longest wait for Google %.1f s","أطول انتظار لجوجل %.1f ث"),MockLocationService.maxAcceptGapMs/1000.0));
                }
            }
            cancelLoad();
            if(preview!=null){ if(s!=null)preview.getController().setCenter(new GeoPoint(s.point().lat(),s.point().lon())); preview.invalidate(); }return;
        }
        boolean opt=MockLocationService.allowed(a),notif=MockLocationService.notifications(a);
        // Returning from Android settings changes the gating controls without losing the draft.
        if(opt!=optAtRender || notif!=notifAtRender){optAtRender=opt;notifAtRender=notif; if(renderedOnce){render();return;}}
        renderedOnce=true;
        MockRoute r=plan();
        setEnabled(undo,!points.isEmpty());setEnabled(clear,!points.isEmpty());setEnabled(finish,points.size()>1&&!finished);
        setEnabled(start,opt&&notif&&r!=null&&(!moving||finished));
        if(summary!=null)summary.setText(r==null? t("Enter 0.1 to 300 km/h and draw at least one segment.","أدخل سرعة من ٠٫١ إلى ٣٠٠ كم/ساعة وارسم مقطعًا واحدًا على الأقل."):fmt(t("%.2f km · about %.1f min","%.2f كم في نحو %.1f دقيقة"),r.metres/1000,r.tripMs/60000.0));
        if(explain!=null)explain.setText(!opt?t("Android mock location selection required.","يلزم اختيار تطبيق الموقع الوهمي في أندرويد."):!notif?t("Stop notification is required.","إشعار الإيقاف مطلوب."):r==null?t("Enter valid coordinates or route and speed.","أدخل إحداثيات صالحة أو مسارًا وسرعة صالحين."):moving&&!finished?t("Finish the route before starting.","أنه الرسم قبل البدء."):t("For testing only. Starts only when you tap Start simulation.","للاختبار فقط. تبدأ عند الضغط على «بدء المحاكاة».") );
    }
    private boolean optAtRender,notifAtRender,renderedOnce;
    private void edited(){finished=false;update();if(preview!=null)preview.invalidate();}
    private List<MockRoute.Point> drawn(){
        if(MockLocationService.inFlight()&&MockLocationService.route!=null)return MockLocationService.route.points();
        if(moving)return points;MockRoute.Point p=fixed();return p==null?Collections.emptyList():Collections.singletonList(p);
    }
    private void insertMap(boolean editable){
        boolean noMap="nomap".equals(pickerStyle), hybrid="hybrid".equals(pickerStyle);
        OnlineTileSourceBase source=noMap || "street".equals(pickerStyle)?TileSourceFactory.MAPNIK:MainActivity.esri("EsriWorldImagery","World_Imagery",19);
        preview=new MapView(a,a.approxProvider(source,false));preview.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);preview.setMultiTouchControls(true);
        preview.setTilesScaleFactor(a.map.getTilesScaleFactor());preview.setMaxZoomLevel(a.map.getMaxZoomLevel());
        preview.getZoomController().setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER);
        preview.getMapOverlay().setEnabled(!noMap);preview.getMapOverlay().setLoadingBackgroundColor(ui.card);preview.getMapOverlay().setLoadingLineColor(ui.line);
        preview.setBackgroundColor(ui.card);
        List<OnlineTileSourceBase> sources=new ArrayList<>();if(!noMap)sources.add(source);
        if(hybrid){OnlineTileSourceBase ls=MainActivity.esri("EsriLabels","Reference/World_Boundaries_and_Places",19);sources.add(ls);
            labels=new TilesOverlay(a.approxProvider(ls,false),a);labels.setLoadingBackgroundColor(0);labels.setLoadingLineColor(0);preview.getOverlays().add(labels);}
        preview.getController().setZoom(pickerZoom); preview.getController().setCenter(pickerCenter);
        if(!noMap){
            String layer="street".equals(pickerStyle)?t("Street","تخطيط"):hybrid?t("Hybrid","هجين"):t("Satellite","واقعي");
            addLabel(t("Main map layer: ","طبقة الخريطة الرئيسية: ")+layer,12,false);
            preview.getMapOverlay().getTileStates().getRunAfters().add(()->describeMap());
            if(labels!=null)labels.getTileStates().getRunAfters().add(()->describeMap());
        }
        preview.getOverlays().add(new Overlay(){
            private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override public boolean onSingleTapConfirmed(MotionEvent e, MapView m){
                if(!editable)return false;
                if(moving&&finished)return true;
                org.osmdroid.api.IGeoPoint g=m.getProjection().fromPixels((int)e.getX(),(int)e.getY());
                MockRoute.Point q;try{q=new MockRoute.Point(g.getLatitude(),g.getLongitude());}catch(IllegalArgumentException x){return true;}
                if(moving){
                    if(points.size()>=MockRoute.MAX_POINTS)return true;
                    if(!points.isEmpty()){double d=MockRoute.gap(points.get(points.size()-1),q);if(d<.25 || d>20_000_000)return true;}
                    points.add(q);edited();
                }else{
                    writing=true;lat.setText(String.format(Locale.US,"%.6f",q.lat()));lon.setText(String.format(Locale.US,"%.6f",q.lon()));writing=false;update();
                }
                m.invalidate();return true;
            }
            @Override public void draw(Canvas c,MapView m,boolean shadow){
                if(shadow)return;List<MockRoute.Point> list=drawn();Point prev=null;
                for(int i=0;i<list.size();i++){
                    MockRoute.Point q=list.get(i);Point xy=m.getProjection().toPixels(new GeoPoint(q.lat(),q.lon()),null);
                    if(prev!=null){
                        pen.setStrokeWidth(ui.dp(3));pen.setColor(0xff336c9f);c.drawLine(prev.x,prev.y,xy.x,xy.y,pen);
                        float mx=(prev.x+xy.x)/2f,my=(prev.y+xy.y)/2f-ui.dp(13);pen.setColor(0xffffffff);c.drawCircle(mx,my,ui.dp(9),pen);
                        pen.setTextSize(ui.dp(12));pen.setColor(0xff24507b);String text=fmt("%d",i);c.drawText(text,mx-pen.measureText(text)/2,my+ui.dp(4),pen);
                    }
                    pen.setColor(0xff336c9f);c.drawCircle(xy.x,xy.y,ui.dp(5),pen);pen.setColor(0xffffffff);c.drawCircle(xy.x,xy.y,ui.dp(2),pen);prev=xy;
                }
                MockRoute.Sample s=MockLocationService.current;
                if(s!=null && MockLocationService.inFlight()){Point xy=m.getProjection().toPixels(new GeoPoint(s.point().lat(),s.point().lon()),null);pen.setColor(0xffffffff);c.drawCircle(xy.x,xy.y,ui.dp(9),pen);pen.setColor(0xff336c9f);c.drawCircle(xy.x,xy.y,ui.dp(6),pen);}
            }
        });
        LinearLayout.LayoutParams mapBounds=ui.lp(-1,ui.dp(editable?240:160),0,6,0,0);
        // A narrow strip outside the taller map still belongs to the sheet's ScrollView.
        if(editable) mapBounds.setMarginEnd(ui.dp(12));
        body.addView(preview,mapBounds);preview.onResume();
        mapStatus=label(noMap?t("No Map is selected on the main map.","خيار «بدون خريطة» محدد في الخريطة الرئيسية."):t("Checking saved map tiles…","جارٍ التحقق من أجزاء الخريطة المحفوظة…"),12,false);rowView(body,mapStatus);
        if(!noMap){
            addLabel("street".equals(pickerStyle)?t("© OpenStreetMap contributors","© مساهمو OpenStreetMap"):t("Imagery: Esri, Maxar, Earthstar Geographics","الصور: Esri وMaxar وEarthstar Geographics"),11,false);
            if(editable){
                loadMap=button("Load visible map for setup","تحميل الخريطة الظاهرة للإعداد",false,()->loadVisible(sources));rowView(body,loadMap);
                addLabel(t("Loading requests tiles for this visible area from the map provider. No downloads during simulation.","يطلب التحميل أجزاء المنطقة الظاهرة من مزوّد الخريطة. لا يتم التحميل أثناء المحاكاة."),11,false);
            }
        }
    }
    private void describeMap(){
        if(preview==null || mapStatus==null || mapLoad!=null)return;
        var ts=preview.getMapOverlay().getTileStates(); if(ts.getTotal()==0)return;
        boolean none=ts.getNotFound()>=ts.getTotal();
        boolean some=ts.getNotFound()>0 || (labels!=null && labels.getTileStates().getNotFound()>0);
        String text=none?(loadFailed?t("No tiles loaded. Check your connection or zoom in.","لم تُحمَّل الخريطة. تحقّق من الاتصال أو قرّب العرض."):t("No saved map at this view.","لا توجد خريطة محفوظة في هذا العرض.")):some?t("Part of this map view is not saved.","جزء من هذا العرض غير محفوظ."):t("Showing saved tiles from the main map layer.","تُعرض الأجزاء المحفوظة من طبقة الخريطة الرئيسية.");
        TextView target=mapStatus; if(!text.contentEquals(target.getText()))target.post(()->{if(mapStatus==target && mapLoad==null)target.setText(text);});
    }
    private void loadVisible(List<OnlineTileSourceBase> sources){
        if(preview==null || !preview.isLaidOut() || loadMap==null || mapLoad!=null || MockLocationService.inFlight())return;
        final MapView view=preview;loadFailed=false;
        mapStatus.setText(t("Loading visible map tiles…","جارٍ تحميل الأجزاء الظاهرة من الخريطة…"));loadMap.setEnabled(false);
        mapLoad=new MockMapLoad(handler,sources,view.getBoundingBox(),view.getZoomLevelDouble(),count->{
            if(preview!=view || mapLoad==null || MockLocationService.inFlight())return;
            mapLoad=null;loadFailed=count==0;loadMap.setEnabled(true);preview.getTileProvider().clearTileCache();
            if(labels!=null) { /* Rebuild both offline layers to replace cached misses. */ render(); }
            else {mapStatus.setText(count>0?t("Checking saved map tiles…","جارٍ التحقق من أجزاء الخريطة المحفوظة…"):t("No tiles loaded. Check your connection or zoom in.","لم تُحمَّل الخريطة. تحقّق من الاتصال أو قرّب العرض."));view.invalidate();}
        });mapLoad.start();
    }

}
