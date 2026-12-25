// Reads a view template with the app's own expression engine and works every expression out with
// sample data, the way the view draws it: a shelf without an item that is out, and one with.
// Run from the app's folder: dart tool/ms_check.dart <template.json>
import 'dart:convert';
import 'dart:io';
import 'dart:math' as math;

import '../lib/ui/native_dashboard/template_expr.dart';

const basics = {
  'round', 'floor', 'ceil', 'abs', 'min', 'max', 'clamp', 'sin', 'sqrt', 'pow', 'num', 'str',
  'lower', 'upper', 'len', 'contains', 'slice', 'join', 'filter', 'fixed', 'pad', 'encode',
  'map', 'count', 'any', 'all', 'find', 'sum',
};

/// What the view reads: names, the three functions the app adds, and the expressions that fail.
class Scope implements TemplateScope, TemplateFailures {
  final Map<String, Object?> names;
  final List<String> problems;
  final Map<String, Object?> attributes;
  final String playerState;
  Scope(this.names, this.problems, this.attributes, this.playerState);

  @override
  Object? name(String name) => names[name];

  @override
  Object? call(String fn, List<Object?> args) {
    if (fn == 'state') return playerState;
    if (fn == 'attr') return attributes['${args[0]}.${args[1]}'];
    if (fn == 'name') return 'Kitchen';
    if (fn == 'alpha') {
      // A color made see-through, as the app does; here as the text a color is written as.
      final color = '${args[0]}'.replaceFirst('#', '');
      final a = args.length > 1 ? (args[1] as num).toDouble() : 1;
      if (color.length != 6) return args[0];
      return 'rgba(${int.parse(color.substring(0, 2), radix: 16)}, ${int.parse(color.substring(2, 4), radix: 16)}, '
          '${int.parse(color.substring(4, 6), radix: 16)}, $a)';
    }
    if (!basics.contains(fn)) {
      problems.add('no function $fn');
      return null;
    }
    return basicTemplateFunction(fn, args);
  }

  @override
  void failed(String expression, String error) =>
      problems.add('$error  in  ${expression.length > 160 ? '${expression.substring(0, 160)}...' : expression}');

  Scope with_(Map<String, Object?> more) => Scope({...names, ...more}, problems, attributes, playerState);
}

int expressions = 0;
final Map<String, Object?> seen = {};

Object? value(Object? raw, Scope scope, String where) {
  if (raw is String && raw.startsWith('=')) {
    expressions++;
    final out = TemplateValue(raw).of(scope);
    seen[where] = out;
    return out;
  }
  if (raw is Map) {
    final out = <String, Object?>{};
    raw.forEach((key, v) => out['$key'] = value(v, scope, '$where.$key'));
    return out;
  }
  if (raw is List) {
    return [for (var i = 0; i < raw.length; i++) value(raw[i], scope, '$where[$i]')];
  }
  return raw;
}

/// One block of the template, as the view builds it: its `let` first, then everything in it.
void walk(Map node, Scope scope, String where) {
  var s = scope;
  final let = node['let'];
  if (let is Map) {
    s = scope.with_({});
    let.forEach((key, raw) => s.names['$key'] = value(raw, s, '$where.let.$key'));
  }
  if (node['type'] == 'vector') {
    final wide = node['width'] == 22;
    s = s.with_({'box': {'w': wide ? 22 : s.names['spineW'], 'h': wide ? 16 : 272}});
  }
  for (final key in node.keys) {
    if (key == 'let' || key == 'template') continue;
    final raw = node[key];
    if (key == 'items' && node['template'] is Map) {
      final items = value(raw, s, '$where.items');
      final template = node['template'] as Map;
      if (items is List) {
        for (var i = 0; i < math.min(items.length, 4); i++) {
          walk(template, s.with_({'item': items[i], 'index': i}), '$where.items[$i]');
        }
      }
      continue;
    }
    if (key == 'ops' && raw is List) {
      ops(raw, s, '$where.ops');
      continue;
    }
    if (key == 'channels' && raw is Map) {
      raw.forEach((name, spec) => value(spec, s, '$where.channels.$name'));
      continue;
    }
    if (raw is Map) {
      walk(raw, s, '$where.$key');
    } else if (raw is List) {
      for (var i = 0; i < raw.length; i++) {
        final entry = raw[i];
        if (entry is Map) {
          walk(entry, s, '$where.$key[$i]');
        } else {
          value(entry, s, '$where.$key[$i]');
        }
      }
    } else {
      value(raw, s, '$where.$key');
    }
  }
}

/// The drawing of a vector: its operations, with those of a group and of a repeat inside. A repeat
/// names its item as the app does: by "as", or item.
void ops(List list, Scope scope, String where) {
  for (var i = 0; i < list.length; i++) {
    final op = list[i];
    if (op is! Map) continue;
    final type = op['type'];
    if (type == 'repeat') {
      final items = value(op['items'], scope, '$where[$i].items');
      final inner = op['ops'];
      if (items is List && inner is List) {
        for (var n = 0; n < math.min(items.length, 4); n++) {
          ops(inner, scope.with_({'${op['as'] ?? 'item'}': items[n], 'index': n}), '$where[$i].items[$n]');
        }
      }
      continue;
    }
    for (final key in op.keys) {
      if (key == 'ops' && op[key] is List) {
        ops(op[key] as List, scope, '$where[$i].ops');
      } else {
        value(op[key], scope, '$where[$i].$key');
      }
    }
  }
}

Map<String, Object?> item(int i) => {
      'uri': 'library://album/$i',
      'name': i == 1 ? 'A Very Long Album Title That Does Not Fit On A Spine At All' : 'Album $i',
      'sub': i == 1 ? 'Someone With A Long Name And A Band Behind Him' : 'Artist $i',
      'bg': '#23324D', 'fg': '#F4EFE6', 'ac': '#F2A93B',
      'img': i == 3 ? null : 'http://192.168.1.10:8095/imageproxy/front$i?size=512&fmt=jpg',
      'id': '$i', 'p': 'library', 'gi': i == 2 ? '' : 'mdi:guitar-electric',
      'sv': i == 4 ? ['#5FD068', '#8CCBFF', '#B8B2AA'] : ['#8CCBFF'],
    };

/// The spine that is no item: the last of a page turns to the next, the first to the one before.
Map<String, Object> turning(bool more) => {
      if (more) 'more': true else 'back': true,
      'uri': more ? 'shelf://more' : 'shelf://back',
      'name': more ? 'More albums' : 'Previous albums', 'sub': '',
      'gi': more ? 'mdi:chevron-right' : 'mdi:chevron-left', 'sv': <Object?>[],
    };

/// The line of the track list that is no track.
Map<String, Object> line(bool more) => {
      if (more) 'more': true else 'back': true,
      'uri': more ? 'shelf://more' : 'shelf://back',
      'title': more ? 'More tracks' : 'Previous tracks', 'dur': '',
    };

/// The tracks of a page, with the lines that turn where another page is.
List<Object?> tracks({bool pages = false}) => [
      if (pages) line(false),
      for (var t = 1; t <= 3; t++) {'n': t, 'title': 'Track $t', 'dur': '3:0$t', 'uri': 'library://track/$t'},
      if (pages) line(true),
    ];

Map<String, Object> album(int i,
        {bool opening = false, int? height = 272, bool pages = false, String tab = 'albums', String? name,
        bool own = true}) => {
      // A playlist is in the library itself, or one of a service's, which has a cover.
      'uri': tab == 'playlists' ? 'library://playlist/$i' : 'library://album/$i',
      if (tab == 'playlists' && !own) 'official': true,
      'name': name ?? 'Album $i', 'sub': 'Artist $i',
      'img': 'http://192.168.1.10:8095/imageproxy/front$i?size=512&fmt=jpg',
      'bg': '#23324D', 'fg': '#F4EFE6', 'ac': '#F2A93B', 'id': '$i', 'p': 'library', 'year': 1999,
      'sv': ['#8CCBFF'], 'tab': tab, 'i': i, if (height != null) 'h': height,
      // A playlist's tape: how long it is, and the tracks before the one that plays.
      if (tab == 'playlists') 'length': 3000, if (tab == 'playlists') 'before': 1500,
      if (opening) 'opening': true, 'loading': false, 'meta': '1999 · 12 tracks · 40 min',
      'tracks': tracks(pages: pages),
      'badge': 'Music Assistant', 'q': 'FLAC 24/96',
      // The tracks in the order of the queue, as the plugin sends them beside the order of the item.
      'qorder': [
        {'n': 2, 'ord': 1, 'title': 'Track 2', 'dur': '3:02', 'uri': 'library://track/2'},
        {'n': 1, 'ord': 2, 'title': 'Track 1', 'dur': '3:01', 'uri': 'library://track/1'},
      ],
    };

/// One drawing of the stage. data is what the plugin published, layout "short" or "medium". On a
/// card there is no header of Kiosk Satellite: the view is only a name, the settings are the card's,
/// and the dashboard's row height says whether the screen is short.
void draw(Map template, Map<String, Object?> data, String layout, String playerState,
    {bool shuffled = false, int inset = 60, bool card = false, bool bare = false, String? plays}) {
  if (card) {
    // A card gets the settings of the dashboard, not of the plugin: the plugin tells the player along.
    final library = data['library'];
    if (library is Map) data = {...data, 'library': {...library, 'player': 'media_player.kitchen', 'debug': true}};
  }
  final entity = 'media_player.kitchen';
  final attributes = {
    '$entity.volume_level': 0.45,
    '$entity.is_volume_muted': false,
    '$entity.shuffle': shuffled,
    '$entity.media_title': 'Track 2',
    '$entity.media_content_id': 'library://track/2',
    '$entity.media_album_name': 'Album 7',
    '$entity.media_playlist': plays ?? '',
    '$entity.media_channel': '',
    '$entity.media_position': 83,
    '$entity.media_duration': 200,
  };
  final problems = <String>[];
  final scope = Scope({
    // A card's view is a name, or nothing at all when the dashboard has none.
    'view': card
        ? (bare ? null : {'path': 'music', 'title': 'Music'})
        : {'layout': layout, 'headerInset': inset},
    'size': {'row': layout == 'short' ? 48 : 56, 'title': 16.5, 'gap': 6},
    'config': card ? {} : {'player': entity, 'debug': false},
    'data': data,
    'anim': {
      'a': 5.0, 'b': 9.0, 'c': 12.0,
      // The channels of the cassette: where the tape stands and how far each reel has turned.
      'tape': 0.62, 'slow_left': 40.0, 'fast_left': 10.0, 'fast_right': 20.0, 'slow_right': 30.0,
    },
    'value': 0.5,
  }, problems, attributes, playerState);
  walk(template, scope, layout);
  final failed = problems.toSet();
  final out = data['album'], lib = data['library'];
  final item = out is Map ? 'item ${out['i']}' : 'shelf';
  final opening = out is Map && out['opening'] == true ? ' opening' : '';
  final tab = lib is Map ? '${lib['tab']}' : '-';
  final window = lib is Map ? '${lib['window']}' : '-';
  stdout.writeln('$item$opening'
      ' ${card ? 'as a card' : 'as a view'} in $layout, player $playerState, tab $tab, window $window: '
      '${failed.isEmpty ? 'all worked out' : failed.join(' | ')}');
}

Map<String, Object?> library({String tab = 'albums', int window = 1, int start = 0, bool pages = false,
    List<Object?>? rows, int rowsLong = 9, bool menu = false}) => {
      // A page with a spine that turns at each end, as every page but the first and the last has.
      'albums': [
        if (pages) turning(false),
        for (var i = 0; i < (pages ? 2 : 9); i++) item(i),
        if (pages) turning(true),
      ],
      'playlists': [for (var i = 0; i < 3; i++) {...item(i), 'name': 'Playlist $i', 'sub': 'Nova', 'gi': 'mdi:cassette'}],
      'radios': <Object?>[],
      'tab': tab, 'letter': '', 'start': start, 'window': window, 'letters': 'ABCDEFGHIJ',
      'loading': false, 'last': 'open [albums, 7, 272]',
      // The rows that have content, each with its name on the switch, and whether their list is open.
      'rows': rows ?? [
        ['albums', 'ALBUMS'],
        ['playlists', 'PLAYLISTS'],
      ],
      // How many letters the longest of their names has, and whether their list is open.
      'rowsLong': rowsLong,
      'menu': menu,
    };

void main(List<String> args) {
  final template = jsonDecode(File(args[0]).readAsStringSync()) as Map<String, dynamic>;
  for (final layout in ['short', 'medium']) {
    draw(template, {'library': library()}, layout, 'idle');
    draw(template, {'library': library(window: 0)}, layout, 'playing');
    draw(template, {'library': library(), 'album': album(0, opening: true, height: null)}, layout, 'idle');
    draw(template, {'library': library(), 'album': album(0)}, layout, 'playing');
    draw(template, {'library': library(), 'album': album(1)}, layout, 'paused');
    draw(template, {'library': library(), 'album': album(7, opening: true)}, layout, 'playing', shuffled: true);
    draw(template, {'library': library(), 'album': album(7)}, layout, 'playing', shuffled: true);
    draw(template, {'library': library(start: 4), 'album': album(8)}, layout, 'playing');
    draw(template, {'library': library(tab: 'playlists'), 'album': album(1)}, layout, 'playing');
    // A playlist that is out is a cassette: playing, paused, just pulled out, and with no length known.
    draw(template, {'library': library(tab: 'playlists'), 'album': album(1, tab: 'playlists', name: 'Playlist 1')}, layout,
        'playing', plays: 'Playlist 1');
    draw(template, {'library': library(tab: 'playlists'), 'album': album(1, tab: 'playlists', name: 'Playlist 1')}, layout,
        'paused', plays: 'Playlist 1');
    draw(template, {'library': library(tab: 'playlists'), 'album': album(1, tab: 'playlists', name: 'Playlist 1')}, layout,
        'playing', plays: 'Playlist 1', shuffled: true);
    draw(template, {'library': library(tab: 'playlists'), 'album': album(1, tab: 'playlists', name: 'A Very Long Name Of A Playlist', opening: true)}, layout,
        'idle');
    draw(template, {'library': library(tab: 'playlists'), 'album': album(1, tab: 'playlists', name: 'Playlist 1')}, layout,
        'idle');
    draw(template, {'library': library(tab: 'playlists'), 'album': album(1, tab: 'playlists', name: 'London Grammar', own: false)},
        layout, 'playing', plays: 'London Grammar');
    // The entity of a player does not name a playlist on every Music Assistant: the plugin says then
    // whether it plays, and the entity names the track with the instance of its provider.
    draw(template, {'library': library(tab: 'playlists'), 'album': {...album(1, tab: 'playlists', name: 'Playlist 1'), 'plays': true}},
        layout, 'playing');
    draw(template, {'library': library(tab: 'playlists'), 'album': {...album(1, tab: 'playlists', name: 'Playlist 1'), 'plays': false}},
        layout, 'idle');
    draw(template, {'library': library(tab: 'radios')}, layout, 'idle');
    // A page between others, and a track list between other pages.
    draw(template, {'library': library(pages: true, start: 1)}, layout, 'idle');
    draw(template, {'library': library(pages: true)}, layout, 'playing');
    draw(template, {'library': library(), 'album': album(4, pages: true)}, layout, 'playing');
    draw(template, {'library': library(), 'album': album(7, pages: true)}, layout, 'playing', shuffled: true);
    draw(template, {'library': library(), 'album': album(7, pages: true, opening: true)}, layout, 'paused', shuffled: true);
  }
  draw(template, {'library': null, 'album': null}, 'short', 'idle');
  draw(template, {'library': {'loading': true}, 'album': null}, 'short', 'idle');
  draw(template, {'library': {...library(), 'error': 'Music Assistant did not answer.'}}, 'short', 'idle');
  draw(template, {'library': library(), 'album': album(2, height: 640)}, 'medium', 'playing', inset: 64);
  draw(template, {'library': library(), 'album': album(2)}, 'medium', 'idle', inset: 64);

  // The switch of the rows: too wide for a narrow screen, with its list open and closed; open on a
  // card; and a library with one row, where nothing of the switch stands.
  final wide = [
    ['albums', 'ALBUMS'],
    ['playlists', 'PLAYLISTS'],
    ['podcasts', 'PODCASTS'],
    ['radios', 'RADIO'],
  ];
  draw(template, {'library': library(rows: wide)}, 'narrow', 'idle');
  draw(template, {'library': library(rows: wide, menu: true)}, 'narrow', 'idle');
  draw(template, {'library': library(rows: wide, menu: true)}, 'medium', 'idle', card: true);
  draw(template, {'library': library(rows: [], menu: true)}, 'short', 'idle');

  // The same as a card on a native dashboard: no header, the player from the data.
  for (final layout in ['short', 'medium']) {
    draw(template, {'library': library()}, layout, 'idle', card: true);
    draw(template, {'library': library(), 'album': album(0, opening: true)}, layout, 'playing', card: true);
    draw(template, {'library': library(), 'album': album(1)}, layout, 'playing', card: true);
    draw(template, {'library': library(), 'album': album(7)}, layout, 'paused', card: true, shuffled: true);
    draw(template, {'library': library(tab: 'playlists'), 'album': album(1)}, layout, 'playing', card: true);
    draw(template, {'library': library(tab: 'playlists'), 'album': album(1, tab: 'playlists', name: 'Playlist 1')}, layout,
        'playing', card: true, plays: 'Playlist 1');
  }
  draw(template, {'library': null, 'album': null}, 'short', 'idle', card: true);
  for (final layout in ['short', 'medium']) {
    draw(template, {'library': library()}, layout, 'idle', card: true, bare: true);
    draw(template, {'library': library(), 'album': album(4)}, layout, 'playing', card: true, bare: true);
  }

  // Last, so that their values are the ones read off below: a page with a spine that turns at each
  // end, and a track list with its lines, once in the order of the item and once in that of the queue.
  draw(template, {'library': library(pages: true, start: 1), 'album': album(0, pages: true)}, 'medium', 'playing');
  draw(template, {'library': library(pages: true, start: 1), 'album': album(7, pages: true)}, 'medium', 'playing', shuffled: true);

  // A few values as the view works them out, to read.
  stdout.writeln('$expressions expressions worked out.');
  for (final where in seen.keys) {
    if (where.endsWith('.coverW') || where.endsWith('.cassetteW') || where.endsWith('.side') || where.endsWith('.tapeLen')
        || where.endsWith('.face') || where.endsWith('.soft') || where.endsWith('.rowsWide') || where.endsWith('.drop')
        || where.endsWith('.tabLabel') || where.contains('.text')
        || where.contains('.navigation_path')) {
      final out = seen[where];
      var shown = seen[where];
      if (shown is Map) shown = shown['navigation_path'] ?? shown['text'];
      stdout.writeln('  $where = $shown');
    }
  }
  final refused = seen.entries.where((e) => e.value == null && e.key.endsWith('navigation_path'));
  exit(refused.isEmpty ? 0 : 1);
}
