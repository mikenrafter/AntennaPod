package de.danoeh.antennapod.ui.screen.playlist;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.Collections;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.activity.MainActivity;
import de.danoeh.antennapod.databinding.PlaylistsFragmentBinding;
import de.danoeh.antennapod.event.FeedListUpdateEvent;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.database.Playlist;

public class PlaylistsFragment extends Fragment {
    public static final String TAG = "PlaylistsFragment";

    private PlaylistRowAdapter adapter;
    private PlaylistsFragmentBinding binding;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        binding = PlaylistsFragmentBinding.inflate(inflater, container, false);
        MainActivity activity = (MainActivity) requireActivity();
        activity.setupToolbarToggle(binding.toolbar, false);
        adapter = new PlaylistRowAdapter(0);
        binding.playlistList.setAdapter(adapter);
        binding.playlistList.setOnItemClickListener((parent, view, position, id) -> {
            Playlist playlist = adapter.getItem(position);
            activity.loadChildFragment(PlaylistFragment.newInstance(playlist));
        });
        binding.newPlaylist.setOnClickListener(view ->
                PlaylistUi.editName(requireContext(), R.string.new_playlist_label, "", this::createPlaylist));
        return binding.getRoot();
    }

    @Override
    public void onStart() {
        super.onStart();
        EventBus.getDefault().register(this);
        loadPlaylists();
    }

    @Override
    public void onStop() {
        EventBus.getDefault().unregister(this);
        super.onStop();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onPlaylistChanged(PlaylistUi.Changed event) {
        loadPlaylists();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onFeedListChanged(FeedListUpdateEvent event) {
        loadPlaylists();
    }

    private void createPlaylist(String name) {
        PlaylistUi.change(this, () -> DBWriter.createPlaylist(name, Collections.emptySet()), () -> { });
    }

    private void loadPlaylists() {
        PlaylistUi.run(this, () -> DBReader.getPlaylists(Collections.emptySet()), playlists -> {
            adapter.setPlaylists(playlists);
            binding.playlistEmpty.setVisibility(playlists.isEmpty() ? View.VISIBLE : View.GONE);
        }, R.string.playlist_load_error);
    }
}
