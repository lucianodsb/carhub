package com.carhub.celular;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;

/** Serviço de acessibilidade mínimo, só para pedir "dividir tela" ao sistema. Não lê a tela. */
public class SplitService extends AccessibilityService {
    private static SplitService instance;

    public static boolean isConnected() {
        return instance != null;
    }

    /** Se o serviço está marcado como ligado nas configurações (independe de o processo estar vivo). */
    public static boolean isEnabledInSettings(Context c) {
        try {
            String list = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (list == null) return false;
            String me = new ComponentName(c, SplitService.class).flattenToString();
            String meShort = new ComponentName(c, SplitService.class).flattenToShortString();
            for (String s : list.split(":")) {
                if (s.equalsIgnoreCase(me) || s.equalsIgnoreCase(meShort)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static boolean toggleSplit() {
        SplitService s = instance;
        return s != null && s.performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN);
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        new Store(this).event("Acessibilidade: serviço CONECTADO");
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        new Store(this).event("Acessibilidade: serviço desconectado (onUnbind)");
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        instance = null;
        new Store(this).event("Acessibilidade: serviço destruído");
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }
}
