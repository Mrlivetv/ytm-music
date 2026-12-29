package com.mrlivetv.ytm.playback;

import android.content.Context;
import android.net.Uri;
import android.widget.Toast;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.session.MediaController;

import com.mrlivetv.ytm.download.DownloadItem;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Starts local (offline) playback through {@link PlaybackService}. */
@UnstableApi
public final class Playback {
    private Playback() {}

    public static void play(Context ctx, List<DownloadItem> items, int startIndex) {
        MediaController c = PlayerConnection.get();
        if (c == null) {
            PlayerConnection.init(ctx);
            Toast.makeText(ctx, "Player is starting — tap play again in a second.", Toast.LENGTH_SHORT).show();
            return;
        }
        List<MediaItem> media = new ArrayList<>();
        int start = 0;
        for (int i = 0; i < items.size(); i++) {
            DownloadItem it = items.get(i);
            if (it.filePath == null) continue;
            File f = new File(it.filePath);
            if (!f.exists()) continue;
            if (i == startIndex) start = media.size();
            MediaMetadata md = new MediaMetadata.Builder()
                    .setTitle(it.title == null || it.title.isEmpty() ? it.videoId : it.title)
                    .setArtist(it.uploader == null ? "" : it.uploader)
                    .build();
            media.add(new MediaItem.Builder()
                    .setUri(Uri.fromFile(f))
                    .setMediaMetadata(md)
                    .build());
        }
        if (media.isEmpty()) {
            Toast.makeText(ctx, "That file is missing from storage.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (start >= media.size()) start = 0;
        c.setMediaItems(media, start, 0L);
        c.prepare();
        c.play();
    }
}
