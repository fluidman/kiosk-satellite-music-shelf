# Changelog

All notable changes to Music Shelf are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), the version numbers follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- A page for the Lenovo Smart Clock (1st gen), which is not tested yet.
- `tools/media.py`: the screenshots of a look, an animation out of takes, the table of a gallery, and
  a check of the links and the media of the documentation.

### Changed

- The README is rebuilt for GitHub, the Community Plugin Store and the Plugin Manager: the wordmark
  that follows the scheme, badges, an animated preview of the dark look on an Echo Show 5 and one of
  the light look on a Lenovo Smart Display 10 in a fold, the four views, the features, the devices,
  the requirements and the setup, the installation, the documentation, the roadmap and the support.
- The documentation is parted into views, which say how a view works, and devices, which show how it
  looks on a device, each with a gallery of real screenshots in both looks. Every picture stands once,
  under `docs/media/`, and the wordmark under `docs/branding/`.

### Removed

- The GIFs. The previews and the animations of the views are animated WebP now, less than half their
  size.

## [0.6.0] - 2026-12-28

### Added

- Audiobooks stand on the shelf as books, in a row of their own, by author. Every book is as tall
  and as wide as its own. Pulled out, a book opens with its cover, its chapters and the playback
  controls, and it goes on where it was left. A tap on a chapter plays from there, and a tap on the
  cover starts it over. This needs a provider for audiobooks in Music Assistant.
- Podcasts stand on the shelf as their covers, higher than wide, as magazines in a rack that
  overlap a little, with a badge that says how many episodes they have. A tap opens the podcast
  with a square cover, its episodes and the next one to hear, which plays at once. The other
  podcasts stand to the right of the episodes as the same covers, overlapping a little more. This
  needs podcasts in Music Assistant.

### Changed

- The row of the spines to the right of an item that is out is as wide as the tracks, beside a
  cover and beside a cassette. It was wider beside a cover.
- Under a cover and under a cassette lies the same band: mute at the left of the playback
  controls, shuffle at their right where there is one, and the volume as a bar on the lower edge,
  with **−** and **+** that take a step of two percent. The cassette's keys are gone, its controls
  stand under it, and its card is a little narrower on a short screen. A book's band names no
  service and has no shuffle. Every cover is larger, and an album's is nearly square now.
- Music Shelf has a new plugin icon, with books and a CD on a dark ground. The Plugin Manager and
  Community Plugins show it.

## [0.5.8] - 2026-12-26

### Changed

- An album plays as soon as you pull it out, as a playlist does. It starts the album when the
  player plays something else or nothing, goes on where the album was paused, and starts nothing
  while the album plays already. A radio station is only shown, as before.
- Cassettes stand lower than CDs, as on a real shelf. On a short screen, as on an Echo Show 5, a
  cassette ends a tenth of the shelf's height under a CD, on a tall one about a quarter.
- The GIFs and the screenshots show both.

## [0.5.7] - 2026-12-26

### Added

- After the last spine of a row, its first spines stand again, as many as a screen holds, so that
  the shelf has no end. The row to the right of an item that is out goes round once: after the
  last item, the first ones follow up to the open one.

### Changed

- An item that is out keeps its own spine at its left. A tap on it puts the item back and the music
  goes on. The items after it stand to the right of the tracks in a row that scrolls. A tap on one
  of them puts the open item back and pulls that one out. Before, an album showed up to two spines
  before it and a cassette three after it, and neither scrolled.
- The name on the label of a cassette is in a handwriting for a playlist of your own, and in print
  for one from a service. Kiosk Satellite draws this from the release after 2026.12.36 on. Older
  ones draw both in the font of the theme.
- The README shows the albums and the playlists in one animated preview, and each page of a view
  opens with a GIF of its view. The screenshots in `docs/views/` show the new layout. The GIFs and
  the screenshots were taken on Kiosk Satellite 2026.12.37, with a shelf of 50 albums.
- `python tools/test.py` fails on an expression of a template whose brackets or quotes do not
  close. Kiosk Satellite drops such an expression without a word, and its value stays empty.

## [0.5.6] - 2026-12-25

### Fixed

- A playlist that plays stays out until it is put back. Before, it could go back by itself when a
  track played that the list did not know by its id, or when the player could not be read for a
  moment, and **SHELF** then stopped nothing.
- Such a track is told by its title and its length now.
- Where the player cannot be read, **SHELF** stops a playlist that was started from the shelf anyway.

## [0.5.5] - 2026-12-25

### Changed

- The switch at the top shows only the rows that have content. A row that loses its last item does
  not show any longer: the first row with content does.
- Where the rows do not fit on the screen, the switch becomes one pill that opens a list of the
  rows. The list closes by choosing a row, by a tap anywhere else, and by itself after eight seconds.

### Fixed

- A playlist whose tracks are more than Kiosk Satellite takes in one answer, 512 KB, played but
  showed "Music Assistant: too_large" instead of its tracks. Its tracks are now asked for in shorter
  pages.

## [0.5.4] - 2026-12-25

### Changed

- The cassette stands on a card as tall as the shelf, a little lighter than the playlist's own color.
  Mute and the volume are at the foot of the card. Before, they sat on a separate pill under the
  cassette, with the stage showing around both.
- The README opens with an animated preview. `docs/views/` has screenshots of the albums and the
  playlists in both looks: the shelf, and an item that plays.
- The changelog and the notes in `docs/` are shorter and plainer.

## [0.5.3] - 2026-12-25

No changes in the plugin itself, only in the documentation.

### Changed

- The README is shorter. It says what the plugin does, how to install and set it up, and what to do
  when something does not work. The commands, the notes on the template engine and how a release is
  made moved to `docs/commands.md` and `docs/development.md`.
- The templates are checked out with LF line endings everywhere (`.gitattributes`). A package built
  on Windows is therefore the same as one built by the release workflow.

## [0.5.2] - 2026-12-25

### Added

- Playlists stand on the shelf as spines, like albums, with a cassette for their symbol. Tapping a
  playlist spine pulls out a cassette in its place.
- The cassette shows the playlist name over a band in the playlist colors. The band names the
  source, the track count and the tape length (C60, C90 or C120). Below it are a window with two
  reels and the previous, play or pause, next and shuffle buttons.
- While the playlist plays, the hubs turn. The reel with less tape turns faster, and the tape winds
  from the left reel to the right one, in the order the player plays it. When it is put back, the
  cassette winds back to its start.
- Mute and volume sit under the cassette, on a strip in the playlist color like the band of its
  label, so they show under every cassette. The tracks stand beside it on a card in the playlist
  colors.
- The readings of the **Show readings** setting say whether a cassette is open, how wide it is and
  where its tape stands.

### Changed

- A playlist starts playing as soon as it is pulled out. An album still only opens on a tap. The
  playlist starts when the player plays something else or nothing, resumes where it was paused, and
  is left alone while it is already playing. **Shelf** stops it and puts it back, as it does with an
  album. The same applies to `open/playlists/<place>/<height>` from a gesture or Home Assistant.
- The cassette stands between its spine and its tracks, in a box like a cover, so it keeps its
  width: as wide as the shelf height allows, and narrower on a tall shelf so its tracks keep their
  room beside it. Its own spine stays at its left, and a tap on it puts the cassette back. To its
  right stand its name, the progress and its tracks, then up to three more cassettes of the row. The
  tracks take the remaining width.
- Playlist spines are wider than album spines, for the cassette on them: 34 on a short shelf and 44
  on a tall one, where an album's are 26 and 36.
- A playlist from a service shows its cover at the left of the cassette's label, with the lines
  beside it, and again beside its name over the tracks. A playlist made by a person has none. Every
  playlist is in the library, so the plugin tells the two apart by the playlist owner. A drawing
  cannot show a picture from the network, so the cover is a box over the drawing.
- While a playlist is open, the plugin reads the player's entity every four seconds to follow the
  playing track. For an album it reads it only when a control is used. Not every Music Assistant
  names the playlist in the player's entity, and the entity names a track by the id its provider
  gives it, where Music Assistant names it `library://track/<item>`. The plugin therefore detects
  the open playlist by the playing track, its URI or that id, and publishes it as `plays`.
- The Community Plugins check is no longer in `tools/`. It is part of the plugin SDK now, and the
  directory runs it on every release. `python tools/test.py` checks instead that a built package
  holds the manifest of its version, its code, the assets of the tree as they are, and nothing else.
- The card template is 48.3 KB, up from 31.7 KB. A card's template may be 64 KB.

### Limits

- The tape follows the playing track. The plugin reads the player every four seconds, so a change of
  the track shows within four seconds.
- A playlist owned by a person counts as that person's own, since its owner is not a service. It has
  no cover in the cassette's label.

## [0.4.7] - 2026-12-24

### Added

- Libraries of any size fit on the shelf. The shelf used to hold the first 200 items of each kind.
  The library is read a page at a time now, up to 5000 per kind, and the shelf shows it in pages.
  The last spine of a page, **More albums**, **More playlists** or **More stations**, brings the
  next page, which begins with **Previous albums** and so on. The letter index covers the whole
  library.
- The track list shows its tracks in pages. An item with more tracks than one page holds, which is
  99, ends with **More tracks**, and the next page begins with **Previous tracks**. Until now an
  item with more than 100 tracks showed only the first hundred. With shuffle on, the pages stand in
  the order the queue plays them, numbered as the queue goes.

### Changed

- A page turns on its last spine, not while scrolling. The template engine of Kiosk Satellite has no
  event for the end of a scroll. A page that has turned starts at its left, and a turned track list
  at its top.
- Where a page and an item with many tracks exceed what Kiosk Satellite takes for the data of a
  plugin together, the page of the shelf stands shorter while the item is open.
- The badges at the top of the README are read live from shields.io, as most projects have them.
  They were files before, and the Build workflow wrote the build badge into the repository, which
  the protection of `main` does not allow. A failed build would have gone on showing *passing*. The
  Build workflow commits nothing now.

## [0.4.6] - 2026-12-24

### Changed

- Where the rows stand depends on the form. In a view, Kiosk Satellite's label and its Close button
  take the ends of the strip above the shelf, so the rows stand in the middle of the screen and
  refresh and the player stand at the right of the bar under the shelf, as in 0.4.5. On a dashboard
  card, which has neither, the rows stand at the left of the strip, refresh beside them and the
  player at its right, and the bar under the shelf is only the letter index.

### Added

- A new icon: two spines, a cover with its play sign and a disc, in violet and teal. It replaces the
  drawing of the shelf in the plugin, and with it in the lists of Kiosk Satellite and of Community
  Plugins. The play sign is a hole, so it is dark on a dark kiosk and white on a light one. With the
  old drawing, `tools/icon.py` is gone.
- The README opens with the logo, one for a dark design and one for a light one, and shows whichever
  the reader's design is.
- Badges for the release and the build stand at the top of the README, in the size of those of
  Kiosk Satellite's README. The install button stands once, in *Installation*. A Build workflow runs
  the tests on every push and writes the build badge.

## [0.4.5] - 2026-12-24

### Changed

- The play buttons stand in the middle of the band under the cover, without the dark box that was
  around them. Shuffle stands at the right of the volume now, as large as its mute and the same way
  from the slider, which makes the slider shorter.

## [0.4.4] - 2026-12-24

### Added

- The **Look** setting: Dark, Light or Follow the kiosk. Light is the shelf in daylight: a linen
  stage, a pale board and the writing in brown. The spines and the open item keep their own colors
  in both. Follow the kiosk takes whichever the kiosk shows.

### Changed

- The rows stand in the middle of the strip above the shelf. Refresh and the player moved to the
  right of the bar under the shelf, where only the letter index was. The index takes the width that
  is left, and the player's name is cut where that is little.
- The album that plays wears the accent as a bar over the head of its spine, as it did at first, no
  longer as a frame around the spine.

### Fixed

- On a tall shelf the volume is no longer cut off, as on a Lenovo Smart Display 10. The band under
  the cover took three tenths of the item, which is not room for the large controls. The band now
  takes what they need, and the cover is what is left. The controls are large where the item is tall
  enough for them, from 344 dp, and small on a shorter shelf, whatever the screen's class says. On
  an Echo Show 5 nothing changes: a band of 82 and a cover of 212.

## [0.4.3] - 2026-12-24

### Changed

- Five commands instead of nineteen. Every command a plugin declares is listed under **Actions** on
  its page in the Plugin Manager, and the shelf had nineteen there. They are bundled now: `open`
  shows the shelf, a row, a row under a letter, or pulls out an item. `close`, `stop` and `pause` do
  what they say. `press/<button>` runs a button of the shelf, such as `press/track/3` or
  `press/volume/40`. A gesture or a dashboard link that names one of the old commands needs the new
  one, see `docs/commands.md`.

### Added

- The Music Assistant address is found by itself. Home Assistant loads the player's picture from
  Music Assistant's picture proxy, whose address names the server, and the plugin reads it off the
  player's entity. The **Music Assistant address** setting stays for when that address is not the
  one the kiosk reaches, and can be left blank.

## [0.4.2] - 2026-12-24

The same look, written smaller, so that there is room for a look of its own for each kind of
library.

### Changed

- The shelf is one drawing. The spine was written six times: for the four windows of the shelf, and
  for the spines before and after the open item. The repeat of a drawing takes 200 items where a
  repeat block takes 50, so the shelf is one drawing in the scroll, and each of the other two a
  drawing of its own. What does not move in a drawing is recorded once.
- The letter index is one drawing too, with a letter's share of the bar each. It was the same block
  26 times.
- A spine shows the colors of two services at most. A drawing has at most 2000 operations, a spine
  takes nine, and so 200 spines keep within that whatever they are on.

### Added

- An icon, drawn by `tools/icon.py`.
- `tools/ms_render_test.dart`, which stands in a checkout of the app as `tools/ms_check.dart` does.

## [0.4.1] - 2026-12-24

### Changed

- An item opens in the place of its spine, no longer in a panel over the shelf. Up to two spines
  stay before it, as many as there are. The spines after it take a little more of the width than the
  tracks beside the cover, in a row that does not scroll while the item is open. What does not fit
  of it leaves the screen.
- The item is as tall as the spines, and a little narrower: four fifths of their height. Its cover
  is over a band in the item's colors, three tenths of the height, that says where the item comes
  from and holds previous, play, next, shuffle and the volume. The room beside the cover goes to the
  artist, the title, the progress and the tracks. Six of them are read where four were.
- The cover unfolds from the width of the spine it came out of, and the band and the tracks fade in
  while it does.
- The rows, refresh and the player are in the strip above the shelf, where only Kiosk Satellite's
  label and Close button stood. The view keeps clear of both. The bar under the shelf is only the
  letter index now, spread over the whole width with a letter's share for each.
- A spine reads from the top down: the genre's symbol at the top, the title under it, the artist at
  the foot above the colors of the services. Before, both lines stood in the middle of the spine and
  the symbol and the colors floated around them. The accent bar at the head of a spine is gone. The
  open item, and the album that plays, are outlined in the accent instead.
- The playback symbols have no circles around them. Before, previous, play and next had one, and
  shuffle and the volume had none. On the band they take the item's colors: its accent for play and
  for shuffle when it is on, its text color for the rest.
- A spine is lit from the left and shadowed at its right edge, so it looks round.

### Fixed

- The cover shows. It sat in a column, which does not read a width, so it came out without one and
  most of it was black. It is a box now, as wide as the item.
- The plugin reads the covers the way Music Assistant names them: the pictures of an album with the
  id of each one's copy on the server's picture proxy. It takes the proxy first, as the kiosk does,
  which also serves the covers of streaming services when the kiosk has no internet. A plugin cannot
  read the server's address from the kiosk's settings, so that is the new **Music Assistant address**
  setting. Without it, a picture that is on the internet still loads, and one that is only on the
  server shows a letter.
- The track lengths ran into the right edge of the item. The tracks sit in a box with padding.
- A letter jump while an item was open left it open, over a row that no longer had it in view. The
  item goes back first.

### Added

- A card for the dashboards of Kiosk Satellite, under **Add card** as **Music Shelf**. It shows the
  same stage as the view, and a dashboard draws neither Kiosk Satellite's label nor its Close button
  over it. The plugin reads the library while the card is on screen, and hands the card the player
  and the other settings, since a card has settings of its own and none of the plugin's.
- The genre's symbol on a spine is one of twelve, a guitar for rock, a microphone for hip hop, a
  note for pop, a saxophone for jazz and so on, each for a family of music. Music Assistant rarely
  has a genre for an album itself, so an album takes the genre of its artist. The plugin reads the
  artists once the library is there, when few albums name a genre. An album by someone without a
  genre has the album symbol, as before.
- The **Music Assistant address** setting.
- `open` takes the shelf's height as a third argument, which the spine's tap passes on.
- `tools/ms_check.dart`.

## [0.4.0] - 2026-12-24

### Added

- The library comes live from Music Assistant: albums, playlists and radio stations, read through
  the connection the kiosk already has. The hand-made shelf list is gone.
- A stage that fills the screen: the shelf over the whole width, a bar at the bottom for Albums,
  Playlists and Radio, with the player's name.
- The spines are read from the top down: a symbol that tells the album's genre, the title, and near
  the foot the artist over colors, one for each service the item is on.
- The letter index in the bottom bar starts the row with the artists under that letter. Tapping the
  letter again starts the row at its beginning. Letters without an item are dimmed.
- An album page. A tap on a spine opens the item in the middle: its cover, or its first letter in
  the item's colors when there is no artwork, the artist, the year, the tracks and the running time.
  A tap on a spine only opens the album. Playback starts from play, the cover or a track.
- Playing: previous, play or pause, next, a progress bar to drag with the time on both sides, the
  volume and mute. The play button pauses what plays, goes on with the album where it was paused,
  and starts the album when the player plays something else or nothing.
- The track that plays has moving bars, and a pause sign while it is paused. An album that plays is
  not put back. Nor is one whose tracks the player still holds when Music Assistant switches a
  paused player off after a while.
- Service and quality: a badge on the band names the service and the best copy's quality, such as
  Music Assistant · FLAC 24/96.
- Holding a track offers *PLAY NEXT* and *ADD TO THE END*.
- Stop and shelve: the **SHELF** pill stops what plays of the item and puts it back. Holding the
  pill only puts it back.
- Shuffle toggles Music Assistant's shuffle, and the tracks then stand in the order the queue plays
  them.
- Back by itself: an item that nobody touches while nothing of it plays goes back. The **Back to the
  shelf after** setting sets the time, from 0 (stay out) to 300 seconds, 30 by default.
- The **Album order** setting, and the **Show readings** setting for bug reports.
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
- Audio quality on the spine itself.
- Spine colors taken from the cover.
