package de.danoeh.antennapod.storage.database;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class PlaylistStore {
    static final String PLAYLISTS = "Playlists";
    static final String ITEMS = "PlaylistItems";

    private final SQLiteDatabase db;

    PlaylistStore(SQLiteDatabase db) {
        this.db = db;
    }

    static void createTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE Playlists (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)");
        db.execSQL("CREATE TABLE PlaylistItems (playlist INTEGER NOT NULL, feeditem INTEGER NOT NULL,"
                + " position INTEGER NOT NULL, PRIMARY KEY (playlist, feeditem))");
        db.execSQL("CREATE INDEX PlaylistItems_feeditem ON PlaylistItems (feeditem)");
        db.execSQL("CREATE INDEX PlaylistItems_position ON PlaylistItems (playlist, position)");
        db.execSQL("CREATE TRIGGER delete_playlist_items AFTER DELETE ON Playlists BEGIN"
                + " DELETE FROM PlaylistItems WHERE playlist = OLD.id; END");
        db.execSQL("CREATE TRIGGER delete_episode_from_playlists AFTER DELETE ON FeedItems BEGIN"
                + " DELETE FROM PlaylistItems WHERE feeditem = OLD.id; END");
        db.execSQL("CREATE TRIGGER delete_feed_from_playlists AFTER DELETE ON Feeds BEGIN"
                + " DELETE FROM PlaylistItems WHERE feeditem IN (SELECT id FROM FeedItems WHERE feed = OLD.id); END");
    }

    List<Playlist> getPlaylists(Set<Long> selectedIds) {
        String selected = selectedIds.isEmpty() ? "0" : "SUM(PlaylistItems.feeditem IN ("
                + TextUtils.join(",", selectedIds) + "))";
        List<Playlist> playlists = new ArrayList<>();
        try (Cursor cursor = db.rawQuery("SELECT Playlists.id, Playlists.name, COUNT(PlaylistItems.feeditem),"
                + " SUM(CASE WHEN FeedMedia.duration > 0 THEN FeedMedia.duration ELSE 0 END), " + selected
                + " FROM Playlists LEFT JOIN PlaylistItems ON Playlists.id = PlaylistItems.playlist"
                + " LEFT JOIN FeedItems ON FeedItems.id = PlaylistItems.feeditem"
                + " LEFT JOIN FeedMedia ON FeedMedia.feeditem = FeedItems.id"
                + " GROUP BY Playlists.id ORDER BY Playlists.id", null)) {
            while (cursor.moveToNext()) {
                playlists.add(new Playlist(cursor.getLong(0), cursor.getString(1), cursor.getInt(2),
                        cursor.getLong(3), cursor.getInt(4)));
            }
        }
        return playlists;
    }

    String getName(long id) {
        try (Cursor cursor = db.rawQuery("SELECT name FROM Playlists WHERE id = ?", new String[]{Long.toString(id)})) {
            return cursor.moveToFirst() ? cursor.getString(0) : "";
        }
    }

    long createPlaylist(String name, Set<Long> episodeIds) {
        db.beginTransactionNonExclusive();
        try {
            long id = db.insertOrThrow(PLAYLISTS, null, nameValues(name));
            appendEpisodes(id, episodeIds);
            db.setTransactionSuccessful();
            return id;
        } finally {
            db.endTransaction();
        }
    }

    void renamePlaylist(long id, String name) {
        db.update(PLAYLISTS, nameValues(name), "id = ?", new String[]{Long.toString(id)});
    }

    private ContentValues nameValues(String name) {
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Empty playlist name");
        }
        ContentValues values = new ContentValues();
        values.put("name", trimmed);
        return values;
    }

    void toggleEpisodes(long id, Set<Long> episodeIds) {
        if (episodeIds.isEmpty()) {
            return;
        }
        db.beginTransactionNonExclusive();
        try {
            String where = "playlist = ? AND feeditem IN (" + TextUtils.join(",", episodeIds) + ")";
            String[] args = {Long.toString(id)};
            if (DatabaseUtils.queryNumEntries(db, ITEMS, where, args) == episodeIds.size()) {
                db.delete(ITEMS, where, args);
            } else {
                appendEpisodes(id, episodeIds);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private void appendEpisodes(long id, Set<Long> episodeIds) {
        long position = DatabaseUtils.longForQuery(db,
                "SELECT COALESCE(MAX(position), -1) + 1 FROM PlaylistItems WHERE playlist = ?",
                new String[]{Long.toString(id)});
        for (long episodeId : episodeIds) {
            db.execSQL("INSERT OR IGNORE INTO PlaylistItems (playlist, feeditem, position)"
                    + " SELECT ?, FeedItems.id, ? FROM FeedItems INNER JOIN Feeds ON Feeds.id = FeedItems.feed"
                    + " WHERE FeedItems.id = ? AND EXISTS (SELECT 1 FROM Playlists WHERE id = ?)",
                    new Object[]{id, position++, episodeId, id});
        }
    }

    void reorderEpisodes(long id, List<Long> orderedIds) {
        db.beginTransactionNonExclusive();
        try {
            Set<Long> mergedOrder = new LinkedHashSet<>(orderedIds);
            String[] args = {Long.toString(id)};
            try (Cursor cursor = db.rawQuery("SELECT feeditem FROM PlaylistItems"
                    + " WHERE playlist = ? ORDER BY position", args)) {
                while (cursor.moveToNext()) {
                    mergedOrder.add(cursor.getLong(0));
                }
            }
            long position = 0;
            for (long episodeId : mergedOrder) {
                db.execSQL("UPDATE PlaylistItems SET position = ? WHERE playlist = ? AND feeditem = ?",
                        new Object[]{position++, id, episodeId});
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    void removeEpisode(long id, long episodeId) {
        db.delete(ITEMS, "playlist = ? AND feeditem = ?",
                new String[]{Long.toString(id), Long.toString(episodeId)});
    }

    void clearPlaylist(long id) {
        db.delete(ITEMS, "playlist = ?", new String[]{Long.toString(id)});
    }

    void deletePlaylist(long id) {
        db.delete(PLAYLISTS, "id = ?", new String[]{Long.toString(id)});
    }
}
