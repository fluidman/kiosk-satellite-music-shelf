# Changelog

All notable changes to Music Shelf are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the version numbers follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.5.2] - 2026-12-25

Seen on an Echo Show 5 (1st gen) through the live view of the remote, and checked without a device:
`python tools/test.py`, `tools/ms_check.dart` and `tools/ms_render_test.dart`.

### Fixed

- **The tape of a cassette follows its playlist.** Not every Music Assistant names the playlist in the
  player's entity, and the entity names a track by the id its provider gives it. So the tape stood
  still, and the progress and the track that plays were missing. The plugin tells now whether the
  player plays the playlist that is out, by the track that plays; the view shows the progress and the
  track, and winds the tape. A cassette that comes out while its playlist plays already is left alone
  there too, and **Shelf** stops it.
- **Mute and the volume show under every cassette.** Where the playlist's writing is dark they were
  dark on the dark stage. They stand on a strip in the playlist's color, as the band of its label.
- **The cover in a cassette's label shows for the playlists a service made.** Every playlist is in
  the library, so none was told apart before. The plugin tells them by their owner now.
- The name of the item that is out starts at the left again, over its tracks.
- The template is 48.3 KB.

## [0.5.1] - 2026-12-25

0.5.0 was tried on an Echo Show 5 (1st gen), where the cassette took more of the row than the screen
has. Checked without a device since: `python tools/test.py`, `tools/ms_check.dart` and
`tools/ms_render_test.dart`.

### Fixed

- **The cassette keeps its width.** It stands in a box, as a cover does. On an Echo Show 5 it was
  wider than the room, so that the volume lay over its keys and the tracks, with **Shelf**, left the
  screen. There is a way back again: a tap on the cassette's own spine puts it back, and **Shelf**
  stops what plays and puts it back.

### Changed

- **Beside the cassette stand its own spine at its left** and its tracks at its right, with as many
  as three more cassettes of the row after them. The tracks take what is left of the width.
- The spines of playlists are wider than those of albums, for the cassette on them: 34 on a short
  shelf and 44 on a tall one, where an album's are 26 and 36.
- A playlist from a service has its **cover** in the cassette's label, where the lines start beside
  it, and once more beside its name over the tracks. A playlist of the library's own has none. A
  drawing cannot show a picture from the network, so the cover is a box over the drawing.
- The template is 48.1 KB. It was 43.9 KB.

## [0.5.0] - 2026-12-25

Checked without a device so far: `python tools/test.py`, `tools/ms_check.dart` and
`tools/ms_render_test.dart`.

### Added

- **Playlists are cassettes.** A playlist stands on the shelf as a spine, as an album does, with a
  cassette for its symbol. A tap on it brings a cassette out where its spine stood. The cassette is
  drawn after the idea of a cassette, in Music Shelf's own hand: a label that names the playlist over
  a band in the playlist's colors, which says where the playlist comes from, how many tracks it has
  and how long it is as the length of a tape, C60, C90 or C120; a window with two reels; and the
  keys previous, play or pause, next and shuffle. While the playlist plays the hubs turn, the one
  with less tape faster, and the tape winds from the left reel to the right one as the playlist goes
  on, in the order the player plays it; put back, the cassette winds back to its start. Mute and the
  volume stand under it, and the tracks beside it on a card in the playlist's colors.
- The readings of the **Show readings** setting say whether a cassette is out, how wide it is and
  where its tape stands.

### Changed

- **A playlist that comes out plays at once.** An album still only opens by a tap on its spine. The
  playlist is started when the player plays something else or nothing, gone on with where it was
  paused, and left alone while it plays already. The same goes for `open/playlists/<place>/<height>`
  from a gesture or from Home Assistant.
- While a playlist is out the plugin reads the player's entity every four seconds, to follow the
  track that plays for the tape. For an album it reads it only when a control is used.
- The cassette is as wide as the shelf is tall allows, and on a tall shelf it is narrower than that,
  so that its tracks keep their room beside it. The spines after it take less of the room than they
  do beside an album.
- The template is 43.9 KB. It was 31.7 KB. A card's template may be 64 KB.

### Limits

- The tape follows the track that plays: the plugin reads the player every four seconds, so a change
  of the track shows within four seconds.

## [0.4.7] - 2026-12-24

Tried on an Echo Show 5 (1st gen) and on a Lenovo Smart Display 10.

### Added

- **A library of any size stands on the shelf.** Until now the shelf held the first 200 items of each
  kind and no more. The library is read a page at a time now, up to 5000 of a kind, and the shelf
  shows it in pages: the last spine of a page, **More albums**, **More playlists** or **More stations**,
  brings the next page, which begins with **Previous albums** and so on. The letter index reaches
  through the whole library.
- **The track list shows its tracks in pages.** An item with more tracks than one page holds, which
  is 99, ends with **More tracks**; the next page begins with **Previous tracks**. Until now an item
  with more than 100 tracks showed only the first hundred. With shuffle on, the pages stand in the
  order the queue plays them, numbered as the queue goes.

### Changed

- A page turns by its last spine, not while scrolling: the template engine of Kiosk Satellite has no
  event for the end of a scroll. A page that turned starts at its left, and a track list that turned
  starts at its top.
- Where a page and an item with many tracks are more than Kiosk Satellite takes for the data of a
  plugin together, the page of the shelf stands shorter while the item is out.
- **The badges at the top of the README are read live from shields.io,** as most projects have them.
  Until now they were files, and the Build workflow wrote the build badge into the repository, which
  the protection of `main` does not let it: a failed build would have gone on showing *passing*. The
  Build workflow commits nothing now.

## [0.4.6] - 2026-12-24

Tried on an Echo Show 5 (1st gen) and on a Lenovo Smart Display 10.

### Changed

- **Where the rows stand depends on the form.** In a view, Kiosk Satellite's label and its Close
  button take the ends of the strip above the shelf, so the rows stand in the middle of the screen
  and refresh and the player stand at the right of the bar under the shelf, as in 0.4.5. On a
  dashboard card, which has neither, the rows stand at the left of the strip, refresh beside them
  and the player at its right, and the bar under the shelf is only the letter index.

### Added

- **A new icon:** two spines, a cover with its play sign and a disc, in violet and teal. It replaces
  the drawing of the shelf in the plugin, and with it in the lists of Kiosk Satellite and of Community
  Plugins. The play sign is a hole, so it is dark on a dark kiosk and white on a light one. With the
  old drawing `tools/icon.py` is gone.
- **The README opens with the logo,** one for a dark design and one for a light one, and shows
  whichever the reader's design is.
- **Badges for the release and the build stand at the top of the README,** in the size of those of
  Kiosk Satellite's README. The install button stands once, in *Installation*. A Build workflow runs
  the tests on every push and writes the build badge.

## [0.4.5] - 2026-12-24

Tried on an Echo Show 5 (1st gen) and on a Lenovo Smart Display 10, the latter as a card, in the dark
look and in the light one.

### Changed

- **The play buttons stand in the middle of the band** under the cover, without the dark box that
  was around them. Shuffle stands at the right of the volume now, as large as its mute and the same
  way from the slider, which makes the slider shorter.

## [0.4.4] - 2026-12-24

Checked without a device so far.

### Added

- **The Look setting:** Dark, Light or Follow the kiosk. Light is the shelf in daylight: a linen
  stage, a pale board and the writing in brown. The spines and the item that is out keep their own
  colors in both. Follow the kiosk takes whichever the kiosk shows.

### Changed

- **The rows stand in the middle of the strip above the shelf.** Refresh and the player moved to the
  right of the bar under the shelf, where only the letter index was. The index takes the width that is
  left, and the player's name is cut where that is little.
- **The album that plays wears the accent as a bar over the head of its spine,** as it did at first,
  no longer as a frame around the spine.

### Fixed

- **On a tall shelf the volume is no longer cut off,** as on a Lenovo Smart Display 10. The band
  under the cover took three tenths of the item, which is not room for the large controls. The band
  now takes what they need, and the cover is what is left. The controls are large where the item is
  tall enough for them, from 344 dp, and small on a shorter shelf, whatever the screen's class says.
  On an Echo Show 5 nothing changes: a band of 82 and a cover of 212.

## [0.4.3] - 2026-12-24

Checked without a device so far.

### Changed

- **Five commands instead of nineteen.** Every command a plugin declares is listed under **Actions**
  on its page in the Plugin Manager, and the shelf had nineteen there. They are bundled now: `open`
  shows the shelf, a row, a row under a letter, or pulls out an item; `close`, `stop` and `pause` do
  what they say; and `press/<button>` runs a button of the shelf, such as `press/track/3` or
  `press/volume/40`. A gesture or a dashboard link that names one of the old commands needs the new
  one; see *Commands* in the README.

### Added

- **The Music Assistant address is found by itself.** Home Assistant loads the player's picture from
  Music Assistant's picture proxy, whose address names the server, and the plugin reads it off the
  player's entity. The **Music Assistant address** setting stays for when that address is not the one
  the kiosk reaches, and can be left blank.

## [0.4.2] - 2026-12-24

The same look, written smaller, so that there is room for a look of its own for each kind of library.
Tried on an Echo Show 5 (1st gen) and on a Lenovo Smart Display 10, and drawn with the vector widget
of Kiosk Satellite itself: `tools/ms_render_test.dart` writes the drawings of the stage as images.

### Changed

- **The shelf is one drawing.** The spine was written six times: for four windows of the shelf, and
  for the spines before and after the item that is out. The repeat of a drawing takes 200 items where
  a repeat block takes 50, so the shelf is one drawing in the scroll, and each of the other two a
  drawing of its own. What does not move in a drawing is recorded once.
- **The letter index is one drawing** too, with a letter's share of the bar each. It was the same
  block 26 times.
- The stage is 25.7 KB. It was 43.1 KB. A card's template may be 64 KB and a view's 128 KB.
- A spine shows the colors of two services at most. A drawing has at most 2000 operations, a spine
  takes nine, and so 200 spines keep within that whatever they are on.

### Added

- An icon, drawn by `tools/icon.py`.
- `tools/ms_render_test.dart`, which stands in a checkout of the app as `tools/ms_check.dart` does.

## [0.4.1] - 2026-12-24

What 0.4.0 showed on an Echo Show 5, laid out by a sketch of the user's, and a card for dashboards.
Not tried on a device on its own; 0.4.2, which holds all of it, was. `python tools/test.py` drives the
plugin through what the view and the card ask with a host that answers from sample data and refuses
the eleventh change in a second, and `tools/ms_check.dart` works every expression of the stage out
with the expression engine of Kiosk Satellite itself, as a view and as a card.

### Changed

- **An item comes out where its spine stood,** as on a shelf of records, no longer over the shelf in a
  panel. Up to two spines stay before it, as many as there are. The spines after it take a little more
  of the width than the tracks beside the cover, in a row that does not scroll while the item is out;
  what does not fit of it leaves the screen.
- **The item is as tall as the spines,** and a little narrower: four fifths of their height. Its cover
  is over a band in the item's colors, three tenths of the height, that says where the item comes from
  and holds previous, play, next, shuffle and the volume. That leaves the room beside the cover to the
  artist, the title, the progress and the tracks: six of them are read where four were.
- **The cover unfolds** from the width of the spine it came out of, and the band and the tracks fade in
  while it does.
- **The rows, refresh and the player are in the strip above the shelf,** where only Kiosk Satellite's
  label and Close button stood. The view keeps clear of both. The bar under the shelf is only the letter
  index now, spread over the whole width with a letter's share for each.
- **A spine reads from the top down:** the genre's symbol at the top, the title under it, the artist at
  the foot above the colors of the services. Before, both lines stood in the middle of the spine and
  the symbol and the colors floated around them. The accent bar at the head of a spine is gone; the
  item that is out, and the album that plays, are outlined in the accent instead.
- **The playback symbols have no circles around them.** Before, previous, play and next had one and
  shuffle and the volume had none. On the band they take the item's colors: its accent for play and
  for shuffle when it is on, its text color for the rest.
- A spine is lit from the left and shadowed at its right edge, so it looks round.

### Fixed

- **The cover shows.** It sat in a column, which does not read a width, so it came out without one
  and most of it was black. It is a box now, as wide as the item.
- **The plugin reads the covers the way Music Assistant names them:** the pictures of an album with the
  id of each one's copy on the server's picture proxy. It takes the proxy first, as the kiosk does,
  which also serves the covers of streaming services when the kiosk has no internet. A plugin cannot
  read the server's address from the kiosk's settings, so that is the new **Music Assistant address**
  setting. Without it, a picture that is on the internet still loads, and one that is only on the
  server shows a letter.
- The track lengths ran into the right edge of the item. The tracks sit in a box with padding.
- A letter jump while an item was out left it out, over a row that no longer had it in view. The item
  goes back first.

### Added

- **A card for the dashboards of Kiosk Satellite,** under **Add card** as **Music Shelf**. It shows the
  same stage as the view, and a dashboard draws neither Kiosk Satellite's label nor its Close button
  over it. The plugin reads the library while the card is on screen, and hands the card the player and
  the other settings, since a card has settings of its own and none of the plugin's.
- **The genre's symbol on a spine is one of twelve,** a guitar for rock, a microphone for hip hop, a
  note for pop, a saxophone for jazz and so on, each for a family of music. Music Assistant rarely has
  a genre for an album itself, so an album takes the genre of its artist: the plugin reads the artists
  once the library is there, when few albums name a genre. An album by someone without a genre has the
  album symbol, as before.
- The **Music Assistant address** setting.
- `open` takes the shelf's height as a third argument, which the spine's tap passes on.
- `tools/ms_check.dart`.

## [0.4.0] - 2026-12-24

Tried on an Echo Show 5. Before that, everything below was checked without one: `python tools/test.py`
reads every expression of the view with the app's rules, and drives the plugin through what the view
asks with a host that answers from sample data.

### Added

- **The library comes live from Music Assistant:** albums, playlists and radio stations, read
  through the connection the kiosk already has. The hand-made shelf list is gone.
- **A stage that fills the screen:** the shelf over the whole width, a bar at the bottom for Albums,
  Playlists and Radio, with the player's name.
- **The spines** are read from the top down: a symbol that tells the album's genre, the title, and
  near the foot the artist over colors, one for each service the item is on.
- **The letter index** in the bottom bar starts the row with the artists under that letter. Tapping
  the letter again starts the row at its beginning. Letters without an item are dimmed.
- **An album page.** Tap a spine and the item comes out in the middle: its cover, or its first
  letter in the item's colors when there is no artwork, the artist, the year, the tracks and the
  running time. A tap on a spine only opens the album; playback starts from play, the cover or a
  track.
- **Playing:** previous, play or pause, next, a progress bar to drag with the time on both sides,
  the volume and mute. The play button pauses what plays, goes on with the album where it was
  paused, and starts the album when the player plays something else or nothing.
- **The track that plays** has moving bars, and a pause sign while it is paused. An album that
  plays is not put back. Nor is one whose tracks the player still holds when Music Assistant
  switches a paused player off after a while.
- **Service and quality:** a badge on the band names the service and the best copy's quality, such
  as Music Assistant · FLAC 24/96.
- **Holding a track** offers *PLAY NEXT* and *ADD TO THE END*.
- **Stop & shelve:** the SHELF pill stops what plays of the item and puts it back. Holding the pill
  only puts it back.
- **Shuffle** toggles Music Assistant's shuffle, and the tracks then stand in the order the queue
  plays them.
- **Back by itself:** an item that nobody touches while nothing of it plays goes back. The **Back
  to the shelf after** setting sets the time, from 0 (stay out) to 300 seconds, 30 by default.
- The **Album order** setting and the **Show readings** setting for bug reports.
- The commands `refresh`, `tab`, `letter`, `open`, `close`, `stop`, `play`, `track`, `hold`,
  `cancel`, `playnext`, `append`, `pause`, `previous`, `next`, `mute`, `volume`, `seek` and
  `shuffle`, which a gesture or Home Assistant can run.
- `tools/PlayHarness.java` drives the plugin without a device.

### Changed

- The plugin has code now, a small Java class, because a template alone cannot read a list from
  Music Assistant.
- The view uses the full-screen layout, so there is no header bar and no margin around the stage.
- The view template is written by `tools/stage.py`, because the template language repeats a block
  for every window of the shelf and every letter.

### Planned

- A search.
- The audio quality on the spine itself.
- Spine colors taken from the cover.
