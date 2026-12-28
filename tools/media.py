#!/usr/bin/env python3
"""The screenshots and the animated previews of the documentation, and a check of the links and
the media of the documentation.

  python tools/media.py still <png> <out.webp> [width]       a screenshot as WebP, scaled to the width
  python tools/media.py animate <out.webp> <width> <film> <from> <to> [<film> <from> <to> ...]
  python tools/media.py shots <device> <look> --serial <adb serial>
  python tools/media.py gallery <device> <look>             the table of a gallery, for a page in docs/devices
  python tools/media.py check
  python tools/media.py sizes

`still` and `animate` need ffmpeg. `shots` needs adb and a device that shows the Music Shelf view
in the look wanted, with a player set, after the view had some seconds to read the library. It taps
the pill of a row, takes the shelf, taps the item and takes it playing, and puts it back with
SHELF: eight screenshots in docs/media/<device>/<look>. The check needs Python only.
"""
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ROWS = ('albums', 'playlists', 'audiobooks', 'podcasts')
QUALITY = 85          # a screenshot
MOTION = dict(fps=10, fade=0.5, quality=72)  # an animation
STILL_MAX, ANIM_MAX, README_MAX = 200_000, 1_500_000, 128_000
# The tags the README may hold outside its Markdown. The Plugin Manager drops every HTML block,
# so they wrap pictures and folds only, and nothing of the text stands in them.
TAGS = {'div', 'h1', 'p', 'a', 'picture', 'source', 'img', 'details', 'summary'}
# Where the taps go for the screenshots of 0.6.0, in pixels of the screen: the pill of the row in
# the switch, the item that comes out, and the SHELF pill that puts it back. The items stand where
# the library of the screenshots puts them; another library needs other places.
TAPS = {
    'echo-show-5': (960, {
        'albums': ((306, 41), (655, 245), (567, 101)),
        'playlists': ((405, 41), (22, 245), (613, 101)),
        'audiobooks': ((507, 41), (270, 245), (533, 101)),
        'podcasts': ((614, 41), (260, 280), (551, 101))}),
    'lenovo-smart-display-10': (1280, {
        'albums': ((637, 75), (1347, 600), (1240, 195)),
        'playlists': ((818, 75), (40, 600), (1284, 195)),
        'audiobooks': ((1060, 75), (585, 675), (1133, 195)),
        'podcasts': ((1265, 75), (770, 600), (1190, 195))}),
}
DEVICES = {'echo-show-5': 'an Echo Show 5 (1st gen)', 'lenovo-smart-display-10': 'a Lenovo Smart Display 10',
           'lenovo-smart-clock': 'a Lenovo Smart Clock (1st gen)'}
PLAYING = {'albums': 'An album pulled out and playing', 'playlists': 'A playlist pulled out as a cassette and playing',
           'audiobooks': 'An audiobook pulled out as a book and playing', 'podcasts': 'A podcast pulled out and playing'}


def ffmpeg(*args):
    subprocess.run(['ffmpeg', '-v', 'error', '-y', *map(str, args)], check=True)


def still(source, target, width=None):
    """A screenshot as WebP, without its metadata and at the width given."""
    scale = ['-vf', 'scale=%d:-2:flags=lanczos' % width] if width else []
    ffmpeg('-i', source, *scale, '-frames:v', '1', '-c:v', 'libwebp', '-quality', QUALITY,
           '-compression_level', '6', target)
    print(target, Path(target).stat().st_size, 'bytes')


def animate(target, width, *parts):
    """An animated WebP out of takes: the spans given, one after the other with a fade between
    them, at ten frames a second and scaled to the width given. Every take keeps its own shape,
    so the takes of one file come from one device and one look."""
    films, spans = parts[0::3], [(float(a), float(b)) for a, b in zip(parts[1::3], parts[2::3])]
    graph, height = [], None
    for i, ((a, b), film) in enumerate(zip(spans, films)):
        probe = subprocess.run(['ffprobe', '-v', 'error', '-select_streams', 'v:0', '-show_entries',
                                'stream=width,height', '-of', 'csv=p=0', film], capture_output=True, text=True)
        w, h = (int(v) for v in probe.stdout.strip().split(','))
        height = height or round(h * width / w)
        graph.append("[%(i)d:v]fps=%(fps)d,select='between(t,%(a)s,%(b)s)',setpts=N/FRAME_RATE/TB,"
                     "scale=%(w)d:%(h)d:force_original_aspect_ratio=decrease:flags=lanczos,"
                     "setsar=1,format=yuv420p[v%(i)d]"
                     % dict(i=i, fps=MOTION['fps'], a=a, b=b, w=width, h=height))
    last = '[v0]'
    for i in range(1, len(films)):
        # Where the fade begins: after what the parts before show, less the fades already made.
        offset = sum(b - a for a, b in spans[:i]) - i * MOTION['fade']
        graph.append("%s[v%d]xfade=transition=fade:duration=%s:offset=%s[vc%d]"
                     % (last, i, MOTION['fade'], offset, i))
        last = '[vc%d]' % i
    inputs = [arg for film in films for arg in ('-i', film)]
    ffmpeg(*inputs, '-filter_complex', ';'.join(graph), '-map', last, '-c:v', 'libwebp_anim',
           '-lossless', '0', '-q:v', MOTION['quality'], '-compression_level', '6', '-loop', '0',
           '-an', '-vsync', '0', target)
    print(target, Path(target).stat().st_size, 'bytes', '%dx%d' % (width, height),
          '%.1f s' % (sum(b - a for a, b in spans) - (len(films) - 1) * MOTION['fade']))


def shots(device, look, serial, out=None):
    """The eight screenshots of one look on a device, straight into the tree of the media."""
    import time
    width, taps = TAPS[device]
    out = Path(out) if out else ROOT / 'docs' / 'media' / device / look
    out.mkdir(parents=True, exist_ok=True)

    def adb(*args):
        subprocess.run(['adb', '-s', serial, *map(str, args)], check=True,
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)

    def shot(name):
        with open(out / (name + '.png'), 'wb') as handle:
            subprocess.run(['adb', '-s', serial, 'exec-out', 'screencap', '-p'], check=True, stdout=handle)

    for row in ROWS:
        pill, item, shelf = taps[row]
        adb('shell', 'input', 'tap', *pill)       # the row from its start
        time.sleep(5)
        shot(row + '-shelf')
        adb('shell', 'input', 'tap', *item)       # comes out and plays; the library is read again
        time.sleep(6)                             # four seconds after that, so the shot comes later
        shot(row + '-playing')
        adb('shell', 'input', 'tap', *shelf)      # SHELF puts it back and stops it
        time.sleep(1.5)
    for row in ROWS:
        for step in ('shelf', 'playing'):
            still(out / (row + '-' + step + '.png'), out / (row + '-' + step + '.webp'), width)
            (out / (row + '-' + step + '.png')).unlink()


def gallery(device, look):
    """The table of a gallery for a page in docs/devices/: every view on the shelf and playing,
    each screenshot linked to its file. It prints the rows whether the files exist or not."""
    folder = 'docs/media/%s/%s' % (device, look)
    rows = ['| View | Shelf | Playing |', '| --- | --- | --- |']
    for row in ROWS:
        cells = []
        for step, what in (('shelf', 'The %s shelf' % row),
                           ('playing', PLAYING[row])):
            path = '%s/%s-%s.webp' % (folder, row, step)
            alt = '%s, in the %s look on %s' % (what, look, DEVICES[device])
            cells.append('[<img src="../%s" width="400" alt="%s">](../%s)' % (path, alt, path))
        rows.append('| %s | %s |' % (row.capitalize(), ' | '.join(cells)))
    print('\n'.join(rows))


def slug(heading):
    """The anchor GitHub gives a heading: small letters, spaces as dashes, nothing else but
    letters, numbers and dashes."""
    return re.sub(r'[^\w\- ]', '', heading.strip().lower()).replace(' ', '-')


def anchors(path):
    """The anchors of a page, with the number GitHub adds to a heading that repeats."""
    found, counts, fence = set(), {}, False
    for line in path.read_text(encoding='utf-8').splitlines():
        if line.startswith('```'):
            fence = not fence
        heading = re.match(r'^#{1,6}\s+(.*?)\s*#*$', line) if not fence else None
        if heading:
            base = slug(re.sub(r'\[([^\]]*)\]\([^)]*\)', r'\1', heading.group(1)))
            counts[base] = counts.get(base, -1) + 1
            found.add(base if counts[base] == 0 else '%s-%d' % (base, counts[base]))
    return found


def check():
    """Every link and every image of the README and of docs/ leads to a file that exists, with an
    anchor the page has; every file in docs/media and docs/branding is shown somewhere; the README
    keeps to the HTML that every renderer takes, and the files keep to their sizes."""
    problems = []
    pages = [ROOT / 'README.md', *sorted((ROOT / 'docs').rglob('*.md'))]
    shown = set()
    for page in pages:
        text = page.read_text(encoding='utf-8')
        if page.name == 'README.md' and len(text.encode('utf-8')) > README_MAX:
            problems.append('README.md is larger than %d bytes' % README_MAX)
        if page.name == 'README.md':
            html = re.sub(r'`[^`\n]*`', '', text)
            tags = {t.lower() for t in re.findall(r'</?([a-zA-Z][a-zA-Z0-9-]*)', html)}
            problems += ['README.md holds <%s>' % t for t in sorted(tags - TAGS)]
            problems += ['README.md holds a style attribute' for _ in re.findall(r'\sstyle=', html)]
        targets = re.findall(r'\]\(([^)\s]+)\)', text) + re.findall(r'(?:src|srcset)="([^"]+)"', text)
        for target in targets:
            if re.match(r'^[a-z][a-z0-9+.-]*:', target, re.I) or target.startswith('#'):
                continue  # the web, a mailbox, a link of the kiosk
            file, _, anchor = target.partition('#')
            path = (page.parent / file).resolve() if file else page
            if not path.exists():
                problems.append('%s: %s does not exist' % (page.relative_to(ROOT), target))
            elif anchor and path.suffix == '.md' and anchor not in anchors(path):
                problems.append('%s: #%s is not a heading of %s' % (page.relative_to(ROOT), anchor, file))
            shown.add(path.relative_to(ROOT).as_posix() if path.is_file() else '')
    for folder in ('docs/media', 'docs/branding'):
        for path in sorted((ROOT / folder).rglob('*')):
            if not path.is_file() or path.suffix == '.md':
                continue
            name = path.relative_to(ROOT).as_posix()
            size = path.stat().st_size
            still_name = path.parent.name == 'branding' or path.stem.endswith(('-shelf', '-playing'))
            if name not in shown:
                problems.append('%s is shown nowhere' % name)
            if path.suffix != '.webp':
                problems.append('%s is not a WebP' % name)
            if size > (STILL_MAX if still_name else ANIM_MAX):
                problems.append('%s is %d bytes, more than %d' % (name, size, STILL_MAX if still_name else ANIM_MAX))
    for problem in problems:
        print(problem)
    print('The links and the media of the documentation are in order' if not problems
          else '%d problems in the documentation' % len(problems))
    return not problems


def sizes():
    """The media of the documentation with their sizes."""
    total = 0
    for folder in ('docs/media', 'docs/branding'):
        for path in sorted((ROOT / folder).rglob('*.webp')):
            total += path.stat().st_size
            print('%8d  %s' % (path.stat().st_size, path.relative_to(ROOT).as_posix()))
    print('%8d  together' % total)


if __name__ == '__main__':
    command, *arguments = sys.argv[1:]
    serial = arguments[arguments.index('--serial') + 1] if '--serial' in arguments else None
    arguments = [a for i, a in enumerate(arguments) if a != '--serial' and not (i and arguments[i - 1] == '--serial')]
    if command == 'still' and len(arguments) in (2, 3):
        still(*arguments[:2], *map(int, arguments[2:3]))
    elif command == 'animate' and len(arguments) >= 5 and (len(arguments) - 5) % 3 == 0:
        animate(arguments[0], int(arguments[1]), *arguments[2:])
    elif command == 'shots' and len(arguments) == 2 and serial:
        shots(arguments[0], arguments[1], serial)
    elif command == 'gallery' and len(arguments) == 2 and arguments[0] in DEVICES and arguments[1] in ('dark', 'light'):
        gallery(*arguments)
    elif command == 'check' and not arguments:
        sys.exit(0 if check() else 1)
    elif command == 'sizes' and not arguments:
        sizes()
    else:
        sys.exit(__doc__)
