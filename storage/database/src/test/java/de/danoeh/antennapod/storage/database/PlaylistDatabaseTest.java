package de.danoeh.antennapod.storage.database;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.storage.preferences.UserPreferences;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class PlaylistDatabaseTest {
    private static final List<String> LEGACY_TABLES = Arrays.asList(
            "Feeds", "FeedItems", "FeedMedia", "Queue", "Favorites", "SimpleChapters", "DownloadLog");
    private Context context;

    @Before
    public void setUp() throws Exception {
        context = RuntimeEnvironment.getApplication();
        UserPreferences.init(context);
        PodDBAdapter.init(context);
        context.deleteDatabase(PodDBAdapter.DATABASE_NAME);
        try (SQLiteDatabase db = context.openOrCreateDatabase(PodDBAdapter.DATABASE_NAME, 0, null);
             BufferedReader fixture = new BufferedReader(new InputStreamReader(
                     getClass().getResourceAsStream("/antennapod-3.12.3.sql"), StandardCharsets.UTF_8))) {
            String statement;
            while ((statement = fixture.readLine()) != null) {
                db.execSQL(statement);
            }
        }
    }

    @After
    public void tearDown() {
        PodDBAdapter.tearDownTests();
    }

    @Test
    public void upgradeFromVersion3110000PreservesEveryLegacyTable() {
        Map<String, List<String>> before = snapshotLegacyTables();
        assertEquals(2, before.get("Queue").size());
        assertEquals(1, before.get("Favorites").size());

        assertTrue(DBReader.getPlaylists(Collections.emptySet()).isEmpty());
        long playlist = DBWriter.createPlaylist("To process", ids(41L, 19L));
        assertEquals(Arrays.asList(41L, 19L), episodeIds(playlist));

        assertEquals(before, snapshotLegacyTables());
        try (SQLiteDatabase db = openReadOnly()) {
            assertEquals(PodDBAdapter.VERSION, db.getVersion());
            try (Cursor cursor = db.rawQuery("PRAGMA integrity_check", null)) {
                assertTrue(cursor.moveToFirst());
                assertEquals("ok", cursor.getString(0));
            }
        }
    }

    @Test
    public void mixedSelectionAddsOnlyMissingEpisodesAndCheckedSelectionRemovesAll() {
        long playlist = DBWriter.createPlaylist("To process", ids(41L, 19L));

        Set<Long> selection = ids(19L, 23L);
        Playlist mixed = DBReader.getPlaylists(selection).get(0);
        assertEquals(1, mixed.selectedCount);
        assertEquals(2, mixed.episodeCount);
        assertEquals(140000L, mixed.duration);

        DBWriter.togglePlaylistEpisodes(playlist, selection);
        assertEquals(Arrays.asList(41L, 19L, 23L), episodeIds(playlist));
        Playlist checked = DBReader.getPlaylists(selection).get(0);
        assertEquals(2, checked.selectedCount);
        assertEquals(243000L, checked.duration);

        DBWriter.togglePlaylistEpisodes(playlist, selection);
        assertEquals(Collections.singletonList(41L), episodeIds(playlist));
        assertEquals(0, DBReader.getPlaylists(selection).get(0).selectedCount);
    }

    @Test
    public void playlistDurationIncludesEpisodesWithoutLegacyMediaReferences() {
        try (SQLiteDatabase db = context.openOrCreateDatabase(PodDBAdapter.DATABASE_NAME, 0, null)) {
            db.execSQL("UPDATE FeedItems SET media = NULL");
        }
        DBWriter.createPlaylist("To process", ids(41L, 19L));

        Playlist summary = DBReader.getPlaylists(Collections.emptySet()).get(0);
        assertEquals(2, summary.episodeCount);
        assertEquals(140000L, summary.duration);
    }

    @Test
    public void reorderPersistsAndRetainsMembershipAddedAfterTheDragStarted() {
        long playlist = DBWriter.createPlaylist(" To process ", ids(41L, 19L));
        DBWriter.togglePlaylistEpisodes(playlist, ids(23L));
        DBWriter.reorderPlaylistEpisodes(playlist, Arrays.asList(19L, 41L));
        DBWriter.renamePlaylist(playlist, "Road trip");
        PodDBAdapter.tearDownTests();

        assertEquals("Road trip", DBReader.getPlaylistName(playlist));
        assertEquals(Arrays.asList(19L, 41L, 23L), episodeIds(playlist));
        DBWriter.removePlaylistEpisode(playlist, 41L);
        assertEquals(Arrays.asList(19L, 23L), episodeIds(playlist));

        DBWriter.clearPlaylist(playlist);
        assertEquals("Road trip", DBReader.getPlaylistName(playlist));
        assertTrue(episodeIds(playlist).isEmpty());
        assertEquals(0, DBReader.getPlaylists(Collections.emptySet()).get(0).episodeCount);
    }

    @Test
    public void deletingEpisodeFeedAndPlaylistRemovesOnlyTheirMembershipRows() {
        long playlist = DBWriter.createPlaylist("To process", ids(19L, 41L, 23L));
        long other = DBWriter.createPlaylist("Road trip", ids(19L, 23L));
        PodDBAdapter adapter = PodDBAdapter.getInstance();

        adapter.removeFeedItems(Collections.singletonList(DBReader.getFeedItem(19L)));
        assertEquals(Arrays.asList(41L, 23L), episodeIds(playlist));
        assertEquals(Collections.singletonList(23L), episodeIds(other));
        assertEquals(3, membershipCount());

        Feed feed = DBReader.getFeed(7L, false, 0, 10);
        feed.setItems(Collections.emptyList());
        adapter.removeFeed(feed);
        DBWriter.togglePlaylistEpisodes(playlist, ids(41L, 99L));
        assertEquals(Collections.singletonList(23L), episodeIds(playlist));
        assertEquals(2, membershipCount());

        DBWriter.deletePlaylist(playlist);
        assertEquals(Collections.singletonList(23L), episodeIds(other));
        assertEquals(1, membershipCount());
        assertEquals(1, DBReader.getPlaylists(Collections.emptySet()).size());
    }

    private Set<Long> ids(Long... values) {
        return new LinkedHashSet<>(Arrays.asList(values));
    }

    private List<Long> episodeIds(long playlist) {
        List<Long> ids = new ArrayList<>();
        for (FeedItem episode : DBReader.getPlaylistEpisodes(playlist)) {
            ids.add(episode.getId());
        }
        return ids;
    }

    private int membershipCount() {
        try (SQLiteDatabase db = openReadOnly();
             Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM PlaylistItems", null)) {
            assertTrue(cursor.moveToFirst());
            return cursor.getInt(0);
        }
    }

    private SQLiteDatabase openReadOnly() {
        return SQLiteDatabase.openDatabase(context.getDatabasePath(PodDBAdapter.DATABASE_NAME).getPath(),
                null, SQLiteDatabase.OPEN_READONLY);
    }

    private Map<String, List<String>> snapshotLegacyTables() {
        Map<String, List<String>> snapshot = new LinkedHashMap<>();
        try (SQLiteDatabase db = openReadOnly()) {
            for (String table : LEGACY_TABLES) {
                List<String> rows = new ArrayList<>();
                try (Cursor cursor = db.rawQuery("SELECT * FROM " + table + " ORDER BY id", null)) {
                    while (cursor.moveToNext()) {
                        String[] fields = new String[cursor.getColumnCount()];
                        for (int index = 0; index < fields.length; index++) {
                            fields[index] = cursor.getString(index);
                        }
                        rows.add(Arrays.toString(fields));
                    }
                }
                snapshot.put(table, rows);
            }
        }
        return snapshot;
    }
}
