# OneMore Test (beta)

**[Download OneMore Test](https://github.com/RJCONTACT/posture-coach/raw/test-download/OneMore-test-0.11.1.apk)** (54 MB, Android 9 or newer)

OneMore watches your workout through the phone's camera, counts your reps out loud and tells you what to fix. This is the version we're trying out before the next update, 30 December 2026.

## Install it
1. Open this page on your Android phone and tap the download link.
2. Open the file. If your phone asks, allow your browser to install apps. Android asks because the app isn't from the Play Store.
3. Open **OneMore Test** and allow the camera.

If you already have OneMore, this installs next to it. Your routines and history stay in the normal app and don't show up here.

## Try this first: leg day
1. Pick the routine **Lower Body and Abs**, or start any single exercise, such as a squat or a leg curl, from the exercise list.
2. Stand the phone where it sees your whole body, and leave it there during the set.
3. Give a thumbs up to start. Hold up an open palm to finish.
4. **Count your reps yourself too.**

Squats, lunges, split squats, glute bridges, hip thrusts and leg extensions are the ones to test most. Leg curls and calf raises are new.

## Tell us what happened
Send this to whoever shared the app with you, for each exercise:
- your own count and the app's count
- where the phone was, such as on the floor to your side
- anything it said that was wrong

## What's new
- **Leg exercises are counted in a new way**, by how far your body moves up and down. It works better when a rack or a machine hides your knees.
- **Four new exercises:** lying and seated leg curls, standing and seated calf raises.
- **Your last weight** shows before each set.
- **Skip** really skips. The summary at the end lists what's left, and you can go back to it.
- **The rest timer** stays right when you open another app.
- **The screen stays on** while you get your weight ready.
- A set ends by itself after 20 seconds without moving, up from 10.

## What still goes wrong
- Moving the phone in the middle of a set can throw off the count.
- Sitting down in a machine can count as a rep or two.
- Leg curls and calf raises haven't been tried by real people yet.
- Someone walking close behind or in front of you can confuse it.

## Your privacy
Nothing leaves your phone. The app has no internet access, and it never saves pictures or video.

---

<details>
<summary>Older test versions</summary>

# OneMore Test 2: Change with AI

**This is a test version, not a release.** It has passed automatic tests, but has not been tried on a phone or with real answers from Gemini or Claude. For the normal app, use the download in the [main README](https://github.com/RJCONTACT/posture-coach#readme).

**[Download OneMore-test-0.11-ai.apk](https://github.com/RJCONTACT/posture-coach/raw/test-download/OneMore-test-0.11-ai.apk)** (54 MB). It needs Android 9 or later on a 64-bit ARM phone.

It installs next to the normal app as "OneMore Test 2", and starts without your routines or history. It has everything in 0.10, plus one new page:

1. Tap **Change with AI**, then **Copy my routines**.
2. Paste into Gemini or Claude and add what you want, such as "4 sets of everything". What you paste goes to that company.
3. Copy the whole reply, go back to the app, then tap **Paste** and **Check changes**.
4. Look through the changes and save them. You can undo it.

The code is in [pull request 6](https://github.com/RJCONTACT/posture-coach/pull/6).

---

# OneMore test version 0.10

**This is a test version, not a release.** So far it has passed automatic tests with simulated movement, but it has not been confirmed in a real workout. For the normal app, use the download in the [main README](https://github.com/RJCONTACT/posture-coach#readme).

**[Download OneMore-test-0.10.apk](https://github.com/RJCONTACT/posture-coach/raw/test-download/OneMore-test-0.10.apk)** (54 MB). It needs Android 9 or later on a 64-bit ARM phone.

It installs next to OneMore 0.9 as "OneMore Test". Routines and history from 0.9 stay in 0.9 and are not copied.

## What's new since 0.9

### Hand signs
- Thumbs up and open palm are recognised in gloves, both full-finger and half-finger gym gloves.
- A sign needs a hand that is held still, so gripping a bar is less likely to be read as a palm.
- "Keep holding" is now "Thumbs up seen" or "Palm seen", on screen and spoken, with what to do next underneath.

### Counting
- Rows and other side-view exercises also count reps when you face the phone.
- Reps are counted aloud, and the app says when you reach your target.
- You get 8 seconds to pick up your weight instead of 3. You can change this on the exercise screen.
- Spoken corrections come at least 8 seconds apart, and unclear ones were reworded.

### When a set ends
- A set ends by itself after 10 seconds without moving, or 30 seconds out of view. Before, 10 seconds without a counted rep was enough. The app now tells you why it ended.
- If a set ended too early, **Not finished?** continues it with its reps.

### Pausing and moving around
- Pause a set or a rest, and carry on where you were. Going back pauses the set instead of ending the workout.
- Your workout is saved after every rep. The home screen offers to continue it for up to 12 hours, even after the app was closed.
- Move between exercises in any order, or skip one for now. Each keeps its own place.
- **Swap** opens a menu, with similar exercises first.
- The camera view shows you, with the figure in the corner.

### Weights
- Enter the weight you lift for each exercise, in kg. It is saved with each set and remembered for next time.
- Add or change the weight of past sets in History.

### Routines and exercises
- Five built-in routines instead of one: Upper Body Pull, Arms and Upper Chest, Lower Body and Abs, Posterior Chain and Abs, and Upper Body Push.
- Three new machine exercises: Seated Machine Row, Machine Pulldown and Machine Shoulder Press. That makes 72 exercises.

### Saved with each set
- Why the set ended and which app version counted it. This stays on your phone, like the rest of your history.

## Known limits
- **Gloves are not recognised every time.** On single test photos with gloves painted on by a script, thumbs up was recognised about 6 times in 10 and a palm about 8 times in 10. The app looks several times a second, so holding the sign helps. The buttons on screen always work.
- **Facing the phone during a side-view exercise**, reps count but the app can't judge how far your arms move. Turn side-on for that.
- Picking up or putting down weights can sometimes count as a rep.
- Weights are in kg only.
- Lying and floor exercises are the hardest for the app to see.
- The three machine exercises have not been checked with people on those machines.

## Where the changes are
Each part is an open pull request: [machine exercises](https://github.com/RJCONTACT/posture-coach/pull/1), [pausing and navigation](https://github.com/RJCONTACT/posture-coach/pull/2), [weights](https://github.com/RJCONTACT/posture-coach/pull/3), [routines](https://github.com/RJCONTACT/posture-coach/pull/4), and [hand signs and counting](https://github.com/RJCONTACT/posture-coach/pull/5).

</details>
