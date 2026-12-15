"""Builds owner-web/public/privacy/index.html from app/src/main/assets/privacy_policy.md.

Run from the repo root after changing the policy:  python tools/build_policy_page.py
It also copies the policy to docs/PRIVACY_POLICY.md so all three stay identical.
"""
import html
import re
import shutil

SRC = "app/src/main/assets/privacy_policy.md"
OUT = "owner-web/public/privacy/index.html"
CSS = """body{font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;max-width:760px;margin:0 auto;padding:24px 18px 60px;line-height:1.6;color:#1b1f1d;background:#fafaf7}
h1{font-size:1.7rem}h2{font-size:1.15rem;margin-top:1.8em}a{color:#3b6d11}code{background:#eee;padding:1px 4px;border-radius:4px}
footer{margin-top:40px;color:#666;font-size:.9rem}"""


def inline(t: str) -> str:
    t = html.escape(t)
    t = re.sub(r"\*\*(.+?)\*\*", r"<strong>\1</strong>", t)
    t = re.sub(r"\*(.+?)\*", r"<em>\1</em>", t)
    t = re.sub(r"`(.+?)`", r"<code>\1</code>", t)
    t = re.sub(r"(https://[^\s<),]+[^\s<),.])", r'<a href="\1">\1</a>', t)
    t = re.sub(r"([\w.+-]+@[\w-]+\.[\w.]+)", r'<a href="mailto:\1">\1</a>', t)
    return t


def main() -> None:
    md = open(SRC, encoding="utf-8").read()
    out, depth = [], 0
    for line in md.splitlines():
        m = re.match(r"^(\s*)- (.*)", line)
        if m:
            want = 1 + len(m.group(1)) // 2
            while depth < want: out.append("<ul>"); depth += 1
            while depth > want: out.append("</ul>"); depth -= 1
            out.append("<li>" + inline(m.group(2)) + "</li>")
            continue
        while depth: out.append("</ul>"); depth -= 1
        if line.startswith("# "): out.append("<h1>" + inline(line[2:]) + "</h1>")
        elif line.startswith("## "): out.append("<h2>" + inline(line[3:]) + "</h2>")
        elif line.strip(): out.append("<p>" + inline(line) + "</p>")
    while depth: out.append("</ul>"); depth -= 1
    page = f"""<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>FitDecoded — Privacy Policy</title><style>{CSS}</style></head><body>
{chr(10).join(out)}
<footer>FitDecoded · VERIQON TECHNOLOGIES · <a href="../delete-account/">Delete your account</a></footer>
</body></html>
"""
    open(OUT, "w", encoding="utf-8").write(page)
    shutil.copyfile(SRC, "docs/PRIVACY_POLICY.md")
    print("wrote", OUT)


if __name__ == "__main__":
    main()
