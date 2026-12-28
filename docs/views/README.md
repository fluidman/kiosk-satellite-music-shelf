<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="../branding/logo-dark.webp">
    <img src="../branding/logo-light.webp" alt="Music Shelf" width="560">
  </picture>
</div>

# The views

Music Shelf has four views, **Albums**, **Playlists**, **Audiobooks** and **Podcasts**. Radio stations
stand on the shelf as a fifth row, with the radio as their symbol. They get their own look later.

- [Albums](albums.md): the albums as CD spines, and the album that is out and plays, with its tracks.
- [Playlists](playlists.md): the playlists as cassettes, and the cassette that is out and plays.
- [Audiobooks](audiobooks.md): the audiobooks as books, each as tall and as wide as its own, and
  the book that is out and plays from where it was left, with its chapters.
- [Podcasts](podcasts.md): the podcasts as magazines, and the podcast that is out and plays its next
  episode to hear, with its episodes.

These pages are about how a view works. Each opens with an animation of the view and explains every
part of it. How a view looks on a device, as real screenshots in the dark look and in the light one,
is in [Devices](../devices/README.md).

## The switch at the top

The switch names the rows that have content: **ALBUMS**, **PLAYLISTS**, **RADIO**, **AUDIOBOOKS**
and **PODCASTS**. A row without
items is left out, and with one row alone the switch is not shown. Where the names do not fit on the
screen, the switch becomes one pill that names the row that shows. Tap it and the list of the rows
opens. The list closes by choosing a row, by a tap anywhere else, and by itself after eight
seconds.

Choosing a row starts it at its beginning and puts an item that is out back.

## The shelf

Swipe along the shelf to scroll. A page holds up to 200 spines, and a row up to 5,000 items. Where a
row has more than one page, its last spine says **More albums**, **More playlists**, **More
audiobooks** or **More podcasts** and turns to the next page. The first spine of every page but the
first says **Previous** and turns back.

After the last spine of a row, its first spines stand again: as many as a screen holds, and every
item once more at most. The shelf has no end that way. A tap on one of them opens the item.

A spine shows a symbol at the top, the title under it, a second line at the foot and up to two
narrow bars in the colours of the services the item is on. On an album the second line is the
artist, on a playlist its owner, on an audiobook its author. A text that is too long for the spine
is cut with an ellipsis.

A CD and a cassette have one size. An audiobook is a book and has its own: every book is as tall
and as wide as its own, and all stand on the board of the shelf. A podcast stands as its cover,
higher than wide, as a magazine, with a band that names it and a badge that says how many episodes
it has. Its page holds 50.

Every item has its own colours: background, text and accent. They come from the item's address in
the library, so an item looks the same everywhere.

The item that is out and the item the player plays wear an orange bar over the head of their
spines.

### The colours of the services

| Service | Colour |
| --- | --- |
| Music Assistant | light blue |
| Spotify | green |
| Local files | grey |
| Qobuz, Jellyfin | violet |
| Tidal | grey blue |
| Deezer | pink |
| Apple Music | coral |
| YouTube, YouTube Music | red |
| Amazon Music | sky blue |
| Plexamp, TuneIn | orange |
| Any other service | beige |

## The letter index

Under the shelf stand the letters A to Z. A letter with items is bright, one without is pale, and
the letter that is on is marked in orange. Tap a letter and the row starts with the items under it.
Tap the same letter again and the row starts at its beginning. Albums and audiobooks are sorted by
artist, playlists, radio stations and podcasts by name. Accents do not count, so an artist who begins
with É stands under E. An item that begins with anything but a letter stands under no letter.

## Refresh and the player

The arrow at the right of the index reads the library again. That also happens by itself when the
view comes up after ten minutes, and when the library changes while the view is open.

The pill beside it names the player the shelf plays on, the one from the **Player** setting, in
capitals. Its dot is lit while the player plays. Without a player it says **NO PLAYER**, and the
playback controls are left out.

## What the shelf says

While the library loads, the shelf says **Loading your music from Music Assistant...**. A row
without items says so, for example **No playlists in your Music Assistant library yet.** When Music
Assistant cannot be reached, the shelf says why. What to do then is in the README under
[Not working?](../../README.md#not-working).

## What goes back by itself

An item that is not played, as when no player is set, goes back after 30 seconds without a touch.
The time is the setting **Back to the shelf after**; 0 keeps every item out. An item that plays, or
that was started from the shelf, stays out until you put it back.

Leaving the view puts an item that is out back too. The music goes on, and the next visit starts at
the shelf.

## Links for gestures and Home Assistant

Every control is a link of the form `ks://plugin/music-shelf/…`. A gesture of the kiosk and Home
Assistant can run them too. They are listed in [commands.md](../commands.md).

## As a view or as a card

As a view, the shelf fills the screen. The switch stands in the strip above it, between Kiosk
Satellite's label and its Close button, so that neither covers it. Refresh and the player stand in
the bar under the shelf.

As a card on a dashboard, the shelf fills the card, and the strip above it is free for the switch,
refresh and the player. Give the card all 12 columns and as many rows as fit.
