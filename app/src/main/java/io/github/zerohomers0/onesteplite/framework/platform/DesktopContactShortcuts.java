package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Process;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Reads and launches only WeChat shortcuts pinned by the current user's launcher. */
final class DesktopContactShortcuts {
    static final String PACKAGE = "com.tencent.mm";
    private static final int MAX_ROWS = 32;
    private static final int ICON_SIZE = 48;
    private static final int MAX_ID = 384;
    private static final Uri URI = Uri.parse(ContentProtocol.ROOT_URI);

    private DesktopContactShortcuts() {}

    record Entry(String key, String label, Bitmap icon) {}

    static boolean isWechatKey(String key) {
        return key!=null && key.length()<=MAX_ID*4 && key.matches("[A-Za-z0-9_-]+={0,2}");
    }

    static String key(String id) {
        return Base64.encodeToString(id.getBytes(StandardCharsets.UTF_8),
                Base64.NO_WRAP|Base64.URL_SAFE);
    }

    static List<Entry> read(Context context,java.util.Collection<String> keys) {
        var selected=new ArrayList<String>();
        if(keys!=null)for(String key:keys)if(isWechatKey(key))selected.add(key);
        Bundle input=new Bundle();
        if(keys!=null)input.putStringArrayList("keys",selected);
        try {
            Bundle reply = context.getContentResolver().call(URI, ContentProtocol.WECHAT_SHORTCUTS, null, input);
            if (reply == null) return null;
            List<Bundle> rows = reply.getParcelableArrayList("rows", Bundle.class);
            if (rows == null) return null;
            List<Entry> result = new ArrayList<>(rows.size());
            for (Bundle row : rows) {
                result.add(new Entry(row.getString("key"), row.getString("label"),
                        row.getParcelable("icon", Bitmap.class)));
            }
            return result;
        } catch (RuntimeException unavailable) { return null; }
    }

    static boolean launch(Context context, String key) {
        Bundle input = new Bundle();
        input.putString("key", key);
        Bundle result = context.getContentResolver().call(URI, ContentProtocol.OPEN_WECHAT_SHORTCUT, null, input);
        return result != null && result.getBoolean("opened");
    }

    private static List<ShortcutInfo> pinned(LauncherApps launcher, String id) {
        LauncherApps.ShortcutQuery query = new LauncherApps.ShortcutQuery().setPackage(PACKAGE)
                .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED_BY_ANY_LAUNCHER);
        if (id != null) query.setShortcutIds(List.of(id));
        return launcher.getShortcuts(query, Process.myUserHandle());
    }

    private static boolean eligible(ShortcutInfo shortcut) {
        String id = shortcut.getId();
        return PACKAGE.equals(shortcut.getPackage()) && Process.myUserHandle().equals(shortcut.getUserHandle())
                && shortcut.isEnabled() && id != null && !id.isEmpty() && id.length() <= MAX_ID;
    }

    static Bundle query(Context context,Bundle input) {
        var keys=input==null?null:input.getStringArrayList("keys");
        var selected=keys==null?null:new java.util.HashSet<>(keys);
        LauncherApps launcher=context.getSystemService(LauncherApps.class);
        if(launcher==null)return null;
        List<ShortcutInfo> items;
        try{items=pinned(launcher,null);}
        catch(RuntimeException unavailable){return null;}
        if(items==null)return null;
        ArrayList<Bundle> rows=new ArrayList<>();
        for (ShortcutInfo shortcut : items) {
            if (!eligible(shortcut) || selected!=null && !selected.contains(key(shortcut.getId()))) continue;
            Bundle row = new Bundle();
            row.putString("key",key(shortcut.getId()));
            CharSequence label = shortcut.getShortLabel();
            row.putString("label", label == null ? "微信快捷方式" : label.subSequence(0, Math.min(128, label.length())).toString());
            Bitmap icon = icon(launcher, shortcut);
            if (icon != null) row.putParcelable("icon", icon);
            rows.add(row);
            if (rows.size() == MAX_ROWS) break;
        }
        Bundle reply=new Bundle();
        reply.putParcelableArrayList("rows", rows);
        return reply;
    }

    private static Bitmap icon(LauncherApps launcher, ShortcutInfo shortcut) {
        try {
            Drawable icon = launcher.getShortcutIconDrawable(shortcut, 0);
            if (icon == null) return null;
            Bitmap bitmap = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888);
            icon.setBounds(0, 0, ICON_SIZE, ICON_SIZE);
            icon.draw(new Canvas(bitmap));
            return bitmap;
        } catch (RuntimeException unavailable) { return null; }
    }

    static Drawable sourceIcon(Context context,ContactAddress address) {
        String source=address==null?PACKAGE:android.provider.Telephony.Sms.getDefaultSmsPackage(context);
        try {
            if(source!=null)return context.getPackageManager().getApplicationIcon(source);
        }catch(android.content.pm.PackageManager.NameNotFoundException unavailable){ /* Use the fallback glyph. */ }
        return context.getDrawable(address==null?android.R.drawable.sym_def_app_icon:address.iconResource());
    }

    static Bitmap smsAvatar(Context context,String key) {
        String saved=ShortcutSettingsClient.contactAvatar(context,key);
        if(saved!=null)try{
            byte[] bytes=Base64.decode(saved,Base64.DEFAULT);
            return android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length);
        }catch(IllegalArgumentException invalid){ /* Use an initial when the thumbnail is unavailable. */ }
        return null;
    }

    static Drawable contactIcon(Context context,Bitmap avatar,ContactAddress address,String label) {
        final int size=96;
        Bitmap icon=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(icon);
        android.graphics.Paint paint=new android.graphics.Paint(3);
        if(avatar!=null){
            android.graphics.BitmapShader shader=new android.graphics.BitmapShader(avatar,
                    android.graphics.Shader.TileMode.CLAMP,android.graphics.Shader.TileMode.CLAMP);
            float scale=(float)size/Math.min(avatar.getWidth(),avatar.getHeight());
            android.graphics.Matrix matrix=new android.graphics.Matrix();
            matrix.setScale(scale,scale);
            matrix.postTranslate((size-avatar.getWidth()*scale)/2,(size-avatar.getHeight()*scale)/2);
            shader.setLocalMatrix(matrix);paint.setShader(shader);
        }else paint.setColor(0xff476fa4);
        canvas.drawCircle(48,48,48,paint);paint.setShader(null);
        if(avatar==null && label!=null && !label.isBlank()){
            paint.setColor(0xffffffff);paint.setTextSize(42);paint.setTextAlign(android.graphics.Paint.Align.CENTER);
            float center=48-(paint.ascent()+paint.descent())/2;
            canvas.drawText(label.substring(0,label.offsetByCodePoints(0,1)),48,center,paint);
        }
        paint.setColor(0xfff4f7fb);canvas.drawCircle(76,76,20,paint);
        Drawable source=sourceIcon(context,address);
        if(source!=null){
            int save=canvas.save();
            android.graphics.Path mask=new android.graphics.Path();mask.addCircle(76,76,16,android.graphics.Path.Direction.CW);
            canvas.clipPath(mask);source.setBounds(60,60,92,92);source.draw(canvas);canvas.restoreToCount(save);
        }
        return new android.graphics.drawable.BitmapDrawable(context.getResources(),icon);
    }

    static Bundle open(Context context, Bundle input) {
        Bundle result = new Bundle();
        String key = input == null ? null : input.getString("key");
        if (!isWechatKey(key)) return result;
        try {
            String id = new String(Base64.decode(key, Base64.URL_SAFE), StandardCharsets.UTF_8);
            LauncherApps launcher = context.getSystemService(LauncherApps.class);
            List<ShortcutInfo> items = pinned(launcher,id);
            if (items == null || items.stream().noneMatch(item -> eligible(item) && id.equals(item.getId()))) return result;
            launcher.startShortcut(PACKAGE, id, null, null, Process.myUserHandle());
            result.putBoolean("opened", true);
        } catch (RuntimeException unavailable) { /* The launcher shortcut may have expired. */ }
        return result;
    }
}
