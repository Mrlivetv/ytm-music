package com.mrlivetv.ytm.download;

import org.json.JSONObject;

/** One downloaded (or downloading) song / video. Persisted as JSON by {@link DownloadStore}. */
public class DownloadItem {
    public String id = "";
    public String videoId = "";
    public String title = "";
    public String uploader = "";
    public String thumbnailUrl = "";
    /** audio | video | video_merge | video_only */
    public String kind = "audio";
    public String qualityLabel = "";
    public String ext = "m4a";
    public String mime = "";
    public int itag = 0;
    public int audioItag = 0;
    public int bitrateKbps = 0;
    public int audioBitrateKbps = 0;
    public long durationSeconds = 0;
    public long sizeHint = 0;
    public String sourceUrl = "";
    public String audioSourceUrl = "";
    public String filePath = "";
    public long sizeBytes = 0;
    public int progress = 0;
    /** queued | downloading | merging | done | failed */
    public String status = "queued";
    public String error = "";
    public long createdAt = System.currentTimeMillis();

    public boolean isDone() { return "done".equals(status); }
    public boolean isActive() {
        return "queued".equals(status) || "downloading".equals(status) || "merging".equals(status);
    }
    public boolean isFailed() { return "failed".equals(status); }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("videoId", videoId);
            o.put("title", title);
            o.put("uploader", uploader);
            o.put("thumbnailUrl", thumbnailUrl);
            o.put("kind", kind);
            o.put("qualityLabel", qualityLabel);
            o.put("ext", ext);
            o.put("mime", mime);
            o.put("itag", itag);
            o.put("audioItag", audioItag);
            o.put("bitrateKbps", bitrateKbps);
            o.put("audioBitrateKbps", audioBitrateKbps);
            o.put("durationSeconds", durationSeconds);
            o.put("sizeHint", sizeHint);
            o.put("sourceUrl", sourceUrl);
            o.put("audioSourceUrl", audioSourceUrl);
            o.put("filePath", filePath);
            o.put("sizeBytes", sizeBytes);
            o.put("progress", progress);
            o.put("status", status);
            o.put("error", error);
            o.put("createdAt", createdAt);
        } catch (Exception ignored) {}
        return o;
    }

    public static DownloadItem fromJson(JSONObject o) {
        DownloadItem d = new DownloadItem();
        d.id = o.optString("id", "");
        d.videoId = o.optString("videoId", "");
        d.title = o.optString("title", "");
        d.uploader = o.optString("uploader", "");
        d.thumbnailUrl = o.optString("thumbnailUrl", "");
        d.kind = o.optString("kind", "audio");
        d.qualityLabel = o.optString("qualityLabel", "");
        d.ext = o.optString("ext", "m4a");
        d.mime = o.optString("mime", "");
        d.itag = o.optInt("itag", 0);
        d.audioItag = o.optInt("audioItag", 0);
        d.bitrateKbps = o.optInt("bitrateKbps", 0);
        d.audioBitrateKbps = o.optInt("audioBitrateKbps", 0);
        d.durationSeconds = o.optLong("durationSeconds", 0);
        d.sizeHint = o.optLong("sizeHint", 0);
        d.sourceUrl = o.optString("sourceUrl", "");
        d.audioSourceUrl = o.optString("audioSourceUrl", "");
        d.filePath = o.optString("filePath", "");
        d.sizeBytes = o.optLong("sizeBytes", 0);
        d.progress = o.optInt("progress", 0);
        d.status = o.optString("status", "failed");
        d.error = o.optString("error", "");
        d.createdAt = o.optLong("createdAt", 0);
        return d;
    }
}
