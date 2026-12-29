package com.mrlivetv.ytm.playback;

import android.content.Intent;

import androidx.annotation.Nullable;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.DefaultMediaNotificationProvider;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;

import com.mrlivetv.ytm.Prefs;
import com.mrlivetv.ytm.R;

/**
 * Foreground playback service (Media3). Keeps local / offline audio and video playing with the
 * screen off, when the app is swiped away, and — when "Play alongside other apps" is enabled —
 * without pausing when another app starts playing.
 */
@UnstableApi
public class PlaybackService extends MediaSessionService {
    private ExoPlayer player;
    private MediaSession mediaSession;

    @Override
    public void onCreate() {
        super.onCreate();
        Prefs.init(this);
        boolean mix = Prefs.isMixWithOtherAudio();
        boolean handleFocus = !mix;

        AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setHandleAudioFocus(handleFocus)
                .build();

        player = new ExoPlayer.Builder(this)
                .setAudioAttributes(attributes, handleFocus)
                .setHandleAudioBecomingNoisy(false)
                .setWakeMode(C.WAKE_MODE_LOCAL)
                .build();

        mediaSession = new MediaSession.Builder(this, player).build();

        try {
            DefaultMediaNotificationProvider provider = new DefaultMediaNotificationProvider.Builder(this).build();
            provider.setSmallIcon(R.drawable.ic_music_note);
            setMediaNotificationProvider(provider);
        } catch (Exception ignored) {}
    }

    @Nullable
    @Override
    public MediaSession onGetSession(MediaSession.ControllerInfo controllerInfo) {
        return mediaSession;
    }

    @Override
    public void onTaskRemoved(@Nullable Intent rootIntent) {
        ExoPlayer p = player;
        // Keep playing in the background when the user swipes the app away while music plays.
        if (p == null || !p.getPlayWhenReady() || p.getMediaItemCount() == 0) {
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        if (mediaSession != null) {
            mediaSession.release();
            mediaSession = null;
        }
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }
}
