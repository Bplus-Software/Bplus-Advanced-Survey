// B+ GeoCAD Studio - GPLv3-or-later. See LICENSE.
package com.bplus.surveynavigator;

import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.EnumMap;

/** Fixed parent card and a separate, anchored submenu; neither window dims the map. */
final class ElementLabelMenu {
    static final String DRAWING_TEXT_HIDE="previewDrawingTextHide";
    private boolean previewText,hasDrawingText;
    ElementLabelMenu drawingText(boolean available){previewText=true;hasDrawingText=available;return this;}
    private final Ui ui;
    private final SharedPreferences prefs;
    private final String key;
    private final Runnable refresh;
    final Rect bounds=new Rect(), mainBounds=new Rect(), submenuBounds=new Rect();
    PopupWindow popup, submenu;
    private final EnumMap<ElementLabelChoices.Group,Selector> selectors=new EnumMap<>(ElementLabelChoices.Group.class);
    private ElementLabelChoices.Group active;
    private enum Arrow { RIGHT, UP, DOWN }

    ElementLabelMenu(Ui u,SharedPreferences p,String k,Runnable r){ui=u;prefs=p;key=k;refresh=r;}
    void close(){if(submenu!=null)submenu.dismiss();if(popup!=null)popup.dismiss();}
    private void mapBounds(){bounds.set(mainBounds);if(!submenuBounds.isEmpty())bounds.union(submenuBounds);refresh.run();}
    void describe(View button){
        ElementLabelChoices modes=ElementLabelChoices.read(prefs,key);
        boolean nativeText=hasDrawingText&&!prefs.getBoolean(DRAWING_TEXT_HIDE,false);
        boolean allHidden=modes.allHidden()&&!nativeText;
        String mode=allHidden?ElementLabelMode.HIDE.title(ui):modes.allHidden()?ui.t("Drawing text: Auto","نص الرسم: تلقائي"):
                ui.t("Points, lines and polygons","النقاط والخطوط والمضلعات");
        button.setContentDescription(ui.t("Element labels","تسميات العناصر"));
        if(android.os.Build.VERSION.SDK_INT>=30)button.setStateDescription(mode);
        View icon=((FrameLayout)button).getChildAt(0);
        if(icon instanceof Icon)((Icon)icon).setColor(allHidden?ui.sub:ui.primaryInk);
    }
    private String groupTitle(ElementLabelChoices.Group group){
        switch(group){case POINTS:return ui.t("Points","النقاط");case LINES:return ui.t("Lines","الخطوط");default:return ui.t("Polygons","المضلعات");}
    }
    private String optionTitle(ElementLabelChoices.Group group,Enum<?> option){
        if(option instanceof ElementLabelChoices.Point)return ((ElementLabelChoices.Point)option).title(ui);
        if(group==ElementLabelChoices.Group.POLYGONS&&option==ElementLabelMode.LENGTH)return ui.t("Perimeter","المحيط");
        return ((ElementLabelMode)option).title(ui);
    }
    private Enum<?>[] options(ElementLabelChoices.Group g){
        switch(g){
            case POINTS:return new Enum<?>[]{ElementLabelChoices.Point.NAME,ElementLabelChoices.Point.NAME_CODE,ElementLabelChoices.Point.NAME_Z,ElementLabelChoices.Point.NAME_Z_CODE,ElementLabelChoices.Point.CODE,ElementLabelChoices.Point.HIDE,ElementLabelChoices.Point.HIDE_POINTS};
            case LINES:return new Enum<?>[]{ElementLabelMode.NAME,ElementLabelMode.LENGTH,ElementLabelMode.NAME_LENGTH,ElementLabelMode.HIDE};
            default:return new Enum<?>[]{ElementLabelMode.NAME,ElementLabelMode.AREA,ElementLabelMode.LENGTH,ElementLabelMode.NAME_AREA,ElementLabelMode.HIDE};
        }
    }
    private class Selector {
        final LinearLayout target, field;
        final TextView value;
        final Icon chevron;
        final ElementLabelChoices.Group group;
        Selector(ElementLabelChoices.Group g,View surface,View anchor,int topInset,int bottomInset){
            group=g;target=ui.vbox();LinearLayout heading=ui.hbox();
            String iconKey=g==ElementLabelChoices.Group.POINTS?"vert":g==ElementLabelChoices.Group.LINES?"line":"poly";
            heading.addView(new Icon(ui.ctx,iconKey,ui.primaryInk),new LinearLayout.LayoutParams(ui.dp(18),ui.dp(18)));
            LinearLayout.LayoutParams hp=ui.lp(-1,-2,0,3,0,3);hp.setMarginStart(ui.dp(6));
            heading.addView(ui.label(groupTitle(g),14,ui.text,true),hp);
            target.addView(heading,new LinearLayout.LayoutParams(-1,-2));
            field=ui.hbox();field.setMinimumHeight(ui.dp(34));field.setPadding(ui.dp(9),ui.dp(4),ui.dp(9),ui.dp(4));
            value=ui.label("",13,ui.text,false);field.addView(value,new LinearLayout.LayoutParams(0,-2,1));
            chevron=new Icon(ui.ctx,"prev",ui.sub);field.addView(chevron,new LinearLayout.LayoutParams(ui.dp(18),ui.dp(18)));
            target.addView(field,new LinearLayout.LayoutParams(-1,-2));
            target.setTag("element-group-"+g.name());target.setMinimumHeight(ui.dp(48));
            target.setOnClickListener(v->showSubmenu(surface,anchor,this,topInset,bottomInset));
            update(false);
        }
        void update(boolean open){
            String name=ElementLabelChoices.read(prefs,key).title(ui,group);
            value.setText(name);
            GradientDrawable outline=ui.round(ui.chip,7);outline.setStroke(ui.dp(1),open?ui.primaryInk:ui.line);field.setBackground(outline);
            chevron.setColor(open?ui.primaryInk:ui.sub);chevron.setRotation(open?90:-90);
            target.setContentDescription(groupTitle(group)+": "+name);
            if(android.os.Build.VERSION.SDK_INT>=30)target.setStateDescription(open?ui.t("Expanded","موسعة"):ui.t("Collapsed","مطوية"));
        }
    }
    /** Center the ink rectangle rather than a TextView's font metrics or paragraph direction. */
    private final class Rank extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Rect ink=new Rect();
        private final String digit;
        Rank(String n,int foreground,int background){
            super(ui.ctx);digit=n;paint.setColor(foreground);paint.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
            paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,10,getResources().getDisplayMetrics()));
            paint.getTextBounds(digit,0,digit.length(),ink);
            int side=Math.max(ui.dp(20),Math.max(ink.width(),ink.height())+ui.dp(8));
            setMinimumWidth(side);setMinimumHeight(side);setBackground(ui.round(background,5));
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onMeasure(int w,int h){
            setMeasuredDimension(resolveSize(getSuggestedMinimumWidth(),w),resolveSize(getSuggestedMinimumHeight(),h));
        }
        @Override protected void onDraw(Canvas c){super.onDraw(c);c.drawText(digit,getWidth()/2f-ink.exactCenterX(),getHeight()/2f-ink.exactCenterY(),paint);}
    }
    private Rect viewport(View surface,int topInset,int bottomInset){
        int[] screen=new int[2];surface.getLocationOnScreen(screen);
        Rect visible=new Rect();surface.getWindowVisibleDisplayFrame(visible);visible.offset(-screen[0],-screen[1]);
        Rect view=new Rect(0,0,surface.getWidth(),surface.getHeight());
        if(!visible.isEmpty()&&!view.intersect(visible))return new Rect();
        view.inset(ui.dp(8),ui.dp(8));view.top=Math.max(view.top,topInset+ui.dp(6));
        view.bottom=Math.min(view.bottom,surface.getHeight()-bottomInset-ui.dp(6));return view;
    }
    private int naturalHeight(View content,int width){
        content.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        return content.getMeasuredHeight();
    }
    private PopupWindow bubble(View content,int width,int height,int pointer,Arrow arrow,int tip,int color,int stroke,boolean scrolling,float elevation){
        boolean side=arrow==Arrow.RIGHT,up=arrow==Arrow.UP;
        int fullWidth=width+(side?pointer:0),fullHeight=height+(side?0:pointer);
        FrameLayout shell=new FrameLayout(ui.ctx){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final Path shape=new Path();
            @Override protected void dispatchDraw(Canvas c){
                super.dispatchDraw(c);shape.rewind();int half=ui.dp(8);
                if(side){int mid=Math.max(half,Math.min(height-half,tip));shape.moveTo(width-1,mid-half);shape.lineTo(fullWidth,mid);shape.lineTo(width-1,mid+half);}
                else {int mid=Math.max(half,Math.min(width-half,tip)),edge=up?pointer+1:height-1;
                    shape.moveTo(mid-half,edge);shape.lineTo(mid,up?1:fullHeight);shape.lineTo(mid+half,edge);}
                if(stroke!=0){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(ui.dp(1));p.setStrokeJoin(Paint.Join.ROUND);p.setColor(stroke);c.drawPath(shape,p);}
                shape.close();p.setColor(color);p.setStyle(Paint.Style.FILL);c.drawPath(shape,p);
            }
        };
        ScrollView scroll=new ScrollView(ui.ctx);GradientDrawable card=ui.round(color,arrow==Arrow.RIGHT||stroke==0?14:9);
        if(stroke!=0)card.setStroke(ui.dp(1),stroke);
        scroll.setBackground(card);scroll.setClipToOutline(true);scroll.setVerticalScrollBarEnabled(scrolling);scroll.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);scroll.setScrollbarFadingEnabled(false);
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        FrameLayout.LayoutParams fp=new FrameLayout.LayoutParams(width,height,Gravity.LEFT|Gravity.TOP);if(up)fp.topMargin=pointer;
        shell.addView(scroll,fp);
        PopupWindow result=new PopupWindow(shell,fullWidth,fullHeight,true);
        result.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));result.setOutsideTouchable(true);result.setElevation(ui.dp(elevation));
        result.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);return result;
    }
    private void present(PopupWindow window,View surface,Rect local){
        int[] origin=new int[2];surface.getLocationInWindow(origin);
        window.showAtLocation(surface,Gravity.LEFT|Gravity.TOP,origin[0]+local.left,origin[1]+local.top);mapBounds();
    }
    void open(View surface,View anchor){open(surface,anchor,0,0);}
    void open(View surface,View anchor,int topInset,int bottomInset){
        if(popup!=null){close();return;}
        if(!anchor.isShown()||surface.getWidth()<ui.dp(100)||surface.getHeight()<ui.dp(80))return;
        Rect visible=viewport(surface,topInset,bottomInset);if(visible.isEmpty())return;
        int[] origin=new int[2],a=new int[2];surface.getLocationInWindow(origin);anchor.getLocationInWindow(a);
        Rect button=new Rect(a[0]-origin[0],a[1]-origin[1],a[0]-origin[0]+anchor.getWidth(),a[1]-origin[1]+anchor.getHeight());
        int pointer=ui.dp(11),gap=ui.dp(3),width=Math.min(ui.dp(234),visible.width());
        LinearLayout content=ui.vbox();content.setPadding(ui.dp(12),ui.dp(10),ui.dp(12),ui.dp(7));
        content.setLayoutDirection(ui.ar?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);
        content.addView(ui.label(ui.t("Element labels","تسميات العناصر"),16,ui.text,true),ui.lp(-1,-2,0,3,0,5));
        selectors.clear();for(ElementLabelChoices.Group g:ElementLabelChoices.Group.values()){
            Selector row=new Selector(g,surface,anchor,topInset,bottomInset);selectors.put(g,row);content.addView(row.target,ui.lp(-1,-2,0,3,0,5));
        }
        if(previewText){
            TextView title=ui.label(ui.t("Drawing text","نص الرسم"),14,ui.text,true);
            content.addView(title,ui.lp(-1,-2,0,3,0,3));
            LinearLayout choices=ui.hbox();
            Button auto=ui.button(ui.t("Auto","تلقائي"),false),hide=ui.button(ui.t("Hide","إخفاء"),false);
            auto.setTag("view-drawing-text-auto");hide.setTag("view-drawing-text-hide");
            Runnable update=()->{
                boolean hidden=prefs.getBoolean(DRAWING_TEXT_HIDE,false);
                auto.setSelected(!hidden);hide.setSelected(hidden);
                auto.setBackground(ui.round(!hidden&&hasDrawingText?(ui.dark?0xff284663:0xffd9eaff):ui.chip,7));
                hide.setBackground(ui.round(hidden&&hasDrawingText?(ui.dark?0xff284663:0xffd9eaff):ui.chip,7));
                auto.setEnabled(hasDrawingText);hide.setEnabled(hasDrawingText);
                int ink=!hasDrawingText?ui.sub:ui.dark?0xffcfe7fc:0xff235788;
                auto.setTextColor(ink);hide.setTextColor(ink);
            };
            auto.setOnClickListener(v->{prefs.edit().putBoolean(DRAWING_TEXT_HIDE,false).apply();update.run();describe(anchor);refresh.run();});
            hide.setOnClickListener(v->{prefs.edit().putBoolean(DRAWING_TEXT_HIDE,true).apply();update.run();describe(anchor);refresh.run();});
            for(Button b:new Button[]{auto,hide}){LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-2,1);cell.setMarginEnd(ui.dp(4));b.setMinimumHeight(ui.dp(44));choices.addView(b,cell);}
            update.run();content.addView(choices,new LinearLayout.LayoutParams(-1,-2));
        }
        int natural=naturalHeight(content,width),above=button.top-visible.top-gap-pointer;
        boolean beside=(ElementLabelMode.PROJECT.equals(key)||above<natural)&&button.left-visible.left-gap-pointer>=ui.dp(145);
        if(beside){width=Math.min(width,button.left-visible.left-gap-pointer);natural=naturalHeight(content,width);}
        int height=Math.min(natural,beside?visible.height():above);
        if(width<ui.dp(100)||height<ui.dp(50))return;
        int left=beside?button.left-gap-pointer-width:Math.max(visible.left,Math.min(visible.right-width,button.right-width));
        int top=beside?Math.max(visible.top,Math.min(visible.bottom-height,button.centerY()-height/2)):button.top-gap-pointer-height;
        int color=(ui.card&0x00ffffff)|Math.max(246,Color.alpha(ui.card))<<24;
        PopupWindow p=bubble(content,width,height,pointer,beside?Arrow.RIGHT:Arrow.DOWN,beside?button.centerY()-top:button.centerX()-left,color,0,natural>height,7);
        popup=p;mainBounds.set(left,top,left+p.getWidth(),top+p.getHeight());
        p.setOnDismissListener(()->{if(popup==p){popup=null;mainBounds.setEmpty();if(submenu!=null)submenu.dismiss();selectors.clear();mapBounds();}});
        present(p,surface,mainBounds);
    }
    private void showSubmenu(View surface,View anchor,Selector selector,int topInset,int bottomInset){
        if(popup==null)return;
        if(submenu!=null){boolean same=active==selector.group;submenu.dismiss();if(same)return;}
        Rect visible=viewport(surface,topInset,bottomInset);if(visible.isEmpty())return;
        FrameLayout host=(FrameLayout)popup.getContentView();
        Rect row=new Rect();selector.field.getDrawingRect(row);host.offsetDescendantRectToMyCoords(selector.field,row);row.offset(mainBounds.left,mainBounds.top);
        if(row.width()<ui.dp(100)||!Rect.intersects(row,mainBounds))return;
        int width=Math.min(row.width(),visible.width()),pointer=ui.dp(8),gap=0;
        int left=Math.max(visible.left,Math.min(visible.right-width,row.left));
        int shell=ui.dark?0xff182530:0xfff7faff,frame=ui.dark?0xff6498c2:0xff4c88c8;
        int selectedBg=ui.dark?0xff284663:0xffd9eaff,badge=ui.dark?0xff263d52:0xffdfedfa;
        int numberColor=ui.dark?0xff9dd1ff:0xff205e91;
        LinearLayout list=ui.vbox();list.setPadding(ui.dp(4),ui.dp(4),ui.dp(4),ui.dp(4));list.setLayoutDirection(ui.ar?View.LAYOUT_DIRECTION_RTL:View.LAYOUT_DIRECTION_LTR);
        list.setTag("element-submenu-"+selector.group.name());
        ElementLabelChoices modes=ElementLabelChoices.read(prefs,key);
        Enum<?> current=selector.group==ElementLabelChoices.Group.POINTS?modes.points:selector.group==ElementLabelChoices.Group.LINES?modes.lines:modes.polygons;
        int index=0;for(Enum<?> option:options(selector.group)){
            boolean picked=option==current;String rank=ui.ar?String.valueOf((char)('١'+index)):String.valueOf(index+1);index++;
            LinearLayout item=ui.hbox();item.setMinimumHeight(ui.dp(48));item.setPadding(ui.dp(6),ui.dp(5),ui.dp(6),ui.dp(5));
            if(picked)item.setBackground(ui.round(selectedBg,7));
            Rank num=new Rank(rank,numberColor,badge);num.setTag("element-rank-"+selector.group.name()+"-"+index);
            LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-2,-2);np.setMarginEnd(ui.dp(7));item.addView(num,np);
            String title=optionTitle(selector.group,option);item.addView(ui.label(title,13,ui.text,picked),new LinearLayout.LayoutParams(0,-2,1));
            if(picked)item.addView(new Icon(ui.ctx,"check",ui.primaryInk),new LinearLayout.LayoutParams(ui.dp(18),ui.dp(18)));
            item.setContentDescription(rank+". "+title);item.setTag("element-option-"+selector.group.name()+"-"+option.name());item.setSelected(picked);
            item.setOnClickListener(v->{ElementLabelChoices.save(prefs,key,selector.group,option);describe(anchor);if(submenu!=null)submenu.dismiss();});
            list.addView(item,new LinearLayout.LayoutParams(-1,-2));
        }
        int natural=naturalHeight(list,width),below=visible.bottom-row.bottom-gap-pointer,above=row.top-visible.top-gap-pointer;
        boolean down=below>=natural||below>=above;
        int height=Math.min(natural,down?below:above);
        int top=down?row.bottom+gap:row.top-gap-pointer-height;
        // The extra point choice should be visible at normal heights. Use the full
        // viewport over the selector when neither side alone can fit the list.
        if(selector.group==ElementLabelChoices.Group.POINTS&&height<natural){
            pointer=0;height=Math.min(natural,visible.height());
            top=Math.max(visible.top,Math.min(visible.bottom-height,row.top));
        }
        if(height<ui.dp(48))return;
        int tip=(ui.ar?row.left+ui.dp(18):row.right-ui.dp(18))-left;
        PopupWindow child=bubble(list,width,height,pointer,down?Arrow.UP:Arrow.DOWN,tip,shell,frame,natural>height,10);
        submenu=child;active=selector.group;selector.update(true);
        submenuBounds.set(left,top,left+child.getWidth(),top+child.getHeight());
        child.setOnDismissListener(()->{if(submenu==child){submenu=null;active=null;submenuBounds.setEmpty();selector.update(false);mapBounds();}});
        present(child,surface,submenuBounds);
    }
}
