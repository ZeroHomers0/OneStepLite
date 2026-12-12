package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.content.ContentUris;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.MediaStore;
import android.util.Size;

/** Worker-side MediaStore reads. The panel owns generation checks and thumbnail lifetime. */
final class RecentImagesSource {
    private final Context context;

    RecentImagesSource(Context context) { this.context = context; }

    void loadThumbnails(java.util.List<ContentEntry> rows,CancellationSignal signal,int imageSize) {
        int side=Math.max(160,Math.min(512,imageSize));
        Size size=new Size(side,side);
        for(int i=0;i<rows.size() && !signal.isCanceled();i++){
            ContentEntry entry=rows.get(i);
            rows.set(i,new ContentEntry(entry.key,entry.label,entry.mime,entry.text,entry.uri,
                    thumbnail(entry.uri,signal,size),entry.bytes,entry.addedAt,entry.originalUri));
        }
    }

    void load(CancellationSignal signal,java.util.Set<String> hidden,
            java.util.List<ContentEntry> rows) {
        Bundle args=new Bundle();
        args.putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER,
                "COALESCE(NULLIF(datetaken, 0), date_added * 1000) DESC, _id DESC");
        args.putInt(android.content.ContentResolver.QUERY_ARG_LIMIT,60);
        Uri collection=MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        // Some providers reject expression sorting, then DATE_TAKEN itself.
        for(int attempt=0;attempt<3 && !signal.isCanceled();attempt++) {
            int before=rows.size();
            try {
                readImageCollection(collection,collection,args,signal,hidden,rows,attempt<2);
                break;
            } catch(IllegalArgumentException | SecurityException unsupported) {
                rows.subList(before,rows.size()).clear();
                args.putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER,"date_added DESC, _id DESC");
            }
        }
        if(!rows.isEmpty() || signal.isCanceled())return;
        args.putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION,"media_type=1");
        args.putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER,"date_added DESC, _id DESC");
        readImageCollection(MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL),collection,args,signal,hidden,rows,false);
    }

    private void readImageCollection(Uri queryUri,Uri collection,Bundle args,CancellationSignal signal,
            java.util.Set<String> hidden,java.util.List<ContentEntry> rows,boolean captureTime) {
        Context app=context.getApplicationContext();
        String[] columns={
                MediaStore.Images.Media._ID,MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.DATE_ADDED,MediaStore.Images.Media.SIZE,
                MediaStore.MediaColumns.RELATIVE_PATH,MediaStore.MediaColumns.IS_PENDING,
                MediaStore.MediaColumns.IS_TRASHED,MediaStore.Images.Media.DATE_TAKEN};
        if(!captureTime)columns=java.util.Arrays.copyOf(columns,columns.length-1);
        try(Cursor cursor=(app==null?context:app).getContentResolver().query(queryUri,columns,args,signal)) {
            int count=0;
            while(cursor!=null && cursor.moveToNext() && count++<60 && !signal.isCanceled()) {
                Uri uri=ContentUris.withAppendedId(collection,cursor.getLong(0));
                if(hidden.contains(uri.toString()) || cursor.getInt(5)!=0 || cursor.getInt(6)!=0
                        || MediaStoreImageBridge.isInternalPath(cursor.getString(4)))continue;
                String mime=cursor.getString(1);
                long time=captureTime?cursor.getLong(7):0;
                rows.add(new ContentEntry(uri.toString(),"近期图片",mime==null?"image/*":mime,
                        null,uri,null,cursor.isNull(3)?-1:cursor.getLong(3),time>0?time:cursor.getLong(2)*1000L));
            }
        }
    }

    private Bitmap thumbnail(Uri uri,CancellationSignal signal,Size size) {
        try{return context.getContentResolver().loadThumbnail(uri,size,signal);}
        catch(java.io.IOException | RuntimeException unavailable){return null;}
    }
}
