package com.mrlivetv.ytm;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.webkit.CookieManager;

/**
 * Imports YouTube / Google cookies into the WebView cookie jar.
 *
 * Accepted formats:
 *  - Netscape cookies.txt lines: domain \t flag \t path \t secure \t expiry \t name \t value
 *  - A raw "Cookie:" header value: NAME=value; NAME2=value2
 */
public final class CookieImporter {
    private CookieImporter() {}

    public static int importCookies(Context ctx, String text) {
        if (text == null || text.trim().isEmpty()) return 0;

        // CookieManager is safest when touched from the main thread.
        if (Looper.myLooper() != Looper.getMainLooper()) {
            final int[] count = {0};
            Handler h = new Handler(Looper.getMainLooper());
            Object lock = new Object();
            final boolean[] done = {false};
            h.post(() -> {
                count[0] = importOnMain(ctx, text);
                synchronized (lock) {
                    done[0] = true;
                    lock.notifyAll();
                }
            });
            synchronized (lock) {
                while (!done[0]) {
                    try { lock.wait(5000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); break; }
                }
            }
            return count[0];
        }
        return importOnMain(ctx, text);
    }

    private static int importOnMain(Context ctx, String text) {
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        int count = 0;
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#HttpOnly_")) line = line.substring("#HttpOnly_".length());
            if (line.startsWith("#")) continue;

            String[] cols = line.split("\t");
            if (cols.length >= 7) {
                String domain = cols[0].trim();
                String name = cols[5].trim();
                String value = cols[6].trim();
                if (domain.isEmpty() || name.isEmpty()) continue;
                setCookie(cm, domain, name, value);
                count++;
            } else if (line.contains("=")) {
                for (String part : line.split(";")) {
                    String p = part.trim();
                    int eq = p.indexOf('=');
                    if (eq <= 0) continue;
                    String name = p.substring(0, eq).trim();
                    String value = p.substring(eq + 1).trim();
                    if (name.isEmpty()) continue;
                    setCookie(cm, ".youtube.com", name, value);
                    setCookie(cm, ".google.com", name, value);
                    count++;
                }
            }
        }
        cm.flush();
        return count;
    }

    private static void setCookie(CookieManager cm, String domain, String name, String value) {
        String d = domain.startsWith(".") ? domain.substring(1) : domain;
        String url = "https://" + d + "/";
        String cookie = name + "=" + value + "; Domain=" + (domain.startsWith(".") ? domain : "." + domain) + "; Path=/; Secure";
        try {
            cm.setCookie(url, cookie);
        } catch (Exception ignored) {}
    }

    public static boolean hasYouTubeCookies() {
        try {
            CookieManager cm = CookieManager.getInstance();
            String c = cm.getCookie("https://music.youtube.com");
            if (TextUtils.isEmpty(c)) c = cm.getCookie("https://www.youtube.com");
            if (TextUtils.isEmpty(c)) return false;
            return c.contains("SID") || c.contains("LOGIN_INFO") || c.contains("SAPISID");
        } catch (Exception e) {
            return false;
        }
    }

    public static void clearAll() {
        try {
            CookieManager cm = CookieManager.getInstance();
            cm.removeAllCookies(null);
            cm.flush();
        } catch (Exception ignored) {}
    }
}
