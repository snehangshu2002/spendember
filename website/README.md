# Website

The site at https://snehangshu2002.github.io/spendember/ in plain HTML, CSS and JavaScript. It has the style of the [NoteDeck website](https://snehangshu2002.github.io/notedeck/).

```powershell
pip install markdown==3.6
python website/build.py
python -m http.server 8765 --directory website/dist
```

Then open http://localhost:8765.

| To change | Edit |
|---|---|
| Documentation | `docs/GUIDE.md`, `VOICE.md`, `PRIVACY.md`, `DEVELOPERS.md` |
| Pictures of the app | `docs/images/guide/`, with invented data only |
| Home page | `website/src/index.html`, and the lists at the top of `build.py` |
| Look and animation | `website/src/css/` and `website/src/js/` |

`website/dist` is made by the build. Do not edit it. The build stops at a broken link or a missing picture.

[pages.yml](../.github/workflows/pages.yml) publishes the site after a change on `main` and after each release. The site loads nothing from other addresses, sets no cookies and counts no visits.
