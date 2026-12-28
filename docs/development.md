# Development

The plugin is small: one Java class, one Python script and the JSON template it writes.

- `MusicShelfPlugin` reads the library with Music Assistant's `music/*/library_items` commands, 200
  items per page and up to 5000 per kind. It also reads the artists when few albums name a genre,
  and the tracks of the open item, 500 at a time. It publishes one page of the shelf, which rows
  have content, and one page of the track list as card data, which the host takes 64 KB of for
  everything together. The whole library stays in the plugin.
  An item plays as soon as it comes out, an album as a cassette does: the plugin reads the player
  once and starts the item unless the player plays it already. It starts an album at one track and
  adds tracks with `player_queues/play_media`, and it reads the queue for the shuffled order. While
  a playlist is open, the plugin reads the player's entity every
  four seconds so the cassette's tape shows where the playlist is. The plugin reports the tape
  length and how far the tracks before the playing one reach, and the view adds how far that track
  has got. Not every Music Assistant names the playlist in the player's entity, and the entity names
  a track by the id its provider gives it, with the provider's instance. The plugin therefore tells
  whether the player plays the open playlist by the track that plays, by its id or, where that
  differs, by its title and length, and publishes it as `plays`.
- Audiobooks are a fourth kind, read with `music/audiobooks/library_items`. A book is one item to
  Music Assistant, and its chapters are places in it, in seconds, which the book carries in its
  metadata: `readChapters` asks for it with `music/audiobooks/get_audiobook`, as the library keeps
  it first and, where that one names no chapters, as its provider keeps it. A book is never asked
  for tracks, for its id in the library can be an album's. A chapter is started by seeking there
  while the book plays, and else by starting the book on the player's Music Assistant queue with
  `player_queues/play_media` and a `start_position`, which goes on where the book was left without
  one. Without a queue the book goes through Home Assistant, where it was left too. Every book has
  a size of its own, from its address in the library and from how long it is. The plugin publishes
  it as `w`, in standard spines, and `hf`, the part of the shelf's height it takes, and where the
  book starts in the row as `at`.
- Podcasts are a fifth kind, read with `music/podcasts/library_items`, 50 per page. Their covers
  stand in a `repeat`, not in a drawing, for a drawing cannot show a picture from the network, with
  a drawing over them that takes the taps, as the spines do. A tap pulls the podcast out and says
  how tall the shelf is, which the plugin keeps in its data directory, for the covers are as wide as
  the shelf is tall. Each cover reaches a little over the one before it: the tile is narrower than
  its cover, which stands in a row and is drawn beyond it, for a row does not cut, while a stack
  does. The same tiles stand beside the episodes, overlapping more, each a column as tall as the
  row that sets its cover at the end, for a scroll sets what it shows at its top; such a column must
  not stretch, for the width of a scroll's row is not bounded. The episodes come with
  `music/podcasts/podcast_episodes`, forty at a time, for an episode carries its show notes, which
  makes an answer heavy. A server that names the command `music/podcasts/episodes` is asked that way
  after one refusal. The next episode to hear is asked for on its own, the oldest that was not
  played to the end, in an answer of one, so that it plays before the list has read every page. The
  queue of the player takes it and up to nineteen newer episodes after it.
- Every control of the view is a dashboard link to one of the plugin's commands. This is how the
  plugin knows when the item was last touched, and it puts the item back when nobody has touched it
  for a while.
- `tools/stage.py` writes the stage, with the template blocks of Kiosk Satellite, to
  `assets/views/music-shelf.json` and to `assets/cards/music-shelf.json`: the same stage for the
  view and for the card. The template language has no include, so what is drawn more than once is a
  repeat: the shelf is one drawing over the whole row, and the letter index another. The cassette is
  a drawing too, with channels. The engine turns its reels and winds its tape by itself, and nothing
  reaches the plugin per frame.
- `tools/PlayHarness.java` drives the plugin without a device.
- `tools/ms_check.dart` evaluates every expression of the stage with the expression engine of Kiosk
  Satellite itself. It has to stand in a checkout of the app to reach the engine, see its first
  lines. It is a test tool and not part of the plugin, and it holds no code of the app.
- `tools/ms_render_test.dart` draws the drawings of the stage with the vector widget of Kiosk
  Satellite itself and writes them as images, in the dark look and in the light one, to review a
  change without a device. It stands in a checkout of the app too.

## Building and testing

```sh
python tools/stage.py    # after a change to the stage
python tools/test.py     # the manifest, the sources, 177 checks of the plugin, the templates, a built package
python tools/build.py    # dist/music-shelf-<version>.zip and its .sha256
```

`tools/test.py` needs `JAVA_HOME` (JDK 17 or newer) and `ANDROID_HOME`. If `dist/` holds a package,
the test checks that it is the package of this tree: build again after a change.

In a checkout of the Kiosk Satellite app, with `tools/ms_check.dart` in its `tool/` folder and
`tools/ms_render_test.dart` in its `test/` folder, `dart tool/ms_check.dart <template>` evaluates
every expression, and this writes the drawings as images:

```sh
MS_TEMPLATE=<this repository>/assets/cards/music-shelf.json MS_OUT=<a folder> flutter test test/ms_render_test.dart
```

The template language is documented in the
[Kiosk Satellite plugin SDK](https://github.com/jxlarrea/kiosk-satellite-plugins). In its `docs/`
folder: blocks, expressions and actions in `dashboard-cards.md`, what a view adds in `views.md`, and
the Music Assistant commands in `music-assistant.md`.

Two things the documentation does not spell out:

- `mix(color, color, t)` blends between two colors, and `alpha(color, a)` sets the opacity. The card
  under the cassette is the playlist color mixed 24 % toward white.
- A padding or margin of four numbers is read as top, right, bottom, left, as in CSS. Two numbers
  mean vertical and horizontal.

## The card on a dashboard

A dashboard draws nothing over its cards, so the stage should reach the edges. Give the dashboard no
header and no footer, margins of 0, and the background `#120D0A` in the dark look or `#EDE4D8` in
the light one, the color of the stage. Give the card all 12 columns and as many rows as fit, 7 on an
Echo Show 5. The card takes the player and the other settings from the plugin's settings page.

## Template engine notes

Things the template engine of Kiosk Satellite 2026.12.33 does not do, and what this template does
instead:

- Expressions in `position` have no effect. A block is placed with rows, columns and spacers
  instead.
- An expression that is not whole is dropped without a word on the kiosk, and its value stays
  empty. Only the log of the admin pages of Kiosk Satellite names it. So `tools/test.py` fails on an
  expression whose brackets or quotes do not close.
- `+` binds before `?:`, as in JavaScript: `a + b ? x : y` asks whether `a + b` is true. What is
  added to a link goes in parentheses, and so does a `?:` that something is added to: in
  `c ? a : b + d` only `b` gets `d`.
- A row, a column and a stack have no padding, and a list of values does not hold expressions. What
  needs padding is a box around it, with its padding as one expression.
- A `repeat` block draws at most 50 items. The repeat of a drawing takes 200, and a drawing has at
  most 2000 operations. The shelf is therefore one drawing, at nine operations per spine, so a page
  holds 200 spines. The track list is two repeats of 50, so its page holds 100 lines. A drawing may
  hold two repeats, which share the 2000: the shelf draws its spines over the row, and once more
  over the first spines that follow the last, each in its own place further along.
- A scroll tells nothing about where it stands and fires no event when it reaches its end. So
  nothing is loaded while scrolling: the last spine of a page asks for the next page, and the last
  line of the track list for the next tracks. A scroll cannot be sent back to its start either, so
  a row is not made endless that way: the first spines stand again after the last.
- A gradient of a drawing needs `stops` to say where its colors stand. With more than two colors and
  no `stops`, it draws nothing. A box's gradient leaves them out. A list of values in a gradient is
  not evaluated, so its stops that depend on the drawing are one expression.
- A stroke takes a gradient too. So the accent over the head of a spine is the stroke of the spine
  itself, transparent but for its first few pixels.
- A `flex` share is a number, not an expression. So the row of the spines after the tracks has the
  same share as the tracks, beside a cover and beside a cassette. Wider beside a cover, as it was,
  took a second scroll for the cassette, and that does not fit in the 64 KB of a card's template
  with the audiobooks.
- No two spines of a row of books are as wide, so the view cannot count places there: the plugin
  says where every book starts, and the repeat places a spine by that number. The first books that
  follow the last, and those to the right of a book that is out, stand by the same numbers, moved
  by where that row starts. An expression cannot join two lists, so a drawing with two such rows has
  two repeats, each with the whole of a spine's operations.
- Only a box takes a width of its own. A column with a width is as wide as its content, whatever the
  space. So the cassette's column stands in a box.
- A box with an `align` grows to fill what it is given. A stack stands a child that has no position
  in the middle, or where the child's own `align` says. So a box that stands elsewhere in a stack
  and takes touches, as a book's mute, stands in a row with that align, which is only as wide as the
  box: with the align on the box itself its touch would cover the whole stack.
- A drawing cannot show a picture from the network. So the cover in a cassette's label is a box over
  the drawing, in a stack with it, placed by the padding of the stack's child.
- The text of a drawing is never cut with an ellipsis and does not wrap. So the name on a cassette
  is counted in characters: smaller from 33, cut with an ellipsis from 41, and beside a cover from
  26 and 33. The line under it, which says where the playlist comes from and how long it is, is
  smaller from 41 and cut from 47, and beside a cover from 33 and 38.
- Up to 2026.12.36, a text has no `font` and takes the one of the theme. From the next release on,
  the name on a cassette's label takes one: `casual`, a handwriting that comes from the device, for
  a playlist of a person's own, and `oswald`, which comes with the app, for one of a service. Both
  fit as many characters as the font of the theme, so the counts above stay.
- A scroll keeps its position while the template is redrawn, and starts over when it is hidden and
  shown again. Only content narrower than the screen brings it back to its start. So after a jump
  the plugin shows four spines first and the rest of the row a moment later, the shelf stays under
  the open item instead of being hidden, and after a page of the track list turned the plugin shows
  three lines first and the rest a moment later, so the new page starts at its top.
- A row wider than its space is cut at its own edge, without a message in a release build. So the
  spines after the item that is out stand in a scroll, which fills the stack it is given.
- A plugin may change its data ten times a second, and the host takes 64 KB for all of it together.
  The plugin publishes only what changed, and retries a step that Kiosk Satellite refused for that
  reason. Where a page and an item with many tracks take more than the host accepts together, the
  page stands shorter while the item is open, which does not show: the item covers the shelf.
- Kiosk Satellite draws the whole view again for every change of a plugin's data. That takes about
  a third of a second on an Echo Show 5 and about a second and a half on a Lenovo Smart Display 10,
  where the reels of a cassette also turn at only a few frames a second while it plays. So the
  plugin keeps to what changed, and nothing is published while a track plays. The bar and the time
  of the track do not go on then: the Music Assistant integration of Home Assistant writes how far
  the player has got only when the state of the player changes. A tape that moves with the track
  waits for a view that is cheaper to draw.
- A plugin cannot read the Music Assistant address the kiosk holds. The plugin reads it off the
  player's entity in Home Assistant instead, and asks for it only when that does not work.
- Every command a plugin declares is listed under **Actions** on its page in the Plugin Manager, and
  a link runs only a declared command. So the shelf's own buttons are one command, `press`.
- A template reads whether the kiosk's theme is dark as `skin.dark`. So the look can follow the
  kiosk.
- The top strip of a full-screen view is where Kiosk Satellite puts its label and its Close button.
  How wide they are differs with the device. So in a view the rows stand in the middle of the
  screen, where neither reaches, and refresh and the player stand in the bar under the shelf. Only
  the view has that strip. The card stands on a dashboard, which draws nothing over it, so there the
  rows stand at the left of the strip, refresh beside them and the player at its right.
- The width of the screen is not given to an expression. `view.layout` only names its class: `narrow`
  under 640 wide, `short` under 600 high, `roomy` otherwise. So whether the rows fit on the switch is
  worked out from the class, with the least width that class has on a tested device.
- A color written as `rgba(...)` inside an expression is read as a call of a function the engine
  does not have, and the value is null. As a string it is a color: `'rgba(0, 0, 0, 0)'`.
- A column keeps each child at its own width; `align: stretch` makes them as wide as the column. A
  `repeat` in a column stretches its items to the width it is given. In a row, where a block without
  a width of its own has endless room, that width is endless: the text is drawn and nothing around
  it. So the list of the rows is a box with a width of its own.
- Kiosk Satellite takes 512 KB for the answer of one Music Assistant command, and answers `too_large`
  beyond that. The tracks of an item are asked for 500 at a time, and where that is too large the
  page is halved until it is taken. The episodes of a podcast are asked for 40 at a time, and halved
  down to five.
- At most eight commands of a plugin may be pending at once, and Kiosk Satellite disables the plugin
  beyond that. So the pages of the library are asked for three at a time, and a page waits for one
  that came back.
- An image without a width takes the shape of its picture, wherever it is placed in a stack: a
  square picture stays a square, with the card's colour around it. Placed on all four sides it is
  drawn as large as its place, and `fit: cover` cuts it in the middle. The artwork of a podcast is
  square, so a cover in the shape of a magazine needs a width of its own, and an expression does
  not learn how tall the shelf is: only a tap on a drawing says it, as `box.h`. So the plugin keeps
  that height in its storage and publishes it with the shelf, and the view takes a guess by the
  class of the screen until a tap said it. The drawing over the covers places their taps by the same
  number.
- A `let` that is named twice keeps the later one, without a word. A name that is taken, as `side`
  is by the tape of a cassette, is not for a second thing.

## Tested devices

Every release is tested on both devices before it is published. Their pages, each with a gallery,
are under [Devices](devices/README.md), with what a device has to pass to be called tested.

- Echo Show 5 (1st gen): 960 × 480 px, 788 × 394 dp, a short screen.
- Lenovo Smart Display 10: 1920 × 1200 px in landscape, 1024 × 640 dp.

A Lenovo Smart Clock (1st gen) is not tested yet.

## Documentation and media

- `README.md` is the product page. `docs/views/` says how a view works, `docs/devices/` how it looks
  on a device, with a gallery for each. `docs/commands.md` lists the links, and this page the rest.
- Every picture stands once. Under `docs/media/<device>/<look>/` are the eight screenshots of a
  look, `<view>-shelf.webp` and `<view>-playing.webp`, and `<view>.webp`, the animation of a view.
  Under `docs/media/previews/` are the two animated previews of the README, and under
  `docs/branding/` the wordmark for the dark and for the light scheme. The pages link to them;
  nothing is copied.
- There is no GIF. An animated WebP of the same take is less than half its size, and GitHub, the
  Community Plugin Store and the Plugin Manager of the app show it.
- A screenshot is a real capture of a device, never recoloured and never composed, of the same four
  items on every device. Those of the Lenovo Smart Display 10 are scaled down to 1280 pixels wide.
  A device that was not tested has no screenshots and is not called tested.
- `python tools/media.py check` fails when a link or an image of the README or of `docs/` leads
  nowhere, when a file under `docs/media` or `docs/branding` is shown nowhere, when the README holds
  HTML it should not, and when a file is too large: 200 KB for a screenshot, 1.5 MB for an
  animation.

To make the media:

1. Record a take on the device: `adb shell screenrecord --bit-rate 8000000 --time-limit 60
   /sdcard/take.mp4`, tap through the view, stop the recording with `adb shell pkill -INT
   screenrecord` and pull the file. Wait some seconds after the view came up before the first tap,
   for the library is read again then.
2. For the screenshots of a look, set the look in the plugin's settings, open the view and run
   `python tools/media.py shots <device> <look> --serial <serial>`. The places it taps stand in
   `TAPS` in the script and hold for the library of the screenshots; another library needs other
   places.
3. For an animation, `python tools/media.py animate <out.webp> 800 <take.mp4> <from> <to> ...`: the
   spans in seconds of the take, one after the other with a fade between them. The takes of one
   animation come from one device and one look.
4. For a gallery, `python tools/media.py gallery <device> <look>` prints its table for a page in
   `docs/devices/`.
5. Run `python tools/media.py check` and `python tools/media.py sizes`.

### The README in three places

GitHub, the Community Plugin Store and the Plugin Manager of the app each render the README in
their own way.

| | GitHub | Community Plugin Store | Plugin Manager |
| --- | --- | --- | --- |
| Reads it from | the branch or the commit | the commit of the latest release | the tag of the installed version, over `raw.githubusercontent.com` |
| HTML | the common tags | rendered by marked and cleaned by DOMPurify: `details`, `summary`, `picture` and `img` stay, a `style` attribute goes, and the dark `source` of a picture goes, for the page is light | every HTML block is dropped |
| An image in Markdown | full size | full size, loaded late | 200 pixels high |

So the README keeps to this:

- HTML only wraps: the wordmark in `<picture>`, the badges and the install badge in `<p>`, a fold in
  `<details>`. The Plugin Manager drops all of them, so its page has no wordmark, no badges and no
  fold. Text and links stand in Markdown, and show everywhere.
- A fold has a blank line after `<summary>` and before `</details>`, or GitHub and the store show no
  Markdown inside it. In the Plugin Manager the content of a fold stands open, for its tags are
  dropped.
- No stylesheet, no script, no text inside an HTML block, no `<br>`.
- Links are relative, to the files beside the README. The Plugin Manager opens a page of the
  documentation on GitHub.

The store and the app read the README of a release, so a change to the documentation reaches them
with the next release. GitHub shows it at once.

## Making a release

`main` takes changes only through a pull request whose build passed. The Build workflow runs
`python tools/test.py` and `python tools/media.py check` on every push and every pull request.

1. Bump the version in `kiosk-satellite-plugin.json` and add a section to `CHANGELOG.md`.
2. Merge, then publish the release from `main`. The Release workflow runs the tests, builds the
   package and attaches the manifest, the ZIP and its checksum. Kiosk Satellite accepts only
   releases published that way, so never attach files by hand.

   ```sh
   gh release create vX.Y.Z --title "Music Shelf X.Y.Z" --notes-file <notes> --latest
   ```

3. Community Plugins picks up the latest stable release twice a day and checks it by the rules of
   Kiosk Satellite. A release that fails drops out of the directory until a good release fixes it.
   That check lives in the plugin SDK, not here. `check_plugin()` in its `tools/community_plugins.py`
   is what the directory runs on a listed plugin.

Keep the plugin ID `music-shelf` stable.
