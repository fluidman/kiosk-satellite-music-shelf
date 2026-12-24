#!/usr/bin/env python3
"""Writes the two badges at the top of the README: docs/badge-release.svg, with the version of the
manifest, and docs/badge-build.svg, with how the Build workflow went. Both are in the size and the
colors of the badges of the README of Kiosk Satellite: shields.io's for-the-badge, 28 high, with a
dark grey label. They are fetched from shields.io and kept in the repository, so the README shows
them without asking a third party, and shows them for a private repository too.

    python tools/badge.py                   # the release badge, after the version was bumped
    python tools/badge.py --build success   # the build badge; the Build workflow runs this
    python tools/badge.py --build failure
"""
import argparse
import json
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RELEASE = ROOT / 'docs' / 'badge-release.svg'
BUILD = ROOT / 'docs' / 'badge-build.svg'
COLORS = {'success': '3fbf5f', 'failure': 'e05d44'}


def shield(label, message, color):
    """A badge as shields.io writes it. A dash in a word is written twice in its address."""
    for word in (label, message):
        if any(c in word for c in '?#&/'):
            raise SystemExit(f'{word} has a character a badge cannot hold')
    url = f'https://img.shields.io/badge/{label.replace("-", "--")}-{message.replace("-", "--")}-{color}?style=for-the-badge'
    # shields.io refuses the name Python sends by default.
    request = urllib.request.Request(url, headers={'User-Agent': 'music-shelf-badges (https://github.com/fluidman/kiosk-satellite-music-shelf)'})
    with urllib.request.urlopen(request, timeout=20) as answer:
        text = answer.read().decode('utf-8')
    if f'{label}: {message}' not in text:
        raise SystemExit(f'shields.io did not answer the badge "{label}: {message}": {text[:200]}')
    return text


def write(path, text):
    """Writes the badge if it is not what the file holds."""
    old = path.read_text(encoding='utf-8') if path.is_file() else None
    if text == old:
        print(f'{path.relative_to(ROOT)} is as it was')
        return
    path.write_text(text, encoding='utf-8', newline='\n')
    print(f'{path.relative_to(ROOT)}: {"written" if old is None else "changed"}')


def release():
    version = json.loads((ROOT / 'kiosk-satellite-plugin.json').read_text(encoding='utf-8'))['version']
    write(RELEASE, shield('RELEASE', f'V{version}', '5da3a6'))


def build(status):
    if status not in COLORS:
        raise SystemExit(f'--build takes success or failure, not {status}')
    write(BUILD, shield('BUILD', 'PASSING' if status == 'success' else 'FAILING', COLORS[status]))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description='Writes the badges of the README.')
    parser.add_argument('--build', choices=sorted(COLORS), help='write the build badge for how the build went')
    args = parser.parse_args()
    if not args.build:
        release()
    if args.build:
        build(args.build)
