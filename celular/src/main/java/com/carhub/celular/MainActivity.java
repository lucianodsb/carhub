package com.carhub.celular;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Tela do CarHub no celular: atalhos grandes, controles de música e ajustes. */
public class MainActivity extends Activity {
    public boolean lastMultiWindow;

    private final Handler h = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private TextView playing;
    private Button playBtn;

    private final Runnable tick = new Runnable() {
        public void run() {
            refreshMedia();
            h.postDelayed(this, 1500);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Store s = new Store(this);
        s.event("CarHub celular aberto | Android " + Build.VERSION.RELEASE + " | " + Build.MANUFACTURER + " " + Build.MODEL);
        if (!s.has("landscape") || s.getBool("landscape")) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        }
        if (Build.VERSION.SDK_INT >= 33 && !s.getBool("asked_notif")) {
            s.putBool("asked_notif", true);
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        lastMultiWindow = isInMultiWindowMode();
        build();
        BubbleService.startIfAllowed(this);
        h.removeCallbacks(tick);
        h.post(tick);
    }

    @Override
    protected void onPause() {
        h.removeCallbacks(tick);
        super.onPause();
    }

    @Override
    public void onMultiWindowModeChanged(boolean inMulti, Configuration c) {
        super.onMultiWindowModeChanged(inMulti, c);
        lastMultiWindow = inMulti;
        new Store(this).event("CarHub: tela dividida=" + inMulti);
    }

    // ------------------------------------------------------------------ tela

    private void build() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        root = Ui.col(this);
        int p = Ui.dp(this, 12);
        root.setPadding(p, p, p, p);
        sv.addView(root);
        setContentView(sv);

        // Atalhos principais.
        String map = Launcher.label(this, Launcher.mapPkg(this));
        LinearLayout r1 = Ui.row(this);
        r1.addView(big("▶  YouTube\n+ " + map, 0xFFC4302B, new View.OnClickListener() {
            public void onClick(View v) {
                Launcher.startPair(MainActivity.this, Launcher.YOUTUBE);
            }
        }), Ui.weight(this, 1, 6));
        r1.addView(big("▶  Netflix\n+ " + map, 0xFF8E0E12, new View.OnClickListener() {
            public void onClick(View v) {
                Launcher.startPair(MainActivity.this, Launcher.NETFLIX);
            }
        }), Ui.weight(this, 1, 6));
        r1.addView(big("♫  Spotify\n+ " + map, 0xFF1A8F47, new View.OnClickListener() {
            public void onClick(View v) {
                Launcher.startPair(MainActivity.this, Launcher.SPOTIFY);
            }
        }), Ui.weight(this, 1, 6));
        r1.addView(big("🗺  Só " + map + "\n+ controles", Ui.BLUE, new View.OnClickListener() {
            public void onClick(View v) {
                Launcher.mapOnly(MainActivity.this);
            }
        }), Ui.weight(this, 1, 6));
        root.addView(r1, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 130)));

        // Música.
        LinearLayout mc = Ui.row(this);
        mc.setBackground(Ui.round(this, Ui.CARD, 12));
        mc.setPadding(p, p / 2, p, p / 2);
        mc.addView(mediaBtn("⏮", KeyEvent.KEYCODE_MEDIA_PREVIOUS), Ui.wrap(this, 4));
        playBtn = mediaBtn("⏯", KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
        mc.addView(playBtn, Ui.wrap(this, 4));
        mc.addView(mediaBtn("⏭", KeyEvent.KEYCODE_MEDIA_NEXT), Ui.wrap(this, 4));
        playing = Ui.text(this, "", 16, Ui.TEXT, false);
        playing.setSingleLine(true);
        playing.setPadding(p, 0, 0, 0);
        mc.addView(playing, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        mlp.setMargins(Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10));
        root.addView(mc, mlp);
        refreshMedia();

        // Ajustes.
        final Store s = new Store(this);
        boolean waze = Launcher.WAZE.equals(Launcher.mapPkg(this));
        options("Mapa", new String[]{"Google Maps", "Waze"}, waze ? 1 : 0, new Pick() {
            public void pick(int i) {
                s.putString("map_pkg", i == 1 ? Launcher.WAZE : Launcher.MAPS);
            }
        });
        options("Vídeo/música fica", new String[]{"À esquerda", "À direita"}, Launcher.mediaLeft(this) ? 0 : 1, new Pick() {
            public void pick(int i) {
                s.putBool("media_left", i == 0);
            }
        });
        boolean win = Launcher.MODE_WINDOWS.equals(Launcher.mode(this));
        options("Como abrir", new String[]{"Tela dividida", "Janelas (teste)"}, win ? 1 : 0, new Pick() {
            public void pick(int i) {
                s.putString("mode", i == 1 ? Launcher.MODE_WINDOWS : Launcher.MODE_SPLIT);
            }
        });
        final String[] ratios = {"0.3", "0.4", "0.5", "0.6", "0.7"};
        int ri = 2;
        String cur = String.valueOf(Launcher.ratio(this));
        for (int i = 0; i < ratios.length; i++) if (ratios[i].equals(cur)) ri = i;
        options("Tamanho do vídeo (modo Janelas)", new String[]{"30%", "40%", "50%", "60%", "70%"}, ri, new Pick() {
            public void pick(int i) {
                s.putString("ratio", ratios[i]);
            }
        });
        root.addView(Ui.text(this, "Na tela dividida, a proporção se ajusta arrastando a barrinha do meio.",
                14, Ui.MUTED, false), Ui.wrap(this, 6));
        boolean land = !s.has("landscape") || s.getBool("landscape");
        options("Tela do CarHub", new String[]{"Sempre deitada", "Seguir o celular"}, land ? 0 : 1, new Pick() {
            public void pick(int i) {
                s.putBool("landscape", i == 0);
                setRequestedOrientation(i == 0 ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                        : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            }
        });

        // Permissões.
        root.addView(Ui.text(this, "Permissões", 18, Ui.TEXT, true), Ui.wrap(this, 6));
        perm(BubbleService.canDraw(this), "Botão flutuante (controles por cima do mapa)", new View.OnClickListener() {
            public void onClick(View v) {
                startSafe(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            }
        });
        perm(MediaListener.granted(this), "Ver o que está tocando (nome da música)", new View.OnClickListener() {
            public void onClick(View v) {
                startSafe(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
            }
        });
        perm(SplitService.isEnabledInSettings(this), "Plano B da tela dividida (acessibilidade, só se o normal falhar)",
                new View.OnClickListener() {
                    public void onClick(View v) {
                        startSafe(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                    }
                });

        LinearLayout r3 = Ui.row(this);
        r3.addView(Ui.button(this, "Copiar log", Ui.CARD, new View.OnClickListener() {
            public void onClick(View v) {
                copyLog();
            }
        }), Ui.wrap(this, 6));
        final boolean off = s.has("bubble_off") && s.getBool("bubble_off");
        r3.addView(Ui.button(this, off ? "Mostrar botão flutuante" : "Esconder botão flutuante", Ui.CARD,
                new View.OnClickListener() {
                    public void onClick(View v) {
                        s.putBool("bubble_off", !off);
                        if (off) BubbleService.startIfAllowed(MainActivity.this);
                        else BubbleService.stop(MainActivity.this);
                        build();
                    }
                }), Ui.wrap(this, 6));
        root.addView(r3);
        root.addView(Ui.text(this, "CarHub celular v" + version(), 12, Ui.MUTED, false), Ui.wrap(this, 6));
    }

    private interface Pick {
        void pick(int i);
    }

    private void options(String title, final String[] names, int selected, final Pick pick) {
        LinearLayout r = Ui.row(this);
        TextView t = Ui.text(this, title, 16, Ui.TEXT, false);
        r.addView(t, new LinearLayout.LayoutParams(Ui.dp(this, 200), LinearLayout.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            r.addView(Ui.button(this, names[i], i == selected ? Ui.BLUE : Ui.CARD, new View.OnClickListener() {
                public void onClick(View v) {
                    pick.pick(idx);
                    build();
                }
            }), Ui.wrap(this, 4));
        }
        root.addView(r);
    }

    private void perm(boolean ok, String name, View.OnClickListener l) {
        LinearLayout r = Ui.row(this);
        TextView t = Ui.text(this, (ok ? "✓  " : "✗  ") + name, 16, ok ? 0xFF7BD88F : Ui.AMBER, false);
        r.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        if (!ok) r.addView(Ui.button(this, "Liberar", Ui.BLUE, l), Ui.wrap(this, 4));
        root.addView(r);
    }

    private Button big(String s, int color, View.OnClickListener l) {
        Button b = Ui.button(this, s, color, l);
        b.setTextSize(22);
        b.setGravity(Gravity.CENTER);
        return b;
    }

    private Button mediaBtn(String s, final int key) {
        Button b = Ui.button(this, s, Ui.BLUE, new View.OnClickListener() {
            public void onClick(View v) {
                Launcher.media(MainActivity.this, key);
                h.postDelayed(new Runnable() {
                    public void run() {
                        refreshMedia();
                    }
                }, 500);
            }
        });
        b.setTextSize(26);
        b.setMinWidth(Ui.dp(this, 80));
        return b;
    }

    private void refreshMedia() {
        if (playing == null) return;
        String np = Launcher.nowPlaying(this);
        if (np == null) {
            np = MediaListener.granted(this) ? "Nada tocando" : "Controles de música (libere \"Ver o que está tocando\" para ver o nome)";
        }
        playing.setText(np);
        if (playBtn != null) playBtn.setText(Launcher.isPlaying(this) ? "⏸" : "▶");
    }

    private void startSafe(Intent i) {
        try {
            startActivity(i);
        } catch (Throwable t) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Throwable ignored) {
            }
        }
    }

    private void copyLog() {
        Store s = new Store(this);
        String log = "CarHub celular v" + version() + " | " + Build.MANUFACTURER + " " + Build.MODEL
                + " | Android " + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")\n"
                + "Sobreposição=" + BubbleService.canDraw(this) + " | Música=" + MediaListener.granted(this)
                + " | Acessibilidade=" + SplitService.isEnabledInSettings(this) + "/" + SplitService.isConnected() + "\n\n"
                + s.events();
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("CarHub log", log));
        Launcher.toast(this, "Log copiado. Cole no dontpad ou aqui na conversa.");
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }
}
