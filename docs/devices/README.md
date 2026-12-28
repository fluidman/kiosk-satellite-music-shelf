<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="../branding/logo-dark.webp">
    <img src="../branding/logo-light.webp" alt="Music Shelf" width="560">
  </picture>
</div>

# Devices

What Music Shelf looks like on a device: real screenshots of the device, of every view on the shelf
and playing, in the dark look and in the light one. How a view works is in
[The views](../views/README.md).

| Device | Screen | Status | Gallery |
| --- | --- | --- | --- |
| [Echo Show 5 (1st gen)](echo-show-5.md) | 960 × 480 px, 788 × 394 dp | Tested with every release | Dark and light |
| [Lenovo Smart Display 10](lenovo-smart-display-10.md) | 1920 × 1200 px in landscape, 1024 × 640 dp | Tested with every release | Dark and light |
| [Lenovo Smart Clock (1st gen)](lenovo-smart-clock.md) | 4 inches, 800 × 480 px | Not tested yet | None yet |

## The galleries

- Every gallery shows the same album, playlist, audiobook and podcast, on the shelf and playing.
- The screenshots are what the device showed, taken from it as it was. Nothing was recoloured or
  composed. They were taken on Kiosk Satellite 2026.12.40 with Music Shelf 0.6.0.
- The screenshots of the Echo Show 5 have the size of its screen. Those of the Lenovo Smart Display
  10 are scaled down to 1280 × 800 pixels, to keep the repository small.
- The dark look stands open on every page. The light look stands in a fold below it.
- A click on a screenshot opens it in its full size.

## What makes a device tested

Before a device is called tested here, it has passed:

- The four views on the shelf and playing, in the dark look and in the light one.
- The switch of the rows, the letter index, refresh and the pill of the player.
- Music Shelf as a view and as a dashboard card.
- Scrolling and the animations, without stuttering, and no memory that grows over time.
- Text that can be read and touch targets that can be hit on the device.
- The size of the screen as the device reports it, in dp.

## Another device

Music Shelf follows the screen. On a short screen, as on an Echo Show 5, the controls are small; on a
tall one they are large. Where the names of the rows do not fit on the switch, the switch becomes one
pill that opens the list of the rows. A device that is not on the list was not tested. How it looks
there is welcome in the [issues](https://github.com/fluidman/kiosk-satellite-music-shelf/issues).
