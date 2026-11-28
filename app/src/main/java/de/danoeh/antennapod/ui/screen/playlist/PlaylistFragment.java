package de.danoeh.antennapod.ui.screen.playlist;

import android.content.Context;
import android.graphics.Canvas;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.database.Playlist;
import de.danoeh.antennapod.event.FeedItemEvent;
import de.danoeh.antennapod.ui.common.ThemeUtils;
import de.danoeh.antennapod.ui.episodeslist.EpisodeItemViewHolder;
import de.danoeh.antennapod.ui.episodeslist.EpisodesListFragment;
import de.danoeh.antennapod.ui.share.ShareUtils;
import it.xabaras.android.recyclerview.swipedecorator.RecyclerViewSwipeDecorator;

public class PlaylistFragment extends EpisodesListFragment {
    private static final String TAG = "PlaylistFragment";
    private static final String PLAYLIST_ID = "playlistId";
    private static final String PLAYLIST_NAME = "playlistName";

    private long playlistId;
    private String playlistName;
    private ItemTouchHelper touchHelper;
    private RecyclerView.ViewHolder draggedHolder;
    private boolean reorderChanged;

    public static PlaylistFragment newInstance(Playlist playlist) {
        PlaylistFragment fragment = new PlaylistFragment();
        Bundle args = new Bundle();
        args.putLong(PLAYLIST_ID, playlist.id);
        args.putString(PLAYLIST_NAME, playlist.name);
        fragment.setArguments(args);
        return fragment;
    }

    @NonNull
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        playlistId = requireArguments().getLong(PLAYLIST_ID);
        playlistName = requireArguments().getString(PLAYLIST_NAME);
        View root = super.onCreateView(inflater, container, savedInstanceState);
        toolbar.setTitle(playlistName);
        toolbar.inflateMenu(R.menu.playlist);
        updateToolbar();
        emptyView.setIcon(R.drawable.ic_playlists);
        emptyView.setTitle(R.string.empty_playlist_label);
        emptyView.setMessage("");
        swipeRefreshLayout.setEnabled(false);
        return root;
    }

    @Override
    public void onStart() {
        super.onStart();
        PlaylistUi.run(this, () -> DBReader.getPlaylistName(playlistId), name -> {
            if (name.isEmpty()) {
                getParentFragmentManager().popBackStack();
            } else {
                setPlaylistName(name);
            }
        }, R.string.playlist_load_error);
    }

    @Override
    public void onDestroyView() {
        touchHelper.attachToRecyclerView(null);
        super.onDestroyView();
    }

    @Override
    protected String getFragmentTag() {
        return TAG;
    }

    @Override
    protected FeedItemFilter getFilter() {
        return FeedItemFilter.unfiltered();
    }

    @Override
    @NonNull
    protected List<FeedItem> loadData() {
        return DBReader.getPlaylistEpisodes(playlistId);
    }

    @Override
    protected boolean supportsPagination() {
        return false;
    }

    @Override
    @NonNull
    protected List<FeedItem> loadMoreData(int page) {
        return Collections.emptyList();
    }

    @Override
    protected int loadTotalItemCount() {
        return episodes.size();
    }

    @Override
    protected void loadItems() {
        if (draggedHolder == null) {
            super.loadItems();
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onPlaylistChanged(PlaylistUi.Changed event) {
        loadItems();
    }

    @Override
    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onEventMainThread(FeedItemEvent event) {
        loadItems();
    }

    @Override
    protected void updateToolbar() {
        boolean hasEpisodes = !episodes.isEmpty();
        toolbar.getMenu().findItem(R.id.add_playlist_to_queue).setEnabled(hasEpisodes);
        toolbar.getMenu().findItem(R.id.clear_playlist).setEnabled(hasEpisodes);
    }

    @Override
    public boolean onMenuItemClick(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.share_playlist) {
            sharePlaylist();
        } else if (id == R.id.add_playlist_to_queue) {
            DBWriter.addQueueItem(requireContext().getApplicationContext(), episodes.toArray(new FeedItem[0]));
        } else if (id == R.id.rename_playlist) {
            PlaylistUi.editName(requireContext(), R.string.rename_playlist_label, playlistName, name ->
                    PlaylistUi.change(this, () -> DBWriter.renamePlaylist(playlistId, name),
                            () -> setPlaylistName(name)));
        } else if (id == R.id.clear_playlist) {
            PlaylistUi.confirm(requireContext(), R.string.clear_playlist_label, R.string.clear_playlist_confirmation,
                    () -> PlaylistUi.change(this, () -> DBWriter.clearPlaylist(playlistId), () -> {}));
        } else if (id == R.id.delete_playlist) {
            PlaylistUi.confirm(requireContext(), R.string.delete_playlist_label, R.string.delete_playlist_confirmation,
                    () -> PlaylistUi.change(this, () -> DBWriter.deletePlaylist(playlistId),
                            () -> getParentFragmentManager().popBackStack()));
        } else {
            return super.onMenuItemClick(item);
        }
        return true;
    }

    private void sharePlaylist() {
        Context context = requireContext().getApplicationContext();
        String name = playlistName;
        PlaylistUi.run(this, () -> ShareUtils.writePlaylistFile(context, name, DBReader.getPlaylistEpisodes(playlistId)),
                file -> ShareUtils.sharePlaylistFile(requireContext(), file, name), R.string.export_error_label);
    }

    private void setPlaylistName(String name) {
        playlistName = name;
        toolbar.setTitle(name);
    }

    @Override
    protected void bindEpisodeRow(EpisodeItemViewHolder holder) {
        holder.dragHandle.setVisibility(listAdapter.inActionMode() ? View.GONE : View.VISIBLE);
        holder.dragHandle.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && !listAdapter.inActionMode()) {
                touchHelper.startDrag(holder);
            }
            return false;
        });
        ViewCompat.replaceAccessibilityAction(holder.itemView,
                new AccessibilityActionCompat(R.id.remove_from_playlist_accessibility_action, null),
                getString(R.string.remove_from_playlist_label), (view, arguments) -> {
                    removeEpisode(holder);
                    return true;
                });
    }

    @Override
    protected void setupSwipeActions() {
        touchHelper = new ItemTouchHelper(new PlaylistTouchCallback());
        touchHelper.attachToRecyclerView(recyclerView);
    }

    private void removeEpisode(RecyclerView.ViewHolder holder) {
        int position = holder.getBindingAdapterPosition();
        if (position == RecyclerView.NO_POSITION) {
            loadItems();
            return;
        }
        if (disposable != null) {
            disposable.dispose();
        }
        long episodeId = episodes.remove(position).getId();
        listAdapter.notifyItemRemoved(position);
        PlaylistUi.change(this, () -> DBWriter.removePlaylistEpisode(playlistId, episodeId), () -> {});
    }

    private class PlaylistTouchCallback extends ItemTouchHelper.SimpleCallback {
        PlaylistTouchCallback() {
            super(ItemTouchHelper.UP | ItemTouchHelper.DOWN, ItemTouchHelper.START | ItemTouchHelper.END);
        }

        @Override
        public boolean isLongPressDragEnabled() {
            return false;
        }

        @Override
        public boolean isItemViewSwipeEnabled() {
            return !listAdapter.inActionMode();
        }

        @Override
        public void onSelectedChanged(RecyclerView.ViewHolder holder, int actionState) {
            super.onSelectedChanged(holder, actionState);
            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                if (disposable != null) {
                    disposable.dispose();
                }
                draggedHolder = holder;
            }
        }

        @Override
        public boolean onMove(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder source,
                              @NonNull RecyclerView.ViewHolder target) {
            int from = source.getBindingAdapterPosition();
            int to = target.getBindingAdapterPosition();
            if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) {
                return false;
            }
            episodes.add(to, episodes.remove(from));
            listAdapter.notifyItemMoved(from, to);
            reorderChanged = true;
            return true;
        }

        @Override
        public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {
            removeEpisode(holder);
        }

        @Override
        public void onChildDraw(@NonNull Canvas canvas, @NonNull RecyclerView list,
                                @NonNull RecyclerView.ViewHolder holder, float dx, float dy,
                                int actionState, boolean active) {
            if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE) {
                new RecyclerViewSwipeDecorator.Builder(canvas, list, holder, dx, dy, actionState, active)
                        .addActionIcon(R.drawable.ic_playlist_remove)
                        .addBackgroundColor(ThemeUtils.getColorFromAttr(requireContext(), R.attr.background_elevated))
                        .setActionIconTint(ThemeUtils.getColorFromAttr(requireContext(), R.attr.action_icon_color))
                        .create().decorate();
            }
            super.onChildDraw(canvas, list, holder, dx, dy, actionState, active);
        }

        @Override
        public void clearView(@NonNull RecyclerView list, @NonNull RecyclerView.ViewHolder holder) {
            super.clearView(list, holder);
            if (draggedHolder != holder) {
                return;
            }
            draggedHolder = null;
            if (reorderChanged) {
                reorderChanged = false;
                List<Long> order = new ArrayList<>();
                for (FeedItem episode : episodes) {
                    order.add(episode.getId());
                }
                PlaylistUi.change(PlaylistFragment.this, () -> DBWriter.reorderPlaylistEpisodes(playlistId, order),
                        () -> {});
            } else {
                loadItems();
            }
        }
    }
}
