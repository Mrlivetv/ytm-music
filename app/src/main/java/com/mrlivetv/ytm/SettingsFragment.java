package com.mrlivetv.ytm;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.mrlivetv.ytm.download.DownloadStore;

import java.io.File;

public class SettingsFragment extends Fragment implements DownloadStore.Listener {
    private static final String[] AUDIO_VALUES = {"smallest", "recommended", "best"};
    private static final String[] AUDIO_LABELS = {"Smallest — 48 kbps M4A", "Recommended — 128 kbps M4A", "Best available"};
    private static final String[] VIDEO_VALUES = {"360", "720", "1080", "1440", "2160", "best"};
    private static final String[] VIDEO_LABELS = {"360p", "720p (recommended)", "1080p", "1440p", "2160p", "Best available"};
    private static final int REQ_NOTIF = 2001;

    private DownloadStore store;
    private TextView accountStatus;
    private TextView storageInfo;
    private TextView permStatus;
    private Spinner spAudio;
    private Spinner spVideo;
    private SwitchMaterial swBg;
    private SwitchMaterial swMix;
    private boolean binding = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        store = DownloadStore.get(requireContext());
        accountStatus = v.findViewById(R.id.account_status);
        storageInfo = v.findViewById(R.id.storage_info);
        permStatus = v.findViewById(R.id.perm_status);
        spAudio = v.findViewById(R.id.sp_audio);
        spVideo = v.findViewById(R.id.sp_video);
        swBg = v.findViewById(R.id.sw_bg);
        swMix = v.findViewById(R.id.sw_mix);

        setupSpinner(spAudio, AUDIO_LABELS);
        setupSpinner(spVideo, VIDEO_LABELS);

        spAudio.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (!binding) Prefs.setDefaultAudioQuality(AUDIO_VALUES[pos]);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        spVideo.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (!binding) Prefs.setDefaultVideoQuality(VIDEO_VALUES[pos]);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });

        swBg.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (binding) return;
            Prefs.setBackgroundPlay(isChecked);
            MainActivity act = activity();
            if (act != null) act.reloadMusicHome();
            Toast.makeText(requireContext(), isChecked ? "Background play on — Music tab reloaded" : "Background play off — Music tab reloaded", Toast.LENGTH_SHORT).show();
        });
        swMix.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (binding) return;
            Prefs.setMixWithOtherAudio(isChecked);
            Toast.makeText(requireContext(), "Applies from the next playback session.", Toast.LENGTH_SHORT).show();
        });

        MaterialButton signIn = v.findViewById(R.id.btn_signin);
        signIn.setOnClickListener(x -> startActivity(new Intent(requireContext(), LoginWebActivity.class)));

        MaterialButton importCookies = v.findViewById(R.id.btn_import_cookies);
        importCookies.setOnClickListener(x -> CookieDialog.show(requireContext(), () -> {
            MainActivity act = activity();
            if (act != null) act.reloadMusicHome();
            refresh();
        }));

        MaterialButton signOut = v.findViewById(R.id.btn_signout);
        signOut.setOnClickListener(x -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Sign out?")
                .setMessage("This clears all YouTube / Google cookies stored inside YTM. Your downloads stay.")
                .setPositiveButton("Sign out", (d, w) -> {
                    CookieImporter.clearAll();
                    Prefs.setSignedIn(false);
                    Prefs.setAccountName("");
                    MainActivity act = activity();
                    if (act != null) act.reloadMusicHome();
                    refresh();
                    Toast.makeText(requireContext(), "Signed out", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show());

        MaterialButton clearCache = v.findViewById(R.id.btn_clear_cache);
        clearCache.setOnClickListener(x -> {
            MainActivity act = activity();
            if (act != null) act.clearWebCache();
            deleteChildren(requireContext().getCacheDir());
            Toast.makeText(requireContext(), "Web cache cleared", Toast.LENGTH_SHORT).show();
            refresh();
        });

        MaterialButton deleteAll = v.findViewById(R.id.btn_delete_all);
        deleteAll.setOnClickListener(x -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete all downloads?")
                .setMessage("Every downloaded song and video in YTM will be removed from this device.")
                .setPositiveButton("Delete all", (d, w) -> {
                    store.removeAll();
                    refresh();
                })
                .setNegativeButton("Cancel", null)
                .show());

        MaterialButton notif = v.findViewById(R.id.btn_notif);
        notif.setOnClickListener(x -> requestNotifications());

        MaterialButton battery = v.findViewById(R.id.btn_battery);
        battery.setOnClickListener(x -> {
            Perms.requestIgnoreBattery(requireContext());
            Toast.makeText(requireContext(), "Allow YTM to run without battery restrictions.", Toast.LENGTH_LONG).show();
        });

        MaterialButton repo = v.findViewById(R.id.btn_repo);
        repo.setOnClickListener(x -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Mrlivetv/ytm-music")));
            } catch (Exception e) {
                Toast.makeText(requireContext(), "https://github.com/Mrlivetv/ytm-music", Toast.LENGTH_LONG).show();
            }
        });
    }

    private MainActivity activity() {
        return getActivity() instanceof MainActivity ? (MainActivity) getActivity() : null;
    }

    private void setupSpinner(Spinner spinner, String[] labels) {
        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), R.layout.spinner_item, labels);
        adapter.setDropDownViewResource(R.layout.spinner_dropdown_item);
        spinner.setAdapter(adapter);
    }

    private static int indexOf(String[] values, String value) {
        for (int i = 0; i < values.length; i++) if (values[i].equals(value)) return i;
        return 0;
    }

    private void requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        } else {
            Toast.makeText(requireContext(), Perms.notificationsGranted(requireContext()) ? "Notifications already allowed" : "Enable notifications for YTM in system settings", Toast.LENGTH_LONG).show();
            refresh();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIF) refresh();
    }

    @Override
    public void onStart() {
        super.onStart();
        store.addListener(this);
    }

    @Override
    public void onResume() {
        super.onResume();
        bindValues();
        refresh();
    }

    @Override
    public void onStop() {
        store.removeListener(this);
        super.onStop();
    }

    private void bindValues() {
        binding = true;
        swBg.setChecked(Prefs.isBackgroundPlay());
        swMix.setChecked(Prefs.isMixWithOtherAudio());
        spAudio.setSelection(indexOf(AUDIO_VALUES, Prefs.getDefaultAudioQuality()));
        spVideo.setSelection(indexOf(VIDEO_VALUES, Prefs.getDefaultVideoQuality()));
        binding = false;
    }

    @Override
    public void onDownloadsChanged() {
        if (!isAdded()) return;
        requireActivity().runOnUiThread(() -> {
            if (isAdded()) refresh();
        });
    }

    private void refresh() {
        if (!isAdded() || store == null) return;
        boolean signed = Prefs.isSignedIn() || CookieImporter.hasYouTubeCookies();
        if (signed) {
            String name = Prefs.getAccountName();
            accountStatus.setText(name.isEmpty() ? "Signed in to YouTube Music" : "Signed in · " + name);
        } else {
            accountStatus.setText("Not signed in (optional — search, playback and downloads work without an account)");
        }
        long dl = store.totalDoneBytes();
        long cache = Ui.dirSize(requireContext().getCacheDir());
        storageInfo.setText("Downloads: " + Ui.formatBytes(dl) + " · Web cache: " + Ui.formatBytes(cache)
                + "\nEverything is stored in YTM's private app storage; clearing app data removes it.");
        permStatus.setText("Notifications: " + (Perms.notificationsGranted(requireContext()) ? "allowed" : "not allowed")
                + "\nBattery optimisation: " + (Perms.batteryIgnored(requireContext()) ? "disabled (good for background play)" : "still on"));
    }

    private static void deleteChildren(File dir) {
        if (dir == null || !dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                deleteChildren(f);
                f.delete();
            } else {
                f.delete();
            }
        }
    }
}
