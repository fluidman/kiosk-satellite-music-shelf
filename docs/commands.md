# Commands

The plugin has five commands. Each has its link on its page in the Plugin Manager, and a dashboard
link, a gesture or Home Assistant can run them.

- `ks://plugin/music-shelf/open` shows the shelf and puts an open item back.
- `ks://plugin/music-shelf/open/<row>` shows a row: `albums`, `playlists`, `radios`, `audiobooks` or
  `podcasts`. A row without items shows too, with a notice. The switch at the top names only the rows
  that have items.
- `ks://plugin/music-shelf/open/<row>/<letter>` starts the row with the items under that letter.
- `ks://plugin/music-shelf/open/<row>/more` shows the next page of the row, and
  `ks://plugin/music-shelf/open/<row>/back` the previous one.
- `ks://plugin/music-shelf/open/<row>/<place>/<height>` pulls out the item at that place of the page
  that is showing. The first place is the spine that turns back on every page but the first. The
  height says how tall the shelf is, which a tap passes on so the cover is made as wide, and which
  the plugin keeps. Without it the view takes a guess. A row that is not showing is shown from its
  start first. An album, a playlist or a podcast that is pulled out starts playing at once, a
  podcast with the next episode to hear, an audiobook where it was left. A radio station is only
  shown.
- `ks://plugin/music-shelf/close` puts an item back, and the music goes on.
- `ks://plugin/music-shelf/stop` stops what plays of the item and puts it back.
- `ks://plugin/music-shelf/pause` pauses, or goes on.
- `ks://plugin/music-shelf/press/<button>` runs a button of the shelf: `refresh`, `play`,
  `track/<number>`, which plays from that track, from that chapter in an audiobook or from that
  episode in a podcast, `hold/<number>`,
  `cancel`, `playnext/<number>`, `append/<number>`, `previous`, `next`, `mute`, `volume/<0 to 100>`, `seek/<seconds>`, `shuffle`, `more` and `back`, which turn
  the page of the track list, `pick/<place>/<height>`, which makes the podcast cover at that place of
  the shelf stand out, and opens it when it stands out already, and `rows`, which opens and closes
  the list of the rows where the switch is too wide for the screen.
