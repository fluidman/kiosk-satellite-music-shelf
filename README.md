<div align="center">

<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/logo-dark.webp">
    <img src="docs/logo-light.webp" alt="Music Shelf for Kiosk Satellite" width="560">
  </picture>
</h1>

**Your Music Assistant library as a shelf of CDs and cassettes, on the whole screen.**

<p>
  <a href="https://github.com/fluidman/kiosk-satellite-music-shelf/releases/latest"><img src="https://img.shields.io/github/v/release/fluidman/kiosk-satellite-music-shelf?style=for-the-badge&label=RELEASE&color=5da3a6" alt="Release"></a>&nbsp;
  <a href="https://github.com/fluidman/kiosk-satellite-music-shelf/actions/workflows/build.yml"><img src="https://img.shields.io/github/actions/workflow/status/fluidman/kiosk-satellite-music-shelf/build.yml?branch=main&style=for-the-badge&label=BUILD" alt="Build"></a>
</p>

<img src="docs/preview.gif" alt="Music Shelf in the dark look on an Echo Show 5 and in the light look on a Lenovo Smart Display 10: the albums shelf with an album pulled out and playing, the playlists shelf with a cassette pulled out and playing, the audiobooks shelf with a book opened and playing, and the podcasts shelf with its covers overlapping like magazines and a podcast opened and playing" width="788">

</div>

Music Shelf is a plugin for [Kiosk Satellite](https://kiosksatellite.com) that shows your
[Music Assistant](https://www.music-assistant.io) library the way it would stand on a real shelf:
albums as CD spines, playlists as cassettes, audiobooks as books, podcasts as magazines. Swipe along
the shelf or tap a letter to jump to an artist. Tap a spine and the item comes out where it stood,
with its tracks and the player controls next to it.

- An album or a playlist starts playing as soon as you pull it out. While a playlist plays, the
  reels turn and the tape winds from one reel to the other.
- An audiobook goes on where you left it. It stands on the shelf as a book, as tall and as wide as
  its own, and opens with its cover and its chapters.
- A podcast stands on the shelf as its cover, a little under the one to its right. Tap it and it
  opens with its episodes, and the next one to hear plays.
- Hold a track to play it next or to add it to the end of the queue.
- **SHELF** puts the item back and stops the music. Hold it to put the item back and keep playing.
- Dark or light look, or whatever the kiosk is set to.
- The switch at the top shows only the rows that have content. Where they do not fit, it becomes a
  list.
- Works as a view or as a dashboard card.

Radio stations are on the shelf too. They get their own look later, as does a search.

Music Shelf was written with the help of AI. Every release is thoroughly tested on an Echo Show 5
(1st gen) and a Lenovo Smart Display 10.

Every view in both looks, with all it can do: [Albums](docs/views/albums.md),
[Playlists](docs/views/playlists.md), [Audiobooks](docs/views/audiobooks.md) and
[Podcasts](docs/views/podcasts.md). What they have in common is in [The views](docs/views/README.md).

## Requirements

- Kiosk Satellite 2026.12.29 or newer
- Music Assistant, set up on the kiosk under **Settings > Media Player**
- Home Assistant with the
  [Music Assistant integration](https://www.home-assistant.io/integrations/music_assistant/).
  Play, pause and volume go through the player's entity there.

## Installation

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=fluidman/kiosk-satellite-music-shelf)

Or search for **Music Shelf** under **Settings > Plugin Manager > Browse plugins**.

To install a build of your own, run `python tools/build.py` (it needs Python 3, JDK 17 or newer and
an Android SDK) and pick `dist/music-shelf-<version>.zip` under **Settings > Plugin Manager >
Developer Tools**.

## Setup

The only setting you have to make is **Player**: the Music Assistant player of the room the kiosk
is in. Everything else has a usable default: the look, the album order, how long an item stays out
without a touch, the Music Assistant address (only needed if no covers show up) and **Show readings**,
which puts a debug line on screen for bug reports.

To show the shelf, place **Music Shelf** in the Compass layout under **Settings > Navigation**, or
add it as a dashboard card and give it all 12 columns and as many rows as fit (7 on an Echo Show 5).
A card looks best on a dashboard without header and footer, with margins of 0.

## Not working?

- **Letters instead of covers:** type the Music Assistant address in the plugin's settings.
- **"Music Assistant is not set up on this kiosk":** enter server address and token under
  **Settings > Media Player**.
- **"Music Assistant did not answer":** the server is offline, or the kiosk can't reach it.
- **"The player has no Music Assistant queue to add to":** the player isn't a Music Assistant player.
  Pick one that is.
- **No audiobooks:** Music Assistant keeps audiobooks apart from music and needs a provider that is
  set up for them. How, is in [Audiobooks](docs/views/audiobooks.md#what-music-assistant-needs).
- **No podcasts:** add podcasts in Music Assistant first, under **Podcasts** with the address of
  their feed.

Otherwise open an [issue](https://github.com/fluidman/kiosk-satellite-music-shelf/issues) with the
device, the Kiosk Satellite version and the Music Shelf version.

## Privacy

Music Shelf only talks to Home Assistant and to Music Assistant, over connections the kiosk already
has. It sends nothing anywhere else and never sees the Music Assistant token.

## Development

```sh
python tools/stage.py    # rewrite the templates after a change to the stage
python tools/test.py     # compile, 177 checks of the plugin, the templates, a built package
python tools/build.py    # dist/music-shelf-<version>.zip
```

Links for gestures and Home Assistant are in [docs/commands.md](docs/commands.md). How the plugin is
built, what to know about the template engine of Kiosk Satellite and how a release is made is in
[docs/development.md](docs/development.md).

If Music Shelf is useful to you, you can support its development on
[PayPal](https://paypal.me/fluidman). Bugs and wishes go to the
[issues](https://github.com/fluidman/kiosk-satellite-music-shelf/issues).

## License

Apache-2.0. The build tools and the SDK come from the
[Kiosk Satellite plugin SDK](https://github.com/jxlarrea/kiosk-satellite-plugins), also Apache-2.0.

The look is inspired by [MASS](https://github.com/MrEcosse/MASS) by Beyond the Veg. Music Shelf
contains none of its code, artwork or text, and is not affiliated with MASS, Kiosk Satellite, Music
Assistant or Home Assistant.
