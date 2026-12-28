# Phoenix Vinyl

**A personal music player for Android with five hand-drawn player styles** — a vinyl turntable, a portable CD player, a cassette deck, a late-90s desktop player and a clean modern look. It plays your own library from Google Drive or a folder on the device, plus YouTube and internet radio, and it's tuned for hi-res audio on dedicated music players.

![The five player styles in full-screen mode](screens/hero.png)

> A private, non-commercial project made for one person's own use. It isn't distributed on any app store. · [Privacy policy](https://mishaalkallun.github.io/Phoenix-vinyl/privacy.html)

---

## Highlights

- 🎵 **Your own library** from Google Drive or the device — FLAC, ALAC, WAV, DSF and more, with real tags and smart cover detection.
- 💿 **Five player styles**, each with its own library rack, Now Playing screen, full-screen device, widget and app icon.
- 🎧 **Hi-res and bit-perfect** — 24-bit files keep their resolution and sample rate; on HiBy players the app uses the direct (bit-perfect) output.
- 🎚️ **10-band equalizer**, headphone crossfeed and automatic volume levelling (ReplayGain or learned loudness).
- 🎤 **Synced lyrics** with romaji for Japanese songs — even as subtitles in full-screen mode.
- ✨ **For you** mixes, song radio, smart playlists and a year-in-review.
- ▶️ **YouTube** songs and music videos with sharp covers, and 📻 **internet radio** on a wooden tabletop set.
- 📴 **Offline** — a play cache plus albums and playlists saved for good.
- 🏍️ **Driving mode** for motorbikes and cars: big controls, swipes for songs and volume, a racing-game GPS minimap with turn directions on roads your vehicle is allowed on, routes you can record and follow again, and voice commands through your headset.
- 🔄 **Updates itself** from this repository's releases, quietly, when nothing is playing.

The full list is in **[FEATURES.md](FEATURES.md)**.

---

## The styles

Each style changes the whole app: the album rack in your library, the Now Playing screen, and the full-screen device.

### Vinyl
The record slides out of its sleeve and turns at 33⅓ rpm while the tonearm tracks across it.

| Library | Now Playing | Full screen |
|:-:|:-:|:-:|
| ![Vinyl library](screens/vinyl-library.png) | ![Vinyl Now Playing](screens/vinyl-nowplaying.png) | ![Vinyl full screen](screens/vinyl-immersion.png) |

### CD player
A jewel-case tower, a shimmering disc and a backlit LCD.

| Library | Now Playing | Full screen |
|:-:|:-:|:-:|
| ![CD library](screens/cd-library.png) | ![CD Now Playing](screens/cd-nowplaying.png) | ![CD full screen](screens/cd-immersion.png) |

### Cassette deck
Tapes on a shelf, reels that wind as the song plays, a tape counter and piano keys.

| Library | Now Playing | Full screen |
|:-:|:-:|:-:|
| ![Cassette library](screens/cassette-library.png) | ![Cassette Now Playing](screens/cassette-nowplaying.png) | ![Cassette full screen](screens/cassette-immersion.png) |

### Desktop player
A late-90s player window with a green LCD clock, a scrolling title and a live 16-band spectrum analyser.

| Library | Now Playing | Full screen |
|:-:|:-:|:-:|
| ![Desktop library](screens/desktop-library.png) | ![Desktop Now Playing](screens/desktop-nowplaying.png) | ![Desktop full screen](screens/desktop-immersion.png) |

### Modern
Big rounded covers with a soft glow in their own colours.

| Library | Now Playing | Full screen |
|:-:|:-:|:-:|
| ![Modern library](screens/modern-library.png) | ![Modern Now Playing](screens/modern-nowplaying.png) | ![Modern full screen](screens/modern-immersion.png) |

---

## Driving mode

For motorbikes and cars, with the phone on a stand. Swipe for songs and volume, tap to pause, and hold anywhere for two seconds to speak. The ring around the map is your speed, and the next turn fills with blue as it comes closer.

![Driving mode with a route](screens/driving-route.png)

| Full-screen map | Your vehicle |
|:-:|:-:|
| ![The route on the full-screen map, with the song on a card](screens/driving-map.png) | ![Choosing a motorbike or a car](screens/driving-vehicle.png) |
| Look around, search for a place, or record your own route | Directions keep to the roads it's allowed on |

<sub>Pictures taken with a simulated drive. Map © OpenStreetMap contributors, OpenMapTiles and OpenFreeMap; routes by FOSSGIS. There is no live traffic; always follow the road signs.</sub>

---

## On a phone

The same app in portrait, shown here in the Modern style.

| Library | Now Playing | Lyrics | For you | Equalizer |
|:-:|:-:|:-:|:-:|:-:|
| ![Library on a phone](screens/phone-library.png) | ![Now Playing on a phone](screens/phone-nowplaying.png) | ![Synced lyrics with romaji](screens/phone-lyrics.png) | ![For you mixes](screens/phone-foryou.png) | ![10-band equalizer](screens/phone-eq.png) |

<sub>Lyric text is blurred in the screenshot; the app shows it in full.</sub>

---

## Home-screen widgets

One for each style, in the font you pick. Modern gets frosted glass tinted by the cover.

| | |
|:-:|:-:|
| ![Vinyl widget](screens/widget-vinyl.png) | ![CD widget](screens/widget-cd.png) |
| ![Cassette widget](screens/widget-cassette.png) | ![Desktop widget](screens/widget-desktop.png) |
| ![Modern widget](screens/widget-modern.png) | |

---

## Built with

Kotlin · Jetpack Compose · Media3 (ExoPlayer) · Coil · the Google Drive API · NewPipe Extractor · LRCLIB · Radio Browser · ListenBrainz · MapLibre with OpenFreeMap and OpenStreetMap, Nominatim, Valhalla (hosted by FOSSGIS) and OSRM

The app's source code is in [`android/`](android). Building it needs your own Google OAuth client in `local.properties` (`google.clientId`, `google.clientSecret`); `publish.ps1` makes a new release, which installed copies pick up on their own.

Tuned to run smoothly on low-end music players such as the HiBy M500 (screenshots above are from one).
