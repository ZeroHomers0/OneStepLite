package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.ContactsContract;
import android.util.Base64;
import java.nio.charset.StandardCharsets;

/** A single address chosen by the user through the Android contact picker. */
record ContactAddress(String address, String label, String avatar) {
    ContactAddress(String address,String label) {this(address,label,null);}
    static Intent picker() {
        return new Intent(Intent.ACTION_PICK,ContactsContract.CommonDataKinds.Phone.CONTENT_URI);
    }

    static ContactAddress read(Context context,Uri uri) {
        if(uri==null || !"content".equals(uri.getScheme()) || !contactsAuthority(uri.getAuthority()))return null;
        var resolver=context.getContentResolver();
        String number=ContactsContract.CommonDataKinds.Phone.NUMBER;
        String label=ContactsContract.Contacts.DISPLAY_NAME;
        ContactAddress result;
        try(var cursor=resolver.query(uri,new String[]{number,label},null,null,null)){
            result=cursor!=null && cursor.moveToFirst()?create(cursor.getString(0),cursor.getString(1)):null;
        }catch(RuntimeException unavailable){result=null;}
        if(result==null)try(var cursor=resolver.query(uri,new String[]{number},null,null,null)){
            if(cursor!=null && cursor.moveToFirst())result=create(cursor.getString(0),null);
        }catch(RuntimeException unavailable){return null;}
        if(result==null)return null;
        try(var cursor=resolver.query(uri,new String[]{ContactsContract.Contacts.PHOTO_THUMBNAIL_URI},null,null,null)){
            if(cursor!=null && cursor.moveToFirst())
                return new ContactAddress(result.address,result.label,thumbnail(context,cursor.getString(0)));
        }catch(RuntimeException unavailable){ /* The picker may grant the number without granting its photo. */ }
        return result;
    }

    private static boolean contactsAuthority(String authority) {
        return ContactsContract.AUTHORITY.equals(authority)
                || (android.os.Process.myUid()/100000+"@"+ContactsContract.AUTHORITY).equals(authority);
    }

    private static String thumbnail(Context context,String value) {
        if(value==null)return null;
        Uri uri=Uri.parse(value);
        if(!"content".equals(uri.getScheme()) || !contactsAuthority(uri.getAuthority()))return null;
        try{
            var source=android.graphics.ImageDecoder.createSource(context.getContentResolver(),uri);
            var image=android.graphics.ImageDecoder.decodeBitmap(source,(decoder,info,input)->{
                decoder.setTargetSize(64,64);
                decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
            });
            try(var out=new java.io.ByteArrayOutputStream()){
                return image.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out)
                        ?Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP):null;
            }finally{image.recycle();}
        }catch(RuntimeException | java.io.IOException unavailable){return null;}
    }

    static ContactAddress fromKey(String key) {
        if(!key.startsWith("sms:"))return null;
        try {
            String[] parts=key.split(":",-1);
            if(parts.length!=3 || key.length()>1600)return null;
            return create(decode(parts[1]),decode(parts[2]));
        } catch(IllegalArgumentException invalid){return null;}
    }

    private static ContactAddress create(String address,String label) {
        if(address==null || address.length()>128)return null;
        address=address.trim().replaceAll("[ ()\\-\\u00a0]","");
        if(!address.matches("\\+?[0-9]{1,32}"))return null;
        if(label==null || label.isBlank())label=address;
        return new ContactAddress(address,label.substring(0,Math.min(96,label.length())));
    }

    String key(){return "sms:"+encode(address)+":"+encode(label);}

    String typeLabel(){return "短信";}

    int iconResource(){return android.R.drawable.sym_action_chat;}

    Intent compose(){
        return new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",address,null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    static Intent share(Context context,String number,SharePayload payload) {
        if(number==null || !number.matches("\\+?[0-9]{1,32}"))throw new IllegalArgumentException("Invalid recipient");
        if(payload.uris.isEmpty())return new ContactAddress(number,number).compose().putExtra("sms_body",payload.text);
        if(payload.uris.size()!=1 || !payload.mime.startsWith("image/"))throw new IllegalArgumentException("Unsupported SMS content");
        String app=android.provider.Telephony.Sms.getDefaultSmsPackage(context);
        if(app==null)throw new android.content.ActivityNotFoundException();
        return new Intent(Intent.ACTION_SEND).setPackage(app).setType(payload.mime)
                .putExtra("address",number).putExtra(Intent.EXTRA_STREAM,payload.uris.get(0))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }

    private static String encode(String value){
        return Base64.encodeToString(value.getBytes(StandardCharsets.UTF_8),Base64.NO_WRAP|Base64.URL_SAFE);
    }

    private static String decode(String value){
        return new String(Base64.decode(value,Base64.URL_SAFE),StandardCharsets.UTF_8);
    }
}
