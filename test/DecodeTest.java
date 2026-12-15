/*
 * Standalone decode harness for the Tidal v3 plugin: builds the same TidalSourceManager +
 * YoutubeAudioSourceManager stack the node uses and counts decoded frames.
 *
 * Compile/run (from ~/dev/lavalink-tidal):
 *   javac --release 17 -cp "lib/*:testnode/plugins/youtube-plugin-e41dd95f.jar:out" -d out-test test/DecodeTest.java
 *   java -cp "lib/*:testnode/plugins/youtube-plugin-e41dd95f.jar:out:out-test" DecodeTest "https://tidal.com/browse/track/34440924" 12
 */
import com.sedmelluq.discord.lavaplayer.player.AudioLoadResultHandler;
import com.sedmelluq.discord.lavaplayer.player.AudioPlayer;
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.player.event.TrackExceptionEvent;
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import com.sedmelluq.discord.lavaplayer.track.AudioItem;
import com.sedmelluq.discord.lavaplayer.track.AudioPlaylist;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import com.sedmelluq.discord.lavaplayer.track.playback.AudioFrame;
import dev.lavalink.youtube.YoutubeAudioSourceManager;
import dev.lavalink.youtube.YoutubeSourceOptions;
import dev.lavalink.youtube.clients.AndroidMusic;
import dev.lavalink.youtube.clients.AndroidVr;
import dev.lavalink.youtube.clients.Ios;
import dev.lavalink.youtube.clients.MWeb;
import dev.lavalink.youtube.clients.TvHtml5Simply;
import dev.lavalink.youtube.clients.Web;
import io.github.cens0r3d.lavatidal.TidalConfig;
import io.github.cens0r3d.lavatidal.TidalSourceManager;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public class DecodeTest {

    public static void main(String[] args) throws Exception {
        String identifier = args.length > 0 ? args[0] : "https://tidal.com/browse/track/34440924";
        int seconds = args.length > 1 ? Integer.parseInt(args[1]) : 12;

        DefaultAudioPlayerManager playerManager = new DefaultAudioPlayerManager();
        YoutubeSourceOptions opts = new YoutubeSourceOptions();
        opts.setAllowSearch(true).setAllowDirectVideoIds(true).setAllowDirectPlaylistIds(true);
        // the cipher server only accepts the user agent registered for the node -> override via env
        String cipherUrl = System.getenv().getOrDefault("LAVALINK_CIPHER_URL", "https://cipher.kikkia.dev/");
        String cipherUa = System.getenv().getOrDefault("LAVALINK_CIPHER_UA", "example-lavalink");
        opts.setRemoteCipher(cipherUrl, null, cipherUa);
        playerManager.registerSourceManager(new YoutubeAudioSourceManager(opts,
                new Web(), new Ios(), new AndroidVr(), new TvHtml5Simply(), new MWeb(), new AndroidMusic()));

        TidalConfig config = new TidalConfig();
        config.setCountryCode("DE");
        playerManager.registerSourceManager(new TidalSourceManager(playerManager, config));

        CompletableFuture<AudioItem> future = new CompletableFuture<>();
        playerManager.loadItem(identifier, new AudioLoadResultHandler() {
            public void trackLoaded(AudioTrack track) { future.complete(track); }
            public void playlistLoaded(AudioPlaylist playlist) { future.complete(playlist); }
            public void noMatches() { future.complete(null); }
            public void loadFailed(FriendlyException exception) { future.completeExceptionally(exception); }
        });
        AudioItem item = future.get(30, TimeUnit.SECONDS);
        AudioTrack track;
        if (item instanceof AudioPlaylist) {
            track = ((AudioPlaylist) item).getTracks().get(0);
        } else {
            track = (AudioTrack) item;
        }
        if (track == null) {
            System.out.println("FAIL: no track loaded for " + identifier);
            System.exit(1);
        }
        System.out.println("track : " + track.getInfo().title + " | " + track.getInfo().author
                + " | length=" + track.getInfo().length + " | uri=" + track.getInfo().uri);

        AudioPlayer player = playerManager.createPlayer();
        player.addListener(event -> {
            System.out.println("event : " + event.getClass().getSimpleName());
            if (event instanceof TrackExceptionEvent failure) {
                Throwable cause = failure.exception;
                while (cause != null) {
                    System.out.println("  cause: " + cause);
                    cause = cause.getCause();
                }
            }
        });
        player.playTrack(track);

        long frames = 0;
        long bytes = 0;
        long deadline = System.currentTimeMillis() + seconds * 1000L;
        while (System.currentTimeMillis() < deadline) {
            AudioFrame frame = player.provide();
            if (frame != null && frame.getDataLength() > 0) {
                frames++;
                bytes += frame.getDataLength();
            }
        }

        System.out.println("frames=" + frames + " bytes=" + bytes);
        System.out.println(frames > 20 ? "OK (audio decoded)" : "FAIL (no audio decoded)");
        System.exit(frames > 20 ? 0 : 1);
    }
}
