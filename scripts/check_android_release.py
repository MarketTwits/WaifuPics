"""Verify the universal release before uploading it. Size is in decimal MB."""
import argparse
import json
import os
import subprocess
import re
from pathlib import Path
from zipfile import ZipFile

MAX_BYTES = 5_000_000
BUILD = Path('modules/instances/app/build/outputs')
ABIS = {'arm64-v8a', 'armeabi-v7a', 'x86_64', 'x86'}


def verify(apk: Path, mapping: Path):
    size = apk.stat().st_size
    print(f'{apk.name}: {size:,} bytes (limit {MAX_BYTES:,})')
    if size > MAX_BYTES:
        raise ValueError(f'APK exceeds 5 MB by {size - MAX_BYTES:,} bytes')
    if not mapping.is_file() or not mapping.stat().st_size:
        raise ValueError(f'Missing R8 mapping: {mapping}')
    with mapping.open('rb') as stream:
        identifier = re.search(rb'^# pg_map_id: (\S+)', stream.read(4096), re.MULTILINE)
    if not identifier:
        raise ValueError(f'No R8 mapping ID in {mapping}')
    with ZipFile(apk) as archive:
        # A stale mapping makes obfuscated production stack traces unusable.
        if b'"pg-map-id":"' + identifier[1] + b'"' not in archive.read('classes.dex'):
            raise ValueError('R8 mapping does not match the APK')
        for name in ('AndroidManifest.xml', 'classes.dex', 'assets/dexopt/baseline.prof'):
            if not archive.getinfo(name).file_size:
                raise ValueError(f'Empty APK entry: {name}')
        fonts = {Path(name).name for name in archive.namelist() if '/font/rubik' in name}
        obsolete = fonts - {'rubik.ttf', 'rubik_regular.ttf'}
        if obsolete:
            raise ValueError(f'Stale Rubik assets: {sorted(obsolete)}. Run :modules:core:theme:clean before rebuilding.')
        abis = {name.split('/')[1] for name in archive.namelist()
                if name.startswith('lib/') and name.endswith('.so')}
        if not ABIS <= abis:
            raise ValueError(f'Missing architectures: {sorted(ABIS - abis)}')
        damaged = archive.testzip()
        if damaged:
            raise ValueError(f'Corrupt APK entry: {damaged}')


def comparison(size, releases, signed):
    kind = 'signed' if signed else 'unsigned, estimate'
    for release in releases:
        if release.get('draft') or release.get('prerelease'):
            continue
        for asset in release.get('assets', []):
            prior = asset['size']
            if asset['name'].endswith('-android-universal.apk') and prior > 0:
                delta = size - prior
                return (f"Universal APK ({kind}) **{size:,} bytes**. "
                        f"Last published APK {asset['name']} ({prior:,} bytes). "
                        f"Change **{delta:+,} bytes ({delta / prior:+.2%})**.")
    return f'Universal APK ({kind}) **{size:,} bytes**. No previous release APK found.'


def report_size(apk, signed):
    try:
        index = subprocess.check_output(
            ['gh', 'api', 'repos/{owner}/{repo}/releases?per_page=30'], timeout=20)
        report = comparison(apk.stat().st_size, json.loads(index), signed)
    except (OSError, ValueError, subprocess.SubprocessError) as error:
        # Keep the local size and integrity gates independent of GitHub availability.
        report = f'Universal APK {apk.stat().st_size:,} bytes. Comparison unavailable ({type(error).__name__}).'
    print(report)
    if os.getenv('GITHUB_STEP_SUMMARY'):
        with open(os.environ['GITHUB_STEP_SUMMARY'], 'a', encoding='utf-8') as summary:
            print(report, file=summary)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('apk', type=Path, nargs='?', default=BUILD / 'apk/release/app-release-unsigned.apk')
    parser.add_argument('--mapping', type=Path, default=BUILD / 'mapping/release/mapping.txt')
    parser.add_argument('--compare', choices=['signed', 'unsigned'])
    args = parser.parse_args()
    verify(args.apk, args.mapping)
    if args.compare:
        report_size(args.apk, args.compare == "signed")
