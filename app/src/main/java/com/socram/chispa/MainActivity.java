package com.socram.chispa;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

// Pantalla de inicio: pide el permiso de "mostrar sobre otras apps" y prende o apaga a los duendes.
public class MainActivity extends Activity {
    TextView status;
    Button main, grid, noti;
    // columnas x filas de iconos de la pantalla de inicio (para que los duendes se paren sobre ellos)
    static final int[][] GRIDS = { { 4, 5 }, { 4, 6 }, { 5, 5 }, { 5, 6 }, { 4, 4 }, { 5, 4 } };

    void showGrid() {
        int[] g = GRIDS[getPreferences(MODE_PRIVATE).getInt("grid", 0)];
        grid.setText("Iconos de tu pantalla: " + g[0] + " columnas x " + g[1] + " filas");
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setBackgroundColor(Color.rgb(143, 198, 234));
        int pad = (int) (24 * dp);
        col.setPadding(pad, pad * 2, pad, pad);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_chispa);
        col.addView(icon, new LinearLayout.LayoutParams((int) (120 * dp), (int) (120 * dp)));

        TextView title = new TextView(this);
        title.setText("Chispa");
        title.setTextSize(40);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        col.addView(title);

        status = new TextView(this);
        status.setTextSize(17);
        status.setTextColor(Color.rgb(29, 36, 48));
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, (int) (12 * dp), 0, (int) (20 * dp));
        col.addView(status);

        main = button("");
        col.addView(main);
        Button stop = button("Guardar a los duendes");
        stop.setOnClickListener(v -> { send(ChispaService.ACT_STOP); refresh(); });
        col.addView(stop);
        noti = button("Activar notificaciones de Chispa");
        noti.setOnClickListener(v -> openNotiSettings());
        col.addView(noti);
        Button ck = button("Darles una galleta");
        ck.setOnClickListener(v -> { send(ChispaService.ACT_COOKIE); moveTaskToBack(true); });
        col.addView(ck);
        Button more = button("Agregar un duende");
        more.setOnClickListener(v -> send(ChispaService.ACT_ADD));
        col.addView(more);
        Button less = button("Quitar un duende");
        less.setOnClickListener(v -> send(ChispaService.ACT_REMOVE));
        col.addView(less);
        Button villa = button("Villa: poner o quitar");
        villa.setOnClickListener(v -> send(ChispaService.ACT_VILLA));
        col.addView(villa);
        Button wth = button("Cambiar clima (sol, lluvia, nieve)");
        wth.setOnClickListener(v -> send(ChispaService.ACT_WEATHER));
        col.addView(wth);
        grid = button("");
        grid.setOnClickListener(v -> {
            int i = (getPreferences(MODE_PRIVATE).getInt("grid", 0) + 1) % GRIDS.length;
            getPreferences(MODE_PRIVATE).edit().putInt("grid", i).apply();
            showGrid();
            Intent it = new Intent(this, ChispaService.class).setAction(ChispaService.ACT_GRID).putExtra("c", GRIDS[i][0]).putExtra("r", GRIDS[i][1]);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(it); else startService(it);
        });
        col.addView(grid);
        showGrid();

        TextView help = new TextView(this);
        help.setText("Los duendes trepan por las orillas y saltan sobre los iconos; ajusta las columnas y filas para que coincidan con tu pantalla de inicio. Si activas las notificaciones, en la de Chispa tienes botones rapidos para darles una galleta, agregar un duende o guardarlos. Toca un duende para darle una orden o arrastralo con el dedo; lo demas de la pantalla funciona normal.");
        help.setTextSize(15);
        help.setTextColor(Color.rgb(29, 36, 48));
        help.setGravity(Gravity.CENTER);
        help.setPadding(0, (int) (20 * dp), 0, 0);
        col.addView(help);

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setBackgroundColor(Color.rgb(143, 198, 234));
        sv.addView(col);
        setContentView(sv);
        main.setOnClickListener(v -> onMain());
    }

    Button button(String text) {
        float dp = getResources().getDisplayMetrics().density;
        Button bt = new Button(this);
        bt.setText(text);
        bt.setAllCaps(false);
        bt.setTextSize(17);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (int) (52 * dp));
        lp.topMargin = (int) (8 * dp);
        bt.setLayoutParams(lp);
        return bt;
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    boolean notisOn() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        boolean ok = nm.areNotificationsEnabled();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0) ok = false;
        return ok;
    }

    void openNotiSettings() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0
                && !getPreferences(MODE_PRIVATE).getBoolean("askedNoti", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("askedNoti", true).apply();
            requestPermissions(new String[] { "android.permission.POST_NOTIFICATIONS" }, 1);
            return;
        }
        Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        startActivity(i);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        refresh();
        if (startAfterPerm) { startAfterPerm = false; send(ChispaService.ACT_START); moveTaskToBack(true); }
    }

    boolean startAfterPerm;

    void refresh() {
        noti.setVisibility(notisOn() ? View.GONE : View.VISIBLE);
        if (!Settings.canDrawOverlays(this)) {
            status.setText("Para que los duendes caminen encima de tus apps, Chispa necesita el permiso \"Mostrar sobre otras apps\".");
            main.setText("Dar permiso");
        } else {
            status.setText("Listo. Los duendes caminan por la parte de abajo de la pantalla.");
            main.setText("Sacar a los duendes");
        }
    }

    void onMain() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            return;
        }
        // primero el permiso de notificaciones (ahi van los botones); al contestar, salen los duendes
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0
                && !getPreferences(MODE_PRIVATE).getBoolean("askedNoti", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("askedNoti", true).apply();
            startAfterPerm = true;
            requestPermissions(new String[] { "android.permission.POST_NOTIFICATIONS" }, 1);
            return;
        }
        send(ChispaService.ACT_START);
        moveTaskToBack(true);
    }

    void send(String action) {
        Intent i = new Intent(this, ChispaService.class).setAction(action);
        if (ChispaService.ACT_STOP.equals(action)) { startService(i); return; }
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
    }
}
