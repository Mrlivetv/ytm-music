package com.mrlivetv.ytm;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.Player;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.session.MediaController;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.card.MaterialCardView;
import com.mrlivetv.ytm.playback.PlayerConnection;

@UnstableApi
public class MainActivity extends AppCompatActivity implements PlayerConnection.Listener, Player.Listener {
    private static final String TAG_MUSIC = "music";
    private static final String TAG_DOWNLOADS = "downloads";
    private static final String TAG_LIBRARY = "library";
    private static final String TAG_SETTINGS = "settings";

    private BottomNavigationView bottomNav;
    private MaterialCardView miniCard;
    private TextView miniTitle;
    private TextView miniSubtitle;
    private ImageButton miniToggle;

    private MusicFragment musicFragment;
    private DownloadsFragment downloadsFragment;
    private LibraryFragment libraryFragment;
    private SettingsFragment settingsFragment;
    private String currentTag = TAG_MUSIC;
    private MediaController controller;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        Prefs.init(this);
        super.onCreate(savedInstanceState);
        if (!Prefs.isOnboarded()) {
            startActivity(new Intent(this, OnboardingActivity.class));
            finish();
            return;
        }
        setContentView(R.layout.activity_main);

        bottomNav = findViewById(R.id.bottom_nav);
        miniCard = findViewById(R.id.mini_player_card);
        miniTitle = findViewById(R.id.mini_title);
        miniSubtitle = findViewById(R.id.mini_subtitle);
        miniToggle = findViewById(R.id.mini_toggle);
        ImageButton miniClose = findViewById(R.id.mini_close);

        FragmentManager fm = getSupportFragmentManager();
        if (savedInstanceState == null) {
            musicFragment = new MusicFragment();
            downloadsFragment = new DownloadsFragment();
            libraryFragment = new LibraryFragment();
            settingsFragment = new SettingsFragment();
            fm.beginTransaction()
                    .add(R.id.fragment_container, settingsFragment, TAG_SETTINGS).hide(settingsFragment)
                    .add(R.id.fragment_container, libraryFragment, TAG_LIBRARY).hide(libraryFragment)
                    .add(R.id.fragment_container, downloadsFragment, TAG_DOWNLOADS).hide(downloadsFragment)
                    .add(R.id.fragment_container, musicFragment, TAG_MUSIC)
                    .commitNow();
            currentTag = TAG_MUSIC;
        } else {
            musicFragment = (MusicFragment) fm.findFragmentByTag(TAG_MUSIC);
            downloadsFragment = (DownloadsFragment) fm.findFragmentByTag(TAG_DOWNLOADS);
            libraryFragment = (LibraryFragment) fm.findFragmentByTag(TAG_LIBRARY);
            settingsFragment = (SettingsFragment) fm.findFragmentByTag(TAG_SETTINGS);
            currentTag = savedInstanceState.getString("tab", TAG_MUSIC);
        }

        bottomNav.setSelectedItemId(idForTag(currentTag));
        bottomNav.setOnItemSelectedListener(item -> {
            selectTab(tagForId(item.getItemId()));
            return true;
        });

        miniToggle.setOnClickListener(v -> {
            MediaController c = PlayerConnection.get();
            if (c == null) return;
            if (c.isPlaying()) {
                c.pause();
            } else {
                if (c.getPlaybackState() == Player.STATE_IDLE) c.prepare();
                c.play();
            }
        });
        miniClose.setOnClickListener(v -> {
            MediaController c = PlayerConnection.get();
            if (c != null) {
                c.stop();
                c.clearMediaItems();
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        PlayerConnection.init(this);
        PlayerConnection.addListener(this);
    }

    @Override
    protected void onStop() {
        PlayerConnection.removeListener(this);
        if (controller != null) {
            controller.removeListener(this);
            controller = null;
        }
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("tab", currentTag);
    }

    private static int idForTag(String tag) {
        if (TAG_DOWNLOADS.equals(tag)) return R.id.nav_downloads;
        if (TAG_LIBRARY.equals(tag)) return R.id.nav_library;
        if (TAG_SETTINGS.equals(tag)) return R.id.nav_settings;
        return R.id.nav_music;
    }

    private static String tagForId(int id) {
        if (id == R.id.nav_downloads) return TAG_DOWNLOADS;
        if (id == R.id.nav_library) return TAG_LIBRARY;
        if (id == R.id.nav_settings) return TAG_SETTINGS;
        return TAG_MUSIC;
    }

    private Fragment fragmentForTag(String tag) {
        if (TAG_DOWNLOADS.equals(tag)) return downloadsFragment;
        if (TAG_LIBRARY.equals(tag)) return libraryFragment;
        if (TAG_SETTINGS.equals(tag)) return settingsFragment;
        return musicFragment;
    }

    public void selectTab(String tag) {
        if (tag == null || tag.equals(currentTag)) return;
        Fragment target = fragmentForTag(tag);
        Fragment current = fragmentForTag(currentTag);
        if (target == null || current == null) return;
        getSupportFragmentManager().beginTransaction().hide(current).show(target).commitAllowingStateLoss();
        currentTag = tag;
    }

    /** Opens the Downloads tab. */
    public void openDownloads() {
        bottomNav.setSelectedItemId(R.id.nav_downloads);
    }

    // ---------------------------------------------------------------------------------------
    // Mini player
    // ---------------------------------------------------------------------------------------

    @Override
    public void onControllerChanged(@Nullable MediaController newController) {
        if (controller != null) controller.removeListener(this);
        controller = newController;
        if (controller != null) controller.addListener(this);
        updateMiniPlayer();
    }

    @Override
    public void onEvents(@NonNull Player player, @NonNull Player.Events events) {
        updateMiniPlayer();
    }

    private void updateMiniPlayer() {
        if (miniCard == null) return;
        MediaController c = controller != null ? controller : PlayerConnection.get();
        if (c == null || c.getMediaItemCount() == 0 || c.getPlaybackState() == Player.STATE_IDLE) {
            miniCard.setVisibility(View.GONE);
            return;
        }
        MediaMetadata md = c.getMediaMetadata();
        CharSequence titleCs = md.title;
        CharSequence artistCs = md.artist;
        String title = titleCs != null && titleCs.length() > 0 ? titleCs.toString() : "Now playing";
        String artist = artistCs != null ? artistCs.toString() : "";
        miniTitle.setText(title);
        boolean playing = c.isPlaying() || (c.getPlayWhenReady() && c.getPlaybackState() != Player.STATE_ENDED);
        String state = playing ? "Playing in background" : (c.getPlaybackState() == Player.STATE_ENDED ? "Finished" : "Paused");
        miniSubtitle.setText(artist.isEmpty() ? state : state + " · " + artist);
        miniToggle.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
        miniCard.setVisibility(View.VISIBLE);
    }

    // ---------------------------------------------------------------------------------------
    // Navigation helpers
    // ---------------------------------------------------------------------------------------

    public void reloadMusicHome() {
        if (musicFragment != null) musicFragment.loadHome();
    }

    public void clearWebCache() {
        if (musicFragment != null) musicFragment.clearWebCache();
    }

    @Override
    public void onBackPressed() {
        if (TAG_MUSIC.equals(currentTag) && musicFragment != null && musicFragment.canGoBack()) {
            musicFragment.goBack();
            return;
        }
        super.onBackPressed();
    }
}
