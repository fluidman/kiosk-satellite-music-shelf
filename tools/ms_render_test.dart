// Draws the drawings of a Music Shelf template with the app's own vector widget and writes each as
// a PNG, on the stage of the look that is on, in the dark look and in the light one, to look at a
// change without a device. Only drawings are drawn here, not the blocks around them: the shelf, the
// spines beside the item that is out, and the letter index.
// Run from the app's folder, with MS_TEMPLATE the template to draw and MS_OUT the folder the images
// go to: MS_TEMPLATE=<plugin>/assets/cards/music-shelf.json MS_OUT=<some folder> flutter test test/ms_render_test.dart
import 'dart:convert';
import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kiosk_satellite/ui/native_dashboard/template_expr.dart';
import 'package:kiosk_satellite/ui/native_dashboard/vector_view.dart';

const basics = {
  'round', 'floor', 'ceil', 'abs', 'min', 'max', 'clamp', 'sin', 'sqrt', 'pow', 'num', 'str',
  'lower', 'upper', 'len', 'contains', 'slice', 'join', 'filter', 'fixed', 'pad', 'encode',
  'map', 'count', 'any', 'all', 'find', 'sum',
};

/// What a drawing reads: names, the three functions the app adds, and the expressions that fail.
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
      final color = '${args[0]}'.replaceFirst('#', '');
      final a = args.length > 1 ? (args[1] as num).toDouble() : 1;
      if (color.length != 6) return args[0];
      String part(int from) => int.parse(color.substring(from, from + 2), radix: 16).toString();
      return 'rgba(${part(0)}, ${part(2)}, ${part(4)}, $a)';
    }
    if (!basics.contains(fn)) return null; // such as `color` for a skin color, which a drawing has none of
    return basicTemplateFunction(fn, args);
  }

  @override
  void failed(String expression, String error) =>
      problems.add('$error  in  ${expression.length > 160 ? '${expression.substring(0, 160)}...' : expression}');

  Scope with_(Map<String, Object?> more) => Scope({...names, ...more}, problems, attributes, playerState);
}

Map<String, Object?> item(int i) => {
      'uri': 'library://album/$i',
      'name': i == 1 ? 'A Very Long Album Title That Does Not Fit On A Spine At All' : 'Album $i',
      'sub': i == 1 ? 'Someone With A Long Name And A Band Behind Him' : 'Artist $i',
      'bg': ['#23324D', '#4A2B2B', '#2B4A33', '#3B2F4A', '#5A4630', '#2A3A4A', '#5B2B3A', '#2F4A4A'][i % 8],
      'fg': '#F4EFE6', 'ac': '#F2A93B',
      'img': 'http://192.168.1.10:8095/imageproxy/front$i?size=512&fmt=jpg',
      'id': '$i', 'p': 'library', 'gi': i == 2 ? '' : 'mdi:guitar-electric',
      'sv': i == 4 ? ['#5FD068', '#8CCBFF', '#B8B2AA'] : ['#8CCBFF'],
    };

/// The spine that is no item: the last of a page turns to the next, the first to the one before.
Map<String, Object?> turning(bool more) => {
      if (more) 'more': true else 'back': true,
      'uri': more ? 'shelf://more' : 'shelf://back',
      'name': more ? 'More albums' : 'Previous albums', 'sub': '',
      'gi': more ? 'mdi:chevron-right' : 'mdi:chevron-left', 'sv': <Object?>[],
    };

/// The shelf's data. With pages, a spine that turns stands at each end of the row, as on every page but the first and the last.
Map<String, Object?> library({String tab = 'albums', int window = 1, int start = 0, String look = 'Dark', bool pages = false, int count = 30}) => {
      'albums': [
        if (pages) turning(false),
        for (var i = 0; i < count; i++) item(i),
        if (pages) turning(true),
      ],
      'playlists': [for (var i = 0; i < 5; i++) {...item(i), 'name': 'Playlist $i', 'sub': 'Nova', 'gi': 'mdi:cassette'}],
      'radios': <Object?>[],
      'tab': tab, 'letter': 'C', 'start': start, 'window': window, 'letters': 'ABCDEFGHIJ',
      'loading': false, 'last': 'open [albums, 7, 272]',
      'player': 'media_player.kitchen', 'debug': false, 'look': look,
    };

/// The item that is out. The lines that are no track stand where another page of the list is, and
/// the tracks come once more in the order of the queue, as the plugin sends them. A playlist brings
/// the length of its tape and the tracks before the one that plays.
Map<String, Object?> album(int i, {bool playlist = false}) => {
      'uri': playlist ? 'library://playlist/$i' : 'library://album/$i', 'name': playlist ? 'Chill Out' : 'Album $i',
      'sub': 'Artist $i',
      'img': 'http://192.168.1.10:8095/imageproxy/front$i?size=512&fmt=jpg',
      'bg': '#23324D', 'fg': '#F4EFE6', 'ac': '#F2A93B', 'id': '$i', 'p': 'library', 'year': 1999,
      'sv': ['#8CCBFF'], 'tab': 'albums', 'i': i, 'h': 272, 'opening': false, 'loading': false,
      'meta': '1999 · 12 tracks · 40 min',
      'tracks': [
        {'back': true, 'uri': 'shelf://back', 'title': 'Previous tracks', 'dur': ''},
        for (var t = 1; t <= 3; t++) {'n': t, 'title': 'Track $t', 'dur': '3:0$t', 'uri': 'library://track/$t'},
        {'more': true, 'uri': 'shelf://more', 'title': 'More tracks', 'dur': ''},
      ],
      'badge': 'Music Assistant', 'q': 'FLAC 24/96', if (playlist) 'tab': 'playlists',
      if (playlist) 'length': 3000, if (playlist) 'before': 1500,
      'qorder': [
        {'n': 2, 'ord': 1, 'title': 'Track 2', 'dur': '3:02', 'uri': 'library://track/2'},
        {'n': 1, 'ord': 2, 'title': 'Track 1', 'dur': '3:01', 'uri': 'library://track/1'},
      ],
    };

/// The names the template works out at its root, as the view does, in their order.
Scope rooted(Map root, Map<String, Object?> data, {bool compact = true, bool playlist = false}) {
  final problems = <String>[];
  final entity = 'media_player.kitchen';
  var scope = Scope({
    'view': {'path': 'music', 'title': 'Music'},
    'size': {'row': compact ? 48 : 56},
    'config': {},
    'skin': {'dark': true},
    'data': data,
  }, problems, {
    '$entity.volume_level': 0.45,
    '$entity.is_volume_muted': false,
    '$entity.shuffle': false,
    '$entity.media_title': 'Track 2',
    '$entity.media_content_id': 'library://track/2',
    '$entity.media_album_name': playlist ? '' : 'Album 7',
    '$entity.media_playlist': playlist ? 'Chill Out' : '',
    '$entity.media_channel': '',
    '$entity.media_position': 83,
    '$entity.media_duration': 200,
  }, playlist ? 'playing' : 'idle');
  final let = root['let'] as Map;
  let.forEach((key, raw) {
    scope = scope.with_({'$key': raw is String && raw.startsWith('=') ? TemplateValue(raw).of(scope) : raw});
  });
  return scope;
}

/// The stage of the look that is on, as the template names it at its root.
Color stageOf(Scope scope) {
  final name = scope.names['stage'];
  final code = name is String && name.startsWith('#') ? name : '#120D0A';
  return Color(int.parse(code.replaceFirst('#', '0xFF')));
}

/// One drawing, as large as it is on the shelf, written as a PNG in the folder.
Future<void> draw(WidgetTester tester, List<(Map, double)> drawings, double height, String name, String folder) async {
  final key = GlobalKey();
  final width = drawings.fold(0.0, (sum, d) => sum + d.$2 + 6);
  await tester.binding.setSurfaceSize(Size(width + 32, height + 32));
  await tester.pumpWidget(MaterialApp(
    home: Center(
      child: RepaintBoundary(
        key: key,
        child: ColoredBox(
          color: stageOf(drawings.first.$1['scope'] as Scope),
          child: SizedBox(
            width: width,
            height: height,
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                for (final (block, w) in drawings)
                  SizedBox(width: w, child: VectorView(block: block, scope: block['scope'] as Scope, run: (action) {}, fontFamily: 'Inter')),
              ],
            ),
          ),
        ),
      ),
    ),
  ));
  // The paths of the icons arrive from the app's assets, and the drawing asks to be drawn again then.
  for (var i = 0; i < 12; i++) {
    await tester.runAsync(() => Future<void>.delayed(const Duration(milliseconds: 60)));
    await tester.pump();
  }
  await tester.runAsync(() async {
    final boundary = key.currentContext!.findRenderObject() as RenderRepaintBoundary;
    final image = await boundary.toImage(pixelRatio: 2);
    final bytes = await image.toByteData(format: ui.ImageByteFormat.png);
    File('$folder/$name.png').writeAsBytesSync(bytes!.buffer.asUint8List());
  });
}

void main() {
  final templateFile = Platform.environment['MS_TEMPLATE'];
  final out = Platform.environment['MS_OUT'];
  setUpAll(() async {
    final font = FontLoader('Inter')..addFont(rootBundle.load('assets/fonts/Inter.ttf'));
    await font.load();
  });

  testWidgets('shelf, spines beside the item that is out, letter index', (tester) async {
    if (templateFile == null || out == null) {
      fail('Name the template in MS_TEMPLATE and the folder for the images in MS_OUT.');
    }
    Directory(out).createSync(recursive: true);
    final root = jsonDecode(File(templateFile).readAsStringSync()) as Map<String, dynamic>;
    final main = root['children'][1] as Map;
    final shelfStack = main['children'][1] as Map;
    final shelf = ((shelfStack['children'][0] as Map)['children'][0] as Map);
    final row = ((shelfStack['children'][1] as Map)['children'][1] as Map);
    final before = row['children'][0] as Map;
    // The row of the item that is out: the spines before it, its own spine beside its cassette,
    // the cover, the cassette, the details, and the spines after it.
    final after = (((row['children'][5] as Map)['children'][0] as Map));
    final cassette = (row['children'][3] as Map);
    final own = (row['children'][1] as Map);
    // Beside a cassette stand up to three more cassettes.
    final later = (row['children'][6] as Map);
    // The index is the first part of the bar under the shelf. In a view refresh and the player
    // stand at its right, so it is drawn as wide as it is there on a short screen.
    final index = (((main['children'][5] as Map)['child'] as Map)['children'][0]) as Map;

    final problems = <String>{};
    // Both looks: the dark one and the light one. Album 7 is what the player plays, so its spine
    // wears the accent.
    for (final look in ['Dark', 'Light']) {
      final closed = rooted(root, {'library': library(look: look)});
      shelf['scope'] = closed;
      await draw(tester, [(shelf, 788)], 280, 'shelf-$look', out);

      // A page with a spine that turns at each end: a short one, so both stand in the picture. Once
      // from its start, where the spine that turns back stands, and once as the row starts past it.
      final ends = rooted(root, {'library': library(look: look, pages: true, count: 3)});
      shelf['scope'] = ends;
      await draw(tester, [(shelf, 200)], 280, 'page-ends-$look', out);
      final turned = rooted(root, {'library': library(look: look, pages: true, count: 3, start: 1)});
      shelf['scope'] = turned;
      await draw(tester, [(shelf, 200)], 280, 'page-turned-$look', out);
      problems.addAll(ends.problems);
      problems.addAll(turned.problems);

      final opened = rooted(root, {'library': library(look: look), 'album': album(7)});
      before['scope'] = opened;
      after['scope'] = opened;
      final step = (opened.names['step'] as num).toDouble();
      await draw(tester, [(before, 2 * step - 3), (after, 788 - 2 * step + 3 - 6)], 280, 'neighbours-$look', out);

      index['scope'] = closed;
      await draw(tester, [(index, 636)], 44, 'index-$look', out);

      // A playlist that is out is a cassette: beside its own spine, with up to three more after its
      // tracks. One of the library's own, and one from a service, whose cover stands in its label,
      // where the lines start beside it.
      for (final (kind, tape) in [
        ('own', rooted(root, {'library': library(tab: 'playlists', look: look), 'album': album(1, playlist: true)},
            playlist: true)),
        ('service', rooted(root, {
            'library': library(tab: 'playlists', look: look),
            'album': {...album(1, playlist: true), 'uri': 'spotify://playlist/1', 'name': 'This Is London Grammar'},
          }, playlist: true)),
      ]) {
        before['scope'] = tape;
        after['scope'] = tape;
        // The cassette is a box around a column: a stack stands in the column's middle, with the
        // drawing in it.
        final stack = ((cassette['child'] as Map)['children'][1] as Map);
        final drawing = (stack['children'][0] as Map);
        // The names the stack and the drawing work out for themselves, as the app does before it
        // builds a block.
        var inside = tape;
        for (final block in [stack, drawing]) {
          (block['let'] as Map).forEach((key, raw) {
            inside = inside.with_(
                {'$key': raw is String && raw.startsWith('=') ? TemplateValue(raw).of(inside) : raw});
          });
        }
        drawing['scope'] = inside;
        own['scope'] = tape;
        later['scope'] = tape;
        final wide = (tape.names['cassetteW'] as num).toDouble();
        final spine = (tape.names['spineW'] as num).toDouble();
        await draw(tester, [(own, spine), (drawing, wide), (later, 3 * step - 3)], 280, 'cassette-$kind-$look', out);
        problems.addAll(tape.problems);
      }

      problems.addAll(closed.problems);
      problems.addAll(opened.problems);
    }
    if (problems.isNotEmpty) {
      stdout.writeln(problems.take(20).join('\n'));
    }
    expect(problems, isEmpty);
  });
}
