package io.github.cens0r3d.lavatidal;

import com.sedmelluq.discord.lavaplayer.track.AudioTrack;

import java.util.List;

/**
 * Playlist with Tidal link metadata (type/url). Lavalink v3 has no API to expose the extra
 * fields to the client, but keeping them makes the class a drop-in for the v4 original.
 */
public class TidalAudioPlaylist extends com.sedmelluq.discord.lavaplayer.track.BasicAudioPlaylist {

    private final String type;
    private final String url;

    public TidalAudioPlaylist(String name, List<AudioTrack> tracks, String type, String url) {
        super(name, tracks, null, false);
        this.type = type;
        this.url = url;
    }

    public String getType() {
        return this.type;
    }

    public String getUrl() {
        return this.url;
    }
}
