package io.github.zerohomers0.onesteplite;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A bounded recent-content popup whose source window survives an active drag. */
final class ContentPanel {
    private final Context context;
    private final View anchor;
    private final Runnable capture;
    private final java.util.function.Supplier<android.graphics.Rect> bounds;
    private static final ExecutorService WORKER = BackgroundExecutor.single("OneStepLite-content-panel");
    private Dialog dialog;
    private ContentPanelLayout shell;
    private GridLayout grid;
    private ScrollView scroll;
    private int timeGroup=-1;
    private Dialog preview;
    private ImageView previewImageView;
    private Bitmap previewPixels;
    private int previewGeneration;
    private ImageTextRequest recognition;
    private ShareReadLease recognitionRead;
    private final ClipboardHistory history;
    private final ContentSelection selection = new ContentSelection();
    private final java.util.LinkedHashMap<String,ContentEntry> entries = new java.util.LinkedHashMap<>();
    private final java.util.Map<String,View> tiles = new java.util.HashMap<>();
    private boolean selecting;
    private volatile boolean clearingMedia;
    private int owner=-1;
    private int tab;
    private volatile int generation;
    private int imageSize,contentWidth;
    private boolean dragging;
    private record RetrySelection(int owner,int page,int scrollY,boolean selecting,java.util.List<String> keys) {}
    private RetrySelection retrySelection;
    boolean isDragging(){return dragging;}
    void delivery(boolean success,boolean ownSource) {
        if(!ownSource)return;
        if(success && dragging)dragEnded(true);
        RetrySelection retry=retrySelection;
        retrySelection=null;
        if(success)return;
        if(dragging){dragEnded(false);return;}
        if(dialog!=null || retry==null || retry.owner()!=CurrentUser.id() || !anchor.isShown())return;
        tab=retry.page();
        selecting=retry.selecting();
        selection.position(tab,retry.scrollY());
        for(String key:retry.keys())selection.toggle(tab,key);
        open();
    }
    private CancellationSignal query;
    private ClipboardManager visibleClipboard;
    private boolean clipboardDirty;
    private final ClipboardManager.OnPrimaryClipChangedListener clipboardListener=this::scheduleClipboardRefresh;
    private final Runnable refreshClipboard=this::refreshClipboard;

    private void scheduleClipboardRefresh() {
        if(dialog==null || tab!=2)return;
        clipboardDirty=true;
        anchor.removeCallbacks(refreshClipboard);anchor.post(refreshClipboard);
    }

    private void refreshClipboard() {
        if(!clipboardDirty || dialog==null || tab!=2 || preview!=null || dragging || selecting)return;
        selection.position(tab,scroll.getScrollY());
        load();
    }

    private void watchClipboard(boolean visible) {
        if(visible && visibleClipboard==null) {
            ClipboardManager manager=context.getSystemService(ClipboardManager.class);
            if(manager!=null)try{
                manager.addPrimaryClipChangedListener(clipboardListener);visibleClipboard=manager;
            }catch(RuntimeException unavailable){ /* Refresh on the next page visit. */ }
        } else if(!visible) {
            anchor.removeCallbacks(refreshClipboard);clipboardDirty=false;
            if(visibleClipboard!=null)try{visibleClipboard.removePrimaryClipChangedListener(clipboardListener);}
            catch(RuntimeException unavailable){ /* Clipboard service may have disconnected. */ }
            visibleClipboard=null;
        }
    }

    private Uri watchedMedia;
    private boolean mediaDirty,batchEntries;
    private final Runnable refreshMedia=this::refreshMedia;
    private final android.database.ContentObserver mediaObserver=new android.database.ContentObserver(
            new android.os.Handler(android.os.Looper.getMainLooper())) {
        @Override public void onChange(boolean selfChange) {
            mediaDirty=true;anchor.removeCallbacks(refreshMedia);anchor.postDelayed(refreshMedia,250);
        }
    };

    private void refreshMedia() {
        if(!mediaDirty || dialog==null || watchedMedia==null || dragging || selecting || preview!=null)return;
        loadMedia(true);
    }

    private void watchMedia(Uri uri) {
        if(java.util.Objects.equals(uri,watchedMedia))return;
        anchor.removeCallbacks(refreshMedia);mediaDirty=false;
        if(watchedMedia!=null)try{context.getContentResolver().unregisterContentObserver(mediaObserver);}
        catch(RuntimeException unavailable){ /* The media provider may have disconnected. */ }
        watchedMedia=null;
        if(uri!=null)try{
            context.getContentResolver().registerContentObserver(uri,true,mediaObserver);
            watchedMedia=uri;
        }catch(RuntimeException unavailable){ /* Refresh when the page is opened again. */ }
    }
    private ModalIslandLease island;

    ContentPanel(View anchor, java.util.function.Supplier<android.graphics.Rect> bounds,
            ClipboardHistory history,Runnable capture) {
        this.anchor = anchor;
        context = anchor.getContext();
        this.capture=capture;
        this.bounds = bounds;
        this.history = history;
        history.onChanged(this::scheduleClipboardRefresh);
    }

    // WMS x/y below use physical display bounds, independently of text direction.
    @android.annotation.SuppressLint("RtlHardcoded")
    void open() {
        if (dialog != null) { close(); return; }
        retrySelection=null;
        if (!ContentAccessCompat.currentProcessUser()) { message("暂不支持此用户的内容访问"); return; }
        if(owner!=CurrentUser.id()) { selection.reset();selecting=false;owner=CurrentUser.id(); }
        Context windowContext = context.createDisplayContext(anchor.getDisplay())
                .createWindowContext(WindowTypes.SYSTEM_UI_DIALOG, null);
        var themed=new android.view.ContextThemeWrapper(windowContext,HyperOsStyle.dark(context)
                ?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert);
        var portrait = new android.content.res.Configuration();
        portrait.orientation = android.content.res.Configuration.ORIENTATION_PORTRAIT;
        var physical = windowContext.getSystemService(WindowManager.class).getMaximumWindowMetrics().getBounds();
        float density = windowContext.getResources().getDisplayMetrics().density;
        portrait.screenWidthDp = Math.round(Math.min(physical.width(), physical.height()) / density);
        portrait.screenHeightDp = Math.round(Math.max(physical.width(), physical.height()) / density);
        themed.applyOverrideConfiguration(portrait);
        dialog = new WorkspaceDialog(themed,()->{
            if(preview!=null)closePreview();else if(selecting)finishSelection();else close();});
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        shell=new ContentPanelLayout(themed,selected->{
            selection.position(tab,scroll.getScrollY());tab=selected;load();
        });
        ContentPanelLayout panel=shell;
        scroll=shell.scroll;grid=shell.grid;
        dialog.setContentView(panel);
        final Dialog opened = dialog;
        dialog.setOnDismissListener(ignored -> {
            if (dialog == opened) close();
        });
        Window window = dialog.getWindow();
        if (window == null) { close(); return; }
        window.setType(WindowTypes.SYSTEM_UI_DIALOG);
        window.setBackgroundDrawable(new ColorDrawable(android.graphics.Color.TRANSPARENT));
        WindowManager.LayoutParams attrs = window.getAttributes();
        attrs.setTitle("OneStepLiteContentPanel");
        attrs.gravity = Gravity.TOP | Gravity.LEFT;
        attrs.flags|=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                |WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        attrs.setFitInsetsTypes(0);
        attrs.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        var main=bounds.get();
        if(main==null || main.isEmpty()){close();return;}
        positionPanel(window,attrs);
        HostWindowPolicy.configure(attrs);
        window.setAttributes(attrs);
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDecorFitsSystemWindows(false);
        dialog.show();
        contentWidth=Math.max(1,attrs.width-2*dp(ContentPanelLayout.INSET_DP));
        imageSize = Math.max(1, (contentWidth - 6*dp(1)) / 3);
        WorkspacePopupStyle.glassWindow(window,themed);
        island = new ModalIslandLease(panel);
        island.start();
        load();
    }

    private void clearRecords() {
        if(tab==2){clearClipboard();return;}
        clearMediaRecords();
    }

    private void clearClipboard() {
        history.clear();
        preferences().edit().putLong("clipboard_cleared_at",System.currentTimeMillis()).apply();
        selection.clear(tab);load();
        message("已清空历史");
    }

    private void clearMediaRecords() {
        if(clearingMedia)return;
        int page=tab,user=CurrentUser.id();
        java.util.Set<String> mounted=new java.util.LinkedHashSet<>(entries.keySet());
        java.util.Set<String> hidden=new java.util.LinkedHashSet<>(
                preferences().getStringSet("hidden_"+page,java.util.Collections.emptySet()));
        cancelQuery();
        int token=generation;
        CancellationSignal signal=new CancellationSignal();query=signal;clearingMedia=true;
        shell.status("正在清除记录…");
        refreshSelection();
        WORKER.execute(()->{
            java.util.Set<String> scanned=scanMediaKeys(token,page,hidden,signal);
            boolean posted=anchor.post(()->{
                if(query!=signal)return;
                query=null;clearingMedia=false;
                if(!valid(token,user) || page!=tab)return;
                java.util.Set<String> existing=preferences().getStringSet("hidden_"+page,
                        java.util.Collections.emptySet());
                java.util.List<String> order=new java.util.ArrayList<>();
                java.util.Set<String> ordered=new java.util.HashSet<>();
                for(String key:preferences().getString("hidden_order_"+page,"").split("\n"))
                    if(!key.isEmpty() && existing.contains(key) && ordered.add(key))order.add(key);
                for(String key:existing)if(ordered.add(key))order.add(key);
                for(String key:mounted)if(ordered.add(key))order.add(key);
                for(String key:scanned)if(ordered.add(key))order.add(key);
                while(order.size()>256)order.remove(0);
                java.util.LinkedHashSet<String> merged=new java.util.LinkedHashSet<>(order);
                preferences().edit().putStringSet("hidden_"+page,merged)
                        .putString("hidden_order_"+page,String.join("\n",order)).apply();
                selection.clear(page);load();
                message("已清除显示记录，原文件保留");
            });
            if(!posted && token==generation)clearingMedia=false;
        });
    }

    private java.util.Set<String> scanMediaKeys(int token,int page,java.util.Set<String> hidden,
            CancellationSignal signal) {
        java.util.List<ContentEntry> rows=new java.util.ArrayList<>();
        try {
            if(page==1)rows.addAll(RecentFilesSource.load(context,signal,hidden));
            else readImages(signal,hidden,rows);
        } catch(RuntimeException unavailable){ /* The mounted rows are still cleared below. */ }
        if(page==1 && !signal.isCanceled())rows.addAll(inboxRows(token,page,hidden,signal));
        java.util.Set<String> keys=new java.util.LinkedHashSet<>();
        for(ContentEntry row:rows)keys.add(row.key);
        return keys;
    }

    private android.content.SharedPreferences preferences() {
        if(owner!=CurrentUser.id() || !ContentAccessCompat.currentProcessUser())
            throw new IllegalStateException("Content user changed");
        return ContentAccessCompat.privateStorage(context)
                .getSharedPreferences("onesteplite_content_"+owner,Context.MODE_PRIVATE);
    }

    private TextView label(String text) {
        TextView view = new TextView(shell.getContext());
        view.setText(text);
        view.setTextSize(12);
        view.setTextColor(HyperOsStyle.textPrimary(context));
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(6), dp(8), dp(6), dp(8));
        return view;
    }

    private void load() {
        cancelQuery();
        mediaDirty=false;clipboardDirty=false;
        watchClipboard(tab==2);
        watchMedia(tab==0?MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                :tab==1?MediaStore.Files.getContentUri("external"):null);
        shell.select(tab);
        shell.clearStatus();grid.removeAllViews();
        clearEntries();refreshSelection();
        if (tab == 2) {
            history.start();
            int token=generation,user=CurrentUser.id();
            long clearedAt=preferences().getLong("clipboard_cleared_at",0L);
            WORKER.execute(()->clipboard(token,user));
            WORKER.execute(()->loadImportedClipboard(token,user,clearedAt));return;
        }
        loadMedia(false);
    }

    private void loadMedia(boolean refresh) {
        if(refresh)cancelQuery();
        mediaDirty=false;
        int token=generation,user=CurrentUser.id(),page=tab;
        CancellationSignal signal=new CancellationSignal();query=signal;
        java.util.Set<String> hidden=new java.util.HashSet<>(preferences()
                .getStringSet("hidden_"+page,java.util.Collections.emptySet()));
        if(!refresh)shell.status(page==1?"正在读取最近文件…":"正在读取近期图片…");
        boolean earlyImages=page==0 && !refresh && selection.position(page)==0;
        WORKER.execute(()->readMedia(token,user,page,signal,hidden,refresh,earlyImages));
    }

    private void readMedia(int token,int user,int page,CancellationSignal signal,
            java.util.Set<String> hidden,boolean refresh,boolean earlyImages) {
        java.util.List<ContentEntry> rows=new java.util.ArrayList<>();
        boolean unavailable=false;
        try {
            if(page==1)rows.addAll(RecentFilesSource.load(context,signal,hidden));
            else readImages(signal,hidden,rows);
        } catch(RuntimeException denied) {unavailable=true;}
        if(page==1 && !signal.isCanceled())rows.addAll(inboxRows(token,page,hidden,signal));
        if(signal.isCanceled()){releaseRows(rows);return;}
        rows.sort(java.util.Comparator.comparingLong((ContentEntry row)->row.addedAt).reversed());
        if(earlyImages && !rows.isEmpty()){
            publishImagePages(token,user,rows,signal,unavailable);return;
        }
        deduplicateRows(rows,page==0,signal);
        if(page==0)loadImageThumbnails(rows,signal);
        if(signal.isCanceled()){releaseRows(rows);return;}
        boolean denied=unavailable;
        if(!anchor.post(()->applyMedia(token,user,page,rows,refresh,denied)))releaseRows(rows);
    }

    private void publishImagePages(int token,int user,java.util.List<ContentEntry> rows,
            CancellationSignal signal,boolean unavailable) {
        java.util.Set<Uri> uris=new java.util.HashSet<>();
        java.util.Set<String> digests=new java.util.HashSet<>();
        int[] remaining={32*1024*1024};byte[] buffer=new byte[32*1024];
        java.util.List<ContentEntry> batch=new java.util.ArrayList<>(12);
        boolean first=true;
        for(ContentEntry entry:rows){
            if(signal.isCanceled())return;
            if(!uniqueFile(entry,uris,digests,buffer,remaining,signal))continue;
            batch.add(entry);
            if(batch.size()<12)continue;
            if(!publishImagePage(token,user,batch,signal,unavailable,first))return;
            first=false;batch=new java.util.ArrayList<>(12);
        }
        if(first || !batch.isEmpty())publishImagePage(token,user,batch,signal,unavailable,first);
    }

    private boolean publishImagePage(int token,int user,java.util.List<ContentEntry> batch,
            CancellationSignal signal,boolean unavailable,boolean first) {
        loadImageThumbnails(batch,signal);
        if(signal.isCanceled()){releaseRows(batch);return false;}
        boolean posted=anchor.post(()->{
            if(first)applyMedia(token,user,0,batch,false,unavailable);
            else if(valid(token,user))addEntries(batch);
            else releaseRows(batch);
        });
        if(!posted)releaseRows(batch);
        return posted;
    }

    private void loadImageThumbnails(java.util.List<ContentEntry> rows,CancellationSignal signal) {
        for(int i=0;i<rows.size() && !signal.isCanceled();i++){
            ContentEntry entry=rows.get(i);
            rows.set(i,new ContentEntry(entry.key,entry.label,entry.mime,entry.text,entry.uri,
                    thumbnail(entry.uri,signal),entry.bytes,entry.addedAt,entry.originalUri));
        }
    }

    private void applyMedia(int token,int user,int page,java.util.List<ContentEntry> rows,
            boolean refresh,boolean unavailable) {
        if(!valid(token,user)){releaseRows(rows);return;}
        if(refresh && (dragging || selecting || preview!=null)){
            releaseRows(rows);mediaDirty=true;return;
        }
        if(refresh && unavailable){releaseRows(rows);return;}
        if(refresh)selection.position(page,scroll.getScrollY());
        grid.removeAllViews();clearEntries();
        addEntries(rows);
        if(rows.isEmpty())shell.status(page==1
                ?(unavailable?"无法读取系统最近文件":"暂无可访问的最近文件")
                :(unavailable?"无法读取相册，请检查系统媒体访问权限":"没有可读取的近期图片"));
        restorePosition(token,user);
    }

    private void readImages(CancellationSignal signal,java.util.Set<String> hidden,
            java.util.List<ContentEntry> rows) {
        Bundle args=new Bundle();
        args.putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER,
                "COALESCE(NULLIF(datetaken, 0), date_added * 1000) DESC, _id DESC");
        args.putInt(android.content.ContentResolver.QUERY_ARG_LIMIT,60);
        Uri collection=MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        try{readImageCollection(collection,collection,args,signal,hidden,rows,true);}
        catch(IllegalArgumentException | SecurityException unsupported){
            args.putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER,"date_added DESC, _id DESC");
            try{readImageCollection(collection,collection,args,signal,hidden,rows,true);}
            catch(IllegalArgumentException | SecurityException missingCaptureTime){
                try{readImageCollection(collection,collection,args,signal,hidden,rows,false);}
                catch(IllegalArgumentException | SecurityException denied){ /* Try the Files collection. */ }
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

    private Bitmap thumbnail(Uri uri,CancellationSignal signal) {
        int side=Math.max(160,Math.min(512,imageSize));
        try{return context.getContentResolver().loadThumbnail(uri,new Size(side,side),signal);}
        catch(java.io.IOException | RuntimeException unavailable){return null;}
    }

    private void releaseRows(java.util.Collection<ContentEntry> rows) {
        for(ContentEntry row:rows)if(row.thumbnail!=null && !row.thumbnail.isRecycled())row.thumbnail.recycle();
    }

    private void deduplicateRows(java.util.List<ContentEntry> rows,boolean compareCopies,CancellationSignal signal) {
        java.util.Set<Uri> uris=new java.util.HashSet<>();
        java.util.Set<String> texts=new java.util.HashSet<>(),digests=new java.util.HashSet<>();
        int[] remaining={32*1024*1024};
        byte[] buffer=compareCopies?new byte[32*1024]:null;
        for(java.util.Iterator<ContentEntry> iterator=rows.iterator();iterator.hasNext();) {
            if(signal!=null && signal.isCanceled())return;
            ContentEntry entry=iterator.next();
            boolean duplicate=entry.text!=null && !texts.add(entry.text);
            if(!duplicate)duplicate=!uniqueFile(entry,uris,digests,buffer,remaining,signal);
            if(duplicate){iterator.remove();if(entry.thumbnail!=null)entry.thumbnail.recycle();}
        }
    }

    private boolean uniqueFile(ContentEntry entry,java.util.Set<Uri> uris,java.util.Set<String> digests,
            byte[] buffer,int[] remaining,CancellationSignal signal) {
        if(entry.originalUri!=null && !uris.add(mediaIdentity(entry.originalUri)))return false;
        if(buffer==null || entry.bytes>=8*1024*1024 || entry.uri==null || !entry.uri.equals(entry.originalUri))return true;
        // MediaStore IDs already identify native rows; hashing every image on open is unnecessary I/O.
        if("media".equals(entry.uri.getAuthority()))return true;
        String digest=contentDigest(entry.uri,buffer,remaining,signal);
        return digest==null || digests.add(digest);
    }

    private Uri mediaIdentity(Uri uri) {
        try {
            if(android.provider.DocumentsContract.isDocumentUri(context,uri)){
                Uri media=MediaStore.getMediaUri(context,uri);
                if(media!=null)uri=media;
            }
            if("media".equals(uri.getAuthority()) && uri.getPathSegments().size()>=3)
                return ContentUris.withAppendedId(MediaStore.Files.getContentUri(uri.getPathSegments().get(0)),ContentUris.parseId(uri));
        }catch(RuntimeException unavailable){/* The original URI still identifies this document. */}
        return uri;
    }

    private String contentDigest(Uri uri,byte[] buffer,int[] remaining,CancellationSignal signal) {
        int limit=Math.min(8*1024*1024,remaining[0]);
        if(limit==0)return null;
        try(java.io.InputStream stream=context.getContentResolver().openInputStream(uri)) {
            if(stream==null)return null;
            java.security.MessageDigest digest=java.security.MessageDigest.getInstance("SHA-256");
            int count=0;
            while(count<limit && (signal==null || !signal.isCanceled())) {
                int read=stream.read(buffer,0,Math.min(buffer.length,limit-count));
                if(read<0)return android.util.Base64.encodeToString(digest.digest(),android.util.Base64.NO_WRAP);
                if(read==0)return null;
                digest.update(buffer,0,read);count+=read;remaining[0]-=read;
            }
        }catch(java.io.IOException | java.security.NoSuchAlgorithmException | RuntimeException unavailable){
            // Keep an entry when its bytes could not be verified.
        }
        return null;
    }

    private boolean valid(int token, int user) {
        return dialog != null && token == generation && user == CurrentUser.id() && anchor.isShown();
    }

    private void addEntry(ContentEntry entry) {
        if(entries.containsKey(entry.key)){if(entry.thumbnail!=null && entry.thumbnail!=entries.get(entry.key).thumbnail)entry.thumbnail.recycle();return;}
        shell.clearStatus();
        if(tab==0 || tab==1)timeHeading(entry.addedAt);
        entries.put(entry.key,entry);
        Context panelContext=shell.getContext();
        View view;
        if(tab==2) {
            ClipboardRow row=new ClipboardRow(panelContext,entry);
            row.setActions(()->!selecting && !dragging && entries.get(entry.key)==entry,
                    entry.text==null?null:()->{
                        if(!selecting && !dragging && entries.get(entry.key)==entry)textPreview(entry);
                    },()->{
                        if(!selecting && !dragging && entries.get(entry.key)==entry)deleteClipboardEntry(entry);
                    });
            view=row;
        } else if(tab==1 && entry.uri!=null) {
            view=new RecentFileRow(panelContext,entry);
        } else if(entry.thumbnail!=null) {
            ImageView image=new ImageView(panelContext);image.setImageBitmap(entry.thumbnail);
            android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();
            shape.setColor(HyperOsStyle.controlFill(context,false));shape.setCornerRadius(dp(8));
            image.setBackground(shape);image.setClipToOutline(true);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);view=image;
        } else {
            TextView text=label(entry.label);text.setMaxLines(tab==2?4:3);view=text;
        }
        view.setContentDescription(tab==0 && entry.mime.startsWith("image/")?imageDescription(entry)
                :entry.label+(tab==2 && entry.text!=null?"，点击分词，长按后移动拖曳全文"
                :tab==1?"，点击打开，长按拖曳分享":"，长按拖曳分享"));
        view.setOnClickListener(v->{
            if(selecting) {
                selectEntry(entry);
            } else if(tab==2 && entry.text!=null)textPreview(entry);
            else if(tab==1)openFile(entry);
            else if(tab!=1 && (entry.text!=null || entry.mime.startsWith("image/")))preview(entry);
        });
        bindEntryGesture(view,entry);
        GridLayout.LayoutParams params=new GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),GridLayout.spec(GridLayout.UNDEFINED,entry.thumbnail==null?3:1));
        boolean list=tab!=0;
        params.columnSpec=GridLayout.spec(GridLayout.UNDEFINED,list?3:1);
        params.width=list?contentWidth:imageSize;
        params.height=list?ContentRowStyle.height(panelContext):imageSize;
        if(list)params.setMargins(0,0,0,dp(6));else params.setMargins(dp(1),dp(1),dp(1),dp(1));
        grid.addView(view,params);tiles.put(entry.key,view);if(!batchEntries)refreshSelection();
    }

    private void addEntries(java.util.Collection<ContentEntry> rows){
        batchEntries=true;
        try{for(ContentEntry entry:rows)addEntry(entry);}
        finally{batchEntries=false;refreshSelection();}
    }

    private void deleteClipboardEntry(ContentEntry entry) {
        var prefs=preferences();
        if(entry.key.startsWith("inbox:")){
            var hidden=new java.util.LinkedHashSet<>(prefs.getStringSet(
                    "hidden_clipboard_inbox",java.util.Collections.emptySet()));
            hidden.add(entry.key);
            while(hidden.size()>256)hidden.remove(hidden.iterator().next());
            prefs.edit().putStringSet("hidden_clipboard_inbox",hidden).apply();
        }else{
            if(entry.text!=null)history.remove(entry.text);
            ClipboardManager manager=context.getSystemService(ClipboardManager.class);
            try {
                ClipData current=manager==null?null:manager.getPrimaryClip();
                if(current!=null){
                    SharePayload payload=new SharePayload(current);
                    boolean matches=entry.text!=null?entry.text.equals(payload.text):payload.uris.contains(entry.uri);
                    if(matches){
                        long timestamp=current.getDescription().getTimestamp();
                        var hidden=new java.util.LinkedHashSet<String>();
                        if(prefs.getLong("hidden_primary_clip",-1)==timestamp)
                            hidden.addAll(prefs.getStringSet("hidden_primary_clip_items",java.util.Collections.emptySet()));
                        hidden.add(entry.key);
                        prefs.edit().putLong("hidden_primary_clip",timestamp)
                                .putStringSet("hidden_primary_clip_items",hidden).apply();
                    }
                }
            }catch(RuntimeException unavailable){ /* The history entry is already removed. */ }
        }
        selection.position(tab,scroll.getScrollY());
        load();
    }

    private void timeHeading(long timestamp) {
        java.time.LocalDate date=timestamp>0?java.time.Instant.ofEpochMilli(timestamp)
                .atZone(java.time.ZoneId.systemDefault()).toLocalDate():null;
        long age=date==null?Long.MAX_VALUE:java.time.LocalDate.now().toEpochDay()-date.toEpochDay();
        int group=date==null?5:age<=0?0:age==1?1:age<=7?2:age<=30?3:4;
        if(group==timeGroup)return;
        timeGroup=group;
        shell.heading(switch(group){
            case 0->"今天";case 1->"昨天";case 2->"最近 7 天";case 3->"最近 30 天";
            case 4->"更早";default->"日期未知";
        },contentWidth);
    }

    private void finishSelection() {
        selecting=false;selection.clearSelections();refreshSelection();refreshMedia();refreshClipboard();
    }

    private void bindEntryGesture(View view,ContentEntry entry) {
        final int slop=android.view.ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
        final class Hold implements View.OnTouchListener,View.OnLongClickListener {
            private boolean touching,armed,consumed;
            private float x,y;

            @Override public boolean onLongClick(View source) {
                if(consumed)return true;
                if(!touching){selecting=true;selectEntry(entry);return true;}
                armed=true;source.getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }

            @Override public boolean onTouch(View source,android.view.MotionEvent event) {
                switch(event.getActionMasked()){
                    case android.view.MotionEvent.ACTION_DOWN:
                        touching=true;armed=false;consumed=false;
                        x=event.getRawX();y=event.getRawY();
                        break;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if(armed && Math.hypot(event.getRawX()-x,event.getRawY()-y)>slop){
                            armed=false;consumed=true;source.setPressed(false);
                            beginEntry(source,entry);
                        }
                        break;
                    case android.view.MotionEvent.ACTION_UP:
                        if(armed){selecting=true;selectEntry(entry);}
                        touching=false;armed=false;
                        break;
                    case android.view.MotionEvent.ACTION_POINTER_DOWN:
                        source.cancelLongPress();consumed=true;
                        // Fall through to release the armed gesture.
                    case android.view.MotionEvent.ACTION_CANCEL:
                        touching=false;armed=false;
                        break;
                    default:break;
                }
                return consumed;
            }
        }
        Hold hold=new Hold();view.setOnTouchListener(hold);view.setOnLongClickListener(hold);
    }

    private void selectEntry(ContentEntry entry) {
        if(!selection.toggle(tab,entry.key))message("一次最多选择32项");
        refreshSelection();
    }

    private void openFile(ContentEntry entry) {
        if(entry.uri==null)return;
        android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_VIEW)
                .setDataAndType(entry.uri,entry.mime).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                        |android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(entry.clip());
        try{context.startActivity(intent);close();}
        catch(RuntimeException unavailable){message("无法打开此文件，可长按拖曳分享");}
    }

    private void loadImportedClipboard(int token,int user,long clearedAt) {
        java.util.List<ContentEntry> rows=inboxRows(token,2,preferences().getStringSet(
                "hidden_clipboard_inbox",java.util.Collections.emptySet()),null);
        anchor.post(()->{
            if(!valid(token,user))return;
            boolean heading=false;
            java.util.Set<String> knownTexts=new java.util.HashSet<>();
            for(ContentEntry row:entries.values())if(row.text!=null)knownTexts.add(row.text);
            for(ContentEntry entry:rows) {
                if(entry.addedAt<=clearedAt)continue;
                if(entry.text!=null && !knownTexts.add(entry.text))continue;
                if(!heading){shell.heading("应用分享的文字",contentWidth);heading=true;}
                addEntry(entry);
            }
            restorePosition(token,user);
        });
    }

    private java.util.List<ContentEntry> inboxRows(int token,int page,java.util.Set<String> hidden,
            CancellationSignal signal) {
        java.util.List<ContentEntry> entries=new java.util.ArrayList<>();
        try {
            Bundle result=context.getContentResolver().call(ContentInboxProvider.ROOT,"list",null,null);
            if(result==null)return entries;
            org.json.JSONArray rows=new org.json.JSONArray(result.getString("rows","[]"));
            for(int i=0;i<rows.length() && token==generation;i++) {
                org.json.JSONObject row=rows.getJSONObject(i);
                String mime=row.optString("mime","application/octet-stream");
                if(row.optBoolean("staged") || row.optBoolean("shelf_removed"))continue;
                boolean text=row.has("text");
                String name=row.optString("name","导入内容");
                if(page==2?!text:page!=1 || text || row.optBoolean("captured")
                        || RecentFilePolicy.image(name,mime) || !row.has("document_uri"))continue;
                String id=row.getString("id");
                Uri uri=text?null:ContentInboxProvider.uri(id);
                String key=text?"inbox:"+id:uri.toString();
                if(hidden.contains(key))continue;
                String label=text?row.getString("text"):name;
                entries.add(new ContentEntry(key,label,mime,text?label:null,uri,null,
                        -1,row.optLong("time"),row.has("document_uri")?Uri.parse(row.getString("document_uri")):uri));
            }
        } catch(Exception unavailable) { /* The module inbox may not yet be installed on the device. */ }
        return entries;
    }

    private void refreshSelection() {
        if(shell!=null){
            int count=selection.keys(tab).size();
            if(selecting)shell.footer("完成 · 已选 "+count+" 项",this::finishSelection);
            else shell.footer("全部清理",entries.isEmpty() || clearingMedia?null:this::clearRecords);
        }
        for(java.util.Map.Entry<String,View> tile:tiles.entrySet()) {
            android.graphics.drawable.GradientDrawable mark=null;
            if(selection.contains(tab,tile.getKey())) {
                mark=new android.graphics.drawable.GradientDrawable();
                mark.setStroke(dp(3),HyperOsStyle.CONTROL_ACCENT);mark.setCornerRadius(dp(8));
            }
            tile.getValue().setForeground(mark);
            boolean selected=selection.contains(tab,tile.getKey());
            tile.getValue().setSelected(selected);
            if(tab==0){
                ContentEntry entry=entries.get(tile.getKey());
                if(entry!=null)tile.getValue().setContentDescription(
                        (selected?"已选择，":"")+imageDescription(entry));
            }
        }
    }

    private String imageDescription(ContentEntry entry) {
        String age=entry.addedAt>0?RecentFilePolicy.age(entry.addedAt,System.currentTimeMillis()):"时间未知";
        return "图片，"+age+"，长按拖曳分享";
    }

    private boolean beginEntry(View source,ContentEntry entry) {
        java.util.List<ContentEntry> picked=new java.util.ArrayList<>();
        if(selecting && selection.contains(tab,entry.key))for(String key:selection.keys(tab)) {
            ContentEntry row=entries.get(key);if(row!=null)picked.add(row);
        }
        if(picked.isEmpty())picked.add(entry);
        java.util.LinkedHashSet<String> types=new java.util.LinkedHashSet<>();
        for(ContentEntry row:picked)types.add(row.mime);
        ClipData clip=new ClipData("内容",types.toArray(new String[0]),picked.get(0).clip().getItemAt(0));
        for(int i=1;i<picked.size();i++)clip.addItem(picked.get(i).clip().getItemAt(0));
        refreshSelection();return begin(source,clip);
    }

    private void restorePosition(int token,int user) {
        anchor.post(()->{
            if(!valid(token,user))return;
            scroll.post(()->{if(valid(token,user))scroll.scrollTo(0,selection.position(tab));});
        });
    }

    private void preview(ContentEntry entry) {
        if(tab==1)return;
        if(entry.uri==null || !entry.mime.startsWith("image/")) {textPreview(entry);return;}
        Context panelContext=shell.getContext();
        ImageView image=new ImageView(panelContext);image.setImageBitmap(entry.thumbnail);
        image.setAdjustViewBounds(true);image.setContentDescription("图片预览，长按拖曳分享");
        image.setOnLongClickListener(v->beginEntry(v,entry));
        LinearLayout body=new LinearLayout(panelContext);body.setOrientation(LinearLayout.VERTICAL);
        WorkspacePopupStyle.decorate(body,null);body.addView(image,new LinearLayout.LayoutParams(-1,0,1));
        WorkspacePopupStyle.heading(body,"图片预览",this::closePreview);
        TextView recognize=label("识别文字");recognize.setGravity(Gravity.CENTER);
        WorkspacePopupStyle.styleAction(recognize,false);
        recognize.setOnClickListener(v->recognize(entry,recognize));
        LinearLayout actions=new LinearLayout(panelContext);actions.addView(recognize,WorkspacePopupStyle.actionCell(panelContext));body.addView(actions);
        showPreview(body);
        previewImageView=image;
        final Dialog window=preview;
        final int token=generation;
        final int detail=previewGeneration;
        WORKER.execute(()->{
            try {
                Bitmap bitmap=android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(
                        context.getContentResolver(),entry.uri),(decoder,info,input)->{
                    int width=info.getSize().getWidth(),height=info.getSize().getHeight();
                    int[] size=ContentCapturePolicy.decodeSize(width,height,2048);
                    decoder.setTargetSize(size[0],size[1]);
                    decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                });
                anchor.post(()->{
                    if(preview==window && token==generation && detail==previewGeneration && window!=null && window.isShowing()){
                        previewPixels=bitmap;image.setImageBitmap(bitmap);
                    }
                    else bitmap.recycle();
                });
            } catch(Exception unavailable) { /* Keep the bounded thumbnail preview. */ }
        });
    }

    private void textPreview(ContentEntry entry) {
        WordSelectionPane body=new WordSelectionPane(shell.getContext(),entry.text==null?entry.label:entry.text,
                (view,text)->begin(view,ClipData.newPlainText("选中文字",text)),this::closePreview);
        showPreview(body);
    }

    private void showPreview(View content) {
        closePreview();
        if(dialog==null)return;
        preview=dialog;shell.push(content);
    }

    private void recognize(ContentEntry entry,TextView action) {
        if(preview==null || recognition!=null || entry.uri==null)return;
        Dialog opened=preview;int token=generation;action.setEnabled(false);action.setText("正在识别…");
        recognition=new ImageTextRequest(context,entry.uri,(text,error)->{
            recognition=null;
            if(preview!=opened || token!=generation || !anchor.isShown())return;
            action.setEnabled(true);action.setText("识别文字");
            if(error!=null){message(error);return;}
            textPreview(new ContentEntry("ocr",text,"text/plain",text,null,null));
        });
        recognition.start();
    }

    void recognizeImage(Uri uri,ShareReadLease read) {
        if(dialog==null){read.close();return;}
        ContentEntry entry=new ContentEntry("ocr-image","图片","image/*",null,uri,null);
        preview(entry);recognitionRead=read;
        TextView action=label("识别文字");recognize(entry,action);
    }
    void showExtractedImage(Uri uri){
        try{if(dialog==null)open();if(dialog!=null)previewImage(uri);}
        catch(RuntimeException unavailable){close();message("无法打开提取图片");}
    }

    void previewImage(Uri uri){preview(new ContentEntry("extracted-image","图片","image/jpeg",null,uri,null));}

    private void closePreview() {
        previewGeneration++;
        if(shell!=null)shell.pop(true);
        if(shell!=null)shell.setAlpha(1f);
        if(recognition!=null){recognition.close();recognition=null;}
        if(recognitionRead!=null){recognitionRead.close();recognitionRead=null;}
        Dialog old=preview;preview=null;
        if(old!=null && old!=dialog) { old.setOnDismissListener(null);old.dismiss(); }
        if(previewImageView!=null){previewImageView.setImageDrawable(null);previewImageView=null;}
        if(previewPixels!=null){previewPixels.recycle();previewPixels=null;}
        if(old!=null){refreshMedia();refreshClipboard();}
    }

    private void clipboard(int token,int user) {
        java.util.List<ContentEntry> current=new java.util.ArrayList<>();
        java.util.List<ContentEntry> pinnedRows=new java.util.ArrayList<>();
        java.util.List<ContentEntry> historyRows=new java.util.ArrayList<>();
        String clipboardError=null;
        try {
            ClipboardManager manager = context.getSystemService(ClipboardManager.class);
            ClipData data = manager == null ? null : manager.getPrimaryClip();
            if(data!=null && data.getItemCount()>0) {
                android.os.PersistableBundle extras=data.getDescription().getExtras();
                if(extras==null || !extras.getBoolean("android.content.extra.IS_SENSITIVE")) {
                    SharePayload payload=new SharePayload(data);
                    if(!payload.text.isEmpty())current.add(new ContentEntry("text:"+payload.text,payload.text,
                            "text/plain",payload.text,null,null));
                    for(Uri uri:payload.uris)current.add(new ContentEntry("clipboard:"+uri,
                            "剪贴板文件，长按拖曳",payload.mime,null,uri,null));
                    var prefs=preferences();
                    if(data.getDescription().getTimestamp()==prefs.getLong("hidden_primary_clip",-1)){
                        var hidden=prefs.getStringSet("hidden_primary_clip_items",java.util.Collections.emptySet());
                        current.removeIf(entry->hidden.contains(entry.key));
                    }
                }
            }
        } catch (RuntimeException unavailable) {
            clipboardError="当前剪贴板暂不支持此内容";
        }
        try {
            java.util.Set<String> currentKeys=new java.util.HashSet<>();
            for(ContentEntry row:current)currentKeys.add(row.key);
            for(ClipboardHistory.Record record:history.records()) {
                String key="text:"+record.text;
                if(!currentKeys.add(key))continue;
                (record.pinned?pinnedRows:historyRows).add(new ContentEntry(key,record.text,
                        "text/plain",record.text,null,null,-1,record.time));
            }
        } catch (RuntimeException unavailable) { clipboardError="剪贴板历史暂不可用"; }
        if(token!=generation)return;
        String error=clipboardError;
        anchor.post(()->applyClipboard(current,pinnedRows,historyRows,error,token,user));
    }

    private void applyClipboard(java.util.List<ContentEntry> current,
            java.util.List<ContentEntry> pinnedRows,
            java.util.List<ContentEntry> historyRows,String error,int token,int user) {
        if(!valid(token,user))return;
        if(!current.isEmpty())shell.heading("当前剪贴板",contentWidth);
        addEntries(current);
        if(error!=null)shell.heading(error,contentWidth);
        if(!pinnedRows.isEmpty()){
            shell.heading("已固定",contentWidth);
            addEntries(pinnedRows);
        }
        batchEntries=true;
        try {
            for(ContentEntry entry:historyRows) {
                timeHeading(entry.addedAt);
                addEntry(entry);
            }
        } finally {batchEntries=false;refreshSelection();}
        if(entries.isEmpty())shell.status(error==null?"暂无剪贴板内容":error+"\n暂无历史记录");
        restorePosition(token,user);
    }

    private boolean begin(View source, ClipData clip) {
        if (!ContentAccessCompat.currentProcessUser()) return false;
        retrySelection=null;
        source.setOnDragListener((view,event)->{
            if(event.getAction()==android.view.DragEvent.ACTION_DRAG_ENDED){dragEnded(event.getResult());refreshMedia();refreshClipboard();}
            return event.getAction()!=android.view.DragEvent.ACTION_DROP;
        });
        final boolean started;
        dragging=true;
        try {
            boolean image=clip.getItemAt(0).getUri()!=null && clip.getDescription().hasMimeType("image/*");
            ContentDragShadow shadow=new ContentDragShadow(source,clip.getItemCount(),clip.getItemAt(0).getText(),image);
            shadow.mark(clip);
            started = source.startDragAndDrop(clip, shadow, new SharePayload(clip),
                    View.DRAG_FLAG_GLOBAL | View.DRAG_FLAG_GLOBAL_URI_READ);
        } catch (RuntimeException denied) {
            ContentDragMotion.close();
            dragging=false;
            message("此内容暂时无法拖曳，请使用应用原有分享");
            return false;
        }
        if(!started){dragging=false;ContentDragMotion.close();}
        if (started && dialog != null) {
            dragging = true;
            Window window = dialog.getWindow();
            if (window != null) {
                window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
                window.getDecorView().setAlpha(0f);
                setDragWindow(window,false);
            }
            if(preview!=null && preview.getWindow()!=null) {
                preview.getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
                preview.getWindow().getDecorView().setAlpha(0f);
                setDragWindow(preview.getWindow(),false);
            }
        }
        return started;
    }

    void reposition() {
        if(dialog==null || dragging || dialog.getWindow()==null)return;
        Window window=dialog.getWindow();
        WindowManager.LayoutParams attrs=window.getAttributes();
        int oldX=attrs.x,oldY=attrs.y,oldWidth=attrs.width,oldHeight=attrs.height;
        positionPanel(window,attrs);
        if(oldX==attrs.x && oldY==attrs.y && oldWidth==attrs.width && oldHeight==attrs.height)return;
        window.setAttributes(attrs);
        if(oldWidth!=attrs.width){
            contentWidth=Math.max(1,attrs.width-2*dp(ContentPanelLayout.INSET_DP));
            imageSize=Math.max(1,(contentWidth-6*dp(1))/3);
            load();
        }
    }

    void positionPanel(Window window,WindowManager.LayoutParams attrs) {
        var metrics=window.getContext().getSystemService(WindowManager.class).getMaximumWindowMetrics();
        var display=metrics.getBounds();
        var safe=metrics.getWindowInsets().getInsetsIgnoringVisibility(
                android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());
        int left=display.left+safe.left, right=display.right-safe.right;
        int top=display.top+safe.top, bottom=display.bottom-safe.bottom-dp(8);
        int[] location=new int[2];
        anchor.getLocationOnScreen(location);
        int availableHeight=Math.max(1,bottom-top);
        attrs.width=Math.max(1,Math.min(dp(440),right-left-2*dp(8)));
        attrs.height=Math.max(1,Math.min(dp(520),availableHeight));
        attrs.x=left+(right-left-attrs.width)/2-display.left;
        attrs.y=Math.max(top,Math.min(location[1]+anchor.getHeight()+dp(4),bottom-attrs.height))-display.top;
    }

    private void setDragWindow(Window window,boolean visible) {
        WorkspacePopupStyle.dragWindow(window,Math.min(100,dp(28)),visible);
    }

    void dragEnded(boolean consumed) {
        if (!dragging) return;
        dragging = false;
        if (consumed) {
            RetrySelection retry=new RetrySelection(owner,tab,scroll==null?0:scroll.getScrollY(),
                    selecting,selection.keys(tab));
            close();
            retrySelection=retry;
        }
        else if (dialog != null && dialog.getWindow() != null) {
            dialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
            dialog.getWindow().getDecorView().setAlpha(1f);
            setDragWindow(dialog.getWindow(),true);
            reposition();
            if(preview!=null && preview.getWindow()!=null) {
                preview.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
                preview.getWindow().getDecorView().setAlpha(1f);
                setDragWindow(preview.getWindow(),true);
            }
        }
    }

    void close() {
        retrySelection=null;
        watchClipboard(false);
        watchMedia(null);
        cancelQuery();
        if(scroll!=null)selection.position(tab,scroll.getScrollY());
        closePreview();
        dragging = false;selecting=false;selection.clearSelections();
        Dialog old = dialog;
        dialog = null;
        if (old != null) try { old.setOnDismissListener(null);old.dismiss(); }
        catch (RuntimeException unavailable) { android.util.Log.w(Tags.PROBE, "content popup already detached", unavailable); }
        if(grid!=null)grid.removeAllViews();
        clearEntries();
        shell=null;grid=null;scroll=null;
        releaseIsland();
    }

    private void releaseIsland() { if (island != null) { island.close(); island = null; } }
    private void clearEntries(){
        releaseRows(entries.values());
        entries.clear();tiles.clear();timeGroup=-1;
    }
    private void cancelQuery() { generation++;clearingMedia=false; if (query != null) { query.cancel(); query = null; } }
    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
    private void message(String value) {
        android.widget.Toast.makeText(context, value, android.widget.Toast.LENGTH_SHORT).show();
    }
}
