package com.rafi.auraxalert;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.text.TextUtils;
import android.view.View;
import android.widget.*;
import java.text.DateFormat;
import java.util.*;

public class MainActivity extends Activity {
    private static final int REQ_RING=2001;
    private static final String GOLD_URL="https://whatsapp.com/channel/0029VbCCahRBlHpYRWPlx81l", BLUE_URL="https://whatsapp.com/channel/0029VbBfdsq2phHE56Hn7Z1M";
    private TextView status,ringtone,trouble; private LinearLayout logs,dash,signals,alarm,settings,troubleshoot; private Spinner duration; private BroadcastReceiver receiver;

    @Override protected void onCreate(Bundle b){super.onCreate(b);setContentView(R.layout.activity_main);bind();tabs();actions();duration();new SignalLogDb(this).close();receiver=new BroadcastReceiver(){@Override public void onReceive(Context c,Intent i){refresh();}};show(dash);requestOwnNotifications();}
    private void bind(){status=findViewById(R.id.statusText);ringtone=findViewById(R.id.ringtoneText);trouble=findViewById(R.id.troubleshootText);logs=findViewById(R.id.logContainer);duration=findViewById(R.id.durationSpinner);dash=findViewById(R.id.dashboardSection);signals=findViewById(R.id.signalsSection);alarm=findViewById(R.id.alarmSection);settings=findViewById(R.id.settingsSection);troubleshoot=findViewById(R.id.troubleshootSection);}
    private void tabs(){findViewById(R.id.tabDashboard).setOnClickListener(v->show(dash));findViewById(R.id.tabSignals).setOnClickListener(v->show(signals));findViewById(R.id.tabAlarm).setOnClickListener(v->show(alarm));findViewById(R.id.tabSettings).setOnClickListener(v->show(settings));findViewById(R.id.tabTroubleshoot).setOnClickListener(v->show(troubleshoot));}
    private void show(View w){for(View v:new View[]{dash,signals,alarm,settings,troubleshoot})v.setVisibility(v==w?View.VISIBLE:View.GONE);}
    private void actions(){
        findViewById(R.id.accessButton).setOnClickListener(v->openListenerSettings());
        findViewById(R.id.whatsappNotifyButton).setOnClickListener(v->openWhatsAppNotifications());
        findViewById(R.id.refreshButton).setOnClickListener(v->refreshListener());
        findViewById(R.id.testButton).setOnClickListener(v->AlarmController.alert(this,ChannelMatcher.GOLD,"SELL 4413-4416","GOLD SELL 4413-4416\nTP 4405\nTP 4390\nTP 4350\nSL 4425"));
        findViewById(R.id.stopButton).setOnClickListener(v->AlarmController.stop(this));
        findViewById(R.id.ringtoneButton).setOnClickListener(v->pickRingtone());
        findViewById(R.id.permissionButton).setOnClickListener(v->requestOwnNotifications());
        findViewById(R.id.batteryButton).setOnClickListener(v->startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))));
        findViewById(R.id.openGoldButton).setOnClickListener(v->openUrl(GOLD_URL));findViewById(R.id.openBlueButton).setOnClickListener(v->openUrl(BLUE_URL));
        findViewById(R.id.clearButton).setOnClickListener(v->{SignalLogDb db=new SignalLogDb(this);db.clearAll();db.close();refreshLogs();});
    }
    private void duration(){String[] labels={"30 seconds","50 seconds","60 seconds (recommended)","90 seconds","2 minutes"};long[] vals={30000,50000,60000,90000,120000};ArrayAdapter<String>a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels);duration.setAdapter(a);long cur=AppPrefs.duration(this);int pos=2;for(int i=0;i<vals.length;i++)if(vals[i]==cur)pos=i;duration.setSelection(pos);duration.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?>p,View v,int i,long id){AppPrefs.duration(MainActivity.this,vals[i]);}public void onNothingSelected(AdapterView<?>p){}});}
    private void pickRingtone(){Intent i=new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);i.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,RingtoneManager.TYPE_ALARM|RingtoneManager.TYPE_RINGTONE|RingtoneManager.TYPE_NOTIFICATION);i.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT,false);String s=AppPrefs.ringtone(this);if(!s.isEmpty())i.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,Uri.parse(s));startActivityForResult(i,REQ_RING);}
    @Override protected void onActivityResult(int r,int result,Intent data){super.onActivityResult(r,result,data);if(r==REQ_RING&&result==RESULT_OK&&data!=null){Uri u=data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);if(u!=null)AppPrefs.ringtone(this,u.toString());updateRingtone();}}
    private void refreshListener(){if(Build.VERSION.SDK_INT>=24)try{NotificationListenerService.requestRebind(new ComponentName(this,SignalNotificationListener.class));}catch(Exception ignored){}refresh();Toast.makeText(this,"Listener refresh requested",Toast.LENGTH_SHORT).show();}
    private void openWhatsAppNotifications(){Intent i=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,"com.whatsapp");try{startActivity(i);}catch(Exception e){try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:com.whatsapp")));}catch(Exception ignored){}}}
    private void openListenerSettings(){try{startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}catch(Exception e){startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));}}
    @Override protected void onResume(){super.onResume();refresh();IntentFilter f=new IntentFilter();f.addAction("com.rafi.auraxalert.LOG_UPDATED");f.addAction("com.rafi.auraxalert.STATUS_UPDATED");try{if(Build.VERSION.SDK_INT>=33)registerReceiver(receiver,f,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(receiver,f);}catch(Exception ignored){}}
    @Override protected void onPause(){try{unregisterReceiver(receiver);}catch(Exception ignored){}super.onPause();}
    private void refresh(){updateStatus();updateRingtone();refreshLogs();updateTrouble();}
    private void updateStatus(){boolean l=listenerAccess(),own=Build.VERSION.SDK_INT<33||checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;status.setText((l?"● READY — Notification access ON":"● ACTION NEEDED — Notification access OFF")+"\n"+(own?"✓ AuRa notifications allowed":"✗ AuRa notification permission needed")+"\n"+(AppPrefs.connected(this)?"✓ Listener service connected":"• Listener service waiting/refreshing")+"\n\nWatching: GOLD SCALPER + BLUE CANDLE FX");status.setTextColor(getColor(l&&own?R.color.accent:R.color.danger));}
    private void updateRingtone(){String s=AppPrefs.ringtone(this),name="Phone default alarm";if(!s.isEmpty())try{android.media.Ringtone r=RingtoneManager.getRingtone(this,Uri.parse(s));if(r!=null)name=r.getTitle(this);}catch(Exception ignored){}ringtone.setText("Selected sound: "+name);}
    private void updateTrouble(){trouble.setText((listenerAccess()?"✓ Notification access is enabled.\n":"✗ Enable Notification Access first.\n")+"• Keep notifications ON for GOLD SCALPER and BLUE CANDLE FX inside WhatsApp.\n• Do not Force Stop WhatsApp.\n• Set WhatsApp and AuRa x alert battery use to Unrestricted/Don't optimize when available.\n• If alerts stop, press Refresh Listener, then Test Alarm.\n• Android does not allow AuRa to silently force a specific WhatsApp channel notification toggle ON. This app can open the WhatsApp notification settings for you.");}
    private boolean listenerAccess(){ComponentName c=new ComponentName(this,SignalNotificationListener.class);if(Build.VERSION.SDK_INT>=27){NotificationManager nm=(NotificationManager)getSystemService(Context.NOTIFICATION_SERVICE);return nm!=null&&nm.isNotificationListenerAccessGranted(c);}String e=Settings.Secure.getString(getContentResolver(),"enabled_notification_listeners");return !TextUtils.isEmpty(e)&&e.contains(c.flattenToString());}
    private void requestOwnNotifications(){if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},1001);}
    private void refreshLogs(){SignalLogDb db=new SignalLogDb(this);List<SignalLogDb.Row>rows=db.latest(100);db.close();logs.removeAllViews();if(rows.isEmpty()){TextView e=text("No GOLD signals logged in the last 48 hours.",14,false);e.setTextColor(getColor(R.color.text_secondary));e.setPadding(10,18,10,18);logs.addView(e);return;}DateFormat df=DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.MEDIUM);for(SignalLogDb.Row r:rows){LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(14),dp(12),dp(14),dp(12));card.setBackgroundColor(getColor(R.color.card));TextView h=text(r.channel+" • GOLD "+r.summary,15,true);h.setTextColor(getColor(R.color.accent));card.addView(h);TextView t=text(df.format(new Date(r.received)),12,false);t.setTextColor(getColor(R.color.text_secondary));card.addView(t);TextView body=text(r.message,14,false);body.setTextColor(getColor(R.color.text_primary));body.setPadding(0,dp(7),0,0);card.addView(body);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);logs.addView(card,lp);}}
    private TextView text(String s,int sp,boolean bold){TextView v=new TextView(this);v.setText(s);v.setTextSize(sp);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}private void openUrl(String u){try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(u)));}catch(Exception ignored){}}
}
