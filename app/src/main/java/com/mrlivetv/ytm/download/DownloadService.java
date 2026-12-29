package com.mrlivetv.ytm.download;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

import com.mrlivetv.ytm.MainActivity;
import com.mrlivetv.ytm.R;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.ResponseBody;

/**
 * Foreground service that downloads a queue of items sequentially.
 * Items are read from / updated in {@link DownloadStore}; callers only pass the item id.
 */
public class DownloadService extends Service {
    public static final String EXTRA_ID = "com.mrlivetv.ytm.extra.DOWNLOAD_ID";
    private static final String CHANNEL_ID = "ytm_downloads";
    private static final int NOTIF_ID = 1001;
    private static final String UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36";

    private final Object lock = new Object();
    private final ArrayDeque<String> queue = new ArrayDeque<>();
    private boolean running = false;
    private ExecutorService executor;
    private OkHttpClient http;
    private NotificationManager nm;

    public static void start(Context ctx, String itemId) {
        Intent i = new Intent(ctx, DownloadService.class);
        i.putExtra(EXTRA_ID, itemId);
        ContextCompat.startForegroundService(ctx, i);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        executor = Executors.newSingleThreadExecutor();
        http = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .followRedirects(true)
                .retryOnConnectionFailure(true)
                .build();
        nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        ensureChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || !intent.hasExtra(EXTRA_ID)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        String id = intent.getStringExtra(EXTRA_ID);
        if (id == null || id.isEmpty()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        boolean startWorker = false;
        synchronized (lock) {
            if (!queue.contains(id)) queue.add(id);
            if (!running) {
                running = true;
                startWorker = true;
            }
        }
        if (startWorker) {
            startInForeground("Preparing download…", 0, true);
            executor.execute(this::processQueue);
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (executor != null) executor.shutdownNow();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ---------------------------------------------------------------------------------------

    private void processQueue() {
        DownloadStore store = DownloadStore.get(this);
        while (true) {
            String id;
            synchronized (lock) {
                if (queue.isEmpty()) {
                    running = false;
                    break;
                }
                id = queue.poll();
            }
            DownloadItem item = store.get(id);
            if (item == null || item.isDone()) continue;
            try {
                download(store, item);
            } catch (Exception e) {
                item.status = "failed";
                item.error = friendly(e);
                store.upsert(item);
            }
        }
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
        } catch (Exception ignored) {}
        stopSelf();
    }

    private void download(DownloadStore store, DownloadItem item) throws Exception {
        File dir = store.dir();
        store.upsert(item);
        item.status = "downloading";
        item.progress = 0;
        item.error = "";
        store.upsert(item);

        String ext = item.ext == null || item.ext.isEmpty() ? "bin" : item.ext;
        if ("video_merge".equals(item.kind) && item.audioSourceUrl != null && !item.audioSourceUrl.isEmpty()) {
            File vTmp = new File(dir, item.id + ".video." + ext);
            File aTmp = new File(dir, item.id + ".audio.m4a");
            fetch(item.sourceUrl, vTmp, item, 0, 76, "Downloading video");
            fetch(item.audioSourceUrl, aTmp, item, 76, 90, "Downloading audio track");

            item.status = "merging";
            item.progress = 95;
            store.upsert(item);
            notifyProgress("Merging audio + video…", 95, false);

            File out = new File(dir, item.id + ".mp4");
            try {
                Mp4Muxer.merge(vTmp.getAbsolutePath(), aTmp.getAbsolutePath(), out.getAbsolutePath());
                vTmp.delete();
                aTmp.delete();
                item.filePath = out.getAbsolutePath();
                item.ext = "mp4";
            } catch (Exception mergeError) {
                // Merge failed: keep the high quality video (silent) instead of losing the download.
                File fallback = new File(dir, item.id + "_video_only." + ext);
                if (fallback.exists()) fallback.delete();
                aTmp.delete();
                if (vTmp.exists() && vTmp.renameTo(fallback)) {
                    item.filePath = fallback.getAbsolutePath();
                    item.qualityLabel = item.qualityLabel + " (video only — audio merge failed)";
                } else {
                    throw mergeError;
                }
            }
        } else {
            File target = new File(dir, item.id + "." + ext);
            fetch(item.sourceUrl, target, item, 0, 100, "Downloading");
            item.filePath = target.getAbsolutePath();
        }

        File f = new File(item.filePath);
        item.sizeBytes = f.exists() ? f.length() : 0;
        if (item.sizeBytes <= 0) throw new IOException("Downloaded file is empty");
        item.progress = 100;
        item.status = "done";
        item.error = "";
        store.upsert(item);
    }

    private void fetch(String url, File target, DownloadItem item, int baseProgress, int endProgress, String notifText)
            throws IOException {
        DownloadStore store = DownloadStore.get(this);
        File part = new File(target.getAbsolutePath() + ".part");
        if (part.exists()) part.delete();
        if (target.exists()) target.delete();

        Request req = new Request.Builder().url(url).header("User-Agent", UA).build();
        try (okhttp3.Response resp = http.newCall(req).execute()) {
            if (!resp.isSuccessful()) throw new IOException("Server returned HTTP " + resp.code());
            ResponseBody body = resp.body();
            if (body == null) throw new IOException("Empty response from server");
            long total = body.contentLength();
            if (total <= 0) {
                double span = (endProgress - baseProgress) / 100.0;
                if (item.sizeHint > 0 && span > 0) total = (long) (item.sizeHint * span);
            }
            long done = 0;
            long lastNotify = 0;
            byte[] buf = new byte[64 * 1024];
            try (InputStream in = body.byteStream(); FileOutputStream out = new FileOutputStream(part)) {
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    done += n;
                    long now = System.currentTimeMillis();
                    if (now - lastNotify > 400) {
                        lastNotify = now;
                        int pct = total > 0 ? (int) Math.min(100, done * 100 / total) : 0;
                        int overall = baseProgress + (int) ((endProgress - baseProgress) * (pct / 100.0));
                        item.progress = Math.max(baseProgress, Math.min(endProgress, overall));
                        store.upsert(item);
                        notifyProgress(notifText + (total > 0 ? " · " + pct + "%" : "…"), item.progress, total <= 0);
                    }
                }
                out.flush();
            }
            if (!part.renameTo(target)) throw new IOException("Could not finalise the downloaded file");
        } finally {
            if (part.exists() && !target.exists()) part.delete();
        }
    }

    private static String friendly(Exception e) {
        String m = e.getMessage();
        if (m == null || m.trim().isEmpty()) m = e.getClass().getSimpleName();
        if (m.length() > 180) m = m.substring(0, 180) + "…";
        return m;
    }

    // ---------------------------------------------------------------------------------------
    // Notifications
    // ---------------------------------------------------------------------------------------

    private void ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Progress of YTM downloads");
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification(String text, int progress, boolean indeterminate) {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_download)
                .setContentTitle("YTM download")
                .setContentText(text)
                .setContentIntent(pi)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setProgress(100, Math.max(0, Math.min(100, progress)), indeterminate)
                .build();
    }

    private void startInForeground(String text, int progress, boolean indeterminate) {
        Notification n = buildNotification(text, progress, indeterminate);
        int type = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC : 0;
        try {
            ServiceCompat.startForeground(this, NOTIF_ID, n, type);
        } catch (Exception ignored) {}
    }

    private void notifyProgress(String text, int progress, boolean indeterminate) {
        try {
            nm.notify(NOTIF_ID, buildNotification(text, progress, indeterminate));
        } catch (Exception ignored) {}
    }
}
