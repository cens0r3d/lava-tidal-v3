package io.github.cens0r3d.lavatidal;

import com.sedmelluq.discord.lavaplayer.tools.JsonBrowser;
import com.sedmelluq.discord.lavaplayer.tools.io.HttpClientTools;
import com.sedmelluq.discord.lavaplayer.tools.io.HttpInterface;
import com.sedmelluq.discord.lavaplayer.tools.io.HttpInterfaceManager;
import org.apache.commons.io.IOUtils;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Provides the OAuth bearer token for api.tidal.com/v1.
 *
 * The old static `x-tidal-token` values from the Tidal desktop app are rejected with
 * 401 "Invalid token" since Tidal moved to OAuth. The login-free way in is the
 * client_credentials grant with the public "Android Automotive HiRes" client that
 * python-tidal ships; it yields a 4h app token for catalog metadata (no user account,
 * no user credentials). When `plugins.tidal.token` is set it takes precedence.
 */
public class TidalTokenProvider {

    private static final Logger log = LoggerFactory.getLogger(TidalTokenProvider.class);

    private static final String TOKEN_URL = "https://auth.tidal.com/v1/oauth2/token";
    private static final String USER_AGENT = "TIDAL/3704 CFNetwork/1220.1 Darwin/20.3.0";

    // Public client credentials of python-tidal (EbbLabs/python-tidal, LGPL), "Android Automotive HiRes".
    private static final String DEFAULT_CLIENT_ID = "ZlgySnhkbW50WldLMGl4VA==";
    private static final String DEFAULT_CLIENT_SECRET =
            "MU5uOUFmREFqeHJnSkZKYktOV0xlQXlLR1ZHbUlOdVhQUExIVlhBdnhBZz0=";

    private final HttpInterfaceManager httpInterfaceManager = HttpClientTools.createCookielessThreadLocalManager();
    private final String clientId;
    private final String clientSecret;
    private final String staticToken;

    private volatile String token;
    private volatile long expiresAt;

    public TidalTokenProvider(String clientId, String clientSecret, String staticToken) {
        this.clientId = (clientId == null || clientId.isEmpty()) ? decode(DEFAULT_CLIENT_ID) : clientId;
        String secret = (clientSecret == null || clientSecret.isEmpty()) ? decode(DEFAULT_CLIENT_SECRET) : clientSecret;
        // python-tidal falls back to client_id when no secret is set
        this.clientSecret = secret == null || secret.isEmpty() ? this.clientId : secret;
        this.staticToken = staticToken;
    }

    /** Base64 obfuscation is cosmetic only - same trick python-tidal uses for the public client. */
    private static String decode(String value) {
        try {
            return new String(java.util.Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return value;
        }
    }

    public String getToken() throws IOException {
        if (this.staticToken != null && !this.staticToken.isEmpty()) {
            return this.staticToken.trim();
        }
        String current = this.token;
        if (current != null && System.currentTimeMillis() < this.expiresAt) {
            return current;
        }
        synchronized (this) {
            if (this.token != null && System.currentTimeMillis() < this.expiresAt) {
                return this.token;
            }
            return this.refresh();
        }
    }

    /** Called when the API answers 401 so the next call starts with a fresh token. */
    public synchronized void invalidate() {
        if (this.staticToken == null || this.staticToken.isEmpty()) {
            this.token = null;
            this.expiresAt = 0L;
        }
    }

    private String refresh() throws IOException {
        String body = "grant_type=client_credentials"
                + "&client_id=" + java.net.URLEncoder.encode(this.clientId, StandardCharsets.UTF_8)
                + "&client_secret=" + java.net.URLEncoder.encode(this.clientSecret, StandardCharsets.UTF_8);

        HttpPost request = new HttpPost(TOKEN_URL);
        request.setHeader("Content-Type", "application/x-www-form-urlencoded");
        request.setHeader("User-Agent", USER_AGENT);
        request.setEntity(new StringEntity(body, StandardCharsets.UTF_8));

        HttpInterface iface = this.httpInterfaceManager.getInterface();
        try (CloseableHttpResponse response = iface.execute(request)) {
            int status = response.getStatusLine().getStatusCode();
            InputStream stream = response.getEntity() == null ? null : response.getEntity().getContent();
            String text = stream == null ? "" : IOUtils.toString(stream, StandardCharsets.UTF_8);
            if (status < 200 || status >= 300) {
                throw new IOException("Tidal token request failed: HTTP " + status + " " + truncate(text));
            }
            JsonBrowser json = JsonBrowser.parse(text);
            String accessToken = json.get("access_token").text();
            if (accessToken == null || accessToken.isEmpty()) {
                throw new IOException("Tidal token response without access_token: " + truncate(text));
            }
            long expiresIn = json.get("expires_in").asLong(14400L);
            // refresh 5 minutes early so a request never races the expiry
            this.expiresAt = System.currentTimeMillis() + Math.max(60L, expiresIn - 300L) * 1000L;
            this.token = accessToken;
            log.info("Fetched Tidal app token (client: {}), valid for {}s",
                    json.get("clientName").text(), expiresIn);
            return accessToken;
        }
    }

    public void shutdown() {
        try {
            this.httpInterfaceManager.close();
        } catch (IOException e) {
            log.debug("Failed to close token http manager", e);
        }
    }

    private static String truncate(String text) {
        return text.length() > 300 ? text.substring(0, 300) + "..." : text;
    }
}
