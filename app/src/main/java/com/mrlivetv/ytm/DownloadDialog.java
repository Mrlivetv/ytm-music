package com.mrlivetv.ytm;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.mrlivetv.ytm.download.DownloadItem;
import com.mrlivetv.ytm.download.DownloadService;
import com.mrlivetv.ytm.download.DownloadStore;
import com.mrlivetv.ytm.download.Extractor;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Bottom sheet that resolves a YouTube link into quality options and queues the selected one.
 * Used from the Music tab (download bar) and from the Downloads tab (paste any link).
 */
public final class DownloadDialog {
    private static final ExecutorService IO = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int SURFACE = 0xFF161616;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int SECONDARY = 0xFFB3B3B3;

    private DownloadDialog() {}

    public static void show(Context ctx, String url, String titleHint) {
        final Context app = ctx.getApplicationContext();
        final BottomSheetDialog dialog = new BottomSheetDialog(ctx);

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(SURFACE);
        int pad = Ui.dp(ctx, 18);
        root.setPadding(pad, Ui.dp(ctx, 14), pad, pad);

        // Drag handle
        View handle = new View(ctx);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(Ui.dp(ctx, 36), Ui.dp(ctx, 4));
        hlp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = Ui.dp(ctx, 12);
        handle.setLayoutParams(hlp);
        handle.setBackgroundColor(0xFF444444);
        root.addView(handle);

        TextView titleView = new TextView(ctx);
        titleView.setTextSize(16f);
        titleView.setTextColor(WHITE);
        titleView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        titleView.setText(titleHint != null && !titleHint.isEmpty() ? titleHint : "Download");
        titleView.setMaxLines(2);
        root.addView(titleView);

        TextView subtitleView = new TextView(ctx);
        subtitleView.setTextSize(12f);
        subtitleView.setTextColor(SECONDARY);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(ctx, 4);
        subtitleView.setLayoutParams(slp);
        subtitleView.setText("Resolving streams on this device…");
        root.addView(subtitleView);

        ProgressBar progress = new ProgressBar(ctx);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(Ui.dp(ctx, 28), Ui.dp(ctx, 28));
        plp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        plp.topMargin = Ui.dp(ctx, 22);
        plp.bottomMargin = Ui.dp(ctx, 22);
        progress.setLayoutParams(plp);
        root.addView(progress);

        ScrollView scroll = new ScrollView(ctx);
        int maxHeight = (int) (ctx.getResources().getDisplayMetrics().heightPixels * 0.62f);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxHeight));
        scroll.setVisibility(View.GONE);
        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        root.addView(scroll);

        dialog.setContentView(root);
        dialog.setOnShowListener(d -> {
            try {
                BottomSheetBehavior<?> b = dialog.getBehavior();
                b.setState(BottomSheetBehavior.STATE_EXPANDED);
                b.setSkipCollapsed(true);
            } catch (Exception ignored) {}
        });
        dialog.show();

        IO.execute(() -> {
            try {
                Extractor.Resolved resolved = Extractor.resolve(app, url);
                MAIN.post(() -> {
                    if (!dialog.isShowing()) return;
                    progress.setVisibility(View.GONE);
                    titleView.setText(resolved.title.isEmpty() ? "Download" : resolved.title);
                    StringBuilder sub = new StringBuilder();
                    if (!resolved.uploader.isEmpty()) sub.append(resolved.uploader);
                    if (resolved.durationSeconds > 0) {
                        if (sub.length() > 0) sub.append(" · ");
                        sub.append(Ui.formatDuration(resolved.durationSeconds));
                    }
                    if (sub.length() > 0) sub.append(" · ");
                    sub.append(resolved.audioOptions.size() + resolved.videoOptions.size()).append(" qualities");
                    subtitleView.setText(sub.toString());
                    buildOptions(ctx, app, list, resolved, dialog);
                    scroll.setVisibility(View.VISIBLE);
                });
            } catch (Exception e) {
                MAIN.post(() -> {
                    if (!dialog.isShowing()) return;
                    progress.setVisibility(View.GONE);
                    String msg = e.getMessage();
                    if (msg == null || msg.trim().isEmpty()) msg = e.getClass().getSimpleName();
                    subtitleView.setText("Could not resolve this link.\n" + msg);
                    TextView retry = optionRow(ctx, "Tap to retry", false);
                    retry.setOnClickListener(v -> {
                        dialog.dismiss();
                        show(ctx, url, titleHint);
                    });
                    list.addView(retry);
                    scroll.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private static void buildOptions(Context ctx, Context app, LinearLayout list, Extractor.Resolved resolved, BottomSheetDialog dialog) {
        Extractor.QualityOption defAudio = resolved.defaultAudio(Prefs.getDefaultAudioQuality());
        Extractor.QualityOption defVideo = resolved.defaultVideo(Prefs.getDefaultVideoQuality());

        Set<String> groups = new LinkedHashSet<>();
        if (!resolved.audioOptions.isEmpty()) groups.add("AUDIO ONLY · SMALLEST STORAGE");
        for (Extractor.QualityOption o : resolved.videoOptions) groups.add(o.group);

        for (String group : groups) {
            list.addView(groupHeader(ctx, group));
            List<Extractor.QualityOption> options = new ArrayList<>();
            if ("AUDIO ONLY · SMALLEST STORAGE".equals(group)) {
                options.addAll(resolved.audioOptions);
            } else {
                for (Extractor.QualityOption o : resolved.videoOptions) {
                    if (group.equals(o.group)) options.add(o);
                }
            }
            for (Extractor.QualityOption o : options) {
                boolean isDefault = o == defAudio || o == defVideo;
                long size = o.estimateBytes(resolved.durationSeconds);
                String sizeText = size > 0 ? Ui.formatBytes(size) : "size unknown";
                String text = (isDefault ? "★ " : "") + o.label + "\n" + sizeText;
                TextView row = optionRow(ctx, text, isDefault);
                row.setOnClickListener(v -> {
                    queue(app, resolved, o);
                    dialog.dismiss();
                });
                list.addView(row);
            }
        }

        TextView note = new TextView(ctx);
        note.setTextSize(11f);
        note.setTextColor(SECONDARY);
        note.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(ctx, 14);
        note.setLayoutParams(nlp);
        note.setText("★ = your default quality (change it in Settings). Audio-only downloads are the smallest and best for music. 1080p+ MP4 videos are merged with audio on this device. Nothing is uploaded anywhere; downloads go straight to YTM's private storage.");
        list.addView(note);
    }

    private static void queue(Context app, Extractor.Resolved r, Extractor.QualityOption o) {
        DownloadStore store = DownloadStore.get(app);
        String id = r.videoId + "_" + o.itag + (o.audioItag > 0 ? "_m" + o.audioItag : "");
        DownloadItem existing = store.get(id);
        if (existing != null) {
            if (existing.isDone()) {
                Toast.makeText(app, "Already in your offline library.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (existing.isActive()) {
                Toast.makeText(app, "Already downloading…", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        DownloadItem item = new DownloadItem();
        item.id = id;
        item.videoId = r.videoId;
        item.title = r.title;
        item.uploader = r.uploader;
        item.thumbnailUrl = r.thumbnailUrl;
        item.kind = o.kind;
        item.qualityLabel = o.label;
        item.ext = o.ext;
        item.mime = o.mime;
        item.itag = o.itag;
        item.audioItag = o.audioItag;
        item.bitrateKbps = o.bitrateKbps;
        item.audioBitrateKbps = o.audioBitrateKbps;
        item.durationSeconds = r.durationSeconds;
        long size = o.estimateBytes(r.durationSeconds);
        item.sizeHint = Math.max(0, size);
        item.sourceUrl = o.url;
        item.audioSourceUrl = o.audioUrl != null ? o.audioUrl : "";
        item.status = "queued";
        item.progress = 0;
        item.error = "";
        item.createdAt = System.currentTimeMillis();
        store.upsert(item);
        DownloadService.start(app, id);
        Toast.makeText(app, "Download started: " + o.label, Toast.LENGTH_SHORT).show();
    }

    private static TextView optionRow(Context ctx, String text, boolean isDefault) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(13f);
        tv.setTextColor(WHITE);
        tv.setTypeface(Typeface.DEFAULT, isDefault ? Typeface.BOLD : Typeface.NORMAL);
        tv.setBackgroundResource(R.drawable.bg_option);
        int p = Ui.dp(ctx, 14);
        tv.setPadding(p, p, p, p);
        tv.setLineSpacing(0, 1.18f);
        tv.setClickable(true);
        tv.setFocusable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(ctx, 8);
        tv.setLayoutParams(lp);
        return tv;
    }

    private static TextView groupHeader(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(10f);
        tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tv.setTextColor(0xFFFF6B6B);
        tv.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(ctx, 16);
        tv.setLayoutParams(lp);
        return tv;
    }
}
