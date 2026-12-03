package io.github.zerohomers0.onesteplite;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** User-triggered file import/share receiver; launch tokens can only be issued by the trusted provider. */
public final class ContentImportActivity extends Activity {
    private final AtomicBoolean cancelled=new AtomicBoolean();
    private boolean importing;
    private Intent pendingShare;
    private Intent externalTarget;
    private boolean transientDrag;
    private android.os.IBinder delegatedRead,receipt;
    private String operation="";
    private final AtomicBoolean reported=new AtomicBoolean();
    private static final AtomicBoolean BUSY=new AtomicBoolean();
    private final android.os.CancellationSignal ioSignal=new android.os.CancellationSignal();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        TextView progress=new TextView(this);progress.setText("正在准备内容…");progress.setGravity(android.view.Gravity.CENTER);
        setContentView(progress);
        String token=getIntent().getStringExtra("launch_token");
        if(token!=null) {
            ContentInboxProvider.Launch request=ContentInboxProvider.consumeRequest(token);
            if(request!=null){
                receipt=request.receipt;operation=request.operation;
            }
            if(request!=null && request.grant!=null) {
                externalTarget=request.intent;delegatedRead=request.grant;transientDrag=true;importContent(request.intent);return;
            }
            pendingShare=request==null?null:request.intent;
            getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            setContentView(new android.widget.FrameLayout(this));
            if(pendingShare==null)finish();return;
        }
        String action=getIntent().getAction();
        if(Intent.ACTION_SEND.equals(action) || Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            if(state!=null){message("导入已中止，请重新分享");finish();return;}
            importContent(getIntent());return;
        }
        if(state==null) {
            Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
            try{startActivityForResult(picker,1);}catch(RuntimeException missing){message("没有可用的文件选择器");finish();}
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if(pendingShare==null)return;
        Intent share=pendingShare;pendingShare=null;
        getWindow().getDecorView().postDelayed(()->{
            if(isFinishing() || isDestroyed())return;
            BackgroundExecutor.execute(()->deliverPrepared(share.getClipData()==null?fromExtras(share):share.getClipData(),share));
        },80L);
    }

    private void deliverPrepared(ClipData owned,Intent base) {
        try {
            if(cancelled.get() || !ShareDelivery.active(receipt)){runOnUiThread(this::finish);return;}
            owned=ShareContentPreparation.prepare(this,owned,()->!cancelled.get());
            if("com.tencent.mm".equals(base.getPackage()) && operation.isEmpty())
                owned=MediaStoreImageBridge.publish(this,owned);
            SharePayload payload=new SharePayload(owned);
            android.content.ComponentName target=base.getComponent()==null
                    ?new android.content.ComponentName(base.getPackage(),""):base.getComponent();
            Intent share;
            if(ShareActions.SMS_CONTACT.equals(operation))
                share=ContactAddress.share(this,base.getStringExtra(Intent.EXTRA_SHORTCUT_ID),payload);
            else {
                share=operation.isEmpty()?payload.intent(target):ShareActions.intent(this,payload,operation);
                ShareRoutes.copyShortcut(base,share);
            }
            share.setClipData(owned);
            ClipData prepared=owned;
            ShareDiagnostics.event(ShareDiagnostics.Stage.DELIVERY,ShareDiagnostics.Code.READY);
            runOnUiThread(()->{
                if(isFinishing() || isDestroyed() || cancelled.get() || !ShareDelivery.active(receipt)){
                    MediaStoreImageBridge.discardClipAsync(this,prepared);outcome(false,prepared);finish();return;
                }
                try{startActivity(share);}
                catch(RuntimeException unavailable){MediaStoreImageBridge.discardClipAsync(this,prepared);
                    failure(ShareDelivery.Status.OPEN_FAILED,prepared,"无法打开接收应用");finish();return;}
                recordShareLaunch(base);
                try{CaptureInboxStore.shared(this,share);}catch(RuntimeException deferred){android.util.Log.w(Tags.PROBE,"shared image retention deferred",deferred);}
                outcome(true,prepared);ShareDiagnostics.event(ShareDiagnostics.Stage.DELIVERY,ShareDiagnostics.Code.LAUNCHED);finish();
            });
        }catch(Exception unavailable){ShareDiagnostics.event(ShareDiagnostics.Stage.DELIVERY,ShareDiagnostics.Code.FAILED);
            MediaStoreImageBridge.discardClipAsync(this,owned);
            ShareDelivery.Status status=unavailable instanceof java.io.IOException || unavailable instanceof SecurityException
                    ?ShareDelivery.Status.READ_FAILED:ShareDelivery.Status.PREPARE_FAILED;
            ClipData failed=owned;
            runOnUiThread(()->{failure(status,failed,"无法准备分享内容");finish();});}
    }

    private void recordShareLaunch(Intent base) {
        android.content.ComponentName target=operation.isEmpty()?base.getComponent():ShareActions.component(operation);
        if(target==null)return;
        String shortcut=base.getStringExtra(Intent.EXTRA_SHORTCUT_ID);
        if((operation.isEmpty() || ShareActions.SMS_CONTACT.equals(operation))
                && shortcut!=null && !shortcut.isEmpty())target=ShareRoutes.conversation(target,shortcut);
        String key=target.flattenToString();
        BackgroundExecutor.execute(()->ShortcutSettingsStore.recordShare(this,key));
    }
    private void outcome(boolean success,ClipData clip) {
        if(reported.compareAndSet(false,true))ShareDelivery.report(receipt,success,clip);
    }

    private void failure(ShareDelivery.Status status,ClipData clip,String detail) {
        if(reported.compareAndSet(false,true))ShareDelivery.report(receipt,status,clip);
        if(receipt==null)message(detail);
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request!=1)return;
        if(result!=RESULT_OK || data==null){finish();return;}
        selectDocuments(data);
    }

    private void selectDocuments(Intent data) {
        ArrayList<Uri> uris=new ArrayList<>();
        if(data.getClipData()!=null)for(int i=0;i<data.getClipData().getItemCount();i++)uris.add(data.getClipData().getItemAt(i).getUri());
        else if(data.getData()!=null)uris.add(data.getData());
        if(uris.isEmpty() || uris.size()>ContentSharePolicy.MAX_ITEMS){message("一次最多选择32个文件");finish();return;}
        BackgroundExecutor.execute(()->{
            ArrayList<Uri> acquired=new ArrayList<>();
            try {
                JSONArray rows=new JSONArray();
                int flags=data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION;
                for(Uri uri:uris) {
                    if(uri==null || !"content".equals(uri.getScheme()))throw new SecurityException("Not a document URI");
                    boolean existing=false;
                    for(android.content.UriPermission permission:getContentResolver().getPersistedUriPermissions())
                        if(permission.isReadPermission() && uri.equals(permission.getUri()))existing=true;
                    getContentResolver().takePersistableUriPermission(uri,flags);
                    if(!existing)acquired.add(uri);
                    String name="系统文件",mime=getContentResolver().getType(uri);
                    try(android.database.Cursor cursor=getContentResolver().query(uri,new String[]{"_display_name"},null,null,null)) {
                        if(cursor!=null && cursor.moveToFirst())name=cursor.getString(0);
                    }
                    rows.put(new JSONObject().put("id",UUID.randomUUID().toString()).put("name",name)
                            .put("mime",mime==null?"application/octet-stream":mime).put("document_uri",uri.toString())
                            .put("time",System.currentTimeMillis()));
                }
                if(cancelled.get())throw new java.io.IOException("Selection cancelled");
                ContentInboxProvider.append(this,rows);
                runOnUiThread(()->{message("已选择系统文件，返回一步文件页即可拖曳；未复制原文件");finish();});
            } catch(Exception unavailable) {
                for(Uri uri:acquired)try{getContentResolver().releasePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
                catch(RuntimeException ignored){}
                runOnUiThread(()->{message("无法保留所选文件的读取权限，请重新选择");finish();});
            }
        });
    }

    private void importContent(Intent incoming) {
        if(importing)return;
        if(!BUSY.compareAndSet(false,true)){message("另一次导入尚未完成");finish();return;}
        importing=true;
        ShareDiagnostics.event(ShareDiagnostics.Stage.COPY,ShareDiagnostics.Code.STARTED);
        BackgroundExecutor.execute(()->{
            ArrayList<File> created=new ArrayList<>();
            try {
                ClipData clip=incoming.getClipData();
                if(clip==null)clip=fromExtras(incoming);
                SharePayload payload=new SharePayload(clip);
                if(transientDrag) {
                    ClipData owned=storeTransient(payload);
                    releaseDelegatedRead();
                    deliverPrepared(owned,externalTarget);
                    return;
                }
                long budget=ContentInboxPolicy.MAX_TOTAL;
                JSONArray rows=new JSONArray();long total=0;
                for(Uri uri:payload.uris) {
                    String id=UUID.randomUUID().toString();File target=ContentInboxProvider.file(this,id);created.add(target);
                    long copied=copy(uri,target,budget-total);total+=copied;
                    String mime=payload.mime;
                    try{String declared=getContentResolver().getType(uri);if(declared!=null)mime=declared;}
                    catch(RuntimeException unavailable){ShareDiagnostics.event(ShareDiagnostics.Stage.COPY,ShareDiagnostics.Code.UNSUPPORTED);}
                    String name="导入文件";
                    try(android.database.Cursor cursor=getContentResolver().query(uri,new String[]{"_display_name"},null,null,null)) {
                        if(cursor!=null && cursor.moveToFirst())name=cursor.getString(0);
                    }catch(RuntimeException unavailable){/* Optional source metadata must not invalidate a completed bounded copy. */}
                    ShareImageInfo info;
                    try(InputStream input=new java.io.FileInputStream(target)){info=ShareImageInfo.read(input,name,mime,payload.mime);}
                    rows.put(new JSONObject().put("id",id).put("name",info.name).put("mime",info.mime)
                            .put("time",System.currentTimeMillis()));
                }
                if(!payload.text.isEmpty())rows.put(new JSONObject().put("id",UUID.randomUUID().toString())
                        .put("name","分享的文字").put("text",payload.text).put("mime","text/plain").put("time",System.currentTimeMillis()));
                if(cancelled.get())throw new java.io.IOException("Import cancelled");
                ContentInboxProvider.append(this,rows);
                releaseDelegatedRead();
                if(externalTarget!=null) {
                    ClipData owned=null;
                    for(int i=0;i<rows.length();i++) {
                        JSONObject row=rows.getJSONObject(i);
                        ClipData.Item item=row.has("text")?new ClipData.Item(row.getString("text"))
                                :new ClipData.Item(ContentInboxProvider.uri(row.getString("id")));
                        if(owned==null)owned=new ClipData(new android.content.ClipDescription(payload.clip.getDescription()),item);else owned.addItem(item);
                    }
                    deliverPrepared(owned,externalTarget);
                } else runOnUiThread(()->{message("已加入一步内容面板，导入内容保留24小时");finish();});
            } catch(Exception error) {
                ShareDiagnostics.event(ShareDiagnostics.Stage.COPY,cancelled.get()?ShareDiagnostics.Code.CANCELLED:ShareDiagnostics.Code.FAILED);
                String detail=importFailure(error);
                runOnUiThread(()->{if(!cancelled.get())failure(ShareDelivery.Status.READ_FAILED,null,detail);finish();});
                for(File file:created)if(file.exists() && !file.delete())android.util.Log.w(Tags.PROBE,"partial inbox cleanup failed");
            } finally {releaseDelegatedRead();BUSY.set(false);}
        });
    }

    private ClipData storeTransient(SharePayload payload) throws Exception {
        ClipData owned=null;java.util.ArrayList<String> ids=new java.util.ArrayList<>();
        try {
            for(int i=0;i<payload.clip.getItemCount();i++) {
                ClipData.Item original=payload.clip.getItemAt(i);ClipData.Item stored=null;
                if(original.getUri()!=null) {
                    String mime=payload.mime;
                    try{String declared=getContentResolver().getType(original.getUri());if(declared!=null)mime=declared;}
                    catch(RuntimeException unavailable){}
                    Bundle result=DragCacheStore.storeUri(this,original.getUri(),null,mime);
                    ids.add(result.getString("id"));stored=new ClipData.Item(Uri.parse(result.getString("uri")));
                } else if(original.getText()!=null)stored=new ClipData.Item(original.getText().toString());
                if(stored==null)continue;
                if(owned==null)owned=new ClipData(new android.content.ClipDescription(payload.clip.getDescription()),stored);else owned.addItem(stored);
            }
            if(owned==null)throw new java.io.IOException("No transient content");
            return owned;
        }catch(Exception failure) {
            for(String id:ids)DragCacheStore.discard(this,id);
            throw failure;
        }
    }

    private long copy(Uri uri,File target,long budget) throws Exception {
        if(!"content".equals(uri.getScheme()))throw new SecurityException("Only content URI imports");
        long copied=0;
        long start=android.os.SystemClock.uptimeMillis();
        try(android.content.res.AssetFileDescriptor descriptor=getContentResolver().openAssetFileDescriptor(uri,"r",ioSignal);
                InputStream input=descriptor==null?null:descriptor.createInputStream();
                OutputStream output=new java.io.FileOutputStream(target)) {
            if(input==null)throw new java.io.IOException("Unreadable source");byte[] buffer=new byte[64*1024];int count;
            while((count=input.read(buffer))!=-1) {
                copied+=count;
                if(cancelled.get())throw new java.io.IOException("Import cancelled");
                if(copied>ContentInboxPolicy.MAX_FILE)throw new ImportLimit("图片或文件超过 100 MiB",ShareDiagnostics.Code.REJECTED);
                if(copied>budget)throw new ContentInboxProvider.CapacityExceeded();
                if(android.os.SystemClock.uptimeMillis()-start>60_000)
                    throw new ImportLimit("读取内容超时",ShareDiagnostics.Code.TIMEOUT);
                output.write(buffer,0,count);
            }
            if(copied==0)throw new java.io.FileNotFoundException("Empty source");
        }
        return copied;
    }

    private String importFailure(Exception error) {
        if(cancelled.get())return "";
        if(error instanceof ContentInboxProvider.CapacityExceeded){
            ShareDiagnostics.event(ShareDiagnostics.Stage.COPY,ShareDiagnostics.Code.CAPACITY);
            return "导入失败，临时区已满，请先清理已导入的内容";
        }
        if(error instanceof ImportLimit limit){
            ShareDiagnostics.event(ShareDiagnostics.Stage.COPY,limit.code);
            return "导入失败，"+limit.getMessage();
        }
        if(error instanceof SecurityException || error instanceof java.io.FileNotFoundException){
            ShareDiagnostics.event(ShareDiagnostics.Stage.READ,ShareDiagnostics.Code.REJECTED);
            return "导入失败，无法读取原文件，请重新选择图片或文件";
        }
        return "导入失败，无法复制内容到临时区";
    }

    private static final class ImportLimit extends java.io.IOException {
        final ShareDiagnostics.Code code;
        ImportLimit(String message,ShareDiagnostics.Code code){super(message);this.code=code;}
    }

    private ClipData fromExtras(Intent intent) {
        String mime=intent.getType()==null?"text/plain":intent.getType();
        ArrayList<Uri> files=intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM,Uri.class);
        Uri single=intent.getParcelableExtra(Intent.EXTRA_STREAM,Uri.class);
        ClipData data=null;
        if(files==null){files=new ArrayList<>();if(single!=null)files.add(single);}
        for(Uri uri:files) {
            if(data==null)data=new ClipData("分享",new String[]{mime},new ClipData.Item(uri));else data.addItem(new ClipData.Item(uri));
        }
        CharSequence text=intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        if(text!=null) {if(data==null)data=ClipData.newPlainText("文字",text);else data.addItem(new ClipData.Item(text));}
        return data;
    }

    private void releaseDelegatedRead(){
        android.os.IBinder old;synchronized(this){old=delegatedRead;delegatedRead=null;}DropPermissionContract.release(old);
    }
    @Override protected void onDestroy(){cancelled.set(true);ioSignal.cancel();releaseDelegatedRead();outcome(false,null);super.onDestroy();}
    private void message(String text){android.widget.Toast.makeText(this,text,android.widget.Toast.LENGTH_LONG).show();}
}
