package de.danoeh.antennapod.storage.database;

public final class Playlist {
    public final long id;
    public final String name;
    public final int episodeCount;
    public final long duration;
    public final int selectedCount;

    Playlist(long id, String name, int episodeCount, long duration, int selectedCount) {
        this.id = id;
        this.name = name;
        this.episodeCount = episodeCount;
        this.duration = duration;
        this.selectedCount = selectedCount;
    }
}
