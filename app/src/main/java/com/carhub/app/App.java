package com.carhub.app;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

import java.lang.reflect.Method;

/**
 * Início do processo: libera as APIs escondidas do Android 10 (necessárias para pedir tela
 * dividida por código) e passa a registrar quando a tela liga e desliga, já que a central
 * não reinicia, só dorme e acorda.
 */
public class App extends Application {
    public static boolean hiddenApiOk;
    public static String hiddenApiInfo = "";

    @Override
    public void onCreate() {
        super.onCreate();
        Store s = new Store(this);
        exemptHiddenApis();
        s.event("Processo do CarHub iniciado | APIs escondidas liberadas=" + hiddenApiOk
                + (hiddenApiInfo.isEmpty() ? "" : " (" + hiddenApiInfo + ")"));

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_DREAMING_STARTED);
        f.addAction(Intent.ACTION_DREAMING_STOPPED);
        f.addAction(Intent.ACTION_POWER_CONNECTED);
        f.addAction(Intent.ACTION_POWER_DISCONNECTED);
        registerReceiver(new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                Store st = new Store(c);
                st.event("Evento do sistema: " + i.getAction());
                if (Intent.ACTION_SCREEN_ON.equals(i.getAction()) || Intent.ACTION_USER_PRESENT.equals(i.getAction())) {
                    st.putString("last_wake", Store.now() + " (" + i.getAction() + ")");
                }
            }
        }, f);
    }

    /** Truque de "meta-reflexão" que funciona até o Android 10 para usar APIs @hide. */
    private static void exemptHiddenApis() {
        if (Build.VERSION.SDK_INT < 28) {
            hiddenApiOk = true;
            return;
        }
        try {
            Method forName = Class.class.getDeclaredMethod("forName", String.class);
            Method getDeclaredMethod = Class.class.getDeclaredMethod("getDeclaredMethod", String.class, Class[].class);
            Class<?> vmRuntime = (Class<?>) forName.invoke(null, "dalvik.system.VMRuntime");
            Method getRuntime = (Method) getDeclaredMethod.invoke(vmRuntime, "getRuntime", null);
            Method setExemptions = (Method) getDeclaredMethod.invoke(vmRuntime, "setHiddenApiExemptions",
                    new Object[]{new Class[]{String[].class}});
            Object rt = getRuntime.invoke(null);
            setExemptions.invoke(rt, new Object[]{new String[]{"L"}});
            hiddenApiOk = true;
        } catch (Throwable t) {
            hiddenApiOk = false;
            hiddenApiInfo = t.toString();
        }
    }
}
