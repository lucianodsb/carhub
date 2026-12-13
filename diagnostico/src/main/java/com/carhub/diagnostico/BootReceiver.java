package com.carhub.diagnostico;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Registra quando a central realmente reinicia. Muitas centrais só "dormem" quando o carro desliga,
 * e aí este aviso nunca chega: isso muda como o app final vai abrir sozinho.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        Store s = new Store(c);
        String action = intent == null ? "?" : intent.getAction();
        s.putString("boot_received_at", Store.now() + " (" + action + ")");
        s.event("Central LIGOU / reiniciou: recebido " + action);
        if (s.getBool("boot_test")) {
            try {
                Intent a = new Intent(c, MainActivity.class);
                a.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                a.putExtra("fromBoot", true);
                c.startActivity(a);
                s.event("Pedido para abrir o app após ligar: enviado sem erro");
            } catch (Throwable t) {
                s.event("Pedido para abrir o app após ligar: ERRO " + t);
            }
        }
    }
}
