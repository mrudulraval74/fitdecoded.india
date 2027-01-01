#!/usr/bin/env python3
"""Builds the hosted privacy page (owner-web/public/privacy/index.html) from docs/PRIVACY_POLICY.md.

The Play Store listing links to the hosted page, and the app shows assets/privacy_policy.md, so all three must say the
same thing. Run after every policy change:

    pip install markdown
    python3 tools/privacy/build_privacy_html.py          # writes the page and copies the policy into the app
    python3 tools/privacy/build_privacy_html.py --check  # exits 1 if any copy is out of date (for CI)
"""
import pathlib
import sys

import markdown

ROOT = pathlib.Path(__file__).resolve().parents[2]
SRC = ROOT / "docs" / "PRIVACY_POLICY.md"
APP_COPY = ROOT / "app" / "src" / "main" / "assets" / "privacy_policy.md"
PAGE = ROOT / "owner-web" / "public" / "privacy" / "index.html"

HEAD = """<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>FitDecoded — Privacy Policy</title><style>body{font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;max-width:760px;margin:0 auto;padding:24px 18px 60px;line-height:1.6;color:#1b1f1d;background:#fafaf7}
h1{font-size:1.7rem}h2{font-size:1.15rem;margin-top:1.8em}a{color:#3b6d11}code{background:#eee;padding:1px 4px;border-radius:4px}
table{border-collapse:collapse}td,th{border:1px solid #ccc;padding:4px 8px}
footer{margin-top:40px;color:#666;font-size:.9rem}footer a{display:inline-block;padding:4px 0}</style></head><body>
"""
FOOT = """
<footer>FitDecoded · VERIQON TECHNOLOGIES · <a href="../delete-account/">Delete your account</a></footer>
</body></html>
"""


def build() -> tuple[str, str]:
    md = SRC.read_text(encoding="utf-8")
    body = markdown.markdown(md, extensions=["tables", "sane_lists"])
    return md, HEAD + body + FOOT


def main() -> int:
    md, page = build()
    if "--check" in sys.argv:
        stale = [p for p, want in ((APP_COPY, md), (PAGE, page)) if not p.exists() or p.read_text(encoding="utf-8") != want]
        for p in stale:
            print(f"out of date: {p.relative_to(ROOT)} (run tools/privacy/build_privacy_html.py)")
        return 1 if stale else 0
    APP_COPY.write_text(md, encoding="utf-8")
    PAGE.write_text(page, encoding="utf-8")
    print(f"wrote {PAGE.relative_to(ROOT)} and {APP_COPY.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
