import hashlib
import json
from pathlib import Path
import tempfile
import unittest

from generate_update import manifest, release_notes, TARGETS


class ManifestTests(unittest.TestCase):
    def test_artifacts_match_release_and_notes_fit_wire_budget(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp)
            for key, suffix in TARGETS.items():
                (path / ("WaifuPics-v1.2.3-" + suffix)).write_bytes(key.encode())
            notes = "## Highlights\n- **Fast** by @dev in https://github.com/x/y/pull/42\n" + "".join(
                f"- {i} " + "猫" * 250 + "\n" for i in range(10))
            payload = manifest(path, "1.2.3", 9, notes)
            data = json.loads(payload)
            # Match the prefix inserted by SignUpdate for a base64-encoded RSA-2048 signature.
            signed = b'{"signature":"' + b'A' * 344 + b'",' + payload[1:]
            self.assertLessEqual(len(signed), 5000)
            self.assertEqual(json.loads(signed)["version"], "1.2.3")
            self.assertEqual(data["versionCode"], 9)
            self.assertEqual(data["changelog"][0], "Fast")
            self.assertLessEqual(len(data["changelog"]), 5)
            for key, suffix in TARGETS.items():
                asset = data[key]
                self.assertEqual(asset["size"], len(key))
                self.assertEqual(asset["sha256"], hashlib.sha256(key.encode()).hexdigest())
                self.assertEqual(asset["url"], "https://github.com/MarketTwits/WaifuPics/releases/download/"
                                 "waifupics-v1.2.3/WaifuPics-v1.2.3-" + suffix)

    def test_fallback_is_limited_to_the_current_release(self):
        changelog = "## 1.2.3 (8)\n### Gallery\n- One\n- Two\n### Updates\n- Three\n## 1.2.2\n- Old"
        self.assertEqual("- One\n- Three", release_notes("1.2.3", "**Full Changelog**: https://example.com", changelog))
        self.assertEqual("- Custom", release_notes("1.2.3", "- Custom", changelog))
        self.assertEqual("", release_notes("1.2.4", "", changelog))

    def test_rejects_missing_artifacts_and_malformed_versions(self):
        with tempfile.TemporaryDirectory() as temp:
            with self.assertRaises(FileNotFoundError):
                manifest(Path(temp), "1.2.3", 1, "")
            for name, code in (("../3", 8), ("1.2.3", 0), ("1.2", 7)):
                with self.assertRaises(ValueError):
                    manifest(Path(temp), name, code, "")


if __name__ == "__main__":
    unittest.main()
