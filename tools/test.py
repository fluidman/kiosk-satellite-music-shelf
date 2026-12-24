#!/usr/bin/env python3
"""Check the Music Shelf package without a device.

Changed for Music Shelf from the test script of the Kiosk Satellite plugin template (Apache-2.0):
it also checks the card template, and it says what it checked.
"""
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(Path(__file__).resolve().parent))
import community_plugins as cp  # the template's validator, with the app's manifest and package rules
import stage  # writes the view's template
from android_sdk import android_platform

sys.stdout.reconfigure(line_buffering=True)  # our lines first, then what the tools print

manifest = json.loads((ROOT / 'kiosk-satellite-plugin.json').read_text(encoding='utf-8'))
cp.validate_manifest(manifest)
print('The manifest is valid')

# The two badges at the top of the README: the release badge names the version, the build badge says
# how the last build went.
for name, wanted in (('badge-release.svg', f'RELEASE: V{manifest["version"]}'), ('badge-build.svg', None)):
    badge = ROOT / 'docs' / name
    if not badge.is_file():
        raise SystemExit(f'Missing docs/{name}: run python tools/badge.py')
    text = badge.read_text(encoding='utf-8')
    if wanted and wanted not in text:
        raise SystemExit(f'docs/{name} does not name version {manifest["version"]}: run python tools/badge.py')
    if name == 'badge-build.svg' and 'BUILD: PASSING' not in text and 'BUILD: FAILING' not in text:
        raise SystemExit('docs/badge-build.svg says neither PASSING nor FAILING: run python tools/badge.py --build success')
print('The badges of the README name the version and how the build went')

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

for view in manifest.get('views', []):
    template = ROOT / 'assets' / view.get('template', '')
    if not template.is_file():
        raise SystemExit(f'Missing view template: {view.get("template")}')
    json.loads(template.read_text(encoding='utf-8'))
    if template.stat().st_size > 128 * 1024:
        raise SystemExit(f'{view["template"]} is larger than 128 KB')
print('The view templates are valid JSON')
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
        cp.validate_package(package.read_bytes(), built_manifest)
        print(f'{package.name} is a valid package')
    if not packages:
        raise SystemExit('dist/ has a manifest but no package')
else:
    print('Nothing built yet: dist/ has no manifest')

for script in ('test_android_sdk.py', 'test_plugin_manifest.py', 'test_plugin_assets.py', 'test_community_plugins.py'):
    subprocess.run([sys.executable, str(ROOT / 'tools' / script)], check=True)
