# Posture Coach for the web

The same workout, look and hand signs as the Android app, in a browser: iPhone, iPad, Android or a computer with a webcam. It uses the same algorithm from [`core/`](../core/), turned into JavaScript, and the same Markdown exercise files.

**Proof of concept.** Tested with simulated movement in a desktop browser. Not yet tested on a real iPhone.

## Teach it your own exercise
Choose **Teach a new exercise**, give it a name, then show it 5 slow, correct reps. The app finds which joint makes the rep, how far it goes and what stays still, and writes an ordinary exercise file in the same format as the built-in ones. You can switch off any check that doesn't matter.

- It copies what it sees, so a rep done badly teaches it a bad rep.
- The camera must be able to see the joints that move. Small wrist movements and holds such as planks don't work.
- Taught exercises are saved only in that browser.

## Privacy
Body tracking runs in the browser. Camera pictures are never saved, and the site's security rules (`site/_headers`) stop the page from sending anything to other sites. History stays in the browser. On iPhone, use Share, then Add to Home Screen, or Safari may clear it after a week away.

## Build
With JDK 17, the Android SDK and Node installed, from the main folder:

```
./gradlew :web:algorithm:compileProductionLibraryKotlinJs
npm install --prefix web
node web/build.mjs
node --test web/test/session.test.mjs web/test/teach.test.mjs
node web/serve.mjs
```

The finished site is `web/dist`, about 28 MB, and needs no server code. Phones only allow the camera on `https` sites.
