"""Regression tests for the Android release artifact checks."""
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile

from check_android_release import ABIS, MAX_BYTES, comparison, verify


class ReleaseChecks(unittest.TestCase):
    def setUp(self):
        directory = TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.apk = Path(directory.name) / 'test.apk'
        self.mapping = self.apk.with_name('mapping.txt')
        self.mapping.write_text('# pg_map_id: abc123\n')

    def make_apk(self, size=MAX_BYTES, abis=ABIS):
        def write(padding):
            with ZipFile(self.apk, 'w') as archive:
                archive.writestr('classes.dex', b'~~R8{"pg-map-id":"abc123"}')
                archive.writestr('AndroidManifest.xml', b'manifest')
                archive.writestr('assets/dexopt/baseline.prof', b'profile')
                for abi in abis:
                    archive.writestr(f'lib/{abi}/test.so', b'x')
                archive.writestr('padding', bytes(padding))

        write(0)
        write(size - self.apk.stat().st_size)
        self.assertEqual(size, self.apk.stat().st_size)

    def test_stale_compose_font_assets(self):
        self.make_apk(size=4096)
        with ZipFile(self.apk, 'a') as archive:
            archive.writestr('assets/composeResources/theme/font/rubik_bold.ttf', b'stale')
        with self.assertRaisesRegex(ValueError, 'Stale Rubik'):
            verify(self.apk, self.mapping)

    def test_compare_latest_published_universal_apk(self):
        apk = {'name': 'old-android-universal.apk', 'size': 100}
        releases = [{'draft': True, 'assets': [dict(apk, size=1)]},
                    {'prerelease': True, 'assets': [dict(apk, size=2)]},
                    {'assets': [{'name': 'other.apk', 'size': 3}, apk]}]
        self.assertIn('-10.00%', comparison(90, releases, True))
        self.assertIn('+3.00%', comparison(103, releases, False))
        self.assertIn('estimate', comparison(103, releases, False))
        self.assertIn('No previous', comparison(2, [], True))

    def test_limit_is_inclusive(self):
        self.make_apk()
        verify(self.apk, self.mapping)
        self.make_apk(MAX_BYTES + 1)
        with self.assertRaisesRegex(ValueError, 'exceeds'):
            verify(self.apk, self.mapping)

    def test_all_architectures_are_required(self):
        self.make_apk(abis=ABIS - {'x86'})
        with self.assertRaisesRegex(ValueError, 'Missing architectures'):
            verify(self.apk, self.mapping)

    def test_missing_empty_or_unrelated_mapping(self):
        self.make_apk()
        self.mapping.unlink()
        for content in [None, '', '# pg_map_id: deadbeef\n']:
            if content is not None:
                self.mapping.write_text(content)
            with self.assertRaisesRegex(ValueError, 'mapping'):
                verify(self.apk, self.mapping)


if __name__ == '__main__':
    unittest.main()
