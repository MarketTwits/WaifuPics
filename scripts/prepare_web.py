"""Stage both Compose distributions for a subdirectory or a domain root."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil

WEB = Path('modules/instances/web')
DIST = WEB / 'build/dist'
WORKER = WEB / 'src/service-worker.js'


def entry(script):
    return script.name + '?v=' + hashlib.sha256(script.read_bytes()).hexdigest()[:20]


def package(source, target, proxy, alternate=None):
    script = (source / 'composeApp.js').read_bytes()
    target.mkdir(parents=True, exist_ok=True)
    for path in source.rglob('*'):
        if not path.is_file():
            continue
        rel = path.relative_to(source)
        if path.suffix == '.map':
            continue
        # The JS exporter also writes the unhashed runtime alongside webpack's copy.
        if path.name == 'skiko.wasm' and any(
                other.name.encode() in script and other.read_bytes() == path.read_bytes()
                for other in source.glob('*.wasm') if other != path):
            continue
        # Webpack inlines skiko.mjs. Its source URL may still appear in the bundle.
        if path.name == 'skiko.mjs' or (path.suffix == '.mjs' and path.name.encode() not in script):
            continue
        dest = target / rel
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(path, dest)

    config = target / 'nekos-proxy-config.js'
    if proxy:
        config.write_text('globalThis.WAIFUPICS_NEKOS_API_URL = ' + json.dumps(proxy) + ';\n')
    with config.open('a') as output:
        output.write('\nglobalThis.WAIFUPICS_OFFLINE = true;\n')
        output.write(f'globalThis.WAIFUPICS_ENTRY = "{entry(target / "composeApp.js")}";\n')
        if alternate:
            output.write(f'globalThis.WAIFUPICS_WASM_ENTRY = "wasm/{entry(alternate / "composeApp.js")}";\n')

    for name in ('index.html', 'startup.js', 'manifest.webmanifest', 'icon-192.png', 'icon-512.png'):
        if not (target / name).is_file():
            raise ValueError(f'Missing PWA file: {name}')
    files = sorted(p.relative_to(target).as_posix() for p in target.rglob('*') if p.is_file())
    worker = WORKER.read_bytes()
    version = hashlib.sha256(worker)
    for name in files:
        version.update(name.encode())
        version.update(hashlib.sha256((target / name).read_bytes()).digest())
    shared = [f for f in files if f != 'composeApp.js' and not f.endswith('.wasm')]
    primary = [entry(target / 'composeApp.js')] + sorted(f.name for f in target.glob('*.wasm'))
    wasm = []
    if alternate:
        wasm = ['wasm/' + entry(alternate / 'composeApp.js')]
        wasm.extend('wasm/' + p.name for p in sorted(alternate.glob('*.wasm')))
        version.update(json.dumps(wasm).encode())
    header = (f'const VERSION = "{version.hexdigest()}";\nconst SHARED = {json.dumps(shared)};\n'
              f'const PRIMARY = {json.dumps(primary)};\nconst WASM = {json.dumps(wasm)};\n')
    (target / 'sw.js').write_bytes(header.encode() + worker)
    print(f'{source.parent.name}: {len(files)} assets, {sum((target / f).stat().st_size for f in files):,} bytes')


def stage(directory, proxy=None):
    if directory.exists() and any(directory.iterdir()):
        raise ValueError('Choose an empty staging directory')
    package(DIST / 'js/productionExecutable', directory, proxy, DIST / 'wasmJs/productionExecutable')
    package(DIST / 'wasmJs/productionExecutable', directory / 'wasm', proxy)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('directory', type=Path)
    parser.add_argument('--proxy')
    args = parser.parse_args()
    stage(args.directory, args.proxy)
