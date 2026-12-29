package com.mrlivetv.ytm.playback;

import android.content.ComponentName;
import android.content.Context;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;

import java.util.concurrent.CopyOnWriteArrayList;

/** Process-wide MediaController connection to {@link PlaybackService}. */
@UnstableApi
public final class PlayerConnection {
    public interface Listener {
        void onControllerChanged(@Nullable MediaController controller);
    }

    private static MediaController controller;
    private static boolean building = false;
    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    private PlayerConnection() {}

    @Nullable
    public static MediaController get() {
        return controller;
    }

    public static void init(Context context) {
        if (controller != null || building) return;
        building = true;
        final Context app = context.getApplicationContext();
        SessionToken token = new SessionToken(app, new ComponentName(app, PlaybackService.class));
        var future = new MediaController.Builder(app, token).buildAsync();
        future.addListener(() -> {
            try {
                controller = future.get();
            } catch (Exception e) {
                controller = null;
            }
            building = false;
            for (Listener l : listeners) {
                try { l.onControllerChanged(controller); } catch (Exception ignored) {}
            }
        }, ContextCompat.getMainExecutor(app));
    }

    public static void addListener(Listener l) {
        if (l == null) return;
        if (!listeners.contains(l)) listeners.add(l);
        if (controller != null) l.onControllerChanged(controller);
    }

    public static void removeListener(Listener l) {
        listeners.remove(l);
    }
}
