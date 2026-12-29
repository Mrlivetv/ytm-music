package com.mrlivetv.ytm.download;

import android.content.Context;
import android.net.Uri;
import android.text.TextUtils;

import org.schabi.newpipe.extractor.Image;
import org.schabi.newpipe.extractor.MediaFormat;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.localization.Localization;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.VideoStream;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Resolves a YouTube / YouTube Music link into a list of downloadable streams using
 * NewPipeExtractor. All extraction happens on the device; no server is involved.
 */
public final class Extractor {
    private Extractor() {}

    private static boolean initialised = false;

    public static synchronized void init(Context ctx) {
        if (initialised) return;
        NewPipe.init(new ExtractorDownloader(), Localization.DEFAULT);
        initialised = true;
    }

    // ---------------------------------------------------------------------------------------
    // URL handling
    // ---------------------------------------------------------------------------------------

    public static String normaliseUrl(String input) {
        if (input == null) return null;
        String s = input.trim();
        if (s.isEmpty()) return null;
        if (s.startsWith("http://") || s.startsWith("https://")) return s;
        if (s.matches("[a-zA-Z0-9_-]{11}")) return "https://www.youtube.com/watch?v=" + s;
        return "https://" + s;
    }

    /** Returns the 11-character video id from any common YouTube / YouTube Music URL, or null. */
    public static String videoIdFromUrl(String url) {
        if (url == null) return null;
        try {
            Uri u = Uri.parse(url.trim());
            String host = u.getHost();
            if (host == null) return null;
            host = host.toLowerCase();
            if (!(host.endsWith("youtube.com") || host.endsWith("youtu.be") || host.endsWith("youtube-nocookie.com"))) {
                return null;
            }
            String v = u.getQueryParameter("v");
            if (!TextUtils.isEmpty(v) && v.length() >= 11) return v.substring(0, 11);
            String path = u.getPath();
            if (path != null) {
                if (path.startsWith("/shorts/") || path.startsWith("/live/") || path.startsWith("/embed/") || path.startsWith("/v/")) {
                    String[] parts = path.split("/");
                    if (parts.length >= 3 && parts[2].length() >= 11) return parts[2].substring(0, 11);
                }
                if (host.endsWith("youtu.be")) {
                    String seg = path.replace("/", "");
                    if (seg.length() >= 11) return seg.substring(0, 11);
                }
            }
            // music.youtube.com/watch?v=... is handled by the "v" query parameter above.
        } catch (Exception ignored) {}
        return null;
    }

    // ---------------------------------------------------------------------------------------
    // Model
    // ---------------------------------------------------------------------------------------

    public static final class QualityOption {
        /** "audio", "video" (progressive with audio), "video_merge" (video-only + audio, muxed) or "video_only". */
        public final String kind;
        public final String url;
        /** Audio stream URL used for video_merge, otherwise null. */
        public final String audioUrl;
        public final int itag;
        public final int audioItag;
        public final String ext;
        public final String mime;
        public final String label;
        public final String group;
        public final int bitrateKbps;
        public final int audioBitrateKbps;
        public final int height;

        QualityOption(String kind, String url, String audioUrl, int itag, int audioItag, String ext, String mime,
                      String label, String group, int bitrateKbps, int audioBitrateKbps, int height) {
            this.kind = kind;
            this.url = url;
            this.audioUrl = audioUrl;
            this.itag = itag;
            this.audioItag = audioItag;
            this.ext = ext;
            this.mime = mime;
            this.label = label;
            this.group = group;
            this.bitrateKbps = bitrateKbps;
            this.audioBitrateKbps = audioBitrateKbps;
            this.height = height;
        }

        public long estimateBytes(long durationSeconds) {
            long kbps = (long) bitrateKbps + (long) audioBitrateKbps;
            if (durationSeconds <= 0 || kbps <= 0) return -1;
            return kbps * 1000L / 8L * durationSeconds;
        }

        public boolean isAudio() { return "audio".equals(kind); }
    }

    public static final class Resolved {
        public String videoId = "";
        public String title = "";
        public String uploader = "";
        public long durationSeconds = 0;
        public String thumbnailUrl = "";
        public final List<QualityOption> audioOptions = new ArrayList<>();
        public final List<QualityOption> videoOptions = new ArrayList<>();

        public List<QualityOption> allOptions() {
            List<QualityOption> all = new ArrayList<>();
            all.addAll(audioOptions);
            all.addAll(videoOptions);
            return all;
        }

        public QualityOption findByItag(int itag) {
            for (QualityOption o : audioOptions) if (o.itag == itag) return o;
            return null;
        }

        /** Default audio option for the given preference: "smallest", "recommended" or "best". */
        public QualityOption defaultAudio(String pref) {
            if (audioOptions.isEmpty()) return null;
            if ("recommended".equals(pref)) {
                QualityOption o = findByItag(140);
                if (o != null) return o;
            }
            if ("best".equals(pref)) {
                QualityOption o = findByItag(251);
                if (o != null) return o;
                QualityOption best = null;
                for (QualityOption a : audioOptions) {
                    if (best == null || a.bitrateKbps > best.bitrateKbps) best = a;
                }
                return best != null ? best : audioOptions.get(0);
            }
            QualityOption o = findByItag(139);
            if (o != null) return o;
            QualityOption smallest = null;
            for (QualityOption a : audioOptions) {
                if (smallest == null || a.bitrateKbps < smallest.bitrateKbps) smallest = a;
            }
            return smallest != null ? smallest : audioOptions.get(0);
        }

        /** Default video option for a preferred height ("360", "720", "1080", "1440", "2160" or "best"). */
        public QualityOption defaultVideo(String heightPref) {
            if (videoOptions.isEmpty()) return null;
            int want;
            try { want = Integer.parseInt(heightPref); } catch (Exception e) { want = 0; }

            QualityOption match = null;
            if (want > 0) {
                // prefer a progressive "with audio" stream for 360/720 when available, else merged.
                for (QualityOption o : videoOptions) {
                    if (o.height == want && ("video".equals(o.kind) || "video_merge".equals(o.kind))) {
                        if (match == null || "video".equals(o.kind)) match = o;
                    }
                }
                if (match == null) {
                    for (QualityOption o : videoOptions) {
                        if (o.height == want) { match = o; break; }
                    }
                }
            }
            if (match != null) return match;
            // fall back: highest merged/muxable option, else highest quality available.
            QualityOption bestMerge = null;
            for (QualityOption o : videoOptions) {
                if ("video_merge".equals(o.kind) || "video".equals(o.kind)) {
                    if (bestMerge == null || o.height > bestMerge.height) bestMerge = o;
                }
            }
            if (bestMerge != null) return bestMerge;
            return videoOptions.get(0);
        }
    }

    // ---------------------------------------------------------------------------------------
    // Resolution
    // ---------------------------------------------------------------------------------------

    public static Resolved resolve(Context ctx, String input) throws Exception {
        init(ctx);
        String videoId = videoIdFromUrl(normaliseUrl(input));
        if (videoId == null) {
            throw new IllegalArgumentException(
                    "Unsupported link. Paste a YouTube song or video link (youtube.com/watch?v=…, youtu.be/… or music.youtube.com/watch?v=…).");
        }
        String watchUrl = "https://www.youtube.com/watch?v=" + videoId;
        StreamInfo info = StreamInfo.getInfo(watchUrl);

        Resolved r = new Resolved();
        r.videoId = videoId;
        r.title = safe(info.getName());
        r.uploader = safe(info.getUploaderName());
        r.durationSeconds = Math.max(0, info.getDuration());
        try {
            List<Image> thumbs = info.getThumbnails();
            if (thumbs != null && !thumbs.isEmpty()) r.thumbnailUrl = safe(thumbs.get(0).getUrl());
        } catch (Exception ignored) {}

        // --- audio-only streams (M4A / WebM audio) ---
        Map<Integer, AudioStream> audioByItag = new LinkedHashMap<>();
        try {
            List<AudioStream> audioStreams = info.getAudioStreams();
            if (audioStreams != null) {
                for (AudioStream as : audioStreams) {
                    if (as == null || !as.isUrl() || TextUtils.isEmpty(as.getContent())) continue;
                    MediaFormat f = as.getFormat();
                    if (f != MediaFormat.M4A && f != MediaFormat.WEBMA_OPUS && f != MediaFormat.WEBMA) continue;
                    int itag = as.getItag();
                    if (itag <= 0 || audioByItag.containsKey(itag)) continue;
                    audioByItag.put(itag, as);
                }
            }
        } catch (Exception ignored) {}

        List<AudioStream> audio = new ArrayList<>(audioByItag.values());
        Collections.sort(audio, (a, b) -> {
            int ra = audioRank(a.getItag());
            int rb = audioRank(b.getItag());
            if (ra != rb) return Integer.compare(ra, rb);
            return Integer.compare(b.getAverageBitrate(), a.getAverageBitrate());
        });

        QualityOption bestM4a = null;
        for (AudioStream as : audio) {
            MediaFormat f = as.getFormat();
            int kbps = kbpsOf(as.getAverageBitrate(), as.getBitrate(), as.getItag());
            String label = "Audio · " + kbps + " kbps · " + f.name;
            if (as.getItag() == 139) label += " — smallest";
            else if (as.getItag() == 140) label += " — recommended";
            QualityOption o = new QualityOption("audio", as.getContent(), null, as.getItag(), 0,
                    f.suffix, f.mimeType, label, "AUDIO ONLY", kbps, 0, 0);
            r.audioOptions.add(o);
            if (f == MediaFormat.M4A && (bestM4a == null || kbps > bestM4a.bitrateKbps)) bestM4a = o;
        }

        // --- progressive video streams (video + audio in one file) ---
        Map<Integer, VideoStream> progByHeight = new LinkedHashMap<>();
        try {
            List<VideoStream> videos = info.getVideoStreams();
            if (videos != null) {
                for (VideoStream vs : videos) {
                    if (vs == null || !vs.isUrl() || TextUtils.isEmpty(vs.getContent())) continue;
                    MediaFormat f = vs.getFormat();
                    if (f == null) continue;
                    int h = parseHeight(vs.getResolution());
                    if (h <= 0) continue;
                    VideoStream prev = progByHeight.get(h);
                    if (prev == null || (prev.getFormat() != MediaFormat.MPEG_4 && f == MediaFormat.MPEG_4)) {
                        progByHeight.put(h, vs);
                    }
                }
            }
        } catch (Exception ignored) {}

        List<Integer> progHeights = new ArrayList<>(progByHeight.keySet());
        Collections.sort(progHeights);
        for (int h : progHeights) {
            VideoStream vs = progByHeight.get(h);
            MediaFormat f = vs.getFormat();
            int kbps = kbpsOf(vs.getBitrate(), 0, vs.getItag());
            String label = "Video · " + h + "p · " + f.name + " (with audio)";
            QualityOption o = new QualityOption("video", vs.getContent(), null, vs.getItag(), 0,
                    f.suffix, f.mimeType, label, "VIDEO WITH AUDIO", kbps, 0, h);
            r.videoOptions.add(o);
        }

        // --- high resolution video-only streams (1080p+) ---
        Map<Integer, VideoStream> voByHeight = new LinkedHashMap<>();
        try {
            List<VideoStream> videoOnly = info.getVideoOnlyStreams();
            if (videoOnly != null) {
                for (VideoStream vs : videoOnly) {
                    if (vs == null || !vs.isUrl() || TextUtils.isEmpty(vs.getContent())) continue;
                    MediaFormat f = vs.getFormat();
                    if (f == null || (f != MediaFormat.MPEG_4 && f != MediaFormat.WEBM)) continue;
                    int h = parseHeight(vs.getResolution());
                    if (h < 720) continue;
                    VideoStream prev = voByHeight.get(h);
                    if (prev == null || (prev.getFormat() != MediaFormat.MPEG_4 && f == MediaFormat.MPEG_4)) {
                        voByHeight.put(h, vs);
                    }
                }
            }
        } catch (Exception ignored) {}

        List<Integer> voHeights = new ArrayList<>(voByHeight.keySet());
        Collections.sort(voHeights, Collections.reverseOrder());
        for (int h : voHeights) {
            VideoStream vs = voByHeight.get(h);
            MediaFormat f = vs.getFormat();
            int kbps = kbpsOf(vs.getBitrate(), 0, vs.getItag());
            if (f == MediaFormat.MPEG_4 && bestM4a != null) {
                String label = "Video · " + h + "p · MP4 + " + bestM4a.bitrateKbps + " kbps audio (merged on device)";
                QualityOption o = new QualityOption("video_merge", vs.getContent(), bestM4a.url, vs.getItag(),
                        bestM4a.itag, "mp4", "video/mp4", label, "HIGH QUALITY VIDEO", kbps, bestM4a.bitrateKbps, h);
                r.videoOptions.add(o);
            } else {
                String label = "Video · " + h + "p · " + f.name + " (video only, no audio)";
                QualityOption o = new QualityOption("video_only", vs.getContent(), null, vs.getItag(), 0,
                        f.suffix, f.mimeType, label, "HIGH QUALITY VIDEO", kbps, 0, h);
                r.videoOptions.add(o);
            }
        }

        return r;
    }

    // ---------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------

    private static int audioRank(int itag) {
        switch (itag) {
            case 139: return 0;
            case 140: return 1;
            case 251: return 2;
            default: return 3;
        }
    }

    private static int kbpsOf(int average, int bitrate, int itag) {
        int b = average > 0 ? average : bitrate;
        if (b > 0) return Math.max(1, b / 1000);
        switch (itag) {
            case 139: return 48;
            case 140: return 128;
            case 251: return 160;
            case 250: return 70;
            case 249: return 50;
            default: return 0;
        }
    }

    private static int parseHeight(String resolution) {
        if (resolution == null) return 0;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < resolution.length(); i++) {
            char ch = resolution.charAt(i);
            if (ch >= '0' && ch <= '9') sb.append(ch);
            else break;
        }
        if (sb.length() == 0) return 0;
        try { return Integer.parseInt(sb.toString()); } catch (Exception e) { return 0; }
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
