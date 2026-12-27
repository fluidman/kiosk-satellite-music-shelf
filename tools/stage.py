#!/usr/bin/env python3
"""Writes the stage of the Music Shelf view, assets/views/music-shelf.json.

The template language has no include. So what is drawn more than once is drawn by a repeat: the
spines of the shelf by one drawing over the whole row, the letters of the index by another, and the
spines after the item that is out by one more. Run this after a change:
python tools/stage.py

What Kiosk Satellite 2026.12.33 showed while this was built:
- Expressions in "position" have no effect. Blocks are placed with rows, columns and spacers.
- Of + and ?:, + comes first, as in JavaScript: a + b ? x : y asks whether a + b is so. What is
  added to a link goes in parentheses, as link() does.
- A row, a column or a stack has no padding of its own, and a list of values does not hold
  expressions. What needs padding is a box around it, with its padding as one expression.
- A "repeat" block draws at most 50 items. The repeat of a drawing takes 200, and a drawing has at
  most 2000 operations a frame: a spine takes nine, so the shelf is one drawing in the scroll, and
  what does not move in it is recorded once.
- A scroll whose content is narrower than the screen sits at its start. After a jump the plugin
  shows four spines first, which brings a scrolled shelf back to the left, then the rest.
- A scroll keeps its position while the template is redrawn, but starts over when it is hidden
  and shown again. So the shelf stays where it is under the item that is out, covered by it.
- A row wider than its space is cut at its own right edge, without a word in a release build.
  So the spines after the item that is out stand in a scroll of their own.
- A drawing reads its own size as box.w and box.h, and a tap on its drawing passes them on. So a
  spine tells the plugin how tall the shelf is, and the cover is made as wide as the shelf is tall.
- A box with "animate" opens from one width to the next. So the cover unfolds from the width of
  the spine it came out of.
- The strip above the shelf is where Kiosk Satellite's label and Close button stand. In a plugin view
  the rows, refresh and the player fill the rest of it, clear of both. On a card there is no such
  header, and none is kept clear.
- A gradient takes a stroke too, and a list of values in it is not worked out: its stops that depend
  on the drawing are one expression. skin.dark says whether the kiosk's theme is dark.
- A drawing has channels, read as anim.<name>: a loop turns from "from" to "to" every "period"
  milliseconds while "while" holds, a wave goes between two values and back, and a follow eases to
  the value of its expression. Nothing reaches the plugin per frame. A hit in a drawing takes a tap
  like a block. A group with "clip" shows its operations in that window only, and alpha() makes a
  color see-through. The cassette a playlist is shown as is drawn with all of that: its reels turn
  by themselves, and the plugin only says where the tape stands.
- The same template is a plugin view (assets/views) and a card for native dashboards
  (assets/cards), where nothing of Kiosk Satellite is drawn over it. A card's template may be 64 KB,
  so both are stored compact. What differs between the two is worked out from what each is given.
- A text block and a text operation of a drawing take a "font", as a value or as an expression, from
  the release after 2026.12.36. Older ones draw every text in the font of the theme.
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
TARGETS = (ROOT / 'assets' / 'views' / 'music-shelf.json', ROOT / 'assets' / 'cards' / 'music-shelf.json')
LINK = 'ks://plugin/music-shelf/'
# The shelf's own buttons. Each runs as press/<button>, so that they are one declared command.
BUTTONS = {'refresh', 'play', 'track', 'hold', 'cancel', 'playnext', 'append',
           'previous', 'next', 'mute', 'volume', 'seek', 'shuffle', 'rows'}
ALPHABET = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ'
# The font of the name on a cassette's label: a handwriting for a playlist of a person's own, print
# for one of a service. The handwriting comes from Android, so it is not the same on every device.
# The print comes with Kiosk Satellite.
HAND = 'casual'
PRINT = 'oswald'

ACCENT = '#F2603A'   # play, progress and the letter that is on, in both looks
CLEAR = 'rgba(0, 0, 0, 0)'
OTHER = '#A89888'    # a service without a color of its own
EVERYWHERE = {'left': 0, 'top': 0, 'right': 0, 'bottom': 0}
# How far, in the view's pixels, every cover of a podcast reaches over the one before it, as
# magazines in a rack do. A position takes no expression, so this is a number.
OVERLAP = 24
# What is not an item's own color: the stage and what is written on it. The spines and the item
# that is out keep their colors in both looks. DARK is a shelf in a dark room, LIGHT one in daylight.
# stage is the background, board and edge the shelf under the spines, panel the item that is out,
# ink the titles and symbols, paper the track titles, muted second lines, faint numbers and times,
# live the dot of a player that plays, line a line between tracks, chip and chipOn the pills,
# trouble what went wrong, onAccent the letter that is on, reading the box of the readings.
DARK = {
    'stage': '#120D0A', 'board': '#2A2019', 'edge': '#4A382C', 'panel': '#17110D',
    'ink': '#F4EFE6', 'paper': '#D8CCC0', 'muted': '#A89888', 'faint': '#8C7C6E',
    'live': '#7BD88F', 'line': 'rgba(255, 255, 255, .07)', 'chip': '#231C16', 'chipOn': '#3A2F27',
    'trouble': '#E58AA0', 'onAccent': '#17110D', 'reading': 'rgba(0, 0, 0, .6)',
}
LIGHT = {
    'stage': '#EDE4D8', 'board': '#D8CABB', 'edge': '#B7A48F', 'panel': '#F5EFE6',
    'ink': '#2B211A', 'paper': '#4C4035', 'muted': '#6E5E50', 'faint': '#7E6B5B',
    'live': '#2FA457', 'line': 'rgba(43, 33, 26, .10)', 'chip': '#E1D6C7', 'chipOn': '#CBBBA6',
    'trouble': '#C23A5A', 'onAccent': '#2A1408', 'reading': 'rgba(255, 255, 255, .7)',
}


def e(expression):
    """An expression: the template works it out on every draw."""
    return '=' + expression


def c(name):
    """A color of the stage, in the look that is on. The names are worked out at the root."""
    return e(name)


def link(command, argument=None):
    """A dashboard link runs one of the plugin's commands: open, stop, close, pause, or press with a
    button of the shelf. argument may be an expression. It goes in parentheses: an expression is
    added to the link, and + comes before ?: as in JavaScript, so without them a condition in it
    would ask about the link's beginning, which is never empty."""
    if command in BUTTONS:
        if argument is None:
            argument = command
        elif argument.startswith('='):
            argument = e("'" + command + "/' + (" + argument[1:] + ")")
        else:
            argument = command + '/' + argument
        command = 'press'
    if argument is None:
        path = LINK + command
    elif argument.startswith('='):
        path = e("'" + LINK + command + "/' + (" + argument[1:] + ")")
    else:
        path = LINK + command + '/' + argument
    return {'action': 'navigate', 'navigation_path': path}


def icon(name, size, color, tap=None, **extra):
    block = {'type': 'icon', 'icon': name, 'size': size, 'color': color}
    block.update(extra)
    if tap:
        block['tap'] = tap
    return block


def pill(text, tap, **extra):
    """A rounded label that can be tapped."""
    return {'type': 'box', 'radius': 999, 'padding': [6, 12], 'fill': c('chip'), 'border': c('chipOn'),
            'tap': tap, **extra,
            'child': {'type': 'text', 'text': text, 'size': e('compact ? 11 : 13'), 'weight': 'semibold',
                      'spacing': 1.5, 'color': c('ink'), 'max_lines': 1}}


def button(symbol, size, color, tap, pad=6, **extra):
    """A symbol to tap, without a frame around it. It stands in the band under the cover, so it is
    large where the item leaves room for the large controls, and small otherwise."""
    return {'type': 'box', 'padding': e(f'roomy ? {pad + 6} : {pad}'), 'align': 'center', 'tap': tap,
            'child': icon(symbol, size, color), **extra}


def label(field, short, tall, height='box.h'):
    """The text of a spine, cut to what fits: short on a short screen, tall otherwise. Each is the
    height the spine leaves, the width of a character, and the least and the most characters. height
    is how long the spine is from its top to its foot."""
    def fits(room, per, least, most):
        count = f'clamp(floor(({height} - {room}) / {per}), {least}, {most})'
        return (f"len(item.{field}) > {count} ? slice(item.{field}, 0, {count} - 1)"
                f" + '\u2026' : item.{field}")
    return e(f'compact ? ({fits(*short)}) : ({fits(*tall)})')


def spine(origin, back=False, shift=None, where=None):
    """One item on the shelf, as the operations of a drawing that repeats them over a row. origin is
    where its place in the whole row is counted from: "start" on the shelf, a number in the row of
    the item that is out. The symbol of the genre sits at the top, the title runs down from under
    it, the artist ends above the colors of the services at the foot. back is the spine of the item
    that is out itself, which stands beside its cover or its cassette: a tap on it puts it back.
    shift stands the spine that many places further along the row, for a repeat that follows
    another over the same row: its place in the row is still counted from origin. shift says how many
    spines the repeat stands further along the row, as an expression without the = that marks one.
    where says how far
    from the left of its row a spine stands, in a row whose spines are not all as wide, as books
    are not: there the plugin says where each one starts, as item.at. where and whereAgain are
    expressions without the = that marks one.

    All but the symbol are drawn in a group turned a quarter clockwise and moved to the spine's
    place. In the group, x runs down the spine from its top and y across it from its right edge,
    so the two texts are upright without a turning of their own. On the screen the group's (x, y)
    is (place - y, x)."""
    place = f'(index + {origin})'
    seat = f'(index + {shift})' if shift else 'index'
    # In brackets: the expression is added to at times, and + binds before the second branch of ? :.
    left = f"(varied ? {where} : {seat} * step)" if where else f'{seat} * step'
    # A spine that is no item turns to the next page of the row, or to the one before.
    turning = '(item.more == true || item.back == true)'
    lit = (f"(!{turning} && ((out && data.album.tab == tab && data.album.i == {place})"
           " || item.name == attr(who, 'media_album_name')))")
    # A spine is as wide as the row's spines are, or, a book, as its own item says in a part of that.
    wide = '(item.w ?? 1) * spineW'
    # Two bars of services at most, so that 200 spines keep within the 2000 operations of a drawing.
    bar = f'({wide} - 8) / min(len(item.sv ?? []), 2)'
    # A cassette is lower than a CD, as on a real shelf: it stands on the board and ends lower. A
    # short screen lowers it a little, a tall one more. A book is as tall as its own item says, in a
    # part of the shelf's height. drop is how far the top is under the tallest.
    drop = "box.h * (tab == 'playlists' ? (compact ? 0.1 : 0.24) : tab == 'audiobooks' ? 1 - (item.hf ?? 1) : 0)"
    height = f'(box.h - {drop})'
    body = {'x': e(drop), 'y': e(f'-{wide}'), 'w': e(height), 'h': e(wide), 'r': 3}
    return [
        {'type': 'group', 'translate': e(f'[{left}, 0]'), 'rotate': 90, 'ops': [
            {**body, 'type': 'rect', 'fill': e(f'{turning} ? chip : item.bg')},
            # Light from the left, a shadow at the right edge: the spine looks round. A drawing's
            # gradient names where its colors stand, which a box's leaves out.
            # The item that is out, and the album that plays, wear the accent as a bar over the head
            # of the spine. That is the stroke of this rect, which is the accent for its first few
            # pixels and clear from there: an operation more a spine would not fit 200 of them.
            # A list of values in a gradient is not worked out, so the stops are one expression.
            {**body, 'type': 'rect',
             'fill': {'gradient': {'type': 'linear', 'x1': 0, 'y1': 0, 'x2': 0, 'y2': e(f'-{wide}'),
                                   'colors': ['rgba(0, 0, 0, .22)', 'rgba(255, 255, 255, .12)',
                                              'rgba(255, 255, 255, 0)', 'rgba(0, 0, 0, .30)'],
                                   'stops': [0, 0.33, 0.67, 1]}},
             # A book's spine is matte: the light and the shadow of a CD's are faint on it.
             'opacity': e("tab == 'audiobooks' ? 0.4 : 1"),
             'stroke': {'gradient': {'type': 'linear', 'x1': e(drop), 'y1': 0, 'x2': e('box.h'), 'y2': 0,
                                     'colors': e(f"{lit} ? ['{ACCENT}', '{ACCENT}', '{CLEAR}', '{CLEAR}']"
                                                 f" : ['{CLEAR}', '{CLEAR}', '{CLEAR}', '{CLEAR}']"),
                                     'stops': e(f'[0, 3 / {height}, 3 / {height}, 1]')}},
             'width': e(f'{lit} ? 4 : 2')},
            # The title starts under the genre. The artist ends above the services.
            {'type': 'text', 'x': e(f'{drop} + {wide} * 1.3'), 'y': e(f'-{wide} / 2'),
             'size': e('compact ? 11 : 14'), 'weight': 'semibold', 'align': 'start',
             'baseline': 'middle', 'fill': e(f'{turning} ? ink : item.fg'),
             'text': label('name', (50, 12.6, 6, 17), (62, 15.4, 8, 32), height)},
            {'type': 'text', 'x': e('box.h - 16'), 'y': e(f'-{wide} / 2'),
             'size': e('compact ? 8 : 10'), 'align': 'end', 'baseline': 'middle',
             'fill': e(f'{turning} ? muted : item.fg'), 'opacity': 0.8,
             'text': label('sub', (50, 9.4, 8, 23), (62, 13.1, 10, 40), height)},
            # One bar for each service the item is on, at the foot.
            {'type': 'rect', 'x': e('box.h - 8'), 'y': e(f'-4 - {bar} + 1.5'), 'w': 4,
             'h': e(f'{bar} - 1.5'), 'r': 1, 'fill': e('item.sv[0]'), 'visible': e('len(item.sv ?? []) > 0')},
            {'type': 'rect', 'x': e('box.h - 8'), 'y': e(f'-4 - 2 * {bar} + 1.5'), 'w': 4,
             'h': e(f'{bar} - 1.5'), 'r': 1, 'fill': e('item.sv[1]'), 'visible': e('len(item.sv ?? []) > 1')},
            # The whole spine opens the item and says how tall the shelf is. A spine that turns asks
            # for the next page of its row, or for the one before.
            {'type': 'hit', 'x': e(drop), 'y': e(f'-{wide}'), 'w': e(height), 'h': e(wide),
             'tap': link('open') if back else
                    link('open', e(f"{turning} ? (item.more == true ? tab + '/more' : tab + '/back')"
                                   f" : tab + '/' + {place} + '/' + floor(box.h)"))},
        ]},
        # The genre, or the way the spine turns.
        {'type': 'icon', 'cx': e(f'{left} + {wide} / 2'), 'cy': e(f'{drop} + {wide} * 0.62'),
         'size': e(f'{wide} * 0.5'), 'icon': e('item.gi'), 'fill': e(f"{turning} ? '{ACCENT}' : item.fg"),
         'opacity': 0.85, 'visible': e('item.gi != ""')},
    ]


def drawing(items, origin, width, back=False, again=None, where=None, whereAgain=None, **extra):
    """A drawing as wide as its row of spines, which repeats one spine over the items. again is a
    second repeat over other items, as (items, origin, shift): it stands to the right of the first,
    where shift says, as an expression. where and whereAgain say where a spine of each stands, in a
    row whose spines are not all as wide, as books are not."""
    ops = [{'type': 'repeat', 'items': items, 'ops': spine(origin, back, where=where)}]
    if again:
        ops.append({'type': 'repeat', 'items': again[0], 'ops': spine(again[1], shift=again[2], where=whereAgain or where)})
    return {'type': 'vector', 'width': width, **extra, 'ops': ops}


def shelf():
    """The shelf over the whole width: one drawing of the whole row, from the letter that is on, in a
    scroll that stands under the item that is out. On the last page of the row, the first spines
    stand again after the last, so that the shelf goes on where it ends."""
    # In a row of books no two spines are as wide, so the plugin says where each one starts.
    # Podcasts stand as their artwork, in a repeat, with a drawing over them that takes the taps.
    return {
        'type': 'scroll', 'direction': 'horizontal', 'position': EVERYWHERE, 'children': [
            dict(drawing(e('list'), 'start', e('rowW'), again=(e('again'), 'start', 'len(list)'),
                         where='item.at * spineW',
                         whereAgain='(tail + spineW * 0.1 + item.at * spineW)'),
                 visible=e('!show')),
            {'type': 'stack', 'visible': e('show'), 'children': [
                # Room after the last cover for what it reaches over the end, see coverTile.
                {'type': 'row', 'children': [
                    {'type': 'repeat', 'items': e('list'), 'direction': 'row', 'template': coverTile()},
                    {'type': 'box', 'width': OVERLAP}]},
                ruler()]},
        ],
    }


def coverTile(where='shelf'):
    """One podcast as a magazine in a rack: its artwork, a band over its lower edge that names it,
    and a round badge at its top right that says how many episodes it has. On the shelf the tile is
    as tall as the shelf, and the cover four fifths of that, with the rest as air over it and under
    it; that is the layout's, for the template does not know how tall the screen is. Beside the
    episodes of a podcast that is out the cover stands on the line the episodes end at, as tall as
    it is on the shelf, which is known there, and a tap on the tile pulls the podcast out: there the
    tile is a column that takes the whole height and sets its cover at the end, for where a scroll
    sets what it shows cannot be told to it. How wide the cover is says the plugin by how tall the
    shelf is, which a tap on the shelf told it: three quarters of its height, as a magazine's. Each
    cover reaches over the one before it, OVERLAP on the shelf and two fifths of its width beside
    the episodes, where there is less room, with a hair's edge above it, so the tile is narrower
    than its cover by that much: the cover stands in a row as wide as the tile, and what goes over
    is drawn beyond it, for a row does not cut, while the tile after it covers it. A stack would cut
    it off, which is why the cover is not placed in one. So the left of every cover stays to be seen
    and its right goes under the next, and the band keeps its name and the badge keeps clear of that
    strip. The artwork fills the cover, cut in the middle where it is square: an image placed on all
    four sides is drawn as large as its place, one that is not keeps the shape of its picture. On
    the shelf a tap goes through the drawing over the row, see ruler."""
    shelf = where == 'shelf'
    over = str(OVERLAP) if shelf else 'sideOver'
    cover = {'type': 'box', 'width': e('tileW'),
             **({} if shelf else {'height': e('tileH')}),
             'radius': 10, 'clip': True, 'border': 'rgba(0,0,0,.35)', 'border_width': 1,
             'fill': e('item.bg'),
             'child': {'type': 'stack', 'children': [
                 {'type': 'image', 'src': e('item.img'), 'fit': 'cover', 'position': EVERYWHERE,
                  'visible': e('item.img != null')},
                 # Without artwork: the podcast's ground and its first letter, at a guess at the
                 # size the others take. Beside the episodes only the ground.
                 *([{'type': 'box', 'visible': e('item.img == null'), 'position': EVERYWHERE, 'align': 'center',
                     'child': {'type': 'text', 'text': e("slice(upper(item.name ?? ''), 0, 1)"),
                               'size': e('compact ? 60 : 200'), 'weight': 'bold', 'color': e('item.fg')}}]
                   if shelf else []),
                 # The band ends where the cover that follows begins.
                 {'type': 'box', 'position': ({'left': 0, 'right': 0, 'bottom': 0} if shelf
                                              else {'left': 0, 'right': e('sideOver'), 'bottom': 0}),
                  'padding': [5, 10 + OVERLAP, 5, 10] if shelf else [5, 10],
                  'fill': 'rgba(0,0,0,.45)',
                  'child': {'type': 'text', 'text': e('item.name'), 'size': e('compact ? 11 : 16'),
                            'weight': 'semibold', 'color': '#FFFFFF', 'max_lines': 1}},
                 {'type': 'box', 'visible': e('item.eps != null'),
                  'position': {'right': OVERLAP + 8 if shelf else e('sideOver + 8'), 'top': 8},
                  'radius': 999, 'padding': [4, 10], 'fill': '#F2C14E',
                  'child': {'type': 'text', 'text': e("item.eps + ' EPS'"), 'size': e('compact ? 10 : 14'),
                            'weight': 'bold', 'color': '#1D1B18'}},
             ]}}
    if shelf:
        return {'type': 'box', 'width': e(f'tileW - {over}'),
                'child': {'type': 'column', 'align': 'stretch', 'children': [
                    {'type': 'spacer', 'flex': 9},
                    {'type': 'row', 'flex': 72, 'align': 'stretch', 'children': [cover]},
                    {'type': 'spacer', 'flex': 9},
                ]}}
    return {'type': 'box', 'width': e(f'tileW - {over}'),
            'tap': link('open', e("tab + '/' + (ai + 1 + index) + '/' + (data.album.h ?? 0)")),
            'child': {'type': 'column', 'fill': True, 'justify': 'end', 'align': 'start', 'children': [
                {'type': 'row', 'children': [cover]},
            ]}}


def ruler():
    """The taps on the covers of the shelf: a drawing over them, as wide as their row and as tall as
    the shelf, which takes a tap on each and says how tall the shelf is, as the drawing of the
    spines does. A cover that turns the page does that too. The places of the covers are by how
    tall the plugin says the shelf is, as the covers are drawn, so that they match before any tap
    said it. A tap goes to the cover that is on top where it landed: each takes as wide as stands
    of it, up to the one that follows."""
    pitch = f'(tileW - {OVERLAP})'
    return {'type': 'vector', 'position': EVERYWHERE, 'ops': [
        {'type': 'repeat', 'items': e('list'), 'ops': [
            {'type': 'hit', 'x': e(f'index * {pitch}'), 'y': 0, 'h': e('box.h'),
             'w': e(f'index == len(list) - 1 ? tileW : {pitch}'),
             'tap': {'action': 'navigate', 'navigation_path': e(
                 "(item.more == true || item.back == true ? '" + LINK + "open/' + tab"
                 " + (item.more == true ? '/more' : '/back')"
                 " : '" + LINK + "open/' + tab + '/' + (start + index) + '/' + floor(box.h))")}}]},
    ]}


def opened():
    """The item that is out, where its spine stood: its own spine, which puts it back on a tap; its
    cover, or its cassette; its tracks and controls; and the spines after it in a scroll, where a
    tap pulls that item out instead. The spines before it are not shown: SHELF goes back to the
    shelf, where they stand. On the last page of the row the scroll goes round: after the last
    spine, the ones from the start of the row up to the item follow."""
    # Every spine of the page after the item: a repeat of a drawing takes 200, and a drawing has
    # 2000 operations, nine to a spine. On the last page the row goes round: the spines from the
    # start of the row up to the item follow, in a second repeat. In a row of books the plugin says
    # where each spine starts, counted here from the first one after the item.
    after = drawing(e('after'), 'ai + 1', e('restW'), again=(e('before'), 'start', 'len(after)'),
                    where='(item.at - after[0].at) * spineW',
                    whereAgain='(afterTail + spineW * 0.1 + (item.at - before[0].at) * spineW)')

    return {'type': 'stack', 'position': EVERYWHERE, 'visible': e('out'), 'children': [
        # The shelf stays under it, where it was scrolled to.
        {'type': 'box', 'position': EVERYWHERE, 'fill': c('stage')},
        {'type': 'row', 'position': EVERYWHERE, 'align': 'stretch', 'gap': 3, 'children': [
            # The spine of the item that is out, beside its cover or its cassette, as wide as that spine is.
            # A podcast has no spine beside its cover: SHELF puts it back.
            dict(drawing(e('slice(whole, ai, ai + 1)'), 'ai', e('(data.album.w ?? 1) * spineW'), back=True),
                 visible=e('!show')),
            item(),
            details(),
            # The spines after the tracks take as wide as the tracks do. The scroll stands here once:
            # the template may be 64 KB, and a second scroll, wider beside a cover than beside a
            # cassette, as it was, does not fit in that with the audiobooks.
            {'type': 'stack', 'flex': 3, 'children': [
                {'type': 'scroll', 'direction': 'horizontal', 'position': EVERYWHERE,
                 'visible': e('!show'), 'children': [after]},
                showsAfter()]},
        ]},
    ]}


def showsAfter():
    """The podcasts after the one that is out, as the covers stand on the shelf, see coverTile: as
    wide and as tall, overlapping more where there is less room, in a row that scrolls and stands
    on the line the episodes end at. A tap pulls one of them out instead."""
    return {'type': 'scroll', 'direction': 'horizontal', 'position': EVERYWHERE, 'visible': e('show'),
            'children': [{'type': 'row', 'children': [
                {'type': 'repeat', 'items': e('after'), 'direction': 'row', 'template': coverTile('open')},
                {'type': 'box', 'width': e('sideOver')}]}]}


def switchPill(text, on, tap):
    """A pill of the switch of the rows: a label on a rounded ground, filled where on holds."""
    return {'type': 'box', 'radius': 999, 'padding': e('compact ? [5, 10] : [6, 12]'),
            'fill': e(f"{on} ? chipOn : '{CLEAR}'"), 'tap': tap,
            'child': {'type': 'text', 'text': text, 'size': e('compact ? 11 : 14'), 'spacing': 1.2,
                      'weight': e(f"{on} ? 'semibold' : 'medium'"), 'color': e(f'{on} ? ink : muted')}}


def tabs():
    """The switch of the rows: a pill for each row that has content, as the plugin names them. Where
    they would be too wide for the screen, one pill names the row that shows and opens the list of
    the rows, which rowsList() draws. Nothing stands there while there is one row alone."""
    ground = {'type': 'box', 'radius': 999, 'fill': c('chip'), 'border': c('chipOn'), 'padding': 4}
    switch = {'type': 'repeat', 'items': e('rows'), 'direction': 'row', 'gap': 2,
              'template': switchPill(e('item[1]'), 'item[0] == tab', link('open', e('item[0]')))}
    chosen = {**ground, 'fill': c('chipOn'), 'tap': link('rows'),
              'child': {'type': 'row', 'gap': e('compact ? 3 : 4'), 'align': 'center', 'children': [
                  {'type': 'text', 'text': e('tabLabel'), 'size': e('compact ? 11 : 14'), 'spacing': 1.2,
                   'weight': 'semibold', 'color': c('ink')},
                  icon('mdi:chevron-down', e('compact ? 15 : 18'), c('muted')),
              ]}}
    return {'type': 'stack', 'visible': e('len(rows) > 1'), 'children': [
        {**ground, 'visible': e('!drop'), 'child': switch},
        {**chosen, 'visible': e('drop')},
    ]}


def rowsList():
    """The list of the rows, open where the switch is too wide for the screen and was tapped. A scrim
    closes it from anywhere, and the strip above the shelf too, where the switch stands under it. The
    list hangs from the strip where the switch stands: in the middle in a view, at the left on a card.
    Its width is worked out from the longest name: the repeat that draws the rows stretches them to
    the width it is given, and in a row without a width of its own that is endless."""
    entry = {'type': 'box', 'radius': e('compact ? 10 : 12'), 'padding': e('compact ? [7, 14] : [8, 16]'),
             'fill': e(f"item[0] == tab ? chipOn : '{CLEAR}'"), 'tap': link('open', e('item[0]')),
             'child': {'type': 'text', 'text': e('item[1]'), 'size': e('compact ? 12 : 15'), 'spacing': 1.2,
                       'weight': e("item[0] == tab ? 'semibold' : 'medium'"),
                       'color': e('item[0] == tab ? ink : paper')}}
    sheet = {'type': 'box', 'width': e('listW'), 'radius': e('compact ? 14 : 18'), 'fill': c('chip'),
             'border': c('chipOn'), 'padding': 6,
             'child': {'type': 'repeat', 'items': e('rows'), 'direction': 'column', 'gap': 2, 'template': entry}}
    shut = link('rows')
    return {'type': 'stack', 'visible': e('menu && drop'), 'children': [
        {'type': 'box', 'position': EVERYWHERE, 'fill': e("alpha(dark ? '#000000' : '#FFFFFF', .45)"),
         'tap': shut},
        {'type': 'column', 'position': EVERYWHERE, 'align': 'stretch', 'children': [
            {'type': 'box', 'height': e('strip'), 'tap': shut},
            {'type': 'row', 'children': [
                {'type': 'spacer', 'visible': e('chrome')},
                {'type': 'box', 'padding': e('chrome ? 0 : (compact ? [0, 0, 0, 14] : [0, 0, 0, 16])'),
                 'child': sheet},
                {'type': 'spacer', 'visible': e('chrome')},
            ]},
        ]},
    ]}


def player():
    return {'type': 'box', 'radius': 999, 'fill': c('chip'), 'border': c('chipOn'),
            'padding': e('compact ? [6, 10] : [7, 14]'),
            'child': {'type': 'row', 'gap': e('compact ? 6 : 8'), 'align': 'center', 'children': [
                {'type': 'box', 'width': 8, 'height': 8, 'radius': 999,
                 'fill': e('playing ? live : faint')},
                {'type': 'text', 'text': e("hasPlayer ? upper(whoName) : 'NO PLAYER'"),
                 'size': e('compact ? 11 : 14'), 'spacing': 1, 'color': c('paper'), 'max_lines': 1},
            ]}}


def top():
    """The strip above the shelf. In a view, Kiosk Satellite's label stands at the left of that
    strip and its Close button at the right, so the rows stand in the middle of the screen, where
    neither reaches, and refresh and the player stand in the bar under the shelf. On a card nothing
    is drawn over the strip: there the rows stand at its left, refresh beside them and the player at
    its right, and the bar under the shelf is the letter index alone. What stands in the strip sits
    as the label does: a little under the middle of the strip."""
    return {'type': 'box', 'height': e('strip'),
            'padding': e('chrome ? (compact ? [14, 0, 6, 0] : [16, 0, 8, 0])'
                         ' : (compact ? [10, 14, 2, 14] : [12, 16, 4, 16])'),
            'child': {'type': 'stack', 'children': [
                {'type': 'stack', 'visible': e('chrome'), 'align': 'center', 'children': [tabs()]},
                {'type': 'row', 'visible': e('!chrome'), 'fill': True, 'align': 'center',
                 'gap': e('compact ? 8 : 14'), 'children': [
                    tabs(), icon('mdi:refresh', e('compact ? 20 : 24'), c('muted'), link('refresh')),
                    {'type': 'spacer'}, player(),
                ]},
            ]}}


def index():
    """The bar under the shelf: the letter index, one drawing with a letter's share of the width it
    has. In a view refresh and the player stand at its right, so the index has what is left; on a
    card it has the whole bar. Tapping a letter starts the row with the items under it. Tapping it
    again starts the row at its beginning."""
    share = 'box.w / 26'
    return {'type': 'box', 'height': e('bar'), 'padding': [0, 10],
            'child': {'type': 'row', 'align': 'center', 'gap': e('compact ? 2 : 8'), 'children': [
                {'type': 'vector', 'flex': 1, 'ops': [
                    {'type': 'repeat', 'items': list(ALPHABET), 'ops': [
                        {'type': 'rect', 'x': e(f'floor(index * {share})'),
                         'y': e('(box.h - (compact ? 28 : 36)) / 2'),
                         'w': e(f'floor({share})'), 'h': e('compact ? 28 : 36'), 'r': 6, 'fill': ACCENT,
                         'visible': e('letter == item')},
                        {'type': 'text', 'x': e(f'(index + 0.5) * {share}'), 'y': e('box.h / 2'),
                         'size': e('compact ? 13 : 15'), 'weight': e("letter == item ? 'bold' : 'medium'"),
                         'align': 'center', 'baseline': 'middle',
                         'fill': e('letter == item ? onAccent : muted'),
                         'opacity': e('contains(letters, item) ? 1 : 0.3'), 'text': e('item')},
                        {'type': 'hit', 'x': e(f'index * {share}'), 'y': 0, 'w': e(share), 'h': e('box.h'),
                         'tap': link('open', e("tab + '/' + item"))},
                    ]},
                ]},
                # A box around the symbol, so that there is more to tap than the symbol.
                {'type': 'box', 'visible': e('chrome'), 'padding': e('compact ? 9 : 13'),
                 'tap': link('refresh'), 'child': icon('mdi:refresh', e('compact ? 20 : 24'), c('muted'))},
                {**player(), 'visible': e('chrome')},
            ]}}


RODS = (('a', 4, 640), ('b', 9.5, 880), ('c', 15, 760))


def bars():
    """The three bars that move on the track that plays. Each follows its own wave, so they part."""
    def rod(name, place):
        height = f'clamp(anim.{name} ?? 7, 2, 14)'
        return {'type': 'rect', 'x': place, 'y': e(f'8 - ({height}) / 2'), 'w': 3, 'h': e(height), 'r': 1.5,
                'fill': c('accent')}
    return {'type': 'vector', 'width': 22, 'height': 16, 'view_box': [22, 16],
            'visible': e('current && playing'),
            'channels': {name: {'wave': True, 'min': 2, 'max': 14, 'period': period, 'while': e('playing')}
                         for name, place, period in RODS},
            'ops': [rod(name, place) for name, place, period in RODS]}


def track():
    """A line of the track list, with a line under it. The track that plays has moving bars, or a pause
    sign. A line that is no track turns to the next page of the list, or to the one before."""
    size = e('compact ? 13.5 : 17')
    press = "'" + LINK + "press/' + "
    return {'type': 'column', 'align': 'stretch',
            # The track that plays: the one the player's entity names, or, in an audiobook, the chapter
            # whose place in the book holds where the player is.
            'let': {'turning': e('item.more == true || item.back == true'),
                    'current': e('here && !(item.more == true || item.back == true)'
                                 ' && (item.uri == nowContent || item.title == nowTitle'
                                 ' || (item.at != null && item.at <= secs && secs < item.end))')},
            'tap': {'action': 'navigate',
                    'navigation_path': e(press + "(item.more == true ? 'more' : item.back == true ? 'back'"
                                               " : 'track/' + item.n)")},
            'hold': {'action': 'navigate',
                     'navigation_path': e(press + "(item.more == true || item.back == true ? 'cancel'"
                                                " : 'hold/' + item.n)")},
            'children': [
                # A box, because only a box keeps its content off the edges.
                {'type': 'box', 'padding': e('compact ? [5, 8] : [6, 8]'),
                 'child': {'type': 'row', 'fill': True, 'align': 'center', 'gap': 6, 'children': [
                     # The number of the line, or, in a podcast, when the episode came out.
                     {'type': 'text', 'visible': e('!current && !turning'), 'width': e('show ? 44 : 16'),
                      'align': 'center', 'text': e("show ? (item.when ?? '') : numbered ? item.ord : item.n"),
                      'size': size, 'color': c('soft')},
                     # The way the line turns.
                     {'type': 'icon', 'visible': e('turning'), 'size': size, 'color': c('accent'),
                      'icon': e("item.more == true ? 'mdi:chevron-right' : 'mdi:chevron-left'")},
                     bars(),
                     {'type': 'box', 'visible': e('current && !playing'), 'width': 22, 'height': 16,
                      'align': 'center', 'child': icon('mdi:pause', e('compact ? 15 : 18'), c('accent'))},
                     {'type': 'text', 'flex': 1, 'text': e('item.title'), 'size': size, 'max_lines': 1,
                      'weight': e("current ? 'semibold' : 'medium'"),
                      # An episode that was played to the end is written as a line that turns.
                      'color': e('turning || item.played == true ? dim : current ? strong : body')},
                     {'type': 'text', 'visible': e('!turning'), 'width': 32, 'text': e('item.dur'), 'size': size,
                      'align': 'end', 'color': c('soft')},
                 ]}},
                {'type': 'box', 'height': 1, 'fill': c('rule')},
            ]}


def tracks():
    """The tracks of the item that is out, a page of them in one scrolling column. Right after the page
    turned, only the first lines stand: a list shorter than the screen sits at its top."""
    size = e('compact ? 13 : 15')
    return {'type': 'scroll', 'direction': 'vertical', 'flex': 1, 'gap': e('compact ? 2 : 8'), 'children': [
        {'type': 'repeat', 'items': e('slice(lines, 0, 50)'), 'direction': 'column', 'template': track()},
        {'type': 'repeat', 'items': e('slice(lines, 50, 100)'), 'direction': 'column', 'template': track()},
        {'type': 'text', 'visible': e('data.album.loading == true'), 'text': 'Loading the tracks...',
         'size': size, 'color': c('dim')},
        {'type': 'text', 'visible': e('data.album.trouble != null'), 'text': e('data.album.trouble'),
         'size': size, 'color': c('trouble'), 'max_lines': 3},
    ]}


def chooser():
    """What holding a track asks: play it next, or at the end of the queue."""
    return {'type': 'row', 'visible': e('data.album.ask != null'), 'align': 'center',
            'gap': e('compact ? 6 : 10'), 'children': [
                pill('PLAY NEXT', link('playnext', e('data.album.ask'))),
                pill('ADD TO THE END', link('append', e('data.album.ask'))),
                icon('mdi:close', e('compact ? 18 : 22'), c('muted'), link('cancel')),
            ]}


def badge():
    """Which service plays the item: its color and its name, with the best copy's quality. It stands
    on the band under the cover where the band says where the item comes from, see band."""
    return {'type': 'row', 'align': 'center', 'gap': 7, 'children': [
                {'type': 'box', 'width': 8, 'height': 8, 'radius': 999, 'fill': e('dot')},
                {'type': 'text', 'text': e("upper(label + (data.album.q != null ? '  \u00b7  ' + data.album.q : ''))"),
                 'size': e('roomy ? 12 : 10'), 'weight': 'medium', 'spacing': 1.2,
                 'color': e("data.album.fg ?? '#F4EFE6'"), 'max_lines': 1, 'flex': 1},
            ]}


def mute(pad, **extra):
    """The mute symbol of the volume."""
    return button(e("silenced ? 'mdi:volume-off' : vol > 0.5 ? 'mdi:volume-high'"
                    " : vol > 0 ? 'mdi:volume-medium' : 'mdi:volume-low'"),
                  e('roomy ? 24 : 16'), e("data.album.fg ?? '#F4EFE6'"), link('mute'), pad=pad, **extra)


def transportRow():
    """Previous, play or pause and next, in the middle of a row without a frame, on the band under the
    cover and in the item's colors. Every touch tells the plugin. The controls are large where the
    item is tall enough for them."""
    return {'type': 'row', 'align': 'center', 'gap': e('roomy ? 10 : 4'), 'children': [
        {'type': 'spacer'},
        button('mdi:skip-previous', e('roomy ? 34 : 20'), e("data.album.fg ?? '#F4EFE6'"), link('previous'), pad=2),
        button(e("playing ? 'mdi:pause' : 'mdi:play'"), e('roomy ? 52 : 28'), e("data.album.ac ?? '#F2603A'"),
               link('pause'), pad=2),
        button('mdi:skip-next', e('roomy ? 34 : 20'), e("data.album.fg ?? '#F4EFE6'"), link('next'), pad=2),
        {'type': 'spacer'},
    ]}


def transport():
    """The playback controls, in a frame as tall as they are: previous, play or pause and next in the
    middle, the mute over the left of the frame and, where the kind has shuffle, over its right. The
    volume is the bar under the frame, see volumeFoot. A stack stands each child that has no position
    in the middle, or where the child's own align says. A box with an align grows to fill what it is
    given, so each of the two stands in a row, which is only as wide as it is."""
    inset = e('roomy ? [6, 4] : [2, 3]')
    return {'type': 'stack', 'visible': e('hasPlayer'), 'height': e('roomy ? 68 : 32'), 'children': [
        dict(transportRow(), position=EVERYWHERE),
        {'type': 'row', 'align': 'left', 'children': [mute(pad=2, padding=inset)]},
        # Shuffle. With it on, the list shows the order the queue plays. A book has none: its
        # chapters have an order of their own.
        {'type': 'row', 'align': 'right', 'visible': e('!book'), 'children': [
            button(e("shuffled ? 'mdi:shuffle' : 'mdi:shuffle-disabled'"), e('roomy ? 24 : 16'),
                   e("shuffled ? (data.album.ac ?? '#F2603A') : (data.album.fg ?? '#D8CCC0')"),
                   link('shuffle'), pad=2, padding=inset)]},
    ]}


def volumeBar(height, radius=None):
    """The volume as a bar. Every touch tells the plugin."""
    bar = {'type': 'slider', 'flex': 1, 'min': 0, 'max': 1, 'step': 0.02,
           'height': height, 'value': e('vol'), 'color': e("data.album.ac ?? '#F2603A'"),
           'track': 'rgba(0, 0, 0, .34)', 'on_change': link('volume', e('round(value * 100)'))}
    if radius is not None:
        bar['radius'] = radius
    return bar


def volumeFoot():
    """The volume at the foot of the band: a flat bar as wide as the band, on its lower edge, with
    minus over its left end and plus over its right, as far from the edge as each other. Each takes a
    step of two percent, as the bar does. The bar is 24 high where the controls are large and 16 where
    they are small. The mute stands in the row of the controls above, see transport."""
    high = e('roomy ? 24 : 16')
    bar = volumeBar(high, radius=0)
    del bar['flex']

    def step(symbol, name, where):
        return {'type': 'box', 'padding': e('roomy ? 4 : 2'), 'position': where,
                'tap': link('volume', e(f'clamp(round((vol {symbol} 0.02) * 100), 0, 100)')),
                'child': icon(name, e('roomy ? 16 : 12'), e("data.album.bg ?? '#2A2019'"))}
    return {'type': 'stack', 'visible': e('hasPlayer'), 'height': high, 'children': [
        dict(bar, position=EVERYWHERE),
        step('-', 'mdi:minus', {'left': 0, 'top': 0}),
        step('+', 'mdi:plus', {'right': 0, 'top': 0}),
    ]}


def band():
    """What lies under a cover or under a cassette, in the item's colors: where the item comes from,
    where it says so, then air, the controls and the volume bar on its lower edge. It comes with the
    tracks while the item unfolds. It carries the item's ground itself, so that a cassette, which
    hangs in the room above it, needs no card around it. The band of a podcast is a shade off its
    cover, darker in the dark look and lighter in the light one, so that the square of the cover
    stands apart from it: the artwork of a podcast is often the colour of its own ground."""
    return {'type': 'box', 'height': e('bandH'), 'padding': e('roomy ? [6, 0, 0, 0] : [2, 0, 0, 0]'),
            'fill': e("cassette ? mix(data.album.bg ?? panel, '#FFFFFF', 0.24)"
                      " : show ? mix(data.album.bg ?? '#2A2019', dark ? '#000000' : '#FFFFFF', 0.24)"
                      " : (data.album.bg ?? '#2A2019')"),
            'opacity': e('opening ? 0 : 0.99'), 'animate': 350,
            'child': {'type': 'column', 'align': 'stretch', 'gap': e('roomy ? 10 : 2'), 'children': [
                # A cassette says where it comes from on its label, and a book does not say it.
                {'type': 'box', 'visible': e("label != '' && !book && !cassette"),
                 'padding': e('roomy ? [0, 18] : [0, 10]'), 'child': badge()},
                {'type': 'spacer'}, transport(), volumeFoot(),
            ]}}


def cover():
    """The cover of the item that is out, as large as the item is tall over its band. A tap on it
    plays the item from the start. Without artwork there is the first letter in the item's colors."""
    return {'type': 'stack', 'flex': 1, 'visible': e('!cassette'), 'align': 'center', 'tap': link('play'),
            'children': [
                {'type': 'image', 'position': EVERYWHERE, 'visible': e('data.album.img != null'),
                 'src': e('data.album.img'), 'fit': 'cover'},
                {'type': 'text', 'visible': e('data.album.img == null'),
                 'text': e("slice(upper(data.album.name ?? ''), 0, 1)"),
                 'size': e('coverW / 2.2'), 'weight': 'bold',
                 'color': e("data.album.fg ?? '#8C7462'")},
            ]}


def item():
    """The item that is out, where its spine stood, as tall as the spines: its cover or its cassette,
    and under it the band. It unfolds from the width of the spine it came out of. A cover lies on
    the item's ground from the top of the shelf to the bottom; a cassette hangs in the room above
    the band, which carries its ground, a little lighter than the playlist's own color. The band
    comes with the tracks while the item unfolds."""
    return {'type': 'box', 'width': e('opening ? (data.album.w ?? 1) * spineW : (cassette ? cassetteW : coverW)'),
            'animate': 450,
            'fill': e("cassette ? 'rgba(0, 0, 0, 0)' : (data.album.bg ?? '#2A2019')"),
            'child': {'type': 'column', 'align': 'stretch', 'children': [
                cover(), cassette(), band(),
            ]}}


def cassette():
    """A playlist that is out, where its spine stood, as a cassette: a label that names the playlist
    over a band in its color, and a window with two reels. While the playlist plays the hubs turn,
    the one with less tape faster, and the tape winds from the left reel to the right one as the
    playlist goes on; put back, it winds back to its start. The cassette unfolds from the width of
    its spine as a cover does, and hangs in the room right above the band that every item has. The
    drawing is Music Shelf's own, after the idea of a cassette. Where the playlist comes from a
    service, its cover stands at the left of the label, as the picture on the paper in a cassette's
    case. The name on the label is in a handwriting for a playlist of a person's own, and in print
    for one of a service."""
    wide, high = 420, 268
    ink = '#1D1B18'
    fg = e("data.album.fg ?? '#17120f'")
    stripe = e("data.album.bg ?? '" + ACCENT + "'")
    accent = e("data.album.ac ?? '" + ACCENT + "'")
    name = '(data.album.name ?? "")'
    ops = [
        # The shell: smoked plastic, lighter above, with a light edge.
        {'type': 'rect', 'x': 0, 'y': 0, 'w': wide, 'h': high, 'r': 12,
         'fill': {'gradient': {'type': 'linear', 'x1': 0, 'y1': 0, 'x2': 0, 'y2': high,
                               'colors': ['#4C4440', '#37312D', '#2C2724'], 'stops': [0, 0.55, 1]}}},
        {'type': 'repeat', 'items': list(range(14, high - 6, 6)), 'as': 'y', 'ops': [
            {'type': 'line', 'x1': 9, 'y1': e('y'), 'x2': wide - 9, 'y2': e('y'),
             'stroke': 'rgba(255, 255, 255, .035)', 'width': 1}]},
        {'type': 'rect', 'x': 1.25, 'y': 1.25, 'w': wide - 2.5, 'h': high - 2.5, 'r': 11,
         'stroke': '#8C8078', 'width': 1.5},
        {'type': 'rect', 'x': 4, 'y': 4, 'w': wide - 8, 'h': high - 8, 'r': 8.5,
         'stroke': 'rgba(255, 255, 255, .10)', 'width': 1},
        # Four screws, one in each corner.
        {'type': 'repeat', 'items': [[22, 22], [wide - 22, 22], [22, high - 22], [wide - 22, high - 22]],
         'as': 'screw', 'ops': [
             {'type': 'circle', 'cx': e('screw[0]'), 'cy': e('screw[1]'), 'r': 7, 'fill': '#1D1916',
              'stroke': '#857870', 'width': 1.2},
             {'type': 'line', 'x1': e('screw[0] - 3.5'), 'y1': e('screw[1]'), 'x2': e('screw[0] + 3.5'),
              'y2': e('screw[1]'), 'stroke': '#5A524C', 'width': 1.5},
             {'type': 'line', 'x1': e('screw[0]'), 'y1': e('screw[1] - 3.5'), 'x2': e('screw[0]'),
              'y2': e('screw[1] + 3.5'), 'stroke': '#5A524C', 'width': 1.5}]},
        # The label: the name, where the playlist comes from and how long it is, and the band.
        {'type': 'rect', 'x': 16, 'y': 16, 'w': wide - 32, 'h': 186, 'r': 6, 'fill': '#EFE9DA',
         'stroke': 'rgba(0, 0, 0, .35)', 'width': 1},
        # The name is cut where the label ends, as a name on a cassette is: smaller first. Where the
        # cover of a playlist from a service stands at the left of the label, the lines start beside
        # it, and are cut sooner. Its font is HAND for a playlist of a person's own, PRINT for one of
        # a service. Both take as many characters as the font of the theme does.
        {'type': 'group', 'clip': {'x': e('textX'), 'y': 22, 'w': e(f'{wide} - textX - 30'), 'h': 32}, 'ops': [
            {'type': 'text', 'x': e('textX'), 'y': 38, 'baseline': 'middle', 'weight': 'bold', 'fill': ink,
             'font': e(f"own ? '{HAND}' : '{PRINT}'"),
             'text': e(f"len({name}) > (cover ? 32 : 40) ? slice({name}, 0, cover ? 30 : 38) + '\u2026' : {name}"),
             'size': e(f'len({name}) > (cover ? 25 : 32) ? 16 : 20')}]},
        {'type': 'line', 'x1': e('textX'), 'y1': 58, 'x2': wide - 30, 'y2': 58, 'stroke': '#C9C2B2', 'width': 1},
        {'type': 'group', 'clip': {'x': e('textX'), 'y': 60, 'w': e(f'{wide} - textX - 30'), 'h': 22}, 'ops': [
            {'type': 'text', 'x': e('textX'), 'y': 71, 'baseline': 'middle', 'fill': '#3C3833',
             'text': e("len(caption) > (cover ? 37 : 46) ? slice(caption, 0, cover ? 36 : 45) + '\u2026' : caption"),
             'size': e('len(caption) > (cover ? 32 : 40) ? 12 : 13.5')}]},
        {'type': 'line', 'x1': e('textX'), 'y1': 84, 'x2': wide - 30, 'y2': 84, 'stroke': '#C9C2B2', 'width': 1},
        {'type': 'rect', 'x': 16, 'y': 85, 'w': wide - 32, 'h': 80, 'fill': stripe},
        {'type': 'text', 'x': 44, 'y': 125, 'text': 'A', 'size': 26, 'weight': 'semibold', 'align': 'center',
         'baseline': 'middle', 'fill': fg},
        # The foot of the label: the way the tape runs, and how long it is.
        {'type': 'text', 'x': 30, 'y': 186, 'baseline': 'middle', 'size': 6.5, 'weight': 'medium',
         'fill': '#2A2622', 'text': 'MUSIC ASSISTANT \u00b7 STEREO'},
        {'type': 'path', 'd': 'M196 180H210V175L220 185.5L210 196V191H196Z', 'fill': stripe},
        {'type': 'text', 'x': 360, 'y': 187, 'text': 'C', 'size': 20, 'weight': 'bold', 'align': 'end',
         'baseline': 'middle', 'fill': accent},
        {'type': 'text', 'x': 366, 'y': 187, 'text': e('tapeLen'), 'size': 20, 'baseline': 'middle', 'fill': ink},
        # The window, and in it the reels with their tape, seen through the window only.
        {'type': 'rect', 'x': 84, 'y': 91, 'w': 252, 'h': 68, 'r': 9,
         'fill': {'gradient': {'type': 'linear', 'x1': 0, 'y1': 91, 'x2': 0, 'y2': 159,
                               'colors': ['#3E393A', '#272325']}}},
        {'type': 'group', 'clip': {'x': 84, 'y': 91, 'w': 252, 'h': 68, 'r': 9}, 'ops': [
            reel(150, e('sqrt(400 + 3200 * (1 - anim.tape))'), e('anim.slow_left + anim.fast_left + 540 * anim.tape')),
            reel(270, e('sqrt(400 + 3200 * anim.tape)'), e('anim.fast_right + anim.slow_right + 540 * anim.tape')),
        ]},
        # Glass over the window: a light wedge and its frame.
        {'type': 'path', 'd': 'M92 93H196L172 157H92Z', 'fill': 'rgba(255, 255, 255, .07)'},
        {'type': 'rect', 'x': 84, 'y': 91, 'w': 252, 'h': 68, 'r': 9, 'stroke': 'rgba(0, 0, 0, .7)', 'width': 1.5},
        {'type': 'rect', 'x': 86.5, 'y': 93.5, 'w': 247, 'h': 63, 'r': 7,
         'stroke': 'rgba(255, 255, 255, .12)', 'width': 1},
        # Two holes at the foot, as a cassette has its capstans.
        {'type': 'repeat', 'items': [46, wide - 46], 'as': 'hole', 'ops': [
            {'type': 'circle', 'cx': e('hole'), 'cy': 228, 'r': 12, 'fill': '#C9B893', 'stroke': '#8F7F63', 'width': 2},
            {'type': 'circle', 'cx': e('hole'), 'cy': 228, 'r': 5.5, 'fill': '#4A3B2C'},
            {'type': 'circle', 'cx': e('hole'), 'cy': 228, 'r': 2, 'fill': '#1D1916'}]},
    ]
    return {'type': 'column', 'flex': 1, 'visible': e('cassette'), 'align': 'stretch', 'children': [
        # The room above the cassette: it hangs right above the band.
        {'type': 'spacer'},
                # The drawing, and over its label the cover of a playlist from a service. Only a stack
                # stands one over the other. unfolded is how wide the cassette is while it unfolds,
                # and textX where the lines of the label start.
                {'type': 'stack', 'let': {'unfolded': e('opening ? spineW : cassetteW'),
                                          'textX': e('cover ? 96 : 30')},
                 'width': e('unfolded'), 'height': e('unfolded * 268 / 420'), 'children': [
                    {'type': 'vector', 'width': e('unfolded'), 'height': e('unfolded * 268 / 420'),
                     'view_box': [wide, high], 'fit': 'contain', 'ops': ops,
                     'let': {'caption': e("upper(label + (data.album.q != null ? '  \u00b7  ' + data.album.q : '')"
                                             " + '  \u00b7  ' + (data.album.meta ?? ''))")},
                     'channels': {
                         # Where the tape stands: where the playlist is, and back at its start when it
                         # is put back. A reel with little tape turns faster than one with much.
                         'tape': {'follow': e('side'), 'duration': 1200},
                         'slow_left': {'to': -360, 'period': 3600, 'while': e('playing && half')},
                         'fast_left': {'to': -360, 'period': 2000, 'while': e('playing && !half')},
                         'fast_right': {'to': -360, 'period': 2000, 'while': e('playing && half')},
                         'slow_right': {'to': -360, 'period': 3600, 'while': e('playing && !half')},
                     }},
                    # The cover, set into the label above the band. It comes with the tracks.
                    {'type': 'box', 'visible': e('cover'), 'align': 'top-left',
                     'opacity': e('opening ? 0 : 0.99'), 'animate': 350,
                     'padding': e('[unfolded * 27 / 420, unfolded * 26 / 420]'),
                     'child': {'type': 'box', 'width': e('unfolded * 56 / 420'), 'height': e('unfolded * 56 / 420'),
                               'radius': e('unfolded * 4 / 420'), 'clip': True,
                               'child': {'type': 'image', 'src': e('data.album.img'), 'fit': 'cover'}}},
                ]},
    ]}


def reel(cx, pack, turn):
    """One reel of the cassette at cx: the tape wound on it, a ring from the hub out to pack, and the
    toothed hub that turns by turn, so that its turning shows in the window."""
    return {'type': 'group', 'origin': [cx, 125], 'rotate': turn, 'ops': [
        {'type': 'circle', 'cx': cx, 'cy': 125, 'r': e(f'({pack[1:]} + 20) / 2'), 'stroke': '#120D0B',
         'width': e(f'{pack[1:]} - 20')},
        {'type': 'circle', 'cx': cx, 'cy': 125, 'r': pack, 'stroke': 'rgba(255, 255, 255, .09)', 'width': 1},
        {'type': 'circle', 'cx': cx, 'cy': 125, 'r': 20, 'stroke': '#E9E6DC', 'width': 5.5},
        {'type': 'circle', 'cx': cx, 'cy': 125, 'r': 14, 'stroke': '#CFC8B8', 'width': 1},
        {'type': 'repeat', 'items': [0, 60, 120, 180, 240, 300], 'as': 'tooth', 'ops': [
            {'type': 'group', 'origin': [cx, 125], 'rotate': e('tooth'), 'ops': [
                {'type': 'rect', 'x': cx - 2.4, 'y': 107.5, 'w': 4.8, 'h': 5.5, 'r': 0.6, 'fill': '#D5CEBE'}]}]},
    ]}


def details():
    """The artist, the title, where the track is and the tracks of the item that is out, beside its
    cover. It fades in while the cover unfolds."""
    size = e('compact ? 12 : 15')
    return {'type': 'box', 'flex': 3, 'fill': c('face'), 'padding': e('pad'),
            'opacity': e('opening ? 0 : 0.99'), 'animate': 350,
            'child': {'type': 'column', 'align': 'stretch', 'gap': e('compact ? 4 : 12'), 'children': [
                {'type': 'row', 'align': 'center', 'gap': 10, 'children': [
                    {'type': 'text', 'flex': 1, 'text': e("upper(data.album.meta ?? '')"),
                     'size': e('compact ? 11 : 13'), 'weight': 'medium',
                     'spacing': e('compact ? 1.2 : 2'), 'color': c('dim'), 'max_lines': 1},
                    # Stop & shelve: what plays of the item stops, and it goes back.
                    # Holding the pill only puts it back.
                    {'type': 'box', 'radius': 999, 'padding': e('compact ? [4, 10] : [6, 12]'),
                     'fill': c('chip'), 'border': c('chipOn'), 'tap': link('stop'), 'hold': link('close'),
                     'child': {'type': 'row', 'gap': 6, 'align': 'center', 'children': [
                         icon('mdi:close', e('compact ? 14 : 18'), c('ink')),
                         {'type': 'text', 'text': 'SHELF', 'size': e('compact ? 11 : 13'),
                          'weight': 'semibold', 'spacing': 1.5, 'color': c('ink')},
                     ]}},
                ]},
                # A playlist from a service shows its cover beside its name, as the paper in a
                # cassette's case does. A person's own has none to show.
                {'type': 'row', 'align': 'center', 'gap': e('compact ? 10 : 16'), 'children': [
                    {'type': 'box', 'visible': e('cover'), 'width': e('compact ? 52 : 88'),
                     'height': e('compact ? 52 : 88'), 'radius': e('compact ? 6 : 10'), 'clip': True,
                     'child': {'type': 'image', 'src': e('data.album.img'), 'fit': 'cover'}},
                    {'type': 'column', 'flex': 1, 'align': 'stretch', 'gap': e('compact ? 4 : 12'), 'children': [
                        {'type': 'text', 'text': e("data.album.name ?? ''"), 'size': e('compact ? 20 : 40'),
                         'weight': 'bold', 'color': c('strong'), 'max_lines': 1},
                        {'type': 'text', 'text': e("data.album.sub ?? ''"), 'size': e('compact ? 15 : 24'),
                         'weight': 'medium', 'color': c('accent'), 'max_lines': 1},
                    ]},
                ]},
                # Where the track is, with the times on both sides. Drag to seek.
                {'type': 'row', 'visible': e('hasPlayer && here'), 'align': 'center', 'gap': 8,
                 'children': [
                     {'type': 'text', 'width': 32, 'text': e('elapsed'), 'size': size, 'color': c('soft')},
                     {'type': 'slider', 'flex': 1, 'min': 0, 'max': 1, 'step': 0.005, 'value': e('part'),
                      'height': e('compact ? 18 : 32'), 'color': c('accent'), 'track': c('rule'),
                      'on_change': link('seek', e('floor(value * total)'))},
                     {'type': 'text', 'width': 32, 'text': e('full'), 'size': size, 'align': 'end',
                      'color': c('soft')},
                 ]},
                chooser(),
                tracks(),
                {'type': 'text', 'visible': e('!hasPlayer'),
                 'text': 'Pick a player under Settings > Plugin Manager > Music Shelf.',
                 'size': size, 'color': c('dim'), 'max_lines': 2},
            ]}}


def readings():
    """What the view works out, for bug reports. Shown with the "Show readings" setting."""
    return {'type': 'column', 'visible': e('debug'), 'position': EVERYWHERE,
            'children': [
                {'type': 'box', 'height': e('inset + 6')},
                {'type': 'box', 'padding': [2, 6, 2, 14], 'fill': c('reading'),
                 'child': {'type': 'text', 'size': 10, 'color': c('live'), 'max_lines': 2,
                           'text': e("'layout ' + str(view.layout) + '  inset ' + str(view.headerInset)"
                                     " + '  start ' + str(start) + '  list ' + str(len(list))"
                                     " + '  i ' + str(ai) + '  band ' + str(bandH)"
                                     " + '  shelf ' + str(shelfH)"
                                     " + '  here ' + str(here) + '  last ' + (data.library.last ?? '')"
                                     " + '  at ' + (data.library.at ?? '')"
                                     " + '  rows ' + str(len(rows)) + ' ' + str(round(rowsWide)) + '/' + str(rowRoom)")}},
            ]}


def build():
    """The whole view as the template engine reads it."""
    who = "attr(who, '"
    return {
        'type': 'stack',
        'let': {
            # What the screen and the settings give. The same template is a plugin view and a card on
            # a native dashboard. In a view, Kiosk Satellite's label and Close button take the top
            # strip and its layout class says whether the screen is short. On a card there is no such
            # header, and the dashboard's row height says it.
            'chrome': e('(view.headerInset ?? 0) > 0'),
            'compact': e("chrome ? view.layout == 'short' : (size.row ?? 56) < 56"),
            'inset': e('chrome ? (view.headerInset ?? 0) : 0'),
            # The look: dark, light, or what the kiosk shows, which says whether its theme is dark.
            # A card does not read the plugin's settings, so the plugin publishes the look with the
            # library. What follows are the colors of the stage in the look that is on.
            'look': e("config.look ?? data.library.look ?? 'Dark'"),
            'dark': e("look == 'Light' ? false : look == 'Dark' ? true : (skin.dark ?? true)"),
            **{name: e(f"dark ? '{DARK[name]}' : '{LIGHT[name]}'") for name in DARK},
            # The player comes from the plugin's settings. A card does not read those, so the plugin
            # publishes it with the library.
            'who': e("config.player ?? data.library.player ?? ''"),
            # In a view the player stands in the bar under the shelf, where its name is cut.
            'whoName': e("chrome && len(name(who)) > 14 ? slice(name(who), 0, 13) + '\u2026' : name(who)"),
            'debug': e('config.debug == true || data.library.debug == true'),
            'bar': e('compact ? 44 : 60'),
            # Cassettes are a little wider than CDs, and books a little wider still.
            'spineW': e("compact ? ((data.library.tab ?? 'albums') == 'playlists' ? 34"
                        " : (data.library.tab ?? 'albums') == 'audiobooks' ? 30 : 26)"
                        " : ((data.library.tab ?? 'albums') == 'playlists' ? 44"
                        " : (data.library.tab ?? 'albums') == 'audiobooks' ? 42 : 36)"),
            # From one spine to the next, with the gap between them.
            'step': e('spineW + 3'),
            'pad': e('compact ? 10 : 16'),
            'hasPlayer': e("who != ''"),
            'tab': e("data.library.tab ?? 'albums'"),
            # The row that shows is the one of the podcasts, which stand as their covers.
            'show': e("tab == 'podcasts'"),
            # The height of the strip above the shelf, and the switch of the rows in it. The plugin
            # names the rows that have content, each with its label. A letter of a label is about 8
            # wide on a short screen and 10 otherwise, a pill has 20 or 24 around its label, and 2
            # stand between the pills. What the screen has for them is known only by its layout
            # class, so these are the least of each class, measured on the tested devices: in a view
            # the label and the Close button of Kiosk Satellite take the ends of the strip, on a card
            # refresh and the player do.
            'strip': e('max(inset, compact ? 52 : 60)'),
            'rows': e("data.library.rows ?? []"),
            'rowsLong': e('data.library.rowsLong ?? 0'),
            'menu': e('data.library.menu == true'),
            'rowsWide': e('sum(map(rows, x => len(x[1]))) * (compact ? 8 : 10) + len(rows) * (compact ? 22 : 26) + 8'),
            # The width of the list of the rows: its longest name, a letter 9 or 11 wide, and the
            # room the list and its pills keep around their text.
            'listW': e('rowsLong * (compact ? 9 : 11) + (compact ? 46 : 56)'),
            'rowRoom': e("chrome ? (view.layout == 'narrow' ? 240 : view.layout == 'short' ? 420 : 560)"
                         " : (compact ? 540 : 800)"),
            'drop': e('len(rows) > 1 && rowsWide > rowRoom'),
            'tabLabel': e("len(rows) > 0 ? (find(rows, x => x[0] == tab) ?? rows[0])[1] : ''"),
            'letter': e("data.library.letter ?? ''"),
            'letters': e(f"data.library.letters ?? '{ALPHABET}'"),
            # The row on the shelf, and where it starts because of the letter that is on.
            'whole': e("tab == 'playlists' ? (data.library.playlists ?? [])"
                       " : (tab == 'radios' ? (data.library.radios ?? [])"
                       " : (tab == 'audiobooks' ? (data.library.audiobooks ?? [])"
                       " : (tab == 'podcasts' ? (data.library.podcasts ?? [])"
                       " : (data.library.albums ?? []))))"),
            'start': e('data.library.start ?? 0'),
            'window': e('data.library.window ?? 1'),
            'list': e('slice(whole, start, window == 0 ? start + 4 : len(whole))'),
            # A page with a spine that turns forward is not the last one. On the last one the row
            # goes on after its last spine with the first ones again: as many as a screen holds, and
            # every item once more at most, so that the shelf has no end. A drawing has 2000
            # operations, nine to a spine, and a repeat takes 200: what the first one leaves is what
            # the second may take. The covers of podcasts stand once: their row does not go round.
            'turns': e('find(whole, x => x.more == true) != null'),
            'room': e('floor(2000 / 9)'),
            'again': e('show || window == 0 || turns'
                       ' ? [] : slice(whole, start, start + max(0, min(30, room - len(list),'
                       ' count(whole, x => !(x.more == true || x.back == true)))))'),
            # Books are not all as wide or as tall. The plugin says of each how wide and how tall it
            # is, in parts of a standard spine and of the shelf's height, and where it starts in its
            # row, in standard spines, a tenth of one between two. tail is where the last spine of a
            # row ends, from where its first begins.
            'varied': e("tab == 'audiobooks'"),
            'tail': e('len(list) > 0 ? (list[len(list) - 1].at + list[len(list) - 1].w) * spineW : 0'),
            'againTail': e('len(again) > 0 ? (again[len(again) - 1].at + again[len(again) - 1].w) * spineW : 0'),
            'rowW': e('varied ? tail + (len(again) > 0 ? spineW * 0.1 + againTail : 0)'
                      ' : max(0, (len(list) + len(again)) * step - 3)'),
            'ready': e('data.library != null && data.library.error == null && len(whole) > 0'),
            'notice': e("data.library == null || data.library.loading ? 'Loading your music from Music Assistant...'"
                        " : (data.library.error != null ? data.library.error"
                        " : (tab == 'playlists' ? 'No playlists in your Music Assistant library yet.'"
                        " : (tab == 'radios' ? 'No radio stations in your Music Assistant library yet.'"
                        " : (tab == 'audiobooks' ? 'No audiobooks in your Music Assistant library yet.'"
                        " : (tab == 'podcasts' ? 'No podcasts in your Music Assistant library yet.'"
                        " : 'No albums in your Music Assistant library yet.')))))"),
            # The item that is out: its place in the row, and how far its cover has unfolded.
            'out': e('data.album != null'),
            'ai': e('data.album != null && data.album.i != null ? data.album.i : 0'),
            # The spines after the item that is out, and on the last page those from the start of
            # the row up to it: the row at its right goes round once.
            'after': e('slice(whole, ai + 1, ai + 200)'),
            'before': e('!turns ? slice(whole, start, min(ai, start + max(0, room - len(after)))) : []'),
            'afterTail': e('len(after) > 0 ? (after[len(after) - 1].at - after[0].at + after[len(after) - 1].w) * spineW : 0'),
            'beforeTail': e('len(before) > 0 ? (before[len(before) - 1].at - before[0].at + before[len(before) - 1].w) * spineW : 0'),
            'restW': e('varied ? afterTail + (len(before) > 0 ? spineW * 0.1 + beforeTail : 0)'
                       ' : max(0, (len(after) + len(before)) * step - 3)'),
            'opening': e('data.album != null && data.album.opening == true'),
            # The item that is out is as tall as the shelf. The spine said how tall that is when it
            # was tapped; without that, and on a screen taller than it is wide enough for, a guess.
            'tall': e("min(data.album != null && data.album.h > 0 ? data.album.h : (compact ? 280 : 520),"
                      " compact ? 440 : 640)"),
            # An audiobook is a book: its cover is higher than wide, two to three, as a paperback's is,
            # so that the chapters beside it keep their room. A podcast that is out is drawn as one:
            # no shuffle, and no service on its band.
            'book': e("out && (data.album.tab == 'audiobooks' || data.album.tab == 'podcasts')"),
            # A playlist that is out is a cassette.
            'cassette': e("out && data.album.tab == 'playlists'"),
            # The band under the cover, and under the cassette: where the item comes from, air, the
            # playback controls and the volume bar on its lower edge. It is only as tall as they take,
            # with a little air above the controls, which leaves most of the item to its cover. The
            # cover is what is left, nearly square, as an album's is, and as wide as it was when the
            # band was taller, so that the tracks beside it keep their room.
            # The controls in the band are large where the item is tall enough for them: from 344,
            # which is twice what they take. On a shorter shelf they are the small ones, whatever
            # the screen's class says.
            'roomy': e('!compact && tall >= 344'),
            # The band from the top: the padding, air, a gap, the controls, a gap, the bar. Where the
            # band says where the item comes from, that line and another gap come first. Roomy that is
            # 6 + 11 + 10 + 68 + 10 + 24 with air, compact 2 + 3 + 2 + 32 + 2 + 16, and the line takes
            # 17 and 13.
            'bandH': e('(book || cassette) ? min(roomy ? 124 : 58, round(tall * 0.5))'
                       ' : min(roomy ? 146 : 72, round(tall * 0.5))'),
            # The cover of a podcast is square, as its artwork is, and takes the height over the band.
            'coverW': e('round((tall - bandH) * (show ? 1 : book ? 0.68 : 1.04))'),
            # The covers on the shelf stand as magazines, three quarters as wide as tall. How tall the
            # shelf is, in the view's pixels, says the plugin, as a tap on the shelf told it; before
            # that, the same guess as for an item that is out. A cover is four fifths of the shelf,
            # as tall beside the episodes of a podcast that is out as it is there.
            'shelfH': e('data.library != null && data.library.h > 0 ? data.library.h : (compact ? 280 : 520)'),
            'tileH': e('round(shelfH * 0.8)'),
            'tileW': e('round(tileH * 0.75)'),
            # How far each cover goes over the one before it beside the episodes, where the row is
            # narrower than the shelf.
            'sideOver': e('round(tileW * 0.4)'),
            # What the player does.
            'playing': e("state(who) == 'playing'"),
            'silenced': e(who + "is_volume_muted') == true"),
            'shuffled': e(who + "shuffle') == true"),
            'vol': e(who + "volume_level') ?? 0"),
            'nowTitle': e(who + "media_title') ?? ''"),
            'nowContent': e(who + "media_content_id') ?? ''"),
            # Whether the player plays the item that is out. An album's name carries its version in brackets.
            'here': e("out && ((len(" + who + "media_album_name') ?? '') > 0"
                      " && slice(data.album.name ?? '', 0, len(" + who + "media_album_name') ?? 0))"
                      " == (" + who + "media_album_name') ?? ''))"
                      " || " + who + "media_playlist') == data.album.name"
                      " || " + who + "media_channel') == data.album.name"
                      # A playlist is not named by every player's entity: the plugin says whether it plays.
                      " || data.album.plays == true)"),
            # With shuffle on, the tracks stand in the order the queue plays them, which the plugin
            # sends once more beside the order of the item.
            'numbered': e('shuffled && here && len(data.album.qorder ?? []) > 0'),
            'shown': e('numbered ? (data.album.qorder ?? []) : (data.album.tracks ?? [])'),
            # Right after the page turned, the list stands short, so the scroll sits at its top.
            'lines': e('slice(shown, 0, data.album.short == true ? 3 : 100)'),
            'secs': e(who + "media_position') ?? 0"),
            'total': e(who + "media_duration') ?? 0"),
            'part': e('total > 0 ? clamp(secs / total, 0, 1) : 0'),
            'elapsed': e("floor(secs / 60) + ':' + pad(floor(secs % 60), 2)"),
            'full': e("floor(total / 60) + ':' + pad(floor(total % 60), 2)"),
            # Which service plays the item, and its color.
            'src': e("here ? (" + who + "media_content_id') ?? '') : ''"),
            'label': e("src == '' || contains(src, 'library://') || contains(src, 'file://') ? (data.album.badge ?? '')"
                       " : contains(src, 'spotify') ? 'Spotify'"
                       " : contains(src, 'qobuz') ? 'Qobuz'"
                       " : contains(src, 'tidal') ? 'Tidal'"
                       " : contains(src, 'deezer') ? 'Deezer'"
                       " : contains(src, 'apple') ? 'Apple Music'"
                       " : contains(src, 'youtube') ? 'YouTube'"
                       " : contains(src, 'amazon') ? 'Amazon Music'"
                       " : contains(src, 'jellyfin') ? 'Jellyfin'"
                       " : contains(src, 'plexamp') ? 'Plexamp'"
                       " : contains(src, 'tunein') || contains(src, 'radio') ? 'Radio'"
                       " : (data.album.badge ?? '')"),
            'dot': e(f"find(data.album.sv ?? ['{OTHER}'], x => true)"),
            # The cassette is as wide as the shelf is tall allows, less what the band under it takes,
            # and on a tall shelf, where that would take most of the screen, a little narrower.
            'cassetteW': e('round(tall * (compact ? 1.02 : 0.86))'),
            # Where the tape of the cassette stands: the tracks before the one that plays, as the plugin
            # counted them, and how far that track has got. Half a tape where the length is not known,
            # and the start where the playlist is put back or plays no longer.
            'side': e('here ? ((data.album.length ?? 0) > 0'
                      ' ? clamp(((data.album.before ?? 0) + secs) / data.album.length, 0, 1) : 0.5) : 0'),
            'half': e('side >= 0.5'),
            # The length of the tape as cassettes name it: C60 up to half an hour on each of its sides.
            'tapeLen': e("(data.album.length ?? 0) > 2700 ? '120' : (data.album.length ?? 0) > 1800 ? '90' : '60'"),
            # What the item that is out is written on. An album's is a panel of the stage; a playlist's
            # is a card in the playlist's colors, as the paper in a cassette's case is.
            'face': e("cassette ? (data.album.bg ?? panel) : panel"),
            'strong': e('cassette ? (data.album.fg ?? ink) : ink'),
            'body': e('cassette ? (data.album.fg ?? paper) : paper'),
            'soft': e('cassette ? alpha(data.album.fg ?? faint, .55) : faint'),
            'dim': e('cassette ? alpha(data.album.fg ?? muted, .72) : muted'),
            'rule': e('cassette ? alpha(data.album.fg ?? ink, .16) : line'),
            'accent': e(f"cassette ? (data.album.ac ?? '{ACCENT}') : '{ACCENT}'"),
            # A playlist a service made shows its cover in its cassette's label; one a person made has none.
            'own': e('cassette && data.album.official != true'),
            'cover': e('cassette && !own && data.album.img != null'),
        },
        'children': [
            {'type': 'box', 'position': EVERYWHERE, 'fill': c('stage')},
            {'type': 'column', 'position': EVERYWHERE, 'children': [
                top(),
                {'type': 'stack', 'flex': 1, 'visible': e('ready'), 'children': [shelf(), opened()]},
                {'type': 'box', 'flex': 1, 'visible': e('!ready'), 'align': 'center',
                 'child': {'type': 'text', 'text': e('notice'), 'size': e('compact ? 15 : 18'), 'color': c('muted'),
                           'align': 'center', 'max_lines': 4}},
                {'type': 'box', 'height': 8, 'fill': c('board')},
                {'type': 'box', 'height': 2, 'fill': c('edge')},
                index(),
            ]},
            rowsList(),
            readings(),
        ],
    }


def text():
    """The stage as JSON text, the way it is stored: compact, because a card's template may be 64 KB."""
    return json.dumps(build(), ensure_ascii=False, separators=(',', ':')) + '\n'


if __name__ == '__main__':
    for target in TARGETS:
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(text(), encoding='utf-8', newline='\n')
        print(f'{target.relative_to(ROOT)}: {len(text().encode("utf-8"))} bytes')
