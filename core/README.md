# Posture Coach core

The algorithm without the app. Give it body joint positions; it counts reps and says which body part to correct. It is plain Kotlin with no dependencies, so it runs in any Android, desktop or server project on Java 17 or later.

```kotlin
val exercise = Exercise.parse("dumbbell-bicep-curl", markdownText)
val coach = Coach(exercise)              // one per set
// Coach(exercise, Side.LEFT) follows only that arm or leg

// For every camera frame, about 10 times a second:
val live = coach.frame(timeInMs, body)   // body = null when nobody is in view
live.reps.size                           // reps so far
live.fault?.part                         // for example ARMS
live.fault?.cue                          // for example "Keep your elbows by your sides"
live.missing                             // for example "elbows", when they are out of view
live.setDone                             // true 10 seconds after the last rep
```

## Input
`Body` needs three lists of 33 points, in [MediaPipe Pose order](https://developers.google.com/edge/mediapipe/solutions/vision/pose_landmarker):
- `flat`: positions in the picture, y pointing down. Multiply x by width / height so both axes use the same scale. Used for side views.
- `world`: estimated 3D positions, y pointing down. Used for front views.
- `visibility`: 0 to 1 for each point.

Another body tracker works too if you put its joints in the same order. Only shoulders, elbows, wrists, hips, knees and ankles are read (points 11-16 and 23-28), plus the little and index fingers (17-20) for `handAreas`.

## What's inside
- `Exercise.kt`: reads exercise and plan files
- `Coach.kt`: rep counting and posture checks
- `Gesture.kt`: where to look for a hand sign, and whether it was held long enough (optional)
- `Answer.kt`: routines as text for an AI assistant to change, and its answer checked (optional)
- `Motion.kt`: 3D poses for the animated figure (optional)

The posture limits are drafts, tested with simulated movement only.
