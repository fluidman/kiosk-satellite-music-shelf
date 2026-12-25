# Development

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

## Building and testing

```sh
python tools/stage.py    # after a change to the stage
python tools/test.py     # the manifest, the sources, 121 checks of the plugin, the templates, a built package
python tools/build.py    # dist/music-shelf-<version>.zip and its .sha256
```

`tools/test.py` needs `JAVA_HOME` (JDK 17 or newer) and `ANDROID_HOME`. If `dist/` holds a package,
the test checks that it is the package of this tree: build again after a change.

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

## The card on a dashboard

A dashboard draws nothing over its cards, so the stage should reach the edges: give the dashboard no
header and no footer, margins of 0 and the background `#120D0A` in the dark look or `#EDE4D8` in the
light one, the color of the stage. Give the card all 12 columns and as many rows as fit: 7 on an Echo
Show 5. The card takes the player and the other settings from the plugin's settings page.

## Template engine notes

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

## Tested devices

Every release is tried on both of these before it is published.

- Echo Show 5 (1st gen): 960 × 480 px, 788 × 394 dp, a short screen.
- Lenovo Smart Display 10: 1200 × 1920 px, 1024 × 640 dp in landscape.

The screenshots in `docs/` come from these two.

## Making a release

`main` takes changes only through a pull request whose build passed. The Build workflow runs
`python tools/test.py` on every push and every pull request.

1. Bump the version in `kiosk-satellite-plugin.json` and add a section to `CHANGELOG.md`.
2. Merge, then publish the release from `main`. The Release workflow runs the tests, builds the
   package and attaches the manifest, the ZIP and its checksum. Kiosk Satellite accepts only
   releases published that way, so never attach files by hand.

   ```sh
   gh release create vX.Y.Z --title "Music Shelf X.Y.Z" --notes-file <notes> --latest
   ```

3. Community Plugins picks up the latest stable release twice a day and checks it by the rules of
   Kiosk Satellite. A release that fails drops out of the directory until a good release fixes it.
   That check lives in the plugin SDK, not here; `check_plugin()` in its `tools/community_plugins.py`
   is what the directory runs on a listed plugin.

Keep the plugin ID `music-shelf` stable.
