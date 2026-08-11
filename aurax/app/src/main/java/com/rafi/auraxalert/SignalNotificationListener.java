package com.rafi.auraxalert;

import android.app.Notification;
import android.app.Person;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

public class SignalNotificationListener extends NotificationListenerService {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    @Override public void onListenerConnected(){super.onListenerConnected();AppPrefs.connected(getApplicationContext(),true);sendBroadcast(new android.content.Intent("com.rafi.auraxalert.STATUS_UPDATED").setPackage(getPackageName()));}
    @Override public void onListenerDisconnected(){AppPrefs.connected(getApplicationContext(),false);super.onListenerDisconnected();}
    @Override public void onNotificationPosted(StatusBarNotification sbn){
        if(sbn==null||sbn.getNotification()==null)return;String pkg=sbn.getPackageName();if(!"com.whatsapp".equals(pkg)&&!"com.whatsapp.w4b".equals(pkg))return;
        Bundle e=sbn.getNotification().extras;if(e==null)return;Extracted x=extract(e);String channel=ChannelMatcher.match(x.meta+" | "+x.text);if(channel==null)return;SignalParser.Info info=SignalParser.parse(x.text);if(info==null)return;
        String message=x.text.trim(),summary=info.summary(),fingerprint=sha(sbn.getKey()+"|"+message);long time=sbn.getPostTime()>0?sbn.getPostTime():System.currentTimeMillis();
        worker.execute(()->{SignalLogDb db=new SignalLogDb(getApplicationContext());boolean inserted=db.insert(channel,summary,message,time,fingerprint);db.close();if(inserted){AlarmController.alert(getApplicationContext(),channel,summary,message);sendBroadcast(new android.content.Intent("com.rafi.auraxalert.LOG_UPDATED").setPackage(getPackageName()));}});
    }
    @Override public void onDestroy(){worker.shutdownNow();super.onDestroy();}
    private static Extracted extract(Bundle e){LinkedHashSet<String> meta=new LinkedHashSet<>(),text=new LinkedHashSet<>();add(meta,e.getCharSequence(Notification.EXTRA_TITLE));add(meta,e.getCharSequence(Notification.EXTRA_TITLE_BIG));add(meta,e.getCharSequence(Notification.EXTRA_SUB_TEXT));add(meta,e.getCharSequence(Notification.EXTRA_SUMMARY_TEXT));add(meta,e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));add(text,e.getCharSequence(Notification.EXTRA_BIG_TEXT));add(text,e.getCharSequence(Notification.EXTRA_TEXT));CharSequence[] lines=e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);if(lines!=null)for(CharSequence s:lines)add(text,s);Parcelable[] msgs=e.getParcelableArray(Notification.EXTRA_MESSAGES);if(msgs!=null)for(Parcelable p:msgs){if(!(p instanceof Bundle))continue;Bundle b=(Bundle)p;add(text,b.getCharSequence("text"));add(meta,b.getCharSequence("sender"));Parcelable sp=b.getParcelable("sender_person");if(sp instanceof Person)add(meta,((Person)sp).getName());}return new Extracted(String.join(" | ",meta),String.join("\n",text));}
    private static void add(Set<String>s,CharSequence v){if(v!=null&&!v.toString().trim().isEmpty())s.add(v.toString().trim());}
    private static String sha(String s){try{byte[] b=MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));StringBuilder x=new StringBuilder();for(byte q:b)x.append(String.format("%02x",q));return x.toString();}catch(Exception e){return Integer.toHexString(s.hashCode());}}
    private static final class Extracted{final String meta,text;Extracted(String m,String t){meta=m;text=t;}}
}
