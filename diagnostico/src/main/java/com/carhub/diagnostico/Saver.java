package com.carhub.diagnostico;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;

/** Salva o log em todos os lugares possíveis, para não depender de um só funcionar. */
public class Saver {
    public static final String FILE_NAME = "diagnostico_central.txt";

    public static synchronized List<String> autoSave(Context c, String text) {
        List<String> ok = new ArrayList<>();

        // 1) Pasta do app em cada armazenamento (interno, cartão, pendrive). Não precisa de permissão.
        File[] dirs = null;
        try {
            dirs = c.getExternalFilesDirs(null);
        } catch (Throwable ignored) {
        }
        if (dirs != null) {
            for (File d : dirs) {
                if (d == null) continue;
                File f = new File(d, FILE_NAME);
                if (write(f, text)) ok.add(f.getAbsolutePath());
            }
        }

        // 2) Pasta Download pública.
        try {
            File dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            File f = new File(dl, FILE_NAME);
            if (write(f, text)) ok.add(f.getAbsolutePath());
        } catch (Throwable ignored) {
        }

        // 3) Raiz de cada armazenamento removível (algumas centrais liberam, outras não).
        if (dirs != null) {
            String primary = "";
            try {
                primary = Environment.getExternalStorageDirectory().getAbsolutePath();
            } catch (Throwable ignored) {
            }
            for (File d : dirs) {
                if (d == null) continue;
                String path = d.getAbsolutePath();
                int idx = path.indexOf("/Android/data/");
                if (idx <= 0) continue;
                String rootPath = path.substring(0, idx);
                if (rootPath.equals(primary)) continue;
                File f = new File(rootPath, FILE_NAME);
                if (write(f, text)) ok.add(f.getAbsolutePath());
            }
        }
        return ok;
    }

    private static boolean write(File f, String text) {
        try {
            File parent = f.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            Writer w = new OutputStreamWriter(new FileOutputStream(f), "UTF-8");
            try {
                w.write(text);
            } finally {
                w.close();
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void writeTo(OutputStream os, String text) throws Exception {
        Writer w = new OutputStreamWriter(os, "UTF-8");
        try {
            w.write(text);
        } finally {
            w.close();
        }
    }
}
