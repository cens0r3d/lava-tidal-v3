# lava-tidal-v3

Tidal source für **Lavalink v3** (Red-DiscordBot / Lavaplayer 1.5.x).

Port von [16Hackley/lava-tidal](https://github.com/16Hackley/lava-tidal) (v4-only, basiert auf
[LavaSrc](https://github.com/topi314/LavaSrc)) auf den Lavalink-v3-Stack. Getestet gegen
`Lavalink.jar` 3.7.13+red.5 (Lavaplayer 1.5.6, Java 17) – den Jar, den Red Audio nutzt.

**Was es tut:** Tidal liefert die Metadaten (Titel, Artist, Dauer, ISRC) und ist die Quelle für die
Suche; das Audio wird gespiegelt – per Default per `ytsearch:` (YouTube-Suche nach `Titel Artist`).
Wie bei Spotify oder der v4-Version: keine Tidal-Streams, sondern YouTube-Wiedergabe.
Ein Tidal-Abo/Login ist **nicht** nötig.

## Unterstützte Eingaben

| Eingabe | Ergebnis |
|---|---|
| `https://tidal.com/browse/track/<id>` | Track |
| `https://tidal.com/browse/album/<id>` | Album als Playlist |
| `https://tidal.com/playlist/<uuid>` (auch `/browse/playlist/...`) | Playlist (max. `playlistLimit`) |
| `https://tidal.com/mix/<id>` | Mix als Playlist |
| `https://tidal.com/browse/artist/<id>` | Top-Tracks (max. `artistLimit`) |
| `tdsearch:<text>` | Suche (max. `searchLimit`), `SEARCH_RESULT` |

`listen.tidal.com`-, `www.tidal.com`- und `embed.tidal.com`-Links funktionieren ebenfalls.

## Installation

1. `tidal-plugin-<version>.jar` nach `<datapath>/cogs/Audio/plugins/` legen.
   (`lavalink.plugins: []` lassen – Lavalink lädt jedes Jar im `plugins/`-Ordner selbst.)
2. In `application.yml` unter `plugins:` ergänzen:

   ```yaml
   plugins:
     tidal:
       enabled: true
       countryCode: DE        # Katalog-Land; Verfügbarkeit unterscheidet sich zwischen Ländern
       searchLimit: 25
       playlistLimit: 100
       artistLimit: 100
       # optional:
       # providers: ["ytsearch:%QUERY%"]
       # token: "<eigenes bearer token>"
       # clientId: "<eigene oauth client id>"
       # clientSecret: "<eigenes oauth client secret>"
   ```

3. Lavalink neu starten (`systemctl --user restart lavalink`). Im Log erscheinen
   `Found plugin 'tidal-source'` und `Registered Tidal source (countryCode=...)`.

### Reihenfolge mit anderen Plugins

Der eingebaute `http`-Source ist deaktiviert (`sources.http: false`), weil er sonst jede URL schluckt.
Wer einen Ersatz-HTTP-Source als Plugin nachrüstet (z. B. für TikTok o. ä.), muss `tidal.com` dort ausnehmen
– sonst enden Tidal-Links je nach Ladereihenfolge in `LOAD_FAILED / Unknown file format`.

## Token

Die alten statischen `x-tidal-token`-Werte sind tot (`401 Invalid token`). Das Plugin holt sich selbst
ein OAuth-Bearer-Token (`POST https://auth.tidal.com/v1/oauth2/token`, `grant_type=client_credentials`)
mit den öffentlichen Client-Daten der App „Android Automotive HiRes" aus
[python-tidal](https://github.com/EbbLabs/python-tidal). Gültigkeit 4 h, Erneuerung 5 min vorher;
bei `401` wird einmal neu geholt und der Request wiederholt. `404` heißt Track im `countryCode`-Katalog
nicht verfügbar → `NO_MATCHES`.

Provider-Platzhalter: `%QUERY%` = `Titel Artist`, `%ISRC%` = ISRC (Track ohne ISRC wird übersprungen).
Default ist nur `ytsearch:%QUERY%`: Lavaplayer 1.5.6 hat kein ISRC-Feld in `AudioTrackInfo`, und die
YouTube-Suche indexiert ISRCs nicht.

## Build

```bash
scripts/fetch-libs.sh /pfad/zu/Lavalink.jar   # zieht die Jars aus BOOT-INF/lib nach ./lib
bash build.sh                                 # -> tidal-plugin-1.0.0.jar
```

`javac --release 17`, kein Gradle/Maven.

## Test

```bash
curl -s -H "Authorization: <password>" \
  "http://127.0.0.1:2333/loadtracks?identifier=https%3A%2F%2Ftidal.com%2Fbrowse%2Ftrack%2F34440924"
```

Wiedergabe ohne Discord-Voice (lädt YouTube-Source + Tidal-Source + `DefaultAudioPlayerManager`):

```bash
javac --release 17 -cp "lib/*:<youtube-plugin>.jar:out" -d out-test test/DecodeTest.java
LAVALINK_CIPHER_UA="<in application.yml eingetragener userAgent>" \
  java -cp "lib/*:<youtube-plugin>.jar:out:out-test" DecodeTest "https://tidal.com/browse/track/34440924" 8
# frames>20 + "OK (audio decoded)"
```

## Troubleshooting

- `NO_MATCHES` bei Track/Album: meist Katalog-Land – `countryCode` ändern oder ID prüfen.
- `LOAD_FAILED Unknown file format` bei einem Tidal-Link: ein nachgelagerter HTTP-Source schluckt die URL
  (siehe „Reihenfolge mit anderen Plugins").
- Track lädt, aber kein Ton: YouTube-Source muss gesund sein (`/youtube/stream/<id>` liefert 200 + Audio-Bytes).
- Kein Tidal-Ton ohne YouTube: das Plugin dekodiert nichts selbst, es spiegelt nur.

## Credits & Lizenz

Apache-2.0 (siehe `LICENSE`/`NOTICE`). Basiert auf [LavaSrc](https://github.com/topi314/LavaSrc) von
topi314 und [lava-tidal](https://github.com/16Hackley/lava-tidal) von 16Hackley.
