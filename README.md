# lava-tidal-v3

Tidal source for **Lavalink v3** (Red-DiscordBot / Lavaplayer 1.5.x).

A port of [16Hackley/lava-tidal](https://github.com/16Hackley/lava-tidal) (v4-only, based on
[LavaSrc](https://github.com/topi314/LavaSrc)) to the Lavalink v3 stack. Tested against
`Lavalink.jar` 3.7.13+red.5 (Lavaplayer 1.5.6, Java 17) – the jar shipped with Red Audio.

**What it does:** Tidal provides the metadata (title, artist, duration, ISRC) and is the source
for search; the audio itself is mirrored – by default via `ytsearch:` (YouTube search for
`title artist`). Like Spotify or the v4 original: no Tidal streams, playback happens on YouTube.
No Tidal subscription or login is required.

## Supported inputs

| Input | Result |
|---|---|
| `https://tidal.com/browse/track/<id>` | Track |
| `https://tidal.com/browse/album/<id>` | Album as playlist |
| `https://tidal.com/playlist/<uuid>` (also `/browse/playlist/...`) | Playlist (max. `playlistLimit`) |
| `https://tidal.com/mix/<id>` | Mix as playlist |
| `https://tidal.com/browse/artist/<id>` | Top tracks (max. `artistLimit`) |
| `tdsearch:<text>` | Search (max. `searchLimit`), `SEARCH_RESULT` |

`listen.tidal.com`, `www.tidal.com` and `embed.tidal.com` links work as well.

## Installation

1. Drop `tidal-plugin-<version>.jar` into `<datapath>/cogs/Audio/plugins/`.
   (Keep `lavalink.plugins: []` – Lavalink loads every jar in the `plugins/` folder on its own.)
2. Add the config block under `plugins:` in `application.yml`:

   ```yaml
   plugins:
     tidal:
       enabled: true
       countryCode: DE        # catalog country; availability differs between countries
       searchLimit: 25
       playlistLimit: 100
       artistLimit: 100
       # optional:
       # providers: ["ytsearch:%QUERY%"]
       # token: "<your own bearer token>"
       # clientId: "<your own oauth client id>"
       # clientSecret: "<your own oauth client secret>"
   ```

3. Restart Lavalink (`systemctl --user restart lavalink`). The log shows
   `Found plugin 'tidal-source'` and `Registered Tidal source (countryCode=...)`.

### Ordering with other plugins

The built-in `http` source is disabled (`sources.http: false`) because it would swallow every URL.
If you add a replacement HTTP source as a plugin (e.g. for TikTok or similar), it must exclude
`tidal.com` there – otherwise Tidal links may end up as `LOAD_FAILED / Unknown file format`
depending on plugin load order.

## Token

The old static `x-tidal-token` values are dead (`401 Invalid token`). The plugin fetches an OAuth
bearer token itself (`POST https://auth.tidal.com/v1/oauth2/token`, `grant_type=client_credentials`)
using the public client credentials of the "Android Automotive HiRes" app shipped in
[python-tidal](https://github.com/EbbLabs/python-tidal). Valid for 4 h, refreshed 5 min early;
on `401` the token is refreshed once and the request retried. `404` means the track is not in the
catalog for the configured `countryCode` → `NO_MATCHES`.

Provider placeholders: `%QUERY%` = `title artist`, `%ISRC%` = ISRC (tracks without an ISRC are
skipped). The default is just `ytsearch:%QUERY%`: Lavaplayer 1.5.6 has no ISRC field in
`AudioTrackInfo`, and YouTube search does not index ISRCs anyway.

## Build

```bash
scripts/fetch-libs.sh /path/to/Lavalink.jar   # extracts the jars from BOOT-INF/lib into ./lib
bash build.sh                                 # -> tidal-plugin-1.0.0.jar
```

Plain `javac --release 17`, no Gradle/Maven.

## Testing

```bash
curl -s -H "Authorization: <password>" \
  "http://127.0.0.1:2333/loadtracks?identifier=https%3A%2F%2Ftidal.com%2Fbrowse%2Ftrack%2F34440924"
```

Playback without Discord voice (builds YouTube source + Tidal source + `DefaultAudioPlayerManager`):

```bash
javac --release 17 -cp "lib/*:<youtube-plugin>.jar:out" -d out-test test/DecodeTest.java
LAVALINK_CIPHER_UA="<the userAgent configured in application.yml>" \
  java -cp "lib/*:<youtube-plugin>.jar:out:out-test" DecodeTest "https://tidal.com/browse/track/34440924" 8
# frames>20 + "OK (audio decoded)"
```

## Troubleshooting

- `NO_MATCHES` for a track/album: usually the catalog country – try another `countryCode` or check the ID.
- `LOAD_FAILED Unknown file format` for a Tidal link: a plugin HTTP source is swallowing the URL
  (see "Ordering with other plugins").
- Track loads but no audio: the YouTube source must be healthy (`/youtube/stream/<id>` returns
  200 + audio bytes).
- No Tidal audio without YouTube: this plugin decodes nothing itself, it only mirrors.

## Credits & License

Apache-2.0 (see `LICENSE`/`NOTICE`). Based on [LavaSrc](https://github.com/topi314/LavaSrc) by
topi314 and [lava-tidal](https://github.com/16Hackley/lava-tidal) by 16Hackley.
