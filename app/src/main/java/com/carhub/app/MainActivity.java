package com.carhub.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/** Tela inicial do CarHub: perfis grandes de vídeo + mapa. */
public class MainActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout grid;
    private TextView status, net;
    private LinearLayout banner;
    private Store store;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        store.event("Tela inicial criada | bloqueados p/ dividir: " + prop("sys.nwd.disable.multiwindow.pkg"));
        build();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Botão Home apertado com o CarHub já aberto.
        store.event("Tela inicial chamada de novo (Home)");
    }

    @Override
    protected void onResume() {
        super.onResume();
        store.putString("last_home_shown", Store.now());
        refresh();
        FloatService.startIfAllowed(this);
        if (isInMultiWindowMode()) Launcher.completePending(this);
    }

    @Override
    public void onMultiWindowModeChanged(boolean inMw, Configuration c) {
        super.onMultiWindowModeChanged(inMw, c);
        store.event("Tela inicial: tela dividida " + (inMw ? "ENTROU" : "saiu"));
        refresh();
        if (inMw) Launcher.completePending(this);
    }

    @Override
    public void onBackPressed() {
        // Launcher não fecha com o botão voltar.
    }

    private void build() {
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.BG);
        int p = Ui.dp(this, 16);
        root.setPadding(p, p, p, p);

        // Barra de cima: relógio, rede, testes e configurações.
        LinearLayout top = Ui.row(this);
        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("HH:mm");
        clock.setTextSize(34);
        clock.setTextColor(Ui.TEXT);
        top.addView(clock, Ui.wrap(this, 4));
        net = Ui.text(this, "", 16, Ui.MUTED, false);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        np.leftMargin = Ui.dp(this, 16);
        top.addView(net, np);
        top.addView(Ui.button(this, "Testes", Ui.CARD, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, TestsActivity.class));
            }
        }), Ui.wrap(this, 4));
        top.addView(Ui.button(this, "Configurações", Ui.CARD, new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        }), Ui.wrap(this, 4));
        root.addView(top);

        banner = Ui.col(this);
        root.addView(banner, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        grid = Ui.col(this);
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        status = Ui.text(this, "", 14, Ui.MUTED, false);
        status.setGravity(Gravity.CENTER);
        root.addView(status, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(root);
    }

    private void refresh() {
        final String video = Launcher.videoPkg(this);
        final String map = Launcher.mapPkg(this);
        String vName = Launcher.label(this, video);
        String mName = Launcher.label(this, map);

        grid.removeAllViews();
        LinearLayout r1 = Ui.row(this);
        LinearLayout r2 = Ui.row(this);
        grid.addView(r1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        grid.addView(r2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        r1.addView(tile("YouTube + Mapa", "YouTube no painel por cima do " + mName, 0xFFB3261E,
                new String[]{Launcher.YOUTUBE, map}, new View.OnClickListener() {
                    public void onClick(View v) {
                        withPanel(map, PanelService.MODE_YOUTUBE);
                    }
                }), Ui.weight(this, 1.3f, 8));
        r1.addView(tile("Spotify + Mapa", "Controle de música por cima do " + mName, 0xFF1A7F3C,
                new String[]{"com.spotify.music", map}, new View.OnClickListener() {
                    public void onClick(View v) {
                        withPanel(map, PanelService.MODE_MUSIC);
                    }
                }), Ui.weight(this, 1.3f, 8));
        r1.addView(tile("Netflix + Mapa", "Tela dividida (Netflix e " + mName + ")", 0xFF5A1414,
                new String[]{Launcher.NETFLIX, map}, new View.OnClickListener() {
                    public void onClick(View v) {
                        Launcher.startPair(MainActivity.this, Launcher.NETFLIX, map);
                    }
                }), Ui.weight(this, 1, 8));

        r2.addView(tile("Só mapa", mName, 0xFF1F6B45, new String[]{map}, new View.OnClickListener() {
            public void onClick(View v) {
                Launcher.open(MainActivity.this, map);
            }
        }), Ui.weight(this, 1.3f, 8));
        r2.addView(tile("Todos os apps", "Abrir qualquer app", Ui.CARD, new String[0], new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, AppsActivity.class));
            }
        }), Ui.weight(this, 1.3f, 8));
        final String other = Launcher.MAPS.equals(map) ? Launcher.WAZE : Launcher.MAPS;
        r2.addView(tile("Trocar mapa", "Usar " + Launcher.label(this, other), Ui.CARD, new String[]{other},
                new View.OnClickListener() {
                    public void onClick(View v) {
                        store.putString("map_pkg", other);
                        store.event("Mapa trocado para " + other);
                        refresh();
                    }
                }), Ui.weight(this, 1, 8));

        renderBanner();
        status.setText("CarHub v" + version() + "   ·   Netflix: tela dividida "
                + Launcher.methodName(Launcher.method(this)));
        net.setText(network());
    }

    /** Mapa em tela cheia e o painel do CarHub por cima. */
    private void withPanel(final String map, final String mode) {
        if (!FloatService.canDraw(this)) {
            Launcher.toast(this, "Primeiro toque em \"Ativar\" na faixa amarela e libere \"Sobrepor a outros apps\".");
            return;
        }
        store.event("Perfil painel: " + mode + " + " + map);
        // Abre o painel enquanto o CarHub ainda está na frente; o mapa vem logo depois, por baixo.
        PanelService.show(this, mode);
        ui.postDelayed(new Runnable() {
            public void run() {
                Launcher.open(MainActivity.this, map);
            }
        }, 400);
    }

    private void renderBanner() {
        banner.removeAllViews();
        final String crash = store.getString("last_crash");
        if (crash != null) {
            addBanner("O CarHub teve um erro. Tire uma foto desta faixa e mande: " + crash.substring(0, Math.min(crash.length(), 400)),
                    "Ok", new View.OnClickListener() {
                        public void onClick(View v) {
                            store.putString("last_crash", null);
                            refresh();
                        }
                    });
        }
        if (isInMultiWindowMode()) {
            addBanner("A tela está dividida. Se um lado ficou preto (por exemplo depois de uma chamada), arraste a "
                            + "barrinha do meio até a borda da tela, ou segure o botão de recentes, para voltar à tela cheia. "
                            + "Os botões daqui tentam abrir os apps no lado vazio.",
                    "Sair da divisão", new View.OnClickListener() {
                        public void onClick(View v) {
                            if (SplitService.isConnected()) {
                                boolean ok = SplitService.toggleSplit();
                                store.event("Sair da divisão via acessibilidade: " + ok);
                            } else {
                                Launcher.toast(MainActivity.this, "Arraste a barrinha do meio até a borda, ou segure o "
                                        + "botão de recentes. (Com o serviço de acessibilidade do CarHub ligado, este botão faz isso sozinho.)");
                            }
                        }
                    });
        }
        if (FloatService.enabled(this) && !FloatService.canDraw(this)) {
            addBanner("Toque em Ativar e libere \"Sobrepor a outros apps\": é o que permite o painel do YouTube/música "
                            + "por cima do mapa e o botão flutuante de voltar ao CarHub.",
                    "Ativar", new View.OnClickListener() {
                        public void onClick(View v) {
                            try {
                                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        android.net.Uri.parse("package:" + getPackageName())));
                            } catch (Throwable t) {
                                Launcher.toast(MainActivity.this, "Procure \"Sobrepor a outros apps\" nas configurações e libere o CarHub");
                            }
                        }
                    });
        }
    }

    private void addBanner(String msg, String action, View.OnClickListener l) {
        LinearLayout r = Ui.row(this);
        r.setBackground(Ui.round(this, 0xFF3A2E00, 12));
        int p = Ui.dp(this, 10);
        r.setPadding(p, p, p, p);
        r.addView(Ui.text(this, msg, 15, Ui.TEXT, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        r.addView(Ui.button(this, action, Ui.AMBER, l), Ui.wrap(this, 4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 6);
        banner.addView(r, lp);
    }

    private View tile(String title, String sub, int color, String[] icons, View.OnClickListener l) {
        LinearLayout t = Ui.col(this);
        t.setGravity(Gravity.CENTER);
        t.setBackground(Ui.round(this, color, 18));
        t.setClickable(true);
        t.setOnClickListener(l);
        if (icons.length > 0) {
            LinearLayout ir = Ui.row(this);
            ir.setGravity(Gravity.CENTER);
            for (String pkg : icons) {
                Drawable d = icon(pkg);
                if (d == null) continue;
                ImageView iv = new ImageView(this);
                iv.setImageDrawable(d);
                int s = Ui.dp(this, 56);
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(s, s);
                ip.setMargins(Ui.dp(this, 8), 0, Ui.dp(this, 8), Ui.dp(this, 10));
                ir.addView(iv, ip);
            }
            t.addView(ir);
        }
        TextView tt = Ui.text(this, title, 26, Ui.TEXT, true);
        tt.setGravity(Gravity.CENTER);
        t.addView(tt);
        TextView st = Ui.text(this, sub, 15, 0xCCFFFFFF, false);
        st.setGravity(Gravity.CENTER);
        t.addView(st);
        return t;
    }

    private static String prop(String k) {
        try {
            Class<?> c = Class.forName("android.os.SystemProperties");
            return (String) c.getMethod("get", String.class).invoke(null, k);
        } catch (Throwable t) {
            return "?";
        }
    }

    private Drawable icon(String pkg) {
        try {
            return getPackageManager().getApplicationIcon(pkg);
        } catch (Throwable t) {
            return null;
        }
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    private String network() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
            if (ni == null || !ni.isConnected()) return "Sem internet (ligue o hotspot do celular)";
            if (ni.getType() == ConnectivityManager.TYPE_WIFI) {
                WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                WifiInfo wi = wm == null ? null : wm.getConnectionInfo();
                String ssid = wi == null ? "" : wi.getSSID();
                if (ssid == null || ssid.contains("unknown")) ssid = "";
                return "Wi-Fi conectado " + ssid.replace("\"", "");
            }
            return "Internet: " + ni.getTypeName();
        } catch (Throwable t) {
            return "";
        }
    }
}
