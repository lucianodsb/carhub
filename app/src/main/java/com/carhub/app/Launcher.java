package com.carhub.app;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.widget.Toast;

import java.lang.reflect.Method;

/**
 * Abre os apps e divide a tela. Há quatro métodos, porque a central ainda não mostrou qual
 * funciona sozinho; a tela de testes descobre e o escolhido fica salvo nas configurações.
 */
public final class Launcher {
    public static final String YOUTUBE = "com.google.android.youtube";
    public static final String NETFLIX = "com.netflix.mediaclient";
    public static final String MAPS = "com.google.android.apps.maps";
    public static final String WAZE = "com.waze";

    public static final String M_AUTO = "auto";
    public static final String M_REFLECT = "reflect";
    public static final String M_ACCESS = "access";
    public static final String M_FREEFORM = "freeform";
    public static final String M_MANUAL = "manual";

    // Valores de WindowConfiguration / ActivityManager no Android 10.
    private static final int WINDOWING_MODE_SPLIT_SCREEN_PRIMARY = 3;
    private static final int WINDOWING_MODE_FREEFORM = 5;
    private static final int SPLIT_CREATE_TOP_OR_LEFT = 0;
    private static final int SPLIT_CREATE_BOTTOM_OR_RIGHT = 1;

    private static final Handler ui = new Handler(Looper.getMainLooper());

    private Launcher() {
    }

    // ------------------------------------------------------------------ preferências

    public static String videoPkg(Context c) {
        String v = new Store(c).getString("video_pkg");
        return v == null ? YOUTUBE : v;
    }

    public static String mapPkg(Context c) {
        String v = new Store(c).getString("map_pkg");
        return v == null ? MAPS : v;
    }

    public static boolean videoLeft(Context c) {
        Store s = new Store(c);
        return !s.has("video_left") || s.getBool("video_left");
    }

    public static String method(Context c) {
        String v = new Store(c).getString("method");
        return v == null ? M_AUTO : v;
    }

    public static String methodName(String m) {
        switch (m) {
            case M_REFLECT:
                return "direto (API do sistema)";
            case M_ACCESS:
                return "acessibilidade";
            case M_FREEFORM:
                return "janelas livres";
            case M_MANUAL:
                return "manual (pelos recentes)";
            default:
                return "automático";
        }
    }

    public static String label(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai).toString();
        } catch (Throwable t) {
            return pkg;
        }
    }

    public static boolean installed(Context c, String pkg) {
        return c.getPackageManager().getLaunchIntentForPackage(pkg) != null;
    }

    // ------------------------------------------------------------------ abrir apps

    private static Intent intentFor(Activity a, String pkg) {
        Intent i = a.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            toast(a, label(a, pkg) + " não está instalado");
            new Store(a).event("Não instalado: " + pkg);
            return null;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    public static void open(Activity a, String pkg) {
        if (a.isInMultiWindowMode()) {
            // Tela já dividida (por exemplo, sobrou um lado preto depois de uma chamada):
            // ocupa a metade principal em vez de cair sempre na mesma metade do CarHub.
            new Store(a).event("Abrir " + pkg + " com a tela já dividida: tentando a metade principal");
            if (openSplitPrimary(a, pkg, videoLeft(a))) return;
        }
        Intent i = intentFor(a, pkg);
        if (i == null) return;
        try {
            a.startActivity(i);
            new Store(a).event("Abriu " + pkg);
        } catch (Throwable t) {
            new Store(a).event("Falha ao abrir " + pkg + ": " + t);
        }
    }

    /** Abre na outra metade. Só funciona se a tela já estiver dividida. */
    public static void openAdjacent(Activity a, String pkg) {
        Intent i = intentFor(a, pkg);
        if (i == null) return;
        i.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT);
        try {
            a.startActivity(i);
            new Store(a).event("Abriu ao lado: " + pkg + " | CarHub em tela dividida=" + a.isInMultiWindowMode());
        } catch (Throwable t) {
            new Store(a).event("Falha ao abrir ao lado " + pkg + ": " + t);
        }
    }

    /** Abre direto na metade principal da tela dividida, usando a API escondida do Android 10. */
    public static boolean openSplitPrimary(Activity a, String pkg, boolean left) {
        Intent i = intentFor(a, pkg);
        if (i == null) return false;
        Store s = new Store(a);
        try {
            ActivityOptions o = ActivityOptions.makeBasic();
            Method wm = ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class);
            wm.invoke(o, WINDOWING_MODE_SPLIT_SCREEN_PRIMARY);
            try {
                Method cm = ActivityOptions.class.getMethod("setSplitScreenCreateMode", int.class);
                cm.invoke(o, left ? SPLIT_CREATE_TOP_OR_LEFT : SPLIT_CREATE_BOTTOM_OR_RIGHT);
            } catch (Throwable t) {
                s.event("setSplitScreenCreateMode indisponível: " + t);
            }
            a.startActivity(i, o.toBundle());
            s.event("Abriu " + pkg + " na metade principal (" + (left ? "esquerda" : "direita") + ") via API");
            return true;
        } catch (Throwable t) {
            s.event("Tela dividida via API recusada: " + t);
            return false;
        }
    }

    /** Abre numa janela posicionada. Só funciona com "janelas de forma livre" ligado. */
    public static boolean openFreeform(Activity a, String pkg, Rect bounds) {
        Intent i = intentFor(a, pkg);
        if (i == null) return false;
        Store s = new Store(a);
        try {
            ActivityOptions o = ActivityOptions.makeBasic();
            o.setLaunchBounds(bounds);
            try {
                Method wm = ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class);
                wm.invoke(o, WINDOWING_MODE_FREEFORM);
            } catch (Throwable t) {
                s.event("setLaunchWindowingMode(FREEFORM) recusado: " + t);
            }
            a.startActivity(i, o.toBundle());
            s.event("Abriu " + pkg + " em janela " + bounds.toShortString());
            return true;
        } catch (Throwable t) {
            s.event("Falha ao abrir em janela " + pkg + ": " + t);
            return false;
        }
    }

    private static Rect[] halves(Activity a, boolean videoLeft) {
        DisplayMetrics m = new DisplayMetrics();
        a.getWindowManager().getDefaultDisplay().getRealMetrics(m);
        Rect left = new Rect(0, 0, m.widthPixels / 2, m.heightPixels);
        Rect right = new Rect(m.widthPixels / 2, 0, m.widthPixels, m.heightPixels);
        return videoLeft ? new Rect[]{left, right} : new Rect[]{right, left};
    }

    // ------------------------------------------------------------------ perfis

    /** Vídeo numa metade e mapa na outra, pelo método escolhido. */
    public static void startPair(Activity a, String video, String map) {
        startPair(a, video, map, method(a));
    }

    public static void startPair(final Activity a, final String video, final String map, String m) {
        final Store s = new Store(a);
        final boolean left = videoLeft(a);
        s.putString("last_profile", video + "|" + map);
        s.event("Perfil: " + video + " + " + map + " | método " + m);
        if (WAZE.equals(map) && !M_FREEFORM.equals(m)) {
            toast(a, "Aviso: o firmware desta central costuma bloquear o Waze em tela dividida.");
        }
        switch (m) {
            case M_ACCESS:
                viaAccessibility(a, video, map);
                return;
            case M_FREEFORM: {
                Rect[] r = halves(a, left);
                openFreeform(a, video, r[0]);
                final Rect mr = r[1];
                ui.postDelayed(new Runnable() {
                    public void run() {
                        openFreeform(a, map, mr);
                    }
                }, 1200);
                return;
            }
            case M_MANUAL:
                manual(a, video, map);
                return;
            case M_REFLECT:
            default:
                if (openSplitPrimary(a, video, left)) {
                    ui.postDelayed(new Runnable() {
                        public void run() {
                            openAdjacent(a, map);
                        }
                    }, 1500);
                } else if (SplitService.isConnected()) {
                    viaAccessibility(a, video, map);
                } else {
                    manual(a, video, map);
                }
        }
    }

    private static void viaAccessibility(final Activity a, final String video, final String map) {
        final Store s = new Store(a);
        if (!SplitService.isConnected()) {
            s.event("Acessibilidade: serviço não conectado (ligado nas configurações="
                    + SplitService.isEnabledInSettings(a) + ")");
            toast(a, "Ligue o serviço \"CarHub (dividir tela)\" em Acessibilidade. Abrindo do jeito manual.");
            manual(a, video, map);
            return;
        }
        open(a, video);
        ui.postDelayed(new Runnable() {
            public void run() {
                boolean ok = SplitService.toggleSplit();
                s.event("Acessibilidade: pedido de dividir tela retornou " + ok);
                ui.postDelayed(new Runnable() {
                    public void run() {
                        openAdjacent(a, map);
                    }
                }, 1500);
            }
        }, 1800);
    }

    private static void manual(Activity a, String video, String map) {
        Store s = new Store(a);
        s.putString("pending_map", map);
        s.putString("pending_map_at", String.valueOf(System.currentTimeMillis()));
        open(a, video);
        toast(a, "Para dividir: segure o botão de recentes (ou arraste o cartão do app). O mapa entra sozinho na outra metade.");
    }

    /** Chamado pela tela inicial quando ela aparece em tela dividida: completa o modo manual. */
    public static boolean completePending(Activity a) {
        Store s = new Store(a);
        String map = s.getString("pending_map");
        String at = s.getString("pending_map_at");
        if (map == null || at == null) return false;
        long age = System.currentTimeMillis() - Long.parseLong(at);
        s.putString("pending_map", null);
        s.putString("pending_map_at", null);
        if (age > 5 * 60 * 1000) return false;
        s.event("Tela dividida detectada após modo manual; abrindo o mapa ao lado");
        openAdjacent(a, map);
        return true;
    }

    public static void toast(Context c, String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_LONG).show();
    }
}
