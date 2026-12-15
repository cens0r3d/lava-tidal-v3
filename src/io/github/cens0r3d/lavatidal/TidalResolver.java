package io.github.cens0r3d.lavatidal;

import com.sedmelluq.discord.lavaplayer.track.AudioItem;
import com.sedmelluq.discord.lavaplayer.track.AudioReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Function;

/**
 * Resolves which other source the Tidal track is played from.
 *
 * Placeholders in provider strings: %QUERY% = "title author", %ISRC% = Tidal ISRC (skipped when the
 * track has none). Default is a plain YouTube search because lavaplayer 1.5 has no ISRC field in
 * AudioTrackInfo and ytsearch does not index ISRC codes anyway.
 */
public class TidalResolver implements Function<TidalAudioTrack, AudioItem> {

    private static final Logger log = LoggerFactory.getLogger(TidalResolver.class);

    public static final String ISRC_PATTERN = "%ISRC%";
    public static final String QUERY_PATTERN = "%QUERY%";

    private final String[] providers;

    public TidalResolver(String[] providers) {
        if (providers != null && providers.length > 0) {
            this.providers = providers;
        } else {
            this.providers = new String[]{"ytsearch:" + QUERY_PATTERN};
        }
    }

    @Override
    public AudioItem apply(TidalAudioTrack track) {
        AudioItem item = AudioReference.NO_TRACK;
        for (String template : this.providers) {
            String provider = template;
            if (provider.contains(ISRC_PATTERN)) {
                String isrc = track.getIsrc();
                if (isrc == null || isrc.isEmpty()) {
                    log.debug("Skipping provider \"{}\": track has no ISRC", template);
                    continue;
                }
                provider = provider.replace(ISRC_PATTERN, isrc);
            }
            provider = provider.replace(QUERY_PATTERN, getTrackTitle(track));
            try {
                item = track.loadItem(provider);
            } catch (Exception e) {
                log.debug("Mirror provider \"{}\" failed: {}", provider, e.getMessage());
            }
            if (item != null && item != AudioReference.NO_TRACK) {
                break;
            }
        }
        return item;
    }

    private static String getTrackTitle(TidalAudioTrack track) {
        String query = track.getInfo().title;
        String author = track.getInfo().author;
        if (author != null && !author.isEmpty() && !"unknown".equals(author)) {
            query += " " + author;
        }
        return query;
    }
}
