package com.carhub.app;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.Map;

/** Fase 0: responde o que o diagnóstico deixou em aberto, usando o próprio launcher. */
public class TestsActivity extends Activity {
    private static final int REQ_SAVE = 7;
    private Store store;
    private LinearLayout list;
    private TextView statusView;
    private final Map<String, TextView> results = new HashMap<>();

    private static final String[][] TESTS = {
            {"a", "a) Dividir a tela direto (API do sistema)",
                    "Toque em Testar. O YouTube deve abrir numa metade e o Google Maps na outra, sem você tocar em mais nada."},
            {"b", "b) Dividir a tela pela acessibilidade",
                    "1) Toque em Ligar serviço e ative \"CarHub (dividir tela)\". 2) Volte aqui e confira se o status diz conectado. "
                            + "3) Toque em Testar. Só marque depois de testar uma vez, desligar e ligar o carro, e testar de novo."},
            {"c", "c) Waze em tela dividida",
                    "Toque em Testar (YouTube + Waze). Se não dividir, tente também à mão: abra o Waze, segure o botão de recentes "
                            + "ou arraste o cartão do Waze para um lado. Marque se o Waze ficou numa metade."},
            {"d", "d) CarHub como tela inicial padrão",
                    "Toque em Definir padrão e escolha CarHub (se aparecer \"Sempre\", toque nele). Depois aperte o botão Home: "
                            + "deve aparecer o CarHub. Desligue o carro, espere uns minutos, ligue de novo e veja se volta no CarHub."},
            {"e", "e) Ao ligar o carro",
                    "Não precisa fazer nada além do teste d. Este teste registra sozinho se a central dormiu e acordou "
                            + "(veja Último acordar no status). Marque Funcionou se o CarHub apareceu quando você ligou o carro."},
            {"f", "f) Janelas livres (opções do desenvolvedor)",
                    "1) Toque em Opções do desenvolvedor e ligue \"Ativar janelas de forma livre\" e \"Forçar atividades a serem "
                            + "redimensionáveis\". 2) Reinicie a central (app Reiniciar). 3) Volte aqui: o status deve mostrar freeform=1. "
                            + "4) Toque em Testar: YouTube e Maps devem abrir como duas janelas lado a lado."},
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        list = Ui.col(this);
        int p = Ui.dp(this, 16);
        list.setPadding(p, p, p, p);
        sv.addView(list);
        setContentView(sv);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void build() {
        LinearLayout top = Ui.row(this);
        top.addView(Ui.button(this, "‹ Voltar", Ui.CARD, new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        }), Ui.wrap(this, 4));
        top.addView(Ui.text(this, "Testes da fase 0", 24, Ui.TEXT, true), Ui.wrap(this, 8));
        list.addView(top);

        statusView = Ui.text(this, "", 15, Ui.TEXT, false);
        statusView.setBackground(Ui.round(this, Ui.CARD, 12));
        int p = Ui.dp(this, 12);
        statusView.setPadding(p, p, p, p);
        list.addView(statusView, full(8));

        for (String[] t : TESTS) addTest(t[0], t[1], t[2]);

        list.addView(Ui.text(this, "Quando terminar: toque em Copiar log e cole no dontpad, como no diagnóstico.",
                17, Ui.AMBER, true), full(16));
        LinearLayout r = Ui.row(this);
        r.addView(Ui.button(this, "Copiar log", Ui.BLUE, new View.OnClickListener() {
            public void onClick(View v) {
                copyLog();
            }
        }), Ui.wrap(this, 4));
        r.addView(Ui.button(this, "Salvar em Download", Ui.CARD, new View.OnClickListener() {
            public void onClick(View v) {
                saveLog();
            }
        }), Ui.wrap(this, 4));
        r.addView(Ui.button(this, "Apagar log", Ui.RED, new View.OnClickListener() {
            public void onClick(View v) {
                store.putString("events", "");
                store.event("Log apagado");
                refresh();
            }
        }), Ui.wrap(this, 4));
        list.addView(r);
    }

    private LinearLayout.LayoutParams full(int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, topDp);
        return lp;
    }

    private void addTest(final String key, String title, String desc) {
        LinearLayout card = Ui.col(this);
        card.setBackground(Ui.round(this, Ui.CARD, 12));
        int p = Ui.dp(this, 14);
        card.setPadding(p, p, p, p);
        card.addView(Ui.text(this, title, 20, Ui.TEXT, true));
        card.addView(Ui.text(this, desc, 15, Ui.MUTED, false));

        LinearLayout actions = Ui.row(this);
        switch (key) {
            case "a":
                actions.addView(Ui.button(this, "Testar: YouTube + Maps", Ui.BLUE, new View.OnClickListener() {
                    public void onClick(View v) {
                        Launcher.startPair(TestsActivity.this, Launcher.YOUTUBE, Launcher.MAPS, Launcher.M_REFLECT);
                    }
                }), Ui.wrap(this, 4));
                break;
            case "b":
                actions.addView(Ui.button(this, "Ligar serviço", Ui.CARD, new View.OnClickListener() {
                    public void onClick(View v) {
                        open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                    }
                }), Ui.wrap(this, 4));
                actions.addView(Ui.button(this, "Testar: YouTube + Maps", Ui.BLUE, new View.OnClickListener() {
                    public void onClick(View v) {
                        Launcher.startPair(TestsActivity.this, Launcher.YOUTUBE, Launcher.MAPS, Launcher.M_ACCESS);
                    }
                }), Ui.wrap(this, 4));
                break;
            case "c":
                actions.addView(Ui.button(this, "Testar: YouTube + Waze", Ui.BLUE, new View.OnClickListener() {
                    public void onClick(View v) {
                        Launcher.startPair(TestsActivity.this, Launcher.YOUTUBE, Launcher.WAZE, Launcher.M_REFLECT);
                    }
                }), Ui.wrap(this, 4));
                actions.addView(Ui.button(this, "Abrir só o Waze", Ui.CARD, new View.OnClickListener() {
                    public void onClick(View v) {
                        Launcher.open(TestsActivity.this, Launcher.WAZE);
                    }
                }), Ui.wrap(this, 4));
                break;
            case "d":
                actions.addView(Ui.button(this, "Definir padrão", Ui.BLUE, new View.OnClickListener() {
                    public void onClick(View v) {
                        SettingsActivity.openHomeSettings(TestsActivity.this);
                    }
                }), Ui.wrap(this, 4));
                break;
            case "f":
                actions.addView(Ui.button(this, "Opções do desenvolvedor", Ui.CARD, new View.OnClickListener() {
                    public void onClick(View v) {
                        open(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
                    }
                }), Ui.wrap(this, 4));
                actions.addView(Ui.button(this, "Testar: YouTube + Maps em janelas", Ui.BLUE, new View.OnClickListener() {
                    public void onClick(View v) {
                        Launcher.startPair(TestsActivity.this, Launcher.YOUTUBE, Launcher.MAPS, Launcher.M_FREEFORM);
                    }
                }), Ui.wrap(this, 4));
                break;
            default:
                break;
        }
        if (actions.getChildCount() > 0) card.addView(actions);

        LinearLayout answers = Ui.row(this);
        String[] labels = {"Funcionou", "Parcial", "Não funcionou"};
        int[] colors = {Ui.GREEN, 0xFF8A6D00, Ui.RED};
        for (int i = 0; i < labels.length; i++) {
            final String value = labels[i];
            answers.addView(Ui.button(this, value, colors[i], new View.OnClickListener() {
                public void onClick(View v) {
                    answer(key, value);
                }
            }), Ui.wrap(this, 4));
        }
        TextView res = Ui.text(this, "", 15, Ui.AMBER, false);
        results.put(key, res);
        answers.addView(res, Ui.wrap(this, 8));
        card.addView(answers);
        list.addView(card, full(12));
    }

    private void answer(String key, String value) {
        store.answer(key, value, null);
        if ("Funcionou".equals(value)) {
            String m = null;
            if ("a".equals(key)) m = Launcher.M_REFLECT;
            if ("b".equals(key) && !Launcher.M_REFLECT.equals(store.getString("method"))) m = Launcher.M_ACCESS;
            if ("f".equals(key) && store.getString("method") == null) m = Launcher.M_FREEFORM;
            if (m != null) {
                store.putString("method", m);
                store.event("Método de divisão escolhido pelo teste: " + m);
                Launcher.toast(this, "O CarHub vai dividir a tela pelo método: " + Launcher.methodName(m));
            }
        }
        refresh();
    }

    private void open(Intent i) {
        try {
            startActivity(i);
        } catch (Throwable t) {
            Launcher.toast(this, "Esta central não tem essa tela");
            store.event("Tela indisponível: " + i.getAction() + " | " + t);
        }
    }

    private void refresh() {
        statusView.setText(status());
        for (Map.Entry<String, TextView> e : results.entrySet()) {
            String a = store.answer(e.getKey());
            e.getValue().setText(a == null ? "" : "Resultado: " + a);
        }
    }

    // ------------------------------------------------------------------ status e log

    private String defaultHome() {
        try {
            Intent h = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = getPackageManager().resolveActivity(h, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri == null || ri.activityInfo == null) return "(nenhum)";
            String pkg = ri.activityInfo.packageName;
            if ("android".equals(pkg)) return "nenhum definido (o sistema pergunta)";
            return pkg + (pkg.equals(getPackageName()) ? "  (CarHub)" : "");
        } catch (Throwable t) {
            return "erro: " + t;
        }
    }

    private String global(String k) {
        try {
            String v = Settings.Global.getString(getContentResolver(), k);
            return v == null ? "(vazio)" : v;
        } catch (Throwable t) {
            return "?";
        }
    }

    private String status() {
        StringBuilder s = new StringBuilder();
        s.append("Tela inicial padrão: ").append(defaultHome()).append('\n');
        s.append("APIs do sistema liberadas: ").append(App.hiddenApiOk ? "sim" : "não " + App.hiddenApiInfo).append('\n');
        s.append("Acessibilidade: ligado nas configurações=")
                .append(SplitService.isEnabledInSettings(this) ? "sim" : "não")
                .append(", conectado agora=").append(SplitService.isConnected() ? "sim" : "não").append('\n');
        s.append("Janelas livres: freeform=").append(global("enable_freeform_support"))
                .append(", forçar redimensionável=").append(global("force_resizable_activities"))
                .append(", recurso do sistema=")
                .append(getPackageManager().hasSystemFeature("android.software.freeform_window_management") ? "sim" : "não")
                .append('\n');
        s.append("Firmware: multiwindow=").append(prop("persist.nwd.multi.window.enable"))
                .append(", bloqueados p/ dividir=").append(prop("sys.nwd.disable.multiwindow.pkg")).append('\n');
        s.append("WebView: ").append(webViewInfo()).append('\n');
        s.append("Sobrepor a outros apps: ").append(FloatService.canDraw(this) ? "liberado" : "não").append(" | acesso a notificações: ")
                .append(MediaListener.granted(this) ? "liberado" : "não").append('\n');
        s.append("Método de divisão em uso: ").append(Launcher.methodName(Launcher.method(this))).append('\n');
        s.append("Último acordar: ").append(nz(store.getString("last_wake")))
                .append("   |   Último boot: ").append(nz(store.getString("last_boot"))).append('\n');
        s.append("Tela inicial mostrada por último: ").append(nz(store.getString("last_home_shown")));
        return s.toString();
    }

    private static String prop(String k) {
        try {
            Class<?> c = Class.forName("android.os.SystemProperties");
            String v = (String) c.getMethod("get", String.class).invoke(null, k);
            return v == null || v.isEmpty() ? "(vazio)" : v;
        } catch (Throwable t) {
            return "?";
        }
    }

    private String webViewInfo() {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                android.content.pm.PackageInfo pi = android.webkit.WebView.getCurrentWebViewPackage();
                if (pi != null) return pi.packageName + " " + pi.versionName;
            }
        } catch (Throwable t) {
            return "erro: " + t;
        }
        return "?";
    }

    private static String nz(String v) {
        return v == null ? "(nada registrado)" : v;
    }

    private String report() {
        StringBuilder s = new StringBuilder();
        String ver = "?";
        try {
            ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
        }
        s.append("CARHUB LAUNCHER - LOG DA FASE 0\n");
        s.append("Gerado em: ").append(Store.now()).append("\n");
        s.append("Versão: ").append(ver).append(" | Android ").append(Build.VERSION.RELEASE)
                .append(" (API ").append(Build.VERSION.SDK_INT).append(") | ").append(Build.MODEL).append("\n\n");
        s.append("===== RESULTADOS =====\n");
        for (String[] t : TESTS) {
            String a = store.answer(t[0]);
            s.append(t[1]).append(": ").append(a == null ? "(não respondido)" : a).append('\n');
        }
        s.append("\n===== STATUS =====\n").append(status()).append("\n");
        s.append("App de vídeo: ").append(Launcher.videoPkg(this)).append(" | mapa: ").append(Launcher.mapPkg(this))
                .append(" | vídeo à esquerda: ").append(Launcher.videoLeft(this)).append("\n\n");
        s.append("===== HISTÓRICO =====\n").append(store.events());
        return s.toString();
    }

    private void copyLog() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("CarHub log", report()));
            Launcher.toast(this, "Log copiado. Abra o dontpad no Chrome e cole.");
        }
    }

    private void saveLog() {
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_SAVE);
            return;
        }
        try {
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "carhub_launcher_log.txt");
            FileOutputStream o = new FileOutputStream(f);
            o.write(report().getBytes("UTF-8"));
            o.close();
            Launcher.toast(this, "Salvo em " + f.getAbsolutePath());
        } catch (Throwable t) {
            Launcher.toast(this, "Não consegui salvar: " + t.getMessage());
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == REQ_SAVE && res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) saveLog();
    }
}
