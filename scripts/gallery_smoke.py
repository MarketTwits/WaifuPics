"""Album regression test. Use an empty, portrait phone AVD named WPReview, English UI.

Build :modules:instances:app:assembleDebug. With android CLI, adb and Python 3.10+ on PATH,
run python3 scripts/gallery_smoke.py emulator-5560 from the project root.
The regression test refuses physical devices and existing installs. It leaves the test APK installed.

For measurements on a phone or emulator, build :modules:instances:app:assembleDebug
-PgalleryProfile=true and run python3 scripts/gallery_smoke.py SERIAL --profile.
This mode installs a separate test-only package and removes it when finished.
"""
import argparse
import collections
import http.server
import json
import re
import struct
import subprocess
import threading
import time
import zlib
from pathlib import Path

BASE = 'com.markettwits.waifupics'
APP = BASE
APK = Path('modules/instances/app/build/outputs/apk/debug/app-debug.apk')
REQUESTS = collections.Counter()
OFFLINE = threading.Event()


def chunk(kind, data):
    return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))


class Photos(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        match = re.fullmatch(r'/(\d+)\.png', self.path)
        if not match:
            return self.send_error(404)
        number = int(match[1])
        if OFFLINE.is_set():
            return self.send_error(503)
        REQUESTS[number] += 1
        color = bytes([number * 10 % 256, 126, 202])
        png = (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', 400, 600, 8, 2, 0, 0, 0))
               + chunk(b'IDAT', zlib.compress((b'\0' + color * 400) * 600)) + chunk(b'IEND', b''))
        time.sleep(0.12)
        self.send_response(200)
        self.send_header('Content-Type', 'image/png')
        self.send_header('Content-Length', str(len(png)))
        self.end_headers()
        self.wfile.write(png)

    def log_message(self, *_):
        pass


def adb(*args, data=None):
    return subprocess.check_output(['adb', '-s', serial, *args], input=data, timeout=60).decode().strip()


def shell(cmd):
    return adb('shell', cmd)


def layout():
    raw = subprocess.check_output(['android', 'layout', '--device=' + serial], timeout=30).decode()
    nodes = json.JSONDecoder().raw_decode(raw[raw.index('['):])[0]
    labels = collections.defaultdict(list)

    def visit(items):
        for item in items:
            text = item.get('text') or item.get('content-desc')
            if text and 'center' in item:
                labels[text].append(' '.join(re.findall(r'\d+', str(item['center']))))
            visit(item.get('children', item.get('content', [])))

    visit(nodes)
    return labels


def wait_for(label, delay=.65):
    time.sleep(delay)
    for _ in range(5):
        labels = layout()
        if label in labels:
            return labels
        time.sleep(.25)
    raise AssertionError((label, list(labels)))


def tap(position):
    shell('input tap ' + position)


def fixtures(port, count=21):
    now = int(time.time() * 1000)
    photos = [dict(id=i, netUrl=f'http://127.0.0.1:{port}/{i}.png', width=400, height=600,
                   created=now-i, protected=i == count, metadata={'artistName': f'Artist {i}'})
              for i in range(1, count + 1)]
    albums = [dict(id=name.lower(), name=name, hidden=False,
                   members=[dict(id=i, created=now-i) for i in ids])
              for name, ids in [('Sky', range(1, 10, 2)), ('Forest', range(2, 21, 2)), ('Solo', [15])]]
    shell(f'run-as {APP} mkdir -p files/{BASE}')
    # Model an existing library so the first-run guide does not intercept gallery gestures.
    settings = {'theme': {'type': 'com.markettwits.waifupics.settings.params.ColorTheme.System'}, 'guideMask': -1}
    for file, value in [('nekosApiImages', photos), ('favoriteAlbums', albums), ('nekoSettings', settings)]:
        adb('shell', f"run-as {APP} sh -c 'cat >files/{BASE}/{file}'", data=json.dumps(value).encode())


def launch():
    shell(f'am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER '
          f'-f 0x10200000 -n {APP}/{BASE}.MainActivity')


def tiles(labels):
    return [xy for label, coords in labels.items() if label.startswith('Image saved on ') for xy in coords]


def viewer_photo(labels, artist_id):
    suffix = f', Artist {artist_id}, 400 by 600 pixels'
    positions = [xy for label, coords in labels.items() if label.endswith(suffix) for xy in coords]
    assert len(positions) == 1, (suffix, list(labels))
    return positions[0]


def kill_in_background():
    shell('input keyevent 3')
    time.sleep(5)
    shell('am kill ' + APP)
    time.sleep(1)
    assert not shell('pidof ' + APP + ' || true'), 'Background process did not stop'


def run(rounds):
    launch()
    tap(wait_for('Open menu', 1.6)['Open menu'][0])
    tap(wait_for('Favorites')['Favorites'][0])
    grid = wait_for('Sky', 1)
    target = tiles(grid)[3]
    for i in range(rounds):
        shell('input tap ' + grid['Sky'][0] + '; input tap ' + target)
        time.sleep(.85)
        screen = layout()
        if 'Add from favorites' in screen:
            tap(tiles(screen)[3])
        wait_for('4 of 5')
        shell('input keyevent 4')
        grid = wait_for('Add from favorites')
        if i + 1 < rounds:
            tap(grid['All'][0])
            grid = wait_for('Sky')
    print('Album switches passed', rounds, flush=True)
    photos = tiles(grid)
    # A stationary hold adds the larger preview to the accessibility tree. Releasing
    # must return to the same album without leaving the selection toolbar behind.
    tile = photos[0]
    shell(f'input touchscreen motionevent DOWN {tile}')
    try:
        time.sleep(1.7)
        preview = layout()
        assert len(tiles(preview)) > len(photos), list(preview)
    finally:
        shell(f'input touchscreen motionevent UP {tile}')
    restored = wait_for('Add from favorites')
    assert tiles(restored) == photos and not any(k.startswith('Review selection') for k in restored)
    print('Hold preview and release passed', flush=True)
    for n in (1, 3, 5, 2):
        shell(f'input tap {photos[n-1]}; input tap {photos[3]}')
        wait_for(f'{n} of 5')
        shell('input keyevent 4')
        assert tiles(wait_for('Add from favorites')) == photos
    tap(photos[3])
    wait_for('4 of 5')
    kill_in_background()
    launch()
    viewer = wait_for('4 of 5', 2)
    tap(viewer['Image information'][0])
    wait_for('Artist 7')
    shell('input keyevent 4')
    viewer = wait_for('4 of 5')
    tap(viewer['Photo 1 of 5'][0])
    viewer = wait_for('1 of 5', 1)
    x, y = map(int, viewer_photo(viewer, 1).split())
    shell(f'input swipe {x} {y-150} {x} {y+790} 450')
    assert tiles(wait_for('Add from favorites', 1)) == photos
    print('Double taps, process restoration and swipe return passed', flush=True)
    # This profile was installed and seeded by this invocation, never an existing install.
    shell('am force-stop ' + APP)
    for name in ('nekosApiImages', 'favoriteAlbums'):
        path = f'files/{BASE}/{name}'
        data = shell(f'run-as {APP} cat {path}')
        assert shell(f'run-as {APP} cat {path}.recovery') == data
        adb('shell', f"run-as {APP} sh -c 'cat >{path}'", data=b'[broken')
    launch()
    tap(wait_for('Open menu', 1.6)['Open menu'][0])
    tap(wait_for('Favorites')['Favorites'][0])
    tap(wait_for('Sky')['Sky'][0])
    assert len(tiles(wait_for('Add from favorites'))) == 5
    for name in ('nekosApiImages', 'favoriteAlbums'):
        path = f'files/{BASE}/{name}'
        assert shell(f'run-as {APP} cat {path}.recovery') == shell(f'run-as {APP} cat {path}')
    print('Favorites and album recovery passed', flush=True)
    # Match the saved photo by its complete identity after a process restart. A
    # replacement may even have the same ID, timestamp and position in the album.
    tap(tiles(wait_for('Add from favorites'))[3])
    wait_for('4 of 5')
    kill_in_background()
    path = f'files/{BASE}/nekosApiImages'
    photos = json.loads(shell(f'run-as {APP} cat {path}'))
    original = next(item for item in photos if item['id'] == 7)
    original['netUrl'] = original['netUrl'].replace('/7.png', '/107.png')
    adb('shell', f"run-as {APP} sh -c 'cat >{path}'", data=json.dumps(photos).encode())
    OFFLINE.set()
    launch()
    returned = wait_for('Add from favorites', 2)
    assert len(tiles(returned)) == 5 and '4 of 5' not in returned
    print('Reused ID did not redirect the viewer', flush=True)
    # The replacement has never been cached. Retry from selection review has no
    # gallery action bar, and must still issue a real request and preserve selection.
    # The outgoing viewer can still expose the previous grid while its shared
    # transition finishes. Target the actual failed thumbnail after it has settled.
    failed = wait_for('Preview unavailable. Open to retry.')
    assert 'Add from favorites' in failed and len(tiles(failed)) == 5
    tile = next(coords[0] for label, coords in failed.items() if ', Artist 7,' in label)
    shell(f'input swipe {tile} {tile} 650')
    review = 'Review selection, 1 selected'
    tap(wait_for(review)[review][0])
    selected = 'View selected image 1 of 1'
    tap(wait_for(selected)[selected][0])
    retry = wait_for('Try again', 1)
    assert not REQUESTS[107]
    OFFLINE.clear()
    tap(retry['Try again'][0])
    for _ in range(5):
        time.sleep(.5)
        recovered = layout()
        if 'Try again' not in recovered and REQUESTS[107] == 1:
            break
    assert 'Try again' not in recovered and REQUESTS[107] == 1
    viewer_photo(recovered, 7)
    shell('input keyevent 4')
    wait_for(selected)
    shell('input keyevent 4')
    wait_for(review)
    shell('input keyevent 4')
    grid = wait_for('Add from favorites')
    assert review not in grid and not any('Preview unavailable' in item for item in grid), list(grid)
    print('Selection retry, return to preview and Back passed', flush=True)
    assert not REQUESTS[21], 'Hidden image requested'
    print('Image requests', dict(REQUESTS), flush=True)
    assert all(n == 1 for n in REQUESTS.values()) and 7 in REQUESTS


def profile():
    print(shell('getprop ro.product.model'), 'API', shell('getprop ro.build.version.sdk'))
    launch()
    tap(wait_for('Open menu', 1.6)['Open menu'][0])
    tap(wait_for('Favorites')['Favorites'][0])
    grid = wait_for('Sky', 2)
    positions = [list(map(int, point.split())) for point in tiles(grid)]
    assert len(positions) >= 4
    x = positions[0][0]
    top, bottom = min(y for _, y in positions), max(y for _, y in positions)
    assert bottom > top
    # The last visible row can extend under the system navigation gesture area.
    # Stay within the middle of the visible grid in both directions.
    inset = (bottom - top) // 5
    top += inset
    bottom -= inset
    # Do not mix startup and measurement frames.
    time.sleep(1)
    initial = len(REQUESTS)
    for name, start, end in [('forward', bottom, top), ('return', top, bottom)]:
        print(name)
        shell(f'dumpsys gfxinfo {APP} reset > /dev/null')
        for _ in range(6):
            assert APP in shell('dumpsys window | grep mCurrentFocus'), 'Test app lost focus'
            shell(f'input swipe {x} {start} {x} {end} 550')
            time.sleep(.3)
        time.sleep(.6)
        frames = shell(f'dumpsys gfxinfo {APP}')
        for line in frames.splitlines():
            if line.startswith(('Total frames', 'Janky frames')) or re.match(r'^\d+th percentile:', line):
                print(line)
        assert re.search(r'Total frames rendered: [1-9]', frames)
        print(shell(f"dumpsys meminfo {APP} | grep -E 'TOTAL PSS|^ +TOTAL +'"))
        print('Distinct photos fetched', len(REQUESTS), 'repeat requests', sum(REQUESTS.values()) - len(REQUESTS))
        assert len(REQUESTS) > initial and not REQUESTS[12001]
    assert tiles(layout())


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('serial')
    parser.add_argument('--profile', action='store_true')
    parser.add_argument('--rounds', type=int, default=6)
    args = parser.parse_args()
    serial = args.serial
    if not __debug__:
        parser.error('Run with Python assertions enabled')
    if args.profile:
        APP = BASE + '.galleryprofile'
    if subprocess.check_output(['apkanalyzer', 'manifest', 'application-id', str(APK)], text=True).strip() != APP:
        parser.error('Wrong application ID. Check the -PgalleryProfile build option.')
    if not args.profile and (not serial.startswith('emulator-') or adb('emu', 'avd', 'name').splitlines()[0] != 'WPReview'):
        parser.error('Use a disposable WPReview emulator')
    if shell('pm path ' + APP + ' || true'):
        parser.error('Test package is already installed. Refusing to overwrite it.')
    if args.rounds < 1:
        parser.error('Run at least one round')
    adb('install', str(APK))
    try:
        with http.server.ThreadingHTTPServer(('127.0.0.1', 0), Photos) as server:
            threading.Thread(target=server.serve_forever, daemon=True).start()
            port = server.server_port
            adb('reverse', '--no-rebind', f'tcp:{port}', f'tcp:{port}')
            try:
                fixtures(port, 12001 if args.profile else 21)
                if args.profile:
                    profile()
                else:
                    run(args.rounds)
            finally:
                adb('reverse', '--remove', f'tcp:{port}')
                server.shutdown()
    finally:
        if args.profile:
            adb('uninstall', APP)
