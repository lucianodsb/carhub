package com.carhub.diagnostico;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.FeatureInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.hardware.display.DisplayManager;
import android.location.LocationManager;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaDrm;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Display;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Coleta tudo o que dá para descobrir sozinho sobre a central. Cada parte é isolada: se uma falhar, as outras seguem. */
public class Diag {

    public static final String[][] KNOWN_APPS = {
            {"com.waze", "Waze"},
            {"com.google.android.apps.maps", "Google Maps"},
            {"com.google.android.youtube", "YouTube"},
            {"com.google.android.apps.youtube.music", "YouTube Music"},
            {"com.netflix.mediaclient", "Netflix"},
            {"com.amazon.avod.thirdpartyclient", "Prime Video"},
            {"com.disney.disneyplus", "Disney+"},
            {"com.wbd.stream", "Max"},
            {"com.globo.globotv", "Globoplay"},
            {"tv.pluto.android", "Pluto TV"},
            {"com.spotify.music", "Spotify"},
            {"com.android.vending", "Play Store"},
            {"com.google.android.gms", "Google Play Services"},
            {"com.google.android.webview", "Android System WebView"},
            {"com.android.webview", "WebView (AOSP)"},
            {"com.android.chrome", "Chrome"},
            {"com.google.android.projection.gearhead", "Android Auto"},
            {"com.zjinnova.zlink", "ZLink (CarPlay/Android Auto sem fio)"},
    };

    /** Chave e título de cada teste guiado, na ordem em que aparecem. */
    public static final String[][] TESTS = {
            {"split_adjacent_self", "1. Tela dividida: YouTube ao lado deste app"},
            {"split_manual", "2. Tela dividida manual (pelos apps recentes)"},
            {"split_adjacent_map", "3. Já dividida: abrir mapa na outra metade"},
            {"split_accessibility", "4. Tela dividida automática (serviço de acessibilidade)"},
            {"freeform_bounds", "5. YouTube em janela (metade da tela)"},
            {"freeform_forced", "6. YouTube em janela (modo livre forçado)"},
            {"yt_embed", "7. Player do YouTube embutido no app"},
            {"yt_site", "8. Site m.youtube.com dentro do app"},
            {"yt_app", "9. App do YouTube (fluidez e qualidade)"},
            {"netflix", "10. Netflix"},
            {"gps", "11. GPS"},
            {"boot", "12. Abrir sozinho quando a central liga"},
    };

    public static String testTitle(String key) {
        for (String[] t : TESTS) if (t[0].equals(key)) return t[1];
        return key;
    }

    private interface Part {
        String run(Context c) throws Exception;
    }

    private static void section(StringBuilder sb, Context c, String title, Part p) {
        sb.append("\n===== ").append(title).append(" =====\n");
        try {
            sb.append(p.run(c));
        } catch (Throwable t) {
            sb.append("ERRO ao coletar: ").append(t).append('\n');
        }
    }

    private static void kv(StringBuilder s, String k, Object v) {
        s.append(k).append(": ").append(v).append('\n');
    }

    // ---------------------------------------------------------------- coleta completa

    public static String collectAuto(Context c) {
        StringBuilder sb = new StringBuilder();
        section(sb, c, "SISTEMA", Diag::system);
        section(sb, c, "PROCESSADOR", Diag::cpu);
        section(sb, c, "MEMÓRIA RAM", Diag::memory);
        section(sb, c, "ARMAZENAMENTO", Diag::storage);
        section(sb, c, "TELA(S)", Diag::display);
        section(sb, c, "TELA DIVIDIDA / JANELAS", Diag::multiWindow);
        section(sb, c, "APPS IMPORTANTES", Diag::knownApps);
        section(sb, c, "LAUNCHER / WEBVIEW", Diag::launcherAndWebView);
        section(sb, c, "VÍDEO: DECODIFICADORES", Diag::codecs);
        section(sb, c, "VÍDEO: DRM (Netflix e afins)", Diag::drm);
        section(sb, c, "LOCALIZAÇÃO", Diag::location);
        section(sb, c, "REDE", Diag::network);
        section(sb, c, "RECURSOS DO SISTEMA (features)", Diag::features);
        section(sb, c, "TODOS OS APPS COM ÍCONE", Diag::allLaunchable);
        section(sb, c, "PROPRIEDADES DO SISTEMA (getprop, dados pessoais ocultados)", Diag::props);
        return sb.toString();
    }

    public static String summary(Context c) {
        StringBuilder s = new StringBuilder();
        try {
            s.append(Build.MANUFACTURER).append(" ").append(Build.MODEL)
                    .append("  |  Android ").append(Build.VERSION.RELEASE)
                    .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            s.append(String.format(Locale.US, "RAM real: %.1f GB  |  Núcleos: %d",
                    mi.totalMem / 1073741824.0, Runtime.getRuntime().availableProcessors()));
            DisplayMetrics m = new DisplayMetrics();
            DisplayManager dm = (DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE);
            Display d = dm.getDisplay(Display.DEFAULT_DISPLAY);
            d.getRealMetrics(m);
            s.append("  |  Tela: ").append(m.widthPixels).append("x").append(m.heightPixels).append('\n');
            PackageManager pm = c.getPackageManager();
            s.append("YouTube: ").append(installed(pm, "com.google.android.youtube") ? "sim" : "NÃO")
                    .append("  |  Waze: ").append(installed(pm, "com.waze") ? "sim" : "NÃO")
                    .append("  |  Maps: ").append(installed(pm, "com.google.android.apps.maps") ? "sim" : "NÃO")
                    .append("  |  Netflix: ").append(installed(pm, "com.netflix.mediaclient") ? "sim" : "NÃO")
                    .append("  |  Play Store: ").append(installed(pm, "com.android.vending") ? "sim" : "NÃO");
        } catch (Throwable t) {
            s.append("Resumo incompleto: ").append(t);
        }
        return s.toString();
    }

    public static String fullReport(Context c, String auto, Store st) {
        StringBuilder sb = new StringBuilder();
        sb.append("DIAGNÓSTICO DA CENTRAL MULTIMÍDIA\n");
        sb.append("Gerado em: ").append(Store.now()).append('\n');
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            sb.append("Versão do app de diagnóstico: ").append(pi.versionName).append('\n');
        } catch (Throwable ignored) {
        }

        sb.append("\n===== RESULTADO DOS TESTES GUIADOS =====\n");
        for (String[] t : TESTS) {
            String a = st.answer(t[0]);
            sb.append(t[1]).append(": ").append(a == null ? "(não respondido)" : a).append('\n');
            String n = st.note(t[0]);
            if (n != null && !n.trim().isEmpty()) sb.append("   obs: ").append(n.trim()).append('\n');
        }

        sb.append("\n===== MEDIÇÕES DOS TESTES =====\n");
        kv(sb, "Tela dividida já detectada alguma vez", st.getBool("mw_seen") ? "SIM" : "não");
        kv(sb, "GPS primeiro fix", nz(st.getString("gps_first_fix")));
        kv(sb, "GPS última leitura", nz(st.getString("gps_last")));
        kv(sb, "GPS satélites (máximo visto)", nz(st.getString("gps_sats")));
        kv(sb, "Teste de abrir ao ligar ativado", st.getBool("boot_test") ? "sim" : "não");
        kv(sb, "Último aviso de 'central ligou' recebido", nz(st.getString("boot_received_at")));
        kv(sb, "App abriu sozinho após ligar", nz(st.getString("opened_from_boot_at")));
        kv(sb, "Ligada há (uptime)", formatDuration(SystemClock.elapsedRealtime()));

        sb.append("\n===== HISTÓRICO DE EVENTOS =====\n");
        sb.append(st.events());

        sb.append('\n');
        sb.append(auto == null ? "\n(coleta automática ainda em andamento)\n" : auto);
        return sb.toString();
    }

    private static String nz(String s) {
        return s == null ? "(nada registrado)" : s;
    }

    // ---------------------------------------------------------------- partes

    private static String system(Context c) {
        StringBuilder s = new StringBuilder();
        kv(s, "Fabricante", Build.MANUFACTURER);
        kv(s, "Marca", Build.BRAND);
        kv(s, "Modelo", Build.MODEL);
        kv(s, "Device", Build.DEVICE);
        kv(s, "Produto", Build.PRODUCT);
        kv(s, "Placa (board)", Build.BOARD);
        kv(s, "Hardware", Build.HARDWARE);
        kv(s, "Build", Build.DISPLAY);
        kv(s, "Fingerprint", Build.FINGERPRINT);
        kv(s, "Android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        if (Build.VERSION.SDK_INT >= 23) kv(s, "Patch de segurança", Build.VERSION.SECURITY_PATCH);
        StringBuilder abis = new StringBuilder();
        for (String a : Build.SUPPORTED_ABIS) abis.append(a).append(' ');
        kv(s, "ABIs", abis.toString().trim());
        kv(s, "Kernel", System.getProperty("os.version"));
        kv(s, "Ligada há (uptime)", formatDuration(SystemClock.elapsedRealtime()));
        return s.toString();
    }

    private static String cpu(Context c) {
        StringBuilder s = new StringBuilder();
        int n = Runtime.getRuntime().availableProcessors();
        kv(s, "Núcleos", n);
        Set<String> lines = new LinkedHashSet<>();
        for (String l : readLines("/proc/cpuinfo", 400)) {
            String low = l.toLowerCase(Locale.US);
            if (low.startsWith("hardware") || low.startsWith("model name") || low.startsWith("processor\t: a")
                    || low.startsWith("cpu part") || low.startsWith("cpu implementer")) {
                lines.add(l.trim());
            }
        }
        for (String l : lines) s.append(l).append('\n');
        StringBuilder freqs = new StringBuilder();
        for (int i = 0; i < n; i++) {
            List<String> f = readLines("/sys/devices/system/cpu/cpu" + i + "/cpufreq/cpuinfo_max_freq", 1);
            if (!f.isEmpty()) {
                try {
                    freqs.append(String.format(Locale.US, "cpu%d=%.2fGHz ", i, Long.parseLong(f.get(0).trim()) / 1e6));
                } catch (Throwable t) {
                    freqs.append("cpu").append(i).append("=? ");
                }
            }
        }
        kv(s, "Frequência máxima", freqs.length() == 0 ? "(não legível)" : freqs.toString().trim());
        return s.toString();
    }

    private static String memory(Context c) {
        StringBuilder s = new StringBuilder();
        ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        kv(s, "RAM total (real)", String.format(Locale.US, "%.2f GB", mi.totalMem / 1073741824.0));
        kv(s, "RAM livre agora", String.format(Locale.US, "%.2f GB", mi.availMem / 1073741824.0));
        kv(s, "Aparelho de pouca RAM (isLowRamDevice)", am.isLowRamDevice());
        kv(s, "Limite por app (memoryClass/large)", am.getMemoryClass() + " MB / " + am.getLargeMemoryClass() + " MB");
        for (String l : readLines("/proc/meminfo", 3)) s.append(l).append('\n');
        return s.toString();
    }

    private static String storage(Context c) {
        StringBuilder s = new StringBuilder();
        StatFs st = new StatFs(Environment.getDataDirectory().getPath());
        kv(s, "Interno total", gb(st.getTotalBytes()));
        kv(s, "Interno livre", gb(st.getAvailableBytes()));
        File[] dirs = c.getExternalFilesDirs(null);
        int i = 0;
        for (File d : dirs) {
            i++;
            if (d == null) {
                kv(s, "Volume " + i, "(indisponível)");
                continue;
            }
            String extra = "";
            try {
                extra = Environment.isExternalStorageRemovable(d) ? " [REMOVÍVEL]" : " [fixo]";
                StatFs sf = new StatFs(d.getPath());
                extra += " total " + gb(sf.getTotalBytes()) + ", livre " + gb(sf.getAvailableBytes());
            } catch (Throwable ignored) {
            }
            kv(s, "Volume " + i, d.getAbsolutePath() + extra);
        }
        return s.toString();
    }

    private static String display(Context c) {
        StringBuilder s = new StringBuilder();
        DisplayManager dm = (DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE);
        for (Display d : dm.getDisplays()) {
            DisplayMetrics m = new DisplayMetrics();
            d.getRealMetrics(m);
            double inches = Math.sqrt(Math.pow(m.widthPixels / m.xdpi, 2) + Math.pow(m.heightPixels / m.ydpi, 2));
            s.append(String.format(Locale.US,
                    "Tela %d \"%s\": %dx%d px, densidade %d dpi (xdpi %.0f, ydpi %.0f), ~%.1f\" (estimado), %.0f Hz\n",
                    d.getDisplayId(), d.getName(), m.widthPixels, m.heightPixels, m.densityDpi,
                    m.xdpi, m.ydpi, inches, d.getRefreshRate()));
        }
        Configuration cfg = c.getResources().getConfiguration();
        kv(s, "Largura em dp / menor largura (sw)", cfg.screenWidthDp + " dp / sw" + cfg.smallestScreenWidthDp + "dp");
        kv(s, "Altura em dp", cfg.screenHeightDp + " dp");
        return s.toString();
    }

    private static String multiWindow(Context c) {
        StringBuilder s = new StringBuilder();
        String[] bools = {"config_supportsMultiWindow", "config_supportsSplitScreenMultiWindow",
                "config_freeformWindowManagement", "config_supportsPictureInPicture",
                "config_supportsMultiDisplay", "config_supportsSystemDecorsOnSecondaryDisplays"};
        Resources r = Resources.getSystem();
        for (String b : bools) {
            int id = r.getIdentifier(b, "bool", "android");
            kv(s, b, id == 0 ? "(não existe nesta versão)" : String.valueOf(r.getBoolean(id)));
        }
        String[] globals = {"enable_freeform_support", "force_resizable_activities",
                "development_settings_enabled", "adb_enabled"};
        for (String g : globals) {
            String v = null;
            try {
                v = Settings.Global.getString(c.getContentResolver(), g);
            } catch (Throwable ignored) {
            }
            kv(s, "Settings.Global." + g, v == null ? "(não definido)" : v);
        }
        PackageManager pm = c.getPackageManager();
        kv(s, "Feature freeform_window_management", pm.hasSystemFeature("android.software.freeform_window_management"));
        kv(s, "Feature picture_in_picture", pm.hasSystemFeature("android.software.picture_in_picture"));
        kv(s, "Feature activities_on_secondary_displays", pm.hasSystemFeature("android.software.activities_on_secondary_displays"));
        if (Build.VERSION.SDK_INT >= 23) kv(s, "Permissão de sobrepor apps concedida", Settings.canDrawOverlays(c));
        String acc = null;
        try {
            acc = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        } catch (Throwable ignored) {
        }
        kv(s, "Serviço de acessibilidade deste app ativo", acc != null && acc.contains(c.getPackageName()));
        kv(s, "LAUNCH_ADJACENT disponível (Android 7+)", Build.VERSION.SDK_INT >= 24);
        return s.toString();
    }

    private static String knownApps(Context c) {
        StringBuilder s = new StringBuilder();
        PackageManager pm = c.getPackageManager();
        for (String[] a : KNOWN_APPS) {
            String v;
            try {
                PackageInfo pi = pm.getPackageInfo(a[0], 0);
                boolean enabled = pi.applicationInfo == null || pi.applicationInfo.enabled;
                v = "INSTALADO v" + pi.versionName + (enabled ? "" : " (DESATIVADO)");
            } catch (PackageManager.NameNotFoundException e) {
                v = "não instalado";
            }
            kv(s, a[1] + " [" + a[0] + "]", v);
        }
        return s.toString();
    }

    private static String launcherAndWebView(Context c) {
        StringBuilder s = new StringBuilder();
        PackageManager pm = c.getPackageManager();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo def = pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        kv(s, "Launcher padrão", def == null || def.activityInfo == null ? "(nenhum / perguntar)" :
                def.activityInfo.packageName + "/" + def.activityInfo.name);
        List<ResolveInfo> homes = pm.queryIntentActivities(home, 0);
        for (ResolveInfo ri : homes) {
            s.append("  launcher disponível: ").append(ri.activityInfo.packageName)
                    .append(" (").append(ri.loadLabel(pm)).append(")\n");
        }
        if (Build.VERSION.SDK_INT >= 26) {
            PackageInfo wv = android.webkit.WebView.getCurrentWebViewPackage();
            kv(s, "WebView em uso", wv == null ? "(nenhum)" : wv.packageName + " v" + wv.versionName);
        } else {
            kv(s, "WebView em uso", "(Android antigo: ver apps acima)");
        }
        return s.toString();
    }

    private static String codecs(Context c) {
        StringBuilder s = new StringBuilder();
        MediaCodecList list = new MediaCodecList(MediaCodecList.REGULAR_CODECS);
        for (MediaCodecInfo ci : list.getCodecInfos()) {
            if (ci.isEncoder()) continue;
            for (String type : ci.getSupportedTypes()) {
                if (!type.startsWith("video/")) continue;
                String hw;
                if (Build.VERSION.SDK_INT >= 29) {
                    hw = ci.isHardwareAccelerated() ? "HW" : "SW";
                } else {
                    String n = ci.getName().toLowerCase(Locale.US);
                    hw = (n.startsWith("omx.google") || n.startsWith("c2.android") || n.contains("ffmpeg")) ? "SW?" : "HW?";
                }
                String caps = "";
                try {
                    MediaCodecInfo.VideoCapabilities vc = ci.getCapabilitiesForType(type).getVideoCapabilities();
                    if (vc != null) {
                        caps = String.format(Locale.US, " | 720p30=%s 1080p30=%s 1080p60=%s 4K30=%s | máx %dx%d",
                                yn(vc.areSizeAndRateSupported(1280, 720, 30)),
                                yn(vc.areSizeAndRateSupported(1920, 1080, 30)),
                                yn(vc.areSizeAndRateSupported(1920, 1080, 60)),
                                yn(vc.areSizeAndRateSupported(3840, 2160, 30)),
                                vc.getSupportedWidths().getUpper(), vc.getSupportedHeights().getUpper());
                    }
                } catch (Throwable t) {
                    caps = " | (capacidades: erro " + t.getClass().getSimpleName() + ")";
                }
                s.append(type).append("  ").append(ci.getName()).append(" [").append(hw).append("]").append(caps).append('\n');
            }
        }
        return s.toString();
    }

    private static String drm(Context c) {
        StringBuilder s = new StringBuilder();
        UUID widevine = new UUID(0xEDEF8BA979D64ACEL, 0xA3C827DCD51D21EDL);
        boolean supported = MediaDrm.isCryptoSchemeSupported(widevine);
        kv(s, "Widevine suportado", supported);
        if (supported) {
            MediaDrm d;
            try {
                d = new MediaDrm(widevine);
            } catch (Throwable t) {
                kv(s, "Widevine (abrir MediaDrm)", "erro " + t);
                return s.toString();
            }
            try {
                for (String p : new String[]{"securityLevel", "vendor", "version", "systemId", "hdcpLevel", "maxHdcpLevel", "algorithms"}) {
                    String v;
                    try {
                        v = d.getPropertyString(p);
                    } catch (Throwable t) {
                        v = "(indisponível)";
                    }
                    kv(s, "Widevine " + p, v);
                }
            } finally {
                try {
                    d.release();
                } catch (Throwable ignored) {
                }
            }
            s.append("Obs.: L1 = Netflix em HD; L3 = Netflix em qualidade baixa (SD) ou bloqueada.\n");
        }
        return s.toString();
    }

    private static String location(Context c) {
        StringBuilder s = new StringBuilder();
        PackageManager pm = c.getPackageManager();
        kv(s, "Tem GPS (feature)", pm.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS));
        LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        if (lm != null) {
            kv(s, "Provedores", lm.getAllProviders());
            try {
                kv(s, "GPS ligado nas configurações", lm.isProviderEnabled(LocationManager.GPS_PROVIDER));
            } catch (Throwable t) {
                kv(s, "GPS ligado nas configurações", "erro " + t);
            }
        }
        return s.toString();
    }

    @SuppressWarnings("deprecation")
    private static String network(Context c) {
        StringBuilder s = new StringBuilder();
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
        kv(s, "Rede ativa", ni == null ? "NENHUMA (sem internet)" : ni.getTypeName() + " / conectada=" + ni.isConnected());
        try {
            WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                kv(s, "Wi-Fi ligado", wm.isWifiEnabled());
                WifiInfo wi = wm.getConnectionInfo();
                if (wi != null) {
                    kv(s, "Wi-Fi sinal (RSSI)", wi.getRssi() + " dBm");
                    kv(s, "Wi-Fi velocidade do link", wi.getLinkSpeed() + " Mbps");
                    kv(s, "Wi-Fi frequência", wi.getFrequency() + " MHz");
                }
            }
        } catch (Throwable t) {
            kv(s, "Wi-Fi", "erro " + t);
        }
        s.append(httpTest("https://www.google.com/generate_204"));
        s.append(httpTest("https://www.youtube.com/"));
        s.append(httpTest("https://m.youtube.com/"));
        return s.toString();
    }

    private static String httpTest(String url) {
        long t0 = SystemClock.elapsedRealtime();
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(url).openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(8000);
            int code = con.getResponseCode();
            return "HTTP " + url + " -> " + code + " em " + (SystemClock.elapsedRealtime() - t0) + " ms\n";
        } catch (Throwable t) {
            return "HTTP " + url + " -> FALHOU (" + t.getClass().getSimpleName() + ": " + t.getMessage() + ")\n";
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private static String features(Context c) {
        List<String> names = new ArrayList<>();
        FeatureInfo[] fs = c.getPackageManager().getSystemAvailableFeatures();
        if (fs != null) {
            for (FeatureInfo f : fs) {
                if (f.name != null) names.add(f.name);
                else names.add("OpenGL ES " + f.getGlEsVersion());
            }
        }
        Collections.sort(names);
        StringBuilder s = new StringBuilder();
        for (String n : names) s.append(n).append('\n');
        return s.toString();
    }

    private static String allLaunchable(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(main, 0);
        List<String> lines = new ArrayList<>();
        for (ResolveInfo ri : list) {
            String pkg = ri.activityInfo.packageName;
            String ver = "";
            try {
                ver = " v" + pm.getPackageInfo(pkg, 0).versionName;
            } catch (Throwable ignored) {
            }
            lines.add(ri.loadLabel(pm) + " [" + pkg + "]" + ver);
        }
        Collections.sort(lines, String.CASE_INSENSITIVE_ORDER);
        StringBuilder s = new StringBuilder();
        s.append("Total: ").append(lines.size()).append('\n');
        for (String l : lines) s.append(l).append('\n');
        return s.toString();
    }

    private static String props(Context c) throws Exception {
        Process p = Runtime.getRuntime().exec("getprop");
        BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"));
        StringBuilder s = new StringBuilder();
        String l;
        int count = 0;
        try {
            while ((l = br.readLine()) != null && count < 3000) {
                count++;
                String low = l.toLowerCase(Locale.US);
                if (low.contains("serial") || low.contains("imei") || low.contains("meid") || low.contains("mac")
                        || low.contains("ssid") || low.contains("bt.addr") || low.contains("bluetooth.addr")
                        || low.contains("password") || low.contains("account")) {
                    int idx = l.indexOf("]: [");
                    s.append(idx > 0 ? l.substring(0, idx) + "]: [oculto]" : "[oculto]").append('\n');
                } else {
                    s.append(l).append('\n');
                }
            }
        } finally {
            br.close();
            p.destroy();
        }
        return s.toString();
    }

    // ---------------------------------------------------------------- utilidades

    private static boolean installed(PackageManager pm, String pkg) {
        try {
            pm.getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static List<String> readLines(String path, int max) {
        List<String> out = new ArrayList<>();
        BufferedReader br = null;
        try {
            br = new BufferedReader(new FileReader(path));
            String l;
            while ((l = br.readLine()) != null && out.size() < max) out.add(l);
        } catch (Throwable ignored) {
        } finally {
            if (br != null) try {
                br.close();
            } catch (Throwable ignored) {
            }
        }
        return out;
    }

    private static String gb(long bytes) {
        return String.format(Locale.US, "%.1f GB", bytes / 1073741824.0);
    }

    private static String yn(boolean b) {
        return b ? "sim" : "não";
    }

    public static String formatDuration(long ms) {
        long sec = ms / 1000;
        long d = sec / 86400, h = (sec % 86400) / 3600, m = (sec % 3600) / 60;
        return d + "d " + h + "h " + m + "min";
    }
}
