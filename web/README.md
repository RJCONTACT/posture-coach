# OneMore, the web app

OneMore is Posture Coach for the browser, with the same look and hand signs as the Android app. It runs on iPhone, iPad, Android or a computer with a webcam. It uses the same algorithm from [`core/`](../core/), turned into JavaScript, and the same Markdown exercise files.

**Proof of concept.** Tested with simulated movement in a desktop browser. Not yet tested on a real iPhone.

## Routines

People can make their own exercise days, such as Leg day, from any exercise in the library or ones they taught. The home page shows every routine as a tile, with a map of the muscles it trains and its own Start button. People set the order, sets and reps. Routines are saved only in the browser.

## Change with AI
Tap **Change with AI** to copy your routines, paste them into an assistant such as Gemini or Claude with your request, and paste its answer back. Every change is shown in its place in the routine, before and after: together, one at a time, or side by side on a wide screen. An exercise OneMore doesn't have gets suggestions right there. It saves only when you say so. Undo puts everything back. Pasting never deletes a routine, and one that comes with the app is changed as a copy. The rules are in `core` (`Answer.kt`), so the Android app reads answers the same way.

## Pausing and continuing
A workout is saved in the browser after every rep. The home page offers to continue it at the same set, for up to 12 hours. After that, any reps not finished go to History. The phone's or browser's back button moves one screen back inside the app, and pauses a running set instead of ending it.

## Weights
People enter the weight themselves, in kilograms, and it is saved with each set. With a dumbbell in each hand, it is the weight of one. A set without a weight has none saved, not 0. Each set also saves why it ended (`palm`, `idle`, `away`, `button` or `left`) and the version of the site that counted it.

## Exercise library
**Browse all exercises** lists 76 exercises, with search and body part filters. Any of them can be done on its own or added to My exercises. Rest length can be set, and each rest can be made 15 seconds longer or shorter.

The checks have been tested with simulated movement, not by a trainer or with real people. Lying and floor exercises are the hardest for body tracking to see.

## Teach it your own exercise
Choose **Teach a new exercise**, give it a name and a category (Upper chest, Legs or anything you type), then show it 5 slow, correct reps. The app finds which joint makes the rep, how far it goes and what stays still, and writes an ordinary exercise file in the same format as the built-in ones. You can switch off any check that doesn't matter.

- It copies what it sees, so a rep done badly teaches it a bad rep. People must read a warning and accept it first.
- The camera must be able to see the joints that move. Small wrist movements and holds such as planks don't work.
- Taught exercises are saved only in that browser.

## Privacy
Body tracking runs in the browser. Before the camera turns on for the first time, people choose the front or back one, and they can change it on any exercise's page. Camera pictures are never saved, and the site's security rules (`site/_headers`) stop the page from sending anything to other sites. History stays in the browser. **Change with AI** copies your routines and weights only when you tap Copy, and what you paste into an assistant goes to the company behind it. On iPhone, use Share, then Add to Home Screen, or Safari may clear it after a week away.

## Build
With JDK 17, the Android SDK and Node installed, from the main folder:

```
./gradlew :web:algorithm:compileProductionLibraryKotlinJs
npm install --prefix web
node web/build.mjs
node --test web/test/*.test.mjs
node web/serve.mjs
```

The finished site is `web/dist`, about 28 MB, and needs no server code. Phones only allow the camera on `https` sites.
