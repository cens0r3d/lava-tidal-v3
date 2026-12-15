package io.github.cens0r3d.lavatidal;

import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.source.AudioSourceManager;
import com.sedmelluq.discord.lavaplayer.tools.JsonBrowser;
import com.sedmelluq.discord.lavaplayer.tools.io.HttpClientTools;
import com.sedmelluq.discord.lavaplayer.tools.io.HttpConfigurable;
import com.sedmelluq.discord.lavaplayer.tools.io.HttpInterface;
import com.sedmelluq.discord.lavaplayer.tools.io.HttpInterfaceManager;
import com.sedmelluq.discord.lavaplayer.track.AudioItem;
import com.sedmelluq.discord.lavaplayer.track.AudioReference;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import com.sedmelluq.discord.lavaplayer.track.AudioTrackInfo;
import com.sedmelluq.discord.lavaplayer.track.BasicAudioPlaylist;
import org.apache.commons.io.IOUtils;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.impl.client.HttpClientBuilder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lavalink v3 port of 16Hackley/lava-tidal (which is v4-only).
 *
 * Tidal provides metadata (title, artist, duration, ISRC); the audio itself is mirrored
 * from another source (YouTube search by default), exactly like the v4 plugin does.
 * The API token is fetched via OAuth client_credentials - no Tidal account needed.
 */
public class TidalSourceManager implements AudioSourceManager, HttpConfigurable {

    private static final Logger log = LoggerFactory.getLogger(TidalSourceManager.class);

    private static final Pattern URL_PATTERN = Pattern.compile(
            "^(https?://)?(www\\.|listen\\.|embed\\.)?tidal\\.com/" +
                    "((browse/)?(?<type>track|album|playlist|mix|artist)|(tracks|albums|playlists|artists))/(?<identifier>[a-zA-Z0-9-]+)");

    public static final String SEARCH_PREFIX = "tdsearch:";
    private static final String API_BASE = "https://api.tidal.com/v1/";
    private static final String USER_AGENT = "TIDAL/3704 CFNetwork/1220.1 Darwin/20.3.0";

    private final AudioPlayerManager playerManager;
    private final TidalResolver resolver;
    private final HttpInterfaceManager httpInterfaceManager;
    private final TidalTokenProvider tokenProvider;
    private final String countryCode;
    private final int searchLimit;
    private final int playlistLimit;
    private final int artistLimit;

    public TidalSourceManager(AudioPlayerManager playerManager, TidalConfig config) {
        this.playerManager = playerManager;
        this.resolver = new TidalResolver(config.getProviders());
        this.httpInterfaceManager = HttpClientTools.createCookielessThreadLocalManager();
        this.tokenProvider = new TidalTokenProvider(config.getClientId(), config.getClientSecret(), config.getToken());
        this.countryCode = (config.getCountryCode() == null || config.getCountryCode().isEmpty())
                ? "DE" : config.getCountryCode();
        this.searchLimit = config.getSearchLimit() > 0 ? config.getSearchLimit() : 25;
        this.playlistLimit = config.getPlaylistLimit() > 0 ? config.getPlaylistLimit() : 100;
        this.artistLimit = config.getArtistLimit() > 0 ? config.getArtistLimit() : 100;
    }

    public AudioPlayerManager getPlayerManager() {
        return this.playerManager;
    }

    public TidalResolver getResolver() {
        return this.resolver;
    }

    @Override
    public String getSourceName() {
        return "tidal";
    }

    @Override
    public AudioItem loadItem(AudioPlayerManager manager, AudioReference reference) {
        try {
            String identifier = reference.identifier;
            if (identifier.startsWith(SEARCH_PREFIX)) {
                String query = identifier.substring(SEARCH_PREFIX.length()).trim();
                if (query.isEmpty()) {
                    return AudioReference.NO_TRACK;
                }
                return this.getSearch(query);
            }

            Matcher matcher = URL_PATTERN.matcher(identifier);
            if (!matcher.find()) {
                return null;
            }
            String id = matcher.group("identifier");
            switch (matcher.group("type")) {
                case "track":
                case "tracks":
                    return this.getTrack(id);
                case "album":
                case "albums":
                    return this.getAlbum(id);
                case "playlist":
                case "playlists":
                    return this.getPlaylist(id);
                case "artist":
                case "artists":
                    return this.getArtist(id);
                case "mix":
                    return this.getMix(id);
                default:
                    return null;
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    /** Thrown on HTTP 401 so getJson can refresh the token once. */
    private static class UnauthorizedException extends IOException {
        UnauthorizedException(String message) {
            super(message);
        }
    }

    private JsonBrowser getJson(String uri) throws IOException {
        try {
            return this.requestJson(uri, this.tokenProvider.getToken());
        } catch (UnauthorizedException e) {
            // cached token expired or was revoked -> refresh once
            this.tokenProvider.invalidate();
            return this.requestJson(uri, this.tokenProvider.getToken());
        }
    }

    private JsonBrowser requestJson(String uri, String token) throws IOException {
        HttpGet request = new HttpGet(uri);
        request.setHeader("User-Agent", USER_AGENT);
        request.setHeader("Authorization", "Bearer " + token);
        HttpInterface httpInterface = this.httpInterfaceManager.getInterface();
        try (CloseableHttpResponse response = httpInterface.execute(request)) {
            int status = response.getStatusLine().getStatusCode();
            InputStream body = response.getEntity() == null ? null : response.getEntity().getContent();
            if (status < 200 || status >= 300) {
                String text = body == null ? "" : IOUtils.toString(body, StandardCharsets.UTF_8);
                if (status == 404) {
                    // not in the catalog for this countryCode - not an error worth a warning
                    return null;
                }
                log.warn("Tidal API {} -> HTTP {}: {}", uri, status, truncate(text));
                if (status == 401) {
                    throw new UnauthorizedException("Tidal API 401: " + truncate(text));
                }
                throw new IOException("Tidal API request failed: HTTP " + status + " " + truncate(text));
            }
            if (body == null) {
                return null;
            }
            return JsonBrowser.parse(body);
        }
    }

    private AudioItem getSearch(String query) throws IOException {
        JsonBrowser json = this.getJson(API_BASE + "search/tracks?query="
                + URLEncoder.encode(query, StandardCharsets.UTF_8)
                + "&limit=" + this.searchLimit + "&offset=0&countryCode=" + this.countryCode);
        if (json == null || json.get("items").isNull()) {
            return AudioReference.NO_TRACK;
        }
        List<AudioTrack> tracks = this.parseTracks(json.get("items"));
        if (tracks.isEmpty()) {
            return AudioReference.NO_TRACK;
        }
        return new BasicAudioPlaylist("Tidal search: " + query, tracks, null, true);
    }

    private AudioItem getTrack(String id) throws IOException {
        JsonBrowser json = this.getJson(API_BASE + "tracks/" + id + "?countryCode=" + this.countryCode);
        if (json == null || json.get("id").isNull()) {
            return AudioReference.NO_TRACK;
        }
        AudioTrack track = this.parseTrack(json);
        return track == null ? AudioReference.NO_TRACK : track;
    }

    private AudioItem getAlbum(String id) throws IOException {
        JsonBrowser json = this.getJson(API_BASE + "albums/" + id + "/tracks?countryCode="
                + this.countryCode + "&limit=" + this.playlistLimit);
        if (json == null || json.get("items").isNull()) {
            return AudioReference.NO_TRACK;
        }
        List<AudioTrack> tracks = this.parseTracks(json.get("items"));
        if (tracks.isEmpty()) {
            return AudioReference.NO_TRACK;
        }
        String name = json.get("items").index(0).get("album").get("title").text();
        if (name == null || name.isEmpty()) {
            name = "Tidal Album";
        }
        return new TidalAudioPlaylist(name, tracks, "album", "https://tidal.com/browse/album/" + id);
    }

    private AudioItem getPlaylist(String id) throws IOException {
        JsonBrowser info = this.getJson(API_BASE + "playlists/" + id + "?countryCode=" + this.countryCode);
        JsonBrowser tracksJson = this.getJson(API_BASE + "playlists/" + id + "/tracks?countryCode="
                + this.countryCode + "&limit=" + this.playlistLimit + "&offset=0");
        if (tracksJson == null || tracksJson.get("items").isNull()) {
            return AudioReference.NO_TRACK;
        }
        List<AudioTrack> tracks = this.parseWrappedTracks(tracksJson.get("items"));
        if (tracks.isEmpty()) {
            return AudioReference.NO_TRACK;
        }
        String name = info == null ? null : info.get("title").text();
        if (name == null || name.isEmpty()) {
            name = "Tidal Playlist";
        }
        return new TidalAudioPlaylist(name, tracks, "playlist", "https://tidal.com/browse/playlist/" + id);
    }

    private AudioItem getMix(String id) throws IOException {
        JsonBrowser json = this.getJson(API_BASE + "mixes/" + id + "/items?countryCode=" + this.countryCode);
        if (json == null || json.get("items").isNull()) {
            return AudioReference.NO_TRACK;
        }
        List<AudioTrack> tracks = this.parseWrappedTracks(json.get("items"));
        if (tracks.isEmpty()) {
            return AudioReference.NO_TRACK;
        }
        return new TidalAudioPlaylist("Tidal Mix", tracks, "playlist", "https://tidal.com/browse/mix/" + id);
    }

    private AudioItem getArtist(String id) throws IOException {
        JsonBrowser json = this.getJson(API_BASE + "artists/" + id + "/toptracks?limit=" + this.artistLimit
                + "&offset=0&countryCode=" + this.countryCode);
        if (json == null || json.get("items").isNull()) {
            return AudioReference.NO_TRACK;
        }
        List<AudioTrack> tracks = this.parseTracks(json.get("items"));
        if (tracks.isEmpty()) {
            return AudioReference.NO_TRACK;
        }
        String author = tracks.get(0).getInfo().author;
        return new TidalAudioPlaylist(author + " - Top tracks", tracks, "artist",
                "https://tidal.com/browse/artist/" + id);
    }

    private List<AudioTrack> parseTracks(JsonBrowser items) {
        List<AudioTrack> tracks = new ArrayList<>();
        for (JsonBrowser item : items.values()) {
            AudioTrack track = this.parseTrack(item);
            if (track != null) {
                tracks.add(track);
            }
        }
        return tracks;
    }

    /** Playlist and mix items wrap the track: {"item": {...}} */
    private List<AudioTrack> parseWrappedTracks(JsonBrowser items) {
        List<AudioTrack> tracks = new ArrayList<>();
        for (JsonBrowser wrapper : items.values()) {
            // mixes wrap the track as {"item": {...}}; playlists return the track object directly
            JsonBrowser item = wrapper.get("item");
            if (item.isNull()) {
                item = wrapper;
            }
            AudioTrack track = this.parseTrack(item);
            if (track != null) {
                tracks.add(track);
            }
        }
        return tracks;
    }

    private AudioTrack parseTrack(JsonBrowser json) {
        String id = json.get("id").text();
        long duration = json.get("duration").asLong(0L) * 1000L;
        if (id == null || duration <= 0) {
            return null;
        }
        String title = json.get("title").text();
        String author = this.parseArtists(json);
        String url = json.get("url").text();
        if (url == null || url.isEmpty()) {
            url = "https://tidal.com/browse/track/" + id;
        }
        String isrc = json.get("isrc").text();
        AudioTrackInfo info = new AudioTrackInfo(title, author, duration, id, false, url);
        return new TidalAudioTrack(info, isrc, this);
    }

    private String parseArtists(JsonBrowser json) {
        StringBuilder builder = new StringBuilder();
        for (JsonBrowser artist : json.get("artists").values()) {
            String name = artist.get("name").text();
            if (name == null) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(", ");
            }
            builder.append(name);
        }
        if (builder.length() == 0) {
            String single = json.get("artist").get("name").text();
            return single == null ? "unknown" : single;
        }
        return builder.toString();
    }

    @Override
    public boolean isTrackEncodable(AudioTrack track) {
        return true;
    }

    @Override
    public void encodeTrack(AudioTrack track, DataOutput output) {
        // nothing to store: identifier is the Tidal track id
    }

    @Override
    public AudioTrack decodeTrack(AudioTrackInfo trackInfo, DataInput input) {
        return new TidalAudioTrack(trackInfo, null, this);
    }

    @Override
    public void shutdown() {
        try {
            this.httpInterfaceManager.close();
        } catch (IOException e) {
            log.debug("Failed to close http interface manager", e);
        }
        this.tokenProvider.shutdown();
    }

    @Override
    public void configureRequests(Function<RequestConfig, RequestConfig> configurator) {
        this.httpInterfaceManager.configureRequests(configurator);
    }

    @Override
    public void configureBuilder(Consumer<HttpClientBuilder> configurator) {
        this.httpInterfaceManager.configureBuilder(configurator);
    }

    private static String truncate(String text) {
        return text.length() > 300 ? text.substring(0, 300) + "..." : text;
    }
}
