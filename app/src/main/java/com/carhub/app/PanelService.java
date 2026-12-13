package com.carhub.app;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;

/**
 * Painel flutuante por cima do mapa. Dois modos: YouTube (navegador embutido) e Música
 * (controles para o Spotify e outros players). Arraste pela barra de cima, redimensione
 * pelo canto de baixo, minimize para uma bolinha.
 */
public class PanelService extends Service {
    public static final String EXTRA_MODE = "mode";
    public static final String MODE_YOUTUBE = "youtube";
    public static final String MODE_MUSIC = "music";
    public static final String ACTION_CLOSE = "com.carhub.app.PANEL_CLOSE";

    private static final String YT_URL = "https://m.youtube.com/";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private FrameLayout root;
    private LinearLayout panel;
    private FrameLayout content;
    private TextView mini;
    private static GeckoRuntime runtime;
    private GeckoView web;
    private GeckoSession session;
    private boolean canGoBack;
    private String currentUrl;
    private LinearLayout music;
    private TextView trackView, musicHint;
    private Button playBtn;
    private String mode = MODE_YOUTUBE;
    private boolean minimized;
    private Store store;

    public static boolean running;

    public static void show(Context c, String mode) {
        if (!FloatService.canDraw(c)) {
            Launcher.toast(c, "Libere \"Sobrepor a outros apps\" para o CarHub (Configurações do CarHub > Botão flutuante)");
            return;
        }
        Intent i = new Intent(c, PanelService.class).putExtra(EXTRA_MODE, mode);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable t) {
            new Store(c).event("Painel não iniciou: " + t);
        }
    }

    public static void close(Context c) {
        c.stopService(new Intent(c, PanelService.class));
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        store = new Store(this);
        running = true;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        goForeground();
        String m = intent == null ? null : intent.getStringExtra(EXTRA_MODE);
        store.event("Painel: pedido para abrir (modo " + m + ")");
        try {
            if (root == null) build();
            if (root != null && m != null) setMode(m);
            if (root != null) setMinimized(false);
        } catch (Throwable t) {
            store.event("Painel: erro ao montar: " + t);
            store.putString("last_crash", Store.now() + "\nPainel: " + t);
            Launcher.toast(this, "O painel deu erro: " + t);
        }
        return START_NOT_STICKY;
    }

    private void goForeground() {
        try {
            Notification.Builder nb;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                NotificationChannel ch = new NotificationChannel("panel", "Painel do CarHub", NotificationManager.IMPORTANCE_MIN);
                ch.setShowBadge(false);
                if (nm != null) nm.createNotificationChannel(ch);
                nb = new Notification.Builder(this, "panel");
            } else {
                nb = new Notification.Builder(this);
            }
            nb.setContentTitle("CarHub").setContentText("Painel aberto").setSmallIcon(R.drawable.ic_launcher).setOngoing(true);
            startForeground(2, nb.build());
        } catch (Throwable t) {
            store.event("Painel: startForeground falhou: " + t);
        }
    }

    // ------------------------------------------------------------------ janela

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    private DisplayMetrics screen() {
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        return m;
    }

    private static int parse(String v, int def) {
        try {
            return v == null ? def : Integer.parseInt(v);
        } catch (Throwable t) {
            return def;
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void build() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        DisplayMetrics s = screen();
        boolean left = Launcher.videoLeft(this);
        int defW = s.widthPixels / 2;

        int type = Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        lp = new WindowManager.LayoutParams(
                parse(store.getString("panel_w"), defW),
                parse(store.getString("panel_h"), s.heightPixels),
                type,
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                        | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.x = parse(store.getString("panel_x"), left ? 0 : s.widthPixels - defW);
        lp.y = parse(store.getString("panel_y"), 0);

        root = new FrameLayout(this) {
            @Override
            public boolean dispatchKeyEvent(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.KEYCODE_BACK && e.getAction() == KeyEvent.ACTION_UP) {
                    if (session != null && MODE_YOUTUBE.equals(mode) && canGoBack) {
                        session.goBack();
                        return true;
                    }
                    setFocusable(false);
                    return true;
                }
                return super.dispatchKeyEvent(e);
            }
        };
        root.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) setFocusable(false);
                return false;
            }
        });

        // Painel completo.
        panel = Ui.col(this);
        panel.setBackground(Ui.round(this, 0xF20E1116, 10));
        panel.addView(topBar(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        content = new FrameLayout(this);
        panel.addView(content, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(panel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Alça de redimensionar, no canto de baixo do lado de dentro da tela.
        TextView grip = Ui.text(this, "⇲", 26, Ui.TEXT, true);
        grip.setGravity(Gravity.CENTER);
        grip.setBackground(Ui.round(this, 0xCC1E6FD9, 8));
        FrameLayout.LayoutParams gp = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.BOTTOM | Gravity.RIGHT);
        root.addView(grip, gp);
        grip.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy;
            int sw, sh;

            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = e.getRawX();
                        dy = e.getRawY();
                        sw = lp.width;
                        sh = lp.height;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        lp.width = Math.max(dp(260), sw + (int) (e.getRawX() - dx));
                        lp.height = Math.max(dp(200), sh + (int) (e.getRawY() - dy));
                        wm.updateViewLayout(root, lp);
                        return true;
                    case MotionEvent.ACTION_UP:
                        saveGeometry();
                        return true;
                    default:
                        return false;
                }
            }
        });

        // Bolinha de quando está minimizado.
        mini = Ui.text(this, "▶", 26, Ui.TEXT, true);
        mini.setGravity(Gravity.CENTER);
        mini.setBackground(Ui.round(this, 0xE61E6FD9, 32));
        mini.setVisibility(View.GONE);
        root.addView(mini, new FrameLayout.LayoutParams(dp(64), dp(64)));
        mini.setOnTouchListener(dragger(true));

        try {
            wm.addView(root, lp);
            store.event("Painel aberto");
        } catch (Throwable t) {
            store.event("Painel recusado: " + t);
            store.putString("last_crash", Store.now() + "\nPainel recusado pelo sistema: " + t);
            Launcher.toast(this, "O sistema recusou o painel: " + t);
            root = null;
            stopSelf();
        }
    }

    private View topBar() {
        LinearLayout bar = Ui.row(this);
        bar.setPadding(dp(6), dp(4), dp(6), dp(4));
        bar.setBackground(Ui.round(this, 0xFF1B2230, 10));
        bar.setOnTouchListener(dragger(false));
        bar.addView(small("⌂", new View.OnClickListener() {
            public void onClick(View v) {
                openHome();
            }
        }));
        bar.addView(small("◀", new View.OnClickListener() {
            public void onClick(View v) {
                if (session != null && canGoBack) session.goBack();
            }
        }));
        bar.addView(small("YouTube", new View.OnClickListener() {
            public void onClick(View v) {
                setMode(MODE_YOUTUBE);
            }
        }));
        bar.addView(small("Música", new View.OnClickListener() {
            public void onClick(View v) {
                setMode(MODE_MUSIC);
            }
        }));
        TextView handle = Ui.text(this, "  ⠿ arraste  ", 14, Ui.MUTED, false);
        handle.setGravity(Gravity.CENTER);
        bar.addView(handle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
        bar.addView(small("⇆", new View.OnClickListener() {
            public void onClick(View v) {
                snapSide();
            }
        }));
        bar.addView(small("—", new View.OnClickListener() {
            public void onClick(View v) {
                setMinimized(true);
            }
        }));
        bar.addView(small("✕", new View.OnClickListener() {
            public void onClick(View v) {
                stopSelf();
            }
        }));
        return bar;
    }

    private Button small(String label, View.OnClickListener l) {
        Button b = Ui.button(this, label, 0xFF2A3344, l);
        b.setTextSize(16);
        b.setPadding(dp(10), 0, dp(10), 0);
        b.setMinWidth(dp(44));
        b.setMinimumWidth(dp(44));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        p.setMargins(dp(3), 0, dp(3), 0);
        b.setLayoutParams(p);
        return b;
    }

    /** Arrastar a janela; na bolinha, um toque sem arrastar reabre o painel. */
    private View.OnTouchListener dragger(final boolean isMini) {
        return new View.OnTouchListener() {
            float dx, dy;
            int sx, sy;
            boolean moved;

            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dx = e.getRawX();
                        dy = e.getRawY();
                        sx = lp.x;
                        sy = lp.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int mx = (int) (e.getRawX() - dx), my = (int) (e.getRawY() - dy);
                        if (Math.abs(mx) > 12 || Math.abs(my) > 12) moved = true;
                        if (moved) {
                            lp.x = sx + mx;
                            lp.y = sy + my;
                            wm.updateViewLayout(root, lp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) {
                            if (!isMini) saveGeometry();
                        } else if (isMini) {
                            setMinimized(false);
                        }
                        return true;
                    default:
                        return false;
                }
            }
        };
    }

    private void saveGeometry() {
        if (minimized) return;
        store.putString("panel_x", String.valueOf(lp.x));
        store.putString("panel_y", String.valueOf(lp.y));
        store.putString("panel_w", String.valueOf(lp.width));
        store.putString("panel_h", String.valueOf(lp.height));
    }

    /** Encosta o painel no outro lado da tela, mantendo a largura, na altura toda. */
    private void snapSide() {
        DisplayMetrics s = screen();
        boolean nowLeft = lp.x + lp.width / 2 < s.widthPixels / 2;
        lp.x = nowLeft ? s.widthPixels - lp.width : 0;
        lp.y = 0;
        lp.height = s.heightPixels;
        wm.updateViewLayout(root, lp);
        saveGeometry();
    }

    private void setMinimized(boolean m) {
        if (root == null) return;
        minimized = m;
        if (m) {
            saveGeometry();
            panel.setVisibility(View.GONE);
            root.getChildAt(1).setVisibility(View.GONE);
            mini.setVisibility(View.VISIBLE);
            lp.width = dp(64);
            lp.height = dp(64);
            setFocusable(false);
        } else {
            DisplayMetrics s = screen();
            panel.setVisibility(View.VISIBLE);
            root.getChildAt(1).setVisibility(View.VISIBLE);
            mini.setVisibility(View.GONE);
            lp.x = parse(store.getString("panel_x"), 0);
            lp.y = parse(store.getString("panel_y"), 0);
            lp.width = parse(store.getString("panel_w"), s.widthPixels / 2);
            lp.height = parse(store.getString("panel_h"), s.heightPixels);
        }
        try {
            wm.updateViewLayout(root, lp);
        } catch (Throwable ignored) {
        }
    }

    /** Teclado só funciona com a janela focável; ao tocar fora, devolve o foco ao mapa. */
    private void setFocusable(boolean f) {
        boolean now = (lp.flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0;
        if (now == f) return;
        if (f) lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        else lp.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        try {
            wm.updateViewLayout(root, lp);
        } catch (Throwable ignored) {
        }
    }

    private void openHome() {
        setMinimized(true);
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
            startActivity(i);
        } catch (Throwable t) {
            store.event("Painel: não abriu o CarHub: " + t);
        }
    }

    // ------------------------------------------------------------------ modos

    private void setMode(String m) {
        mode = m;
        store.putString("panel_mode", m);
        content.removeAllViews();
        if (MODE_MUSIC.equals(m)) {
            content.addView(musicView());
            refreshMusic();
        } else {
            content.addView(webView());
        }
    }

    private static GeckoRuntime runtime(Context c) {
        if (runtime == null) {
            GeckoRuntimeSettings rs = new GeckoRuntimeSettings.Builder()
                    .javaScriptEnabled(true)
                    .build();
            runtime = GeckoRuntime.create(c.getApplicationContext(), rs);
        }
        return runtime;
    }

    @SuppressLint("ClickableViewAccessibility")
    private View webView() {
        if (web != null) return web;
        try {
            GeckoSessionSettings ss = new GeckoSessionSettings.Builder()
                    .usePrivateMode(false)
                    .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
                    .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
                    .build();
            session = new GeckoSession(ss);
            session.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
                @Override
                public void onCanGoBack(GeckoSession s, boolean can) {
                    canGoBack = can;
                }
            });
            session.setProgressDelegate(new GeckoSession.ProgressDelegate() {
                @Override
                public void onPageStart(GeckoSession s, String url) {
                    currentUrl = url;
                }
            });
            session.open(runtime(this));
            web = new GeckoView(this);
            web.setSession(session);
            web.setOnTouchListener(new View.OnTouchListener() {
                public boolean onTouch(View v, MotionEvent e) {
                    if (e.getActionMasked() == MotionEvent.ACTION_DOWN) setFocusable(true);
                    return false;
                }
            });
            String last = store.getString("yt_last_url");
            session.loadUri(last != null && last.startsWith("https://m.youtube.com") ? last : YT_URL);
            store.event("Painel: navegador GeckoView aberto");
            return web;
        } catch (Throwable t) {
            store.event("Painel: GeckoView falhou: " + t);
            TextView err = Ui.text(this, "O navegador não abriu: " + t, 16, Ui.TEXT, false);
            err.setPadding(dp(16), dp(16), dp(16), dp(16));
            return err;
        }
    }

    private View musicView() {
        if (music != null) return music;
        music = Ui.col(this);
        music.setGravity(Gravity.CENTER);
        int p = dp(16);
        music.setPadding(p, p, p, p);
        trackView = Ui.text(this, "", 22, Ui.TEXT, true);
        trackView.setGravity(Gravity.CENTER);
        trackView.setMaxLines(3);
        music.addView(trackView);

        LinearLayout row = Ui.row(this);
        row.setGravity(Gravity.CENTER);
        row.addView(big("⏮", new View.OnClickListener() {
            public void onClick(View v) {
                media(KeyEvent.KEYCODE_MEDIA_PREVIOUS);
            }
        }));
        playBtn = big("⏯", new View.OnClickListener() {
            public void onClick(View v) {
                media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
            }
        });
        row.addView(playBtn);
        row.addView(big("⏭", new View.OnClickListener() {
            public void onClick(View v) {
                media(KeyEvent.KEYCODE_MEDIA_NEXT);
            }
        }));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.topMargin = dp(16);
        music.addView(row, rp);

        LinearLayout row2 = Ui.row(this);
        row2.setGravity(Gravity.CENTER);
        row2.addView(Ui.button(this, "Abrir Spotify", 0xFF1DB954, new View.OnClickListener() {
            public void onClick(View v) {
                openApp("com.spotify.music");
            }
        }), Ui.wrap(this, 6));
        row2.addView(Ui.button(this, "Volume −", 0xFF2A3344, new View.OnClickListener() {
            public void onClick(View v) {
                volume(AudioManager.ADJUST_LOWER);
            }
        }), Ui.wrap(this, 6));
        row2.addView(Ui.button(this, "Volume +", 0xFF2A3344, new View.OnClickListener() {
            public void onClick(View v) {
                volume(AudioManager.ADJUST_RAISE);
            }
        }), Ui.wrap(this, 6));
        music.addView(row2);

        musicHint = Ui.text(this, "", 14, Ui.MUTED, false);
        musicHint.setGravity(Gravity.CENTER);
        musicHint.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    Intent i = new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                } catch (Throwable t) {
                    Launcher.toast(PanelService.this, "Procure \"Acesso a notificações\" nas configurações");
                }
            }
        });
        music.addView(musicHint, Ui.wrap(this, 10));
        ui.postDelayed(musicTick, 1500);
        return music;
    }

    private final Runnable musicTick = new Runnable() {
        public void run() {
            if (root == null) return;
            if (MODE_MUSIC.equals(mode) && !minimized) refreshMusic();
            ui.postDelayed(this, 2000);
        }
    };

    private Button big(String label, View.OnClickListener l) {
        Button b = Ui.button(this, label, Ui.BLUE, l);
        b.setTextSize(34);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(110), dp(96));
        p.setMargins(dp(8), 0, dp(8), 0);
        b.setLayoutParams(p);
        return b;
    }

    private void refreshMusic() {
        if (trackView == null) return;
        MediaController mc = MediaListener.current(this);
        if (!MediaListener.granted(this)) {
            trackView.setText("Música");
            musicHint.setText("Toque aqui e libere \"CarHub\" em Acesso a notificações para ver o nome da música.");
            return;
        }
        musicHint.setText("");
        if (mc == null) {
            trackView.setText("Nada tocando agora");
            return;
        }
        String title = "", artist = "";
        MediaMetadata md = mc.getMetadata();
        if (md != null) {
            title = nz(md.getString(MediaMetadata.METADATA_KEY_TITLE));
            artist = nz(md.getString(MediaMetadata.METADATA_KEY_ARTIST));
        }
        trackView.setText(title.isEmpty() ? Launcher.label(this, mc.getPackageName()) : title + (artist.isEmpty() ? "" : "\n" + artist));
        PlaybackState ps = mc.getPlaybackState();
        boolean playing = ps != null && ps.getState() == PlaybackState.STATE_PLAYING;
        playBtn.setText(playing ? "⏸" : "▶");
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private void media(int key) {
        MediaController mc = MediaListener.current(this);
        if (mc != null) {
            MediaController.TransportControls tc = mc.getTransportControls();
            PlaybackState ps = mc.getPlaybackState();
            switch (key) {
                case KeyEvent.KEYCODE_MEDIA_NEXT:
                    tc.skipToNext();
                    break;
                case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                    tc.skipToPrevious();
                    break;
                default:
                    if (ps != null && ps.getState() == PlaybackState.STATE_PLAYING) tc.pause();
                    else tc.play();
            }
        } else {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            long now = SystemClock.uptimeMillis();
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, key, 0));
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, key, 0));
        }
        ui.postDelayed(new Runnable() {
            public void run() {
                refreshMusic();
            }
        }, 600);
    }

    private void volume(int dir) {
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI);
    }

    private void openApp(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            Launcher.toast(this, Launcher.label(this, pkg) + " não está instalado");
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(i);
    }

    @Override
    public void onDestroy() {
        running = false;
        ui.removeCallbacksAndMessages(null);
        if (session != null) {
            try {
                if (currentUrl != null) store.putString("yt_last_url", currentUrl);
                if (web != null) web.releaseSession();
                session.close();
            } catch (Throwable ignored) {
            }
            session = null;
            web = null;
        }
        if (root != null) {
            try {
                wm.removeView(root);
            } catch (Throwable ignored) {
            }
            root = null;
        }
        store.event("Painel fechado");
        super.onDestroy();
    }
}
