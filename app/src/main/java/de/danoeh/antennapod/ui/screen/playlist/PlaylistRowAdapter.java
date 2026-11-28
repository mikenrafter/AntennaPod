package de.danoeh.antennapod.ui.screen.playlist;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;

import com.google.android.material.checkbox.MaterialCheckBox;

import java.util.Collections;
import java.util.List;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.databinding.PlaylistRowBinding;
import de.danoeh.antennapod.storage.database.Playlist;
import de.danoeh.antennapod.ui.common.Converter;

final class PlaylistRowAdapter extends BaseAdapter {
    private final int selectionSize;
    private List<Playlist> playlists = Collections.emptyList();

    PlaylistRowAdapter(int selectionSize) {
        this.selectionSize = selectionSize;
    }

    void setPlaylists(List<Playlist> playlists) {
        this.playlists = playlists;
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return playlists.size();
    }

    @Override
    public Playlist getItem(int position) {
        return playlists.get(position);
    }

    @Override
    public long getItemId(int position) {
        return getItem(position).id;
    }

    @Override
    public boolean hasStableIds() {
        return true;
    }

    @Override
    public View getView(int position, View recycled, ViewGroup parent) {
        PlaylistRowBinding row = recycled == null
                ? PlaylistRowBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false)
                : PlaylistRowBinding.bind(recycled);
        Context context = parent.getContext();
        Playlist playlist = getItem(position);
        row.playlistTitle.setText(playlist.name);
        String count = context.getResources().getQuantityString(R.plurals.num_episodes,
                playlist.episodeCount, playlist.episodeCount);
        if (selectionSize == 0) {
            row.playlistSummary.setText(context.getString(R.string.playlist_summary, count,
                    Converter.getDurationStringLocalized(context, playlist.duration)));
        } else {
            row.playlistIcon.setVisibility(View.GONE);
            row.playlistCheckbox.setVisibility(View.VISIBLE);
            row.playlistCheckbox.setCheckedState(checkedState(playlist.selectedCount));
            row.playlistSummary.setText(count);
        }
        return row.getRoot();
    }

    private int checkedState(int selectedCount) {
        if (selectedCount == 0) {
            return MaterialCheckBox.STATE_UNCHECKED;
        }
        return selectedCount == selectionSize ? MaterialCheckBox.STATE_CHECKED : MaterialCheckBox.STATE_INDETERMINATE;
    }
}
