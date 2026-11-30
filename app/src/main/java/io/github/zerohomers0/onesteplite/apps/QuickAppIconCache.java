package io.github.zerohomers0.onesteplite;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Optional worker-only cache for plain launcher bitmaps in the current user's app cache. */
final class QuickAppIconCache {
    static final int LIMIT = 64;
    private static final int MAX_EDGE = 144;
    private static final int MAX_BYTES = 128 * 1024;
    private final Context context;
    private final File directory;

    QuickAppIconCache(Context context, int user) {
        this.context = context;
        directory = new File(context.getCacheDir(), "shortcut-icons-" + user);
    }

    AtomicFile entry(ComponentName component, int iconResource, int index) {
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(component.getPackageName(), 0);
            int density = context.getResources().getDisplayMetrics().densityDpi;
            String key = component.flattenToString() + ":" + info.lastUpdateTime + ":"
                    + info.getLongVersionCode() + ":" + iconResource + ":" + density;
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            String name = index + "-" + android.util.Base64.encodeToString(hash,
                    android.util.Base64.URL_SAFE | android.util.Base64.NO_PADDING | android.util.Base64.NO_WRAP);
            return new AtomicFile(new File(directory, name + ".png"));
        } catch (Exception unavailable) {
            return null;
        }
    }

    Drawable read(AtomicFile entry) {
        if (entry == null || !entry.getBaseFile().isFile()) return null;
        try (var stream = entry.openRead()) {
            byte[] data = stream.readNBytes(MAX_BYTES + 1);
            if (data.length > MAX_BYTES) return null;
            BitmapFactory.Options limits = new BitmapFactory.Options();
            limits.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, limits);
            if (limits.outWidth <= 0 || limits.outHeight <= 0
                    || limits.outWidth > MAX_EDGE || limits.outHeight > MAX_EDGE) return null;
            Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
            return bitmap == null ? null : new BitmapDrawable(context.getResources(), bitmap);
        } catch (Exception unavailable) {
            return null;
        }
    }

    void write(AtomicFile entry, Drawable drawable, int index) {
        if (entry == null || !(drawable instanceof BitmapDrawable icon) || icon.isStateful()
                || icon.getColorFilter() != null || icon.getAlpha() != 255) return;
        Bitmap source = icon.getBitmap();
        if (source == null || source.isRecycled() || source.getConfig() == Bitmap.Config.HARDWARE) return;
        FileOutputStream output = null;
        Bitmap scaled = null;
        try {
            if (!directory.isDirectory() && !directory.mkdirs()) return;
            int[] size = ContentCapturePolicy.decodeSize(source.getWidth(), source.getHeight(), MAX_EDGE);
            scaled = Bitmap.createScaledBitmap(source, size[0], size[1], true);
            output = entry.startWrite();
            if (!scaled.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                entry.failWrite(output);
                return;
            }
            entry.finishWrite(output);
            String prefix = index + "-";
            File[] old = directory.listFiles((dir, name) -> name.startsWith(prefix));
            if (old != null) for (File file : old)
                if (!file.equals(entry.getBaseFile())) new AtomicFile(file).delete();
        } catch (Exception unavailable) {
            if (output != null) entry.failWrite(output);
        } finally {
            if (scaled != null && scaled != source) scaled.recycle();
        }
    }
}
