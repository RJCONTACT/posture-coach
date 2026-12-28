package com.posturecoach

import android.app.Application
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
import java.util.Locale

enum class Screen { HOME, READY, WORKING, REST, DONE }
data class SetResult(val exercise: String, val reps: Int, val good: Int, val worst: Rule?)

class CoachModel(app: Application) : AndroidViewModel(app) {
    private val assets = app.assets
    private fun text(path: String) = assets.open(path).bufferedReader().use { it.readText() }
    val exercises = assets.list("exercises")!!.filter { it.endsWith(".md") }
        .associate { f -> f.removeSuffix(".md").let { it to Exercise.parse(it, text("exercises/$f")) } }
    val plan = Plan.parse(text("plans/" + assets.list("plans")!!.first { it.endsWith(".md") }))
    val chosen = mutableStateListOf<String>().apply { addAll(plan.items.map { it.options.first() }) }

    var screen by mutableStateOf(Screen.HOME); private set
    var index by mutableIntStateOf(0); private set
    var set by mutableIntStateOf(1); private set
    var live by mutableStateOf(Live()); private set
    var error by mutableStateOf<String?>(null)
    var restLeft by mutableIntStateOf(0); private set
    var sound by mutableStateOf(true)
    val results = mutableStateListOf<SetResult>()

    val item get() = plan.items[index]
    val exercise get() = exercises.getValue(chosen[index])

    private var coach: Coach? = null
    private var rest: Job? = null
    private var spokenCue: Rule? = null
    private var spokenAt = 0L
    private var unseenSince = 0L
    private var ttsReady = false
    private val tts: TextToSpeech = TextToSpeech(app) { if (it == TextToSpeech.SUCCESS) voiceReady() }

    private fun voiceReady() { ttsReady = true; tts.language = Locale.getDefault() }
    private fun say(s: String) { if (sound && ttsReady) tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, s) }

    fun swap(i: Int) { val o = plan.items[i].options; chosen[i] = o[(o.indexOf(chosen[i]) + 1) % o.size] }
    fun open(i: Int) { rest?.cancel(); index = i; set = 1; error = null; screen = Screen.READY }
    fun startWorkout() { results.clear(); open(0) }
    fun home() { rest?.cancel(); coach = null; tts.stop(); screen = Screen.HOME }

    fun startSet() {
        rest?.cancel(); coach = Coach(exercise); live = Live(); error = null; spokenCue = null; unseenSince = 0
        screen = Screen.WORKING
        say("${exercise.name}, set $set. I'm watching.")
    }

    fun onBody(t: Long, body: Body?) {
        if (screen != Screen.WORKING) return
        live = coach?.frame(t, body) ?: return
        val fault = live.fault
        if (fault == null) spokenCue = null
        else if (fault != spokenCue && t - spokenAt > 2500) { say(fault.cue); spokenCue = fault; spokenAt = t }
        if (live.seen) unseenSince = 0
        else if (unseenSince == 0L) unseenSince = t
        else if (t - unseenSince > 5000) { say(live.missing?.let { "I can't see your $it" } ?: "I can't see you"); unseenSince = t + 10_000 }
        if (live.setDone) finishSet()
    }

    fun onError(message: String) { if (screen == Screen.WORKING) { error = message; say(message) } }

    fun finishSet() {
        val reps = live.reps
        coach = null
        if (reps.isEmpty()) { screen = Screen.READY; return }
        val good = reps.count { it.good }
        val worst = reps.flatMap { it.faults }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        results += SetResult(exercise.name, reps.size, good, worst)
        say("Set done. ${reps.size} reps, $good good." + (worst?.let { " Next time: ${it.cue}." } ?: ""))
        when {
            set < item.sets -> { set++; screen = Screen.REST; countDown() }
            index < plan.items.lastIndex -> open(index + 1)
            else -> screen = Screen.DONE
        }
    }

    private fun countDown() {
        rest = viewModelScope.launch {
            for (s in REST_SECONDS downTo 1) { restLeft = s; if (s == 10) say("Ten seconds"); delay(1000) }
            startSet()
        }
    }

    override fun onCleared() { tts.shutdown() }
    companion object { const val REST_SECONDS = 75 }
}
