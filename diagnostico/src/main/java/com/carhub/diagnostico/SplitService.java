package com.carhub.diagnostico;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Build;
import android.view.accessibility.AccessibilityEvent;

/**
 * Serviço de acessibilidade mínimo. Serve só para pedir ao sistema "entre em tela dividida",
 * que é o jeito que um launcher consegue dividir a tela sozinho em muitas versões do Android.
 */
public class SplitService extends AccessibilityService {
    private static SplitService instance;

    public static boolean isOn() {
        return instance != null;
    }

    public static boolean toggleSplit() {
        SplitService s = instance;
        if (s == null || Build.VERSION.SDK_INT < 24) return false;
        return s.performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN);
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        new Store(this).event("Serviço de acessibilidade CONECTADO");
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        new Store(this).event("Serviço de acessibilidade desconectado");
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Não lê nada da tela.
    }

    @Override
    public void onInterrupt() {
    }
}
