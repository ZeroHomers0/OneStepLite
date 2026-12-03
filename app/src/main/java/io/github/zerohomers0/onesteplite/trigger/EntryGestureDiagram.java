package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Screen-edge arrows show the starting region and direction of each entry gesture. */
final class EntryGestureDiagram extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow=new Path();
    private final RectF rect=new RectF();
    private final int mode,outline,empty,accent;

    EntryGestureDiagram(Context context,int mode,int outline,int empty,int accent) {
        super(context);this.mode=mode;this.outline=outline;this.empty=empty;this.accent=accent;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float scale=Math.min(getWidth()/280f,getHeight()/206f);
        int save=canvas.save();
        canvas.translate((getWidth()-280*scale)/2,(getHeight()-206*scale)/2);
        canvas.scale(scale,scale);
        paint.setStyle(Paint.Style.STROKE);paint.setColor(outline);paint.setStrokeWidth(1.2f);
        rect.set(99,27,181,183);canvas.drawRoundRect(rect,7,7,paint);
        paint.setStyle(Paint.Style.FILL);paint.setColor(empty);
        rect.set(103,31,177,179);canvas.drawRoundRect(rect,4,4,paint);
        paint.setColor(outline);paint.setStrokeWidth(1.5f);paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(109,39,125,39,paint);canvas.drawLine(161,39,171,39,paint);
        paint.setColor(accent);paint.setAlpha(35);
        boolean bottom=mode==WorkspaceOptions.BOTTOM_CENTER_OUTWARD;
        boolean bottomCorners=mode==WorkspaceOptions.BOTTOM_CORNER_INWARD;
        if(bottomCorners){
            rect.set(103,158,123,179);canvas.drawRoundRect(rect,4,4,paint);
            rect.set(157,158,177,179);canvas.drawRoundRect(rect,4,4,paint);
        }else{
            rect.set(103,bottom?160:31,177,bottom?179:51);
            canvas.drawRoundRect(rect,4,4,paint);
        }
        paint.setAlpha(255);
        if(bottomCorners){
            int left=canvas.save();
            canvas.rotate(-45,109,171);swipe(canvas,109,171,138);
            canvas.restoreToCount(left);
            int right=canvas.save();
            canvas.rotate(45,171,171);swipe(canvas,171,171,142);
            canvas.restoreToCount(right);
        }else if(bottom) {
            swipe(canvas,136,170,110);swipe(canvas,144,170,170);
        } else {
            swipe(canvas,106,41,132);swipe(canvas,174,41,148);
        }
        paint.setStyle(Paint.Style.FILL);paint.setColor(outline);paint.setTextSize(11);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(bottomCorners?"左右下角斜向内上滑":bottom?"底部向左或向右滑":"状态栏两侧向中间滑",140,201,paint);
        canvas.restoreToCount(save);
    }

    private void swipe(Canvas canvas,float from,float y,float to) {
        paint.setColor(accent);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2.5f);
        paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
        canvas.drawCircle(from,y,3.5f,paint);
        float sign=Math.signum(to-from);
        arrow.reset();arrow.moveTo(from+sign*5,y);arrow.lineTo(to,y);
        arrow.moveTo(to-sign*5,y-5);arrow.lineTo(to,y);arrow.lineTo(to-sign*5,y+5);
        canvas.drawPath(arrow,paint);
    }
}
