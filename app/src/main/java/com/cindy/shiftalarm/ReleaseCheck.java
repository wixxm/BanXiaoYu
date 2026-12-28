package com.cindy.shiftalarm;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Read only the public latest-release redirect. No credentials, device IDs or user data. */
final class ReleaseCheck {
    static final String PROJECT="https://github.com/wixxm/ShiftAlarm";
    static final String LATEST=PROJECT+"/releases/latest";
    private static final String TAG=PROJECT+"/releases/tag/";
    private static final Pattern VERSION=Pattern.compile("v?([0-9]{1,9})[.]([0-9]{1,9})[.]([0-9]{1,9})(?:-([a-zA-Z0-9.-]+))?");
    private ReleaseCheck(){}
    static int compare(String tag,String local){
        Matcher remote=VERSION.matcher(tag), current=VERSION.matcher(local);
        if(!remote.matches() || remote.group(4)!=null || !current.matches())throw new IllegalArgumentException("Invalid version");
        for(int i=1;i<=3;i++){
            int order=Integer.compare(Integer.parseInt(remote.group(i)),Integer.parseInt(current.group(i)));
            if(order!=0)return order;
        }
        return current.group(4)==null?0:1;
    }
    static String parse(String location){
        if(location==null || !location.startsWith(TAG))throw new IllegalArgumentException("Unexpected release URL");
        String tag=location.substring(TAG.length());compare(tag,"0.0.0");return tag;
    }
    static String page(String tag){compare(tag,"0.0.0");return TAG+tag;}
    static String apk(String tag){compare(tag,"0.0.0");return PROJECT+"/releases/download/"+tag+"/BanXiaoYu.apk";}
    static String latest() throws IOException {
        HttpURLConnection connection=(HttpURLConnection)new URL(LATEST).openConnection();
        try{
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("HEAD");
            connection.setUseCaches(false);
            connection.setConnectTimeout(7500);connection.setReadTimeout(9000);
            connection.setRequestProperty("User-Agent","BanXiaoYu-Android");
            connection.setRequestProperty("Cache-Control","no-cache");
            int code=connection.getResponseCode();
            if(code!=302 && code!=301 && code!=303 && code!=307 && code!=308)throw new IOException("GitHub response "+code);
            return parse(connection.getHeaderField("Location"));
        }finally{connection.disconnect();}
    }
}
