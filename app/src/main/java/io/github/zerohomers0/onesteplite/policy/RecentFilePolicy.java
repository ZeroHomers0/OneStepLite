package io.github.zerohomers0.onesteplite;

import java.util.Locale;

/** Filtering and display metadata for recent files. */
final class RecentFilePolicy {
    static final int LIMIT=60;
    private RecentFilePolicy(){}
    static String size(long bytes) {
        if(bytes<0)return "大小未知";
        if(bytes<1024)return bytes+" B";
        if(bytes<1024L*1024)return String.format(Locale.ROOT,"%.1f KB",bytes/1024d);
        if(bytes<1024L*1024*1024)return String.format(Locale.ROOT,"%.1f MB",bytes/(1024d*1024));
        return String.format(Locale.ROOT,"%.1f GB",bytes/(1024d*1024*1024));
    }
    static String type(String name,String mime) {
        int dot=name==null?-1:name.lastIndexOf('.');
        if(dot>=0 && dot<name.length()-1) {
            String suffix=name.substring(dot+1);
            if(suffix.length()<=8 && suffix.matches("[a-zA-Z0-9]+"))return suffix.toUpperCase(Locale.ROOT);
        }
        if(mime!=null && mime.startsWith("text/"))return "文本";
        if(mime!=null && mime.startsWith("audio/"))return "音频";
        if(mime!=null && mime.startsWith("video/"))return "视频";
        return "文件";
    }
    static boolean visible(String name,String mime,long added) {
        return name!=null && !name.isBlank() && !name.startsWith(".") && added>0
                && !image(name,mime) && commonFormat(name,mime);
    }
    private static boolean commonFormat(String name,String mime) {
        if(name.indexOf('.')>=0) {
            return switch(type(name,mime)){
                case "PDF","DOC","DOCX","XLS","XLSX","PPT","PPTX","WPS","ET","DPS",
                        "ODT","ODS","ODP","RTF","TXT","MD","CSV","TSV","EPUB",
                        "ZIP","RAR","7Z","TAR","GZ","APK",
                        "MP3","M4A","AAC","WAV","FLAC","OGG","OPUS","AMR",
                        "MP4","MOV","MKV","AVI","WEBM","M4V","3GP","WMV"->true;
                default->false;
            };
        }
        if(mime==null)return false;
        return switch(mime.toLowerCase(Locale.ROOT)){
            case "application/pdf","application/msword","application/rtf","application/epub+zip",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    "application/vnd.ms-excel","application/vnd.ms-powerpoint",
                    "application/zip","application/vnd.rar","application/x-7z-compressed",
                    "application/vnd.android.package-archive","text/plain","text/markdown","text/csv",
                    "audio/mpeg","audio/mp4","audio/aac","audio/wav","audio/flac","audio/ogg",
                    "video/mp4","video/quicktime","video/webm","video/x-matroska"->true;
            default->false;
        };
    }
    static boolean image(String name,String mime) {
        if(mime!=null && mime.toLowerCase(Locale.ROOT).startsWith("image/"))return true;
        return switch(type(name,mime)){
            case "JPG","JPEG","PNG","WEBP","GIF","HEIC","HEIF","AVIF","BMP","DNG","TIF","TIFF","SVG","ICO"->true;
            default->false;
        };
    }
    static String age(long added,long now) {
        if(added<=0)return "时间未知";
        long minutes=Math.max(0,now-added)/60_000;
        if(minutes<1)return "刚刚";
        if(minutes<60)return minutes+"分钟前";
        if(minutes<1440)return minutes/60+"小时前";
        if(minutes<10080)return minutes/1440+"天前";
        return new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.CHINA).format(new java.util.Date(added));
    }
}
