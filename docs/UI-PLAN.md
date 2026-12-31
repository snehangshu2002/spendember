# UI plan: Ember

> Replaced on 31 December 2026 by the obsidian design. See section 7 of [PLAN.md](PLAN.md). Kept for its reasons and references.

How Spendember changes from flat paper cards with pen lines to dark, lit, three-dimensional surfaces. Based on seven reference designs chosen on 31 December 2026.

## 1. The idea

**A dark room with one ember in it.** The app's name gives the light source. One warm glow sits behind the most important thing on each screen, and everything else is lit by it: cards are brighter on the edge that faces the glow and fall into black on the other side.

Only two things are truly 3D: **your account cards** and **a rupee coin of polished ember metal**. Everything around them stays quiet, so that these two are what people remember.

### What is taken from the references

| Reference | Taken | Left out |
|---|---|---|
| 1. MasterCard, orange | Glow behind the cards, peach card, chart bubble | Photos of people, brand logos |
| 2 and 6. CRED | Fan of three cards rising from a black tray, large centred balance, colour gradients | Slanted tabs, coins and rewards |
| 3. Sajibur | Orange gradient on the chosen pill and bar, thin light edge on panels | Number pad (the phone's keyboard works in Bengali too) |
| 4. Spending analytics | Ring with one slice pulled out, small category rings | Tilted text |
| 5. Wallet | Half-circle gauge, floating bar where the chosen tab opens to show its name | Square bar chart |
| 7. Xavier | Light version of the same design, thin rounded rows | Coloured blur in the corner |

### What stays from today's app

The orange `#FF6B1A`, the name, all wording, every feature and the light and dark switch.

### What goes, on every screen

The clay coin, pen outlines, hard shadows, slanted serif titles, typewriter notes and line drawings. No screen keeps the old look: tabs, forms, details, settings, backup, lock, the voice box, the quick entry box and the widgets all change.

## 2. Colours

| Name | Dark | Light | Use |
|---|---|---|---|
| Surface | `#000000` | `#F4F2EE` | The page |
| Panel | `#161412` | `#FFFFFF` | Cards |
| Field | `#25211E` | `#EAE6DF` | Inputs, unchosen pills |
| Text | `#FFFFFF` | `#14120E` | |
| Muted | `#A8A099` | `#5E594E` | Second line |
| Ember | `#FF8A3D` to `#F2560D` | same | Main action, the chosen thing |
| Edge | white at 10% | black at 9% | Thin line where light meets a card |

Account cards take a colour from their kind, so the same account always looks the same:

| Kind | Gradient |
|---|---|
| Bank | Mint `#A5F58C`, cyan `#54DDE6`, blue `#3FA9E8` |
| Wallet | Peach `#FFE0CC`, coral `#FF9A70` |
| Cash | Sand `#FFCE7A`, orange `#FF8636` |
| A second one of a kind | Orchid `#F0A0FF`, violet `#A47BFF` |

Text on them is always near black. `ContrastTest` checks every pair at 4.5 to 1.

## 3. Screens

### Home

```
 spendember              (settings) (sun)
              Available now
              ₹73,471                    64 sp, counts up
       ₹305 today, ₹17,964 this month    opens Reports
        . . . glow . . . . . . .
      /‾‾‾‾\ /‾‾‾‾‾‾‾‾‾‾‾‾\ /‾‾‾‾\
     / cash || SBI Savings || UPI  \     3D fan, swipe to turn
     |      || ₹61,200     ||      |
     |______||___/‾‾‾‾‾\___||______|     black tray, one dot per card
 [ Amit is late with ₹300            > ]
 [ Safe to spend     (  gauge  )       ]
 [ Your dues                           ]
 [ Recent entries                      ]
        ( Home )  o  o  o  o             floating bar
```

- The cards are the **real accounts with real balances**. Tapping the front one opens Accounts.
- With no accounts, the coin takes the place of the fan.
- With a large font setting, the fan becomes a plain list, as today's layout does.

### Other screens

| Screen | Change |
|---|---|
| Entries | Rounded rows with a round direction mark: arrow in, arrow out, transfer |
| Plan | Gauge of what is left after dues and repeating payments; budgets as glowing bars |
| People | What to receive and to pay on top, then rows with round initials |
| Accounts | Each account shown as its own card, tilting under the finger |
| Reports | Chosen bar in ember with a bubble above it; categories as a ring, the chosen slice pulled out |
| Add, edit, budget, repeating, count cash | Large centred amount, soft fields, orange edge on the one in use, orange pill at the bottom |
| Entry and person details | Amount as the main thing on top, facts in rounded rows below |
| Settings, backup, lock | Grouped rounded rows, round icon buttons |
| Voice box, quick entry box | Dark sheet, glowing microphone, round number keys |
| Widgets | Same black panels, orange pills and colours |
| Opening | The coin turns in space, its light spreads, and the light becomes Home's glow |

Every chart shows figures the app already works out. Nothing is drawn only for looks.

## 4. Motion

Three rules:

1. **Things have weight.** Springs, not fades. A card that is thrown further turns further.
2. **Motion answers a touch.** Only the opening and the first view of Home play by themselves, and only once.
3. **Amounts can be read within a second**, whatever is moving.

| What | Starts when | How | Time or spring |
|---|---|---|---|
| Card fan opens | Home first appears | Cards rise from the tray and turn out to ±14° | Spring 0.68 / 220, 70 ms apart |
| Fan turns | Sideways swipe | Each card follows the finger: turn, depth and height come from its distance to the front | Follows the finger, then spring 0.8 / 260 |
| Card tilts | Phone is tilted | Up to 7° both ways, and a shine moves across it | Smoothed over 120 ms |
| Coin turns | Touch | Full turn with a visible thick edge | Spring 0.6 / 60 |
| Balance | Opens or changes | Counts from the old amount to the new | 900 ms, slows at the end |
| Glow | Home first appears | Grows from the tray | 1,100 ms |
| Tab bar | Tab changes | The ember pill slides and opens to show the name | Follows the page |
| Press | Finger down | Card sinks to 97% and its edge brightens | Spring 0.55 / 1,500 |
| Gauge and bars | First seen | Fill from zero | 800 ms |
| Ring slice | Tap | Slides 8 dp outwards, others dim | Spring 0.6 / 300 |
| Screen opens | Navigation | Slides in from a fifth of the width, old one sinks back | 320 ms |

**Phone settings:** with "Remove animations" on, everything is shown finished and the tilt is off. The tilt sensor only runs while the fan is on the screen.

## 5. How the 3D is made

| Part | Made with | Why |
|---|---|---|
| Card fan, tilt, shine | Compose `graphicsLayer`: turn, camera distance, depth order | Real perspective on live text, no new library, sharp at any size |
| Coin | Drawn metal face with layers behind it for the edge | Has thickness from every side, is sharp at any size, and its shine follows the tilt |
| Glow | Radial gradient | Costs almost nothing, works on every phone from Android 12 |
| Empty screens | Three glass tiles with the screen's icon | Same material as the rest, no picture files |

No picture files, no new library, no new address and no new permission.

### Google Flow

Clay pictures were tried on 31 December 2026 and dropped: none of the references use them, and they looked old beside the cards. Flow is a better fit for pictures outside the app, such as a launch video or the website.

## 6. Order of work

| Step | Content | Done when |
|---|---|---|
| 1 | Colours, cards, buttons, fields | Every screen has the new look, contrast test passes |
| 2 | Home: balance, card fan, glow, coin | Swiping is smooth and all figures match the old Home |
| 3 | Floating tab bar | All five tabs reachable, names read aloud |
| 4 | Gauge, bars, ring | Figures equal the old Reports and Plan |
| 5 | Every other screen: forms, details, settings, backup, lock, voice, quick entry | No old outline, font or shadow is left |
| 6 | Widgets, guide pictures, website | Match the app |

Checked at each step: dark and light, a large font, animations off, unit tests.
