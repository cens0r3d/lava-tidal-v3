package io.github.cens0r3d.lavatidal;

import com.sedmelluq.discord.lavaplayer.player.AudioLoadResultHandler;
import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.source.AudioSourceManager;
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import com.sedmelluq.discord.lavaplayer.track.AudioItem;
import com.sedmelluq.discord.lavaplayer.track.AudioPlaylist;
import com.sedmelluq.discord.lavaplayer.track.AudioReference;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import com.sedmelluq.discord.lavaplayer.track.AudioTrackInfo;
import com.sedmelluq.discord.lavaplayer.track.DelegatedAudioTrack;
import com.sedmelluq.discord.lavaplayer.track.InternalAudioTrack;
import com.sedmelluq.discord.lavaplayer.track.playback.LocalAudioTrackExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CompletableFuture;

/**
 * A Tidal track. Playback is mirrored to another source (YouTube search by default),
 * same approach as LavaSrc's MirroringAudioTrack / lava-tidal's TidalAudioTrack.
 */
public class TidalAudioTrack extends DelegatedAudioTrack {

    private static final Logger log = LoggerFactory.getLogger(TidalAudioTrack.class);

    private final TidalSourceManager sourceManager;
    private final String isrc;

    public TidalAudioTrack(AudioTrackInfo info, String isrc, TidalSourceManager sourceManager) {
        super(info);
        this.sourceManager = sourceManager;
        this.isrc = isrc;
    }

    public String getIsrc() {
        return this.isrc;
    }

    @Override
    public void process(LocalAudioTrackExecutor executor) throws Exception {
        AudioItem item;
        try {
            item = this.sourceManager.getResolver().apply(this);
        } catch (Exception e) {
            throw new FriendlyException("Failed to mirror Tidal track to a playable source",
                    FriendlyException.Severity.COMMON, e);
        }

        if (item instanceof AudioPlaylist) {
            AudioPlaylist playlist = (AudioPlaylist) item;
            item = playlist.getTracks().isEmpty() ? null : playlist.getTracks().get(0);
        }
        if (item instanceof InternalAudioTrack && item != this) {
            processDelegate((InternalAudioTrack) item, executor);
            return;
        }
        throw new FriendlyException("No matching track found for Tidal track " + this.trackInfo.identifier,
                FriendlyException.Severity.COMMON, null);
    }

    @Override
    public AudioSourceManager getSourceManager() {
        return this.sourceManager;
    }

    @Override
    protected AudioTrack makeShallowClone() {
        return new TidalAudioTrack(this.trackInfo, this.isrc, this.sourceManager);
    }

    /** Loads a provider identifier (e.g. "ytsearch:title artist") and waits for the result. */
    public AudioItem loadItem(String query) {
        CompletableFuture<AudioItem> future = new CompletableFuture<>();
        AudioPlayerManager manager = this.sourceManager.getPlayerManager();
        manager.loadItem(query, new AudioLoadResultHandler() {
            @Override
            public void trackLoaded(AudioTrack track) {
                log.debug("Mirror track loaded: {} -> {}", query, track.getInfo().uri);
                future.complete(track);
            }

            @Override
            public void playlistLoaded(AudioPlaylist playlist) {
                log.debug("Mirror playlist loaded: {} ({} tracks)", query, playlist.getTracks().size());
                future.complete(playlist);
            }

            @Override
            public void noMatches() {
                log.debug("Mirror: no matches for {}", query);
                future.complete(AudioReference.NO_TRACK);
            }

            @Override
            public void loadFailed(FriendlyException exception) {
                log.debug("Mirror: failed to load {}: {}", query, exception.getMessage());
                future.completeExceptionally(exception);
            }
        });
        return future.join();
    }
}
