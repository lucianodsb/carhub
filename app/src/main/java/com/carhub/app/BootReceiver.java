package com.carhub.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Só registra no log: serve para descobrir se a central reinicia de verdade ou só dorme. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        Store s = new Store(c);
        s.event("Evento de energia: " + i.getAction());
        if (!"android.intent.action.ACTION_SHUTDOWN".equals(i.getAction())) {
            s.putString("last_boot", Store.now());
        }
    }
}
