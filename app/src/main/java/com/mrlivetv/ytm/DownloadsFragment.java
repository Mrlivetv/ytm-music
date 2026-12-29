package com.mrlivetv.ytm;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.mrlivetv.ytm.download.DownloadItem;
import com.mrlivetv.ytm.download.DownloadStore;
import com.mrlivetv.ytm.playback.Playback;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Downloads tab: paste any YouTube link or watch the queue. */
public class DownloadsFragment extends Fragment implements DownloadStore.Listener, DownloadAdapter.Callbacks {
    protected DownloadAdapter adapter;
    protected TextView empty;
    protected RecyclerView list;
    protected DownloadStore store;
    private EditText urlInput;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_downloads, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        store = DownloadStore.get(requireContext());
        empty = v.findViewById(R.id.empty);
        urlInput = v.findViewById(R.id.url_input);
        list = v.findViewById(R.id.download_list);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new DownloadAdapter(this);
        list.setAdapter(adapter);

        MaterialButton fetch = v.findViewById(R.id.fetch_button);
        fetch.setOnClickListener(x -> fetch());
        urlInput.setOnEditorActionListener((tv, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_SEND) {
                fetch();
                return true;
            }
            return false;
        });
    }

    private void fetch() {
        String text = urlInput.getText() == null ? "" : urlInput.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(requireContext(), "Paste a YouTube link first", Toast.LENGTH_SHORT).show();
            return;
        }
        DownloadDialog.show(requireContext(), text, null);
        urlInput.setText("");
    }

    @Override
    public void onStart() {
        super.onStart();
        store.addListener(this);
        refresh();
    }

    @Override
    public void onStop() {
        store.removeListener(this);
        super.onStop();
    }

    @Override
    public void onDownloadsChanged() {
        if (!isAdded()) return;
        requireActivity().runOnUiThread(() -> {
            if (isAdded()) refresh();
        });
    }

    protected void refresh() {
        if (store == null || adapter == null) return;
        List<DownloadItem> all = store.getAll();
        adapter.submit(all);
        if (empty != null) empty.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
        if (list != null) list.setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onPlay(DownloadItem item) {
        List<DownloadItem> done = new ArrayList<>();
        int index = 0;
        for (DownloadItem it : store.getAll()) {
            if (it.isDone() && it.filePath != null && new File(it.filePath).exists()) {
                if (it.id.equals(item.id)) index = done.size();
                done.add(it);
            }
        }
        if (done.isEmpty()) return;
        Playback.play(requireContext(), done, index);
    }

    @Override
    public void onDelete(DownloadItem item) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Delete download?")
                .setMessage(item.title == null || item.title.isEmpty() ? item.videoId : item.title)
                .setPositiveButton("Delete", (d, w) -> store.remove(item.id))
                .setNegativeButton("Cancel", null)
                .show();
    }
}
