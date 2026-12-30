package com.posturecoach

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.posturecoach.core.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

enum class Screen { HOME, PLAN, SWAP, LIBRARY, EDIT, CHOOSE, READY, WORKING, PAUSED, REST, DONE, HISTORY, INSIGHTS, ASSIST, PICK, LENS }
/** The assistants that the Change with AI page can open. */
enum class Assistant(val label: String, val icon: Icon, val app: String, val site: String) {
    GEMINI("Gemini", Icon.GEMINI, "com.google.android.apps.bard", "https://gemini.google.com/app"), CLAUDE("Claude", Icon.CLAUDE, "com.anthropic.claude", "https://claude.ai/new")
}
/** A set waits for a thumbs up, gives time to take hold of the weight, then counts. */
enum class Phase { WAITING, GET_READY, COUNTING }

class CoachModel(app: Application) : AndroidViewModel(app) {
    private val assets = app.assets
    private fun text(path: String) = assets.open(path).bufferedReader().use { it.readText() }
    val exercises = assets.list("exercises")!!.filter { it.endsWith(".md") }
        .associate { f -> f.removeSuffix(".md").let { it to Exercise.parse(it, text("exercises/$f")) } }
    /** The routines that come with the app, by id. Upper Body Pull is first, with an empty id, as in workouts saved before there were others. */
    val builtIns = assets.list("plans")!!.filter { it.endsWith(".md") }.map { it.removeSuffix(".md") }.sortedWith(compareBy({ it != FIRST_PLAN }, { it }))
        .associate { (if (it == FIRST_PLAN) "" else it) to Plan.parse(text("plans/$it.md")) }
    /** Upper Body Pull, the only one tested with real people. */
    val builtIn = builtIns.getValue("")
    /** The routine on screen: a built-in one, someone's own, or a single exercise. */
    var plan by mutableStateOf(builtIn); private set
    val chosen = mutableStateListOf<String>().apply { addAll(plan.items.map { it.options.first() }) }

    private val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var screen by mutableStateOf(Screen.HOME); private set
    /** The workout in progress, or null. Every change to it is saved on the phone. */
    var workout by mutableStateOf<Workout?>(null); private set
    /** Asks whether to end the workout in progress. Holds what to do after a yes. */
    var replacing by mutableStateOf<(() -> Unit)?>(null); private set
    val index get() = workout?.index ?: 0
    val set get() = workout?.spot?.set ?: 1
    /** The arm or leg being worked, or null when both work together. */
    val side get() = workout?.spot?.side
    var live by mutableStateOf(Live()); internal set
    var phase by mutableStateOf(Phase.WAITING); private set
    /** Seconds until counting begins, while getting ready. */
    var startsIn by mutableIntStateOf(0); private set
    /** True while a hand sign is being held but not yet long enough. */
    var holding by mutableStateOf(false); private set
    /** Why the last set ended without the person asking for it, or null. */
    var ended by mutableStateOf<String?>(null); private set
    var error by mutableStateOf<String?>(null)
    var restLeft by mutableIntStateOf(0); private set
    var restTotal by mutableIntStateOf(REST_SECONDS); private set
    var restPaused by mutableStateOf(false); private set
    var sound by mutableStateOf(true)
    var cameraShown by mutableStateOf(false); private set
    var picture by mutableStateOf<Bitmap?>(null); private set
    /** The front camera's picture is shown like a mirror, the back one's as it is. Tracking always gets it as it is. */
    var mirrored by mutableStateOf(true); private set
    val results get() = workout?.results.orEmpty()
    private val history = History(File(app.filesDir, "history.tsv"))
    val saved = mutableStateListOf<SavedSet>().apply { addAll(history.all()) }

    /** The usual rest between sets, kept on the phone. */
    var restSeconds by mutableIntStateOf(settings.getInt("rest", REST_SECONDS)); private set
    fun changeRest(seconds: Int) { restSeconds = (restSeconds + seconds).coerceIn(15, 600); settings.edit().putInt("rest", restSeconds).apply() }

    /** Seconds between the thumbs up and the first rep, to pick up the weight. Kept on the phone. */
    var readySeconds by mutableIntStateOf(settings.getInt("ready", READY_SECONDS)); private set
    fun changeReady(seconds: Int) { readySeconds = (readySeconds + seconds).coerceIn(3, 20); settings.edit().putInt("ready", readySeconds).apply() }

    /** The camera the person chose, or null before they were asked. Kept on the phone. */
    var lens by mutableStateOf(runCatching { Lens.valueOf(settings.getString("camera", null)!!) }.getOrNull()); internal set
    fun useLens(l: Lens) { lens = l; settings.edit().putString("camera", l.name).apply() }
    private var askedFrom = Screen.HOME
    private var afterLens = {}
    /** Goes on with [then], which opens the camera. Before the very first time, it asks which one. */
    fun withLens(then: () -> Unit) { if (lens != null) then() else { askedFrom = screen; afterLens = then; screen = Screen.LENS } }
    /** On from the question, once a camera was chosen and allowed. */
    fun lensReady() { if (screen == Screen.LENS && lens != null) { screen = askedFrom; afterLens() } }
    /** Opens the other camera. The phone has to be turned around, so a set that was running waits for a thumbs up again, with its reps kept. */
    fun flip() {
        if (screen != Screen.WORKING) return
        useLens((lens ?: Lens.FRONT).other); picture = null
        if (phase == Phase.WAITING) { error = null; holding = false; thumb = Hold(Sign.THUMB_UP) } else { hold(); startSet() }
        say("${lens!!.label} camera. Thumbs up when you're ready.")
    }

    /** What people lift, by exercise, in kilograms. Kept on the phone and used again next time. 0 means they took it off. */
    private var weights by mutableStateOf(runCatching { JSONObject(settings.getString("weights", null)!!).let { o -> o.keys().asSequence().associateWith { o.getDouble(it) } } }.getOrDefault(emptyMap()))
    private fun putWeights(new: Map<String, Double>) { weights = new; settings.edit().putString("weights", JSONObject(new).toString()).apply() }
    /** The weight for the next set of this exercise: what was entered, or else the weight of its newest set. */
    fun weightOf(ex: Exercise): Double? = (weights[ex.id] ?: saved.lastOrNull { it.exercise == ex.name }?.weight)?.takeIf { it > 0 }
    /** The weight for the exercise being done. Sets already saved keep theirs. */
    var weight: Double?
        get() = weightOf(exercise)
        set(kg) = putWeights(weights + (exercise.id to (kg ?: 0.0)))
    /** Puts right, or adds, the weight of sets in History. */
    fun reweigh(new: Map<SavedSet, Double?>) {
        val rows = new.map { (row, kg) -> row.copy(weight = kg) }
        if (runCatching { history.reweigh(rows) }.isFailure) { historyError = "This could not be saved. Check your phone's free storage."; return }
        historyError = null
        val newest = new.filter { (row, kg) -> row.weight != kg && row == saved.lastOrNull { it.exercise == row.exercise } }.keys.map { it.exercise }
        new.keys.zip(rows).forEach { (old, row) -> saved.indexOf(old).let { if (it >= 0) saved[it] = row } }
        // When the newest set of an exercise was put right, the next one starts from that.
        putWeights(weights.filterKeys { exercises[it]?.name !in newest })
    }
    var historyError by mutableStateOf<String?>(null); private set

    /** The lower end of the target, so 10 of "10-12". 0 when there is none. */
    val goal get() = Regex("\\d+").find(item.reps)?.value?.toInt() ?: 0
    val item get() = workout?.let { it.plan.items[it.index] } ?: plan.items[0]
    val exercise get() = exercises.getValue(workout?.let { it.chosen[it.index] } ?: chosen[0])

    /** One day is one session. These are the sets from the last earlier day with this exercise. */
    val lastTime: List<SavedSet> get() {
        val earlier = saved.filter { it.exercise == exercise.name && it.time.toLocalDate() < LocalDate.now() }
        val day = earlier.maxOfOrNull { it.time.toLocalDate() }
        return earlier.filter { it.time.toLocalDate() == day }
    }
    /** Reps in this same set last time, or null if it was never done. */
    val lastReps get() = lastTime.lastOrNull { it.set == set && it.side == side?.label.orEmpty() }?.reps

    /**
     * What was lifted before, in words: this same set if it had a weight, or else the last one that day that did.
     * A day without weights doesn't hide an older one. Null when no weight was ever saved.
     */
    val lastWeight: String? get() {
        val lifted = saved.filter { it.exercise == exercise.name && it.side == side?.label.orEmpty() && (it.weight ?: 0.0) > 0 && it.time.toLocalDate() < LocalDate.now() }
        val day = lifted.maxOfOrNull { it.time.toLocalDate() } ?: return null
        val sets = lifted.filter { it.time.toLocalDate() == day }; val same = sets.lastOrNull { it.set == set }; val row = same ?: sets.last()
        return Weight.before(row.weight!!, row.reps, same?.set, if (day == lastTime.last().time.toLocalDate()) "" else day.format(DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)))
    }

    private var coach: Coach? = null
    /** Reps from before the set was paused. */
    private var earlier = emptyList<RepResult>()
    private var thumb = Hold(Sign.THUMB_UP)
    private var palm = Hold(Sign.OPEN_PALM)
    private var goAt = -1L
    private val repEnds = mutableListOf<Long>()
    private var rest: Job? = null
    /** When the rest is over, on the phone's own clock. */
    private var restEnd = 0L
    private var spokenCue: Rule? = null
    private var spokenAt = 0L
    private var noticedAt = 0L
    private var unseenSince = 0L
    private var ttsReady = false
    private val tts: TextToSpeech = TextToSpeech(app) { if (it == TextToSpeech.SUCCESS) voiceReady() }

    private fun voiceReady() { ttsReady = true
        // Every cue is in English, so another language's voice would read it wrongly.
        tts.language = Locale.getDefault().let { if (it.language == "en") it else Locale.US }
    }
    private fun say(s: String) { if (sound && ttsReady) tts.speak(Spoken.text(s), TextToSpeech.QUEUE_FLUSH, null, s) }

    /** The workout in progress, if it belongs to the routine on screen. */
    val here get() = workout?.takeIf { it.routine != null && !alone && it.routine == key }
    /** The workout to offer to continue. */
    val going get() = workout?.takeIf { it.begun }

    private fun put(w: Workout?) {
        workout = w?.copy(at = System.currentTimeMillis())
        settings.edit().apply { if (w != null && w.begun) putString("workout", workout!!.write()) else remove("workout") }.apply()
    }
    /** Brings back a workout that was left unfinished. After half a day it is over, and its reps go to History. */
    private fun restore() {
        val w = Workout.read(settings.getString("workout", null), exercises) ?: return
        workout = w
        if (w.over || System.currentTimeMillis() - w.at > Workout.KEEP_MS) closeWorkout(LocalDateTime.ofInstant(Instant.ofEpochMilli(w.at), ZoneId.systemDefault())) else followRoutine()
    }
    /** Keeps the workout in step with its routine, which may have been changed or deleted. */
    private fun followRoutine() {
        val w = workout ?: return; val id = w.routine ?: return
        val new = builtIns[id] ?: routines.firstOrNull { it.id == id }?.let(::planOf)
        if (new == null || new.items.isEmpty()) { closeWorkout(); return }
        if (w.chosen[w.index] !in w.chosenIn(new)) keepSet()
        put(workout!!.follow(new, exercises))
    }

    /** The place in the routine that the swap menu is open for. */
    var swapping by mutableIntStateOf(0); private set
    /** Where the swap menu was opened from, to go back to. */
    var swapFrom by mutableStateOf(Screen.PLAN); private set
    /** An exercise can be swapped until its first set is started. */
    fun canSwap(i: Int): Boolean {
        val w = here ?: return !alone && i in plan.items.indices
        return w.spots[i].set == 1 && w.spots[i].side != Side.RIGHT && !(i == w.index && w.part.isNotEmpty())
    }
    fun openSwap(i: Int) { if (canSwap(i)) { swapping = i; swapFrom = screen; error = null; screen = Screen.SWAP } }
    /** The similar exercises and the others for the same body part. */
    val swaps get() = Routines.swaps(plan.items[swapping].options, exercises, chosen.filterIndexed { i, _ -> i != swapping })
    /** Puts another exercise in this place, for this workout only. */
    fun swap(id: String) {
        if (id != chosen[swapping]) { chosen[swapping] = id; here?.let { put(it.swapped(swapping, id, exercises)) } }
        screen = swapFrom
    }
    /** Starts a new workout. If another one is in progress, it asks first. */
    private fun startNew(w: () -> Workout) {
        val go = { closeWorkout(); put(w()); enter() }
        if (going != null) replacing = go else go()
    }
    fun replace(yes: Boolean) { val go = replacing; replacing = null; if (yes) go?.invoke() }
    /** Opens one exercise of the routine on screen, in the workout in progress if there is one. */
    fun open(i: Int) {
        val w = here
        if (w == null) { val p = plan; val ids = chosen.toList(); val id = key; startNew { Workout.start(id, p, ids, i, exercises) }; return }
        if (i != w.index) keepSet()
        put(workout!!.goTo(i))
        enter()
    }
    fun startWorkout() { if (here?.begun == true) resume() else open(0) }
    /** Back into the workout, at the same set. */
    fun resume() {
        val w = workout ?: return
        key = w.routine.orEmpty(); alone = w.routine == null; plan = w.plan; chosen.clear(); chosen.addAll(w.chosen)
        if ((w.finished(w.index) || w.skipped(w.index)) && w.part.isEmpty()) (w.next ?: w.pending.firstOrNull())?.let { put(w.goTo(it)) }
        enter()
    }
    /** The screen to be on before a set: Paused if it has reps already. */
    private fun enter() { rest?.cancel(); error = null; screen = if (workout!!.part.isEmpty()) Screen.READY else Screen.PAUSED }
    /** Leaves this exercise out of today's workout. After the last one, the summary shows what was skipped. */
    fun skip() {
        if (workout?.canSkip != true) return
        rest?.cancel(); keepSet(); put(workout!!.skip())
        val i = workout!!.next
        if (i == null) end() else { put(workout!!.copy(index = i)); enter() }
    }

    /** Stops the set for now. Its reps are kept, and the camera goes off. */
    fun pause() { if (screen != Screen.WORKING) return; hold(); say("Paused"); screen = Screen.PAUSED }
    /** The app went out of sight. A set that is running can't be seen any more, so it waits. */
    fun hidden() { if (phase != Phase.WAITING) pause() }
    private fun hold() { rest?.cancel(); if (coach != null) workout?.let { put(it.copy(part = live.reps)) }; coach = null; holding = false }
    /** Leaves the workout for another screen, to come back to later. */
    private fun leaveFor(to: Screen) { hold(); tts.stop(); if (workout?.begun == false) put(null); screen = to }
    fun home() { if (screen == Screen.DONE) closeWorkout(); savedNote = null; leaveFor(Screen.HOME) }
    /** Goes to one of the pages in the floating bar. */
    fun go(tab: Tab) { if (tab == Tab.HOME) home() else { savedNote = null; historyError = null; screen = tab.screen } }
    /** Shows what was done. The workout can still be continued from there if exercises are left. */
    fun end() { hold(); keepSet(); if (results.isNotEmpty()) screen = Screen.DONE else { closeWorkout(); screen = Screen.HOME } }
    /** Forgets the workout. Reps not saved yet go to History first. */
    private fun closeWorkout(time: LocalDateTime = LocalDateTime.now()) { if (workout != null) keepSet(time); put(null) }

    /** People's own routines, kept on the phone. */
    val routines = mutableStateListOf<Routine>().apply { addAll(Routines.read(settings.getString("routines", null))) }
    /** The id of the routine on screen. */
    private var key by mutableStateOf("")
    /** The person's own routine that is open, or null for a built-in one. */
    val active get() = routines.firstOrNull { it.id == key }
    /** True when one exercise was picked from the full list. */
    var alone by mutableStateOf(false); private set
    /** The search on the exercise list. */
    var words by mutableStateOf("")
    var group by mutableStateOf("")

    fun planOf(r: Routine) = Routines.asPlan(r, exercises.keys)
    private fun use(p: Plan) { if (p != plan) { plan = p; chosen.clear(); chosen.addAll(p.items.map { it.options.first() }) } }
    fun show(r: Routine) = show(r.id, planOf(r))
    fun show(id: String, p: Plan) { savedNote = null; key = id; alone = false; use(p); here?.let { chosen.clear(); chosen.addAll(it.chosen) }; screen = Screen.PLAN }
    fun browse() { words = ""; group = ""; screen = Screen.LIBRARY }
    fun single(id: String) {
        val w = going
        if (w != null && w.routine == null && w.chosen.single() == id) { resume(); return }
        val p = Plan(exercises.getValue(id).name, listOf(PlanItem(listOf(id), 3, "10", "")))
        startNew { key = ""; alone = true; use(p); Workout.start(null, p, listOf(id), 0, exercises) }
    }

    /** The routine being made or changed. Nothing is kept until it is saved. */
    var draft by mutableStateOf(Routine()); private set
    var draftError by mutableStateOf<String?>(null); private set
    /** True while asking whether to throw away unsaved changes. */
    var leaving by mutableStateOf(false); private set
    private var before = Routine()
    fun edit(r: Routine) { before = r.copy(items = r.items.filter { it.exercise in exercises }); draft = before; draftError = null; leaving = false; screen = Screen.EDIT }
    fun change(r: Routine) { draft = r; draftError = null }
    fun choose() { words = ""; group = ""; draftError = null; screen = Screen.CHOOSE }
    fun toggle(id: String) {
        val items = draft.items
        if (items.any { it.exercise == id }) change(draft.copy(items = items.filter { it.exercise != id }))
        else if (items.size >= Routines.MOST) draftError = "A routine can have up to ${Routines.MOST} exercises."
        else change(draft.copy(items = items + Pick(id)))
    }
    fun stay() { leaving = false }
    fun leave() { leaving = false; screen = if (draft.id.isEmpty()) Screen.HOME else Screen.PLAN }

    /** Saves first, so nothing on screen claims to be kept when it wasn't. */
    private fun store(next: List<Routine>): Boolean {
        val ok = settings.edit().putString("routines", Routines.write(next)).commit()
        if (ok) { routines.clear(); routines.addAll(next) } else draftError = "This could not be saved. Check your phone's free storage."
        return ok
    }
    fun keepRoutine() {
        Routines.problem(draft, routines)?.let { draftError = it; return }
        val r = draft.copy(id = draft.id.ifEmpty { UUID.randomUUID().toString() }, name = draft.name.trim())
        if (store(if (draft.id.isEmpty()) routines + r else routines.map { if (it.id == r.id) r else it })) { followRoutine(); show(r) }
    }
    fun deleteRoutine() { if (store(routines.filter { it.id != draft.id })) { followRoutine(); key = ""; use(builtIn); screen = Screen.HOME } }

    /** What is in the text box: the routine as text at first, then the answer from an assistant such as Gemini. */
    var answer by mutableStateOf(""); private set
    /** The routine as text, to tell whether the box holds something new. */
    private var given by mutableStateOf("")
    /** True once there is something to look at. */
    val answered get() = answer.isNotBlank() && answer.trim() != given.trim()
    /** What the answer would change, while that is on screen. Nothing is kept until it is saved. */
    var check by mutableStateOf<Check?>(null); private set
    var answerError by mutableStateOf<String?>(null); private set
    /** The routine the page was opened from, or null for all of them. */
    var asking by mutableStateOf<Known?>(null); private set
    /** True when the answer has several routines, which are listed first. */
    var several by mutableStateOf(false); private set
    private var viewing by mutableStateOf("")
    /** The routine whose changes are on screen, or null for the list. */
    val preview get() = check?.previews?.let { all -> all.firstOrNull { it.key == viewing } ?: if (several) null else all.firstOrNull() }
    /** The routines to replace with something completely different, by key. The others are saved next to the old one, so nothing is lost by accident. */
    private var replaced by mutableStateOf(emptySet<String>())
    fun replaces(p: Preview) = p.key in replaced
    private var choices = emptyMap<String, String>()
    /** Says what was saved, while it can still be undone. */
    var savedNote by mutableStateOf<String?>(null); private set
    private var undo: Pair<List<Routine>, Map<String, Double>>? = null
    /** Shows before and after as two views instead of together. Kept on the phone. */
    var oneAtATime by mutableStateOf(settings.getBoolean("one", false)); private set
    fun viewOne(on: Boolean) { oneAtATime = on; settings.edit().putBoolean("one", on).apply() }
    /** The assistant opened last, to ask again there. */
    var assistant by mutableStateOf(runCatching { Assistant.valueOf(settings.getString("assistant", null)!!) }.getOrDefault(Assistant.GEMINI)); private set
    fun opened(a: Assistant) { assistant = a; settings.edit().putString("assistant", a.name).apply() }

    private val names get() = exercises.mapValues { it.value.name }
    private val lifted get() = exercises.values.mapNotNull { e -> weightOf(e)?.let { e.id to it } }.toMap()
    private val known get() = routines.map { r -> Known(r.id, r.name, r.items.map { Entry(it.exercise, it.sets, "${it.reps}") }) } +
        builtIns.map { (id, p) -> Known(id, p.name, p.items.map { Entry(it.options.first(), it.sets, it.reps) }, true) }
    /** Opens the page for changing routines with an assistant, for the routine on screen or for all of them. What was pasted there before is still there. */
    fun assist() {
        val now = if (screen == Screen.PLAN) known.firstOrNull { it.id == key } else null
        val kept = answered && now?.id == asking?.id
        asking = now; given = Answer.text(now?.let(::listOf) ?: known, names, lifted)
        if (!kept) answer = given
        check = null; answerError = null; savedNote = null; screen = Screen.ASSIST
    }
    /** The text to give to the assistant. */
    fun question() = Answer.copy(asking?.let(::listOf) ?: known, names, lifted)
    /** Asks for the same again, with only exercises that the app has. */
    fun again(p: Preview) = Answer.again(p.rows.mapNotNull { it.problem?.text }, names)
    fun answerWith(text: String) { answer = text.take(Answer.LONGEST + 1); answerError = null }
    fun checkAnswer() {
        choices = emptyMap(); viewing = ""; replaced = emptySet(); look(); several = (check?.previews?.size ?: 0) > 1
        if (check == null) answerError = if (Answer.check(answer, known, names, lifted, asked = asking?.name.orEmpty()).found) "This is the same as what you have, so there is nothing to change."
            else if ('?' in answer) "No routine in that text. Answer the question there, then paste the reply that lists the exercises." else "No routine in that text. Paste the reply that lists the exercises."
    }
    private fun look() {
        answerError = null; check = Answer.check(answer, known, names, lifted, choices, asking?.name.orEmpty()).takeIf { it.previews.isNotEmpty() }
        if (check == null) answerError = "Everything was left out, so there is nothing to change."
    }
    fun view(p: Preview?) { viewing = p?.key.orEmpty() }
    /** Settles a problem with an exercise id or an amount, or leaves the line out with [Answer.SKIP]. */
    fun settle(p: Problem, choice: String) { choices = choices + (p.key to choice); look() }
    /** Takes the closest match for every exercise the app doesn't have. */
    fun useMatches(p: Preview) { choices = choices + p.rows.mapNotNull { it.problem }.associate { it.key to it.options.first() }; look() }
    /** Puts a line back to how it was. */
    fun putBack(r: Row) { choices = choices + r.undo.associateWith { Answer.SKIP }; look() }
    fun leaveOut(r: Row) { choices = choices + (r.out to Answer.SKIP); look() }
    /** Keeps this routine as it is and carries on with the others. */
    fun drop(p: Preview) { choices = choices + ("drop ${p.key}" to Answer.SKIP); viewing = ""; look() }
    fun decide(p: Preview, replace: Boolean) { replaced = if (replace) replaced + p.key else replaced - p.key; viewing = "" }
    /** Back to the text, with nothing changed. */
    fun discard() { check = null; answer = given; answerError = null; screen = if (asking != null) Screen.PLAN else Screen.HOME }

    /** The key that the exercise list is open for, to pick one that the app does have. */
    private var picking = ""
    fun pick(key: String) { words = ""; group = ""; picking = key; screen = Screen.PICK }
    fun picked(id: String) { choices = choices + (picking to id); screen = Screen.ASSIST; look() }

    /** Saves these previews together. [replace] is for a single routine that is completely different. */
    fun keepAnswer(all: List<Preview>, replace: Boolean? = null) {
        val ready = all.filter { it.ready }.ifEmpty { return }; val old = routines.toList() to weights
        val keeps = ready.mapNotNull { p -> if (p.replaces && !(replace ?: replaces(p))) p.asNew else p.keep }
        val new = keeps.map { k -> Routine(k.id.ifEmpty { UUID.randomUUID().toString() }, k.name, k.rows.map { Pick(it.exercise, it.sets, it.reps.toInt()) }) }
        if (!store(old.first.map { r -> new.firstOrNull { it.id == r.id } ?: r } + new.filter { n -> old.first.none { it.id == n.id } })) { answerError = "This could not be saved. Check your phone's free storage."; return }
        putWeights(weights + ready.flatMap { it.weights.entries }.associate { it.key to it.value }); undo = old
        check = null; answer = ""; given = ""; followRoutine()
        val one = ready.singleOrNull()
        val note = when { one == null -> "${ready.size} routines saved"; one.fresh || one.replaces -> "${new[0].name} saved"; one.changes == 1 -> "1 change saved"; else -> "${one.changes} changes saved" }
        val r = new.singleOrNull()
        when {
            one == null -> { asking = null; home() }
            r != null -> show(r)
            else -> known.firstOrNull { it.name == one.name }?.let { k -> builtIns[k.id]?.let { show(k.id, it) } ?: show(routines.first { it.id == k.id }) }
        }
        savedNote = note
    }
    /** Puts the routines and weights back to how they were before the answer was saved. */
    fun undoAnswer() {
        val (rows, kg) = undo ?: return
        if (!store(rows)) { savedNote = "This could not be undone. Check your phone's free storage."; return }
        putWeights(kg); undo = null; savedNote = null; followRoutine()
        // A routine that was new is gone again.
        val r = active; if (screen == Screen.PLAN) { if (r != null) show(r) else if (key !in builtIns) { key = ""; use(builtIn); screen = Screen.HOME } }
    }

    /** One screen back. Nothing in a workout is lost: a set is paused first, and leaving keeps the place. */
    fun back() = when (screen) {
        Screen.WORKING -> pause()
        Screen.READY, Screen.PAUSED, Screen.REST -> leaveFor(if (alone) Screen.LIBRARY else Screen.PLAN)
        Screen.SWAP -> screen = swapFrom
        Screen.CHOOSE -> { draftError = null; screen = Screen.EDIT }
        Screen.PICK -> screen = Screen.ASSIST
        Screen.LENS -> screen = askedFrom
        Screen.ASSIST -> if (check != null) { if (several && preview != null) view(null) else { check = null; answerError = null } } else if (asking != null) screen = Screen.PLAN else home()
        Screen.EDIT -> if (draft == before) leave() else leaving = true
        else -> home()
    }

    fun clearHistory() { history.clear(); saved.clear(); putWeights(emptyMap()) }

    /** Saves the reps of the current set in History, if there are any, and moves the exercise on to its next side or set. */
    private fun keepSet(time: LocalDateTime = LocalDateTime.now(), why: String = End.LEFT): SetResult? {
        val w = workout ?: return null; val reps = w.part
        if (reps.isEmpty()) return null
        error = null
        val fix = reps.flatMap { it.faults }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key?.cue.orEmpty()
        val result = SetResult(exercise.name + (side?.let { ", ${it.label}" } ?: ""), reps.size, reps.count { it.good }, fix, weight)
        val row = SavedSet(time.truncatedTo(ChronoUnit.SECONDS), exercise.name, set, result.reps, result.good, fix, side?.label.orEmpty(), result.weight, why, BuildConfig.VERSION_NAME)
        saved += row
        runCatching { history.add(row) }.onFailure { error = "This set could not be saved. Check your phone's free storage." }
        put(w.kept(result))
        return result
    }

    val setName get() = if (set > item.sets) "Extra set" else "Set $set of ${item.sets}"
    /** Where the person is, such as "Exercise 2 of 5 · Set 1 of 3". */
    val place get() = (workout?.takeIf { it.spots.size > 1 }?.let { "Exercise ${it.index + 1} of ${it.spots.size} · " } ?: "") + setName

    /** The set just finished, while it can still be carried on. */
    val last get() = workout?.let { w -> w.last?.takeIf { w.part.isEmpty() } }
    /** Undoes the end of the last set, for when it ended by mistake. Its reps go on from where they were. */
    fun reopen() {
        val w = workout ?: return; val l = last ?: return
        val row = saved.lastOrNull()
        if (row != null && row.exercise == nameOf(l) && row.set == l.spot.set && row.side == l.spot.side?.label.orEmpty()) { saved.removeAt(saved.lastIndex); runCatching { history.dropLast() } }
        put(w.reopened())
        // The weight for the next set may have been changed since. This set goes on with its own.
        w.results.last().weight?.let { weight = it }
        startSet()
    }
    fun nameOf(l: Finished) = exercises.getValue(workout!!.chosen[l.index]).name

    /** Starts a set, or carries on with a paused one. */
    fun startSet() {
        val before = workout?.part ?: return
        workout = workout?.copy(last = null)
        rest?.cancel(); coach = Coach(exercise, side); live = Live(reps = before); error = null; ended = null; spokenCue = null; spokenAt = -CUE_GAP; noticedAt = -NOTICE_GAP; unseenSince = 0
        phase = Phase.WAITING; thumb = Hold(Sign.THUMB_UP); palm = Hold(Sign.OPEN_PALM); holding = false; repEnds.clear()
        earlier = before; before.forEach { _ -> repEnds += Long.MIN_VALUE }
        screen = Screen.WORKING
        say("${exercise.name}, ${if (set > item.sets) "extra set" else "set $set"}${side?.let { ", ${it.label} side" } ?: ""}. ${if (set == 1 && before.isEmpty()) (if (exercise.sideView) "Turn your side to the phone. " else "Face the phone. ") else ""}Thumbs up to ${if (before.isEmpty()) "start" else "continue"}.")
    }

    /** Starts the short countdown, after a thumbs up or a tap. */
    fun begin() {
        if (screen != Screen.WORKING || phase != Phase.WAITING) return
        phase = Phase.GET_READY; goAt = -1; startsIn = readySeconds; holding = false
        say("Get ready." + if (live.facing) " Turn your side to the phone." else "")
    }

    fun onBody(t: Long, body: Body?, sign: Sign? = null) {
        if (screen != Screen.WORKING) return
        if (phase == Phase.GET_READY) {
            if (goAt < 0) goAt = t + readySeconds * 1000
            val left = ((goAt - t + 999) / 1000).toInt().coerceAtLeast(0)
            if (left != startsIn && left in 1..3) say("$left")
            startsIn = left
            // Whatever moved before now was not part of the set.
            if (t >= goAt) { phase = Phase.COUNTING; coach = Coach(exercise, side); say("Go") }
        }
        val now = coach?.frame(t, body) ?: return
        val before = live.reps.size
        live = if (phase == Phase.COUNTING) now.copy(reps = earlier + now.reps) else Live(now.seen, now.missing, earlier, facing = now.facing)
        workout?.let { if (live.reps.size != it.part.size) put(it.copy(part = live.reps)) }
        if (phase == Phase.WAITING) { val start = thumb.see(t, sign); notice(t, thumb.holding, "Thumbs up seen"); if (start) begin() }
        if (phase == Phase.COUNTING) {
            while (repEnds.size < live.reps.size) repEnds += t
            val stop = palm.see(t, sign); notice(t, palm.holding, "Palm seen")
            if (stop) {
                // Letting go and lifting the hand can look like one more rep, when the arms are what counts.
                if (exercise.byArms) live = live.copy(reps = live.reps.take(repEnds.count { it <= palm.since - LIFT_MS }))
                finishSet(End.PALM); return
            }
        }
        // Counting aloud shows from a distance that reps are being seen. A correction is not talked over.
        val n = live.reps.size
        if (n > before && n == goal) say("$n. Target reached.") else if (n > before && t - spokenAt > 2000) say("$n")
        val fault = live.fault
        if (fault == null || holding) spokenCue = null
        else if (fault != spokenCue && t - spokenAt > CUE_GAP) { say(fault.cue); spokenCue = fault; spokenAt = t }
        if (live.seen) unseenSince = 0
        else if (unseenSince == 0L) unseenSince = t
        else if (t - unseenSince > 5000) { say(live.missing?.let { "I can't see your $it. Move back or tilt the phone." } ?: "I can't see you"); unseenSince = t + 10_000 }
        if (live.setDone) finishSet(if (live.seen) End.IDLE else End.AWAY)
    }

    /** The phone was picked up or fell over. That is not a rep. */
    fun onMoved() { if (screen == Screen.WORKING) coach?.phoneMoved() }

    /** Says that a sign was seen, so nobody has to walk up to the phone to check. */
    private fun notice(t: Long, seen: Boolean, words: String) {
        if (seen && !holding && t - noticedAt > NOTICE_GAP) { say(words); noticedAt = t }
        holding = seen
    }

    fun toggleCamera() { cameraShown = !cameraShown; picture = null }
    fun onPicture(b: Bitmap, mirror: Boolean = true) { if (cameraShown && screen == Screen.WORKING) { picture = b; mirrored = mirror } }
    fun dropPicture() { picture = null }

    fun onError(message: String) { if (screen == Screen.WORKING) { error = message; say(message) } }

    /** [why] is one of the words in [End]. A set that ended by itself says so, on screen and aloud. */
    fun finishSet(why: String = End.BUTTON) {
        hold(); ended = when (why) { End.IDLE -> "You stopped moving, so the set ended."; End.AWAY -> "You were out of view, so the set ended."; else -> null }
        val was = side; val result = keepSet(why = why)
        if (result == null) { error = "No reps were counted. Check where the phone is, then try again."; say("I didn't count any reps."); screen = Screen.READY; return }
        val w = workout!!; val next = w.next
        say((ended ?: "Set done.") + " ${reps(result.reps)}." + (if (result.fix.isEmpty()) "" else " Next time: ${result.fix}.") + when {
            was == Side.LEFT -> " Now your right side."
            !w.finished(w.index) -> " Rest for $restSeconds seconds."
            next != null -> " Next exercise: ${exercises.getValue(w.chosen[next]).name}."
            else -> " Workout done."
        })
        when {
            was == Side.LEFT -> { screen = Screen.REST; countDown(SWITCH_SECONDS) }
            !w.finished(w.index) -> { screen = Screen.REST; countDown(restSeconds) }
            next != null -> { val problem = error; put(w.copy(index = next)); enter(); error = problem }
            else -> screen = Screen.DONE
        }
    }

    private fun countDown(seconds: Int) {
        restLeft = seconds; restTotal = seconds; restPaused = false
        // Measured against the clock, because Android holds the app still while another one is open.
        restEnd = SystemClock.elapsedRealtime() + seconds * 1000L
        rest = viewModelScope.launch {
            var warned = seconds <= 10
            while (restLeft > 0) {
                delay(200)
                if (restPaused) continue
                restLeft = untilEnd()
                if (restLeft > 10) warned = false
                else if (!warned && restLeft > 0) { warned = true; say("Rest ends in ten seconds") }
            }
            startSet()
        }
    }
    private fun untilEnd() = ((restEnd - SystemClock.elapsedRealtime() + 999) / 1000).toInt().coerceAtLeast(0)
    /** Holds the countdown where it is, or lets it run on. */
    fun toggleRest() { if (screen == Screen.REST) { if (restPaused) restEnd = SystemClock.elapsedRealtime() + restLeft * 1000L; restPaused = !restPaused } }
    /** Makes this one rest longer or shorter. Taking off more than is left starts the next set. */
    fun addRest(seconds: Int) {
        if (screen != Screen.REST) return
        if (restPaused) restEnd = SystemClock.elapsedRealtime() + restLeft * 1000L
        restEnd += seconds * 1000L; restLeft = untilEnd(); restTotal = maxOf(restTotal, restLeft)
        if (restLeft == 0) startSet()
    }

    init { restore() }
    override fun onCleared() { tts.shutdown() }
    companion object { private const val FIRST_PLAN = "upper-body-pull"; const val REST_SECONDS = 75; const val SWITCH_SECONDS = 20; const val READY_SECONDS = 8; const val CUE_GAP = 8000L; const val NOTICE_GAP = 5000L; const val LIFT_MS = 700L }
}
