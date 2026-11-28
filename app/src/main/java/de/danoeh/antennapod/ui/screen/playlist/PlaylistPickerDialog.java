package de.danoeh.antennapod.ui.screen.playlist;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.databinding.PlaylistPickerDialogBinding;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;

public class PlaylistPickerDialog extends BottomSheetDialogFragment {
    private static final String TAG = "PlaylistPickerDialog";
    private static final String EPISODE_IDS = "episodeIds";

    private final Set<Long> episodeIds = new LinkedHashSet<>();
    private PlaylistRowAdapter adapter;

    public static void show(FragmentActivity activity, List<FeedItem> items) {
        FragmentManager manager = activity.getSupportFragmentManager();
        if (items.isEmpty() || manager.isStateSaved() || manager.findFragmentByTag(TAG) != null) {
            return;
        }
        long[] ids = new long[items.size()];
        for (int index = 0; index < ids.length; index++) {
            ids[index] = items.get(index).getId();
        }
        Bundle arguments = new Bundle();
        arguments.putLongArray(EPISODE_IDS, ids);
        PlaylistPickerDialog dialog = new PlaylistPickerDialog();
        dialog.setArguments(arguments);
        dialog.show(manager, TAG);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        long[] ids = requireArguments().getLongArray(EPISODE_IDS);
        if (ids != null) {
            for (long id : ids) {
                episodeIds.add(id);
            }
        }

        PlaylistPickerDialogBinding binding = PlaylistPickerDialogBinding.inflate(inflater, container, false);
        int count = episodeIds.size();
        binding.playlistPickerTitle.setText(getResources().getQuantityString(
                R.plurals.playlists_for_episodes, count, count));
        adapter = new PlaylistRowAdapter(count);
        binding.playlistList.setAdapter(adapter);
        binding.playlistList.setOnItemClickListener((parent, view, position, id) ->
                PlaylistUi.change(this, () -> DBWriter.togglePlaylistEpisodes(id, episodeIds), this::loadPlaylists));
        binding.newPlaylist.setOnClickListener(view ->
                PlaylistUi.editName(requireContext(), R.string.new_playlist_label, "", name ->
                        PlaylistUi.change(this, () -> DBWriter.createPlaylist(name, episodeIds), this::loadPlaylists)));
        return binding.getRoot();
    }

    @Override
    public void onStart() {
        super.onStart();
        loadPlaylists();
    }

    private void loadPlaylists() {
        PlaylistUi.run(this, () -> DBReader.getPlaylists(episodeIds),
                adapter::setPlaylists, R.string.playlist_load_error);
    }
}
