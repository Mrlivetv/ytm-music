package com.mrlivetv.ytm.download;

import androidx.annotation.NonNull;

import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;

/** OkHttp-backed HTTP client for NewPipeExtractor. */
public class ExtractorDownloader extends Downloader {
    public static final String USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36";

    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build();

    @Override
    public Response execute(@NonNull Request request) throws IOException, ReCaptchaException {
        String method = request.httpMethod();
        String url = request.url();
        Map<String, List<String>> headers = request.headers();
        byte[] data = request.dataToSend();

        okhttp3.Request.Builder rb = new okhttp3.Request.Builder().url(url);
        String contentType = null;
        if (headers != null) {
            for (Map.Entry<String, List<String>> e : headers.entrySet()) {
                String key = e.getKey();
                if (key == null || e.getValue() == null) continue;
                if ("Content-Type".equalsIgnoreCase(key)) {
                    if (!e.getValue().isEmpty()) contentType = e.getValue().get(0);
                    continue;
                }
                if ("Content-Length".equalsIgnoreCase(key)) continue;
                for (String v : e.getValue()) rb.addHeader(key, v);
            }
        }
        if (contentType == null) contentType = "application/json";

        if ("POST".equalsIgnoreCase(method)) {
            byte[] body = data == null ? new byte[0] : data;
            rb.post(RequestBody.create(MediaType.parse(contentType), body));
        } else if ("HEAD".equalsIgnoreCase(method)) {
            rb.head();
        } else if ("PUT".equalsIgnoreCase(method)) {
            byte[] body = data == null ? new byte[0] : data;
            rb.put(RequestBody.create(MediaType.parse(contentType), body));
        } else if (!"GET".equalsIgnoreCase(method)) {
            rb.method(method, null);
        }

        try (okhttp3.Response resp = client.newCall(rb.build()).execute()) {
            ResponseBody respBody = resp.body();
            String bodyStr = respBody != null ? respBody.string() : "";
            Map<String, List<String>> respHeaders = new HashMap<>();
            for (String name : resp.headers().names()) {
                respHeaders.put(name, new ArrayList<>(resp.headers().values(name)));
            }
            String latest = resp.request().url().toString();
            return new Response(resp.code(), resp.message(), respHeaders, bodyStr, latest);
        }
    }
}
