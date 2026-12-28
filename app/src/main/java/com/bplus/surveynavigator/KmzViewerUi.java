// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Rect;
import android.location.Location;
import org.osmdroid.util.GeoPoint;
import java.util.ArrayList;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** An isolated map and a device-local list, independent of the open project. */
final class KmzViewerUi {
    private static final Executor IO=Executors.newSingleThreadExecutor();
    private final MainActivity activity;
    private final KmzViewLibrary library;
    private Dialog mapDialog;
    private PreviewFollow follow;
    private PreviewHeading heading;
    boolean isOpen() { return mapDialog != null && mapDialog.isShowing(); }
    void gps(Location fix) { if (isOpen() && follow != null) follow.fixChanged(fix); }
    void activityPaused() { if (follow != null) { follow.map.clearTouch(); follow.fixChanged(null); follow.map.onPause(); } }
    void activityResumed(){if(isOpen()&&follow!=null)follow.map.onResume();}
    void phoneHeading(float degrees){if(isOpen()&&heading!=null)heading.apply(degrees);}

    private Ui ui(){return activity.ui;}
    KmzViewerUi(MainActivity a){activity=a;library=new KmzViewLibrary(a.getNoBackupFilesDir());}
    private void post(Runnable r){activity.runOnUiThread(()->{if(!activity.isFinishing()&&!activity.isDestroyed())r.run();});}
    private void message(String en,String ar){post(()->Toast.makeText(activity,ui().t(en,ar),Toast.LENGTH_LONG).show());}
    String counts(int points,int lines){return ui().t("Points: ","النقاط: ")+points+" · "+ui().t("Lines and outlines: ","الخطوط والحدود: ")+lines;}
    void saveAndOpen(String name,Importer.Result result){
        IO.execute(()->{
            try {KmzViewLibrary.Scene scene=library.save(name,result);post(()->open(scene));}
            catch(KmzViewLibrary.Full ex){message("The preview is too large or the list is full. Remove an old view or choose a smaller file.","المعاينة كبيرة أو القائمة ممتلئة. أزل عرضًا قديمًا أو اختر ملفًا أصغر.");}
            catch(IOException ex){message("Could not save this view", "تعذر حفظ نسخة العرض");}
        });
    }
    void list(){IO.execute(()->{List<KmzViewLibrary.Entry> entries=library.list();post(()->list(entries));});}
    private void list(List<KmzViewLibrary.Entry> entries){
        Ui u=ui();LinearLayout body=u.vbox();Dialog[] dialog=new Dialog[1];
        TextView summary=u.label(u.t("Local copies for viewing only. Nothing is added to the project.","تُحفظ نسخ العرض على هذا الجهاز فقط ولا تُضاف إلى المشروع."),13,u.sub,false);
        body.addView(summary,u.lp(-1,-2,0,5,0,8));
        if(entries.isEmpty())body.addView(u.label(u.t("No saved views yet", "لا توجد معاينات محفوظة بعد"),14,u.sub,false));
        for(KmzViewLibrary.Entry entry:entries){
            LinearLayout row=u.hbox();row.setGravity(Gravity.CENTER_VERTICAL);row.setBackground(u.round(u.chip,12));
            LinearLayout label=u.vbox();label.setPaddingRelative(u.dp(10),u.dp(8),u.dp(5),u.dp(8));
            TextView title=u.label(entry.name,15,u.text,true);title.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);label.addView(title);
            label.addView(u.label(counts(entry.points,entry.lines)+(entry.legacy?u.t(" · Older preview"," · معاينة سابقة"):""),12,u.sub,false));row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            label.setOnClickListener(v->{dialog[0].dismiss();IO.execute(()->{
                try {KmzViewLibrary.Scene scene=library.read(entry.key);post(()->open(scene));}
                catch(IOException ex){message("Could not open this saved view", "تعذر فتح نسخة العرض");}
            });});
            TextView more=u.label("⋯",20,u.primary,true);more.setGravity(Gravity.CENTER);more.setContentDescription(u.t("Options for ","خيارات ")+entry.name);
            row.addView(more,new LinearLayout.LayoutParams(u.dp(48),u.dp(48)));
            more.setOnClickListener(v->u.dlg(activity).setTitle(u.t("Remove this view?", "إزالة نسخة العرض؟"))
                .setMessage(u.t("Only the local preview will be removed. The original file and project will not change.","ستُزال نسخة العرض المحلية فقط، ولن يتغير الملف الأصلي أو المشروع."))
                .setNegativeButton(u.t("Cancel", "إلغاء"),null).setPositiveButton(u.t("Remove view", "إزالة من القائمة"),(d,which)->{
                    dialog[0].dismiss();IO.execute(()->{try{library.remove(entry.key);}catch(IOException ex){message("Could not remove this view","تعذرت إزالة نسخة العرض");}list();});
                }).show());
            body.addView(row,u.lp(-1,-2,0,0,0,6));
        }
        Button pick=u.button(u.t("Choose a file to view", "اختيار ملف للعرض"),false);
        pick.setOnClickListener(v->{dialog[0].dismiss();activity.pickKmzForView();});body.addView(pick,u.lp(-1,-2,0,8,0,5));
        dialog[0]=activity.sheet(u.t("View-only files", "ملفات العرض فقط"),null,body,null,null);
    }
    void close(){if(mapDialog!=null)mapDialog.dismiss();}
    ElementLabelMenu previewLabels;
    void openDrawing(CadPreviewData cad){
        if(cad.scene.points.isEmpty()&&cad.scene.lines.isEmpty()&&cad.insertAnchors.isEmpty()){
            message("No drawing elements fit this coordinate system","لا توجد عناصر رسم صالحة في نظام الإحداثيات هذا");return;
        }
        open(cad.scene,cad);
    }
    private void open(KmzViewLibrary.Scene scene){open(scene,null);}
    private void open(KmzViewLibrary.Scene scene,CadPreviewData drawing){
        close();
        Ui u=ui();Dialog dialog=new Dialog(activity);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root=u.vbox();root.setBackgroundColor(u.card);root.setLayoutDirection(u.ar?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);
        root.setPadding(u.dp(14),u.dp(14),u.dp(14),u.dp(12));
        LinearLayout bar=u.hbox();bar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles=u.vbox();titles.addView(u.label(u.t("View only", "عرض فقط"),12,u.primary,true));
        TextView file=u.label(scene.info.name,18,u.text,true);file.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);file.setMaxLines(2);file.setEllipsize(android.text.TextUtils.TruncateAt.END);titles.addView(file);
        bar.addView(titles,new LinearLayout.LayoutParams(0,-2,1));Button close=u.button(u.t("Close view", "إغلاق العرض"),false);
        close.setOnClickListener(v->dialog.dismiss());bar.addView(close);root.addView(bar,u.lp(-1,-2,0,0,0,10));
        FrameLayout surface=new FrameLayout(activity);surface.setBackground(u.round(u.chip,12));surface.setClipToOutline(true);
        KmzPreviewMap[] holder=new KmzPreviewMap[1];
        KmzPropertiesCard card=new KmzPropertiesCard(activity,scene,drawing,()->{holder[0].clearSelection();cardClosed(surface);});
        KmzPreviewMap map=holder[0]=new KmzPreviewMap(activity,scene,(feature,tapY)->{
            if(feature!=null){View sc=surface.findViewWithTag("kmz-spot-card");if(sc!=null&&sc.getVisibility()==View.VISIBLE){sc.setVisibility(View.GONE);holder[0].spot(null);}}   // one panel at a time
            boolean opening=card.getVisibility()!=View.VISIBLE;card.show(feature);
            if(opening&&feature!=null)surface.post(()->{
                if(card.getVisibility()==View.VISIBLE&&card.getHeight()>0&&tapY>card.getTop()-u.dp(24))
                    holder[0].scrollBy(0,tapY-Math.max(u.dp(35),card.getTop()-u.dp(38)));
            });
        },drawing);
        TextView status=u.label(map.sourceLabel()+" · "+counts(scene.info.points,scene.info.lines),13,u.sub,false);
        root.addView(status,u.lp(-1,-2,0,0,0,8));
        if(drawing==null&&(scene.info.legacy||scene.info.lines==0)){
            String note=scene.info.legacy?u.t("Older preview. Reopen the original KMZ for geometry and properties.","هذه معاينة سابقة. أعد فتح ملف KMZ الأصلي لعرض العناصر والخصائص.")
                    :u.t("No lines or boundaries were read from this file.","لم تُقرأ خطوط أو حدود من هذا الملف.");
            root.addView(u.label(note,13,u.sub,false),u.lp(-1,-2,0,0,0,7));
        }
        surface.addView(map,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout spotCard=u.vbox();   // long press on the map: the location card (Basem, Dec 27)
        spotCard.setTag("kmz-spot-card");spotCard.setBackground(u.round(u.card|0xff000000,14));spotCard.setElevation(u.dp(6));
        spotCard.setPadding(u.dp(14),u.dp(8),u.dp(14),u.dp(10));spotCard.setVisibility(View.GONE);
        FrameLayout.LayoutParams spotParams=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        spotParams.setMargins(u.dp(6),0,u.dp(6),u.dp(6));surface.addView(spotCard,spotParams);
        map.spotPress((lat,lon)->{
            card.show(null);
            spotCard.removeAllViews();
            SpotCard.fill(activity,spotCard,lat,lon,activity.store.crsKey(),()->{spotCard.setVisibility(View.GONE);map.spot(null);});
            spotCard.setVisibility(View.VISIBLE);
        });
        FrameLayout north=new FrameLayout(activity);
        NorthControl dial=new NorthControl(activity,u);
        north.addView(dial,new FrameLayout.LayoutParams(u.dp(46),u.dp(46),Gravity.TOP|Gravity.LEFT));
        TextView reset=NorthControl.resetButton(u);
        FrameLayout.LayoutParams resetCell=new FrameLayout.LayoutParams(u.dp(46),u.dp(44),Gravity.TOP|Gravity.LEFT);resetCell.topMargin=u.dp(52);north.addView(reset,resetCell);
        PreviewHeading orientation=heading=new PreviewHeading(map,dial);
        dial.setTag("view-heading-mode");reset.setTag("view-heading-reset");
        dial.setOnClickListener(v->orientation.tap());reset.setOnClickListener(v->orientation.reset());
        FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(u.dp(46),u.dp(96),Gravity.TOP|Gravity.LEFT);
        hp.topMargin=u.dp(8);hp.leftMargin=u.dp(9);surface.addView(north,hp);
        LinearLayout controls=u.vbox();
        FrameLayout measureTile=tile("ruler","kmz-measure");
        measureTile.setContentDescription(u.t("Measure","قياس"));
        controls.addView(measureTile,u.lp(u.dp(48),u.dp(48),0,0,0,5));
        FrameLayout locate = tile("loc", "kmz-locate-follow");
        PreviewFollow session = new PreviewFollow(map, locate);
        follow = session;
        locate.setOnClickListener(v -> session.press(false));
        locate.setOnLongClickListener(v -> { session.press(true); return true; });
        controls.addView(locate,u.lp(u.dp(48),u.dp(48),0,0,0,5));
        FrameLayout fit = tile("fit", "kmz-fit-file");
        fit.setOnClickListener(v -> { session.camera.manualFraming(map.hasGeometryToFit()); map.reset(); });
        map.fitIcon(new FitCameraIcon(map, fit, (Icon)fit.getChildAt(0), u, "Fit file", "عرض الملف كاملًا"));
        controls.addView(fit,u.lp(u.dp(48),u.dp(48),0,0,0,5));
        for(String symbol:new String[]{"+","−"}) {
            TextView c=u.label(symbol,19,u.primary,true);c.setGravity(Gravity.CENTER);c.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);c.setBackground(u.round(u.card,8));
            c.setTag(symbol.equals("+")?"kmz-zoom-in":"kmz-zoom-out");
            c.setContentDescription(symbol.equals("+")?u.t("Zoom in","تكبير"):u.t("Zoom out","تصغير"));
            c.setOnClickListener(v->{session.camera.userMovedMap();map.changeZoom(symbol.equals("+")?1.5f:1/1.5f);});
            controls.addView(c,u.lp(u.dp(48),u.dp(48),0,0,0,5));
        }
        LinearLayout submenu=new LinearLayout(activity);submenu.setOrientation(LinearLayout.VERTICAL);submenu.setTag("kmz-measure-menu");submenu.setVisibility(View.GONE);
        FrameLayout lengthTile=tile("measure-length","kmz-measure-length"),areaTile=tile("measure-area","kmz-measure-area");
        lengthTile.setContentDescription(u.t("Length","الطول"));areaTile.setContentDescription(u.t("Area","المساحة"));
        submenu.addView(lengthTile,u.lp(u.dp(48),u.dp(48),0,0,0,5));submenu.addView(areaTile,u.lp(u.dp(48),u.dp(48),0,0,0,0));
        surface.addView(submenu,new FrameLayout.LayoutParams(-2,-2,Gravity.LEFT|Gravity.TOP));
        android.graphics.drawable.GradientDrawable measureOpen=u.round(u.dark?0xFF1F2A34:0xFFE8F1FB,8);measureOpen.setStroke(u.dp(1.5f),u.primary);
        Runnable syncMeasure=()->{
            measureTile.setBackground(submenu.getVisibility()==View.VISIBLE?measureOpen:u.round(u.card,8));
            FrameLayout[] tiles={lengthTile,areaTile};
            KmzPreviewMap.Measure[] modes={KmzPreviewMap.Measure.LENGTH,KmzPreviewMap.Measure.AREA};
            for(int i=0;i<2;i++){
                boolean on=map.measureMode()==modes[i];
                tiles[i].setBackground(on?u.round(u.primary,8):u.round(u.card,8));
                ((Icon)tiles[i].getChildAt(0)).setColor(on?u.onPrimary:u.primary);
            }
        };
        map.measureSync(syncMeasure);
        measureTile.setOnClickListener(v->{
            boolean open=submenu.getVisibility()!=View.VISIBLE;
            submenu.setVisibility(open?View.VISIBLE:View.GONE);
            if(!open&&map.measureMode()!=KmzPreviewMap.Measure.OFF)map.measureMode(KmzPreviewMap.Measure.OFF);
            syncMeasure.run();
        });
        lengthTile.setOnClickListener(v->{toggleMeasure(map,KmzPreviewMap.Measure.LENGTH);syncMeasure.run();});
        areaTile.setOnClickListener(v->{toggleMeasure(map,KmzPreviewMap.Measure.AREA);syncMeasure.run();});
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-2,-2,Gravity.LEFT|Gravity.BOTTOM);cp.leftMargin=u.dp(8);cp.bottomMargin=u.dp(8);surface.addView(controls,cp);
        ElementLabelMenu labels=previewLabels=new ElementLabelMenu(u,activity.store.prefs,ElementLabelMode.PREVIEW,()->{
            map.labelChoices(ElementLabelChoices.read(activity.store.prefs,ElementLabelMode.PREVIEW));
            map.drawingTextHidden(activity.store.prefs.getBoolean(ElementLabelMenu.DRAWING_TEXT_HIDE,false));surface.invalidate();
        }).drawingText(drawing!=null&&!drawing.annotations.isEmpty());
        map.labelChoices(ElementLabelChoices.read(activity.store.prefs,ElementLabelMode.PREVIEW));
        map.drawingTextHidden(activity.store.prefs.getBoolean(ElementLabelMenu.DRAWING_TEXT_HIDE,false));
        FrameLayout labelButton=tile("element-labels","kmz-element-labels");labels.describe(labelButton);
        labelButton.setOnClickListener(v->labels.open(surface,v));
        FrameLayout.LayoutParams labelLayout=new FrameLayout.LayoutParams(u.dp(48),u.dp(48),Gravity.RIGHT|Gravity.BOTTOM);
        labelLayout.rightMargin=u.dp(8);labelLayout.bottomMargin=u.dp(13);surface.addView(labelButton,labelLayout);
        FrameLayout.LayoutParams cardParams=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        cardParams.setMargins(u.dp(6),0,u.dp(6),u.dp(6));surface.addView(card,cardParams);
        surface.addOnLayoutChangeListener((v,left,top,right,bottom,ol,ot,or,ob)->card.capHeight((int)((bottom-top)*.66f)));
        surface.getViewTreeObserver().addOnPreDrawListener(()->{
            ArrayList<Rect> obstacles=new ArrayList<>();
            if(card.getVisibility()==View.VISIBLE)obstacles.add(new Rect(card.getLeft(),card.getTop(),card.getRight(),card.getBottom()));
            if(!labels.bounds.isEmpty())obstacles.add(new Rect(labels.bounds));
            Rect labelsTile=new Rect(labelButton.getLeft(),labelButton.getTop(),labelButton.getRight(),labelButton.getBottom());
            boolean hideLabelTile=card.getVisibility()==View.VISIBLE&&labelButton.getBottom()>card.getTop();
            if(labelButton.getVisibility()!=(hideLabelTile?View.INVISIBLE:View.VISIBLE))labelButton.setVisibility(hideLabelTile?View.INVISIBLE:View.VISIBLE);
            if(!hideLabelTile)obstacles.add(labelsTile);
            // In very short windows move the pair into the free column; leave the original rail fixed.
            int nx=hp.leftMargin;
            if(north.getBottom()+u.dp(4)>controls.getTop())nx=controls.getRight()+u.dp(6);
            north.offsetLeftAndRight(nx-north.getLeft());
            for(int i=0;i<north.getChildCount();i++){
                View button=north.getChildAt(i);Rect cell=new Rect(north.getLeft()+button.getLeft(),north.getTop()+button.getTop(),north.getLeft()+button.getRight(),north.getTop()+button.getBottom());
                boolean hidden=(card.getVisibility()==View.VISIBLE&&cell.bottom>card.getTop())||Rect.intersects(cell,labels.bounds);
                int vis=hidden?View.INVISIBLE:View.VISIBLE;if(button.getVisibility()!=vis)button.setVisibility(vis);
                if(!hidden)obstacles.add(cell);
            }
            for(int i=0;i<controls.getChildCount();i++){
                View button=controls.getChildAt(i);
                Rect cell=new Rect(controls.getLeft()+button.getLeft(),controls.getTop()+button.getTop(),controls.getLeft()+button.getRight(),controls.getTop()+button.getBottom());
                boolean hidden=(card.getVisibility()==View.VISIBLE&&controls.getTop()+button.getBottom()>card.getTop())||Rect.intersects(cell,labels.bounds);
                int visibility=hidden?View.INVISIBLE:View.VISIBLE;
                if(button.getVisibility()!=visibility)button.setVisibility(visibility);
                if(!hidden)obstacles.add(cell);
            }
            if(submenu.getVisibility()==View.VISIBLE){
                int sx=controls.getLeft()+measureTile.getRight()+u.dp(6);
                int sy=controls.getTop()+measureTile.getTop()+measureTile.getHeight()/2-submenu.getHeight()/2;
                submenu.offsetLeftAndRight(sx-submenu.getLeft());submenu.offsetTopAndBottom(sy-submenu.getTop());
                for(int i=0;i<submenu.getChildCount();i++){
                    View button=submenu.getChildAt(i);
                    Rect cell=new Rect(submenu.getLeft()+button.getLeft(),submenu.getTop()+button.getTop(),submenu.getLeft()+button.getRight(),submenu.getTop()+button.getBottom());
                    boolean hidden=(card.getVisibility()==View.VISIBLE&&cell.bottom>card.getTop())||Rect.intersects(cell,labels.bounds);
                    int visibility=hidden?View.INVISIBLE:View.VISIBLE;
                    if(button.getVisibility()!=visibility)button.setVisibility(visibility);
                    if(!hidden)obstacles.add(cell);
                }
            }
            map.labelObstacles(obstacles);return true;
        });
        root.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
        root.addView(u.label(u.t("Map tiles depend on availability. The project is unchanged.","تظهر خريطة الأساس حسب توفرها. لم يتغير المشروع."),13,u.sub,false),u.lp(-1,-2,0,9,0,0));
        mapDialog=dialog;dialog.setOnDismissListener(d->{labels.close();session.dispose();map.onPause();map.onDetach();if(mapDialog==dialog){mapDialog=null;follow=null;heading=null;previewLabels=null;}});
        dialog.setContentView(root);Window w=dialog.getWindow();w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));dialog.show();w.setLayout(-1,-1);map.onResume();
    }
    private static void toggleMeasure(KmzPreviewMap map,KmzPreviewMap.Measure mode){
        if(map.measureMode()==mode){map.clearMeasurements();map.measureMode(KmzPreviewMap.Measure.OFF);}
        else map.measureMode(mode);
    }
    private FrameLayout tile(String glyph, String tag) {
        Ui u=ui(); FrameLayout b=new FrameLayout(activity); b.setTag(tag);
        b.setBackground(u.round(u.card,8));
        b.addView(new Icon(activity,glyph,u.primary),new FrameLayout.LayoutParams(u.dp(23),u.dp(23),Gravity.CENTER));
        return b;
    }
    private final class PreviewHeading {
        final KmzPreviewMap map;final NorthControl dial;final MapHeading state=new MapHeading();
        PreviewHeading(KmzPreviewMap map,NorthControl dial){this.map=map;this.dial=dial;map.enableTwist(state::allowsTwist,dial::orientation);}
        void tap(){
            if(state.next()==MapHeading.Mode.FOLLOW_PHONE&&!activity.phoneHeadingAvailable()){
                Toast.makeText(activity,ui().t("Phone heading sensor unavailable","مستشعر اتجاه الهاتف غير متاح"),Toast.LENGTH_SHORT).show();return;
            }
            state.tap();dial.mode(state.mode());
            if(state.mode()==MapHeading.Mode.LOCK_NORTH){map.resetNorth();return;}
            float bearing=activity.currentPhoneHeading();
            if(Float.isFinite(bearing))apply(bearing);
            else {
                activity.preparePreviewLocation();
                Toast.makeText(activity,ui().t("Waiting for phone heading and GPS","بانتظار اتجاه الهاتف وإشارة GPS"),Toast.LENGTH_SHORT).show();
            }
        }
        void reset(){state.reset();dial.mode(state.mode());map.resetNorth();}
        void apply(float bearing){
            if(state.mode()!=MapHeading.Mode.FOLLOW_PHONE||!activity.mainMapForeground()||!Float.isFinite(bearing))return;
            float angle=MapHeading.mapAngle(bearing);
            if(Math.abs(MapHeading.delta(angle,map.getMapOrientation()))>=.8f)map.setMapOrientation(angle);
        }
    }
    /** Only the foreground preview camera listens to follow; no project or library state is written. */
    private final class PreviewFollow {
        final KmzPreviewMap map;
        final MapFollow camera;
        private boolean showMarker, disposed;
        private final Runnable expire = () -> fixChanged(null);
        PreviewFollow(KmzPreviewMap map, FrameLayout button) {
            this.map=map;
            camera=new MapFollow(map,button,ui(),() -> !disposed && activity.mainMapForeground(),
                    activity::previewLocation,activity::waitForMapFix);
        }
        void press(boolean longPress) {
            showMarker=true;
            if (longPress) camera.hold(); else camera.tap();
            updateMarker(activity.previewLocation());
        }
        void dispose() { disposed=true; map.clearTouch(); map.removeCallbacks(expire); }
        void fixChanged(Location fix) {
            updateMarker(fix);
            if (!disposed) camera.onFix(fix);
        }
        private void updateMarker(Location fix) {
            if (disposed || !showMarker) return;
            map.removeCallbacks(expire);
            if (fix==null) { map.gps(null); return; }
            long age=Math.max(0,android.os.SystemClock.elapsedRealtimeNanos()-fix.getElapsedRealtimeNanos());
            map.postDelayed(expire,Math.max(1,(60_000_000_000L-age)/1_000_000L));
            GeoPoint p=new GeoPoint(Math.max(-85.05112878,Math.min(85.05112878,fix.getLatitude())),fix.getLongitude());
            map.gps(p);
        }
    }
    private static void cardClosed(FrameLayout surface){
        KmzPropertiesCard card=surface.findViewWithTag("kmz-properties-card");if(card!=null)card.show(null);
    }
}
