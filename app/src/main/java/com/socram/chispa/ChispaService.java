package com.socram.chispa;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowManager;
import android.webkit.WebSettings;
import android.webkit.WebView;

// Ventana flotante transparente en la parte de abajo de la pantalla donde viven los duendes.
// No recibe toques (se los pasa a la app de abajo); se controla desde la notificacion.
public class ChispaService extends Service {
    static final String ACT_START = "start", ACT_STOP = "stop", ACT_COOKIE = "cookie", ACT_ADD = "add",
            ACT_REMOVE = "remove", ACT_VILLA = "villa", ACT_WEATHER = "weather";
    static final String CHANNEL = "chispa";
    WindowManager wm;
    WebView web;

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent != null && intent.getAction() != null ? intent.getAction() : ACT_START;
        if (ACT_STOP.equals(a)) {
            removeOverlay();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        goForeground();
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return START_NOT_STICKY; }
        if (web == null) addOverlay();
        switch (a) {
            case ACT_COOKIE: js("chispa.cookie()"); break;
            case ACT_ADD: js("chispa.add()"); break;
            case ACT_REMOVE: js("chispa.remove()"); break;
            case ACT_VILLA: js("chispa.villa()"); break;
            case ACT_WEATHER: js("chispa.weather()"); break;
        }
        return START_STICKY;
    }

    void js(String code) {
        if (web != null) web.evaluateJavascript("window.chispa && " + code, null);
    }

    void addOverlay() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        float dp = getResources().getDisplayMetrics().density;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, (int) (150 * dp),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.BOTTOM | Gravity.START;
        web = new WebView(this);
        web.setBackgroundColor(Color.TRANSPARENT);
        web.setLayerType(WebView.LAYER_TYPE_HARDWARE, null);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        web.loadUrl("file:///android_asset/chispa.html#overlay");
        wm.addView(web, lp);
    }

    void removeOverlay() {
        if (web != null && wm != null) {
            try { wm.removeView(web); } catch (Exception ignored) { }
            web.destroy();
        }
        web = null;
    }

    PendingIntent act(String a, int code) {
        Intent i = new Intent(this, ChispaService.class).setAction(a);
        return PendingIntent.getService(this, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    void goForeground() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Duendes", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        PendingIntent open = PendingIntent.getActivity(this, 9, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_noti)
                .setContentTitle("Chispa")
                .setContentText("Los duendes andan por tu pantalla")
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Galleta", act(ACT_COOKIE, 1)).build())
                .addAction(new Notification.Action.Builder(null, "+ Duende", act(ACT_ADD, 2)).build())
                .addAction(new Notification.Action.Builder(null, "Guardar", act(ACT_STOP, 3)).build())
                .build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
    }

    @Override
    public void onDestroy() {
        removeOverlay();
        super.onDestroy();
    }
}
