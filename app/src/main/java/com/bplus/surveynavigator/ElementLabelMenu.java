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
        ElementLabelChoices modes=ElementLabelChoices.read(prefs,key);
        String mode=modes.allHidden()?ElementLabelMode.HIDE.title(ui):ui.t("Points, lines and polygons", "النقاط والخطوط والمضلعات");
        button.setContentDescription(ui.t("Element labels", "تسميات العناصر"));
        if(android.os.Build.VERSION.SDK_INT>=30)button.setStateDescription(mode);
        View icon=((FrameLayout)button).getChildAt(0);
        if(icon instanceof Icon)((Icon)icon).setColor(modes.allHidden()?ui.sub:ui.primary);
    }
    private String groupTitle(ElementLabelChoices.Group group){
        switch(group){
            case POINTS:return ui.t("Points","النقاط");
            case LINES:return ui.t("Lines","الخطوط");
            default:return ui.t("Polygons","المضلعات");
        }
    }
    private String optionTitle(ElementLabelChoices.Group group,Enum<?> option){
        if(option instanceof ElementLabelChoices.Point)return ((ElementLabelChoices.Point)option).title(ui);
        if(group==ElementLabelChoices.Group.POLYGONS&&option==ElementLabelMode.LENGTH)return ui.t("Perimeter","المحيط");
        return ((ElementLabelMode)option).title(ui);
    }
    private Enum<?>[] options(ElementLabelChoices.Group g){
        switch(g){
            case POINTS:return new Enum<?>[]{ElementLabelChoices.Point.NAME,ElementLabelChoices.Point.NAME_CODE,ElementLabelChoices.Point.NAME_Z,ElementLabelChoices.Point.NAME_Z_CODE,ElementLabelChoices.Point.HIDE};
            case LINES:return new Enum<?>[]{ElementLabelMode.NAME,ElementLabelMode.LENGTH,ElementLabelMode.NAME_LENGTH,ElementLabelMode.HIDE};
            default:return new Enum<?>[]{ElementLabelMode.NAME,ElementLabelMode.AREA,ElementLabelMode.LENGTH,ElementLabelMode.NAME_AREA,ElementLabelMode.HIDE};
        }
    }
    private LinearLayout contents(View anchor,ElementLabelChoices.Group open,java.util.function.Consumer<ElementLabelChoices.Group> expand){
        LinearLayout content=ui.vbox();content.setPadding(ui.dp(12),ui.dp(10),ui.dp(12),ui.dp(7));
        content.setLayoutDirection(ui.ar?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);
        content.addView(ui.label(ui.t("Element labels","تسميات العناصر"),16,ui.text,true),ui.lp(-1,-2,0,3,0,5));
        ElementLabelChoices choices=ElementLabelChoices.read(prefs,key);
        for(ElementLabelChoices.Group g:ElementLabelChoices.Group.values()){
            LinearLayout block=ui.vbox();
            LinearLayout heading=ui.hbox();String iconKey=g==ElementLabelChoices.Group.POINTS?"vert":g==ElementLabelChoices.Group.LINES?"line":"poly";
            heading.addView(new Icon(ui.ctx,iconKey,ui.primary),new LinearLayout.LayoutParams(ui.dp(18),ui.dp(18)));
            LinearLayout.LayoutParams hp=ui.lp(-1,-2,0,3,0,3);hp.setMarginStart(ui.dp(6));
            heading.addView(ui.label(groupTitle(g),14,ui.text,true),hp);
            block.addView(heading,new LinearLayout.LayoutParams(-1,-2));
            LinearLayout field=ui.hbox();field.setMinimumHeight(ui.dp(34));field.setPadding(ui.dp(9),ui.dp(4),ui.dp(9),ui.dp(4));
            android.graphics.drawable.GradientDrawable outline=ui.round(ui.chip,7);outline.setStroke(ui.dp(1),open==g?ui.primary:ui.line);field.setBackground(outline);
            field.addView(ui.label(choices.title(ui,g),13,ui.text,false),new LinearLayout.LayoutParams(0,-2,1));
            Icon chev=new Icon(ui.ctx,"prev",open==g?ui.primary:ui.sub);chev.setRotation(open==g?90:-90);field.addView(chev,new LinearLayout.LayoutParams(ui.dp(18),ui.dp(18)));
            block.addView(field,new LinearLayout.LayoutParams(-1,-2));
            block.setTag("element-group-"+g.name());block.setMinimumHeight(ui.dp(48));
            block.setContentDescription(groupTitle(g)+": "+choices.title(ui,g));
            if(android.os.Build.VERSION.SDK_INT>=30)block.setStateDescription(open==g?ui.t("Expanded","موسعة"):ui.t("Collapsed","مطوية"));
            block.setOnClickListener(v->expand.accept(open==g?null:g));
            content.addView(block,ui.lp(-1,-2,0,3,0,5));
            if(open!=g)continue;
            FrameLayout nested=new FrameLayout(ui.ctx);nested.setTag("element-submenu-"+g.name());
            int shell=ui.dark?0xff151e27:0xfff7faff, frame=ui.dark?0xff354556:0xffbdcfe1;
            int active=ui.dark?0xff263f55:0xffd9eaff, badge=ui.dark?0xff23384b:0xffdfedfa;
            int numberColor=ui.dark?0xff9dd1ff:0xff205e91;
            LinearLayout list=ui.vbox();list.setPadding(ui.dp(4),ui.dp(3),ui.dp(4),ui.dp(3));
            android.graphics.drawable.GradientDrawable inside=ui.round(shell,8);inside.setStroke(ui.dp(1),frame);list.setBackground(inside);
            FrameLayout.LayoutParams listBox=new FrameLayout.LayoutParams(-1,-2);listBox.setMarginStart(ui.dp(8));
            nested.addView(list,listBox);
            View rail=new View(ui.ctx);rail.setBackground(ui.round(ui.primary,1));rail.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            FrameLayout.LayoutParams railBox=new FrameLayout.LayoutParams(ui.dp(1),-1,Gravity.START);
            railBox.topMargin=ui.dp(5);railBox.bottomMargin=ui.dp(5);nested.addView(rail,railBox);
            Enum<?> current=g==ElementLabelChoices.Group.POINTS?choices.points:g==ElementLabelChoices.Group.LINES?choices.lines:choices.polygons;
            int index=0;
            for(Enum<?> option:options(g)){
                boolean selected=option==current;
                String rank=ui.ar?String.valueOf((char)('١'+index)):String.valueOf(index+1);index++;
                LinearLayout row=ui.hbox();row.setMinimumHeight(ui.dp(48));row.setPadding(ui.dp(6),ui.dp(5),ui.dp(6),ui.dp(5));
                if(selected)row.setBackground(ui.round(active,7));
                TextView num=ui.label(rank,10,numberColor,true);num.setGravity(Gravity.CENTER);num.setMinWidth(ui.dp(20));num.setMinHeight(ui.dp(20));
                num.setPadding(ui.dp(3),0,ui.dp(3),0);num.setBackground(ui.round(badge,5));num.setTag("element-rank-"+g.name()+"-"+index);
                num.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-2,-2);np.setMarginEnd(ui.dp(7));row.addView(num,np);
                String title=optionTitle(g,option);
                row.addView(ui.label(title,13,ui.text,selected),new LinearLayout.LayoutParams(0,-2,1));
                if(selected)row.addView(new Icon(ui.ctx,"check",ui.primary),new LinearLayout.LayoutParams(ui.dp(18),ui.dp(18)));
                row.setContentDescription(rank+". "+title);row.setTag("element-option-"+g.name()+"-"+option.name());row.setSelected(selected);
                row.setOnClickListener(v->{ElementLabelChoices.save(prefs,key,g,option);describe(anchor);expand.accept(null);});
                list.addView(row,new LinearLayout.LayoutParams(-1,-2));
            }
            LinearLayout.LayoutParams inset=ui.lp(-1,-2,0,0,0,5);inset.setMarginStart(ui.dp(3));inset.setMarginEnd(ui.dp(8));
            content.addView(nested,inset);
        }
        return content;
    }
    void open(View surface,View anchor){open(surface,anchor,0,0);}
    void open(View surface, View anchor,int topInset,int bottomInset) {
        if(popup!=null){close();return;}
        show(surface,anchor,topInset,bottomInset,null);
    }
    private void show(View surface,View anchor,int topInset,int bottomInset,ElementLabelChoices.Group group){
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
        LinearLayout content=contents(anchor,group,next->{close();show(surface,anchor,topInset,bottomInset,next);});
        int width=Math.min(ui.dp(234),viewport.width());
        content.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        int natural=content.getMeasuredHeight(), availableAbove=button.top-viewport.top-gap-pointer;
        boolean beside=(ElementLabelMode.PROJECT.equals(key)||availableAbove<natural) && button.left-viewport.left-gap-pointer>=ui.dp(145);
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
        if(group!=null&&natural>bodyHeight){
            View active=content.findViewWithTag("element-group-"+group.name());
            if(active!=null)scroll.post(()->{if(popup==p)scroll.scrollTo(0,active.getTop());});
        }
    }
}
