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
