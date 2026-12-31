#!/usr/bin/env python3
"""Builds the Spendember website into website/dist (plain files, open dist/index.html).

    pip install markdown==3.6
    python website/build.py                         # the site
    python website/build.py --release release.json  # download buttons that name the files of the newest
                                                    # release (gh release view --json assets,tagName)

The documentation comes from docs/GUIDE.md, VOICE.md, PRIVACY.md and DEVELOPERS.md, and the pictures
from docs/images: edit those, not dist. The build stops at a broken link or a missing picture.
"""
import argparse
import html
import json
import re
import shutil
import struct
from pathlib import Path

import markdown

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
SRC, DIST, DOCS = HERE / "src", HERE / "dist", ROOT / "docs"
REPO = "https://github.com/snehangshu2002/spendember"

# (source, page, name, what it is, description)
BOOKS = [
    ("GUIDE.md", "docs.html", "User guide", "Every feature, step by step",
     "How to install and use Spendember: accounts, shared bills, dues, budgets, voice, widgets, reports, backup and app lock."),
    ("VOICE.md", "voice.html", "Voice phrasebook", "What you can say or type",
     "Example sentences for Spendember in English and Bengali: add a payment, ask a question or change something."),
    ("PRIVACY.md", "privacy.html", "Privacy and security", "What stays, and what is sent",
     "What Spendember stores, when it goes online, how backups are locked and what the app lock protects."),
    ("DEVELOPERS.md", "developers.html", "For developers", "Build, understand and extend",
     "How to build Spendember, how its ledger, voice rules, widgets and backups work, and how to contribute."),
]

# The pictures here show the design that came after this release. The download button says so until there is a newer one.
OLD_LOOK = (0, 6, 0)

FAQ = [
    ("Cost and account", [
        ("Is it free?", 'Yes. Spendember is free and open source under the GPL-3.0 licence. There are no ads and nothing to buy.'),
        ("Do I need an account?", "No. There is nothing to sign in to. Your entries stay on your phone, in an encrypted form."),
    ]),
    ("Your data", [
        ("Does it read my SMS or connect to my bank?", "No. It does neither. You add your payments yourself, by typing, by voice or with a widget. It also cannot send money."),
        ("Can it read my bank statement?", "Not yet. Work on this has started, but there is nothing to use on the screen so far."),
        ("What happens if I lose my phone?", 'Only a backup brings your data back, so save one outside the phone. <a href="docs.html#10-backup-and-restore">How to back up</a>'),
    ]),
    ("Voice", [
        ("Does voice work offline?", 'Yes. If your phone does not know Bengali offline, get the speech model in Settings. It is a download of 71&nbsp;MB, and it hears Bengali and English on the phone. Typing a sentence always works offline. <a href="docs.html#if-your-phone-does-not-know-bengali">Other ways</a>'),
    ]),
    ("Install", [
        ("Why is it not in the Play Store?", "It is published on GitHub. The app can look for new versions there, and your browser downloads them."),
        ("Is there an iPhone version?", "No. It needs a phone or tablet with Android 12 or newer."),
    ]),
]


def read(path):
    return Path(path).read_text(encoding="utf-8")


def size(path):
    data = path.read_bytes()[:24]
    assert data[:8] == b"\x89PNG\r\n\x1a\n", f"not a PNG: {path}"
    return struct.unpack(">II", data[16:24])


def shot_img(name, alt, folder="guide"):
    w, h = size(DOCS / "images" / folder / f"{name}.png")
    return (f'<img src="img/{folder}/{name}.png" alt="{html.escape(alt, quote=True)}" width="{w}" height="{h}" loading="lazy" decoding="async">')


def shell(page, home="", docs=False):
    """Puts in the parts that all pages share."""
    for part in ("theme", "icons", "nav", "foot"):
        text = read(SRC / f"parts/{part}.html").replace("{home}", home).replace('href=""', 'href="index.html"')
        text = text.replace("{docs}", ' aria-current="page"' if docs else "")
        page = page.replace(f"<!--{part.upper()}-->", text.strip())
    return page


def downloads(release):
    """The address of each file: the file itself, or the release page if it isn't known."""
    if not release:
        return {"APK": f"{REPO}/releases/latest", "APK32": f"{REPO}/releases/latest", "VERSION": "the newest version"}
    data = json.loads(read(release))
    urls = [a["url"] for a in data["assets"] if a["url"].startswith(f"{REPO}/releases/download/") and a["url"].endswith(".apk")]
    old = [u for u in urls if u.endswith("-armeabi-v7a.apk")]
    new = [u for u in urls if u not in old]
    assert len(old) == 1 and len(new) == 1, f"expected two APK files, found {urls}"
    return {"APK": html.escape(new[0], quote=True), "APK32": html.escape(old[0], quote=True),
            "VERSION": "version " + html.escape(data["tagName"].removeprefix("v"))}


def home_page(release):
    links = downloads(release)
    number = re.fullmatch(r"version (\d+)\.(\d+)\.(\d+)", links["VERSION"])
    old = not number or tuple(map(int, number.groups())) <= OLD_LOOK
    note = '<p class="fine">The pictures show the next version. This one still looks different.</p>' if number and old else ""
    faq = "\n".join(f'<div class="topic"><h3>{topic}</h3><div>' + "".join(f"<details name=faq><summary>{q}</summary><p>{a}</p></details>" for q, a in items) + "</div></div>" for topic, items in FAQ)
    faq = faq.replace("<details ", "<details open ", 1)
    page = read(SRC / "index.html")
    for part in ("try", "more"):
        page = page.replace(f"<!--{part.upper()}-->", read(SRC / f"parts/{part}.html").strip())
    # <!--SHOT name|description--> is a full screen from docs/images/site, <!--GUIDE ...--> a picture of the user guide.
    page = re.sub(r"<!--SHOT (\w+)\|(.+?)-->", lambda m: f'<figure class="phone">{shot_img(m[1], m[2], "site")}</figure>', page)
    page = re.sub(r"<!--GUIDE ([\w-]+)\|(.+?)-->", lambda m: f"<figure>{shot_img(m[1], m[2])}</figure>", page)
    for mark, text in {"FAQ": faq, "OLDLOOK": note, **links}.items():
        page = page.replace(f"<!--{mark}-->", text)
    return shell(page)


def slug(text, sep="-"):
    """Heading ids as GitHub makes them, so that links work both there and here."""
    return re.sub(r"[^\w\- ]", "", text.strip().lower()).replace(" ", sep)


def document(source):
    """One Markdown document as (contents, body)."""
    md = markdown.Markdown(extensions=["tables", "fenced_code", "toc", "sane_lists"],
                           extension_configs={"toc": {"slugify": slug}})
    text = read(DOCS / source)
    # A picture in the Markdown is an <img> on a line of its own.
    text = re.sub(r"(?m)^(<img [^>]+>)$", r"\n\1\n", text)
    # GitHub takes three spaces for a list inside a numbered step. This converter wants four, and a gap around it.
    text = re.sub(r"(?m)(?<!\n)\n((?:   - .*\n)+)", lambda m: "\n\n" + re.sub(r"(?m)^   -", "    -", m[1]) + "\n", text)
    body = md.convert(text)
    assert not re.search(r"<(p|li)>[^<]*\n?\s- <strong>", body), f"{source}: a list was not recognised"
    # The sidebar replaces the written table of contents.
    body = re.sub(r'<h2 id="contents">.*?(?=<hr />)', "", body, count=1, flags=re.S).replace("<hr />", "")

    pages = {name: page for name, page, *_ in BOOKS}

    def link(m):
        url = html.unescape(m[1])
        if re.match(r"(https?:|#|mailto:)", url):
            return m[0]
        path, _, frag = url.partition("#")
        frag = "#" + frag if frag else ""
        if path in pages:
            return f'href="{pages[path]}{frag}"'
        full = (DOCS / path).resolve()
        assert full.exists(), f"broken link in {source}: {url}"
        kind = "tree" if full.is_dir() else "blob"
        return f'href="{REPO}/{kind}/main/{full.relative_to(ROOT).as_posix()}{frag}"'
    body = re.sub(r'href="([^"]+)"', link, body)

    def picture(m):
        name = Path(re.search(r'src="images/guide/([^"]+)"', m[1])[1]).stem
        alt = html.unescape(re.search(r'alt="([^"]*)"', m[1])[1])
        w, h = size(DOCS / "images/guide" / f"{name}.png")
        return (f'<button type="button" class="shot {"wide" if w > h * .7 else "tall"}" aria-label="Enlarge picture: '
                f'{html.escape(alt, quote=True)}">{shot_img(name, alt)}</button>')
    body = re.sub(r"(?:<p>)?\s*<img ([^>]+)>\s*(?:</p>)?", picture, body)

    body = re.sub(r"<blockquote>\s*<p>\[!(\w+)\]\s*(?:<br />)?", lambda m: f'<blockquote class="note" data-kind="{m[1].capitalize()}"><p>', body)
    body = body.replace("<table>", '<div class="tw" tabindex="0" role="region" aria-label="Table"><table>').replace("</table>", "</table></div>")
    body = body.replace("<th></th>", "<td></td>")

    parts = []

    def heading(m):
        level, hid, inner = m[1], m[2], m[3]
        plain = html.unescape(re.sub(r"<[^>]+>", "", inner))
        num = re.match(r"(\d+)\.\s+", inner) if level == "2" else None
        text = inner[num.end():] if num else inner
        short = re.sub(r"^\d+\.\s+", "", plain) if num else plain
        if level == "2":
            parts.append((hid, plain, []))
        else:
            parts[-1][2].append((hid, plain))
        stamp = f'<span class="part">Part {num[1]}</span>' if num else ""
        return (f'<h{level} id="{hid}" data-title="{html.escape(plain, quote=True)}">{stamp}{text}'
                f'<a class="hl" href="#{hid}" aria-label="Link to: {html.escape(short, quote=True)}">#</a></h{level}>')
    body = re.sub(r'<h([23]) id="([^"]+)">(.*?)</h\1>', heading, body, flags=re.S)

    # Previous and next at the end of each part.
    chunks = re.split(r"(?=<h2 )", body)
    assert len(chunks) == len(parts) + 1, f"{source}: headings do not match"
    for i in range(len(parts)):
        prev = f'<a href="#{parts[i-1][0]}"><small>Previous</small>{html.escape(parts[i-1][1])}</a>' if i else ""
        nxt = f'<a href="#{parts[i+1][0]}"><small>Next</small>{html.escape(parts[i+1][1])}</a>' if i + 1 < len(parts) else ""
        chunks[i + 1] += f'<nav class="turn" aria-label="Previous and next part">{prev}{nxt}</nav>\n'
    toc = "<ol>" + "".join(
        f'<li><a href="#{h}">{html.escape(t)}</a>'
        + ("<ul>" + "".join(f'<li><a href="#{a}">{html.escape(b)}</a></li>' for a, b in subs) + "</ul>" if subs else "") + "</li>"
        for h, t, subs in parts) + "</ol>"
    return toc, "".join(chunks)


def docs_page(source, page, name, about, description):
    toc, body = document(source)
    books = "".join(f'<a href="{p}"{" aria-current=page" if p == page else ""}>{n}<small>{a}</small></a>' for _, p, n, a, _ in BOOKS)
    text = read(SRC / "docs.html").replace("{title}", f"{name} · Spendember").replace("{description}", html.escape(description, quote=True))
    return shell(text, home="index.html", docs=True).replace("<!--BOOKS-->", books).replace("<!--TOC-->", toc).replace("<!--CONTENT-->", body)


def check(pages):
    """Every link inside the site has to lead somewhere."""
    ids = {name: set(re.findall(r'\bid="([^"]+)"', text)) for name, text in pages.items()}
    for name, text in pages.items():
        assert not re.search(r"<!--[A-Z0-9]+( [^>]*)?-->|\{(home|docs|title|description)\}", text), f"{name}: a placeholder was left"
        for url in re.findall(r'(?:href|src)="([^"]+)"', text):
            if re.match(r"(https?:|mailto:|data:)", url):
                continue
            path, _, frag = html.unescape(url).partition("#")
            if path and path not in pages:
                assert (DIST / path).exists(), f"{name}: missing file {path}"
            elif frag:
                assert frag in ids[path or name], f"{name}: no place called #{frag} in {path or name}"


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--release", type=Path, metavar="release.json", help="link the download buttons to the files of this release")
    args = ap.parse_args()
    pages = {"index.html": home_page(args.release), **{book[1]: docs_page(*book) for book in BOOKS}}  # fail before touching dist
    if DIST.exists():
        shutil.rmtree(DIST)
    for d in ("css", "js", "fonts", "img"):
        shutil.copytree(SRC / d, DIST / d)
    shutil.copytree(DOCS / "images/guide", DIST / "img/guide")
    # Only the full screens that the home page has. The 3D story uses the same files.
    screens = set(re.findall(r'img/site/([\w-]+\.png)', pages["index.html"]))
    missing = {f"{n}.png" for n in re.findall(r"'(\w+)'", re.search(r"const SHOWN = \[(.*?)\]", read(SRC / "js/scene.js"))[1])} - screens
    assert not missing, f"scene.js shows screens that index.html does not have: {missing}"
    (DIST / "img/site").mkdir()
    for name in sorted(screens):
        shutil.copy(DOCS / "images/site" / name, DIST / "img/site")
    check(pages)
    for name, page in pages.items():
        (DIST / name).write_text(page, encoding="utf-8", newline="\n")
    print(f"built {DIST}")


if __name__ == "__main__":
    main()
