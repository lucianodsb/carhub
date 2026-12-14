package com.carhub.celular;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Guarda respostas dos testes e um histórico de eventos, que sobrevivem a reinícios do app e da central. */
public class Store {
    private static final int MAX_EVENTS_CHARS = 30000;
    private final SharedPreferences p;

    public Store(Context c) {
        p = c.getApplicationContext().getSharedPreferences("carhub", Context.MODE_PRIVATE);
    }

    public static String now() {
        return new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(new Date());
    }

    public void answer(String key, String value, String note) {
        p.edit()
                .putString("ans_" + key, value + "  (" + now() + ")")
                .putString("note_" + key, note == null ? "" : note)
                .apply();
        event("Resposta [" + key + "] = " + value + (note == null || note.isEmpty() ? "" : " | obs: " + note));
    }

    public String answer(String key) {
        return p.getString("ans_" + key, null);
    }

    public String note(String key) {
        return p.getString("note_" + key, "");
    }

    public synchronized void event(String e) {
        writeEvent(e, false);
    }

    /** Versão síncrona, usada quando o app está para fechar por erro. */
    public synchronized void eventNow(String e) {
        writeEvent(e, true);
    }

    private void writeEvent(String e, boolean sync) {
        String old = p.getString("events", "");
        String n = old + now() + "  " + e + "\n";
        if (n.length() > MAX_EVENTS_CHARS) n = n.substring(n.length() - MAX_EVENTS_CHARS);
        SharedPreferences.Editor ed = p.edit().putString("events", n);
        if (sync) ed.commit(); else ed.apply();
    }

    public String events() {
        return p.getString("events", "");
    }

    public boolean getBool(String k) {
        return p.getBoolean(k, false);
    }

    public void putBool(String k, boolean v) {
        p.edit().putBoolean(k, v).apply();
    }

    public String getString(String k) {
        return p.getString(k, null);
    }

    public void putString(String k, String v) {
        p.edit().putString(k, v).apply();
    }

    public void putStringNow(String k, String v) {
        p.edit().putString(k, v).commit();
    }

    public boolean has(String k) {
        return p.contains(k);
    }

    public void clearAll() {
        p.edit().clear().commit();
    }
}
