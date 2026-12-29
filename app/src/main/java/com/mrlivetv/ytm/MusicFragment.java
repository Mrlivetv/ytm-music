package com.mrlivetv.ytm;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import com.google.android.material.button.MaterialButton;
import com.mrlivetv.ytm.download.Extractor;

import org.json.JSONArray;

import java.util.Collections;

/**
 * The Music tab: the real YouTube Music web player inside a WebView, tuned for background play.
 * When the user opens a song, a download bar appears at the top and opens {@link DownloadDialog}.
 */
public class MusicFragment extends Fragment {
    public static final String HOME = "https://music.youtube.com/";
    public static final String UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36";

    /**
     * Best-effort Page Visibility spoof so the web player keeps playing when YTM is in the background.
     * Combined with the WebView staying alive in the activity this keeps music running with the screen off.
     */
    private static final String BG_PLAY_JS =
            "(function(){" +
            "  try {" +
            "    var def = function(obj, prop, val){" +
            "      try { Object.defineProperty(obj, prop, { get: function(){ return val; }, configurable: true }); } catch(e){}" +
            "    };" +
            "    def(Document.prototype, 'hidden', false);" +
            "    def(Document.prototype, 'visibilityState', 'visible');" +
            "    def(Document.prototype, 'webkitHidden', false);" +
            "    def(Document.prototype, 'webkitVisibilityState', 'visible');" +
            "    def(Document, 'hidden', false);" +
            "    def(Document, 'visibilityState', 'visible');" +
            "    var origAdd = EventTarget.prototype.addEventListener;" +
            "    EventTarget.prototype.addEventListener = function(type, listener, opts) {" +
            "      if ((type === 'visibilitychange' || type === 'webkitvisibilitychange') && (this === document || this === window)) return;" +
            "      return origAdd.call(this, type, listener, opts);" +
            "    };" +
            "  } catch(e) {}" +
            "})();";

    private WebView webView;
    private SwipeRefreshLayout swipe;
    private View downloadBar;
    private TextView downloadTitle;
    private String currentVideoId;
    private String currentTitle = "";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_music, container, false);
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Prefs.init(requireContext());
        webView = view.findViewById(R.id.webview);
        swipe = view.findViewById(R.id.swipe);
        downloadBar = view.findViewById(R.id.download_bar);
        downloadTitle = view.findViewById(R.id.download_title);
        MaterialButton downloadButton = view.findViewById(R.id.download_button);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setUserAgentString(UA);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(webView, true);

        webView.setBackgroundColor(Color.BLACK);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView v, String url) {
                if (swipe != null) swipe.setRefreshing(false);
                updateDownloadBar(url);
            }

            @Override
            public void doUpdateVisitedHistory(WebView v, String url, boolean isReload) {
                updateDownloadBar(url);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme();
                if (scheme != null && !scheme.startsWith("http")) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (Exception ignored) {}
                    return true;
                }
                return false;
            }
        });

        if (Prefs.isBackgroundPlay() && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            try {
                WebViewCompat.addDocumentStartJavaScript(webView, BG_PLAY_JS, Collections.singleton("*"));
            } catch (Exception ignored) {}
        }

        swipe.setOnRefreshListener(() -> webView.reload());
        downloadButton.setOnClickListener(v -> {
            String id = currentVideoId;
            if (id != null) {
                DownloadDialog.show(requireContext(), "https://www.youtube.com/watch?v=" + id, currentTitle);
            }
        });

        if (savedInstanceState == null || webView.restoreState(savedInstanceState) == null) {
            webView.loadUrl(HOME);
        }
    }

    private void updateDownloadBar(String url) {
        if (webView == null || downloadBar == null) return;
        String id = Extractor.videoIdFromUrl(url);
        currentVideoId = id;
        currentTitle = "";
        if (id == null) {
            downloadBar.setVisibility(View.GONE);
            return;
        }
        downloadBar.setVisibility(View.VISIBLE);
        downloadTitle.setText("Loading title…");
        webView.evaluateJavascript("(document.title || '')", value -> {
            if (webView == null || downloadTitle == null) return;
            String t = unquote(value);
            if (t.endsWith(" - YouTube Music")) t = t.substring(0, t.length() - " - YouTube Music".length());
            else if (t.endsWith(" - YouTube")) t = t.substring(0, t.length() - " - YouTube".length());
            currentTitle = t.trim();
            String label = currentTitle.isEmpty() ? "YouTube video" : currentTitle;
            if (currentVideoId != null) downloadTitle.setText(label);
        });
    }

    private static String unquote(String json) {
        if (json == null || "null".equals(json)) return "";
        try {
            return new JSONArray("[" + json + "]").getString(0);
        } catch (Exception e) {
            return json.replace("\"", "");
        }
    }

    public boolean canGoBack() {
        return webView != null && webView.canGoBack();
    }

    public void goBack() {
        if (webView != null) webView.goBack();
    }

    public void loadHome() {
        if (webView != null) {
            downloadBar.setVisibility(View.GONE);
            currentVideoId = null;
            webView.loadUrl(HOME);
        }
    }

    public void clearWebCache() {
        if (webView != null) webView.clearCache(true);
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) webView.saveState(outState);
    }

    @Override
    public void onDestroyView() {
        if (webView != null) {
            try {
                webView.stopLoading();
                webView.setWebChromeClient(null);
                webView.setWebViewClient(new WebViewClient());
                webView.loadUrl("about:blank");
                webView.destroy();
            } catch (Exception ignored) {}
            webView = null;
        }
        super.onDestroyView();
    }
}
