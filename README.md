# OneMore

### ⬇️ [Download the app for Android](https://github.com/RJCONTACT/posture-coach/raw/download/OneMore-0.12.apk) (version 0.12, 54 MB) · [What's new](CHANGELOG.md)
### ⬇️ [Download the algorithm](https://github.com/RJCONTACT/posture-coach/raw/download/posture-coach-core.jar) · [How to use it](core/README.md)
### ▶️ [Use it in your browser](https://onemore-workout.pages.dev) on iPhone, Android or a computer with a webcam
### 💬 [Send a request or report a bug](https://docs.google.com/forms/d/e/1FAIpQLSdHOumLr4uN5Cli0IeZSTEUVHODtnft-LpMEBzXtZVBlA22kw/viewform), no account needed
### 🎦 [About](https://youtube.com/playlist?list=PLTNLrOJMmzxU&si=PZM9JskZQZzomWQ)

A free, open source rep counter and workout form checker. It watches your exercise through the camera, counts reps and tells you which body part to correct, with no recording. It runs as an Android app and as a website. An animated figure fills the screen. The camera picture is hidden unless you ask to see it, and it is never saved or sent.

**This is an early version. The posture checks have been tested with simulated movement, not yet with real people in a gym. It can miss mistakes, and it is not medical or injury advice.**

## Install on your phone
1. On your Android phone, download [OneMore-0.12.apk](https://github.com/RJCONTACT/posture-coach/raw/download/OneMore-0.12.apk).
2. Open it, and allow your browser to install apps if asked. It appears on your phone as **OneMore**.
3. Allow the camera when you start your first set.

Needs Android 9 or later on a 64-bit ARM phone, such as a Google Pixel.

## Use it
- Stand the phone upright, 2 to 3 metres away, with the screen facing you. Or use the back camera, and follow the voice.
- Before the camera turns on for the first time, the app asks which one to use. You can change it on the page of any exercise.
- Hold a **thumbs up** to start counting. You then get 8 seconds to take hold of the weight. You can change that on the exercise screen.
- Hold up an **open palm**, fingers pointing up, to finish the set.
- Hand signs also work in gloves, both full-finger and half-finger gym gloves. Hold your hand still while you show one.
- Good posture shows blue. The part to correct turns red, and the app says what to change.
- Reps are in the panel at the bottom. A set also ends by itself after 20 seconds without moving, or 30 seconds out of view. The app says why, and you can continue the set.
- The camera is off while you rest.
- Tap **Pause**, or go back, to put a set on hold with its reps kept. A thumbs up carries on. A rest can be paused too.
- Reps are counted aloud, and the app says when you reach your target. If a set ended by mistake, tap **Not finished?** to carry on with it.
- Leave a workout whenever you like. **Continue** on the home screen takes you back to the same set, even after closing the app, for up to 12 hours.
- The bar at the bottom goes between **Home**, **History** and **Insights**, which is coming soon. It shrinks as you scroll down.
- Start one of the five built-in routines: Upper Body Pull, Upper Body Push, Arms and Upper Chest, Lower Body and Abs, or Posterior Chain and Abs.
- Tap **New routine** to make your own day, such as Leg day, from 76 exercises. Or browse the list and do a single exercise.
- Tap **Change with AI** to have an assistant such as Gemini or Claude change your routines. Copy them, paste them into the assistant with your request, then paste its answer back. The change is shown inside the routine, line by line. Nothing is saved until you say so, and you can undo it.
- Exercises outside Upper Body Pull are new and less tested. If a count looks wrong, trust your own.
- Enter the weight you lift on the exercise screen or during a rest. It is kept for next time and saved with each set. With a dumbbell in each hand, enter the weight of one. You can add or correct weights under History.
- Every set is saved under History, with one card for each day. The copy button on a card copies that day as text. During a set you see your target, the reps done, and what you did last time.
- Tap **Show camera** at the top right to see your live video. The figure moves to the corner. A button on the picture switches between the front and back camera. This uses more battery.

## Privacy
Body tracking runs on the phone. The app has no internet permission, so it cannot upload anything, and it never saves pictures or video. It saves only your routines and set history (date, exercise, reps, good reps, weight, what to work on, why the set ended and the app version), on your phone. You can delete both in the app. **Change with AI** only copies your routines and weights when you tap Copy. What you then paste into an assistant goes to the company behind it.

The website keeps your camera picture, routines and history on your device too. It counts visits with Cloudflare Web Analytics, without cookies.

## Add an exercise
There are 76 exercises in `exercises/`. To add one, add a Markdown file there, and list it in a file in `plans/` if it belongs in a built-in routine. Each file there is one routine. No code is needed. The checks are plain lines:

```
## Rep
elbow 150 to 65

## Watch for
- arms: upper arm over 35 | Keep your elbows by your sides
- back: lean moves over 14 | Don't swing your body
- arms: short pull | Curl a little higher
```

- Angles you can use: `elbow`, `upper arm`, `raise`, `lean`, `hip`, `knee`, `arm gap`.
- A line such as `shoulders down 40` under Rep counts by how far a part of the body goes up or down in the picture, so reps still count when a rack or a machine hides the knees. It can be `shoulders`, `hips`, `knees` or `feet`. The number is the smallest rep, in hundredths of the distance from hips to shoulders. The angle then only says how deep a rep was, and can be left out, as in [standing-calf-raise.md](exercises/standing-calf-raise.md).
- `moves` compares with the start of the rep. `at the end` checks only the hardest point.
- `Sides: each` counts left and right separately, for one-arm or one-leg exercises.
- `Group:` is legs, chest, back, shoulders, arms or core. With it, the app also notices when someone does a clearly different exercise.
- `Similar:` is one word or two, such as row or chest press. **Swap** offers the exercises that have the same one.
- `Animation:` names one of the movements in `core`. Or give the figure its own `Start pose:` and `End pose:`, as in [bodyweight-squat.md](exercises/bodyweight-squat.md).

## Use the algorithm in your own app
The posture algorithm is a separate library in [`core/`](core/) with no camera, screen or Android code. The app in `app/` is one example of using it.

## Build
With JDK 17 and the Android SDK installed:

```
./gradlew :core:test :app:testDebugUnitTest :app:assembleRelease
```

Body tracking uses Google's [MediaPipe Pose Landmarker](https://developers.google.com/edge/mediapipe/solutions/vision/pose_landmarker) (lite model). Hand signs use its [Gesture Recognizer](https://developers.google.com/edge/mediapipe/solutions/vision/gesture_recognizer), which doesn't recognise most gloves, and a small model of our own, `hand_signs.tflite`, which does.

That model is [MobileNetV2](https://keras.io/api/applications/mobilenet/) (Apache 2.0), trained further on hands from [Open Images](https://storage.googleapis.com/openimages/web/index.html) with gloves painted on by a script.

## Licence
[MIT](LICENSE): use the app code and the algorithm anywhere, including commercially, as long as you keep the copyright notice. MediaPipe, its body tracking model and the Gesture Recognizer are made by Google and have their own licence. The font is [Figtree](https://github.com/erikdkennedy/figtree), under the SIL Open Font License.
