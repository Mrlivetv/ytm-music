package com.mrlivetv.ytm;

import android.content.Context;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/** Dialog for pasting cookies.txt content (or a raw Cookie header) from a browser. */
public final class CookieDialog {
    private CookieDialog() {}

    public static void show(Context ctx, @Nullable Runnable onDone) {
        float d = ctx.getResources().getDisplayMetrics().density;
        int pad = Math.round(20 * d);

        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, Math.round(8 * d), pad, 0);

        TextView help = new TextView(ctx);
        help.setTextSize(12f);
        help.setTextColor(0xFFB3B3B3);
        help.setLineSpacing(0, 1.15f);
        help.setText("1. On a browser where you are signed in to YouTube Music, export the youtube.com cookies as cookies.txt (any cookies.txt / Cookie-Editor style extension works).\n2. Paste the cookies.txt content below — or paste just the Cookie header value (NAME=value; NAME2=value2).\n\nCookies stay on this device and are used only by YTM's built-in browser.");
        box.addView(help);

        EditText et = new EditText(ctx);
        et.setHint("cookies.txt content or NAME=value; NAME2=value2");
        et.setHintTextColor(0xFF7A7A7A);
        et.setTextColor(0xFFFFFFFF);
        et.setTextSize(12f);
        et.setGravity(Gravity.TOP | Gravity.START);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        et.setBackgroundResource(R.drawable.bg_input);
        int ep = Math.round(10 * d);
        et.setPadding(ep, ep, ep, ep);
        et.setMinLines(5);
        et.setMaxLines(10);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(10 * d);
        et.setLayoutParams(lp);

        ScrollView sv = new ScrollView(ctx);
        sv.addView(et);
        box.addView(sv);

        new MaterialAlertDialogBuilder(ctx)
                .setTitle("Import YouTube cookies")
                .setView(box)
                .setPositiveButton("Import", (dialog, which) -> {
                    String text = et.getText() == null ? "" : et.getText().toString();
                    int count = CookieImporter.importCookies(ctx, text);
                    if (count > 0) {
                        Prefs.setSignedIn(true);
                        Prefs.setAccountName(count + " cookies imported");
                        Toast.makeText(ctx, "Imported " + count + " cookies. Reloading YouTube Music…", Toast.LENGTH_SHORT).show();
                        if (onDone != null) onDone.run();
                    } else {
                        Toast.makeText(ctx, "No cookies found in that text.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
