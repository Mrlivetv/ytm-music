package com.mrlivetv.ytm;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;

/** Opens YouTube Music inside a WebView so the user can sign in with their Google account. */
public class LoginWebActivity extends AppCompatActivity {
    private WebView web;
    private TextView hint;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        Prefs.init(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login_web);
        web = findViewById(R.id.login_web);
        hint = findViewById(R.id.hint);
        MaterialButton done = findViewById(R.id.done_button);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setUserAgentString(MusicFragment.UA);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);

        web.setBackgroundColor(Color.BLACK);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                CookieManager.getInstance().flush();
                if (CookieImporter.hasYouTubeCookies()) {
                    Prefs.setSignedIn(true);
                    if (Prefs.getAccountName().isEmpty()) Prefs.setAccountName("YouTube account");
                    if (hint != null) hint.setText("YouTube cookies detected — tap Done to finish.");
                }
            }
        });

        web.loadUrl(MusicFragment.HOME);
        done.setOnClickListener(v -> finishSignIn());
    }

    private void finishSignIn() {
        CookieManager.getInstance().flush();
        if (CookieImporter.hasYouTubeCookies()) {
            Prefs.setSignedIn(true);
            if (Prefs.getAccountName().isEmpty()) Prefs.setAccountName("YouTube account");
            setResult(RESULT_OK);
            finish();
        } else {
            Toast.makeText(this, "Not signed in yet. Complete Google sign-in, or go back and use “Import cookies.txt”.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try { CookieManager.getInstance().flush(); } catch (Exception ignored) {}
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            try {
                web.stopLoading();
                web.destroy();
            } catch (Exception ignored) {}
            web = null;
        }
        super.onDestroy();
    }
}
