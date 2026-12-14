package com.carhub.celular;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Botão redondo por cima de todos os apps. Tocar abre uma barrinha com
 * anterior / play-pause / próxima / voltar ao CarHub. Arrastar muda o botão de lugar.
 */
public class BubbleService extends Service {
    private WindowManager wm;
    private LinearLayout view;
    private LinearLayout bar;
    private TextView playBtn;
    private WindowManager.LayoutParams lp;

    public static boolean canDraw(Context c) {
        return Settings.canDrawOverlays(c);
    }

    public static void startIfAllowed(Context c) {
        if (!canDraw(c)) return;
        Store s = new Store(c);
        if (s.has("bubble_off") && s.getBool("bubble_off")) return;
        try {
            c.startForegroundService(new Intent(c, BubbleService.class));
        } catch (Throwable t) {
            s.event("Botão flutuante não iniciou: " + t);
        }
    }

    /** Esconde até o próximo atalho tocado. */
    public static void stop(Context c) {
        c.stopService(new Intent(c, BubbleService.class));
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        goForeground();
        if (view == null && canDraw(this)) show();
        return START_STICKY;
    }

    private void goForeground() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel("bubble", "Botão flutuante", NotificationManager.IMPORTANCE_MIN);
            ch.setShowBadge(false);
            if (nm != null) nm.createNotificationChannel(ch);
            Notification n = new Notification.Builder(this, "bubble")
                    .setContentTitle("CarHub").setContentText("Botão flutuante ativo")
                    .setSmallIcon(R.drawable.ic_launcher).setOngoing(true).build();
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(1, n);
            }
        } catch (Throwable t) {
            new Store(this).event("startForeground falhou: " + t);
        }
    }

    private TextView barBtn(String s, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(26);
        t.setTextColor(Ui.TEXT);
        t.setGravity(Gravity.CENTER);
        int p = Ui.dp(this, 8);
        t.setPadding(p, p, p, p);
        t.setMinWidth(Ui.dp(this, 60));
        t.setOnClickListener(l);
        return t;
    }

    private void show() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        view = Ui.row(this);
        view.setBackground(Ui.round(this, 0xDD0E1116, 32));

        ImageView iv = new ImageView(this);
        iv.setImageResource(R.drawable.ic_launcher);
        int pad = Ui.dp(this, 6);
        iv.setPadding(pad, pad, pad, pad);
        int size = Ui.dp(this, 60);
        view.addView(iv, new LinearLayout.LayoutParams(size, size));

        bar = Ui.row(this);
        bar.addView(barBtn("⏮", new View.OnClickListener() {
            public void onClick(View v) {
                Launcher.media(BubbleService.this, KeyEvent.KEYCODE_MEDIA_PREVIOUS);
            }
        }));
        playBtn = barBtn("⏯", new View.OnClickListener() {
            public void onClick(View v) {
                Launcher.media(BubbleService.this, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
                v.postDelayed(new Runnable() {
                    public void run() {
                        updatePlay();
                    }
                }, 500);
            }
        });
        bar.addView(playBtn);
        bar.addView(barBtn("⏭", new View.OnClickListener() {
            public void onClick(View v) {
                Launcher.media(BubbleService.this, KeyEvent.KEYCODE_MEDIA_NEXT);
            }
        }));
        bar.addView(barBtn("⌂", new View.OnClickListener() {
            public void onClick(View v) {
                setExpanded(false);
                openHome();
            }
        }));
        bar.setVisibility(View.GONE);
        view.addView(bar);

        int type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        lp = new WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        Store s = new Store(this);
        lp.x = parse(s.getString("bubble_x"), Ui.dp(this, 8));
        lp.y = parse(s.getString("bubble_y"), Ui.dp(this, 200));

        iv.setOnTouchListener(new View.OnTouchListener() {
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
                            try {
                                wm.updateViewLayout(view, lp);
                            } catch (Throwable ignored) {
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            Store st = new Store(BubbleService.this);
                            st.putString("bubble_x", String.valueOf(lp.x));
                            st.putString("bubble_y", String.valueOf(lp.y));
                        } else {
                            setExpanded(bar.getVisibility() != View.VISIBLE);
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        try {
            wm.addView(view, lp);
            s.event("Botão flutuante mostrado");
        } catch (Throwable t) {
            view = null;
            s.event("Botão flutuante recusado: " + t);
        }
    }

    private void setExpanded(boolean on) {
        if (bar == null) return;
        bar.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on) updatePlay();
    }

    private void updatePlay() {
        if (playBtn != null) playBtn.setText(Launcher.isPlaying(this) ? "⏸" : "▶");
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
        if (view != null && wm != null) {
            try {
                wm.removeView(view);
            } catch (Throwable ignored) {
            }
        }
        view = null;
        super.onDestroy();
    }
}
