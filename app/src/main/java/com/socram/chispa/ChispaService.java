package com.socram.chispa;

import android.app.AlertDialog;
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
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.Base64;
import android.view.ContextThemeWrapper;
import java.util.HashMap;
import java.util.HashSet;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.JavascriptInterface;
import org.json.JSONArray;
import java.util.ArrayList;
import java.util.Locale;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowManager;
import android.webkit.WebSettings;
import android.webkit.WebView;

// Ventana flotante transparente en la parte de abajo de la pantalla donde viven los duendes.
// No recibe toques (se los pasa a la app de abajo); se controla desde la notificacion.
public class ChispaService extends Service {
    static final String ACT_START = "start", ACT_STOP = "stop", ACT_COOKIE = "cookie", ACT_ADD = "add",
            ACT_REMOVE = "remove", ACT_VILLA = "villa", ACT_WEATHER = "weather", ACT_GRID = "grid";
    static final String CHANNEL = "chispa";
    WindowManager wm;
    WebView web;
    final Handler ui = new Handler(Looper.getMainLooper());
    final HashMap<String, Bitmap> sheets = new HashMap<>();
    final HashMap<String, Sprite> sprites = new HashMap<>();
    float density;
    final int[] loc = new int[2];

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
            case ACT_GRID: js("chispa.grid(" + intent.getIntExtra("c", 4) + ", " + intent.getIntExtra("r", 5) + ")"); break;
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
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,   // toda la pantalla (no recibe toques)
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
        density = dp;
        web.addJavascriptInterface(new Bridge(), "Android");
        web.loadUrl("file:///android_asset/chispa.html#overlay");
        wm.addView(web, lp);
    }

    // ---- puente con la pagina: cada duende/galleta/pelea es una ventanita solida que si recibe toques ----
    // (la ventana grande de fondo no recibe toques, por eso Android la deja un poco transparente: ahi solo va la villa)
    class Bridge {
        @JavascriptInterface public void sheet(String name, String dataUrl) {
            try {
                byte[] b = Base64.decode(dataUrl.substring(dataUrl.indexOf(',') + 1), Base64.DEFAULT);
                Bitmap bmp = BitmapFactory.decodeByteArray(b, 0, b.length);
                ui.post(() -> sheets.put(name, bmp));
            } catch (Exception ignored) { }
        }
        @JavascriptInterface public void frame(String json) { ui.post(() -> applyFrame(json)); }
        @JavascriptInterface public void menu(int id, String names) { ui.post(() -> showMenu(id, names)); }
    }

    // una ventanita que dibuja un pedazo de una hoja de sprites, con pixeles nitidos
    class Sprite extends View {
        Bitmap bmp; final Rect src = new Rect(), dst = new Rect(); boolean flip;
        final Paint paint = new Paint();
        WindowManager.LayoutParams lp;
        Sprite(Context c) { super(c); paint.setFilterBitmap(false); paint.setAntiAlias(false); }
        @Override protected void onDraw(Canvas c) {
            if (bmp == null) return;
            dst.set(0, 0, getWidth(), getHeight());
            if (flip) { c.save(); c.scale(-1, 1, getWidth() / 2f, 0); c.drawBitmap(bmp, src, dst, paint); c.restore(); }
            else c.drawBitmap(bmp, src, dst, paint);
        }
    }

    void applyFrame(String json) {
        if (web == null) return;
        try {
            JSONArray a = new JSONArray(json);
            web.getLocationOnScreen(loc);
            HashSet<String> seen = new HashSet<>();
            for (int i = 0; i < a.length(); i++) {
                JSONArray r = a.getJSONArray(i);
                String id = r.getString(0);
                Bitmap bmp = sheets.get(r.getString(1));
                if (bmp == null) continue;
                seen.add(id);
                int sx = r.getInt(2), sy = r.getInt(3), sw = r.getInt(4), sh = r.getInt(5);
                double sc = r.getDouble(8) * density;
                int x = loc[0] + (int) Math.round(r.getDouble(6) * density), y = loc[1] + (int) Math.round(r.getDouble(7) * density);
                int w = Math.max(1, (int) Math.round(sw * sc)), h = Math.max(1, (int) Math.round(sh * sc));
                boolean flip = r.getInt(9) == 1, touch = r.getInt(10) == 1;
                Sprite sp = sprites.get(id);
                if (sp == null) {
                    sp = new Sprite(this);
                    sp.setOnTouchListener(this::onHitTouch);
                    int fl = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
                    if (!touch) fl |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                    sp.lp = new WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, fl, PixelFormat.TRANSLUCENT);
                    sp.lp.gravity = Gravity.TOP | Gravity.START;
                    sp.lp.x = x; sp.lp.y = y;
                    sp.bmp = bmp; sp.src.set(sx, sy, sx + sw, sy + sh); sp.flip = flip;
                    wm.addView(sp, sp.lp);
                    sprites.put(id, sp);
                    continue;
                }
                if (sp.lp.x != x || sp.lp.y != y || sp.lp.width != w || sp.lp.height != h) {
                    sp.lp.x = x; sp.lp.y = y; sp.lp.width = w; sp.lp.height = h;
                    wm.updateViewLayout(sp, sp.lp);
                }
                if (sp.bmp != bmp || sp.flip != flip || sp.src.left != sx || sp.src.top != sy || sp.src.width() != sw || sp.src.height() != sh) {
                    sp.bmp = bmp; sp.flip = flip; sp.src.set(sx, sy, sx + sw, sy + sh); sp.invalidate();
                }
            }
            ArrayList<String> gone = new ArrayList<>();
            for (String id : sprites.keySet()) if (!seen.contains(id)) gone.add(id);
            for (String id : gone) { Sprite sp = sprites.remove(id); try { wm.removeView(sp); } catch (Exception ignored) { } }
        } catch (Exception ignored) { }
    }

    boolean onHitTouch(View v, MotionEvent ev) {
        if (web == null) return false;
        web.getLocationOnScreen(loc);
        float x = (ev.getRawX() - loc[0]) / density, y = (ev.getRawY() - loc[1]) / density;
        String k;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: k = "down"; break;
            case MotionEvent.ACTION_MOVE: k = "move"; break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: k = "up"; break;
            default: return true;
        }
        js(String.format(Locale.US, "chispa.touch('%s', %.1f, %.1f)", k, x, y));
        return true;
    }

    void showMenu(int id, String names) {
        try {
            JSONArray a = new JSONArray(names);
            String[] items = new String[a.length()];
            for (int i = 0; i < items.length; i++) items[i] = a.getString(i);
            AlertDialog d = new AlertDialog.Builder(new ContextThemeWrapper(this, android.R.style.Theme_Material_Light_Dialog_Alert))
                    .setTitle("Que hago?")
                    .setItems(items, (dlg, which) -> js("chispa.act(" + id + ", " + which + ")"))
                    .create();
            if (d.getWindow() != null) d.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
            d.show();
        } catch (Exception ignored) { }
    }

    void removeOverlay() {
        for (Sprite v : sprites.values()) { try { wm.removeView(v); } catch (Exception ignored) { } }
        sprites.clear();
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
