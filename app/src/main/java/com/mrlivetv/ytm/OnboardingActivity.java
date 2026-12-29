package com.mrlivetv.ytm;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;

/** First-run flow: sign in (optional), grant permissions, then start using YTM. */
public class OnboardingActivity extends AppCompatActivity {
    private static final int REQ_NOTIF = 1001;
    private TextView signinStatus;
    private TextView permissionStatus;

    private final ActivityResultLauncher<Intent> loginLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> refreshStatus());

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        Prefs.init(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding);
        signinStatus = findViewById(R.id.signin_status);
        permissionStatus = findViewById(R.id.permission_status);

        MaterialButton webLogin = findViewById(R.id.btn_web_login);
        webLogin.setOnClickListener(v -> loginLauncher.launch(new Intent(this, LoginWebActivity.class)));

        MaterialButton cookieImport = findViewById(R.id.btn_cookie_import);
        cookieImport.setOnClickListener(v -> CookieDialog.show(this, this::refreshStatus));

        MaterialButton notif = findViewById(R.id.btn_notifications);
        notif.setOnClickListener(v -> requestNotifications());

        MaterialButton battery = findViewById(R.id.btn_battery);
        battery.setOnClickListener(v -> {
            Perms.requestIgnoreBattery(this);
            Toast.makeText(this, "Allow YTM to run without battery restrictions.", Toast.LENGTH_LONG).show();
        });

        MaterialButton start = findViewById(R.id.btn_start);
        start.setOnClickListener(v -> {
            Prefs.setOnboarded(true);
            startActivity(new Intent(this, MainActivity.class));
            finish();
        });
    }

    private void requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        } else {
            Toast.makeText(this, Perms.notificationsGranted(this) ? "Notifications already allowed" : "Enable notifications for YTM in system settings", Toast.LENGTH_LONG).show();
            refreshStatus();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private void refreshStatus() {
        if (signinStatus == null) return;
        boolean signed = Prefs.isSignedIn() || CookieImporter.hasYouTubeCookies();
        if (signed) {
            String name = Prefs.getAccountName();
            signinStatus.setText("Status: signed in" + (name.isEmpty() ? "" : " · " + name));
        } else {
            signinStatus.setText("Status: not signed in yet (optional — you can also do this later in Settings)");
        }
        permissionStatus.setText("Notifications: " + (Perms.notificationsGranted(this) ? "allowed" : "not allowed")
                + " · Battery optimisation: " + (Perms.batteryIgnored(this) ? "disabled" : "still on"));
    }
}
