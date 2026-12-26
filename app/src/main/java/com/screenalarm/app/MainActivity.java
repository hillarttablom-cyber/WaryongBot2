package com.screenalarm.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.graphics.Color;
import android.widget.*;

public final class MainActivity extends Activity {
    private static final int CAPTURE=401;
    private SharedPreferences prefs;
    private CheckBox tradeOn, pmOn, soundOn;
    private EditText tradeSensitivity, pmSensitivity;
    private TextView status;
    private final Handler h=new Handler(Looper.getMainLooper());
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("alerts",MODE_PRIVATE);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setPadding(dp(24),dp(24),dp(24),dp(24));
        root.setBackgroundColor(Color.rgb(248,249,251));
        TextView title=new TextView(this); title.setText("Ekran Alarmı"); title.setTextSize(28);
        title.setTextColor(Color.rgb(20,30,46)); root.addView(title);
        info(root,"Yalnızca sesli ve görsel uyarı. Oyun ekranına dokunmaz; mevcut uygulamanızı değiştirmez.");
        tradeOn=check(root,"Ticaret uyarısı","tradeEnabled",true);
        pmOn=check(root,"PM uyarısı","pmEnabled",true);
        soundOn=check(root,"Alarm sesi","soundEnabled",true);
        tradeSensitivity=number(root,"Ticaret toleransı (10–45)","tradeThreshold",20);
        pmSensitivity=number(root,"PM toleransı (10–45)","pmThreshold",18);
        button(root,"AYARLARI KAYDET",()->{save(); Toast.makeText(this,"Kaydedildi",Toast.LENGTH_SHORT).show();});
        button(root,"1. EKRAN ÜSTÜ İZİN",()->startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))));
        button(root,"2. EKRAN ALARMINI BAŞLAT",()->{
            save();
            if(!Settings.canDrawOverlays(this)){ Toast.makeText(this,"Önce ekran üstü izni verin.",Toast.LENGTH_LONG).show(); return; }
            if(AlertService.running){ Toast.makeText(this,"Alarm zaten açık.",Toast.LENGTH_SHORT).show(); return; }
            MediaProjectionManager m=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
            startActivityForResult(m.createScreenCaptureIntent(),CAPTURE);
        });
        button(root,"DURDUR",()->stopService(new Intent(this,AlertService.class)));
        button(root,"Ticaret sesini dene",()->preview(true));
        button(root,"PM sesini dene",()->preview(false));
        button(root,"Görsel kayıtlarını sil",()->{
            prefs.edit().remove("tradePattern").remove("pmPattern").apply();
            if(AlertService.running) stopService(new Intent(this,AlertService.class));
            updateStatus(); Toast.makeText(this,"Kayıtlar silindi.",Toast.LENGTH_SHORT).show();
        });
        status=new TextView(this); status.setTextSize(15); root.addView(status);
        info(root,"Başlattıktan sonra izlemek istediğiniz ekrana geçin. Küçük panelde önce ticaret penceresi açılmışken Ticaret Seç'e; PM simgesi görünürken PM Seç'e basın. Dondurulan görüntüde sabit bölgeyi kutu çizerek seçin.");
        info(root,"Uyarı görünür bir kalıp algılandığında bir kez çalar. Ekran çözünürlüğü veya arayüz ölçeği değişirse yeniden seçmek gerekir.");
        ScrollView scroll=new ScrollView(this); scroll.addView(root); setContentView(scroll);
        updateStatus();
    }
    @Override protected void onResume(){ super.onResume(); if(status!=null) updateStatus(); }
    private void updateStatus(){
        status.setText("Ticaret kaydı: "+(prefs.contains("tradePattern")?"var":"yok")+"\nPM kaydı: "+(prefs.contains("pmPattern")?"var":"yok"));
    }
    private CheckBox check(LinearLayout r,String title,String key,boolean d){
        CheckBox b=new CheckBox(this); b.setText(title); b.setChecked(prefs.getBoolean(key,d)); r.addView(b); return b;
    }
    private EditText number(LinearLayout r,String label,String key,int d){
        TextView t=new TextView(this); t.setText(label); r.addView(t);
        EditText e=new EditText(this); e.setSingleLine(true); e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        e.setText(String.valueOf(prefs.getInt(key,d))); r.addView(e); return e;
    }
    private int parse(EditText e,int d){try{return Math.max(10,Math.min(45,Integer.parseInt(e.getText().toString())));}catch(Exception x){return d;}}
    private void save(){prefs.edit().putBoolean("tradeEnabled",tradeOn.isChecked()).putBoolean("pmEnabled",pmOn.isChecked())
        .putBoolean("soundEnabled",soundOn.isChecked()).putInt("tradeThreshold",parse(tradeSensitivity,20))
        .putInt("pmThreshold",parse(pmSensitivity,18)).apply();}
    private void info(LinearLayout r,String s){TextView t=new TextView(this);t.setText(s);t.setTextSize(15);t.setPadding(0,dp(8),0,dp(8));r.addView(t);}
    private void button(LinearLayout r,String s,Runnable action){Button b=new Button(this);b.setText(s);b.setOnClickListener(v->action.run());r.addView(b);}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private void preview(boolean trade){
        try{
            ToneGenerator t=new ToneGenerator(AudioManager.STREAM_MUSIC,95);
            t.startTone(trade?ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD:ToneGenerator.TONE_PROP_ACK,trade?1000:400);
            h.postDelayed(t::release,1400);
        }catch(Exception ignored){}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=CAPTURE || result!=RESULT_OK || data==null)return;
        startForegroundService(new Intent(this,AlertService.class).putExtra("code",result).putExtra("data",data));
        moveTaskToBack(true);
    }
}
