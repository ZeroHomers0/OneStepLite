package io.github.zerohomers0.onesteplite;

import android.content.ClipDescription;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Enumerates both share actions, preserving unavailable pins without moving drop targets. */
final class ShareTargetCatalog {
    private ShareTargetCatalog() {}

    static List<ShareTarget> load(Context context,ClipDescription content,int count,boolean editing) {
        return loadConfigured(context,content,count,editing,null);
    }

    static List<ShareTarget> loadForDrag(Context context,ClipDescription content,int count,Matches matches) {
        return loadConfigured(context,content,count,false,matches);
    }

    private static List<ShareTarget> loadConfigured(Context context,ClipDescription content,int count,boolean editing,Matches matches) {
        String saved=ContentAccessCompat.pins(context);
        var order=configuration(saved);
        if(editing)return loadEditor(context,content,order);
        boolean manual=order.mode()==QuickAppOrder.Mode.MANUAL;
        List<ShareTarget> targets=manual && order.manual().isEmpty()?new ArrayList<>()
                :load(context,content,count,false,manual?order.manual():List.of(),matches);
        targets.removeIf(target->!target.enabled);
        var contacts=new ArrayList<>(ContactShareTargets.load(context,
                new ClipDescription("内容",new String[]{contentMime(content)}),count));
        if(content.getMimeTypeCount()>0 && "text/plain".equals(content.getMimeType(0))
                && (!manual || order.manual().stream().anyMatch(ShareTarget::isWechatTextKey))) {
            for(ShareTarget contact:ContactShareTargets.wechatText(context,contacts))
                if(!manual || order.manual().contains(contact.key()))contacts.add(contact);
        }
        if(!contacts.isEmpty()){
            Set<String> keys=new LinkedHashSet<>();
            for(ShareTarget contact:contacts)keys.add(contact.key());
            targets.removeIf(target->keys.contains(target.key()));
            targets.addAll(0,contacts);
        }
        if(!manual){
            rank(context,targets);
            List<String> pinned=order.mode()==QuickAppOrder.Mode.PINNED?order.pinned():List.of();
            return QuickAppOrder.visibleLimit(QuickAppOrder.arrange(targets,
                    java.util.stream.Stream.concat(pinned.stream(),contacts.stream().map(ShareTarget::key))
                            .toList(),ShareTarget::key));
        }
        return QuickAppOrder.visibleLimit(QuickAppOrder.arrange(targets,order.manual(),ShareTarget::key));
    }

    static QuickAppOrder.Configuration configuration(String saved) {
        var order=QuickAppOrder.Configuration.read(saved,null,false);
        if(order.mode()!=QuickAppOrder.Mode.MANUAL || QuickAppOrder.Configuration.isEncoded(saved))return order;
        List<String> legacy=new ArrayList<>(order.manual());
        String recognition=ShareActions.IMAGE_TEXT.flattenToString();
        if(!legacy.contains(recognition))legacy.add(0,recognition);
        return new QuickAppOrder.Configuration(order.mode(),legacy,order.pinned());
    }

    static List<ShareTarget> loadEditor(Context context,ClipDescription content,QuickAppOrder.Configuration order) {
        List<ShareTarget> targets=load(context,content,0,true,List.of(),null);
        var contacts=new LinkedHashMap<String,ShareTarget>();
        for(String mime:List.of("text/plain","image/jpeg"))
            for(ShareTarget contact:ContactShareTargets.load(context,new ClipDescription("内容",new String[]{mime}),1))
                contacts.putIfAbsent(contact.key(),contact);
        targets.removeIf(target->contacts.containsKey(target.key()));
        targets.addAll(contacts.values());
        targets.addAll(ContactShareTargets.wechatText(context,contacts.values()));
        rank(context,targets);
        LinkedHashSet<String> configured=new LinkedHashSet<>(order.manual());
        configured.addAll(order.pinned());
        for(ShareTarget target:targets)configured.remove(target.key());
        for(String key:configured) {
            ComponentName component=ComponentName.unflattenFromString(key);
            if(component!=null && !ShareActions.retired(key))targets.add(new ShareTarget(component,
                    component.getPackageName()+"（入口已失效）",context.getDrawable(android.R.drawable.ic_menu_share),
                    false,"应用未安装或入口已失效"));
        }
        return targets;
    }

    private static void rank(Context context,List<ShareTarget> targets) {
        targets.sort(java.util.Comparator.comparing((ShareTarget target)->target.label,String.CASE_INSENSITIVE_ORDER)
                .thenComparing(ShareTarget::key));
        List<String> ranked=QuickAppOrder.decode(ShortcutSettingsClient.shareUsage(context));
        if(ranked.isEmpty())return;
        List<ShareTarget> ordered=QuickAppOrder.arrange(targets,ranked,ShareTarget::key);
        targets.clear();
        targets.addAll(ordered);
    }

    static List<ShareTarget> load(Context context,ClipDescription content,int count,boolean editing,List<String> pins) {
        return load(context,content,count,editing,pins,null);
    }

    private static List<ShareTarget> load(Context context,ClipDescription content,int count,boolean editing,List<String> pins,Matches matches) {
        String mime=contentMime(content);
        ClipDescription effective=editing?content:new ClipDescription("内容",new String[]{mime});
        LinkedHashMap<String,ResolveInfo> all=new LinkedHashMap<>();
        Set<String> matching=Set.of();
        if(!editing && matches==null)matches=queryMatches(context,content,count);
        collect(context,new Intent(Intent.ACTION_SEND).setType("*/*"),all);
        if(matches!=null)all.putAll(matches.single());
        collect(context,new Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*"),all);
        if(matches!=null){
            all.putAll(matches.multiple());
            matching=new LinkedHashSet<>(matches.single().keySet());
            matching.addAll(matches.multiple().keySet());
        }
        List<String> keys=pins.isEmpty()?new ArrayList<>(all.keySet()):new ArrayList<>(pins);
        java.util.Map<String,ShareTarget> extra=new LinkedHashMap<>();
        for(ShareTarget action:ShareActions.load(context,effective,count,editing))extra.put(action.key(),action);
        for(ShareTarget action:ConversationShareCompat.load(context,effective,count,editing))extra.put(action.key(),action);
        if(editing || mime.startsWith("image/") && count<=1) {
            ComponentName recognize=ShareActions.IMAGE_TEXT;
            extra.put(recognize.flattenToString(),new ShareTarget(recognize,"识别文字",new ShareActionIcon("recognize"),true));
        }
        if(editing || pins.isEmpty())for(String key:extra.keySet())if(!keys.contains(key))keys.add(key);
        if(editing)for(String key:all.keySet())if(!keys.contains(key))keys.add(key);
        List<ShareTarget> result=new ArrayList<>();
        for(String key:keys) {
            if(ShareActions.retired(key))continue;
            if(extra.containsKey(key)){result.add(extra.get(key));continue;}
            ComponentName component=ComponentName.unflattenFromString(key);if(component==null)continue;
            if(!editing && (!ShareActions.operation(component).isEmpty() || !ShareRoutes.activity(component).equals(component)))continue;
            ResolveInfo info=all.get(key);
            if(info==null && !editing)continue;
            String label=info==null?component.getPackageName()+"（入口已失效）":info.loadLabel(context.getPackageManager()).toString();
            android.graphics.drawable.Drawable icon=info==null?context.getDrawable(android.R.drawable.ic_menu_share)
                    :info.loadIcon(context.getPackageManager());
            result.add(new ShareTarget(component,label,icon,info!=null && (editing || matching.contains(key)),info==null?"应用未安装或入口已失效":""));
        }
        if(pins.isEmpty())result.sort((a,b)->{
            int label=a.label.compareToIgnoreCase(b.label);return label!=0?label:a.key().compareTo(b.key());
        });
        return result;
    }

    record Matches(Set<String> packages,
            LinkedHashMap<String,ResolveInfo> single, LinkedHashMap<String,ResolveInfo> multiple) {}

    static Matches queryMatches(Context context,ClipDescription content,int count) {
        String mime=contentMime(content);
        Set<String> packages=new LinkedHashSet<>();
        LinkedHashMap<String,ResolveInfo> single=new LinkedHashMap<>(),multiple=new LinkedHashMap<>();
        for(String action:new String[]{Intent.ACTION_SEND,Intent.ACTION_SEND_MULTIPLE}) {
            if(count!=0 && !action.equals(count>1 && !mime.startsWith("text/")
                    ?Intent.ACTION_SEND_MULTIPLE:Intent.ACTION_SEND))continue;
            for(ResolveInfo info:context.getPackageManager().queryIntentActivities(new Intent(action).setType(mime),0)) {
                if(info.activityInfo==null || !info.activityInfo.exported)continue;
                packages.add(info.activityInfo.packageName);
                if(ContentInboxProvider.MODULE.equals(info.activityInfo.packageName))continue;
                String key=new ComponentName(info.activityInfo.packageName,info.activityInfo.name).flattenToString();
                (Intent.ACTION_SEND.equals(action)?single:multiple).put(key,info);
            }
        }
        return new Matches(packages,single,multiple);
    }

    static String contentMime(ClipDescription description) {
        String result=null;
        for(int i=0;i<description.getMimeTypeCount();i++){
            String type=description.getMimeType(i);
            if(type.equals("text/plain") || type.equals("text/uri-list"))continue;
            result=ContentSharePolicy.commonMime(result,type);
        }
        return result!=null?(result.startsWith("text/")?"text/plain":result):description.hasMimeType("text/plain")?"text/plain":"application/octet-stream";
    }

    private static void collect(Context context,Intent intent,LinkedHashMap<String,ResolveInfo> all) {
        for(ResolveInfo info:context.getPackageManager().queryIntentActivities(intent,0)) {
            if(info.activityInfo==null || !info.activityInfo.exported)continue;
            if(ContentInboxProvider.MODULE.equals(info.activityInfo.packageName))continue;
            String key=new ComponentName(info.activityInfo.packageName,info.activityInfo.name).flattenToString();
            all.put(key,info);
        }
    }
}
