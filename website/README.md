# Website

The site at https://snehangshu2002.github.io/spendember/ in plain HTML, CSS and JavaScript.

```powershell
pip install markdown==3.6
python website/build.py
python -m http.server 8765 --directory website/dist
```

Then open http://localhost:8765. Opened as a file, the home page shows its still version, because browsers load no JavaScript modules from files.

| To change | Edit |
|---|---|
| Documentation | `docs/GUIDE.md`, `VOICE.md`, `PRIVACY.md`, `DEVELOPERS.md` |
| Pictures in the documentation, and the widgets | `docs/images/guide/`, with invented data only |
| Screens on the phone of the home page | `docs/images/site/`, dark, all in one size of 1080 x 2340 |
| Text of the home page | `website/src/index.html` and `website/src/parts/`, and the questions at the top of `build.py` |
| Type and colours | `website/src/css/site.css`. The colours are those of the app |
| The 3D story | `website/src/js/`, see below |

`website/dist` is made by the build. Do not edit it. The build stops at a broken link or a missing picture.

## Type

Headlines are in Schibsted Grotesk, semibold. Everything else is in Inter. Both are under the SIL Open Font License, with the licences beside them in `src/fonts/`. The files hold only Latin letters and the rupee sign. Bengali comes from the reader's own fonts.

## The 3D story

The home page is a finished, still page without it. The story starts only with WebGL 2, a window at least 560 pixels high, and motion allowed in the system. If anything fails, the still page stays.

| File | What it does |
|---|---|
| `scene.js` | Turns the place on the page into a chapter, and works out every pose from it. `WIDE` and `TALL` are the poses for a wide window and for a phone, `WAY` is how the phone gets from one chapter to the next |
| `cards.js`, `phone.js`, `back.js` | The cards, the phone and its back |
| `widgets.js` | How the six widgets take their places while the page scrolls |
| `room.js` | What metal and glass reflect, worked out once and kept in `img/room.bin.gz` |

- Scrolling is the clock. Only the cards come in by themselves, once, when the page opens. Nothing is drawn while nothing changes.
- The text only fades in and out. It stays readable without the scene.
- After changing a picture in `docs/images/site/`, check `FLY` and `DOCK` in `scene.js`. They say which panels come out of each screen, and where the account card is on Home. The amounts in `ACCOUNTS` in `cards.js` and in the sum in `index.html` should be those of the pictures.
- `src/img/cards.webp` and `social.png` are pictures of the opening.
- [three.js](https://threejs.org) is a copy in `src/js/three/`, with its licence and version.

## The parts to try

The phone under "Try it before you install it." and the six widgets are drawn in HTML and share one example ledger. What is saved in one shows in the other. The amounts are invented, and a reload clears them.

| File | What it does |
|---|---|
| `ledger.js` | The example ledger, in whole paise and with the rules of `docs/PLAN.md`. All figures come from here. `START` should be the amounts in the pictures |
| `try.js`, `try-phone.js`, `try-say.js` | The controls, the screens of the phone, and the example sentences, which are cases of the app's own tests |
| `more.js`, `more-widgets.js` | The home screen with the widgets, and the amounts beside "What it does" |

Without JavaScript, `src/parts/try.html` shows a finished example and `widgets.png` stands in for the widgets.

[pages.yml](../.github/workflows/pages.yml) publishes the site after a change on `main` and after each release. The site loads nothing from other addresses, sets no cookies and counts no visits.
