package com.screenalarm.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.*;
import java.nio.ByteBuffer;

public final class AlertService extends Service {
    public static volatile boolean running=false;
    private final Handler main=new Handler(Looper.getMainLooper());
    private HandlerThread workerThread;
    private Handler worker;
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private WindowManager wm;
    private SharedPreferences prefs;
    private LinearLayout panel;
    private TextView banner;
    private View selector;
    private Bitmap selectionBitmap;
    private ToneGenerator tone;
    private volatile boolean closing=false, selecting=false;
    private volatile String captureSelection=null;
    private volatile VisualPattern trade,pm;
    private int frameW=0,frameH=0,density=0;
    private PresenceGate tradeGate=new PresenceGate(2,1500),pmGate=new PresenceGate(1,5000);
    private volatile boolean resetGates=false;
    private boolean warnedSize=false;
    private long lastError=0;
    private static final String CHANNEL="screen_alarm";
    private final MediaProjection.Callback projectionCallback=new MediaProjection.Callback(){
        @Override public void onStop(){main.post(()->stopSelf());}
    };
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int id){
        if(running)return START_NOT_STICKY;
        if(i==null || !Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY;}
        Intent data=i.getParcelableExtra("data");
        if(data==null){stopSelf();return START_NOT_STICKY;}
        prefs=getSharedPreferences("alerts",MODE_PRIVATE);
        wm=(WindowManager)getSystemService(WINDOW_SERVICE);
        trade=VisualPattern.decode(prefs.getString("tradePattern",null));
        pm=VisualPattern.decode(prefs.getString("pmPattern",null));
        NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Ekran Alarmı",NotificationManager.IMPORTANCE_LOW));
        PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        startForeground(401,new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Ekran Alarmı açık").setContentText("Sadece görsel bildirim izleniyor").setContentIntent(open).setOngoing(true).build());
        try{
            MediaProjectionManager manager=(MediaProjectionManager)getSystemService(MEDIA_PROJECTION_SERVICE);
            projection=manager.getMediaProjection(i.getIntExtra("code",Activity.RESULT_CANCELED),data);
            if(projection==null)throw new IllegalStateException("Ekran izni yok");
            projection.registerCallback(projectionCallback,main);
            workerThread=new HandlerThread("screen-alert"); workerThread.start();worker=new Handler(workerThread.getLooper());
            running=true; showPanel(); worker.post(loop);
        }catch(Exception e){toast("Ekran yakalama başlatılamadı: "+e.getMessage());stopSelf();}
        return START_NOT_STICKY;
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @SuppressWarnings("deprecation")
    private void ensureCapture(){
        DisplayMetrics m=new DisplayMetrics();wm.getDefaultDisplay().getRealMetrics(m);
        int w=m.widthPixels,h=m.heightPixels,d=m.densityDpi;
        if(w==frameW && h==frameH && d==density && reader!=null)return;
        ImageReader newReader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,3);
        try{
            if(display==null){
                display=projection.createVirtualDisplay("ScreenAlarm",w,h,d,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,newReader.getSurface(),null,worker);
            }else{
                display.setSurface(null);display.resize(w,h,d);display.setSurface(newReader.getSurface());
            }
            if(display==null)throw new IllegalStateException("Ekran oluşturulamadı");
            if(reader!=null)reader.close();
            reader=newReader;frameW=w;frameH=h;density=d;
            warnedSize=false;tradeGate.reset();pmGate.reset();
        }catch(RuntimeException e){newReader.close();throw e;}
    }
    private final Runnable loop=new Runnable(){@Override public void run(){
        if(closing)return;
        try{
            ensureCapture();
            try(Image image=reader.acquireLatestImage()){
                if(image!=null){
                    Frame f=new Frame(image);
                    String pick=captureSelection;
                    if(pick!=null){
                        captureSelection=null;
                        Bitmap snap=f.snapshot();
                        main.post(()->{if(closing){snap.recycle();return;}showSelector(snap,pick);});
                    }else if(!selecting){
                        if(resetGates){resetGates=false;tradeGate.reset();pmGate.reset();}
                        VisualPattern a=trade,b=pm;
                        boolean sizeMismatch=(a!=null&&!a.correctSize(f))||(b!=null&&!b.correctSize(f));
                        if(sizeMismatch&&!warnedSize){warnedSize=true;main.post(()->toast("Ekran boyutu değişti, görseli yeniden seçin."));}
                        long now=SystemClock.elapsedRealtime();
                        boolean tr=prefs.getBoolean("tradeEnabled",true)&&a!=null&&a.fixed(f,prefs.getInt("tradeThreshold",20));
                        boolean msg=prefs.getBoolean("pmEnabled",true)&&b!=null&&b.vertical(f,prefs.getInt("pmThreshold",18));
                        boolean ta=tradeGate.update(tr,now), pa=pmGate.update(msg,now);
                        if(ta||pa)main.post(()->alert(ta,pa));
                    }
                }
            }
        }catch(Exception e){
            long now=SystemClock.elapsedRealtime();
            if(now-lastError>5000){lastError=now;main.post(()->toast("Ekran okuma hatası; gerekirse yeniden başlatın."));}
        }
        if(!closing)worker.postDelayed(this,350);
    }};
    private static final class Frame implements VisualPattern.PixelSource{
        final int w,h,stride,pixel; final ByteBuffer bytes;
        Frame(Image i){
            w=i.getWidth();h=i.getHeight();
            Image.Plane p=i.getPlanes()[0];stride=p.getRowStride();pixel=p.getPixelStride();bytes=p.getBuffer();
            if(pixel<3)throw new IllegalStateException("Piksel biçimi");
        }
        public int width(){return w;}public int height(){return h;}
        public int rgb(int x,int y){
            int p=y*stride+x*pixel;
            if(p<0||p+2>=bytes.limit())return 0xff000000;
            return 0xff000000|((bytes.get(p)&255)<<16)|((bytes.get(p+1)&255)<<8)|(bytes.get(p+2)&255);
        }
        Bitmap snapshot(){
            int[] a=new int[w*h];
            for(int y=0;y<h;y++)for(int x=0;x<w;x++)a[y*w+x]=rgb(x,y);
            return Bitmap.createBitmap(a,w,h,Bitmap.Config.ARGB_8888);
        }
    }
    private WindowManager.LayoutParams overlay(int width,int height,int f,int gravity){
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(width,height,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            f|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        p.gravity=gravity;return p;
    }
    private void showPanel(){
        panel=new LinearLayout(this);panel.setOrientation(LinearLayout.HORIZONTAL);panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setBackgroundColor(Color.rgb(29,39,52));panel.setPadding(dp(4),dp(2),dp(4),dp(2));
        panelButton("Ticaret Seç",()->select("trade"));
        panelButton("PM Seç",()->select("pm"));
        panelButton("Kapat",()->stopSelf());
        WindowManager.LayoutParams p=overlay(-2,-2,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,Gravity.TOP|Gravity.LEFT);
        p.x=dp(4);p.y=dp(42);wm.addView(panel,p);
    }
    private void panelButton(String s,Runnable r){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(11);b.setMinWidth(0);b.setMinimumWidth(0);
        b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(dp(8),0,dp(8),0);b.setOnClickListener(v->r.run());
        panel.addView(b,new LinearLayout.LayoutParams(-2,dp(36)));
    }
    private void select(String key){
        if(selecting||closing)return;
        selecting=true;removeBanner();
        panel.setVisibility(View.GONE);
        // Wait for overlay removal before freezing an image.
        main.postDelayed(()->{if(!closing&&selecting)captureSelection=key;},300);
        main.postDelayed(()->{
            if(selecting&&selector==null&&captureSelection!=null){captureSelection=null;selecting=false;panel.setVisibility(View.VISIBLE);toast("Görüntü alınamadı. Tekrar deneyin.");}
        },6000);
    }
    private void showSelector(Bitmap snap,String key){
        if(!selecting){snap.recycle();return;}
        selectionBitmap=snap;
        Selection v=new Selection(snap,key);selector=v;
        WindowManager.LayoutParams p=overlay(-1,-1,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,Gravity.TOP|Gravity.LEFT);
        try{wm.addView(v,p);}catch(Exception e){finishSelection();toast("Seçim ekranı açılamadı.");}
    }
    private final class Selection extends View{
        final Bitmap image;final String key;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        float sx,sy,ex,ey;boolean moving=false;
        Selection(Bitmap b,String k){super(AlertService.this);image=b;key=k;setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            c.drawBitmap(image,null,new Rect(0,0,getWidth(),getHeight()),null);
            if(moving){
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(3));paint.setColor(Color.RED);
                c.drawRect(Math.min(sx,ex),Math.min(sy,ey),Math.max(sx,ex),Math.max(sy,ey),paint);
            }
            paint.setStyle(Paint.Style.FILL);paint.setColor(Color.argb(215,15,23,42));c.drawRect(0,0,getWidth(),dp(48),paint);
            paint.setColor(Color.WHITE);paint.setTextSize(dp(14));c.drawText(key.equals("trade")?"Ticaret: sabit bir parçayı kutu içine al":"PM: zarf simgesini kutu içine al",dp(8),dp(30),paint);
            paint.setColor(Color.rgb(180,35,35));c.drawRect(getWidth()-dp(72),0,getWidth(),dp(48),paint);
            paint.setColor(Color.WHITE);c.drawText("İptal",getWidth()-dp(65),dp(30),paint);
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    if(e.getY()<dp(48)&&e.getX()>getWidth()-dp(72)){finishSelection();return true;}
                    sx=ex=e.getX();sy=ey=e.getY();moving=true;invalidate();return true;
                case MotionEvent.ACTION_MOVE:ex=e.getX();ey=e.getY();invalidate();return true;
                case MotionEvent.ACTION_UP:
                    ex=e.getX();ey=e.getY();
                    int x=Math.max(0,Math.min(image.getWidth()-1,Math.round(Math.min(sx,ex)*image.getWidth()/getWidth())));
                    int y=Math.max(0,Math.min(image.getHeight()-1,Math.round(Math.min(sy,ey)*image.getHeight()/getHeight())));
                    int right=Math.max(x,Math.min(image.getWidth(),Math.round(Math.max(sx,ex)*image.getWidth()/getWidth())));
                    int bottom=Math.max(y,Math.min(image.getHeight(),Math.round(Math.max(sy,ey)*image.getHeight()/getHeight())));
                    if(right-x<12||bottom-y<12){moving=false;invalidate();toast("Daha büyük bir kutu çiz.");return true;}
                    try{
                        VisualPattern learned=VisualPattern.learn(new VisualPattern.PixelSource(){
                            public int width(){return image.getWidth();}
                            public int height(){return image.getHeight();}
                            public int rgb(int a,int b){return image.getPixel(a,b);}
                        },x,y,right-x,bottom-y);
                        if(key.equals("trade"))trade=learned;else pm=learned;
                        prefs.edit().putString(key+"Pattern",learned.encode()).apply();
                        resetGates=true;toast(key.equals("trade")?"Ticaret görseli kaydedildi":"PM görseli kaydedildi");
                    }catch(Exception ex){toast("Görsel kaydedilemedi.");}
                    finishSelection();return true;
                case MotionEvent.ACTION_CANCEL:moving=false;invalidate();return true;
                default:return true;
            }
        }
    }
    private void finishSelection(){
        View old=selector;selector=null;
        if(old!=null){try{wm.removeViewImmediate(old);}catch(Exception ignored){}}
        if(selectionBitmap!=null){selectionBitmap.recycle();selectionBitmap=null;}
        captureSelection=null;selecting=false;
        if(panel!=null)panel.setVisibility(View.VISIBLE);
    }
    private final Runnable hideAlarm=this::removeBanner;
    private void alert(boolean tr,boolean msg){
        if(closing||selecting)return;
        String label=tr&&msg?"TİCARET + PM GELDİ!":tr?"TİCARET GELDİ!":"YENİ PM GELDİ!";
        removeBanner();
        banner=new TextView(this);banner.setText(label);banner.setTextColor(Color.WHITE);banner.setTextSize(23);
        banner.setTypeface(null,Typeface.BOLD);banner.setGravity(Gravity.CENTER);banner.setPadding(dp(18),dp(8),dp(18),dp(8));
        banner.setBackgroundColor(tr?Color.rgb(205,0,0):Color.rgb(181,77,0));
        WindowManager.LayoutParams p=overlay(-2,-2,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        p.y=dp(6);
        try{wm.addView(banner,p);}catch(Exception e){banner=null;}
        main.removeCallbacks(hideAlarm);main.postDelayed(hideAlarm,tr?8000:5000);
        if(prefs.getBoolean("soundEnabled",true)){
            try{
                if(tone==null)tone=new ToneGenerator(AudioManager.STREAM_MUSIC,95);
                tone.startTone(tr?ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD:ToneGenerator.TONE_PROP_ACK,tr?1000:400);
            }catch(Exception ignored){}
        }
    }
    private void removeBanner(){
        if(banner!=null){try{wm.removeViewImmediate(banner);}catch(Exception ignored){}banner=null;}
    }
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    @Override public void onDestroy(){
        closing=true;running=false;main.removeCallbacksAndMessages(null);removeBanner();finishSelection();
        if(panel!=null){try{wm.removeViewImmediate(panel);}catch(Exception ignored){}panel=null;}
        if(tone!=null){tone.release();tone=null;}
        if(worker!=null){worker.removeCallbacksAndMessages(null);worker.post(()->{
            if(display!=null){display.release();display=null;}
            if(reader!=null){reader.close();reader=null;}
            if(projection!=null){try{projection.unregisterCallback(projectionCallback);projection.stop();}catch(Exception ignored){}projection=null;}
            if(workerThread!=null)workerThread.quitSafely();
        });}else if(projection!=null){try{projection.stop();}catch(Exception ignored){}}
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
