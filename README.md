<div align="center">

<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/logo-dark.webp">
    <img src="docs/logo-light.webp" alt="Music Shelf for Kiosk Satellite" width="560">
  </picture>
</h1>

**The library of your Music Assistant as spines on a shelf that fills the screen.**

<p>
  <a href="https://github.com/fluidman/kiosk-satellite-music-shelf/releases/latest"><img src="https://img.shields.io/github/v/release/fluidman/kiosk-satellite-music-shelf?style=for-the-badge&label=RELEASE&color=5da3a6" alt="Release"></a>&nbsp;
  <a href="https://github.com/fluidman/kiosk-satellite-music-shelf/actions/workflows/build.yml"><img src="https://img.shields.io/github/actions/workflow/status/fluidman/kiosk-satellite-music-shelf/build.yml?branch=main&style=for-the-badge&label=BUILD" alt="Build"></a>
</p>

<img src="docs/playlist-out.png" alt="Music Shelf on an Echo Show 5: a playlist that is out as a cassette, with its cover, its tracks and the playback controls" width="788">

[What it does](#what-it-does) · [Roadmap](#roadmap) · [Installation](#installation) · [Set up](#set-up) · [Your privacy](#your-privacy) · [Tested devices](#tested-devices) · [Support](#support)

</div>

A [Kiosk Satellite](https://kiosksatellite.com) plugin that shows the albums, playlists and radio
stations of your [Music Assistant](https://www.music-assistant.io) library as spines on a shelf that
fills the screen. Swipe along the shelf, or choose a letter to jump to the artists under it. Tap a spine
and the item comes out where it stood: its cover unfolds, with its tracks and the playback controls
beside it. Tap a track and the album plays from there, on the speaker of that room. A playlist comes
out as a cassette, and plays at once.

> [!NOTE]
> This plugin was written with the assistance of an AI coding assistant (ZCode). Every change goes
> through the plugin's test suite, and every release is tried on an Echo Show 5 (1st gen) and on a
> Lenovo Smart Display 10 before it is published. See [Tested devices](#tested-devices).

**Status:** albums and playlists are there, each with a look of its own: CDs on a shelf, and
cassettes in a rack. It runs on an Echo Show 5 (1st gen) and on a Lenovo Smart Display 10. The other
kinds of library follow, each with a look of its own and a major release of its own. See
[Roadmap](#roadmap).

## Requirements

| | |
| --- | --- |
| **Kiosk Satellite** | 2026.12.29 or later, because the view is a plugin view. |
| **Music Assistant** | Set up on the kiosk under **Settings > Media Player** (server address and token). The plugin reads the library through the kiosk's own connection and never sees the token. |
| **Home Assistant** | With the [Music Assistant integration](https://www.home-assistant.io/integrations/music_assistant/). The transport buttons and the volume go through the player's entity. |

## What it does

- **The shelf** fills the screen between two strips. The strip above it holds the rows **Albums**,
  **Playlists** and **Radio**. In a view, where Kiosk Satellite's label and Close button stand at the
  ends of that strip, the rows are in the middle of the screen, and refresh and the player stand at
  the right of the bar under the shelf. On a dashboard card, which has neither, the rows are at the
  left, refresh beside them and the player at the right, and the bar under the shelf is the letter
  index alone. A library of any size stands on pages: the last spine of a page, **More albums**, brings
  the next page, which begins with **Previous albums**. The letter index reaches through the whole library.

  <img src="docs/shelf.png" alt="The playlists of a library as cassettes on the shelf, on an Echo Show 5" width="788">
- **A spine** is read from the top down: a small symbol that tells the item's genre at its head, its
  title under it, and near the foot its artist over the colors of up to two services the item is on.
  Light blue is Music Assistant's library, green is Spotify, grey is local files. Albums stand by
  artist. There are twelve symbols, one per family of music: a guitar for rock, a microphone for hip
  hop, a note for pop, a saxophone for jazz and so on. Music Assistant rarely has a genre for an album
  itself, so an album takes the genre of its artist; an album by someone without a genre has the album
  symbol. A playlist has a cassette for its symbol.
- **The letter index** under the shelf starts the row with the items under that letter. Tap the letter
  again and the row starts at the beginning of its page. Letters without an item are dimmed.
- **Dark or light.** The shelf stands in a dark room or in daylight, as you choose, or as the kiosk
  shows. The spines and the item that is out keep their own colors in both.
- **An item comes out where its spine stood,** as on a shelf of records. Up to two spines stay before
  it. The item is as tall as the spines: its cover, and under it a band in the item's colors. On the
  band stand previous, play and next in the middle, and under them the volume between its mute and
  shuffle. The band takes what the controls need and the cover the rest, so the volume is never cut
  off, whatever the screen. Beside it are the artist, the year, a progress bar to drag with the time
  on both sides, and the tracks with their lengths. An item with many tracks shows them a page at a
  time: **More tracks** at the end of a page turns to the next, which begins with **Previous tracks**.
  The spines after it take a little more of the
  width than the tracks, in a row that does not scroll; what does not fit of it leaves the screen.
  A tap on the spine only opens the item. Playback starts from play, from the cover or from a track.
  A playlist is the exception: it plays at once, as a cassette does.
- **Playlists are cassettes.** They stand on the shelf as spines, as the albums do, a little wider
  than those of albums. A tap on one brings a cassette out where its spine stood, and it plays at
  once: started when the player plays something else or nothing, gone on with where it was paused,
  and left alone while it plays already. The cassette's label names the playlist over a band in the
  playlist's colors, and says how many tracks it has and how long it is, as the length of a tape: C60,
  C90 or C120. A playlist from a service has its cover at the left of its label. The cassette's keys
  are previous, play or pause, next and shuffle; mute and the volume stand under it, on a strip in the
  playlist's color. While the
  playlist plays the reels turn, the one with less tape faster, and the tape winds from the left reel
  to the right one as the playlist goes on, in the order the player plays it. Put back, the cassette
  winds back to its start. Its own spine stays at its left; a tap on it puts it back. At its right the
  tracks stand on a card in the playlist's colors, with the cover of a playlist from a service beside
  its name, and as many as three more cassettes of the row after them. The cassette is as wide as the
  shelf is tall allows.

  <img src="docs/cassette-tall-shelf.png" alt="A playlist that is out as a cassette on a Lenovo Smart Display 10, in the light look" width="788">
- **Covers** come from Music Assistant. Without artwork there is the first letter in the item's colors.
- **Playing:** the play button pauses what plays, goes on with the album where it was paused, and
  starts the album when the player plays something else or nothing. Previous and next skip within the
  album that is out. The spine of the album that plays has the accent over its head.
- **The track that plays** has moving bars, and a pause sign while the album is paused. An album that
  plays is not put back. Nor is one whose tracks the player still holds when Music Assistant switches
  a paused player off after a while.
- **Service and quality:** a small badge at the head of the band names the service the item is played
  from and the quality of its best copy, such as Music Assistant · FLAC 24/96.
- **Holding a track** offers **PLAY NEXT** and **ADD TO THE END**.
- **Stop & shelve:** the **X SHELF** pill stops what plays of the item and puts it back. Holding the
  pill only puts it back, and the music goes on.
- **Shuffle** is Music Assistant's. With it on, the tracks stand in the order the queue plays them.
- **Back by itself:** when 30 seconds pass without a touch and nothing of the item plays, the item
  goes back. Another time can be set.
- **The library is live.** It is read when the kiosk starts, when the view opens after ten minutes, and
  again when Music Assistant reports a change while the view shows.

## Roadmap

Every kind of library gets a shelf of its own, the way it looks in a real one. Albums and playlists
are there; the others follow one after the other, each in a major release of its own.

| Kind of library | Its shelf | |
| --- | --- | --- |
| Albums | CDs on a shelf, their spines side by side | Done. This is what Music Shelf shows today. |
| Playlists | Cassettes in a rack; one that is taken out plays | Done. |
| Podcasts | Magazines in a rack | Planned. |
| Audiobooks | Books in different heights, widths and colors | Planned. |
| Radio stations | A look of their own | Planned. |

Also planned: a search.

## Installation

### Community Plugins (Recommended)

Music Shelf is listed in [Community Plugins](https://kiosksatellite.com/plugins/): the button below
opens it in your Kiosk Satellite, where you review it and choose **Trust and install**.

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=fluidman/kiosk-satellite-music-shelf)

Or search for `Music Shelf` in **Settings > Plugin Manager > Browse plugins** in Kiosk Satellite.

### Manual

**From the repository:** open **Settings > Plugin Manager** on the kiosk, or **Plugin Manager** in
Remote Admin, and turn on **Enable Plugins**. Choose **Add plugin**, paste
`https://github.com/fluidman/kiosk-satellite-music-shelf` and choose **Preview**. Review the plugin and
choose **Trust and install**. This installs the latest release.

**From a ZIP,** for a build of your own:

1. Build the package: `python tools/build.py`. It needs Python 3, JDK 17 or newer and an Android SDK.
2. Under **Settings > Plugin Manager > Developer Tools**, choose **Install from ZIP** on the kiosk or in
   Remote Admin and pick `dist/music-shelf-<version>.zip`.

Then enable **Music Shelf** and set its player under [Set up](#set-up), and open it as a view or as a
card:

- **As a view:** under **Settings > Navigation**, place **Music Shelf** in the Compass layout. The
  small **MUSIC SHELF** label at the top left belongs to Kiosk Satellite, as does the Close button at
  the top right; a plugin cannot hide either. In the center of the Compass the view has no Close
  button. The rows stand in the middle of that top strip, where neither reaches, and refresh and
  the player stand at the right of the bar under the shelf.
- **As a card, without label and Close button:** on a dashboard of Kiosk Satellite, choose **Add
  card** and then **Music Shelf**, on the kiosk or in Remote Admin. Under **Size** give the card all
  12 columns and as many **Rows** as fit: 7 on an Echo Show 5. A dashboard draws nothing over its
  cards, so the stage should reach the edges: give the dashboard no header and no footer, margins
  of 0 and the background `#120D0A` in the dark look or `#EDE4D8` in the light one, the color of the
  stage. The card has the whole top strip to itself: the rows at its left, refresh beside them and
  the player at its right. The card takes the player and the other
  settings from the plugin's settings page, and the plugin loads the library while the card is on
  screen.

## Set up

1. **Player:** pick the Music Assistant player of the room the kiosk is in. Albums are started on the
   queue this entity names and tracks are added to it, so it has to be a Music Assistant player.
2. **Album order:** by artist, by name or by recently added. Playlists and radio stations stand by name.
3. **Look:** **Dark** is a shelf in a dark room, **Light** a shelf in daylight. **Follow the kiosk**
   takes whichever the kiosk shows.
4. **Music Assistant address:** leave it blank. Music Shelf reads the address off the player, from
   where Home Assistant loads the player's picture. Fill it in only when the covers stay empty,
   because the kiosk reaches Music Assistant under another address than Home Assistant does. Then
   type where Music Assistant runs on your network, such as `http://192.168.1.10:8095`, as under
   **Settings > Media Player**.
5. **Back to the shelf after:** how many seconds without a touch an item goes back by itself when
   nothing of it plays. 0 keeps it out.
6. **Show readings** is for bug reports. It puts a line at the top left with what the view works out,
   and with the address the covers come from.

## Your privacy

- Music Shelf sends nothing of its own to anyone. It only uses the connections the kiosk already
  has: to Home Assistant and to Music Assistant.
- It reads your library through the connection the kiosk already has to Music Assistant, and never
  sees that token.
- Playing goes through Music Assistant. The play, pause and volume buttons go through the player's
  entity in Home Assistant.
- The covers are loaded by the kiosk from Music Assistant's picture proxy, or from the address of a
  streaming service's cover when the item is on one.

## If something isn't working

- **Letters instead of covers:** the kiosk does not reach Music Assistant under the address that was
  read off the player. Type the address under **Music Assistant address** (see [Set up](#set-up)).
- **"Music Assistant is not set up on this kiosk":** open **Settings > Media Player** on the kiosk and
  enter the server address and a token.
- **"Music Assistant did not answer":** the server is offline, or the kiosk does not reach it.
- **"The player has no Music Assistant queue to add to":** the player is not a Music Assistant player.
  Pick the Music Assistant player of the room.

Still stuck? Open an [Issue](https://github.com/fluidman/kiosk-satellite-music-shelf/issues) with the
device, the version of Kiosk Satellite and of Music Shelf, and what you did.

## Support

If Music Shelf is useful to you, you can support its development here:

[![Donate with PayPal](https://img.shields.io/badge/Donate-PayPal-00457C?logo=paypal&logoColor=white)](https://paypal.me/fluidman)

Bugs and wishes belong in [Issues](https://github.com/fluidman/kiosk-satellite-music-shelf/issues).
For a bug, name the device, the version of Kiosk Satellite and of Music Shelf, and what you did; a
screenshot from **Show readings** (see [Set up](#set-up)) says what the stage worked out.

## Tested devices

Every release is tried on both of these before it is published.

- **Echo Show 5 (1st gen):** 960 × 480 px, 788 × 394 dp, a short screen.
- **Lenovo Smart Display 10:** 1200 × 1920 px, 1024 × 640 dp in landscape.

## Commands

The plugin has five commands, each with its link on its page in the Plugin Manager. A dashboard link,
a gesture or Home Assistant can run them.

- `ks://plugin/music-shelf/open` shows the shelf, and puts an item that is out back.
- `ks://plugin/music-shelf/open/<row>` shows a row: `albums`, `playlists` or `radios`.
- `ks://plugin/music-shelf/open/<row>/<letter>` starts the row with the items under that letter.
- `ks://plugin/music-shelf/open/<row>/more` turns to the next page of the row, and
  `ks://plugin/music-shelf/open/<row>/back` to the one before.
- `ks://plugin/music-shelf/open/<row>/<place>/<height>` pulls out the item at that place of the page
  that shows, where the first place is the spine that turns back on every page but the first. The
  height says how tall the shelf is, which the spine's tap passes on so the cover is made as wide;
  without it the view takes a guess. A row that does not show is shown from its start first.
  A playlist that comes out plays at once.
- `ks://plugin/music-shelf/close` puts an item back, and the music goes on.
- `ks://plugin/music-shelf/stop` stops what plays of the item and puts it back.
- `ks://plugin/music-shelf/pause` pauses, or goes on.
- `ks://plugin/music-shelf/press/<button>` runs a button of the shelf: `refresh`, `play`,
  `track/<number>`, `hold/<number>`, `cancel`, `playnext/<number>`, `append/<number>`, `previous`,
  `next`, `mute`, `volume/<0 to 100>`, `seek/<seconds>`, `shuffle`, and `more` and `back`, which turn
  the page of the track list.

## How it is built

The plugin is small: one Java class, one Python script and the JSON template it writes.

- `MusicShelfPlugin` reads the library with Music Assistant's `music/*/library_items` commands, a page
  of 200 at a time and up to 5000 of a kind, the artists when few albums name a genre, and the tracks
  of the item that is out, 500 at a time. It publishes one page of the shelf and one of the track
  list as card data, which the host takes 64 KB of for everything together, and the whole library
  stays in the plugin.
  It starts an album at one track and adds tracks with `player_queues/play_media`, and it reads the
  queue for the shuffled order. While a playlist is out it reads the player's entity every four
  seconds, so that the tape of the cassette stands where the playlist is: the plugin says how long
  the tape is and how far the tracks before the one that plays reach, and the view adds how far
  that track has got. Not every Music Assistant names the playlist in the player's entity, and the
  entity names a track by the id its provider gives it, with the instance of that provider, so the
  plugin tells whether the player plays the playlist by the track that plays, and publishes it as
  `plays`.
- Every control of the view is a dashboard link to one of the plugin's commands. So the plugin knows
  when the item was last touched, and it puts it back when nobody touched it for a while.
- `tools/stage.py` writes the stage, with the template blocks of Kiosk Satellite, to
  `assets/views/music-shelf.json` and to `assets/cards/music-shelf.json`: the same stage for the view
  and for the card. The template language has no include, so what is drawn more than once is a
  repeat: the shelf is one drawing over the whole row, and the letter index another. The cassette
  is a drawing too, with channels: its reels turn and its tape winds by the engine itself, and
  nothing reaches the plugin per frame.
- `tools/PlayHarness.java` drives the plugin without a device.
- `tools/ms_check.dart` works every expression of the stage out with the expression engine of Kiosk
  Satellite itself. It has to stand in a checkout of the app to reach the engine; see its first lines.
  It is a test tool and not part of the plugin, and it holds no code of the app.
- `tools/ms_render_test.dart` draws the drawings of the stage with the vector widget of Kiosk
  Satellite itself and writes them as images, in the dark look and in the light one, to look at a
  change without a device. It stands in a checkout of the app too.

## Development

```sh
python tools/stage.py    # after a change to the stage
python tools/test.py     # the manifest, the sources, 121 checks of the plugin, the templates, a built package
python tools/build.py    # dist/music-shelf-<version>.zip and its .sha256
```

In a checkout of the Kiosk Satellite app, with `tools/ms_check.dart` in its `tool/` folder and
`tools/ms_render_test.dart` in its `test/` folder, `dart tool/ms_check.dart <template>` works every
expression out, and this writes the drawings as images:

```sh
MS_TEMPLATE=<this repository>/assets/cards/music-shelf.json MS_OUT=<a folder> flutter test test/ms_render_test.dart
```

The template language is documented in the
[Kiosk Satellite plugin SDK](https://github.com/jxlarrea/kiosk-satellite-plugins): blocks, expressions
and actions in `docs/dashboard-cards.md`, what a view adds in `docs/views.md`, and the Music Assistant
commands in `docs/music-assistant.md`.

Things the template engine of Kiosk Satellite 2026.12.33 does not do, which this template works around:

- Expressions in `position` have no effect. A block is placed with rows, columns and spacers instead.
- Of `+` and `?:`, `+` comes first, as in JavaScript: `a + b ? x : y` asks whether `a + b` is so. What
  is added to a link goes in parentheses.
- A row, a column and a stack have no padding, and a list of values does not hold expressions. What
  needs padding is a box around it, with its padding as one expression.
- A `repeat` block draws at most 50 items. The repeat of a drawing takes 200, and a drawing has at most
  2000 operations: so the shelf is one drawing, at nine operations a spine, and a page holds 200
  spines. The track list is two repeats of 50, so its page holds 100 lines.
- A scroll tells nothing about where it stands and fires no event when it reaches its end. So nothing
  is loaded while scrolling: the last spine of a page asks for the next page, and the last line of the
  track list for the next tracks.
- A gradient of a drawing names where its colors stand (`stops`). With more than two colors and no
  `stops`, it draws nothing. A box's gradient leaves them out. A list of values in a gradient is not
  worked out, so its stops that depend on the drawing are one expression.
- A stroke takes a gradient too. So the accent over the head of a spine is the stroke of the spine
  itself, clear but for its first few pixels.
- A `flex` share is a number, not an expression. So beside a cassette, which is wider than a cover,
  the cassettes after its tracks stand as wide as they are, without a share, and the row that gives
  the spines after an album their share is hidden.
- Only a box takes a width of its own. A column with a width is as wide as its content, whatever the
  room is. So the cassette's column stands in a box.
- A drawing cannot show a picture from the network. So the cover in a cassette's label is a box over
  the drawing, in a stack with it, placed by the padding of the stack's child.
- The text of a drawing is never cut with an ellipsis and does not wrap. So the name on a cassette
  is counted in characters: smaller from 33, cut with an ellipsis from 41; beside a cover, from 26
  and 33. The line under it, which says where the playlist comes from and how long it is: smaller
  from 41, cut from 47; beside a cover, from 33 and 38.
- A scroll keeps its position while the template is redrawn, and starts over when it is hidden and shown
  again. Only content narrower than the screen brings it back to its start. So after a jump the plugin
  shows four spines first and the rest of the row a moment later, the shelf stays under the item that
  is out instead of being hidden, and after a page of the track list turned the plugin shows three
  lines first and the rest a moment later, so the new page starts at its top.
- A row wider than its space is cut at its own edge, without a word in a release build. So the spines
  after the item that is out leave the screen.
- A plugin may change its data ten times a second, and the host takes 64 KB for all of it together.
  The plugin publishes only what changed, and tries a step again when Kiosk Satellite refused it for
  the first reason. Where a page and an item with many tracks are more than the host takes together,
  the page stands shorter while the item is out, which does not show: the item covers the shelf.
- A plugin cannot read the Music Assistant address the kiosk holds. The plugin reads it off the
  player's entity in Home Assistant instead, and asks for it only when that does not work.
- Every command a plugin declares is listed under **Actions** on its page in the Plugin Manager, and
  a link runs only a declared command. So the shelf's own buttons are one command, `press`.
- A template reads whether the kiosk's theme is dark as `skin.dark`. So the look can follow the kiosk.
- The top strip of a full-screen view is where Kiosk Satellite puts its label and its Close button.
  How wide they are differs with the device, so in a view the rows stand in the middle of the screen,
  where neither reaches, and refresh and the player stand in the bar under the shelf. Only the view
  has that strip. The card stands on a dashboard, which draws nothing over it, so there the rows
  stand at the left of the strip, refresh beside them and the player at its right.

## Publishing

Bump the version in the manifest and in the changelog. Then tag a release `vX.Y.Z`. The Release workflow
tests the source, builds it and attaches the manifest, the ZIP and the checksum. Kiosk Satellite
accepts only releases published that way. Keep the plugin ID `music-shelf` stable once the plugin is
published. The Build workflow runs the tests on every push and on every pull request; `main` takes
changes only through a pull request whose build passed. The badges at the top of the README are read
live from shields.io: one names the latest release, the other says how the last build on `main` went.

Music Shelf is listed in [Community Plugins](https://kiosksatellite.com/plugins/). The directory
picks up the latest stable release twice a day and checks it by the rules of Kiosk Satellite; a
release that fails them drops out of the directory until a good release fixes it. That check is part
of the [Kiosk Satellite plugin SDK](https://github.com/jxlarrea/kiosk-satellite-plugins) and not of
this repository. To run it on the latest release, do so from a clone of the SDK:

```sh
python3 tools/community_plugins.py check https://github.com/fluidman/kiosk-satellite-music-shelf
```

## License

Apache-2.0, see `LICENSE`. The build tools, the SDK sources and the workflow come from the
[Kiosk Satellite plugin SDK](https://github.com/jxlarrea/kiosk-satellite-plugins), also Apache-2.0.

## Credits

The look and the ways of working are inspired by [MASS](https://github.com/MrEcosse/MASS) by Beyond the
Veg. Music Shelf contains none of its code, artwork or text, and was written from scratch for Kiosk
Satellite. Music Shelf is not affiliated with MASS, with Kiosk Satellite, with Music Assistant or with
Home Assistant.
