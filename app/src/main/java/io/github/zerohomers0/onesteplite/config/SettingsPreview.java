package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** An illustrative workspace, drawn only when the settings screen is redrawn. */
final class SettingsPreview extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final WorkspaceOptions options;
    private final boolean dark;

    SettingsPreview(Context context, WorkspaceOptions options, boolean dark) {
        super(context);
        this.options = options;
        this.dark = dark;
        setContentDescription("工作区示意图，系统栏" + (options.fullWidthSystemBars ? "全屏显示" : "在主窗显示")
                + (options.dragShareEnabled ? "，拖曳分享已开启" : "，拖曳分享已关闭"));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float scale = Math.min(getWidth() / 248f, getHeight() / 122f);
        canvas.save();
        canvas.translate((getWidth() - 228 * scale) / 2, (getHeight() - 94 * scale) / 2);
        canvas.scale(scale, scale);
        int base = dark ? 0xff26374f : 0xffe9f1ff;
        int panel = dark ? 0xff415572 : 0xffffffff;
        int ink = dark ? 0xffdbeaff : 0xff345783;
        int muted = dark ? 0xff7693be : 0xffcbdcf7;
        box(canvas,0,0,228,94,14,base);
        if (options.showTime) box(canvas,12,10,24,6,3,ink);
        if (options.showDate) {
            int x = options.showTime ? 40 : 12;
            box(canvas,x,10,24,3,1.5f,ink);
            if (options.showLunar) box(canvas,x,15,16,2,1,muted);
        }
        for (int i=0;i<5;i++) box(canvas,148+i*14,9,9,9,3,
                i==0 && options.dragShareEnabled ? 0xff3482ff : muted);
        int left=options.swapMode==WorkspaceOptions.FIXED_MAIN ? 8 : 62;
        int side=left==8 ? 170 : 8;
        box(canvas,left,24,158,62,8,panel);
        box(canvas,left+8,33,42,44,5,0xff579bff);
        box(canvas,left+58,37,54,5,2.5f,ink);
        for(int i=0;i<3;i++) box(canvas,left+58,50+i*9, i==2?58:88,3,1.5f,muted);
        for(int i=0;i<2;i++) {
            int y=24+i*33;
            box(canvas,side,y,50,29,7,panel);
            box(canvas,side+6,y+6,16,17,5,i==0?0xff38b8a2:0xff9892f3);
            box(canvas,side+26,y+9,18,3,1.5f,muted);
            box(canvas,side+26,y+16,12,3,1.5f,muted);
        }
        if(options.fullWidthSystemBars) box(canvas,84,11,48,4,2,ink);
        else box(canvas,left+55,27,48,3,1.5f,muted);
        canvas.restore();
    }

    private void box(Canvas canvas,float x,float y,float w,float h,float radius,int color) {
        paint.setColor(color);
        canvas.drawRoundRect(x,y,x+w,y+h,radius,radius,paint);
    }
}
