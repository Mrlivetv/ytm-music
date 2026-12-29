package com.mrlivetv.ytm;

import android.app.Application;

import com.mrlivetv.ytm.download.DownloadStore;
import com.mrlivetv.ytm.download.Extractor;

public class YtmApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Prefs.init(this);
        Extractor.init(this);
        // Load the download index early and reset anything that was interrupted by a process kill.
        DownloadStore.get(this);
    }
}
