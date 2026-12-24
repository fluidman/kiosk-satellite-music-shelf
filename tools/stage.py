#!/usr/bin/env python3
"""Writes the stage of the Music Shelf view, assets/views/music-shelf.json.

The template language has no include. So what is drawn more than once is drawn by a repeat: the
spines of the shelf by one drawing over the whole row, the letters of the index by another, and the
spines before and after the item that is out by a drawing each. Run this after a change:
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
  So the spines after the item that is out simply leave the screen.
- A drawing reads its own size as box.w and box.h, and a tap on its drawing passes them on. So a
  spine tells the plugin how tall the shelf is, and the cover is made as wide as the shelf is tall.
- A box with "animate" opens from one width to the next. So the cover unfolds from the width of
  the spine it came out of.
- The strip above the shelf is where Kiosk Satellite's label and Close button stand. In a plugin view
  the rows, refresh and the player fill the rest of it, clear of both. On a card there is no such
  header, and none is kept clear.
- A gradient takes a stroke too, and a list of values in it is not worked out: its stops that depend
  on the drawing are one expression. skin.dark says whether the kiosk's theme is dark.
- The same template is a plugin view (assets/views) and a card for native dashboards
  (assets/cards), where nothing of Kiosk Satellite is drawn over it. A card's template may be 64 KB,
  so both are stored compact. What differs between the two is worked out from what each is given.
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
TARGETS = (ROOT / 'assets' / 'views' / 'music-shelf.json', ROOT / 'assets' / 'cards' / 'music-shelf.json')
LINK = 'ks://plugin/music-shelf/'
# The shelf's own buttons. Each runs as press/<button>, so that they are one declared command.
BUTTONS = {'refresh', 'play', 'track', 'hold', 'cancel', 'playnext', 'append',
           'previous', 'next', 'mute', 'volume', 'seek', 'shuffle'}
ALPHABET = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ'

ACCENT = '#F2603A'   # play, progress and the letter that is on, in both looks
CLEAR = 'rgba(0, 0, 0, 0)'
OTHER = '#A89888'    # a service without a color of its own
EVERYWHERE = {'left': 0, 'top': 0, 'right': 0, 'bottom': 0}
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


def button(symbol, size, color, tap, pad=6):
    """A symbol to tap, without a frame around it. It stands in the band under the cover, so it is
    large where the item leaves room for the large controls, and small otherwise."""
    return {'type': 'box', 'padding': e(f'roomy ? {pad + 6} : {pad}'), 'align': 'center', 'tap': tap,
            'child': icon(symbol, size, color)}


def label(field, short, tall):
    """The text of a spine, cut to what fits: short on a short screen, tall otherwise. Each is the
    height the spine leaves, the width of a character, and the least and the most characters."""
    def fits(room, per, least, most):
        count = f'clamp(floor((box.h - {room}) / {per}), {least}, {most})'
        return (f"len(item.{field}) > {count} ? slice(item.{field}, 0, {count} - 1)"
                f" + '\u2026' : item.{field}")
    return e(f'compact ? ({fits(*short)}) : ({fits(*tall)})')


def spine(origin):
    """One item on the shelf, as the operations of a drawing that repeats them over a row. origin is
    where its place in the whole row is counted from: "start" on the shelf, a number in the row of
    the item that is out. The symbol of the genre sits at the top, the title runs down from under
    it, the artist ends above the colors of the services at the foot.

    All but the symbol are drawn in a group turned a quarter clockwise and moved to the spine's
    place. In the group, x runs down the spine from its top and y across it from its right edge,
    so the two texts are upright without a turning of their own. On the screen the group's (x, y)
    is (place - y, x)."""
    place = f'(index + {origin})'
    # A spine that is no item turns to the next page of the row, or to the one before.
    turning = '(item.more == true || item.back == true)'
    lit = (f"(!{turning} && ((out && data.album.tab == tab && data.album.i == {place})"
           " || item.name == attr(who, 'media_album_name')))")
    # Two bars of services at most, so that 200 spines keep within the 2000 operations of a drawing.
    bar = '(spineW - 8) / min(len(item.sv ?? []), 2)'
    body = {'x': 0, 'y': e('-spineW'), 'w': e('box.h'), 'h': e('spineW'), 'r': 3}
    return [
        {'type': 'group', 'translate': e('[index * step, 0]'), 'rotate': 90, 'ops': [
            {**body, 'type': 'rect', 'fill': e(f'{turning} ? chip : item.bg')},
            # Light from the left, a shadow at the right edge: the spine looks round. A drawing's
            # gradient names where its colors stand, which a box's leaves out.
            # The item that is out, and the album that plays, wear the accent as a bar over the head
            # of the spine. That is the stroke of this rect, which is the accent for its first few
            # pixels and clear from there: an operation more a spine would not fit 200 of them.
            # A list of values in a gradient is not worked out, so the stops are one expression.
            {**body, 'type': 'rect',
             'fill': {'gradient': {'type': 'linear', 'x1': 0, 'y1': 0, 'x2': 0, 'y2': e('-spineW'),
                                   'colors': ['rgba(0, 0, 0, .22)', 'rgba(255, 255, 255, .12)',
                                              'rgba(255, 255, 255, 0)', 'rgba(0, 0, 0, .30)'],
                                   'stops': [0, 0.33, 0.67, 1]}},
             'stroke': {'gradient': {'type': 'linear', 'x1': 0, 'y1': 0, 'x2': e('box.h'), 'y2': 0,
                                     'colors': e(f"{lit} ? ['{ACCENT}', '{ACCENT}', '{CLEAR}', '{CLEAR}']"
                                                 f" : ['{CLEAR}', '{CLEAR}', '{CLEAR}', '{CLEAR}']"),
                                     'stops': e('[0, 3 / box.h, 3 / box.h, 1]')}},
             'width': e(f'{lit} ? 4 : 2')},
            # The title starts under the genre. The artist ends above the services.
            {'type': 'text', 'x': e('spineW * 1.3'), 'y': e('-spineW / 2'),
             'size': e('compact ? 11 : 14'), 'weight': 'semibold', 'align': 'start',
             'baseline': 'middle', 'fill': e(f'{turning} ? ink : item.fg'),
             'text': label('name', (50, 12.6, 6, 17), (62, 15.4, 8, 32))},
            {'type': 'text', 'x': e('box.h - 16'), 'y': e('-spineW / 2'),
             'size': e('compact ? 8 : 10'), 'align': 'end', 'baseline': 'middle',
             'fill': e(f'{turning} ? muted : item.fg'), 'opacity': 0.8,
             'text': label('sub', (50, 9.4, 8, 23), (62, 13.1, 10, 40))},
            # One bar for each service the item is on, at the foot.
            {'type': 'rect', 'x': e('box.h - 8'), 'y': e(f'-4 - {bar} + 1.5'), 'w': 4,
             'h': e(f'{bar} - 1.5'), 'r': 1, 'fill': e('item.sv[0]'), 'visible': e('len(item.sv ?? []) > 0')},
            {'type': 'rect', 'x': e('box.h - 8'), 'y': e(f'-4 - 2 * {bar} + 1.5'), 'w': 4,
             'h': e(f'{bar} - 1.5'), 'r': 1, 'fill': e('item.sv[1]'), 'visible': e('len(item.sv ?? []) > 1')},
            # The whole spine opens the item and says how tall the shelf is. A spine that turns asks
            # for the next page of its row, or for the one before.
            {'type': 'hit', 'x': 0, 'y': e('-spineW'), 'w': e('box.h'), 'h': e('spineW'),
             'tap': link('open', e(f"{turning} ? (item.more == true ? tab + '/more' : tab + '/back')"
                                   f" : tab + '/' + {place} + '/' + floor(box.h)"))},
        ]},
        # The genre, or the way the spine turns.
        {'type': 'icon', 'cx': e('index * step + spineW / 2'), 'cy': e('spineW * 0.62'),
         'size': e('spineW * 0.5'), 'icon': e('item.gi'), 'fill': e(f"{turning} ? '{ACCENT}' : item.fg"),
         'opacity': 0.85, 'visible': e('item.gi != ""')},
    ]


def drawing(items, origin, width, **extra):
    """A drawing as wide as its row of spines, which repeats one spine over the items."""
    return {'type': 'vector', 'width': width, **extra,
            'ops': [{'type': 'repeat', 'items': items, 'ops': spine(origin)}]}


def shelf():
    """The shelf over the whole width: one drawing of the whole row, from the letter that is on, in a
    scroll that stands under the item that is out."""
    return {
        'type': 'scroll', 'direction': 'horizontal', 'position': EVERYWHERE,
        'children': [drawing(e('list'), 'start', e('max(0, len(list) * step - 3)'))],
    }


def opened():
    """The item that is out, where its spine stood: up to the two spines before it, its cover, its
    tracks and controls, and the spines after it in a row that does not scroll. What does not fit
    of that row leaves the screen."""
    return {'type': 'stack', 'position': EVERYWHERE, 'visible': e('out'), 'children': [
        # The shelf stays under it, where it was scrolled to.
        {'type': 'box', 'position': EVERYWHERE, 'fill': c('stage')},
        {'type': 'row', 'position': EVERYWHERE, 'align': 'stretch', 'gap': 3, 'children': [
            drawing(e('slice(whole, max(0, ai - 2), ai)'), 'max(0, ai - 2)',
                    e('max(0, min(ai, 2) * step - 3)'), visible=e('ai > 0')),
            card(),
            details(),
            {'type': 'row', 'flex': 4, 'align': 'stretch', 'children': [
                drawing(e('slice(whole, ai + 1, ai + 41)'), 'ai + 1',
                         e('max(0, min(40, len(whole) - ai - 1) * step - 3)')),
            ]},
        ]},
    ]}


def tab(key, label):
    return {'type': 'box', 'radius': 999, 'padding': e('compact ? [5, 10] : [6, 12]'),
            'fill': e(f"tab == '{key}' ? chipOn : '{CLEAR}'"), 'tap': link('open', key),
            'child': {'type': 'text', 'text': label, 'size': e('compact ? 11 : 14'), 'spacing': 1.2,
                      'weight': e(f"tab == '{key}' ? 'semibold' : 'medium'"),
                      'color': e(f"tab == '{key}' ? ink : muted")}}


def tabs():
    return {'type': 'box', 'radius': 999, 'fill': c('chip'), 'border': c('chipOn'), 'padding': 4,
            'child': {'type': 'row', 'gap': 2, 'align': 'center',
                      'children': [tab('albums', 'ALBUMS'), tab('playlists', 'PLAYLISTS'), tab('radios', 'RADIO')]}}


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
    return {'type': 'box', 'height': e('max(inset, compact ? 52 : 60)'),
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
                'fill': ACCENT}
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
            'let': {'turning': e('item.more == true || item.back == true'),
                    'current': e('here && !(item.more == true || item.back == true)'
                                 ' && (item.uri == nowContent || item.title == nowTitle)')},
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
                     {'type': 'text', 'visible': e('!current && !turning'), 'width': 16, 'align': 'center',
                      'text': e('numbered ? item.ord : item.n'), 'size': size, 'color': c('faint')},
                     # The way the line turns.
                     {'type': 'icon', 'visible': e('turning'), 'size': size, 'color': ACCENT,
                      'icon': e("item.more == true ? 'mdi:chevron-right' : 'mdi:chevron-left'")},
                     bars(),
                     {'type': 'box', 'visible': e('current && !playing'), 'width': 22, 'height': 16,
                      'align': 'center', 'child': icon('mdi:pause', e('compact ? 15 : 18'), ACCENT)},
                     {'type': 'text', 'flex': 1, 'text': e('item.title'), 'size': size, 'max_lines': 1,
                      'weight': e("current ? 'semibold' : 'medium'"),
                      'color': e('turning ? muted : current ? ink : paper')},
                     {'type': 'text', 'visible': e('!turning'), 'width': 32, 'text': e('item.dur'), 'size': size,
                      'align': 'end', 'color': c('faint')},
                 ]}},
                {'type': 'box', 'height': 1, 'fill': c('line')},
            ]}


def tracks():
    """The tracks of the item that is out, a page of them in one scrolling column. Right after the page
    turned, only the first lines stand: a list shorter than the screen sits at its top."""
    size = e('compact ? 13 : 15')
    return {'type': 'scroll', 'direction': 'vertical', 'flex': 1, 'gap': e('compact ? 2 : 8'), 'children': [
        {'type': 'repeat', 'items': e('slice(lines, 0, 50)'), 'direction': 'column', 'template': track()},
        {'type': 'repeat', 'items': e('slice(lines, 50, 100)'), 'direction': 'column', 'template': track()},
        {'type': 'text', 'visible': e('data.album.loading == true'), 'text': 'Loading the tracks...',
         'size': size, 'color': c('muted')},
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
    on the band under the cover."""
    return {'type': 'row', 'visible': e("label != ''"), 'align': 'center', 'gap': 7, 'children': [
                {'type': 'box', 'width': 8, 'height': 8, 'radius': 999, 'fill': e('dot')},
                {'type': 'text', 'text': e("upper(label + (data.album.q != null ? '  \u00b7  ' + data.album.q : ''))"),
                 'size': e('roomy ? 12 : 10'), 'weight': 'medium', 'spacing': 1.2,
                 'color': e("data.album.fg ?? '#F4EFE6'"), 'max_lines': 1, 'flex': 1},
            ]}


def transport():
    """Previous, play or pause and next, in the middle of a row without a frame, on the band under the
    cover and in the item's colors. Shuffle stands at the right of the volume under it. Every touch
    tells the plugin. The controls are large where the item is tall enough for them."""
    return {'type': 'row', 'visible': e('hasPlayer'), 'align': 'center', 'gap': e('roomy ? 10 : 4'), 'children': [
        {'type': 'spacer'},
        button('mdi:skip-previous', e('roomy ? 34 : 20'), e("data.album.fg ?? '#F4EFE6'"), link('previous'), pad=2),
        button(e("playing ? 'mdi:pause' : 'mdi:play'"), e('roomy ? 52 : 28'), e("data.album.ac ?? '#F2603A'"),
               link('pause'), pad=2),
        button('mdi:skip-next', e('roomy ? 34 : 20'), e("data.album.fg ?? '#F4EFE6'"), link('next'), pad=2),
        {'type': 'spacer'},
    ]}


def volume():
    """The volume between its mute at the left and shuffle at its right, both the same size and the
    same way from the slider, under the playback controls. Every touch tells the plugin."""
    size = e('roomy ? 24 : 16')
    return {'type': 'row', 'visible': e('hasPlayer'), 'align': 'center', 'gap': e('roomy ? 8 : 4'), 'children': [
        button(e("silenced ? 'mdi:volume-off' : vol > 0.5 ? 'mdi:volume-high'"
                 " : vol > 0 ? 'mdi:volume-medium' : 'mdi:volume-low'"),
               size, e("data.album.fg ?? '#F4EFE6'"), link('mute'), pad=2),
        {'type': 'slider', 'flex': 1, 'min': 0, 'max': 1, 'step': 0.02,
         'height': e('roomy ? 28 : 20'), 'value': e('vol'), 'color': e("data.album.ac ?? '#F2603A'"),
         'track': 'rgba(0, 0, 0, .34)', 'on_change': link('volume', e('round(value * 100)'))},
        # Shuffle. With it on, the list shows the order the queue plays.
        button(e("shuffled ? 'mdi:shuffle' : 'mdi:shuffle-disabled'"), size,
               e("shuffled ? (data.album.ac ?? '#F2603A') : (data.album.fg ?? '#D8CCC0')"), link('shuffle'), pad=2),
    ]}


def card():
    """The item that is out, where its spine stood, as tall as the spines: its cover, and under it a
    band in the item's colors that says where it comes from and holds the controls. The item is
    unfolds from the width of the spine it came out of. A tap on the cover plays the item from the
    start. Without artwork there is the first letter in the item's colors."""
    return {'type': 'box', 'width': e('opening ? spineW : coverW'), 'animate': 450,
            'fill': e("data.album.bg ?? '#2A2019'"),
            'child': {'type': 'column', 'align': 'stretch', 'children': [
                {'type': 'stack', 'flex': 1, 'align': 'center', 'tap': link('play'), 'children': [
                    {'type': 'image', 'position': EVERYWHERE, 'visible': e('data.album.img != null'),
                     'src': e('data.album.img'), 'fit': 'cover'},
                    {'type': 'text', 'visible': e('data.album.img == null'),
                     'text': e("slice(upper(data.album.name ?? ''), 0, 1)"),
                     'size': e('coverW / 2.2'), 'weight': 'bold',
                     'color': e("data.album.fg ?? '#8C7462'")},
                ]},
                # The band comes with the tracks while the cover unfolds.
                {'type': 'box', 'height': e('bandH'), 'padding': e('roomy ? [10, 18] : [4, 10]'),
                 'opacity': e('opening ? 0 : 0.99'), 'animate': 350,
                 'child': {'type': 'column', 'align': 'stretch', 'gap': e('roomy ? 10 : 2'), 'children': [
                     badge(), transport(), volume(),
                 ]}},
            ]}}


def details():
    """The artist, the title, where the track is and the tracks of the item that is out, beside its
    cover. It fades in while the cover unfolds."""
    size = e('compact ? 12 : 15')
    return {'type': 'box', 'flex': 3, 'fill': c('panel'), 'padding': e('pad'),
            'opacity': e('opening ? 0 : 0.99'), 'animate': 350,
            'child': {'type': 'column', 'align': 'stretch', 'gap': e('compact ? 4 : 12'), 'children': [
                {'type': 'row', 'align': 'center', 'gap': 10, 'children': [
                    {'type': 'text', 'flex': 1, 'text': e("upper(data.album.meta ?? '')"),
                     'size': e('compact ? 11 : 13'), 'weight': 'medium',
                     'spacing': e('compact ? 1.2 : 2'), 'color': c('muted'), 'max_lines': 1},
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
                {'type': 'text', 'text': e("data.album.name ?? ''"), 'size': e('compact ? 20 : 40'),
                 'weight': 'bold', 'color': c('ink'), 'max_lines': 1},
                {'type': 'text', 'text': e("data.album.sub ?? ''"), 'size': e('compact ? 15 : 24'),
                 'weight': 'medium', 'color': ACCENT, 'max_lines': 1},
                # Where the track is, with the times on both sides. Drag to seek.
                {'type': 'row', 'visible': e('hasPlayer && here'), 'align': 'center', 'gap': 8,
                 'children': [
                     {'type': 'text', 'width': 32, 'text': e('elapsed'), 'size': size, 'color': c('faint')},
                     {'type': 'slider', 'flex': 1, 'min': 0, 'max': 1, 'step': 0.005, 'value': e('part'),
                      'height': e('compact ? 18 : 32'), 'color': ACCENT, 'track': c('chipOn'),
                      'on_change': link('seek', e('floor(value * total)'))},
                     {'type': 'text', 'width': 32, 'text': e('full'), 'size': size, 'align': 'end',
                      'color': c('faint')},
                 ]},
                chooser(),
                tracks(),
                {'type': 'text', 'visible': e('!hasPlayer'),
                 'text': 'Pick a player under Settings > Plugin Manager > Music Shelf.',
                 'size': size, 'color': c('muted'), 'max_lines': 2},
            ]}}


def readings():
    """What the view works out, for bug reports. Shown with the "Show readings" setting."""
    return {'type': 'column', 'visible': e('debug'), 'position': EVERYWHERE, 'gap': 0,
            'children': [
                {'type': 'box', 'height': e('inset + 6')},
                {'type': 'box', 'padding': [2, 6, 2, 14], 'fill': c('reading'),
                 'child': {'type': 'text', 'size': 10, 'color': c('live'), 'max_lines': 2,
                           'text': e("'layout ' + str(view.layout) + '  inset ' + str(view.headerInset)"
                                     " + '  start ' + str(start) + '  window ' + str(window)"
                                     " + '  list ' + str(len(list)) + '  shown ' + str(len(shown))"
                                     " + '  i ' + str(ai) + '  cover ' + str(coverW) + '  band ' + str(bandH)"
                                     " + '  here ' + str(here) + '  last ' + (data.library.last ?? '')"
                                     " + '  at ' + (data.library.at ?? '')")}},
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
            'spineW': e('compact ? 26 : 36'),
            # From one spine to the next, with the gap between them.
            'step': e('spineW + 3'),
            'pad': e('compact ? 10 : 16'),
            'hasPlayer': e("who != ''"),
            'tab': e("data.library.tab ?? 'albums'"),
            'letter': e("data.library.letter ?? ''"),
            'letters': e(f"data.library.letters ?? '{ALPHABET}'"),
            # The row on the shelf, and where it starts because of the letter that is on.
            'whole': e("tab == 'playlists' ? (data.library.playlists ?? [])"
                       " : (tab == 'radios' ? (data.library.radios ?? []) : (data.library.albums ?? []))"),
            'start': e('data.library.start ?? 0'),
            'window': e('data.library.window ?? 1'),
            'list': e('slice(whole, start, window == 0 ? start + 4 : len(whole))'),
            'ready': e('data.library != null && data.library.error == null && len(whole) > 0'),
            'notice': e("data.library == null || data.library.loading ? 'Loading your music from Music Assistant...'"
                        " : (data.library.error != null ? data.library.error"
                        " : (tab == 'playlists' ? 'No playlists in your Music Assistant library yet.'"
                        " : (tab == 'radios' ? 'No radio stations in your Music Assistant library yet.'"
                        " : 'No albums in your Music Assistant library yet.')))"),
            # The item that is out: its place in the row, and how far its cover has unfolded.
            'out': e('data.album != null'),
            'ai': e('data.album != null && data.album.i != null ? data.album.i : 0'),
            'opening': e('data.album != null && data.album.opening == true'),
            # The item that is out is as tall as the shelf. The spine said how tall that is when it
            # was tapped; without that, and on a screen taller than it is wide enough for, a guess.
            'tall': e("min(data.album != null && data.album.h > 0 ? data.album.h : (compact ? 280 : 520),"
                      " compact ? 440 : 640)"),
            # The band under the cover holds three rows: where the item comes from, the playback
            # controls and the volume. It is three tenths of the item where that is room for them,
            # and what they take where it is not: on a tall shelf stand the large controls, which
            # take more than three tenths of it. The cover is what is left, a little wider than tall,
            # as the room beside the spines allows.
            # The controls in the band are large where the item is tall enough for them: from 344,
            # which is twice what they take. On a shorter shelf they are the small ones, whatever
            # the screen's class says.
            'roomy': e('!compact && tall >= 344'),
            'bandH': e('clamp(max(round(tall * 0.3), roomy ? 172 : 82), 0, round(tall * 0.5))'),
            'coverW': e('round((tall - bandH) * 1.116)'),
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
                      " || " + who + "media_channel') == data.album.name)"),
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
        },
        'children': [
            {'type': 'box', 'position': EVERYWHERE, 'fill': c('stage')},
            {'type': 'column', 'position': EVERYWHERE, 'gap': 0, 'children': [
                top(),
                {'type': 'stack', 'flex': 1, 'visible': e('ready'), 'children': [shelf(), opened()]},
                {'type': 'box', 'flex': 1, 'visible': e('!ready'), 'align': 'center',
                 'child': {'type': 'text', 'text': e('notice'), 'size': e('compact ? 15 : 18'), 'color': c('muted'),
                           'align': 'center', 'max_lines': 4}},
                {'type': 'box', 'height': 8, 'fill': c('board')},
                {'type': 'box', 'height': 2, 'fill': c('edge')},
                index(),
            ]},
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
