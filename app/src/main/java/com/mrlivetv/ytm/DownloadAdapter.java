package com.mrlivetv.ytm;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.mrlivetv.ytm.download.DownloadItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** RecyclerView adapter shared by the Downloads tab and the offline Library tab. */
public class DownloadAdapter extends RecyclerView.Adapter<DownloadAdapter.VH> {
    public interface Callbacks {
        void onPlay(DownloadItem item);
        void onDelete(DownloadItem item);
    }

    private final List<DownloadItem> items = new ArrayList<>();
    private final Callbacks callbacks;

    public DownloadAdapter(Callbacks callbacks) {
        this.callbacks = callbacks;
    }

    public void submit(List<DownloadItem> newItems) {
        items.clear();
        if (newItems != null) items.addAll(newItems);
        notifyDataSetChanged();
    }

    public List<DownloadItem> current() {
        return new ArrayList<>(items);
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_download, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        DownloadItem it = items.get(position);
        Context ctx = h.itemView.getContext();
        h.title.setText(it.title == null || it.title.isEmpty() ? it.videoId : it.title);
        h.meta.setText(buildMeta(it));
        h.meta.setTextColor(it.isFailed() ? 0xFFFF6B6B : ContextCompat.getColor(ctx, R.color.text_secondary));

        boolean active = it.isActive();
        h.progress.setVisibility(active ? View.VISIBLE : View.GONE);
        h.progress.setIndeterminate("queued".equals(it.status) || "merging".equals(it.status));
        h.progress.setProgress(it.progress);

        boolean done = it.isDone();
        h.play.setVisibility(done ? View.VISIBLE : View.GONE);
        h.play.setOnClickListener(v -> callbacks.onPlay(it));
        h.delete.setOnClickListener(v -> callbacks.onDelete(it));
        h.itemView.setOnClickListener(v -> {
            if (it.isDone()) callbacks.onPlay(it);
        });
        h.itemView.setOnLongClickListener(v -> {
            callbacks.onDelete(it);
            return true;
        });
    }

    private static String buildMeta(DownloadItem it) {
        StringBuilder sb = new StringBuilder();
        if (it.qualityLabel != null && !it.qualityLabel.isEmpty()) sb.append(it.qualityLabel);
        long size = it.isDone() ? it.sizeBytes : it.sizeHint;
        if (size > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(it.isDone() ? "" : "~").append(Ui.formatBytes(size));
        }
        if (sb.length() > 0) sb.append(" · ");
        switch (it.status) {
            case "done":
                sb.append(it.isDone() && it.kind != null && it.kind.startsWith("video") ? "Ready offline" : "Ready offline");
                break;
            case "queued":
                sb.append("Queued");
                break;
            case "downloading":
                sb.append(String.format(Locale.US, "Downloading %d%%", it.progress));
                break;
            case "merging":
                sb.append("Merging audio + video…");
                break;
            case "failed":
                sb.append("Failed");
                if (it.error != null && !it.error.isEmpty()) sb.append(" — ").append(it.error);
                break;
            default:
                sb.append(it.status == null ? "" : it.status);
        }
        return sb.toString();
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView title;
        final TextView meta;
        final ProgressBar progress;
        final ImageButton play;
        final ImageButton delete;

        VH(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.item_title);
            meta = itemView.findViewById(R.id.item_meta);
            progress = itemView.findViewById(R.id.item_progress);
            play = itemView.findViewById(R.id.item_play);
            delete = itemView.findViewById(R.id.item_delete);
        }
    }
}
