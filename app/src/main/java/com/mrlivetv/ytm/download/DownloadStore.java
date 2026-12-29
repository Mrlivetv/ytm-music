package com.mrlivetv.ytm.download;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/** Process-wide download index stored in files/downloads/index.json. */
public final class DownloadStore {
    public interface Listener { void onDownloadsChanged(); }

    private static DownloadStore instance;

    private final File dir;
    private final File indexFile;
    private final Map<String, DownloadItem> items = new LinkedHashMap<>();
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    public static synchronized DownloadStore get(Context ctx) {
        if (instance == null) instance = new DownloadStore(ctx.getApplicationContext());
        return instance;
    }

    private DownloadStore(Context app) {
        dir = new File(app.getFilesDir(), "downloads");
        if (!dir.exists()) dir.mkdirs();
        indexFile = new File(dir, "index.json");
        load();
    }

    public File dir() { return dir; }

    public synchronized void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public synchronized void removeListener(Listener l) {
        listeners.remove(l);
    }

    private void notifyListeners() {
        for (Listener l : listeners) {
            try { l.onDownloadsChanged(); } catch (Exception ignored) {}
        }
    }

    private void load() {
        try {
            if (!indexFile.exists()) return;
            String text = new String(Files.readAllBytes(indexFile.toPath()), StandardCharsets.UTF_8);
            JSONArray arr = new JSONArray(text);
            boolean dirty = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                DownloadItem item = DownloadItem.fromJson(o);
                if (item.id == null || item.id.isEmpty()) continue;
                if (item.isActive()) {
                    item.status = "failed";
                    item.error = "Interrupted before completion";
                    dirty = true;
                }
                items.put(item.id, item);
            }
            if (dirty) saveLocked();
        } catch (Exception ignored) {}
    }

    private void saveLocked() {
        try {
            JSONArray arr = new JSONArray();
            for (DownloadItem item : items.values()) arr.put(item.toJson());
            File tmp = new File(dir, "index.json.tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(arr.toString().getBytes(StandardCharsets.UTF_8));
                fos.flush();
            }
            if (indexFile.exists()) indexFile.delete();
            if (!tmp.renameTo(indexFile)) {
                Files.write(indexFile.toPath(), arr.toString().getBytes(StandardCharsets.UTF_8));
                tmp.delete();
            }
        } catch (Exception ignored) {}
    }

    public synchronized List<DownloadItem> getAll() {
        List<DownloadItem> list = new ArrayList<>(items.values());
        Collections.sort(list, (a, b) -> Long.compare(b.createdAt, a.createdAt));
        return list;
    }

    public synchronized List<DownloadItem> getDone() {
        List<DownloadItem> list = new ArrayList<>();
        for (DownloadItem it : items.values()) {
            if (it.isDone() && it.filePath != null && new File(it.filePath).exists()) list.add(it);
        }
        Collections.sort(list, new Comparator<DownloadItem>() {
            @Override public int compare(DownloadItem a, DownloadItem b) {
                return Long.compare(b.createdAt, a.createdAt);
            }
        });
        return list;
    }

    public synchronized DownloadItem get(String id) {
        if (id == null) return null;
        DownloadItem it = items.get(id);
        return it;
    }

    public synchronized void upsert(DownloadItem item) {
        if (item == null || item.id == null || item.id.isEmpty()) return;
        items.put(item.id, item);
        saveLocked();
        notifyListeners();
    }

    public synchronized void remove(String id) {
        DownloadItem it = items.remove(id);
        if (it != null) {
            deleteFileQuietly(it.filePath);
            saveLocked();
            notifyListeners();
        }
    }

    public synchronized void removeAll() {
        for (DownloadItem it : items.values()) deleteFileQuietly(it.filePath);
        items.clear();
        saveLocked();
        notifyListeners();
    }

    public synchronized long totalDoneBytes() {
        long total = 0;
        for (DownloadItem it : items.values()) {
            if (it.isDone()) total += Math.max(0, it.sizeBytes);
        }
        return total;
    }

    private static void deleteFileQuietly(String path) {
        if (path == null || path.isEmpty()) return;
        try {
            File f = new File(path);
            if (f.exists()) f.delete();
        } catch (Exception ignored) {}
    }
}
