package com.rafi.auraxalert;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

public class StopAlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) { AlarmController.stop(context); }
}

final class AppPrefs {
    private static final String P="aurax_settings", D="duration", R="ringtone", C="connected";
    private static android.content.SharedPreferences p(Context c){return c.getSharedPreferences(P,Context.MODE_PRIVATE);}
    static long duration(Context c){return p(c).getLong(D,60000L);} static void duration(Context c,long v){p(c).edit().putLong(D,v).apply();}
    static String ringtone(Context c){return p(c).getString(R,"");} static void ringtone(Context c,String v){p(c).edit().putString(R,v==null?"":v).apply();}
    static boolean connected(Context c){return p(c).getBoolean(C,false);} static void connected(Context c,boolean v){p(c).edit().putBoolean(C,v).apply();}
}

final class AlarmController {
    private static final String CH="aurax_signal_alerts_v3"; private static final int ID=44013;
    private static Ringtone ring; private static Vibrator vib; private static PowerManager.WakeLock lock;
    private static final Handler h=new Handler(Looper.getMainLooper()); private static final Runnable stopper=AlarmController::stopInternal;
    static synchronized void alert(Context raw,String channel,String summary,String message){
        Context c=raw.getApplicationContext(); stopInternal(); ensure(c); long dur=Math.max(10000L,Math.min(AppPrefs.duration(c),120000L));
        PowerManager pm=(PowerManager)c.getSystemService(Context.POWER_SERVICE); if(pm!=null){lock=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"AuRaX:alarm");lock.acquire(dur+5000L);}
        Uri u=null; try{String s=AppPrefs.ringtone(c);if(!s.isEmpty())u=Uri.parse(s);}catch(Exception ignored){}
        if(u==null)u=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM); if(u==null)u=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE); if(u==null)u=RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        ring=RingtoneManager.getRingtone(c,u); if(ring!=null){if(Build.VERSION.SDK_INT>=28)ring.setLooping(true);ring.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());ring.play();}
        vib=(Vibrator)c.getSystemService(Context.VIBRATOR_SERVICE); if(vib!=null&&vib.hasVibrator())vib.vibrate(VibrationEffect.createWaveform(new long[]{0,600,250,600,250,1000},0));
        PendingIntent open=PendingIntent.getActivity(c,1,new Intent(c,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getBroadcast(c,2,new Intent(c,StopAlarmReceiver.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(c,CH).setSmallIcon(com.rafi.auraxalert.R.drawable.ic_stat_alert).setContentTitle("GOLD "+summary+" • "+channel).setContentText(one(message)).setStyle(new Notification.BigTextStyle().bigText(message)).setPriority(Notification.PRIORITY_MAX).setCategory(Notification.CATEGORY_ALARM).setContentIntent(open).setAutoCancel(true).addAction(new Notification.Action.Builder(null,"STOP ALARM",stop).build()).build();
        NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE); if(nm!=null)nm.notify(ID,n); h.removeCallbacks(stopper);h.postDelayed(stopper,dur);
    }
    static synchronized void stop(Context c){stopInternal();NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(nm!=null)nm.cancel(ID);}
    private static synchronized void stopInternal(){h.removeCallbacks(stopper);if(ring!=null){try{ring.stop();}catch(Exception ignored){}ring=null;}if(vib!=null){try{vib.cancel();}catch(Exception ignored){}vib=null;}if(lock!=null){try{if(lock.isHeld())lock.release();}catch(Exception ignored){}lock=null;}}
    private static void ensure(Context c){NotificationManager nm=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);if(nm==null)return;NotificationChannel ch=new NotificationChannel(CH,"AuRa GOLD signal alarms",NotificationManager.IMPORTANCE_HIGH);ch.setSound(null,null);ch.enableVibration(false);ch.setDescription("Visible notification for detected GOLD BUY/SELL signals");nm.createNotificationChannel(ch);}
    private static String one(String s){if(s==null)return"GOLD signal received";String x=s.replace('\n',' ').replaceAll("\\s+"," ").trim();return x.length()>120?x.substring(0,117)+"...":x;}
}

final class ChannelMatcher {
    static final String GOLD="GOLD SCALPER", BLUE="BLUE CANDLE FX";
    static String match(String raw){String n=norm(raw);if(n.contains("GOLD SCALPER"))return GOLD;if(n.contains("BLUE CANDLE FX"))return BLUE;return null;}
    private static String norm(String s){if(s==null)return"";String x=Normalizer.normalize(s,Normalizer.Form.NFKD).replaceAll("\\p{M}","");x=x.replaceAll("[^A-Za-z0-9]+"," ").trim().replaceAll("\\s+"," ").toUpperCase(Locale.ROOT);return x;}
}

final class SignalParser {
    private static final Pattern P=Pattern.compile("(?is)\\b(?:GOLD|XAU\\s*/?\\s*USD|XAUUSD)\\b.{0,35}?\\b(BUY|SELL)\\b.{0,25}?([0-9]{3,5}(?:\\.[0-9]+)?)(?:\\s*[-–—]\\s*([0-9]{3,5}(?:\\.[0-9]+)?))?");
    static Info parse(String s){if(s==null)return null;Matcher m=P.matcher(s.replace('*',' '));if(!m.find())return null;return new Info(m.group(1).toUpperCase(Locale.ROOT),m.group(2),m.group(3));}
    static final class Info{final String side,a,b;Info(String s,String x,String y){side=s;a=x;b=y;}String summary(){return side+" "+a+(b==null?"":"-"+b);}}
}

final class SignalLogDb extends SQLiteOpenHelper {
    private static final long KEEP=48L*60L*60L*1000L;
    SignalLogDb(Context c){super(c,"aurax_signals.db",null,1);}
    @Override public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE signals(id INTEGER PRIMARY KEY AUTOINCREMENT, channel TEXT, summary TEXT, message TEXT, received INTEGER, fingerprint TEXT UNIQUE)");}
    @Override public void onUpgrade(SQLiteDatabase db,int oldV,int newV){}
    boolean insert(String channel,String summary,String message,long time,String fp){purge();ContentValues v=new ContentValues();v.put("channel",channel);v.put("summary",summary);v.put("message",message);v.put("received",time);v.put("fingerprint",fp);return getWritableDatabase().insertWithOnConflict("signals",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1;}
    void purge(){getWritableDatabase().delete("signals","received < ?",new String[]{String.valueOf(System.currentTimeMillis()-KEEP)});}
    void clearAll(){getWritableDatabase().delete("signals",null,null);}
    List<Row> latest(int max){purge();ArrayList<Row> out=new ArrayList<>();Cursor c=getReadableDatabase().query("signals",new String[]{"channel","summary","message","received"},null,null,null,null,"received DESC",String.valueOf(max));try{while(c.moveToNext())out.add(new Row(c.getString(0),c.getString(1),c.getString(2),c.getLong(3)));}finally{c.close();}return out;}
    static final class Row{final String channel,summary,message;final long received;Row(String c,String s,String m,long r){channel=c;summary=s;message=m;received=r;}}
}
