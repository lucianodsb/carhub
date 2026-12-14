package com.carhub.celular;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.widget.Toast;

/**
 * Abre dois apps lado a lado usando o que o Android do celular já tem:
 * 1) tela dividida nativa (FLAG_ACTIVITY_LAUNCH_ADJACENT, que entra em tela dividida desde o Android 12L);
 * 2) plano B pela acessibilidade (pede "dividir tela" ao sistema);
 * 3) modo janelas (pop-up com tamanho definido), para quem quer escolher a proporção.
 */
public final class Launcher {
    public static final String YOUTUBE = "com.google.android.youtube";
    public static final String NETFLIX = "com.netflix.mediaclient";
    public static final String SPOTIFY = "com.spotify.music";
    public static final String MAPS = "com.google.android.apps.maps";
    public static final String WAZE = "com.waze";

    public static final String MODE_SPLIT = "split";
    public static final String MODE_WINDOWS = "windows";

    private static final Handler ui = new Handler(Looper.getMainLooper());

    private Launcher() {
    }

    // ------------------------------------------------------------------ preferências

    public static String mapPkg(Context c) {
        String v = new Store(c).getString("map_pkg");
        return v == null ? MAPS : v;
    }

    /** true = vídeo/música do lado esquerdo e mapa do direito. */
    public static boolean mediaLeft(Context c) {
        Store s = new Store(c);
        return s.has("media_left") && s.getBool("media_left");
    }

    public static String mode(Context c) {
        String v = new Store(c).getString("mode");
        return v == null ? MODE_SPLIT : v;
    }

    /** Fração da largura para o vídeo/música no modo janelas (0.3 a 0.7). */
    public static float ratio(Context c) {
        try {
            String v = new Store(c).getString("ratio");
            return v == null ? 0.5f : Float.parseFloat(v);
        } catch (Throwable t) {
            return 0.5f;
        }
    }

    public static String label(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai).toString();
        } catch (Throwable t) {
            if (YOUTUBE.equals(pkg)) return "YouTube";
            if (NETFLIX.equals(pkg)) return "Netflix";
            if (SPOTIFY.equals(pkg)) return "Spotify";
            if (MAPS.equals(pkg)) return "Google Maps";
            if (WAZE.equals(pkg)) return "Waze";
            return pkg;
        }
    }

    public static boolean installed(Context c, String pkg) {
        return c.getPackageManager().getLaunchIntentForPackage(pkg) != null;
    }

    // ------------------------------------------------------------------ abrir

    private static Intent intentFor(Context c, String pkg) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            toast(c, label(c, pkg) + " não está instalado");
            new Store(c).event("Não instalado: " + pkg);
            return null;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    public static boolean open(Context c, String pkg) {
        Intent i = intentFor(c, pkg);
        if (i == null) return false;
        try {
            c.startActivity(i);
            new Store(c).event("Abriu " + pkg);
            return true;
        } catch (Throwable t) {
            new Store(c).event("Falha ao abrir " + pkg + ": " + t);
            return false;
        }
    }

    public static boolean openAdjacent(Context c, String pkg) {
        Intent i = intentFor(c, pkg);
        if (i == null) return false;
        i.addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT);
        try {
            c.startActivity(i);
            new Store(c).event("Abriu ao lado: " + pkg);
            return true;
        } catch (Throwable t) {
            new Store(c).event("Falha ao abrir ao lado " + pkg + ": " + t);
            return false;
        }
    }

    public static boolean openBounds(Context c, String pkg, Rect r) {
        Intent i = intentFor(c, pkg);
        if (i == null) return false;
        try {
            ActivityOptions o = ActivityOptions.makeBasic();
            o.setLaunchBounds(r);
            c.startActivity(i, o.toBundle());
            new Store(c).event("Abriu " + pkg + " em janela " + r.toShortString());
            return true;
        } catch (Throwable t) {
            new Store(c).event("Falha ao abrir em janela " + pkg + ": " + t);
            return false;
        }
    }

    // ------------------------------------------------------------------ perfis

    /** Abre o app de vídeo/música e o mapa lado a lado. */
    public static void startPair(final MainActivity a, final String media) {
        final Store s = new Store(a);
        final String map = mapPkg(a);
        if (!installed(a, media)) {
            toast(a, label(a, media) + " não está instalado neste celular");
            return;
        }
        if (!installed(a, map)) {
            toast(a, label(a, map) + " não está instalado neste celular");
            return;
        }
        boolean left = mediaLeft(a);
        final String leftPkg = left ? media : map;
        final String rightPkg = left ? map : media;
        s.putString("last_media", media);
        s.event("Perfil " + media + " + " + map + " | modo " + mode(a) + " | mídia à " + (left ? "esquerda" : "direita"));
        BubbleService.startIfAllowed(a);

        if (MODE_WINDOWS.equals(mode(a))) {
            windows(a, media, map);
        } else {
            split(a, leftPkg, rightPkg);
        }
        if (SPOTIFY.equals(media)) {
            // O Spotify abre parado; dá o play sozinho quando ele termina de abrir.
            ui.postDelayed(new Runnable() {
                public void run() {
                    if (!isPlaying(a)) media(a, KeyEvent.KEYCODE_MEDIA_PLAY);
                }
            }, 4000);
        }
    }

    /**
     * Tela dividida nativa. O CarHub abre o app da direita "ao lado" (isso divide a tela, com o
     * CarHub na esquerda) e depois abre o app da esquerda no lugar do próprio CarHub.
     */
    private static void split(final MainActivity a, final String leftPkg, final String rightPkg) {
        final Store s = new Store(a);
        if (a.isInMultiWindowMode()) {
            // Já está dividido: só troca os dois lados.
            openAdjacent(a, rightPkg);
            ui.postDelayed(new Runnable() {
                public void run() {
                    open(a, leftPkg);
                }
            }, 900);
            return;
        }
        if (!openAdjacent(a, rightPkg)) return;
        ui.postDelayed(new Runnable() {
            public void run() {
                boolean multi = a.isInMultiWindowMode() || a.lastMultiWindow;
                s.event("Depois do 'abrir ao lado': CarHub em tela dividida=" + multi);
                if (multi) {
                    open(a, leftPkg);
                    s.event("Tela dividida nativa OK");
                } else if (SplitService.isConnected()) {
                    s.event("Tela dividida nativa não aconteceu; usando o plano B (acessibilidade)");
                    viaAccessibility(a, leftPkg, rightPkg);
                } else {
                    s.event("Tela dividida nativa não aconteceu e o plano B está desligado");
                    toast(a, "O celular não dividiu a tela sozinho. Volte ao CarHub e ligue o \"Plano B\" lá embaixo, ou use o modo Janelas.");
                }
            }
        }, 1200);
    }

    private static void viaAccessibility(final Context c, final String leftPkg, final String rightPkg) {
        final Store s = new Store(c);
        open(c, leftPkg);
        ui.postDelayed(new Runnable() {
            public void run() {
                boolean ok = SplitService.toggleSplit();
                s.event("Acessibilidade: dividir tela retornou " + ok);
                ui.postDelayed(new Runnable() {
                    public void run() {
                        openAdjacent(c, rightPkg);
                    }
                }, 1500);
            }
        }, 1500);
    }

    /** Duas janelas com a proporção escolhida. Precisa de janelas pop-up/livres no celular. */
    private static void windows(final Context c, final String media, final String map) {
        DisplayMetrics m = c.getResources().getDisplayMetrics();
        int w = Math.max(m.widthPixels, m.heightPixels);
        int h = Math.min(m.widthPixels, m.heightPixels);
        int mw = Math.round(w * ratio(c));
        boolean left = mediaLeft(c);
        final Rect mediaR = left ? new Rect(0, 0, mw, h) : new Rect(w - mw, 0, w, h);
        final Rect mapR = left ? new Rect(mw, 0, w, h) : new Rect(0, 0, w - mw, h);
        openBounds(c, map, mapR);
        ui.postDelayed(new Runnable() {
            public void run() {
                openBounds(c, media, mediaR);
            }
        }, 1200);
    }

    /** Mapa na tela toda e os controles de música no botão flutuante. */
    public static void mapOnly(Context c) {
        BubbleService.startIfAllowed(c);
        open(c, mapPkg(c));
        if (!isPlaying(c)) media(c, KeyEvent.KEYCODE_MEDIA_PLAY);
    }

    // ------------------------------------------------------------------ música

    public static void media(Context c, int keyCode) {
        MediaController mc = MediaListener.current(c);
        if (mc != null) {
            MediaController.TransportControls t = mc.getTransportControls();
            switch (keyCode) {
                case KeyEvent.KEYCODE_MEDIA_NEXT:
                    t.skipToNext();
                    return;
                case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                    t.skipToPrevious();
                    return;
                case KeyEvent.KEYCODE_MEDIA_PLAY:
                    t.play();
                    return;
                case KeyEvent.KEYCODE_MEDIA_PAUSE:
                    t.pause();
                    return;
                default:
                    if (isPlaying(c)) t.pause();
                    else t.play();
                    return;
            }
        }
        // Sem a permissão de música: manda a tecla de mídia, que vai para o último app que tocou.
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            long now = SystemClock.uptimeMillis();
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
            am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0));
        } catch (Throwable t) {
            new Store(c).event("Tecla de mídia falhou: " + t);
        }
    }

    public static boolean isPlaying(Context c) {
        MediaController mc = MediaListener.current(c);
        if (mc != null) {
            PlaybackState st = mc.getPlaybackState();
            return st != null && st.getState() == PlaybackState.STATE_PLAYING;
        }
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            return am.isMusicActive();
        } catch (Throwable t) {
            return false;
        }
    }

    /** "Música - Artista (Spotify)" ou null. */
    public static String nowPlaying(Context c) {
        MediaController mc = MediaListener.current(c);
        if (mc == null) return null;
        String app = label(c, mc.getPackageName());
        MediaMetadata md = mc.getMetadata();
        if (md == null) return app;
        CharSequence title = md.getText(MediaMetadata.METADATA_KEY_TITLE);
        CharSequence artist = md.getText(MediaMetadata.METADATA_KEY_ARTIST);
        StringBuilder b = new StringBuilder();
        if (title != null) b.append(title);
        if (artist != null && artist.length() > 0) b.append(" - ").append(artist);
        b.append(" (").append(app).append(")");
        return b.toString();
    }

    public static void toast(Context c, String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_LONG).show();
    }
}
