package com.carhub.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Gaveta com todos os apps. Toque abre; toque longo dá opções (abrir ao lado, usar como vídeo/mapa). */
public class AppsActivity extends Activity {

    public static class AppItem {
        public String pkg, label;
        public Drawable icon;
    }

    public static List<AppItem> loadApps(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<AppItem> out = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (ResolveInfo ri : pm.queryIntentActivities(i, 0)) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(c.getPackageName()) || seen.contains(pkg)) continue;
            seen.add(pkg);
            AppItem a = new AppItem();
            a.pkg = pkg;
            a.label = String.valueOf(ri.loadLabel(pm));
            a.icon = ri.loadIcon(pm);
            out.add(a);
        }
        final Collator col = Collator.getInstance();
        Collections.sort(out, new Comparator<AppItem>() {
            public int compare(AppItem x, AppItem y) {
                return col.compare(x.label, y.label);
            }
        });
        return out;
    }

    private List<AppItem> apps;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        apps = loadApps(this);
        LinearLayout root = Ui.col(this);
        root.setBackgroundColor(Ui.BG);
        int p = Ui.dp(this, 12);
        root.setPadding(p, p, p, p);
        LinearLayout top = Ui.row(this);
        top.addView(Ui.button(this, "‹ Voltar", Ui.CARD, new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        }), Ui.wrap(this, 4));
        top.addView(Ui.text(this, "Todos os apps   (segure um app para mais opções)", 18, Ui.MUTED, false),
                Ui.wrap(this, 8));
        root.addView(top);

        GridView g = new GridView(this);
        g.setNumColumns(GridView.AUTO_FIT);
        g.setColumnWidth(Ui.dp(this, 130));
        g.setVerticalSpacing(Ui.dp(this, 8));
        g.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        g.setAdapter(new BaseAdapter() {
            public int getCount() {
                return apps.size();
            }

            public Object getItem(int i) {
                return apps.get(i);
            }

            public long getItemId(int i) {
                return i;
            }

            public View getView(int i, View v, ViewGroup parent) {
                LinearLayout cell = Ui.col(AppsActivity.this);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(0, Ui.dp(AppsActivity.this, 8), 0, Ui.dp(AppsActivity.this, 8));
                ImageView iv = new ImageView(AppsActivity.this);
                iv.setImageDrawable(apps.get(i).icon);
                int s = Ui.dp(AppsActivity.this, 64);
                cell.addView(iv, new LinearLayout.LayoutParams(s, s));
                TextView t = Ui.text(AppsActivity.this, apps.get(i).label, 15, Ui.TEXT, false);
                t.setGravity(Gravity.CENTER);
                t.setMaxLines(2);
                cell.addView(t);
                return cell;
            }
        });
        g.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> parent, View view, int i, long id) {
                Launcher.open(AppsActivity.this, apps.get(i).pkg);
            }
        });
        g.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> parent, View view, int i, long id) {
                options(apps.get(i));
                return true;
            }
        });
        root.addView(g, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
    }

    private void options(final AppItem a) {
        String[] opts = {"Abrir", "Abrir na outra metade (tela já dividida)", "Usar como app de vídeo",
                "Usar como app de mapa", "Abrir com o mapa ao lado"};
        new AlertDialog.Builder(this).setTitle(a.label).setItems(opts, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int w) {
                Store s = new Store(AppsActivity.this);
                switch (w) {
                    case 0:
                        Launcher.open(AppsActivity.this, a.pkg);
                        break;
                    case 1:
                        Launcher.openAdjacent(AppsActivity.this, a.pkg);
                        break;
                    case 2:
                        s.putString("video_pkg", a.pkg);
                        s.event("App de vídeo: " + a.pkg);
                        Launcher.toast(AppsActivity.this, a.label + " agora é o app de vídeo");
                        break;
                    case 3:
                        s.putString("map_pkg", a.pkg);
                        s.event("App de mapa: " + a.pkg);
                        Launcher.toast(AppsActivity.this, a.label + " agora é o app de mapa");
                        break;
                    default:
                        Launcher.startPair(AppsActivity.this, a.pkg, Launcher.mapPkg(AppsActivity.this));
                }
            }
        }).show();
    }
}
