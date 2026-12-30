---
version: alpha
name: OneMore
description: "Dark, calm and readable from across a gym. Free rep counter and form checker for Android and the web."
colors:
  primary: "{colors.accent}"
  bg: "#000000"
  card: "#12161f"
  well: "#0b0e14"
  tint: "#16294d"
  divider: "#262e3c"
  disabled: "#232a37"
  outline: "#56617a"
  text: "#f3f6fc"
  quiet: "#a6b0c3"
  on-tint: "#cfe0ff"
  on-tint-quiet: "#b9cdf5"
  accent: "#5b9dff"
  on-accent: "#00183d"
  glow-from: "#1b6ef3"
  glow-to: "#2b45d4"
  on-glow: "#ffffff"
  ring: "#4a86f7"
  wrong: "#ff5a4f"
  ai: "#ffffff"
  on-ai: "#12307a"
  ai-spark: "#1b6ef3"
  tag-ink: "#0b0e14"
  changed: "#8db9ff"
  changed-row: "#0f1f3d"
  changed-edge: "#4a7fd6"
  new: "#7ee2a8"
  new-row: "#0f2219"
  new-edge: "#3f8f64"
  problem: "#ff8178"
  problem-row: "#2a1213"
  problem-edge: "#b04a45"
  removed: "#a6b0c3"
  removed-row: "#0b0d12"
  removed-edge: "#2b3342"
  undo: "rgba(255,255,255,.14)"
  nav-glass: "rgba(150,180,235,.16)"
  nav-edge: "rgba(255,255,255,.28)"
  nav-text: "#c3cddf"
  nav-ink: "#14203a"
  soon: "#33415f"
  on-soon: "#eaf0fb"
  soon-edge: "rgba(255,255,255,.26)"
  muscle: "#5b9dff"
  muscle-some: "#33588f"
  muscle-off: "#2b3342"
  muscle-on-glow: "#ffffff"
  muscle-some-on-glow: "#a9c4ff"
  muscle-off-on-glow: "rgba(9,25,84,.55)"
  figure: "#8c97a4"
  figure-gear: "#59636e"
  figure-cable: "#6b7580"
typography:
  title:
    fontFamily: Figtree
    fontSize: 32px
    fontWeight: 700
    lineHeight: 1.16
    fontFeature: '"tnum"'
  cue:
    fontFamily: Figtree
    fontSize: 30px
    fontWeight: 700
    lineHeight: 1.2
    fontFeature: '"tnum"'
  exercise-title:
    fontFamily: Figtree
    fontSize: 20px
    fontWeight: 700
    lineHeight: 1.2
    fontFeature: '"tnum"'
  brand:
    fontFamily: Figtree
    fontSize: 20px
    fontWeight: 600
    lineHeight: 1.2
    fontFeature: '"tnum"'
  tile-title:
    fontFamily: Figtree
    fontSize: 18px
    fontWeight: 700
    lineHeight: 1.2
    fontFeature: '"tnum"'
  heading:
    fontFamily: Figtree
    fontSize: 18px
    fontWeight: 600
    lineHeight: 1.25
    fontFeature: '"tnum"'
  item:
    fontFamily: Figtree
    fontSize: 17px
    fontWeight: 600
    lineHeight: 1.25
    fontFeature: '"tnum"'
  body:
    fontFamily: Figtree
    fontSize: 16px
    fontWeight: 400
    lineHeight: 1.45
    fontFeature: '"tnum"'
  small:
    fontFamily: Figtree
    fontSize: 15px
    fontWeight: 400
    lineHeight: 1.35
    fontFeature: '"tnum"'
  label:
    fontFamily: Figtree
    fontSize: 14px
    fontWeight: 400
    lineHeight: 1.3
    fontFeature: '"tnum"'
  count:
    fontFamily: Figtree
    fontSize: 44px
    fontWeight: 700
    lineHeight: 1
    fontFeature: '"tnum"'
  value:
    fontFamily: Figtree
    fontSize: 24px
    fontWeight: 700
    lineHeight: 1.2
    fontFeature: '"tnum"'
  button-main:
    fontFamily: Figtree
    fontSize: 19px
    fontWeight: 700
    lineHeight: 1.2
    fontFeature: '"tnum"'
  button-icon:
    fontFamily: Figtree
    fontSize: 17px
    fontWeight: 600
    lineHeight: 1.2
    fontFeature: '"tnum"'
  button:
    fontFamily: Figtree
    fontSize: 16px
    fontWeight: 600
    lineHeight: 1.2
    fontFeature: '"tnum"'
  tag:
    fontFamily: Figtree
    fontSize: 13px
    fontWeight: 700
    lineHeight: 18px
    fontFeature: '"tnum"'
  nav:
    fontFamily: Figtree
    fontSize: 13px
    fontWeight: 400
    lineHeight: 16px
    letterSpacing: 0.1px
    fontFeature: '"tnum"'
  soon-tag:
    fontFamily: Figtree
    fontSize: 11px
    fontWeight: 500
    lineHeight: 18px
    letterSpacing: 0.2px
    fontFeature: '"tnum"'
rounded:
  card: 28px
  in-8: 20px
  in-12: 16px
  in-16: 12px
  in-row: 10px
  thumb: 14px
  nav: 33px
  nav-item: 26px
  full: 99px
spacing:
  space-2: 2px
  space-4: 4px
  space-6: 6px
  space-8: 8px
  space-10: 10px
  space-12: 12px
  space-14: 14px
  space-16: 16px
  space-18: 18px
  space-20: 20px
  space-24: 24px
omitted:
  - section: motion
    reason: "No fixed timings yet. See the Motion section."
components:
  button-main:
    backgroundColor: "{colors.glow-from}"
    textColor: "{colors.on-glow}"
    typography: "{typography.button-main}"
    rounded: "{rounded.full}"
    height: 58px
  button:
    backgroundColor: "{colors.tint}"
    textColor: "{colors.on-tint}"
    typography: "{typography.button}"
    rounded: "{rounded.full}"
    height: 48px
  button-ai:
    backgroundColor: "{colors.ai}"
    textColor: "{colors.on-ai}"
    typography: "{typography.button-icon}"
    rounded: "{rounded.full}"
    height: 48px
  button-disabled:
    backgroundColor: "{colors.disabled}"
    textColor: "{colors.quiet}"
    rounded: "{rounded.full}"
    height: 58px
  card:
    backgroundColor: "{colors.card}"
    textColor: "{colors.text}"
    rounded: "{rounded.card}"
    padding: "{spacing.space-20}"
  panel:
    backgroundColor: "{colors.tint}"
    textColor: "{colors.on-tint-quiet}"
    rounded: "{rounded.card}"
  text-box:
    backgroundColor: "{colors.well}"
    textColor: "{colors.text}"
    typography: "{typography.body}"
    rounded: "{rounded.in-16}"
  switch-on:
    backgroundColor: "{colors.accent}"
    textColor: "{colors.on-accent}"
    rounded: "{rounded.full}"
  soon-tag:
    backgroundColor: "{colors.soon}"
    textColor: "{colors.on-soon}"
    typography: "{typography.soon-tag}"
    rounded: "{rounded.full}"
  tag-changed:
    backgroundColor: "{colors.changed}"
    textColor: "{colors.tag-ink}"
    typography: "{typography.tag}"
    rounded: "{rounded.full}"
  row-changed:
    backgroundColor: "{colors.changed-row}"
    textColor: "{colors.text}"
    rounded: "{rounded.in-8}"
  tag-new:
    backgroundColor: "{colors.new}"
    textColor: "{colors.tag-ink}"
    typography: "{typography.tag}"
    rounded: "{rounded.full}"
  row-new:
    backgroundColor: "{colors.new-row}"
    textColor: "{colors.text}"
    rounded: "{rounded.in-8}"
  tag-problem:
    backgroundColor: "{colors.problem}"
    textColor: "{colors.tag-ink}"
    typography: "{typography.tag}"
    rounded: "{rounded.full}"
  row-problem:
    backgroundColor: "{colors.problem-row}"
    textColor: "{colors.text}"
    rounded: "{rounded.in-8}"
  tag-removed:
    backgroundColor: "{colors.removed}"
    textColor: "{colors.tag-ink}"
    typography: "{typography.tag}"
    rounded: "{rounded.full}"
  row-removed:
    backgroundColor: "{colors.removed-row}"
    textColor: "{colors.text}"
    rounded: "{rounded.in-8}"
---

# OneMore design

**See it drawn: [OneMore design system](https://claude.ai/artifact/JBjepfUjheLLyMyJVBrE27)**, with every colour, text style and component. That page and this file hold the same rules and values. Change both together, in the same sitting, and keep each linking to the other.

## Overview

OneMore counts your reps through the phone's camera and tells you which body part to correct. People use it in a gym, two or three metres from the phone, with their hands full. So every screen is **dark, calm and readable from far away**, and shows one thing to do next.

- **One main action.** Each screen has at most one `glow` button.
- **Colour has a job.** Blue is OneMore and good form. Red means something needs attention. A white button means AI, with one exception: Continue on the Workout in progress card. Don't use any of them as decoration.
- **The figure is the star of a set.** Nothing sits on top of it. The camera picture stays hidden unless the person asks for it.
- **Same on both.** The Android app and the website use the same values. 1px here is 1dp for sizes and 1sp for text on Android.
- **Dark only.** There is no light theme.

## Colors

| Name | Value | Use |
| --- | --- | --- |
| `bg` | `#000000` | Every screen's background. True black, so an OLED screen switches those pixels off. |
| `card` | `#12161f` | Cards, routine tiles and exercise lists, on `bg`. |
| `well` | `#0b0e14` | Text boxes and the Before and After panel, inside a `card` or a change row. |
| `tint` | `#16294d` | Standard buttons, thumbnails, the panels during a set and the track of the rep ring. |
| `divider` | `#262e3c` | The 1px line between rows of one list. Decoration only, so it is allowed to be faint. |
| `disabled` | `#232a37` | A main button that can't be pressed yet. Its text is `quiet` and says why. |
| `outline` | `#56617a` | The 1.5px edge of a secondary answer, such as Leave it out. Its text carries the meaning, not the edge. |
| `text` | `#f3f6fc` | Main text, on `bg`, `card`, `well` and `tint`. |
| `quiet` | `#a6b0c3` | Second lines, hints and dates, on `bg`, `card`, `well` and the change rows. Also the edge of a text box. |
| `on-tint` | `#cfe0ff` | Text and icons of a standard button, on `tint`. |
| `on-tint-quiet` | `#b9cdf5` | Labels under a number, such as Target, on `tint`. |
| `accent` | `#5b9dff` | OneMore blue: links, exercise numbers, working muscles, good form and the chosen side of a switch. Text on `bg` and `card`. |
| `on-accent` | `#00183d` | Text and icons on `accent`. |
| `glow-from` | `#1b6ef3` | Start of the `glow` gradient. |
| `glow-to` | `#2b45d4` | End of the `glow` gradient. |
| `on-glow` | `#ffffff` | Text on `glow`. |
| `ring` | `#4a86f7` | The done part of the rep ring, over a `tint` track. |
| `wrong` | `#ff5a4f` | Something needs correcting now: the body part and the cue during a set, and delete actions. Never decoration. |
| `ai` | `#ffffff` | Fill of the Change with AI button. The one other white button is Continue on the Workout in progress card. |
| `on-ai` | `#12307a` | Text on `ai`. |
| `ai-spark` | `#1b6ef3` | The spark icon on `ai`. |
| `tag-ink` | `#0b0e14` | Text on all four change tags. |
| `changed` | `#8db9ff` | Changed tag, and the word After. |
| `changed-row` | `#0f1f3d` | Fill of a changed row. |
| `changed-edge` | `#4a7fd6` | 1.5px edge of a changed row. |
| `new` | `#7ee2a8` | New tag. |
| `new-row` | `#0f2219` | Fill of a new row. |
| `new-edge` | `#3f8f64` | 1.5px edge of a new row. |
| `problem` | `#ff8178` | Problem tag. |
| `problem-row` | `#2a1213` | Fill of a row with a problem. |
| `problem-edge` | `#b04a45` | 1.5px edge of a row with a problem. |
| `removed` | `#a6b0c3` | Removed tag. |
| `removed-row` | `#0b0d12` | Fill of a removed row. |
| `removed-edge` | `#2b3342` | 1.5px edge of a removed row. Faint on purpose; the tag and the crossed out name say it. |
| `undo` | `rgba(255,255,255,.14)` | Fill of an Undo button on a change row, with `on-glow` text. |
| `nav-glass` | `rgba(150,180,235,.16)` | Fill of the floating nav, over the `nav-blur` effect. |
| `nav-edge` | `rgba(255,255,255,.28)` | 1px edge of the floating nav. |
| `nav-text` | `#c3cddf` | Icons and names of the tabs that aren't selected. |
| `nav-ink` | `#14203a` | Icon and name of the selected tab, on `frost`. |
| `soon` | `#33415f` | Fill of the Soon and Coming soon tags. |
| `on-soon` | `#eaf0fb` | Text on `soon`. |
| `soon-edge` | `rgba(255,255,255,.26)` | 1px inside edge of the Soon tag. |
| `muscle` | `#5b9dff` | Body map on a card: a muscle the routine mainly trains. |
| `muscle-some` | `#33588f` | Body map on a card: a muscle it trains a little. |
| `muscle-off` | `#2b3342` | Body map on a card: everything else. |
| `muscle-on-glow` | `#ffffff` | Body map on `glow`: mainly trained. |
| `muscle-some-on-glow` | `#a9c4ff` | Body map on `glow`: trained a little. |
| `muscle-off-on-glow` | `rgba(9,25,84,.55)` | Body map on `glow`: everything else. |
| `figure` | `#8c97a4` | The exercise figure's body. Working parts are `accent`, a part to correct is `wrong`. |
| `figure-gear` | `#59636e` | Benches, bars and weights beside the figure. |
| `figure-cable` | `#6b7580` | Cables beside the figure. |

### Gradients

| Name | Value | Use |
| --- | --- | --- |
| `glow` | `linear-gradient(120deg,#1b6ef3,#2b45d4)` | The one main action on a screen, and the blue card at the top of a routine. |
| `halo` | `radial-gradient(closest-side,rgba(91,157,255,.26),rgba(91,157,255,0))` | Behind the figure while form is good. |
| `halo-wrong` | `radial-gradient(closest-side,rgba(255,90,79,.26),rgba(255,90,79,0))` | Behind the figure while something needs correcting. |
| `frost` | `linear-gradient(180deg,rgba(222,232,250,.86),rgba(196,210,236,.76))` | The selected tab in the nav, under the grain picture. |

Rules:

- Text on `glow` is always `on-glow`, never `quiet` or `accent`.
- Never tell two things apart by colour alone. Every change tag has a word, a removed name is also crossed out, and a correction is also written and spoken.
- Every text pair named above has a contrast of at least 4.5 to 1. Check any new pair before using it.

## Typography

**Figtree** for everything, in weights 400, 500, 600 and 700. It is one variable font file under the SIL Open Font License, so ship its `OFL.txt` too.

| Name | Size | Line height | Weight | Use |
| --- | --- | --- | --- | --- |
| `title` | 32px | 1.16 | 700 | The page title, one on each page, and the routine name on the blue card. 36px on a wide website screen. |
| `cue` | 30px | 1.2 | 700 | What the app is telling you during a set. Read from 2 to 3 metres away. |
| `exercise-title` | 20px | 1.2 | 700 | The exercise name at the top during a set. |
| `brand` | 20px | 1.2 | 600 | The name beside the logo. |
| `tile-title` | 18px | 1.2 | 700 | A routine's name on its tile. |
| `heading` | 18px | 1.25 | 600 | The heading inside a card. |
| `item` | 17px | 1.25 | 600 | An exercise's name in a list. |
| `body` | 16px | 1.45 | 400 | Normal text. |
| `small` | 15px | 1.35 | 400 | Second lines and hints, in `quiet`. The smallest size for a sentence. |
| `label` | 14px | 1.3 | 400 | The word under the rep count. |
| `count` | 44px | 1 | 700 | The rep count inside the ring. |
| `value` | 24px | 1.2 | 700 | The number in a panel during a set. |
| `button-main` | 19px | 1.2 | 700 | The one main action. |
| `button-icon` | 17px | 1.2 | 600 | Change with AI and New routine, which have an icon as tall as their text. |
| `button` | 16px | 1.2 | 600 | Every other button. |
| `tag` | 13px | 18px | 700 | Changed, New, Problem and Removed. |
| `nav` | 13px | 16px | 400 | Tab names. The selected one is 600. |
| `soon-tag` | 11px | 18px | 500 | Only the Soon tag on the nav. |

- Turn on **tabular numbers** everywhere (`tnum`, or `font-variant-numeric: tabular-nums`), so reps, weights and timers don't jump as they change.
- No sentence is smaller than 15px. Only labels, tags and tab names go below that, and nothing goes below 11px.
- On Android, sizes are `sp`, so they grow when someone sets larger text. Let rows get taller; don't cut the text off.

## Layout

| Name | Value | Use |
| --- | --- | --- |
| `space-2` | `2px` | Between a name and its second line. |
| `space-4` | `4px` | Between rows that have their own fill. Padding of a two way switch. |
| `space-6` | `6px` | Padding of the nav. Between the front and back body maps on a tile. |
| `space-8` | `8px` | Padding of a card that holds rows. Between parts of a tile. |
| `space-10` | `10px` | Between buttons side by side, and padding of a row inside a card. |
| `space-12` | `12px` | Between cards and between sections of a page. Padding of a tile. |
| `space-14` | `14px` | Side padding of an exercise list. |
| `space-16` | `16px` | Edge of the screen, and padding of a card that holds a text box. |
| `space-18` | `18px` | Side padding of a button, and padding of the blue card. |
| `space-20` | `20px` | Padding of a card that holds only text. |
| `space-24` | `24px` | Left padding of the blue card. |

- One column on a phone, with 16px at each edge. Routine tiles are two across.
- On a wide screen the content is at most 1040px, and tiles are three across.
- A page scrolls under the floating nav or the Start workout button. Leave enough room at the end for the last card to clear it.

### Sizes

| Name | Value | Use |
| --- | --- | --- |
| `size-touch` | `48px` | The least height and width of anything you can tap. |
| `size-button-wide` | `52px` | Pause and Finish set, tapped mid workout. |
| `size-button-main` | `58px` | The main action on a page. |
| `size-button-start` | `66px` | Start workout inside a routine, the same height as the nav it replaces. |
| `size-nav` | `66px` | Height of the floating nav, and its width when it shrinks to Home. |
| `size-nav-item` | `52px` | Height of one tab. |
| `size-thumb` | `48px` | The exercise picture in a list, with 3px padding. |
| `size-ring` | `118px` | The rep ring. Its line is 13px thick. |
| `size-icon-nav` | `24px` | Nav icons. 26px when only Home shows. |
| `size-icon-button` | `20px` | Icons on 16px buttons: camera, copy, paste. |
| `size-icon-text` | `15px` | Icons on 17px buttons, as tall as the text, 9px from it. |
| `size-wide` | `1040px` | Widest the content gets on a computer. |

## Elevation & Depth

Screens are flat. A card stands out from the black by its own colour, not by a shadow. Only the floating nav has depth, because content scrolls behind it.

| Name | Value | Use |
| --- | --- | --- |
| `nav-shadow` | `inset 0 1px 0 rgba(255,255,255,.28),0 10px 28px rgba(0,0,0,.45)` | Only the floating nav. |
| `frost-shadow` | `inset 0 0 0 1px rgba(255,255,255,.35),inset 0 1px 0 rgba(255,255,255,.7)` | Only the selected tab. |

| Name | Value | Use |
| --- | --- | --- |
| `nav-blur` | `blur(9px) saturate(1.7)` | The glass of the floating nav. Android 11 and older, and browsers without it, can't blur, so the bar is nearly solid there: `#1c2436` at 96%. |

## Shapes

**The corner rule: inner corner = outer corner minus the gap between them.** It applies to every shape that sits in the corner of another one, on every screen of both apps.

| Name | Value | Use |
| --- | --- | --- |
| `radius-card` | `28px` | Cards, tiles, the blue card, panels and the camera area. The starting point for the corner rule. |
| `radius-in-8` | `20px` | A shape 8px inside a card: 28 - 8. |
| `radius-in-12` | `16px` | A shape 12px inside a card: 28 - 12. |
| `radius-in-16` | `12px` | A shape 16px inside a card: 28 - 16. Text boxes. |
| `radius-in-row` | `10px` | A shape 10px inside a change row: 20 - 10. |
| `radius-thumb` | `14px` | The 48px exercise picture in a list, which sits away from the card's corners. |
| `radius-nav` | `33px` | The floating nav: half its height. |
| `radius-nav-item` | `26px` | The selected tab: 33 - 6 padding - 1 edge. |
| `radius-full` | `99px` | Every button and tag. |

- Check it: card 28, gap 12, so the shape inside is 16.
- Buttons and tags are always fully round, so they are left out of the sum.
- Icons are rounded and friendly, never sharp: 2px lines with round ends on a 24px grid.

## Motion

- During a set the figure repeats the exercise, one rep in 3.6 seconds. Pictures in lists don't move.
- The nav shrinks to just Home when the page scrolls down, and comes back when it scrolls up.
- When the phone or browser is set to reduce motion, changes happen at once.

## Voice & Content Strategy

Short, plain and kind, like a friend at the gym. Say "you".

- **Buttons say what happens:** "Start workout", "Finish set", "Save 3 changes". Not "OK" or "Submit".
- **Sentence case** everywhere: "Change with AI", not "Change With AI". Exercise and routine names keep their capitals.
- **Corrections say what to do,** in a few words: "Keep your elbows by your sides".
- **A button that can't be pressed says why:** "Fix 1 problem to save".
- **Problems offer a way out:** "OneMore doesn't have this exercise. Use one of these?"
- **Numbers:** "4 sets of 10-12 · 35-40 kg". Add "each hand" for a pair of dumbbells. Show "–" when there is nothing yet, not 0.
- **Be honest.** Say what is a trial, what isn't saved yet and where data goes: "What you paste there goes to that company."
- No emoji, exclamation marks or medical claims.

## Components

### Button

| Kind | Fill | Text | Height | Use |
| --- | --- | --- | --- | --- |
| Main | `glow` | `on-glow`, `button-main` | 58, or 66 for Start workout | The one thing to do next. Full width. |
| Standard | `tint` | `on-tint`, `button` | 48, or 52 during a set | Everything else. |
| AI | `ai` | `on-ai`, `button-icon`, with the `ai-spark` icon | 48 | Change with AI only. |
| Secondary answer | none, 1.5px `outline` edge | `on-tint`, `button` | 48 | Leave it out. |
| Continue | `ai` | `on-ai`, `button`, no icon | 48 | Only on the blue Workout in progress card, where a blue button would not stand out. |
| Can't press yet | `disabled` | `quiet`, 18px, 700 | 58 | Says what is missing. |
| Link | none | `accent`, 16px, 500 | 48 to tap | Discard changes, Show, Undo. |

All are fully round with 18px at the sides. On 17px buttons the icon is 15px tall, as tall as the text, and 9px from it. Always draw a real icon; don't type a "+".

### Floating nav

Home, History and Insights, in that order. Insights has a Soon tag, centred on the bar's top edge, until it is ready.

- It is only on those three pages: never inside a routine, during a workout or on the Change with AI page.
- 16px from the edges and the bottom, 66px high, `nav-glass` over `nav-blur`.
- The selected tab is `frost` with fine grain, and a `nav-ink` icon and name. Not blue.
- Changing tabs: the frost glides to the new tab in 320ms, cubic-bezier(.3,0,.1,1). The old page fades out in 120ms and the new one in over 240ms, 60ms later. The logo, the bar and the page title never move. With reduced motion on, only the fade is left.
- When the page scrolls down it shrinks to a 66px circle with a plain white Home icon.
- On a wide screen it sits at the top centre, 60px high, with names beside the icons.

### Routine tile

A routine is a tile with a body map; an exercise is a row with a number. Keep them this different, so nobody mistakes one for the other.

- Body map from the front and the back, name in `tile-title`, number of exercises in `small`, then a full width Start button.
- Never use an exercise picture to stand for a routine.

### Body map

Front and back of the body, coloured by how much the routine trains each muscle: main, a little, or not at all. Give it a description for screen readers, such as "Muscles trained: mostly legs". It has its own colours for `card` and for `glow`.

### Routine header

The `glow` card at the top of a routine: number of exercises, name, muscles in words, and the body map. All routines goes at the top left and Change with AI at the top right, both above the card and never inside it. Start workout stays at the bottom.

### Exercise list

One `card` with thin rows, not a card for each exercise. Each row has its number in `accent`, a 48px picture, the name in `item`, and the sets, reps and weight in `small`. Rows are split by a 1px `divider`.

### Card

`card` with a 28 corner. Padding is 20 for text and 16 around a text box. A card that opens has a Show link on the right.

### Set screen

From top to bottom: exercise name with Watching under it and Show camera at the right, the figure, the cue, the rep ring with Target and Last time, Set details, then Pause and Finish set.

- Good form: the working muscles and cue are `accent`, over `halo`.
- Correction: that body part and the cue turn `wrong`, over `halo-wrong`. Correct one thing at a time.
- On a phone, a 48px round button with a white flip icon on 72% black sits on the picture, 12px from its bottom right corner, only while the picture is showing. It switches between the front and back camera. This is the one button allowed there, and it never touches the figure.
- With the camera on, the figure moves to a small box at the top left, 12px in, with a 16 corner.

### New version of the Android app

- **Button** at the bottom of Home: "Android app 0.11", with the release date under it in 13px (without the year while it is new). For two weeks an `accent` tag with `on-accent` text says New.
- **Strip** at the top of Home, for people who have been there before: a slim `tint` row with a 28 corner, a Download link and a close button. It goes away for that version once either is tapped.

- **Home screen hint** on iPhone and iPad, where the Android app is no use: one line of `quiet` text at the very bottom of Home, never a button or a strip. A small `quiet` close icon beside it removes it for good. If nobody closes it, it shows on three days of visits, then never again.

### Camera choice

Asked once, before the camera turns on for the first time. The two cameras are `card`s side by side, each with a drawing of the phone as you see it while you train: the screen with you on it, or the back. The camera in use is lit in `accent`. Below it are its name and what it means for the workout in `small`. One card below says that the picture is never saved or sent. On a computer there is one `glow` button instead. If the Android app isn't allowed to use the camera, it says so in `wrong` at the bottom, over a `glow` Open settings button. The choice can be changed with a Switch on the exercise's page.

### Change row and tag

Shows what an AI answer would change, before anything is saved.

| Tag | Meaning | Row |
| --- | --- | --- |
| Changed | Sets, reps or weight are different | `changed-row`, with Before crossed out above After |
| New | Added to the routine | `new-row` |
| Problem | OneMore can't use this line | `problem-row`, with answers to pick from |
| Removed | Taken out | `removed-row`, name crossed out, picture faded |

Rows sit 8px inside one card, so their corner is 20. Changed, New and Removed rows each have an Undo button. A row that stays the same has no fill and no tag.

### Switch

For two ways to see the same thing. The chosen side is `accent` with `on-accent`; the track is `tint`.

- **Icons**, at the top right of a preview: Together, which shows first, and One at a time. Give each a name for screen readers.
- **Words**, full width, 4px padding: Before and After, or the Front and Back camera.

### Text box

`well` with a 1.5px `quiet` edge and a 12 corner, 16px inside its card. Its name sits above it in `heading`. Copy and Paste sit right below it, each with an icon.

## Do's and Don'ts

- Do keep everything you tap at least 48 by 48.
- Do use a value from this file. If none fits, add one here first, then use it.
- Do work out every inner corner with the corner rule.
- Don't put a second `glow` button on a screen.
- Don't use a white button for anything except AI and Continue on the Workout in progress card.
- Don't use red for anything that isn't wrong or a delete.
- Don't put buttons, tags or text over the figure.
- Don't use shadows, or any gradient that isn't listed here.
- Don't signal anything by colour alone.

## Still open

Not decided yet, so ask before relying on them:

- The four change colours were redrawn after feedback, but not clearly approved.
- Chart styles for Insights.
- Rest, pause, weight entry, routine editing and exercise search have no new design yet. Use these colours, type and corners there.
