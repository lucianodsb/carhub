package com.carhub.diagnostico;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Testa vídeo do YouTube dentro de um app próprio: player embutido ou o site mobile inteiro. */
public class WebTestActivity extends Activity {
    // Big Buck Bunny (Blender Foundation, licença Creative Commons), liberado para incorporação.
    private static final String VIDEO_ID = "aqz-KE-bpKQ";

    private WebView web;
    private FrameLayout frame;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;
    private TextView status;
    private Store store;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new Store(this);
        final String mode = getIntent().getStringExtra("mode");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        Button back = new Button(this);
        back.setText("← Voltar ao diagnóstico");
        back.setAllCaps(false);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        bar.addView(back);
        status = new TextView(this);
        status.setText("  Carregando...");
        status.setTextSize(14);
        bar.addView(status);
        root.addView(bar);

        frame = new FrameLayout(this);
        root.addView(frame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        web = new WebView(this);
        frame.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                status.setText("  Carregado: " + url);
            }

            @SuppressWarnings("deprecation")
            @Override
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                status.setText("  ERRO " + errorCode + ": " + description);
                store.event("WebView erro " + errorCode + " (" + description + ") em " + failingUrl);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                customView = view;
                customCallback = callback;
                frame.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                web.setVisibility(View.GONE);
                store.event("WebView entrou em tela cheia");
            }

            @Override
            public void onHideCustomView() {
                hideCustom();
            }
        });

        store.event("WebView aberto, modo=" + mode + " | UA=" + s.getUserAgentString());

        if ("embed".equals(mode)) {
            String html = "<!DOCTYPE html><html><head>"
                    + "<meta name='viewport' content='width=device-width,initial-scale=1'>"
                    + "<style>html,body{margin:0;background:#000;height:100%}iframe{border:0;width:100%;height:100%}</style>"
                    + "</head><body>"
                    + "<iframe src='https://www.youtube.com/embed/" + VIDEO_ID + "?autoplay=1&playsinline=1&rel=0' "
                    + "allow='autoplay; encrypted-media; fullscreen; picture-in-picture' allowfullscreen></iframe>"
                    + "</body></html>";
            web.loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "utf-8", null);
        } else {
            web.loadUrl("https://m.youtube.com");
        }
    }

    private void hideCustom() {
        if (customView != null) {
            frame.removeView(customView);
            customView = null;
            web.setVisibility(View.VISIBLE);
            if (customCallback != null) customCallback.onCustomViewHidden();
            customCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (customView != null) {
            hideCustom();
        } else if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
