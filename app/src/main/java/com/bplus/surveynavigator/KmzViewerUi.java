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
    boolean isOpen() { return mapDialog != null && mapDialog.isShowing(); }
    void gps(Location fix) { if (isOpen() && follow != null) follow.fixChanged(fix); }
    void activityPaused() { if (follow != null) { follow.pause(); follow.fixChanged(null); } }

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
    private void open(KmzViewLibrary.Scene scene){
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
        KmzPropertiesCard card=new KmzPropertiesCard(activity,scene,()->{holder[0].clearSelection();cardClosed(surface);});
        KmzPreviewMap map=holder[0]=new KmzPreviewMap(activity,scene,(feature,tapY)->{
            boolean opening=card.getVisibility()!=View.VISIBLE;card.show(feature);
            if(opening&&feature!=null)surface.post(()->{
                if(card.getVisibility()==View.VISIBLE&&card.getHeight()>0&&tapY>card.getTop()-u.dp(24))
                    holder[0].scrollBy(0,tapY-Math.max(u.dp(35),card.getTop()-u.dp(38)));
            });
        });
        TextView status=u.label(map.sourceLabel()+" · "+counts(scene.info.points,scene.info.lines),13,u.sub,false);
        root.addView(status,u.lp(-1,-2,0,0,0,8));
        if(scene.info.legacy||scene.info.lines==0){
            String note=scene.info.legacy?u.t("Older preview. Reopen the original KMZ for geometry and properties.","هذه معاينة سابقة. أعد فتح ملف KMZ الأصلي لعرض العناصر والخصائص.")
                    :u.t("No lines or boundaries were read from this file.","لم تُقرأ خطوط أو حدود من هذا الملف.");
            root.addView(u.label(note,13,u.sub,false),u.lp(-1,-2,0,0,0,7));
        }
        surface.addView(map,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout controls=u.vbox();
        FrameLayout locate = tile("loc", "kmz-locate-follow");
        PreviewFollow session = new PreviewFollow(map, locate);
        follow = session;
        locate.setOnClickListener(v -> session.locate());
        locate.setOnLongClickListener(v -> { session.toggle(); return true; });
        map.onManualCamera(session::pause);
        controls.addView(locate,u.lp(u.dp(48),u.dp(48),0,0,0,5));
        FrameLayout fit = tile("fit", "kmz-fit-file");
        fit.setOnClickListener(v -> { session.stop(); map.reset(); });
        map.fitIcon(new FitCameraIcon(map, fit, (Icon)fit.getChildAt(0), u, "Fit file", "عرض الملف كاملًا"));
        controls.addView(fit,u.lp(u.dp(48),u.dp(48),0,0,0,5));
        for(String symbol:new String[]{"+","−"}) {
            TextView c=u.label(symbol,19,u.primary,true);c.setGravity(Gravity.CENTER);c.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);c.setBackground(u.round(u.card,8));
            c.setTag(symbol.equals("+")?"kmz-zoom-in":"kmz-zoom-out");
            c.setContentDescription(symbol.equals("+")?u.t("Zoom in","تكبير"):u.t("Zoom out","تصغير"));
            c.setOnClickListener(v->{session.pause();map.changeZoom(symbol.equals("+")?1.5f:1/1.5f);});
            controls.addView(c,u.lp(u.dp(48),u.dp(48),0,0,0,5));
        }
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-2,-2,Gravity.LEFT|Gravity.BOTTOM);cp.leftMargin=u.dp(8);cp.bottomMargin=u.dp(8);surface.addView(controls,cp);
        ElementLabelMenu labels=previewLabels=new ElementLabelMenu(u,activity.store.prefs,ElementLabelMode.PREVIEW,()->{
            map.labelMode(ElementLabelMode.read(activity.store.prefs,ElementLabelMode.PREVIEW),activity.store.prefs.contains(ElementLabelMode.PREVIEW));surface.invalidate();
        });
        map.labelMode(ElementLabelMode.read(activity.store.prefs,ElementLabelMode.PREVIEW),activity.store.prefs.contains(ElementLabelMode.PREVIEW));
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
            for(int i=0;i<controls.getChildCount();i++){
                View button=controls.getChildAt(i);
                Rect cell=new Rect(controls.getLeft()+button.getLeft(),controls.getTop()+button.getTop(),controls.getLeft()+button.getRight(),controls.getTop()+button.getBottom());
                boolean hidden=(card.getVisibility()==View.VISIBLE&&controls.getTop()+button.getBottom()>card.getTop())||Rect.intersects(cell,labels.bounds);
                int visibility=hidden?View.INVISIBLE:View.VISIBLE;
                if(button.getVisibility()!=visibility)button.setVisibility(visibility);
                if(!hidden)obstacles.add(cell);
            }
            map.labelObstacles(obstacles);return true;
        });
        root.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
        root.addView(u.label(u.t("Map tiles depend on availability. The project is unchanged.","تظهر خريطة الأساس حسب توفرها. لم يتغير المشروع."),13,u.sub,false),u.lp(-1,-2,0,9,0,0));
        mapDialog=dialog;dialog.setOnDismissListener(d->{labels.close();session.dispose();map.onDetach();if(mapDialog==dialog){mapDialog=null;follow=null;previewLabels=null;}});
        dialog.setContentView(root);Window w=dialog.getWindow();w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));dialog.show();w.setLayout(-1,-1);
    }
    private FrameLayout tile(String glyph, String tag) {
        Ui u=ui(); FrameLayout b=new FrameLayout(activity); b.setTag(tag);
        b.setBackground(u.round(u.card,8));
        b.addView(new Icon(activity,glyph,u.primary),new FrameLayout.LayoutParams(u.dp(23),u.dp(23),Gravity.CENTER));
        return b;
    }
    /** Only the foreground preview camera listens to follow; no project or library state is written. */
    private final class PreviewFollow {
        final KmzPreviewMap map;
        final FrameLayout button;
        private boolean requested, paused, showMarker, pendingLocate, disposed;
        private final Runnable expire = () -> fixChanged(null);
        PreviewFollow(KmzPreviewMap map, FrameLayout button) { this.map=map; this.button=button; paint(); }
        private boolean active() { return requested && !paused; }
        private void paint() {
            Ui u=ui(); ((Icon)button.getChildAt(0)).setColor(active()?MainActivity.FOLLOW_RED:u.primary);
            button.setSelected(active());
            button.setContentDescription(u.t("My location. Hold to toggle auto-follow", "موقعي. اضغط مطولًا لتبديل التتبع التلقائي"));
            if (android.os.Build.VERSION.SDK_INT >= 30) button.setStateDescription(active() ? u.t("Auto-follow on", "التتبع التلقائي مفعّل")
                    : paused ? u.t("Auto-follow paused", "التتبع التلقائي متوقف مؤقتًا") : u.t("Auto-follow off", "التتبع التلقائي متوقف"));
        }
        void locate() {
            if (requested) paused=false;
            showMarker=true; pendingLocate=true; paint();
            Location fix=activity.previewLocation();
            if (fix==null) {
                message("Waiting for GPS", "بانتظار إشارة الموقع"); activity.preparePreviewLocation();
            } else fixChanged(fix);
        }
        void toggle() {
            if (requested) { stop(); message("Auto-follow off", "أُوقف التتبع التلقائي"); return; }
            requested=true; paused=false; showMarker=true; pendingLocate=false; paint();
            Location fix=activity.previewLocation();
            if (fix==null) {
                message("Auto-follow on. Waiting for GPS", "فُعّل التتبع التلقائي. بانتظار إشارة الموقع"); activity.preparePreviewLocation();
            } else { fixChanged(fix); message("Auto-follow on", "فُعّل التتبع التلقائي"); }
        }
        void pause() { pendingLocate=false; if (active()) { paused=true; paint(); } }
        void stop() { requested=false; paused=false; pendingLocate=false; paint(); }
        void dispose() { disposed=true; map.removeCallbacks(expire); }
        void fixChanged(Location fix) {
            if (disposed || !showMarker) return;
            map.removeCallbacks(expire);
            if (fix==null) { map.gps(null); return; }
            long age=Math.max(0,android.os.SystemClock.elapsedRealtimeNanos()-fix.getElapsedRealtimeNanos());
            map.postDelayed(expire,Math.max(1,(60_000_000_000L-age)/1_000_000L));
            GeoPoint p=new GeoPoint(Math.max(-85.05112878,Math.min(85.05112878,fix.getLatitude())),fix.getLongitude());
            map.gps(p);
            if (map.isTouchInProgress()) return;
            if (pendingLocate) { pendingLocate=false; map.getController().setZoom(19.0); map.getController().setCenter(p); }
            else if (active()) map.getController().setCenter(p);
        }
    }
    private static void cardClosed(FrameLayout surface){
        KmzPropertiesCard card=surface.findViewWithTag("kmz-properties-card");if(card!=null)card.show(null);
    }
}
