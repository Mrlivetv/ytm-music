package com.mrlivetv.ytm;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.mrlivetv.ytm.download.DownloadItem;
import com.mrlivetv.ytm.download.DownloadStore;
import com.mrlivetv.ytm.playback.Playback;

import java.util.List;

/** Offline library: everything that is fully downloaded and plays without internet. */
public class LibraryFragment extends Fragment implements DownloadStore.Listener, DownloadAdapter.Callbacks {
    private DownloadAdapter adapter;
    private TextView empty;
    private TextView summary;
    private RecyclerView list;
    private DownloadStore store;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_library, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(v, savedInstanceState);
        store = DownloadStore.get(requireContext());
        empty = v.findViewById(R.id.empty);
        summary = v.findViewById(R.id.library_summary);
        list = v.findViewById(R.id.library_list);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new DownloadAdapter(this);
        list.setAdapter(adapter);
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

    private void refresh() {
        if (store == null || adapter == null) return;
        List<DownloadItem> done = store.getDone();
        adapter.submit(done);
        boolean isEmpty = done.isEmpty();
        if (empty != null) empty.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        if (list != null) list.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        if (summary != null) {
            summary.setText(done.size() + (done.size() == 1 ? " item" : " items") + " · " + Ui.formatBytes(store.totalDoneBytes()) + " · plays without internet");
        }
    }

    @Override
    public void onPlay(DownloadItem item) {
        List<DownloadItem> done = store.getDone();
        int index = 0;
        for (int i = 0; i < done.size(); i++) {
            if (done.get(i).id.equals(item.id)) {
                index = i;
                break;
            }
        }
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
