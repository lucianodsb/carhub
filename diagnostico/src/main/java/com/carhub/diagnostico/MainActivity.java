package com.carhub.diagnostico;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityOptions;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.location.GnssStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {
    private static final int REQ_PERMS = 1;
    private static final int REQ_SAVE = 2;

    private static final int MODE_NORMAL = 0;
    private static final int MODE_ADJACENT = 1;
    private static final int MODE_BOUNDS = 2;
    private static final int MODE_FREEFORM = 3;

    private static final String YT = "com.google.android.youtube";
    private static final String WAZE = "com.waze";
    private static final String MAPS = "com.google.android.apps.maps";
    private static final String NETFLIX = "com.netflix.mediaclient";

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Map<String, TextView> answerViews = new HashMap<>();

    private Store store;
    private LinearLayout root;
    private TextView statusView, summaryView, mwView, gpsView, saveView, previewView;

    private volatile String autoText = null;
    private volatile String lastReport = null;

    private LocationManager lm;
    private LocationListener gpsListener;
    private Object gnssCallback;
    private long gpsStart;
    private int maxSatsUsed = 0;
    private int maxSatsSeen = 0;
    private volatile String satText = "";

    private final Runnable gpsTimeout = new Runnable() {
        @Override
        public void run() {
            if (!store.has("gps_first_fix")) store.event("GPS: nenhum fix em 2 minutos");
            stopGps();
            gpsView.setText(gpsView.getText() + "\n(teste encerrado após 2 minutos)");
            onDataChanged();
        }
    };

    // ------------------------------------------------------------------ ciclo de vida

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new Store(this);
        installCrashLogger();
        checkBootLaunch(getIntent());
        store.event("App aberto (multiWindow=" + isMw() + ")");
        buildUi();
        requestStartupPermissions();
        collect();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        checkBootLaunch(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isMw()) store.putBool("mw_seen", true);
        updateMw();
        if (lastReport != null) onDataChanged();
    }

    @Override
    protected void onPause() {
        super.onPause();
        onDataChanged();
    }

    @Override
    protected void onDestroy() {
        stopGps();
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onMultiWindowModeChanged(boolean isInMultiWindowMode) {
        super.onMultiWindowModeChanged(isInMultiWindowMode);
        store.event("Tela dividida mudou: " + (isInMultiWindowMode ? "ENTROU" : "saiu"));
        if (isInMultiWindowMode) store.putBool("mw_seen", true);
        updateMw();
        onDataChanged();
    }

    private void checkBootLaunch(Intent i) {
        if (i != null && i.getBooleanExtra("fromBoot", false)) {
            store.putString("opened_from_boot_at", Store.now());
            store.event("App ABRIU SOZINHO depois que a central ligou");
            i.removeExtra("fromBoot");
        }
    }

    private void installCrashLogger() {
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    StringWriter sw = new StringWriter();
                    e.printStackTrace(new PrintWriter(sw));
                    String trace = sw.toString();
                    if (trace.length() > 4000) trace = trace.substring(0, 4000);
                    store.eventNow("APP FECHOU POR ERRO: " + trace);
                } catch (Throwable ignored) {
                }
                if (prev != null) prev.uncaughtException(t, e);
            }
        });
    }

    // ------------------------------------------------------------------ interface

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView text(String s, float sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(4), 0, dp(4));
        root.addView(t);
        return t;
    }

    private void divider() {
        View v = new View(this);
        v.setBackgroundColor(Color.GRAY);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.setMargins(0, dp(18), 0, dp(10));
        root.addView(v, lp);
    }

    private LinearLayout row() {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        hs.addView(r);
        root.addView(hs);
        return r;
    }

    private Button button(LinearLayout parent, String label, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setOnClickListener(l);
        parent.addView(b);
        return b;
    }

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(16), dp(20), dp(60));
        sv.addView(root);
        setContentView(sv);

        text("CarHub · Diagnóstico da Central", 26, true);
        statusView = text("Coletando informações do sistema...", 16, false);
        summaryView = text("", 16, false);
        mwView = text("", 16, true);
        updateMw();

        text("Faça os testes na ordem. Em cada um: toque no botão de ação, veja o que acontece, "
                + "volte para este app (botão voltar ou apps recentes) e marque o resultado. "
                + "Se quiser, escreva uma observação antes de marcar. Tudo é salvo sozinho.", 16, false);

        test("split_adjacent_self",
                "Toque no botão. O ideal: a tela se divide, com este app de um lado e o YouTube do outro. "
                        + "Se o YouTube abrir em tela cheia, volte e marque \"Não funcionou\".",
                new String[]{"Abrir YouTube ao lado"},
                new Runnable[]{new Runnable() {
                    public void run() {
                        launch(YT, MODE_ADJACENT);
                    }
                }});

        test("split_manual",
                "Abra a tela de apps recentes (botão quadrado/multitarefa). Procure um jeito de dividir a tela: "
                        + "segurar o ícone no topo do cartão do app, segurar o botão de recentes, ou arrastar o cartão para o lado. "
                        + "Coloque ESTE app numa metade e qualquer outro app na outra. "
                        + "A linha \"Tela dividida detectada\" lá em cima muda sozinha.",
                null, null);

        test("split_adjacent_map",
                "Só funciona com este app JÁ em tela dividida (teste 2). Toque num botão: o app deve abrir na outra metade.",
                new String[]{"Waze ao lado", "Google Maps ao lado", "YouTube ao lado"},
                new Runnable[]{
                        new Runnable() {
                            public void run() {
                                launch(WAZE, MODE_ADJACENT);
                            }
                        },
                        new Runnable() {
                            public void run() {
                                launch(MAPS, MODE_ADJACENT);
                            }
                        },
                        new Runnable() {
                            public void run() {
                                launch(YT, MODE_ADJACENT);
                            }
                        }});

        test("split_accessibility",
                "É o jeito que um launcher usaria para dividir a tela sozinho. "
                        + "1) Toque em \"Ativar serviço\" e ligue \"CarHub Diagnóstico (tela dividida)\" na lista. "
                        + "2) Volte aqui e toque em \"Dividir + YouTube\": este app deve ir para uma metade e o YouTube abrir na outra.",
                new String[]{"Ativar serviço", "Dividir + YouTube", "Dividir + Waze"},
                new Runnable[]{
                        new Runnable() {
                            public void run() {
                                openAccessibilitySettings();
                            }
                        },
                        new Runnable() {
                            public void run() {
                                splitThen(YT);
                            }
                        },
                        new Runnable() {
                            public void run() {
                                splitThen(WAZE);
                            }
                        }});

        test("freeform_bounds",
                "Tenta abrir o YouTube numa janela ocupando só a metade esquerda da tela, sem tela dividida.",
                new String[]{"Abrir YouTube em janela"},
                new Runnable[]{new Runnable() {
                    public void run() {
                        launch(YT, MODE_BOUNDS);
                    }
                }});

        test("freeform_forced",
                "Mesma coisa, forçando o modo de janelas livres (recurso escondido do Android; pode não ter efeito).",
                new String[]{"Abrir em janela (forçado)"},
                new Runnable[]{new Runnable() {
                    public void run() {
                        launch(YT, MODE_FREEFORM);
                    }
                }});

        test("yt_embed",
                "Abre um player do YouTube dentro deste app, como o app final faria. "
                        + "Veja se o vídeo toca, se tem som e se fica fluido. Teste também a tela cheia.",
                new String[]{"Abrir player embutido"},
                new Runnable[]{new Runnable() {
                    public void run() {
                        openWeb("embed");
                    }
                }});

        test("yt_site",
                "Abre o site m.youtube.com dentro deste app. Tente buscar e tocar um vídeo qualquer.",
                new String[]{"Abrir site do YouTube"},
                new Runnable[]{new Runnable() {
                    public void run() {
                        openWeb("site");
                    }
                }});

        test("yt_app",
                "Abra o app do YouTube e toque um vídeo em 1080p (engrenagem > Qualidade). "
                        + "Anote se trava, se a central esquenta ou se fica fluido.",
                new String[]{"Abrir YouTube"},
                new Runnable[]{new Runnable() {
                    public void run() {
                        launch(YT, MODE_NORMAL);
                    }
                }});

        test("netflix",
                "Se a Netflix estiver instalada, abra e toque qualquer título. "
                        + "Anote se apareceu erro e se a imagem parece HD ou borrada.",
                new String[]{"Abrir Netflix"},
                new Runnable[]{new Runnable() {
                    public void run() {
                        launch(NETFLIX, MODE_NORMAL);
                    }
                }});

        test("gps",
                "Funciona melhor com o carro fora da garagem. Toque em iniciar e espere até 2 minutos.",
                new String[]{"Iniciar teste de GPS", "Parar"},
                new Runnable[]{
                        new Runnable() {
                            public void run() {
                                startGps();
                            }
                        },
                        new Runnable() {
                            public void run() {
                                stopGps();
                                gpsView.setText(gpsView.getText() + "\n(parado)");
                            }
                        }});
        gpsView = text("GPS: parado", 15, false);

        test("boot",
                "Toque em \"Ativar\", desligue o carro, espere uns 2 minutos e ligue de novo. "
                        + "Se este app não abrir sozinho, abra pelo ícone e marque o resultado. "
                        + "O log mostra se a central reiniciou de verdade ou só \"dormiu\" (isso é importante).",
                new String[]{"Ativar abertura ao ligar", "Desativar"},
                new Runnable[]{
                        new Runnable() {
                            public void run() {
                                store.putBool("boot_test", true);
                                toast("Ativado. Agora desligue e ligue o carro.");
                            }
                        },
                        new Runnable() {
                            public void run() {
                                store.putBool("boot_test", false);
                                toast("Desativado");
                            }
                        }});

        divider();
        text("Salvar o resultado", 22, true);
        text("O log é salvo automaticamente a cada resposta (caminhos abaixo). "
                + "Para levar no pendrive: com o pendrive conectado, toque em \"Salvar no pendrive\" e escolha o pendrive. "
                + "Ou use \"Compartilhar\" para mandar pelo WhatsApp/e-mail.", 16, false);
        LinearLayout r = row();
        button(r, "Salvar no pendrive / escolher local", new View.OnClickListener() {
            public void onClick(View v) {
                saveAs();
            }
        });
        button(r, "Compartilhar", new View.OnClickListener() {
            public void onClick(View v) {
                share();
            }
        });
        button(r, "Copiar", new View.OnClickListener() {
            public void onClick(View v) {
                copy();
            }
        });
        button(r, "Coletar de novo", new View.OnClickListener() {
            public void onClick(View v) {
                collect();
            }
        });
        button(r, "Apagar respostas", new View.OnClickListener() {
            public void onClick(View v) {
                store.clearAll();
                for (String[] t : Diag.TESTS) refreshAnswer(t[0]);
                store.event("Respostas apagadas pelo usuário");
                onDataChanged();
            }
        });
        saveView = text("", 14, false);

        divider();
        text("Prévia do log", 20, true);
        previewView = text("", 12, false);
        previewView.setTypeface(Typeface.MONOSPACE);
    }

    private void test(final String key, String instructions, final String[] labels, final Runnable[] actions) {
        divider();
        text(Diag.testTitle(key), 20, true);
        text(instructions, 16, false);
        if (labels != null) {
            LinearLayout r = row();
            for (int i = 0; i < labels.length; i++) {
                final String label = labels[i];
                final Runnable action = actions[i];
                button(r, label, new View.OnClickListener() {
                    public void onClick(View v) {
                        store.event("Ação [" + key + "] " + label);
                        try {
                            action.run();
                        } catch (Throwable t) {
                            store.event("ERRO em [" + key + "] " + label + ": " + t);
                            toast("Erro: " + t.getMessage());
                        }
                        onDataChanged();
                    }
                });
            }
        }
        final EditText note = new EditText(this);
        note.setHint("Observação (opcional)");
        note.setText(store.note(key));
        root.addView(note);

        LinearLayout r2 = row();
        for (final String ans : new String[]{"Funcionou", "Parcial", "Não funcionou", "Não se aplica"}) {
            button(r2, ans, new View.OnClickListener() {
                public void onClick(View v) {
                    store.answer(key, ans, note.getText().toString());
                    refreshAnswer(key);
                    onDataChanged();
                }
            });
        }
        TextView a = text("", 15, false);
        answerViews.put(key, a);
        refreshAnswer(key);
    }

    private void refreshAnswer(String key) {
        TextView tv = answerViews.get(key);
        if (tv == null) return;
        String a = store.answer(key);
        tv.setText(a == null ? "Resultado: (ainda não marcado)" : "Resultado: " + a);
    }

    private boolean isMw() {
        return Build.VERSION.SDK_INT >= 24 && isInMultiWindowMode();
    }

    private void updateMw() {
        if (mwView == null) return;
        mwView.setText("Tela dividida detectada agora: " + (isMw() ? "SIM" : "não")
                + "   |   já detectada alguma vez: " + (store.getBool("mw_seen") ? "SIM" : "não"));
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    // ------------------------------------------------------------------ ações dos testes

    private void launch(String pkg, int mode) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            toast(pkg + " não está instalado");
            store.event("Não instalado: " + pkg);
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Bundle opts = null;
        if (mode == MODE_ADJACENT) {
            if (Build.VERSION.SDK_INT >= 24) {
                i.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT);
            } else {
                store.event("LAUNCH_ADJACENT indisponível (Android anterior ao 7)");
            }
        }
        if ((mode == MODE_BOUNDS || mode == MODE_FREEFORM) && Build.VERSION.SDK_INT >= 24) {
            DisplayMetrics m = new DisplayMetrics();
            getWindowManager().getDefaultDisplay().getRealMetrics(m);
            ActivityOptions o = ActivityOptions.makeBasic();
            o.setLaunchBounds(new Rect(0, 0, m.widthPixels / 2, m.heightPixels));
            if (mode == MODE_FREEFORM) {
                try {
                    Method mm = ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class);
                    mm.invoke(o, 5); // WINDOWING_MODE_FREEFORM
                    store.event("setLaunchWindowingMode(FREEFORM) aceito pelo sistema");
                } catch (Throwable t) {
                    store.event("setLaunchWindowingMode recusado: " + t);
                }
            }
            opts = o.toBundle();
        }
        startActivity(i, opts);
        store.event("Iniciado " + pkg + " (modo " + modeName(mode) + "), este app em tela dividida=" + isMw());
        ui.postDelayed(new Runnable() {
            public void run() {
                updateMw();
            }
        }, 1500);
    }

    private String modeName(int mode) {
        switch (mode) {
            case MODE_ADJACENT:
                return "ao lado";
            case MODE_BOUNDS:
                return "janela";
            case MODE_FREEFORM:
                return "janela forçada";
            default:
                return "normal";
        }
    }

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (Throwable t) {
            toast("Não achei a tela de acessibilidade nesta central");
            store.event("Tela de acessibilidade indisponível: " + t);
        }
    }

    private void splitThen(final String pkg) {
        if (Build.VERSION.SDK_INT < 24) {
            toast("Precisa de Android 7 ou superior");
            store.event("Tela dividida por acessibilidade: Android antigo demais");
            return;
        }
        if (!SplitService.isOn()) {
            toast("Ative o serviço primeiro (botão \"Ativar serviço\")");
            store.event("Serviço de acessibilidade não está ativo");
            return;
        }
        boolean ok = SplitService.toggleSplit();
        store.event("Pedido de tela dividida via acessibilidade retornou " + ok);
        ui.postDelayed(new Runnable() {
            public void run() {
                store.event("1,5 s depois do pedido: este app em tela dividida=" + isMw());
                launch(pkg, MODE_ADJACENT);
            }
        }, 1500);
    }

    private void openWeb(String mode) {
        startActivity(new Intent(this, WebTestActivity.class).putExtra("mode", mode));
    }

    // ------------------------------------------------------------------ GPS

    private void startGps() {
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_PERMS);
            toast("Permita a localização e toque em iniciar de novo");
            return;
        }
        lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) {
            gpsView.setText("GPS: esta central não tem serviço de localização");
            store.event("GPS: sem LocationManager");
            return;
        }
        stopGps();
        gpsStart = SystemClock.elapsedRealtime();
        maxSatsUsed = 0;
        maxSatsSeen = 0;
        satText = "";
        boolean enabled = false;
        try {
            enabled = lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
        } catch (Throwable ignored) {
        }
        store.event("GPS iniciado; GPS ligado nas configurações=" + enabled);

        gpsListener = new LocationListener() {
            @Override
            public void onLocationChanged(Location l) {
                long secs = (SystemClock.elapsedRealtime() - gpsStart) / 1000;
                String s = String.format(Locale.US, "fix após %ds | precisão %.0f m | velocidade %.1f km/h (tem velocidade=%b)",
                        secs, l.getAccuracy(), l.getSpeed() * 3.6f, l.hasSpeed());
                if (!store.has("gps_first_fix")) {
                    store.putString("gps_first_fix", secs + " s, precisão " + Math.round(l.getAccuracy()) + " m");
                    store.event("GPS primeiro fix em " + secs + " s");
                }
                store.putString("gps_last", s + satText);
                gpsView.setText("GPS: " + s + satText);
            }

            @Override
            public void onStatusChanged(String provider, int status, Bundle extras) {
            }

            @Override
            public void onProviderEnabled(String provider) {
            }

            @Override
            public void onProviderDisabled(String provider) {
                gpsView.setText("GPS: desligado nas configurações da central");
            }
        };
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, gpsListener, Looper.getMainLooper());
        } catch (Throwable t) {
            store.event("GPS erro ao iniciar: " + t);
            gpsView.setText("GPS: erro " + t.getMessage());
            return;
        }
        if (Build.VERSION.SDK_INT >= 24) registerGnss();
        gpsView.setText("GPS: procurando satélites...");
        ui.postDelayed(gpsTimeout, 120000);
    }

    @SuppressWarnings("deprecation")
    private void registerGnss() {
        try {
            GnssStatus.Callback cb = new GnssStatus.Callback() {
                @Override
                public void onSatelliteStatusChanged(GnssStatus status) {
                    int used = 0;
                    int total = status.getSatelliteCount();
                    for (int i = 0; i < total; i++) if (status.usedInFix(i)) used++;
                    if (used > maxSatsUsed) maxSatsUsed = used;
                    if (total > maxSatsSeen) maxSatsSeen = total;
                    satText = " | satélites " + used + " usados / " + total + " vistos";
                    store.putString("gps_sats", maxSatsUsed + " usados / " + maxSatsSeen + " vistos");
                    if (!store.has("gps_first_fix")) gpsView.setText("GPS: procurando..." + satText);
                }
            };
            lm.registerGnssStatusCallback(cb);
            gnssCallback = cb;
        } catch (Throwable t) {
            store.event("GPS: status de satélites indisponível: " + t);
        }
    }

    private void stopGps() {
        ui.removeCallbacks(gpsTimeout);
        if (lm != null && gpsListener != null) {
            try {
                lm.removeUpdates(gpsListener);
            } catch (Throwable ignored) {
            }
            store.event("GPS parado");
        }
        gpsListener = null;
        if (lm != null && gnssCallback != null && Build.VERSION.SDK_INT >= 24) {
            try {
                lm.unregisterGnssStatusCallback((GnssStatus.Callback) gnssCallback);
            } catch (Throwable ignored) {
            }
        }
        gnssCallback = null;
    }

    // ------------------------------------------------------------------ coleta e log

    private void requestStartupPermissions() {
        if (Build.VERSION.SDK_INT >= 23) {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_PERMS);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        StringBuilder sb = new StringBuilder("Permissões: ");
        for (int i = 0; i < permissions.length && i < grantResults.length; i++) {
            String p = permissions[i];
            sb.append(p.substring(p.lastIndexOf('.') + 1)).append('=')
                    .append(grantResults[i] == PackageManager.PERMISSION_GRANTED ? "ok" : "NEGADA").append(' ');
        }
        store.event(sb.toString());
        onDataChanged();
    }

    private void collect() {
        statusView.setText("Coletando informações do sistema... (pode levar uns segundos)");
        final Context c = getApplicationContext();
        new Thread(new Runnable() {
            public void run() {
                final String a = Diag.collectAuto(c);
                final String sum = Diag.summary(c);
                autoText = a;
                ui.post(new Runnable() {
                    public void run() {
                        statusView.setText("Coleta automática concluída em " + Store.now());
                        summaryView.setText(sum);
                        onDataChanged();
                    }
                });
            }
        }).start();
    }

    private void onDataChanged() {
        if (store == null) return;
        final Context c = getApplicationContext();
        new Thread(new Runnable() {
            public void run() {
                final String full = Diag.fullReport(c, autoText, store);
                lastReport = full;
                final List<String> saved = Saver.autoSave(c, full);
                ui.post(new Runnable() {
                    public void run() {
                        if (saveView != null) {
                            StringBuilder sb = new StringBuilder();
                            if (saved.isEmpty()) sb.append("Não consegui salvar automaticamente. Use \"Salvar no pendrive\" ou \"Compartilhar\".");
                            else sb.append("Salvo automaticamente em:\n");
                            for (String s : saved) sb.append("• ").append(s).append('\n');
                            saveView.setText(sb.toString());
                        }
                        if (previewView != null) {
                            previewView.setText(full.length() > 6000
                                    ? full.substring(0, 6000) + "\n\n... (continua no arquivo salvo)"
                                    : full);
                        }
                    }
                });
            }
        }).start();
    }

    private String report() {
        String r = lastReport;
        if (r == null) r = Diag.fullReport(getApplicationContext(), autoText, store);
        return r;
    }

    private void saveAs() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TITLE, Saver.FILE_NAME);
        try {
            startActivityForResult(i, REQ_SAVE);
        } catch (Throwable t) {
            toast("Esta central não tem o seletor de arquivos. Use o arquivo salvo automaticamente ou Compartilhar.");
            store.event("Seletor de arquivos indisponível: " + t);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_SAVE || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        final String text = report();
        new Thread(new Runnable() {
            public void run() {
                String msg;
                try {
                    OutputStream os = getContentResolver().openOutputStream(uri);
                    if (os == null) throw new IllegalStateException("sem acesso ao arquivo");
                    Saver.writeTo(os, text);
                    msg = "Salvo! Pode tirar o pendrive.";
                    store.event("Log salvo pelo seletor em " + uri);
                } catch (Throwable t) {
                    msg = "Erro ao salvar: " + t.getMessage();
                    store.event("Erro ao salvar pelo seletor: " + t);
                }
                final String m = msg;
                ui.post(new Runnable() {
                    public void run() {
                        toast(m);
                    }
                });
            }
        }).start();
    }

    private void share() {
        String text = report();
        if (text.length() > 60000) text = text.substring(0, 60000) + "\n... (cortado; o arquivo completo está salvo na central)";
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_SUBJECT, "Diagnóstico da central multimídia");
        i.putExtra(Intent.EXTRA_TEXT, text);
        try {
            startActivity(Intent.createChooser(i, "Compartilhar log"));
        } catch (Throwable t) {
            toast("Nenhum app para compartilhar nesta central");
        }
    }

    private void copy() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("diagnostico", report()));
            toast("Log copiado");
        } catch (Throwable t) {
            toast("Não consegui copiar: " + t.getMessage());
        }
    }
}
