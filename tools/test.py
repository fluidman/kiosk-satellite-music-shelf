#!/usr/bin/env python3
"""Check the Music Shelf package without a device.

Changed for Music Shelf from the test script of the Kiosk Satellite plugin template (Apache-2.0):
it also checks the card template, and it says what it checked. The rules of the app for a manifest
and a package are checked by Community Plugins, whose check is part of the plugin SDK and not of
this repository. So a package built here is checked against this tree instead.
"""
import io
import json
import os
import re
import subprocess
import sys
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(Path(__file__).resolve().parent))
from android_sdk import android_platform
from plugin_assets import asset_files
from plugin_manifest import build_manifest
import stage  # writes the view's template

sys.stdout.reconfigure(line_buffering=True)  # our lines first, then what the tools print

manifest = json.loads((ROOT / 'kiosk-satellite-plugin.json').read_text(encoding='utf-8'))
build_manifest(ROOT / 'kiosk-satellite-plugin.json')  # the version, as the build reads it
asset_files(ROOT)  # the asset paths, as the build packs them
print('The manifest and the asset paths are as the build takes them')

entry = manifest.get('entryClass')
if entry:
    source = ROOT / 'src' / (entry.replace('.', '/') + '.java')
    if not source.is_file():
        raise SystemExit(f'Missing source of {entry}: {source.relative_to(ROOT)}')
    # The build compiles the plugin against the SDK and the Android platform. Do the same here,
    # so a mistake in the Java shows up before the package is made.
    java_home = os.environ.get('JAVA_HOME')
    javac = str(Path(java_home) / 'bin' / 'javac') if java_home else 'javac'
    java = str(Path(java_home) / 'bin' / 'java') if java_home else 'java'
    sdk_root = Path(os.environ.get('ANDROID_HOME', os.environ.get('ANDROID_SDK_ROOT', str(Path.home() / 'android-sdk'))))
    platform = android_platform(sdk_root)
    with tempfile.TemporaryDirectory(prefix='kiosk-plugin-test-') as directory:
        sources = [*sorted((ROOT / 'sdk/src').rglob('*.java')), *sorted((ROOT / 'src').rglob('*.java')),
                   ROOT / 'tools' / 'PlayHarness.java']
        subprocess.run([javac, '-encoding', 'UTF-8', '--release', '8', '-Xlint:all,-options,-deprecation', '-cp', str(platform),
                        '-d', directory, *map(str, sources)], check=True)
        print('The plugin sources compile')
        # Then drive the plugin as Kiosk Satellite does, with a host that answers from sample data.
        subprocess.run([java, '-cp', directory, 'PlayHarness'], check=True)
    print('The plugin does what the view asks of it')
else:
    for view in manifest.get('views', []):
        if not view.get('template'):
            raise SystemExit(f'The plugin has no code, so its view {view["key"]} needs a template')

def closed(template):
    """Every expression of a template has as many closing brackets as opening ones, outside its
    strings. The engine of Kiosk Satellite drops an expression that is not whole, without a word on
    the kiosk, so the value stays empty. What it makes of a whole one is checked by tools/ms_check.dart."""
    def expressions(node):
        if isinstance(node, dict):
            for value in node.values():
                yield from expressions(value)
        elif isinstance(node, list):
            for value in node:
                yield from expressions(value)
        elif isinstance(node, str) and node.startswith('='):
            yield node[1:]
    for expression in expressions(template):
        depth, quote, at = [], '', 0
        while at < len(expression):
            mark = expression[at]
            if quote:
                if mark == '\\':
                    at += 1
                elif mark == quote:
                    quote = ''
            elif mark in '\'"':
                quote = mark
            elif mark in '([':
                depth.append(mark)
            elif mark in ')]':
                if not depth or '(['.index(depth.pop()) != ')]'.index(mark):
                    break
            at += 1
        if quote or depth or at < len(expression):
            raise SystemExit(f'An expression of the template is not whole: ={expression[:120]}')


for view in manifest.get('views', []):
    template = ROOT / 'assets' / view.get('template', '')
    if not template.is_file():
        raise SystemExit(f'Missing view template: {view.get("template")}')
    closed(json.loads(template.read_text(encoding='utf-8')))
    if template.stat().st_size > 128 * 1024:
        raise SystemExit(f'{view["template"]} is larger than 128 KB')
print('The view templates are valid JSON, and their expressions are whole')
view_template = ROOT / 'assets' / manifest['views'][0]['template']
if view_template.read_text(encoding='utf-8') != stage.text():
    raise SystemExit(f'{view_template.relative_to(ROOT)} is not what tools/stage.py writes: run python tools/stage.py')
print('The view template is what tools/stage.py writes')
# The same template as a card for native dashboards, where nothing of Kiosk Satellite is drawn over it.
for card in manifest.get('dashboard', {}).get('cards', []):
    template = ROOT / 'assets' / card.get('template', '')
    if not template.is_file():
        raise SystemExit(f'Missing card template: {card.get("template")}')
    json.loads(template.read_text(encoding='utf-8'))
    if template.stat().st_size > 64 * 1024:
        raise SystemExit(f'{card["template"]} is larger than 64 KB')
    if template.read_text(encoding='utf-8') != stage.text():
        raise SystemExit(f'{template.relative_to(ROOT)} is not what tools/stage.py writes: run python tools/stage.py')
    print(f'{card["template"]} is a valid card template and what tools/stage.py writes')

built = ROOT / 'dist' / 'kiosk-satellite-plugin.json'
if built.is_file():
    built_manifest = json.loads(built.read_text(encoding='utf-8'))
    if built_manifest.get('version') != manifest.get('version'):
        raise SystemExit(f'dist/ holds version {built_manifest.get("version")}: build again')
    packages = sorted((ROOT / 'dist').glob('*.zip'))
    for package in packages:
        with zipfile.ZipFile(package) as archive:
            names = archive.namelist()
            if len(names) != len(set(names)):
                raise SystemExit(f'{package.name} holds a file twice')
            if json.loads(archive.read('kiosk-satellite-plugin.json')) != built_manifest:
                raise SystemExit(f'{package.name} does not hold the manifest of this version: build again')
            if manifest.get('entryClass'):
                if 'plugin.jar' not in names:
                    raise SystemExit(f'{package.name} has no plugin.jar')
                with zipfile.ZipFile(io.BytesIO(archive.read('plugin.jar'))) as jar:
                    for name in jar.namelist():
                        if (not re.fullmatch(r'classes(?:[2-9]|[1-9][0-9]+)?\.dex', name)
                                or jar.read(name)[:4] != b'dex\n'):
                            raise SystemExit(f'{package.name}: plugin.jar holds {name}, '
                                             'where it may hold DEX files only')
            wanted = {path for path, _ in asset_files(ROOT)}  # as the build names them, under assets/
            packed = {name for name in names if name.startswith('assets/')}
            if packed != wanted or any(archive.read(name) != (ROOT / name).read_bytes() for name in packed):
                raise SystemExit(f'{package.name} does not hold the assets of this tree as they are: build again')
            if 'LICENSE' not in names:
                raise SystemExit(f'{package.name} has no LICENSE')
            stray = set(names) - wanted - {'kiosk-satellite-plugin.json', 'plugin.jar', 'LICENSE'}
            if stray:
                raise SystemExit(f'{package.name} holds what is not part of a plugin: {sorted(stray)}')
        print(f'{package.name} holds the manifest of this version, its code, the assets of this tree, '
              'and nothing else')
    if not packages:
        raise SystemExit('dist/ has a manifest but no package')
else:
    print('Nothing built yet: dist/ has no manifest')

for script in ('test_android_sdk.py', 'test_plugin_manifest.py', 'test_plugin_assets.py'):
    subprocess.run([sys.executable, str(ROOT / 'tools' / script)], check=True)
