"""Run an isolated UI check, profile collection or Macrobenchmark on one Android device.

From the repo root, with adb, apkanalyzer and JDK 17 on PATH:
  ./gradlew :modules:instances:app:assembleBenchmark :modules:instances:benchmark:assembleBenchmark
  python3 scripts/android_performance.py SERIAL check
  python3 scripts/android_performance.py SERIAL endurance  # 60 viewer cycles with memory snapshots
  ./gradlew -PcollectBaselineProfile=true :modules:instances:app:assembleBenchmark :modules:instances:benchmark:assembleBenchmark
  python3 scripts/android_performance.py SERIAL profile
Rebuild both APKs without the flag after collecting profiles, then run with 'measure'. Use API 33+
for profile generation. Only the two packages installed by this script are removed.
"""
import argparse
import re
import subprocess
from pathlib import Path
from zipfile import ZipFile

ROOT = Path('modules/instances')
APP = 'com.markettwits.waifupics'
TEST = APP + '.performance'
TARGET = APP + '.benchmark'
PACKAGES = {
    TARGET: ROOT / 'app/build/outputs/apk/benchmark/app-benchmark.apk',
    TEST: ROOT / 'benchmark/build/outputs/apk/benchmark/benchmark-benchmark.apk',
}
CASES = {'check': ('GalleryRegression', 1), 'endurance': ('GalleryEndurance', 1), 'profile': ('GalleryProfile', 2), 'measure': ('GalleryBenchmark', 3)}


def app_rules(paths, *, startup=False):
    # Libraries contribute their own profiles. Keep our rules and merge hot/startup flags.
    rules = {}
    for path in paths:
        for line in path.read_text().splitlines():
            # D8 recreates synthetic lambdas during dex merging, after startup layout.
            if startup and '$$ExternalSynthetic' in line:
                continue
            match = re.fullmatch(r'([HSP]*)(Lcom/markettwits/.+)', line)
            if match and 'SeedGalleryActivity' not in line:
                flags, signature = match.groups()
                rules.setdefault(signature, set()).update(flags)
    if not rules:
        raise ValueError(f'No application rules in {paths}')
    return ''.join(''.join(f for f in 'HSP' if f in rules[key]) + key + '\n' for key in sorted(rules))


def update_profiles(folder):
    startup = folder / 'GalleryProfile_startup-startup-prof.txt'
    gallery = folder / 'GalleryProfile_gallery-baseline-prof.txt'
    start_rules = app_rules([startup], startup=True)
    gallery_rules = app_rules([gallery])
    if 'MainActivity;' not in start_rules or '/gallery/' not in gallery_rules:
        raise ValueError('Missing launch or gallery symbols. Rebuild benchmark APKs with -PcollectBaselineProfile=true')
    profiles = {'baseline-prof.txt': app_rules([startup, gallery]), 'startup-prof.txt': start_rules}
    for name, rules in profiles.items():
        path = ROOT / 'app/src/main/baselineProfiles' / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(rules)
        print(path, len(rules.splitlines()), 'rules')


def run(serial, mode):
    def adb(*args):
        return subprocess.check_output(['adb', '-s', serial, *args], text=True).strip()

    with ZipFile(PACKAGES[TARGET]) as archive:
        minified = b'"pg-map-id":' in archive.read('classes.dex')
    if minified == (mode == 'profile'):
        flag = 'with' if mode == 'profile' else 'without'
        raise ValueError(f'Rebuild benchmark APKs {flag} -PcollectBaselineProfile=true for {mode}')

    for package, path in PACKAGES.items():
        actual = subprocess.check_output(['apkanalyzer', 'manifest', 'application-id', path], text=True).strip()
        if actual != package or adb('shell', f'pm path {package} || true'):
            raise RuntimeError(f'Wrong APK or {package} is already installed. Refusing to overwrite.')
    api = int(adb('shell', 'getprop', 'ro.build.version.sdk'))
    if api < (33 if mode == 'profile' else 28):
        raise RuntimeError(f'Unsupported API {api} for {mode}')
    test_class, count = CASES[mode]
    folder = ROOT / 'benchmark/build/reports' / mode
    folder.mkdir(parents=True, exist_ok=True)
    flags = []
    if adb('shell', 'getprop', 'ro.kernel.qemu') == '1':
        flags = ['-e', 'androidx.benchmark.suppressErrors', 'EMULATOR']
        print('Emulator run, do not use for device performance estimates.')
    installed = []
    try:
        for package, apk in PACKAGES.items():
            adb('install', '--no-incremental', '-t', str(apk))
            installed.append(package)
        result = adb('shell', 'am', 'instrument', '-w', '-e', 'class', TARGET + '.' + test_class,
                     *flags, TEST + '/androidx.test.runner.AndroidJUnitRunner')
        (folder / 'instrumentation.log').write_text(result)
        print(result)
        # am instrument also returns exit code 0 for test failures.
        if not re.search(rf'^OK \({count} tests?\)$', result, re.M):
            raise RuntimeError(f'{test_class} did not complete successfully')
        if mode in ('profile', 'measure'):
            adb('pull', f'/sdcard/Android/media/{TEST}/.', str(folder))
        if mode == 'profile':
            update_profiles(folder)
    finally:
        for package in reversed(installed):
            adb('uninstall', package)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('serial')
    parser.add_argument('mode', choices=CASES)
    options = parser.parse_args()
    run(options.serial, options.mode)
