package com.mrlivetv.ytm;

import android.content.Context;
import android.content.SharedPreferences;

/** Tiny SharedPreferences wrapper for all user settings. */
public final class Prefs {
    private static final String NAME = "ytm_prefs";
    private static SharedPreferences sp;

    private Prefs() {}

    public static synchronized void init(Context ctx) {
        if (sp == null) {
            sp = ctx.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
        }
    }

    private static SharedPreferences p() {
        if (sp == null) throw new IllegalStateException("Prefs.init() not called");
        return sp;
    }

    public static boolean isOnboarded() { return p().getBoolean("onboarded", false); }
    public static void setOnboarded(boolean v) { p().edit().putBoolean("onboarded", v).apply(); }

    public static boolean isSignedIn() { return p().getBoolean("signed_in", false); }
    public static void setSignedIn(boolean v) { p().edit().putBoolean("signed_in", v).apply(); }

    public static String getAccountName() { return p().getString("account_name", ""); }
    public static void setAccountName(String v) { p().edit().putString("account_name", v == null ? "" : v).apply(); }

    /** Background play helper for the YouTube Music web player (screen off / minimised). */
    public static boolean isBackgroundPlay() { return p().getBoolean("bg_play", true); }
    public static void setBackgroundPlay(boolean v) { p().edit().putBoolean("bg_play", v).apply(); }

    /** When true, YTM keeps playing while other apps play audio (no audio-focus pause). */
    public static boolean isMixWithOtherAudio() { return p().getBoolean("mix_audio", true); }
    public static void setMixWithOtherAudio(boolean v) { p().edit().putBoolean("mix_audio", v).apply(); }

    /** Storage saver: prefer the smallest audio stream (itag 139, 48 kbps M4A). */
    public static boolean isStorageSaver() { return p().getBoolean("storage_saver", true); }
    public static void setStorageSaver(boolean v) { p().edit().putBoolean("storage_saver", v).apply(); }

    /** Preferred video height: 360, 720, 1080, 1440, 2160 or "best". */
    public static String getDefaultVideoQuality() { return p().getString("video_quality", "720"); }
    public static void setDefaultVideoQuality(String v) { p().edit().putString("video_quality", v).apply(); }

    /** Preferred default audio quality: "smallest", "recommended" or "best". */
    public static String getDefaultAudioQuality() { return p().getString("audio_quality", "smallest"); }
    public static void setDefaultAudioQuality(String v) { p().edit().putString("audio_quality", v).apply(); }
}
