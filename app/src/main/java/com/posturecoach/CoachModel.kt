package com.posturecoach

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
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
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import java.util.UUID

enum class Screen { HOME, PLAN, LIBRARY, EDIT, CHOOSE, READY, WORKING, REST, DONE, HISTORY }
/** A set waits for a thumbs up, gives time to take hold of the weight, then counts. */
enum class Phase { WAITING, GET_READY, COUNTING }
data class SetResult(val exercise: String, val reps: Int, val good: Int, val worst: Rule?)

class CoachModel(app: Application) : AndroidViewModel(app) {
    private val assets = app.assets
    private fun text(path: String) = assets.open(path).bufferedReader().use { it.readText() }
    val exercises = assets.list("exercises")!!.filter { it.endsWith(".md") }
        .associate { f -> f.removeSuffix(".md").let { it to Exercise.parse(it, text("exercises/$f")) } }
    /** The routine that comes with the app. */
    val builtIn = Plan.parse(text("plans/" + assets.list("plans")!!.first { it.endsWith(".md") }))
    /** What is being done now: the built-in routine, someone's own, or a single exercise. */
    var plan by mutableStateOf(builtIn); private set
    val chosen = mutableStateListOf<String>().apply { addAll(plan.items.map { it.options.first() }) }

    private val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var screen by mutableStateOf(Screen.HOME); private set
    var index by mutableIntStateOf(0); private set
    var set by mutableIntStateOf(1); private set
    /** The arm or leg being worked, or null when both work together. */
    var side by mutableStateOf<Side?>(null); private set
    var live by mutableStateOf(Live()); internal set
    var phase by mutableStateOf(Phase.WAITING); private set
    /** Seconds until counting begins, while getting ready. */
    var startsIn by mutableIntStateOf(0); private set
    /** True while a hand sign is being held but not yet long enough. */
    var holding by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null)
    var restLeft by mutableIntStateOf(0); private set
    var restTotal by mutableIntStateOf(REST_SECONDS); private set
    var sound by mutableStateOf(true)
    var cameraShown by mutableStateOf(false); private set
    var picture by mutableStateOf<Bitmap?>(null); private set
    val results = mutableStateListOf<SetResult>()
    private val history = History(File(app.filesDir, "history.tsv"))
    val saved = mutableStateListOf<SavedSet>().apply { addAll(history.all()) }

    /** The usual rest between sets, kept on the phone. */
    var restSeconds by mutableIntStateOf(settings.getInt("rest", REST_SECONDS)); private set
    fun changeRest(seconds: Int) { restSeconds = (restSeconds + seconds).coerceIn(15, 600); settings.edit().putInt("rest", restSeconds).apply() }

    val item get() = plan.items[index]
    val exercise get() = exercises.getValue(chosen[index])

    /** One day is one session. These are the sets from the last earlier day with this exercise. */
    val lastTime: List<SavedSet> get() {
        val earlier = saved.filter { it.exercise == exercise.name && it.time.toLocalDate() < LocalDate.now() }
        val day = earlier.maxOfOrNull { it.time.toLocalDate() }
        return earlier.filter { it.time.toLocalDate() == day }
    }
    /** Reps in this same set last time, or null if it was never done. */
    val lastReps get() = lastTime.lastOrNull { it.set == set && it.side == side?.label.orEmpty() }?.reps

    private var coach: Coach? = null
    private var thumb = Hold(Sign.THUMB_UP)
    private var palm = Hold(Sign.OPEN_PALM)
    private var goAt = -1L
    private val repEnds = mutableListOf<Long>()
    private var rest: Job? = null
    private var spokenCue: Rule? = null
    private var spokenAt = 0L
    private var unseenSince = 0L
    private var ttsReady = false
    private val tts: TextToSpeech = TextToSpeech(app) { if (it == TextToSpeech.SUCCESS) voiceReady() }

    private fun voiceReady() { ttsReady = true; tts.language = Locale.getDefault() }
    private fun say(s: String) { if (sound && ttsReady) tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, s) }

    fun swap(i: Int) { val o = plan.items[i].options; chosen[i] = o[(o.indexOf(chosen[i]) + 1) % o.size] }
    fun open(i: Int) { rest?.cancel(); index = i; set = 1; side = if (exercise.eachSide) Side.LEFT else null; error = null; screen = Screen.READY }
    fun startWorkout() { results.clear(); open(0) }
    fun home() { rest?.cancel(); if (coach != null) keepSet(); coach = null; tts.stop(); screen = Screen.HOME }

    /** People's own routines, kept on the phone. */
    val routines = mutableStateListOf<Routine>().apply { addAll(Routines.read(settings.getString("routines", null))) }
    /** The person's own routine that is open, or null for the built-in one. */
    var active by mutableStateOf<Routine?>(null); private set
    /** True when one exercise was picked from the full list. */
    var alone by mutableStateOf(false); private set
    /** The search on the exercise list. */
    var words by mutableStateOf("")
    var group by mutableStateOf("")

    fun planOf(r: Routine) = Routines.asPlan(r, exercises.keys)
    private fun use(p: Plan) { if (p != plan) { plan = p; chosen.clear(); chosen.addAll(p.items.map { it.options.first() }); index = 0 } }
    fun show(r: Routine?) { active = r; alone = false; use(r?.let(::planOf) ?: builtIn); screen = Screen.PLAN }
    fun browse() { words = ""; group = ""; screen = Screen.LIBRARY }
    fun single(id: String) { active = null; alone = true; use(Plan(exercises.getValue(id).name, listOf(PlanItem(listOf(id), 3, "10", "")))); startWorkout() }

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
        if (store(if (draft.id.isEmpty()) routines + r else routines.map { if (it.id == r.id) r else it })) show(r)
    }
    fun deleteRoutine() { if (store(routines.filter { it.id != draft.id })) { active = null; use(builtIn); screen = Screen.HOME } }

    /** One screen back. */
    fun back() = when (screen) {
        Screen.READY -> screen = if (alone) Screen.LIBRARY else Screen.PLAN
        Screen.CHOOSE -> { draftError = null; screen = Screen.EDIT }
        Screen.EDIT -> if (draft == before) leave() else leaving = true
        else -> home()
    }

    fun showHistory() { screen = Screen.HISTORY }
    fun clearHistory() { history.clear(); saved.clear() }

    /** Adds the current set to the results and saves it on the phone. */
    private fun keepSet(): SetResult? {
        val reps = live.reps
        if (reps.isEmpty()) return null
        val worst = reps.flatMap { it.faults }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        val result = SetResult(exercise.name + (side?.let { ", ${it.label}" } ?: ""), reps.size, reps.count { it.good }, worst)
        results += result
        val row = SavedSet(LocalDateTime.now(), exercise.name, set, result.reps, result.good, worst?.cue.orEmpty(), side?.label.orEmpty())
        saved += row
        runCatching { history.add(row) }.onFailure { error = "This set could not be saved. Check your phone's free storage." }
        return result
    }

    fun startSet() {
        rest?.cancel(); coach = Coach(exercise, side); live = Live(); error = null; spokenCue = null; unseenSince = 0
        phase = Phase.WAITING; thumb = Hold(Sign.THUMB_UP); palm = Hold(Sign.OPEN_PALM); holding = false; repEnds.clear()
        screen = Screen.WORKING
        say("${exercise.name}, set $set${side?.let { ", ${it.label} side" } ?: ""}. Thumbs up to start.")
    }

    /** Starts the short countdown, after a thumbs up or a tap. */
    fun begin() {
        if (screen != Screen.WORKING || phase != Phase.WAITING) return
        phase = Phase.GET_READY; goAt = -1; startsIn = READY_SECONDS; holding = false
        say("Get ready. Three, two, one.")
    }

    fun onBody(t: Long, body: Body?, sign: Sign? = null) {
        if (screen != Screen.WORKING) return
        if (phase == Phase.GET_READY) {
            if (goAt < 0) goAt = t + READY_SECONDS * 1000
            startsIn = ((goAt - t + 999) / 1000).toInt().coerceAtLeast(0)
            // Whatever moved before now was not part of the set.
            if (t >= goAt) { phase = Phase.COUNTING; coach = Coach(exercise, side); say("Go") }
        }
        val now = coach?.frame(t, body) ?: return
        live = if (phase == Phase.COUNTING) now else Live(now.seen, now.missing)
        if (phase == Phase.WAITING) { val start = thumb.see(t, sign); holding = thumb.holding; if (start) begin() }
        if (phase == Phase.COUNTING) {
            while (repEnds.size < live.reps.size) repEnds += t
            val stop = palm.see(t, sign); holding = palm.holding
            if (stop) {
                // Letting go and lifting the hand can look like one more rep.
                live = live.copy(reps = live.reps.take(repEnds.count { it <= palm.since - LIFT_MS }))
                finishSet(); return
            }
        }
        val fault = live.fault
        if (fault == null || holding) spokenCue = null
        else if (fault != spokenCue && t - spokenAt > 2500) { say(fault.cue); spokenCue = fault; spokenAt = t }
        if (live.seen) unseenSince = 0
        else if (unseenSince == 0L) unseenSince = t
        else if (t - unseenSince > 5000) { say(live.missing?.let { "I can't see your $it" } ?: "I can't see you"); unseenSince = t + 10_000 }
        if (live.setDone) finishSet()
    }

    fun toggleCamera() { cameraShown = !cameraShown; picture = null }
    fun onPicture(b: Bitmap) { if (cameraShown && screen == Screen.WORKING) picture = b }
    fun dropPicture() { picture = null }

    fun onError(message: String) { if (screen == Screen.WORKING) { error = message; say(message) } }

    fun finishSet() {
        val result = keepSet()
        coach = null; holding = false
        if (result == null) { say("No reps counted"); screen = Screen.READY; return }
        say("Set done. ${result.reps} reps, ${result.good} good." + (result.worst?.let { " Next time: ${it.cue}." } ?: ""))
        when {
            side == Side.LEFT -> { side = Side.RIGHT; screen = Screen.REST; countDown(SWITCH_SECONDS) }
            set < item.sets -> { set++; if (side != null) side = Side.LEFT; screen = Screen.REST; countDown(restSeconds) }
            index < plan.items.lastIndex -> open(index + 1)
            else -> screen = Screen.DONE
        }
    }

    private fun countDown(seconds: Int) {
        restLeft = seconds; restTotal = seconds
        rest = viewModelScope.launch {
            while (restLeft > 0) { if (restLeft == 10) say("Ten seconds"); delay(1000); restLeft-- }
            startSet()
        }
    }
    /** Makes this one rest longer or shorter. Taking off more than is left starts the next set. */
    fun addRest(seconds: Int) {
        if (screen != Screen.REST) return
        restLeft = (restLeft + seconds).coerceAtLeast(0); restTotal = maxOf(restTotal, restLeft)
        if (restLeft == 0) startSet()
    }

    override fun onCleared() { tts.shutdown() }
    companion object { const val REST_SECONDS = 75; const val SWITCH_SECONDS = 20; const val READY_SECONDS = 3; const val LIFT_MS = 700L }
}
