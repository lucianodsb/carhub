package com.carhub.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;

/**
 * Botão redondo que fica por cima de todos os apps. Tocar volta para a tela do CarHub;
 * arrastar muda o botão de lugar. Precisa da permissão "sobrepor a outros apps".
 */
public class FloatService extends Service {
    private WindowManager wm;
    private View bubble;
    private WindowManager.LayoutParams lp;

    public static boolean canDraw(Context c) {
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c);
    }

    public static boolean enabled(Context c) {
        Store s = new Store(c);
        return !s.has("float_on") || s.getBool("float_on");
    }

    public static void startIfAllowed(Context c) {
        if (!enabled(c) || !canDraw(c)) return;
        try {
            Intent i = new Intent(c, FloatService.class);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable t) {
            new Store(c).event("Botão flutuante não iniciou: " + t);
        }
    }

    public static void stop(Context c) {
        c.stopService(new Intent(c, FloatService.class));
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        goForeground();
        if (bubble == null && canDraw(this)) show();
        return START_STICKY;
    }

    private void goForeground() {
        try {
            Notification.Builder nb;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                NotificationChannel ch = new NotificationChannel("float", "Botão flutuante",
                        NotificationManager.IMPORTANCE_MIN);
                ch.setShowBadge(false);
                if (nm != null) nm.createNotificationChannel(ch);
                nb = new Notification.Builder(this, "float");
            } else {
                nb = new Notification.Builder(this);
            }
            nb.setContentTitle("CarHub").setContentText("Botão flutuante ativo")
                    .setSmallIcon(R.drawable.ic_launcher).setOngoing(true);
            startForeground(1, nb.build());
        } catch (Throwable t) {
            new Store(this).event("startForeground falhou: " + t);
        }
    }

    private void show() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        ImageView iv = new ImageView(this);
        iv.setImageResource(R.drawable.ic_launcher);
        iv.setBackground(Ui.round(this, 0xCC0E1116, 40));
        int pad = Ui.dp(this, 6);
        iv.setPadding(pad, pad, pad, pad);
        bubble = iv;

        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        int size = Ui.dp(this, 64);
        lp = new WindowManager.LayoutParams(size, size, type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        Store s = new Store(this);
        lp.x = parse(s.getString("float_x"), Ui.dp(this, 8));
        lp.y = parse(s.getString("float_y"), Ui.dp(this, 300));

        bubble.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            int startX, startY;
            boolean moved;

            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        startX = lp.x;
                        startY = lp.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - downX), dy = (int) (e.getRawY() - downY);
                        if (Math.abs(dx) > 12 || Math.abs(dy) > 12) moved = true;
                        if (moved) {
                            lp.x = startX + dx;
                            lp.y = startY + dy;
                            wm.updateViewLayout(bubble, lp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            Store st = new Store(FloatService.this);
                            st.putString("float_x", String.valueOf(lp.x));
                            st.putString("float_y", String.valueOf(lp.y));
                        } else {
                            openHome();
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        try {
            wm.addView(bubble, lp);
            s.event("Botão flutuante mostrado");
        } catch (Throwable t) {
            bubble = null;
            s.event("Botão flutuante recusado: " + t);
        }
    }

    private void openHome() {
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            startActivity(i);
        } catch (Throwable t) {
            new Store(this).event("Botão flutuante não abriu o CarHub: " + t);
        }
    }

    private static int parse(String v, int def) {
        try {
            return v == null ? def : Integer.parseInt(v);
        } catch (Throwable t) {
            return def;
        }
    }

    @Override
    public void onDestroy() {
        if (bubble != null && wm != null) {
            try {
                wm.removeView(bubble);
            } catch (Throwable ignored) {
            }
        }
        bubble = null;
        super.onDestroy();
    }
}
