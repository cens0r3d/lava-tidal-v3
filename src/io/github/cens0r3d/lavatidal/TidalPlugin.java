package io.github.cens0r3d.lavatidal;

import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager;
import dev.arbjerg.lavalink.api.AudioPlayerManagerConfiguration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Lavalink v3 plugin entry point: registers the Tidal source manager.
 * Lavalink component-scans the plugin package, so this must be a Spring bean.
 */
@Service
public class TidalPlugin implements AudioPlayerManagerConfiguration {

    private static final Logger log = LoggerFactory.getLogger(TidalPlugin.class);

    private final TidalConfig config;

    public TidalPlugin(TidalConfig config) {
        this.config = config;
    }

    @Override
    public AudioPlayerManager configure(AudioPlayerManager manager) {
        if (!this.config.isEnabled()) {
            log.info("Tidal source is disabled (plugins.tidal.enabled=false)");
            return manager;
        }
        TidalSourceManager source = new TidalSourceManager(manager, this.config);
        manager.registerSourceManager(source);
        log.info("Registered Tidal source (countryCode={}, searchLimit={}, playlistLimit={})",
                this.config.getCountryCode(), this.config.getSearchLimit(), this.config.getPlaylistLimit());
        return manager;
    }
}
