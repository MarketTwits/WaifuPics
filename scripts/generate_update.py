"""Build the small, public update feed from the exact assets uploaded to a release."""
import argparse
from datetime import datetime, timezone
import hashlib
import json
from pathlib import Path
import re

TARGETS = {
    "android": "android-universal.apk",
    "macArm64": "macos-arm64.dmg",
    "macX64": "macos-x64.dmg",
    "windows": "windows-x64.exe",
}


def highlights(markdown):
    lines = markdown.splitlines()
    bullets = [re.sub(r"^[-*+] +", "", s.strip()) for s in lines if re.match(r"^[-*+] +", s.strip())]
    for line in bullets or lines:
        text = re.sub(r"\[([^]]+)]\([^)]+\)", r"\1", line).strip()
        text = re.sub(r" by @\S+ in https://.*|https?://\S+", "", text).replace("**", "").strip(" \x60")
        if text and not text.startswith(("#", "Full Changelog", "@", "<")):
            yield text if len(text) <= 160 else text[:159] + "…"


def release_notes(version, generated, changelog):
    if any(highlights(generated)):
        return generated
    section = re.search(rf"^## {re.escape(version)}(?: |$).*?\n(.*?)(?=^## |\Z)", changelog, re.M | re.S)
    if not section:
        return generated
    # Prefer one highlight per feature when GitHub only supplies a comparison URL.
    items = (next(highlights(group), "") for group in section[1].split("### ")[1:])
    return "\n".join(f"- {item}" for item in items if item) or section[1]


def manifest(directory, version, code, notes):
    if not re.fullmatch(r"\d{1,9}\.\d{1,9}\.\d{1,9}", version) or not 0 < code <= 2147483647:
        raise ValueError("Invalid version")
    result = dict(version=version, versionCode=code, releaseDate=datetime.now(timezone.utc).date().isoformat(),
                  changelog=list(dict.fromkeys(highlights(notes)))[:5])
    for key, suffix in TARGETS.items():
        path = directory / f"WaifuPics-v{version}-{suffix}"
        size = path.stat().st_size
        if not 0 < size <= 512 * 1024 * 1024:
            raise ValueError(f"Unexpected size for {path.name}")
        with path.open("rb") as stream:
            digest = hashlib.file_digest(stream, "sha256").hexdigest()
        result[key] = dict(size=size, sha256=digest,
                           url=f"https://github.com/MarketTwits/WaifuPics/releases/download/waifupics-v{version}/{path.name}")
    while True:
        data = json.dumps(result, ensure_ascii=False, separators=(",", ":")).encode()
        if len(data) <= 4640:  # Leave room for the RSA signature field.
            return data
        result["changelog"].pop()


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("version")
    parser.add_argument("version_code", type=int)
    args = parser.parse_args()
    assets = Path("release-assets")
    notes = release_notes(args.version, Path("release-notes.md").read_text(encoding="utf-8"),
                          Path("CHANGELOG.md").read_text(encoding="utf-8"))
    payload = manifest(assets, args.version, args.version_code, notes)
    (assets / "update.json").write_bytes(payload)
    print(f"Generated update.json ({len(payload)} bytes)")
