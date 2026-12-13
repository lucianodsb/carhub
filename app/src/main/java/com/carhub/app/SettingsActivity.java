package com.carhub.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Escolhas do usuário: app de vídeo, app de mapa, lado, método de dividir e atalhos do sistema. */
public class SettingsActivity extends Activity {
    private LinearLayout list;
    private Store store;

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
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        list.removeAllViews();
        LinearLayout top = Ui.row(this);
        top.addView(Ui.button(this, "‹ Voltar", Ui.CARD, new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        }), Ui.wrap(this, 4));
        top.addView(Ui.text(this, "Configurações", 24, Ui.TEXT, true), Ui.wrap(this, 8));
        list.addView(top);

        item("App de vídeo", Launcher.label(this, Launcher.videoPkg(this)), "Trocar", new View.OnClickListener() {
            public void onClick(View v) {
                pickApp("video_pkg", "Escolha o app de vídeo");
            }
        });
        item("App de mapa", Launcher.label(this, Launcher.mapPkg(this))
                        + (Launcher.WAZE.equals(Launcher.mapPkg(this)) ? "  (o firmware costuma bloquear o Waze em tela dividida)" : ""),
                "Trocar", new View.OnClickListener() {
                    public void onClick(View v) {
                        pickApp("map_pkg", "Escolha o app de mapa");
                    }
                });
        item("Lado do vídeo", Launcher.videoLeft(this) ? "Esquerda (mapa à direita)" : "Direita (mapa à esquerda)",
                "Inverter", new View.OnClickListener() {
                    public void onClick(View v) {
                        store.putBool("video_left", !Launcher.videoLeft(SettingsActivity.this));
                        render();
                    }
                });
        item("Como dividir a tela", Launcher.methodName(Launcher.method(this))
                        + "\nA tela Testes descobre qual funciona nesta central e escolhe sozinha.",
                "Escolher", new View.OnClickListener() {
                    public void onClick(View v) {
                        pickMethod();
                    }
                });
        item("Botão flutuante", (FloatService.enabled(this) ? "Ligado" : "Desligado")
                        + (FloatService.canDraw(this) ? "" : " (falta liberar \"Sobrepor a outros apps\")")
                        + "\nFica por cima de qualquer app e volta para o CarHub com um toque. Arraste para mudar de lugar.",
                FloatService.enabled(this) ? "Desligar" : "Ligar", new View.OnClickListener() {
                    public void onClick(View v) {
                        boolean on = !FloatService.enabled(SettingsActivity.this);
                        store.putBool("float_on", on);
                        if (on) {
                            if (!FloatService.canDraw(SettingsActivity.this)) {
                                openSafe(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        android.net.Uri.parse("package:" + getPackageName())));
                            }
                            FloatService.startIfAllowed(SettingsActivity.this);
                        } else {
                            FloatService.stop(SettingsActivity.this);
                        }
                        render();
                    }
                });
        item("Tela inicial padrão", "Para o CarHub abrir no lugar do launcher de fábrica.", "Abrir", new View.OnClickListener() {
            public void onClick(View v) {
                openHomeSettings(SettingsActivity.this);
            }
        });
        item("Acessibilidade", "Ligue \"CarHub (dividir tela)\" se for usar o método de acessibilidade.", "Abrir",
                new View.OnClickListener() {
                    public void onClick(View v) {
                        openSafe(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                    }
                });
        item("Opções do desenvolvedor", "Onde fica \"Ativar janelas de forma livre\" (teste f).", "Abrir",
                new View.OnClickListener() {
                    public void onClick(View v) {
                        openSafe(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));
                    }
                });
        item("Wi-Fi", "Conectar ao hotspot do celular.", "Abrir", new View.OnClickListener() {
            public void onClick(View v) {
                openSafe(new Intent(Settings.ACTION_WIFI_SETTINGS));
            }
        });
        item("Configurações do Android", "", "Abrir", new View.OnClickListener() {
            public void onClick(View v) {
                openSafe(new Intent(Settings.ACTION_SETTINGS));
            }
        });
    }

    private void item(String title, String value, String action, View.OnClickListener l) {
        LinearLayout r = Ui.row(this);
        r.setBackground(Ui.round(this, Ui.CARD, 12));
        int p = Ui.dp(this, 14);
        r.setPadding(p, p, p, p);
        LinearLayout texts = Ui.col(this);
        texts.addView(Ui.text(this, title, 19, Ui.TEXT, true));
        if (!value.isEmpty()) texts.addView(Ui.text(this, value, 15, Ui.MUTED, false));
        r.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        r.addView(Ui.button(this, action, Ui.BLUE, l));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 10);
        list.addView(r, lp);
    }

    private void pickApp(final String key, String title) {
        final List<AppsActivity.AppItem> apps = AppsActivity.loadApps(this);
        String[] names = new String[apps.size()];
        for (int i = 0; i < names.length; i++) names[i] = apps.get(i).label;
        new AlertDialog.Builder(this).setTitle(title).setItems(names, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                store.putString(key, apps.get(w).pkg);
                store.event("Configuração " + key + " = " + apps.get(w).pkg);
                render();
            }
        }).show();
    }

    private void pickMethod() {
        final String[] keys = {Launcher.M_AUTO, Launcher.M_REFLECT, Launcher.M_ACCESS, Launcher.M_FREEFORM, Launcher.M_MANUAL};
        String[] names = new String[keys.length];
        for (int i = 0; i < keys.length; i++) names[i] = Launcher.methodName(keys[i]);
        new AlertDialog.Builder(this).setTitle("Como dividir a tela").setItems(names, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                store.putString("method", keys[w]);
                store.event("Método de divisão = " + keys[w]);
                render();
            }
        }).show();
    }

    private void openSafe(Intent i) {
        try {
            startActivity(i);
        } catch (Throwable t) {
            Launcher.toast(this, "Esta central não tem essa tela");
            store.event("Tela indisponível: " + i.getAction() + " | " + t);
        }
    }

    public static void openHomeSettings(Activity a) {
        Store s = new Store(a);
        try {
            a.startActivity(new Intent(Settings.ACTION_HOME_SETTINGS));
            s.event("Abriu a tela de app de início padrão");
            return;
        } catch (Throwable t) {
            s.event("ACTION_HOME_SETTINGS indisponível: " + t);
        }
        try {
            a.startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
            s.event("Abriu a tela de apps padrão");
            return;
        } catch (Throwable t) {
            s.event("ACTION_MANAGE_DEFAULT_APPS_SETTINGS indisponível: " + t);
        }
        try {
            a.startActivity(new Intent(Settings.ACTION_SETTINGS));
        } catch (Throwable ignored) {
        }
        Launcher.toast(a, "Procure \"Apps padrão\" > \"App de início\" e escolha CarHub");
    }
}
