package io.github.zerohomers0.onesteplite;

import android.content.ClipData;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** The selected shortcuts, using the rail's icons and the picker's existing glass palette. */
final class PinnedAppEditor extends HorizontalScrollView {
    private final LinearLayout row;
    private final java.util.Map<String,QuickApp> apps;
    private final LinkedHashSet<String> chosen;
    private final Runnable changed;
    private final boolean sortable;
    private Iterable<String> automatic=List.of();
    private int sortableCount;
    private String emptyLabel="选择后，长按图标拖动排序";
    private int dragScroll;
    private View draggedTile;
    private int insertion=-1;
    private float dragX;
    private final Runnable scrollDrag=new Runnable() {
        @Override public void run() {
            if(dragScroll==0 || !isAttachedToWindow())return;
            scrollBy(dragScroll,0);previewInsertion(dragX);postOnAnimation(this);
        }
    };

    PinnedAppEditor(Context context, java.util.Map<String,QuickApp> apps, LinkedHashSet<String> chosen, Runnable changed) {
        this(context,apps,chosen,changed,true);
    }

    PinnedAppEditor(Context context, java.util.Map<String,QuickApp> apps, LinkedHashSet<String> chosen, Runnable changed,boolean sortable) {
        super(context); this.chosen=chosen; this.changed=changed;this.sortable=sortable;this.apps=apps;
        setHorizontalScrollBarEnabled(false);
        row=new LinearLayout(context);row.setGravity(Gravity.CENTER_VERTICAL);
        addView(row,new LayoutParams(-2,-1));refresh();
    }

    void setEmptyLabel(String label){emptyLabel=label;}
    void setAutomatic(Iterable<String> keys){automatic=keys;}

    void refresh() {
        row.removeAllViews();
        sortableCount=0;
        if(chosen.isEmpty() && !automatic.iterator().hasNext()) {
            TextView empty=new TextView(getContext());empty.setText(emptyLabel);
            empty.setTextSize(12);empty.setTextColor(HyperOsStyle.textSecondary(getContext()));
            row.addView(empty,new LinearLayout.LayoutParams(-2,-1));return;
        }
        int position=0;
        for(String key:chosen) {
            QuickApp app=apps.get(key);
            if(app==null)continue;
            LinearLayout.LayoutParams bounds=new LinearLayout.LayoutParams(dp(48),dp(48));
            bounds.setMarginEnd(dp(4));
            row.addView(tile(app,key,++position,sortable),bounds);
        }
        sortableCount=position;
        if(position>0 && automatic.iterator().hasNext()){
            View separator=new View(getContext());
            separator.setBackgroundColor(HyperOsStyle.textSecondary(getContext()));
            LinearLayout.LayoutParams bounds=new LinearLayout.LayoutParams(dp(1),dp(26));
            bounds.setMarginStart(dp(5));bounds.setMarginEnd(dp(9));row.addView(separator,bounds);
        }
        for(String key:automatic){
            QuickApp app=apps.get(key);
            if(app==null)continue;
            LinearLayout.LayoutParams bounds=new LinearLayout.LayoutParams(dp(48),dp(48));
            bounds.setMarginEnd(dp(4));
            row.addView(tile(app,key,++position,false),bounds);
        }
    }

    @Override public boolean dispatchDragEvent(DragEvent event) {
        if(!sortable || !(event.getLocalState() instanceof View tile) || tile.getParent()!=row)
            return super.dispatchDragEvent(event);
        switch(event.getAction()) {
        case DragEvent.ACTION_DRAG_STARTED:
            draggedTile=tile;insertion=row.indexOfChild(tile);tile.setAlpha(0f);
            break;
        case DragEvent.ACTION_DRAG_LOCATION:
            dragX=event.getX();previewInsertion(dragX);
            int direction=dragX<dp(32)?-1:dragX>getWidth()-dp(32)?1:0;
            if(direction!=Integer.signum(dragScroll)) {
                removeCallbacks(scrollDrag);dragScroll=direction*dp(6);
                if(dragScroll!=0)postOnAnimation(scrollDrag);
            }
            break;
        case DragEvent.ACTION_DROP:
            previewInsertion(event.getX());
            View target=row.getChildAt(insertion);
            resetDrag();
            if(target!=null && target!=tile)move((String)tile.getTag(),(String)target.getTag());
            break;
        case DragEvent.ACTION_DRAG_EXITED:
        case DragEvent.ACTION_DRAG_ENDED:
            resetDrag();
            break;
        case DragEvent.ACTION_DRAG_ENTERED:
            draggedTile=tile;insertion=row.indexOfChild(tile);tile.setAlpha(0f);
            break;
        default:break;
        }
        return true;
    }

    private void previewInsertion(float viewportX) {
        if(draggedTile==null)return;
        int source=row.indexOfChild(draggedTile);
        float x=viewportX+getScrollX()-row.getLeft();
        int next=source;
        for(int i=0;i<sortableCount;i++) {
            View child=row.getChildAt(i);
            float center=child.getLeft()+child.getWidth()/2f;
            boolean crossed=getLayoutDirection()==LAYOUT_DIRECTION_RTL?x<center:x>center;
            if(i<source && !crossed)next=Math.min(next,i);
            if(i>source && crossed)next=i;
        }
        if(next==insertion)return;
        insertion=next;
        for(int i=Math.min(source,next);i<=Math.max(source,next);i++) {
            // Each affected icon moves one slot, leaving a gap for the lifted icon.
            if(i==source)continue;
            View child=row.getChildAt(i);
            int slot=i<source?i+1:i-1;
            child.animate().translationX(row.getChildAt(slot).getLeft()-child.getLeft()).setDuration(140).start();
        }
        for(int i=0;i<row.getChildCount();i++) {
            if(i<Math.min(source,next) || i>Math.max(source,next))
                row.getChildAt(i).animate().translationX(0f).setDuration(140).start();
        }
    }

    private void resetDrag() {
        dragScroll=0;removeCallbacks(scrollDrag);
        if(draggedTile!=null)draggedTile.setAlpha(1f);
        draggedTile=null;insertion=-1;
        for(int i=0;i<row.getChildCount();i++) {
            View child=row.getChildAt(i);child.animate().cancel();child.setTranslationX(0f);
        }
    }

    @Override protected void onDetachedFromWindow() {
        resetDrag();super.onDetachedFromWindow();
    }

    private View tile(QuickApp app, String key,int position,boolean movable) {
        ImageView tile=new ImageView(getContext());tile.setPadding(dp(4),dp(4),dp(4),dp(4));
        Drawable.ConstantState state=app.icon==null?null:app.icon.getConstantState();
        tile.setImageDrawable(state==null?app.icon:state.newDrawable().mutate());
        tile.setContentDescription(app.label+"，第"+position+"位"+(movable?"，长按拖动排序":""));
        tile.setTooltipText(app.label);tile.setFocusable(true);
        if(!movable)return tile;
        tile.setTag(key);
        tile.setOnLongClickListener(view->{
            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            return view.startDragAndDrop(ClipData.newPlainText("shortcut",key),new View.DragShadowBuilder(view),view,0);
        });
        tile.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host,AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host,info);
                int index=new ArrayList<>(chosen).indexOf(key);
                if(index>0)info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD,"向前移动"));
                if(index<chosen.size()-1)info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD,"向后移动"));
            }
            @Override public boolean performAccessibilityAction(View host,int action,Bundle args) {
                List<String> order=new ArrayList<>(chosen);int index=order.indexOf(key);
                int target=index+(action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD?-1:1);
                if((action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD || action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                        && index>=0 && target>=0 && target<order.size()) {move(key,order.get(target));return true;}
                return super.performAccessibilityAction(host,action,args);
            }
        });
        return tile;
    }

    private void move(String key,String target) {
        List<String> order=QuickAppOrder.move(new ArrayList<>(chosen),key,target);
        chosen.clear();chosen.addAll(order);refresh();changed.run();
    }

    private int dp(float value) {return Math.round(HyperOsStyle.dp(getContext(),value));}
}
