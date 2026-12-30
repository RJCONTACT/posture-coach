# What's new

## 0.12, 30 December 2026
For the Android app and the website. It installs over 0.11 and keeps your routines and history. The counting was checked by replaying one real gym workout, the same one it was adjusted on. It still has to be confirmed in a new one.

### History
- Each day is one card with everything you did that day, instead of a card for each exercise.
- The copy button at the right of a card copies that whole day as text, with sets, reps, weights and what to work on. Paste it into a chat, your notes or an assistant.

### Counting
- Squats, lunges, split squats, glute bridges, hip thrusts and leg extensions are counted by how far the body moves up and down, not by the angle of one knee. Racks and machines often hide the knee.
- In the Android app, a phone that leans or lies on its side no longer confuses the count, and moving the phone during a set is not a rep.
- "That doesn't look like a …" is said less often when the legs can't be seen well.
- An open palm no longer takes away the last rep of an exercise that isn't done with the arms.
- A set ends by itself after 20 seconds without moving instead of 10, so catching your breath doesn't end it.
- Numbers are spoken as words, so 24 is "twenty-four" and not "two four".

### Rest and the screen
- In the Android app, the rest timer keeps real time while another app is open. It used to fall behind. The website already did this.
- The screen stays on before a set and while a set is paused, for up to 10 minutes after your last touch. Before, the phone could lock while you were setting up the weight.

### Weights
- Before each set you see what you lifted last time in that same set, with its reps, so you don't have to look it up. If your last workout had no weight saved, it shows the newest one that did.
- A weight you set in advance, by hand or with Change with AI, is filled in before your first set. When none was saved, the app says so.

### New exercises
- Lying Leg Curl, Seated Leg Curl, Standing Calf Raise and Seated Calf Raise. There are now 76. They have only been tested with simulated movement.

### Skipping
- A skipped exercise stays out of that day's workout. Your routine doesn't change.
- You can skip from the rest screen too.
- When the workout ends, the summary lists what is still to do. Tap one to go back to it.

### Front or back camera, in the Android app
- The Android app now asks which camera to use, front or back, before it turns on for the first time, as the website does. It remembers the choice, and you can change it on the page of any exercise.
- While the picture is showing, a button on it switches between front and back. A set that was running keeps its reps and waits for a thumbs up again.
- With the back camera you can't see the screen, so you follow the voice. It has been tested with simulated movement only, not on a real phone or in a workout yet.

## Website, 30 December 2026
- OneMore asks which camera to use, front or back, before it turns on for the first time, with a drawing of each. It remembers the choice, and you can change it on the page of any exercise. On a computer it asks before it turns on the webcam.
- While the picture is showing, a button on it switches between front and back. A set that was running keeps its reps and waits for a thumbs up again.
- Fixed: the website opened the camera again when it counted the first rep of a set, which interrupted tracking.
- With the back camera you can't see the screen, so you follow the voice. Counting with the back camera has not been confirmed in a real workout yet.
- The Android app button shows when the app was released, and says New for the first two weeks.
- When a newer Android app is out, people who have used the website before see a slim strip on Home. It goes away once they tap Download or close it.
- On iPhone and iPad, a quiet line at the bottom of Home says how to add OneMore to the home screen. It goes away for good once closed, or after three days of visits.

## 0.11, 29 December 2026
The Android app and the website have a new design. Version 0.11 installs over 0.10 and keeps your routines and history.

It has passed automatic tests with simulated movement, but has not been confirmed in a real workout yet.

### New design
- A floating bar goes between Home, History and Insights. It shrinks to a Home button when you scroll down. Insights is coming soon.
- Going between those pages is smooth: the selected tab glides over, the pages fade, and the logo, the bar and the titles stay in the same place.
- Routines are now tiles that show which muscles they train, so they no longer look like exercises. Inside a routine, the exercises are one numbered list.
- During a set, Show camera is at the top right instead of over the figure.
- New font, Figtree, with digits that don't jump as they change.
- Swap is now on the exercise's own screen, not in the routine's list.

### Change with AI
- Copy your routines, paste them into an assistant such as Gemini or Claude with a request, then paste its answer back. It can change your routines, make new ones and set weights in kg.
- Buttons open Gemini or Claude for you.
- You see every change inside the routine, before and after, and can undo any line before you save. After saving, Undo puts everything back.
- An exercise OneMore doesn't have is marked where it is, with similar ones to use instead.
- Pasting never deletes a routine. A changed built-in routine is saved as a copy, and a completely different one is saved next to the old one unless you choose to replace it.
- The app still sends nothing. What you paste into an assistant goes to the company behind it.

## 0.10, 29 December 2026
The Android app and the website got the same changes. Version 0.10 installs over 0.9 and keeps your routines and history.

It has passed automatic tests with simulated movement, but has not been confirmed in a real workout yet.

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
- Why the set ended and which app version counted it. This stays on your device, like the rest of your history.

### Known limits
- **Gloves are not recognised every time.** On single test photos with gloves painted on by a script, thumbs up was recognised about 6 times in 10 and a palm about 8 times in 10. The app looks several times a second, so holding the sign helps. The buttons on screen always work.
- **Facing the phone during a side-view exercise**, reps count but the app can't judge how far your arms move. Turn side-on for that.
- Picking up or putting down weights can sometimes count as a rep.
- Weights are in kg only.
- Lying and floor exercises are the hardest for the app to see.
- The three machine exercises have not been checked with people on those machines.
