package io.github.cens0r3d.lavatidal;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Config block `plugins.tidal` in application.yml.
 */
@ConfigurationProperties(prefix = "plugins.tidal")
@Component
public class TidalConfig {

    private boolean enabled = true;
    private String countryCode = "DE";
    private int searchLimit = 25;
    private int playlistLimit = 100;
    private int artistLimit = 100;
    /** Mirror providers, e.g. "ytsearch:%QUERY%" or "ytsearch:\"%ISRC%\"" */
    private String[] providers;
    /** Defaults come from the public python-tidal client; override if Tidal rotates them. */
    private String clientId;
    private String clientSecret;
    /** Optional static OAuth bearer token; when empty the token is fetched via client_credentials. */
    private String token;

    public boolean isEnabled() {
        return this.enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getCountryCode() {
        return this.countryCode;
    }

    public void setCountryCode(String countryCode) {
        this.countryCode = countryCode;
    }

    public int getSearchLimit() {
        return this.searchLimit;
    }

    public void setSearchLimit(int searchLimit) {
        this.searchLimit = searchLimit;
    }

    public int getPlaylistLimit() {
        return this.playlistLimit;
    }

    public void setPlaylistLimit(int playlistLimit) {
        this.playlistLimit = playlistLimit;
    }

    public int getArtistLimit() {
        return this.artistLimit;
    }

    public void setArtistLimit(int artistLimit) {
        this.artistLimit = artistLimit;
    }

    public String[] getProviders() {
        return this.providers;
    }

    public void setProviders(String[] providers) {
        this.providers = providers;
    }

    public String getClientId() {
        return this.clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getClientSecret() {
        return this.clientSecret;
    }

    public void setClientSecret(String clientSecret) {
        this.clientSecret = clientSecret;
    }

    public String getToken() {
        return this.token;
    }

    public void setToken(String token) {
        this.token = token;
    }
}
