// Survey Navigator - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;

/** Scrollable, non-dimming viewport-bounded menu shared by the two maps. */
final class ElementLabelMenu {
    private final Ui ui;
    private final SharedPreferences prefs;
    private final String key;
    private final Runnable refresh;
    final Rect bounds = new Rect(); // Coordinates local to the map surface.
    PopupWindow popup;
    ElementLabelMenu(Ui u, SharedPreferences p, String k, Runnable r) { ui=u; prefs=p; key=k; refresh=r; }
    void close() { if(popup!=null)popup.dismiss(); }
    void describe(View button) {
        String mode=ElementLabelMode.read(prefs,key).title(ui);
        button.setContentDescription(ui.t("Element labels", "تسميات العناصر") + ": " + mode);
        if(android.os.Build.VERSION.SDK_INT>=30)button.setStateDescription(mode);
        View icon=((FrameLayout)button).getChildAt(0);
        if(icon instanceof Icon)((Icon)icon).setColor(ElementLabelMode.read(prefs,key)==ElementLabelMode.HIDE?ui.sub:ui.primary);
    }
    void open(View surface,View anchor){open(surface,anchor,0,0);}
    void open(View surface, View anchor,int topInset,int bottomInset) {
        if(popup!=null){close();return;}
        if(!anchor.isShown()||surface.getWidth()<ui.dp(100)||surface.getHeight()<ui.dp(80))return;
        int[] origin=new int[2],screen=new int[2],a=new int[2];
        surface.getLocationInWindow(origin);surface.getLocationOnScreen(screen);anchor.getLocationInWindow(a);
        Rect visible=new Rect();surface.getWindowVisibleDisplayFrame(visible);
        visible.offset(-screen[0],-screen[1]);
        Rect viewport=new Rect(0,0,surface.getWidth(),surface.getHeight());
        if(!visible.isEmpty()&&!viewport.intersect(visible))return;
        viewport.inset(ui.dp(8),ui.dp(8));
        viewport.top=Math.max(viewport.top,topInset+ui.dp(6));
        viewport.bottom=Math.min(viewport.bottom,surface.getHeight()-bottomInset-ui.dp(6));
        if(viewport.isEmpty())return;
        Rect button=new Rect(a[0]-origin[0],a[1]-origin[1],a[0]-origin[0]+anchor.getWidth(),a[1]-origin[1]+anchor.getHeight());
        int pointer=ui.dp(11), gap=ui.dp(3);
        LinearLayout content=ui.vbox();content.setPadding(ui.dp(12),ui.dp(10),ui.dp(12),ui.dp(7));
        content.setLayoutDirection(ui.ar?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);
        content.addView(ui.label(ui.t("Element labels","تسميات العناصر"),16,ui.text,true),ui.lp(-1,-2,0,3,0,4));
        ElementLabelMode current=ElementLabelMode.read(prefs,key);
        for(ElementLabelMode mode:ElementLabelMode.values()){
            boolean on=mode==current;
            LinearLayout row=ui.hbox();row.setMinimumHeight(ui.dp(48));row.setPadding(ui.dp(10),ui.dp(6),ui.dp(10),ui.dp(6));
            if(on)row.setBackground(ui.round(ui.chip,9));
            row.addView(ui.label(mode.title(ui),14,ui.text,on),new LinearLayout.LayoutParams(0,-2,1));
            if(on)row.addView(new Icon(ui.ctx,"check",ui.primary),new LinearLayout.LayoutParams(ui.dp(20),ui.dp(20)));
            row.setTag("element-label-"+mode.name());row.setSelected(on);
            row.setOnClickListener(v->{prefs.edit().putString(key,mode.name()).apply();describe(anchor);close();refresh.run();});
            content.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
        int width=Math.min(ui.dp(234),viewport.width());
        content.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        int natural=content.getMeasuredHeight(), availableAbove=button.top-viewport.top-gap-pointer;
        boolean beside=availableAbove<natural && button.left-viewport.left-gap-pointer>=ui.dp(145);
        if(beside){
            width=Math.min(width,button.left-viewport.left-gap-pointer);
            content.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            natural=content.getMeasuredHeight();
        }
        int bodyHeight=Math.min(natural,beside?viewport.height():availableAbove);
        if(width<ui.dp(100)||bodyHeight<ui.dp(50))return;
        int left=beside?button.left-gap-pointer-width:Math.max(viewport.left,Math.min(viewport.right-width,button.right-width));
        int top=beside?Math.max(viewport.top,Math.min(viewport.bottom-bodyHeight,button.centerY()-bodyHeight/2)):button.top-gap-pointer-bodyHeight;
        int fullWidth=width+(beside?pointer:0), fullHeight=bodyHeight+(beside?0:pointer);
        int color=(ui.card&0x00ffffff)|Math.max(246,Color.alpha(ui.card))<<24;
        FrameLayout wrap=new FrameLayout(ui.ctx){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final Path shape=new Path();
            @Override protected void dispatchDraw(Canvas c){
                super.dispatchDraw(c);shape.rewind();paint.setColor(color);
                int half=ui.dp(8);
                if(beside){
                    int cy=Math.max(half,Math.min(bodyHeight-half,button.centerY()-top));
                    shape.moveTo(widthOfBody()-1,cy-half);shape.lineTo(getWidth(),cy);shape.lineTo(widthOfBody()-1,cy+half);
                }else{
                    int cx=Math.max(half,Math.min(getWidth()-half,button.centerX()-left));
                    shape.moveTo(cx-half,bodyHeight-1);shape.lineTo(cx,getHeight());shape.lineTo(cx+half,bodyHeight-1);
                }
                shape.close();c.drawPath(shape,paint);
            }
            int widthOfBody(){return getWidth()-pointer;}
        };
        ScrollView scroll=new ScrollView(ui.ctx);scroll.setBackground(ui.round(color,14));scroll.setClipToOutline(true);
        scroll.setVerticalScrollBarEnabled(natural>bodyHeight);scroll.setScrollbarFadingEnabled(false);
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        wrap.addView(scroll,new FrameLayout.LayoutParams(width,bodyHeight,Gravity.LEFT|Gravity.TOP));
        PopupWindow p=new PopupWindow(wrap,fullWidth,fullHeight,true);
        p.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));p.setOutsideTouchable(true);p.setElevation(ui.dp(7));p.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        popup=p;bounds.set(left,top,left+fullWidth,top+fullHeight);
        p.setOnDismissListener(()->{if(popup==p){popup=null;bounds.setEmpty();refresh.run();}});
        p.showAtLocation(surface,Gravity.LEFT|Gravity.TOP,origin[0]+left,origin[1]+top);refresh.run();
    }
}
