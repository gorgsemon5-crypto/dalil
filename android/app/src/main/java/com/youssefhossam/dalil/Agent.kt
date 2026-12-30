package com.youssefhossam.dalil

import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import com.youssefhossam.dalil.ink.InkCompose

/**
 * Dalil 10x Execution Engine:
 * 1. Instant 0ms LocalTools (math, conversions, world clock, battery/storage)
 * 2. Instant 0.1s OS shortcuts & Intent Teleportation (Maps, YouTube, Play Store, 19 Settings, Timers/Alarms)
 * 3. Instant ~1s Learned Skill Macro Replay (0 LLM calls, semantic viewId/label resolution)
 * 4. Full-Duplex Gemini Live Mode (`gemini-live-1`) OR Multi-Provider Streaming Turn Loop
 *    (ChatGPT SIWC / DeepSeek Flash / Gemini 3.8 Flash / Claude Bridge)
 * 5. Anti-hijack Speaking UX: never blindly cancels on distant room chatter; supports `ignore` command,
 *    8s follow-up window in Smart mode, live screen-change guard, loop breaker, and anchored Answer Cards!
 */
class Agent(private val svc: AgentService) {
    private val uncaught = CoroutineExceptionHandler { _, e -> L.w(AgentService.TAG, "uncaught agent coroutine error: ${e.message ?: e.javaClass.simpleName}") }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + uncaught)
    private val main = Handler(Looper.getMainLooper())
    private val prefs get() = svc.prefs

    /** What the user asked Dalil to keep, or nothing at all while long memory is off in Settings. */
    private fun remembered(): String = if (prefs.longMemory) LongMemory.of(svc).block() else ""
    private val chatGptAuth by lazy { ChatGptAuth(prefs) }
    private val skydiveAuth by lazy { SkydiveAuth(prefs) }

    private var taskJob: Job? = null
    private var turnJob: Deferred<End>? = null
    private var current: Task? = null
    private var reply: CompletableDeferred<String>? = null
    private var lastScroll: String? = null
    private var prefetch: Deferred<Observation>? = null
    private var lastUserTouch = 0L
    private var planner: Planner? = null
    var liveClient: LiveSession? = null
        private set

    // Early open: "open X and ..." opens X while the user still speaks.
    private var earlyOpenName: String? = null
    private var earlyOpenSince = 0L
    private var earlyOpened: String? = null
    @Volatile private var taskRunning = false
    private var pausedTaskText: String? = null

    /** The request in flight, written down so a renewal, a pause or a restart can pick it up. */
    private val requests by lazy { RequestStore.of(svc) }
    private var lastTaskSummary: String = ""
    private val conversation = ConversationMemory()

    val busy get() = taskRunning && taskJob?.isActive == true
    val waiting get() = reply != null
    var userArabic = svc.prefs.languageMode == "ar"
        private set
    private val uiRes get() = Strings.of(svc, prefs)

    private enum class End { CONTINUE, DONE, STOPPED, IGNORED }

    private fun log(msg: String) = L.i(TAG, msg)

    // ---- Live Session Lifecycle (Gemini Live + OpenAI Realtime) ----

    fun startLiveIfSelected(): Boolean {
        val isSkydive = prefs.provider == "skydive"
        val isGemini = prefs.provider == "gemini_live"
        val isOpenAI = prefs.provider == "openai_realtime"
        if (!isSkydive && !isGemini && !isOpenAI) return false

        val autoSleep = prefs.micMode != "live"
        val sleepAfterMs = prefs.followUpSeconds.coerceAtLeast(4) * 1000L
        val onStateCb: (AgentState, String?) -> Unit = { st, det ->
            svc.overlay.state(st)
            if (det != null) svc.overlay.detail(det)
        }
        val onUserCb: (String) -> Unit = { txt ->
            if (Words.hasArabic(txt)) userArabic = true
            svc.overlay.userText(txt)
            // «لو محمد بعت رُد عليه» is a promise only this code can keep: the live model can say it saved
            // something it cannot. A sentence the local parsers recognise is handed to them as well.
            if (txt.split(' ').size > 2 &&
                (StandingGoal.parse(txt, System.currentTimeMillis()) != null || AutoReplyRules.parse(txt) != null)
            ) {
                scope.launch { handleWithPatterns(txt, typedByUser = false) }
            }
        }
        val onAgentCb: (String) -> Unit = { txt ->
            svc.overlay.showAnswer(txt, anchorBounds = null, onFollowUp = { sendFollowUp(it) })
        }
        val onRmsCb: (Float) -> Unit = { rms -> svc.overlay.level(rms) }
        val onMicSleepCb: () -> Unit = {
            if (prefs.micMode == "wake") svc.armWakeIfEnabled() else svc.overlay.state(AgentState.IDLE)
        }
        val onErrCb: (String) -> Unit = { err ->
            AgentService.recordFault(providerDisplayName(), err)
            svc.overlay.agentText(err, 6000)
            svc.overlay.state(AgentState.IDLE)
            if (prefs.micMode == "wake") svc.armWakeIfEnabled()
        }

        if (isSkydive) {
            if (!prefs.skydiveSignedIn) {
                svc.overlay.agentText(uiRes.getString(R.string.skydive_sign_in_required), 4500)
                return false
            }
            stopLive()
            liveClient = SkydiveClient(
                svc = svc,
                auth = skydiveAuth,
                onState = onStateCb,
                onAgentTranscript = onAgentCb,
                onError = onErrCb,
                onSessionEnded = { notice -> main.post { if (svc.sessionOn) svc.endSession("skydive ended", notice) } },
            ).also { it.start() }
            return true
        }

        if (isOpenAI) {
            val key = prefs.openaiKey
            if (key.isNullOrBlank()) {
                svc.overlay.agentText(uiRes.getString(R.string.err_add_openai_key), 4500)
                return false
            }
            stopLive()
            liveClient = OpenAIRealtimeClient(
                svc = svc,
                apiKey = key,
                model = prefs.openaiRealtimeModel,
                voiceName = prefs.openaiVoice,
                autoSleep = autoSleep,
                sleepAfterMs = sleepAfterMs,
                onState = onStateCb,
                onUserTranscript = onUserCb,
                onAgentTranscript = onAgentCb,
                onRms = onRmsCb,
                onMicSleep = onMicSleepCb,
                onError = onErrCb,
                conversationContext = { conversation.promptBlock() },
                onTurnRecorded = conversation::record,
            ).also { it.start() }
            return true
        }

        val key = prefs.geminiKey
        if (key.isNullOrBlank()) {
            svc.overlay.agentText(uiRes.getString(R.string.err_add_gemini_key), 4500)
            return false
        }
        stopLive()
        liveClient = GeminiLiveClient(
            svc = svc,
            apiKey = key,
            model = prefs.geminiLiveModel,
            voiceName = prefs.geminiVoice,
            autoSleep = autoSleep,
            sleepAfterMs = sleepAfterMs,
            onState = onStateCb,
            onUserTranscript = onUserCb,
            onAgentTranscript = onAgentCb,
            onRms = onRmsCb,
            onMicSleep = onMicSleepCb,
            onError = onErrCb,
            conversationContext = { conversation.promptBlock() },
            onTurnRecorded = conversation::record,
        ).also { it.start() }
        return true
    }

    fun stopLive() {
        liveClient?.close()
        liveClient = null
    }

    fun onScreenMutated() {
        liveClient?.pushScreenIfChanged(force = false)
    }

    fun onWindowChanged() {
        liveClient?.pushScreenIfChanged(force = true)
    }

    // ---- Voice, PTT, Touch & Pill Input ----

    fun onSpeechStart() {
        if (!busy && reply == null) svc.overlay.state(AgentState.HEARING)
        if (!busy && reply == null && prefetch == null) prefetch = scope.async { look(null, 1) }
    }

    fun onSpeech(raw: String, final: Boolean, nearField: Boolean) {
        val text = raw.trim()
        if (text.isEmpty()) return
        if (Words.isStop(text)) {
            if (busy || reply != null) stopTask(spoken = true)
            return
        }
        svc.overlay.userText(text)
        if (!final) {
            // A task starts on the final text only. Partial text changes while the user speaks.
            if (reply == null && !busy && nearField) earlyOpen(text)
            return
        }
        earlyOpenName = null
        earlyOpened = null
        reply?.let { it.complete(text); return }

        val task = current
        if (busy && task != null) {
            // 0-LLM instant pause / quiet / status commands even while a task is running!
            when (QuickCommandMatcher.match(text)) {
                QuickCommand.Wait -> { pauseActiveTask(); return }
                QuickCommand.Quiet -> { setSpokenQuiet(true); return }
                QuickCommand.Talk -> { setSpokenQuiet(false); return }
                QuickCommand.Status -> { announceStatus(); return }
                else -> {}
            }
            // Anti-hijack rule: ignore distant room speech while a task is actively running!
            if (!nearField) {
                log("ignored faint background speech during task: $text")
                return
            }
            addWhileBusy(text)
            return
        }
        log("heard (near=$nearField): $text")
        handle(text)
    }

    /** Requests that wait for the end of the active task. */
    private val queuedRequests = ArrayDeque<String>()
    private var queueJob: Job? = null

    /** Changes the active task or puts the request in the queue. Returns false when nothing can take the request. */
    private fun addWhileBusy(text: String): Boolean {
        val next = BusyRequest.route(text, queueByDefault = prefs.whileBusy == "queue")
        if (next.queue) {
            queuedRequests.addLast(next.text)
            log("queue (${queuedRequests.size}): ${next.text}")
            svc.overlay.agentText(uiRes.getString(R.string.busy_queued, queuedRequests.size, next.text), 2500)
            return true
        }
        val task = current ?: return false
        task.added += text
        log("steer: $text")
        turnJob?.cancel(CancellationException("steer"))
        return true
    }

    /**
     * Runs the next request in the queue. After a failed task the queue is dropped,
     * because the next request can depend on a result that does not exist.
     */
    private fun startNextInQueue(ok: Boolean, showsAnswer: Boolean) {
        queueJob?.cancel()
        if (queuedRequests.isEmpty()) return
        if (!ok) {
            log("queue: dropped ${queuedRequests.size} after a failed task")
            queuedRequests.clear()
            svc.overlay.agentText(uiRes.getString(R.string.busy_cleared), 2500)
            return
        }
        queueJob = scope.launch {
            // Give the user time to read the answer.
            delay(if (showsAnswer) 3000 else 250)
            // A newer task runs now. The queue continues when that task ends.
            if (busy || reply != null) return@launch
            val next = queuedRequests.removeFirstOrNull() ?: return@launch
            log("queue: start \"$next\"")
            handle(next)
        }
    }

    private fun clearQueue() {
        queueJob?.cancel()
        queuedRequests.clear()
    }

    /**
     * "Open X and ..." opens X at once, while the user still speaks. An open is safe and easy to undo.
     * The app name must be the same in two partial texts that are 300 ms apart, because partial text changes.
     */
    private fun earlyOpen(partial: String) {
        val name = Instant.leadingOpen(partial, svc.apps)
        if (name == null) { earlyOpenName = null; return }
        val now = SystemClock.uptimeMillis()
        if (name != earlyOpenName) {
            earlyOpenName = name
            earlyOpenSince = now
            return
        }
        if (earlyOpened == name || now - earlyOpenSince < EARLY_OPEN_STABLE_MS) return
        val component = svc.apps.find(name) ?: return
        earlyOpened = name
        log("early open \"$name\" while the user speaks -> ${if (svc.apps.launch(component)) "opened ${component.packageName}" else "failed"}")
    }

    fun sendFollowUp(question: String) {
        val q = question.trim()
        if (q.isEmpty()) return
        if (liveClient != null) { liveClient?.sendText(q); return }
        handle(q)
    }

    fun onHiddenFromShare() { liveClient?.onHiddenFromShare() }

    /** Main entry point for spoken, typed, assistant, widget, and text-selection requests. */
    /** The current position, or null when there is no permission or no fix. */
    private suspend fun fixCoords(): Pair<Double, Double>? {
        val at = runCatching { Place(svc).position(8_000L, explicit = true) }.getOrNull() ?: return null
        return at.latitude to at.longitude
    }

    /** «سجّل المكان ده اسمه البيت» / «لما أوصل البيت شغّل الكشاف» — a place, then an action on arriving. */
    private fun handlePlacePhrase(phrase: PlacePhrases.Phrase) {
        scope.launch {
            when (phrase) {
                is PlacePhrases.Phrase.Save -> {
                    val fix = fixCoords()
                    if (fix == null) {
                        svc.overlay.agentText("محتاج الموقع يتقري الأول (الصلاحية أو الإشارة)", 5000)
                        return@launch
                    }
                    svc.placeWatches.save(
                        PlaceWatch(id = phrase.name, label = phrase.name, lat = fix.first, lon = fix.second),
                    )
                    svc.ledger.add(LogEntry(System.currentTimeMillis(), "place", "saved ${phrase.name}", true))
                    svc.overlay.agentText("سجّلت «${phrase.name}» هنا", 4000)
                }
                is PlacePhrases.Phrase.Arrive, is PlacePhrases.Phrase.Leave -> {
                    val name = when (phrase) {
                        is PlacePhrases.Phrase.Arrive -> phrase.name
                        is PlacePhrases.Phrase.Leave -> phrase.name
                        else -> ""
                    }
                    val action = when (phrase) {
                        is PlacePhrases.Phrase.Arrive -> phrase.action
                        is PlacePhrases.Phrase.Leave -> phrase.action
                        else -> ""
                    }
                    val existing = svc.placeWatches.all().firstOrNull { Words.norm(it.label) == Words.norm(name) }
                    if (existing == null) {
                        svc.overlay.agentText("مش عارف «$name» — قول «سجّل المكان ده اسمه $name» الأول", 6000)
                        return@launch
                    }
                    val updated = existing.copy(
                        action = action,
                        onArrive = phrase is PlacePhrases.Phrase.Arrive,
                        onLeave = phrase is PlacePhrases.Phrase.Leave,
                        lastInside = false,
                    )
                    svc.placeWatches.save(updated)
                    svc.overlay.agentText("تمام، هعمل «$action» لما ${if (updated.onArrive) "أوصل" else "أسيب"} «$name»", 5000)
                }
            }
        }
    }

    /** One look at the screen, in the small comparable form the pure helpers take. */
    private fun snapOf(o: Observation): Snap = Snap(
        o.pkg,
        o.elements.map {
            SnapItem(
                it.label.ifBlank { it.value }, it.value, it.viewId, it.role,
                it.bounds.left.toString() + "," + it.bounds.top.toString(), it.editable,
            )
        },
    )

    fun handle(text: String, typedByUser: Boolean = false) {
        if (!svc.sessionOn) return
        // What the user types in Dalil's own box is their writing, and style memory learns from it.
        if (typedByUser && prefs.styleMemory && text.trim().length >= 6) {
            runCatching { svc.styleStore.record(text.trim()) }
        }
        userArabic = when (prefs.languageMode) {
            "ar" -> true
            "en" -> false
            else -> Words.hasArabic(text)
        }
        // «واتساب… محمد… قوله هتأخر» arrives as pieces: join them into the one request they meant.
        val joined = Fragments.join(text.split('…', ',', '،').map { it.trim() }.filter { it.isNotEmpty() })
            .takeIf { Fragments.isOneRequest(text.split('…', ',', '،')) } ?: text
        val trimmed = joined.trim()
        if (trimmed.isEmpty()) return
        svc.overlay.hideAnswer()
        svc.overlay.hideCommandBar()

        // «ده» / «اللي فوق» / «التاني»: point at what is already on the screen instead of naming it.
        if (trimmed.split(' ').size <= 4) {
            val obs0 = runCatching { svc.screen.tree() }.getOrNull()
            val snap0 = obs0?.let { snapOf(it) }
            val target = snap0?.let { Deixis.resolve(trimmed, it) }
            if (snap0 != null && obs0 != null && target != null) {
                val el = obs0.elements.getOrNull(snap0.items.indexOf(target))
                if (el != null) {
                    runInstant(listOf("tap #" + el.id))
                    conversation.record(ConversationTurn(trimmed, "", "tap #" + el.id))
                    return
                }
            }
        }

        // 0. Zero-LLM 0ms Instant Voice Control Commands (pause, resume, quiet, talk, status, close app, split screen).
        QuickCommandMatcher.match(trimmed)?.let { qc ->
            if (handleQuickCommand(qc)) return
        }

        // The model reads the sentence first and answers in one JSON shape. Only a command Dalil already
        // knows how to run - a phone verb, a quick command, a sum, a yes/no - skips it. The patterns in
        // handleWithPatterns stay as the fallback: no network, no key, or nothing usable back.
        if (needsModelFirst(trimmed)) {
            scope.launch {
                val u = understandWithModel(trimmed)
                if (u == null || !applyUnderstanding(u)) handleWithPatterns(trimmed, typedByUser)
            }
            return
        }
    }

    /**
     * The rest of the pipeline: what Dalil does with a sentence once it is not a model-read request.
     * Unchanged on purpose - this is the path every working command already takes.
     */
    private fun handleWithPatterns(trimmed: String, typedByUser: Boolean) {
        // A fact or a standing task is handled here and now, even while a Live session runs: the model must
        // never answer "saved" for something only this code can actually save.
        val localFirst = LongMemory.saidFact(trimmed) != null ||
            StandingGoal.parse(trimmed, System.currentTimeMillis()) != null
        if (!localFirst && liveClient != null &&
            (prefs.provider == "skydive" || prefs.provider == "gemini_live" || prefs.provider == "openai_realtime")
        ) {
            liveClient?.sendText(trimmed)
            return
        }
        // A task runs now: change it, or put the request in the queue.
        if (busy && addWhileBusy(trimmed)) return
        svc.wake.stop()

        // 1. Zero-LLM 0ms Offline Phone Tools (math, conversions, world clock, battery, storage).
        LocalTools.answer(svc, trimmed)?.let { ans ->
            log("local tool answered in 0ms: $ans")
            showLocalAnswer(ans)
            return
        }

        // 1a. «افتكر إن…»: a fact about the user, kept on the phone with no model and no network.
        LongMemory.saidFact(trimmed)?.let { fact ->
            if (!prefs.longMemory) {
                val line = "أقدر أحفظها، بس فعّل «الذاكرة الطويلة» من إعدادات دليل الأول"
                svc.overlay.agentText(line, 4500)
                svc.voice.say(line)
                return
            }
            val kept = LongMemory.of(svc).remember(fact)
            val line = if (kept) "حفظتها: $fact" else "فاكرها أصلاً"
            svc.overlay.agentText(line, 4000)
            svc.voice.say(line)
            return
        }

        // 1b. A phrase the user taught themselves. The line they taught may be a command or plain Arabic;
        // only a command can run here, so anything else is a request like any other and goes to the model
        // instead of dying as an unknown verb.
        Instant.userCommands?.match(trimmed)?.let { line ->
            if (Grammar.parse(line) != null) {
                runInstant(listOf(line))
                return
            }
            val routed = runCatching {
                BrainSuggest.suggestion(
                    brain = svc.brain,
                    text = line,
                    apps = runCatching { svc.apps.labels() }.getOrDefault(emptyList()),
                    contacts = runCatching { Contacts(svc).names() }.getOrDefault(emptyList()),
                    places = runCatching { svc.placeWatches.all().map { it.label } }.getOrDefault(emptyList()),
                )
            }.getOrNull()
            if (routed != null && Grammar.parse(routed) != null) {
                runInstant(listOf(routed))
                return
            }
            startTask(line)
            return
        }

        // 2. Zero-LLM 0.1s OS shortcuts ("back", "scroll down", "open WhatsApp").
        Instant.match(trimmed, lastScroll, svc.apps)?.let { lines ->
            runInstant(lines)
            // "Back" and "scroll" are not worth a place in the memory. An opened app is: the next request can refer to it.
            if (lines.any { it.startsWith("open") }) conversation.record(ConversationTurn(trimmed, "", lines.joinToString("; ")))
            return
        }

        // 3. Zero-LLM 0.2s Intent Teleportation (Maps, YouTube, Play Store, 19 Settings, Timers).
        if (prefs.teleportEnabled) {
            Teleport.matchInstant(trimmed)?.let { tp ->
                if (tp.completesTask) {
                    runInstant(listOf(tp.cmdLine))
                    conversation.record(ConversationTurn(trimmed, "", tp.cmdLine))
                    return
                }
            }
        }

        // 4. Zero-LLM Learned Skill Macro Replay ("Do once -> instant forever").
        if (prefs.macroReplayEnabled) {
            svc.memory.matchMacro(trimmed)?.let { macro ->
                runMacro(macro, trimmed)
                conversation.record(ConversationTurn(trimmed, "", "replayed the saved routine \"${macro.name}\""))
                return
            }
        }

        // «ذاكرة ٢٥ دقيقة» / «خلص المذاكرة»: the phone goes quiet for a while, then says how long it was.
        val studyStop = StudyMode.isStop(trimmed)
        val studyStart = if (studyStop) null else StudyMode.parse(trimmed)
        if (studyStop || studyStart != null) {
            // The switch is the gate, and it says so instead of quietly doing nothing.
            if (!prefs.studyMode) {
                val line = "وضع المذاكرة مقفول في إعدادات دليل"
                svc.overlay.agentText(line, 4000)
                svc.voice.say(line)
                return
            }
            if (studyStop) {
                val ended = svc.study.stop()
                val line = if (ended == null) "مفيش مذاكرة شغالة" else "وقفت المذاكرة"
                svc.overlay.agentText(line, 4000)
                svc.voice.say(line)
                return
            }
            val minutes = studyStart ?: 25
            svc.study.start(minutes = minutes)
            val line = "مذاكرة $minutes دقيقة، هسكت لحد ما تخلص"
            svc.overlay.agentText(line, 4000)
            svc.voice.say(line)
            return
        }

        // «فاكر حاجة عن…»: the words of a screen the user asked about earlier, from their own phone.
        if (prefs.visualMemory) {
            VisualMemory.query(trimmed)?.let { query ->
                val hit = VisualMemory.find(svc.seenScreens.all(), query, System.currentTimeMillis())
                val answer = if (hit == null) "مش فاكر إنك شفت حاجة عن «$query»"
                else "آخر حاجة شفتها عن «$query»: ${hit.text.take(200)}"
                svc.overlay.agentText(answer, 8000)
                svc.voice.say(answer)
                return
            }
        }

        // «قوللي لما محمد يبعت»: a watch on the notifications, no model call.
        if (prefs.smartWatch) {
            SmartWatches.parse(trimmed, System.currentTimeMillis())?.let { watch ->
                svc.smartWatches.save(watch)
                // A watch reads the notifications, so without that access it would sit there and never fire.
                val heard = if (PhoneBrain.isEnabled(svc)) "تمام، هقولك لما «${watch.phrase}» يحصل"
                else "حفظت الوعد، بس محتاج صلاحية قراءة الإشعارات عشان أقدر أنفذه"
                svc.overlay.agentText(heard, 4000)
                return
            }
        }

        // «لما أوصل البيت…»: a place watch, saved or given an action, without touching the model.
        if (prefs.placeTriggers) {
            PlacePhrases.parse(trimmed)?.let { phrase ->
                // The same goal is also kept as a standing task, so every promise lives in one list.
                if (prefs.standingTasks && phrase is PlacePhrases.Phrase.Arrive) {
                    svc.standingTasks.save(
                        StandingTask(
                            id = "p" + System.currentTimeMillis(),
                            goal = trimmed,
                            trigger = "place:${phrase.name}",
                            action = "command:${phrase.action}",
                        ),
                    )
                }
                handlePlacePhrase(phrase)
                return
            }
        }

        // «كل ما محمد يبعت رُد عليه إني مشغول» / «كل يوم ٨ الصبح ابعتلي ملخص»: a standing task.
        // Parsed whatever the switch says: a capability that is off must say so, never look like a refusal.
        StandingGoal.parse(trimmed, System.currentTimeMillis())?.let { task ->
            if (!prefs.standingTasks) {
                val line = "أقدر أعملها مهمة دائمة، بس فعّل «مهام دائمة» من إعدادات دليل الأول"
                svc.overlay.agentText(line, 5000)
                svc.voice.say(line)
                return
            }
            if (task.action.startsWith("reply:") && task.action.removePrefix("reply:").isBlank()) {
                val who = task.trigger.removePrefix("message:")
                val line = "أرد على «$who» بإيه؟ قولي النص وأنا أحفظ المهمة"
                svc.overlay.agentText(line, 6000)
                svc.voice.say(line)
                return
            }
            scope.launch {
                    val yes = confirmWithUser("أخليها مهمة دائمة؟ ${StandingGoal.describe(listOf(task), System.currentTimeMillis())}")
                    if (yes == ConfirmOutcome.APPROVED) {
                        val saved = svc.standingTasks.save(task)
                        val line = if (saved) "تمام، المهمة شغالة" else "مقدرتش أحفظ المهمة (الحد ${StandingTaskStore.MAX_TASKS} مهمة)"
                        svc.overlay.agentText(line, 5000)
                        svc.voice.say(line)
                    }
                }
            return
        }

        // «كل ما محمد يبعت، رُد عليه: مشغول هكلمك»: a rule, shown with its exact words before it is saved.
        AutoReplyRules.parse(trimmed)?.let { rule ->
            if (rule.text.isBlank()) {
                // «رد عليه تلقائي» says how, not what. The words are the user's, so ask for them.
                val line = "أرد على «${rule.who}» بإيه؟ قولي النص وأنا أحفظها"
                svc.overlay.agentText(line, 6000)
                svc.voice.say(line)
                return
            }
            if (!prefs.autoReply && !prefs.standingTasks) {
                val line = "أقدر أرد تلقائيًا، بس فعّل «رد تلقائي» أو «مهام دائمة» من إعدادات دليل الأول"
                svc.overlay.agentText(line, 5000)
                svc.voice.say(line)
                return
            }
            if (prefs.autoReply) {
                scope.launch {
                    val yes = confirmWithUser(
                        "أرد على «${rule.who}» بـ«${rule.text}» كل مرة تجيله رسالة؟",
                    )
                    if (yes == ConfirmOutcome.APPROVED) {
                        val saved = svc.autoReplies.save(rule)
                        val line = if (saved) "تمام، هرد على ${rule.who} بـ«${rule.text}»" else "معرفتش أحفظ القاعدة"
                        svc.overlay.agentText(line, 5000)
                        svc.voice.say(line)
                    }
                }
            }
            return
        }

        // «قوللي لما السماعة تفصل»: a watch on the phone's own connect/disconnect broadcast.
        if (prefs.deviceWatches) {
            DeviceEvent.parse(trimmed, System.currentTimeMillis())?.let { watch ->
                svc.deviceWatches.save(watch)
                val what = if (watch.event == "connect") "تتوصل" else "تفصل"
                // The phone announces this itself, so the promise holds while Dalil is running.
                val line = "تمام، هقولك لما ${watch.label} $what (طول ما دليل شغال)"
                svc.overlay.agentText(line, 4000)
                return
            }
        }

        // «اشرح ده» / «ترجم ده»: the words on the screen, as text, instead of paying for the whole image.
        if (prefs.screenExplain && ScreenText.isScreenRequest(trimmed)) {
            val obs = runCatching { svc.screen.tree() }.getOrNull()
            val digest = obs?.let { ScreenText.digest(snapOf(it)) }.orEmpty()
            if (digest.isNotBlank()) {
                if (prefs.visualMemory && obs != null) svc.seenScreens.remember(obs.pkg, digest)
                val prompt = ScreenText.prompt(ScreenText.mode(trimmed), userArabic) + "\n\n" + digest
                startTask(prompt, null)
                return
            }
        }

        // The small local brain: 33 families, exact slots, one suggestion, no execution.
        if (prefs.brainSuggest) {
            val suggestion = BrainSuggest.suggestion(
                brain = svc.brain,
                text = trimmed,
                apps = runCatching { svc.apps.labels() }.getOrDefault(emptyList()),
                contacts = runCatching { Contacts(svc).names() }.getOrDefault(emptyList()),
                places = runCatching { svc.placeWatches.all().map { it.label } }.getOrDefault(emptyList()),
            )
            if (suggestion != null) {
                scope.launch {
                    val yes = confirmWithUser(BrainSuggest.card(suggestion, userArabic))
                    if (yes == ConfirmOutcome.APPROVED) {
                        runInstant(listOf(suggestion))
                        conversation.record(ConversationTurn(trimmed, "", suggestion))
                    }
                }
                return
            }
        }

        // The router may *suggest* a command when nothing above understood the request. It never runs one.
        if (prefs.routerSuggest) {
            val suggestion = RouterSuggest.suggestion(
                route = { text -> svc.router?.route(text) },
                text = trimmed,
                apps = runCatching { svc.apps.labels() }.getOrDefault(emptyList()),
            )
            if (suggestion != null) {
                scope.launch {
                    val yes = confirmWithUser(RouterSuggest.card(suggestion, userArabic))
                    if (yes == ConfirmOutcome.APPROVED) {
                        runInstant(listOf(suggestion))
                        conversation.record(ConversationTurn(trimmed, "", suggestion))
                    }
                }
                return
            }
        }

        // 5. Full Multi-Action Streaming AI Task.
        startTask(trimmed, Instant.leadingOpen(trimmed, svc.apps))
    }

    /**
     * Does the model read this sentence before anything else?
     *
     * Everything does, except what Dalil can already run without thinking: a phone verb, a quick command,
     * a sum, a yes/no answer to a question on screen, and a two-word utterance. Words like «لما» or «لو»
     * are no longer the condition for asking the model - they only made the same sentence fail when it was
     * worded differently.
     */
    private fun needsModelFirst(text: String): Boolean {
        if (liveClient != null) return false // the live model is already the reader
        val known = Words.isStop(text) || Words.yesNo(text) != null ||
            QuickCommandMatcher.match(text) != null || Grammar.parse(text) != null ||
            LongMemory.saidFact(text) != null ||
            runCatching { LocalTools.answer(svc, text) }.getOrNull() != null
        return Understand.readFirst(text, known)
    }

    /**
     * One question to the model, one JSON object back. Null when there is no provider or no answer.
     *
     * The wait is short on purpose: a user who has already said the sentence should not watch a spinner.
     * Past the limit the patterns take over, which is why the limit can be this tight.
     */
    private suspend fun understandWithModel(text: String): Understanding? {
        val p = runCatching { makePlanner() }.getOrNull() ?: return null
        return withTimeoutOrNull(4_500L) {
            val out = StringBuilder()
            runCatching {
                p.stream(Turn("understand", Understand.systemPrompt(), text, null, thinking = false)) { chunk ->
                    out.append(chunk)
                }
            }.onFailure { log("understanding failed: ${it.message ?: it.javaClass.simpleName}") }
            Understand.parse(out.toString())
        }
    }

    /**
     * Acts on what the model understood: one question when a piece is missing, a confirmation before
     * anything is saved. Returns false when this sentence was not a request the model could act on, so the
     * caller can hand it to the patterns instead.
     */
    private suspend fun applyUnderstanding(u: Understanding): Boolean {
        when (u.kind) {
            Understand.RULE, Understand.TASK -> {
                if (u.missing == "person") {
                    sayAndShow("مين الشخص اللي أرد عليه؟")
                    return true
                }
                if (u.missing == "reply") {
                    sayAndShow("أرد على «${u.person}» بإيه؟ قولي النص وأنا أحفظها")
                    return true
                }
                val rule = Understand.toRule(u) ?: return false
                val yes = confirmWithUser("أخليها قاعدة دائمة؟ ${Understand.describe(u)}")
                if (yes != ConfirmOutcome.APPROVED) return true
                val task = StandingTask(
                    id = "t" + System.currentTimeMillis(),
                    goal = Understand.describe(u),
                    trigger = "message:${rule.who}",
                    action = "reply:${rule.text}",
                    perDay = 5,
                )
                val saved = svc.standingTasks.save(task) || svc.autoReplies.save(rule)
                sayAndShow(if (saved) "تمام، هرد على ${rule.who} بـ«${rule.text}»" else "معرفتش أحفظ القاعدة")
                if (saved) log("understanding: saved a rule from the model for ${rule.who}")
                return true
            }
            Understand.REMINDER -> {
                if (u.task.isBlank()) {
                    sayAndShow("أفكرك بإيه؟")
                    return true
                }
                val now = System.currentTimeMillis()
                val at = u.time.takeIf { it.isNotBlank() }?.let { Reminders.at(it, now) }
                if (at == null) {
                    sayAndShow("أفكرك بـ«${u.task}» في أي وقت؟ قول الساعة وأنا أظبطها")
                    return true
                }
                val cal = java.util.Calendar.getInstance().apply { timeInMillis = at }
                val task = StandingTask(
                    id = "r$now",
                    goal = "فكرني: ${u.task}",
                    trigger = "time:${cal.get(java.util.Calendar.HOUR_OF_DAY)}:${cal.get(java.util.Calendar.MINUTE)}",
                    action = "say:تذكير: ${u.task}",
                    perDay = 1,
                    // One shot: it stops being valid an hour after the moment it was set for.
                    until = at + 60 * 60_000L,
                )
                val saved = svc.standingTasks.save(task)
                // The ticker only runs while Dalil does; the alarm is what makes the promise hold.
                if (saved) runCatching { ReminderAlarm.schedule(svc, task.id, at, u.task) }
                sayAndShow(
                    if (saved) "تمام، هفكرك بـ«${u.task}» ${Reminders.describe(at)}"
                    else "معرفتش أحفظ التذكير",
                )
                if (saved) log("reminder saved for ${Reminders.describe(at)}: ${u.task.take(40)}")
                return true
            }
            Understand.ACTION -> {
                val task = u.task.ifBlank { u.reply }
                if (task.isBlank()) return false
                startTask(task)
                return true
            }
            else -> {
                log("understanding: nothing to act on (${u.kind}); the patterns take it")
                return false
            }
        }
    }

    private fun sayAndShow(line: String) {
        svc.overlay.agentText(line, 6000)
        svc.voice.say(line)
    }

    private fun showLocalAnswer(ans: String) {
        svc.overlay.showAnswer(ans, anchorBounds = null, onFollowUp = { sendFollowUp(it) })
        svc.voice.say(ans)
        enterFollowUpIfSmart()
    }

    fun pillTapped() {
        if (svc.memory.isRecording) {
            val saved = svc.memory.stopRecording(save = true)
            svc.overlay.agentText(
                if (saved != null) uiRes.getString(R.string.macro_saved_fmt, saved.name, saved.steps.size)
                else uiRes.getString(R.string.macro_cancelled),
                2500
            )
            svc.overlay.state(AgentState.IDLE)
            return
        }
        if (busy || reply != null) {
            stopTask(spoken = false)
            return
        }
        if (prefs.micMode == "type") {
            svc.overlay.toggleCommandBar()
            return
        }
        if (liveClient != null) {
            val next = !(liveClient!!.micStreaming)
            if (next) svc.wake.stop()
            liveClient!!.setMicActive(next)
            if (!next && prefs.micMode == "wake") svc.armWakeIfEnabled()
            return
        }
        if (svc.voice.listening) {
            svc.voice.stop()
            if (prefs.micMode == "wake") svc.armWakeIfEnabled() else svc.overlay.state(AgentState.IDLE)
        } else {
            svc.wake.stop()
            svc.voice.start(oneShot = prefs.micMode == "smart" || prefs.micMode == "wake")
            svc.overlay.state(AgentState.LISTENING)
        }
    }

    fun pttDown() {
        svc.wake.stop()
        if (liveClient != null) {
            liveClient?.setMicActive(true, hold = true)
            return
        }
        if (busy) {
            // Intentional PTT press while busy prepares to steer without blindly dropping until user speaks.
            svc.voice.pttDown()
            return
        }
        svc.voice.pttDown()
        svc.overlay.state(AgentState.HEARING)
    }

    fun pttUp() {
        if (liveClient != null) {
            liveClient?.releaseHold()
            return
        }
        svc.voice.pttUp()
    }

    fun userTouched() {
        val now = SystemClock.uptimeMillis()
        if (now < svc.ownTouchUntil || !busy || reply != null) return
        val first = now - lastUserTouch > 3000
        lastUserTouch = now
        if (first) {
            log("user took over")
            svc.overlay.agentText(Prompt.tookOver(svc, userArabic), 2000)
            turnJob?.cancel(CancellationException("touch"))
        }
    }

    fun confirmTapped(yes: Boolean) {
        liveClient?.confirmTapped(yes)
        reply?.complete(if (yes) "yes" else "no")
    }

    fun stopTask(spoken: Boolean) {
        // A stop is worth remembering: the next attempt at the same request reads this reason.
        runCatching {
            val last = current?.log?.lastOrNull { it.isNotBlank() }
            if (last != null) svc.ledger.add(LogEntry(System.currentTimeMillis(), "task", last, false))
        }
        val wasBusy = busy || reply != null
        clearQueue()
        taskRunning = false
        reply?.cancel(); reply = null
        taskJob?.cancel(CancellationException("stop"))
        liveClient?.stopPlayback()
        svc.voice.quiet(if (spoken) "the user stopped it by voice" else "the task was stopped")
        svc.overlay.hideConfirm()
        svc.overlay.clearMarks()
        if (prefs.micMode == "wake" && svc.sessionOn) {
            svc.voice.stop()
            svc.armWakeIfEnabled()
        } else if (prefs.micMode == "live" && svc.sessionOn) {
            if (!svc.voice.listening) svc.voice.start(oneShot = false)
            svc.overlay.state(AgentState.LISTENING)
        } else {
            svc.overlay.state(restState())
        }
        if (wasBusy) svc.overlay.agentText(Prompt.stopped(svc, userArabic), 1500)
    }

    fun shutdown() {
        stopLive()
        stopTask(false)
        scope.cancel()
    }

    /** A request that was paused before a restart is still the request to continue. */
    fun restorePausedRequest() {
        if (pausedTaskText != null) return
        val kept = runCatching { requests.current() }.getOrNull() ?: return
        if (!kept.paused) return
        pausedTaskText = kept.text
        log("restored a paused request: ${kept.text.take(40)}")
    }

    fun warm() {
        planner = makePlanner()
        scope.launch(Dispatchers.IO) {
            planner?.warm(Prompt.systemPrompt(prefs.provider, prefs.languageMode, prefs.yoloMode, remembered()))
        }
    }

    private fun restState(): AgentState = when {
        svc.memory.isRecording -> AgentState.RECORDING
        liveClient?.micStreaming == true -> AgentState.LISTENING
        svc.voice.listening -> AgentState.LISTENING
        svc.wake.active -> AgentState.WAKE
        else -> AgentState.IDLE
    }

    private fun enterFollowUpIfSmart() {
        if (liveClient != null) return
        if (prefs.micMode == "live" && svc.sessionOn) {
            if (!svc.voice.listening) svc.voice.start(oneShot = false)
            svc.overlay.state(AgentState.LISTENING)
        } else if ((prefs.micMode == "smart" || prefs.micMode == "wake") && prefs.followUpSeconds > 0 && svc.sessionOn) {
            svc.wake.stop()
            svc.voice.start(oneShot = true, followUpMs = prefs.followUpSeconds * 1000L)
        } else if (prefs.micMode == "wake" && svc.sessionOn) {
            svc.armWakeIfEnabled()
        } else {
            svc.overlay.state(restState())
        }
    }

    private fun handleQuickCommand(qc: QuickCommand): Boolean {
        when (qc) {
            QuickCommand.Stop -> {
                if (busy || reply != null) stopTask(spoken = true)
                return true
            }
            QuickCommand.Wait -> {
                pauseActiveTask()
                return true
            }
            QuickCommand.Resume -> {
                val resumeText = pausedTaskText ?: return false
                pausedTaskText = null
                log("quick resume: $resumeText")
                startTask(resumeText, null)
                return true
            }
            QuickCommand.Quiet -> {
                setSpokenQuiet(true)
                return true
            }
            QuickCommand.Talk -> {
                setSpokenQuiet(false)
                return true
            }
            QuickCommand.Status -> {
                announceStatus()
                return true
            }
            QuickCommand.Home -> { runInstant(listOf("home")); return true }
            QuickCommand.Back -> { runInstant(listOf("back")); return true }
            QuickCommand.ScrollDown -> { runInstant(listOf("scroll down")); return true }
            QuickCommand.ScrollUp -> { runInstant(listOf("scroll up")); return true }
            QuickCommand.CloseApp -> {
                runQuickAction { svc.executor.closeCurrentApp() }
                return true
            }
            QuickCommand.CloseAll -> {
                runQuickAction(confirmQuestion = uiRes.getString(R.string.confirm_close_all_apps)) {
                    svc.executor.closeAllApps()
                }
                return true
            }
            is QuickCommand.SplitApps -> {
                runQuickAction { svc.executor.splitApps(qc.firstApp, qc.secondApp) }
                return true
            }
        }
    }

    private fun pauseActiveTask() {
        val active = current
        if (active != null) {
            pausedTaskText = active.text
            lastTaskSummary = active.log.lastOrNull() ?: active.text
        }
        taskRunning = false
        reply?.cancel(); reply = null
        runCatching { requests.pause() }
        taskJob?.cancel(CancellationException("pause"))
        liveClient?.stopPlayback()
        svc.voice.quiet("the task was paused")
        svc.overlay.hideConfirm()
        svc.overlay.agentText(uiRes.getString(R.string.quick_paused_say_continue), 3500)
        svc.overlay.state(restState())
    }

    private fun setSpokenQuiet(quiet: Boolean) {
        prefs.quietAfterActions = quiet
        if (quiet) {
            prefs.ttsMode = "off"
            svc.voice.quiet()
            liveClient?.stopPlayback()
            svc.overlay.agentText(uiRes.getString(R.string.quick_muted_replies), 2000)
        } else {
            prefs.ttsMode = if (!prefs.geminiKey.isNullOrBlank()) "gemini_tts" else "system"
            val msg = uiRes.getString(R.string.quick_voice_on)
            svc.overlay.agentText(msg, 2000)
            svc.voice.say(msg, force = true)
        }
    }

    private fun announceStatus() {
        val active = current
        val summary = when {
            active != null -> {
                val latest = active.log.lastOrNull()
                if (latest != null) uiRes.getString(R.string.quick_status_working_fmt, active.text.take(40), latest.take(60))
                else uiRes.getString(R.string.quick_status_starting_fmt, active.text.take(60))
            }
            pausedTaskText != null -> uiRes.getString(R.string.quick_status_paused_fmt, pausedTaskText!!.take(60))
            lastTaskSummary.isNotBlank() -> uiRes.getString(R.string.quick_status_last_fmt, lastTaskSummary.take(80))
            else -> uiRes.getString(R.string.quick_status_idle)
        }
        svc.overlay.showAnswer(summary, anchorBounds = null, onFollowUp = { sendFollowUp(it) })
        svc.voice.say(summary)
    }

    private fun runQuickAction(confirmQuestion: String? = null, block: suspend () -> Outcome) {
        taskJob?.cancel()
        prefetch?.cancel(); prefetch = null
        taskRunning = true
        taskJob = scope.launch {
            try {
                if (confirmQuestion != null && !prefs.yoloMode) {
                    val outcome = confirmWithUser(confirmQuestion)
                    if (outcome != ConfirmOutcome.APPROVED) {
                        svc.overlay.agentText(Prompt.declined(svc, userArabic), 1800)
                        return@launch
                    }
                }
                svc.overlay.state(AgentState.ACTING)
                val out = block()
                lastTaskSummary = out.note
                log("quick action -> ${out.note}")
                if (!out.ok) svc.overlay.agentText(out.note, 2500)
            } finally {
                taskRunning = false
            }
            svc.overlay.state(AgentState.DONE)
            delay(160)
            if (!busy && reply == null) enterFollowUpIfSmart()
        }
    }

    private fun makeSinglePlanner(providerId: String): Planner? = when (providerId) {
        "openrouter" -> prefs.openrouterKey?.let { OpenRouterPlanner(it, prefs.openrouterModel) }
        "chatgpt" -> if (prefs.chatGptSignedIn) ChatGptPlanner(chatGptAuth, prefs.chatGptModel, prefs.chatGptEffectiveEffort(prefs.chatGptModel)) else null
        "deepseek" -> prefs.deepseekKey?.let { DeepSeekPlanner(it, prefs.deepseekModel) }
        "gemini_flash", "gemini_live" -> prefs.geminiKey?.let { GeminiFlashPlanner(it, prefs.geminiFlashModel) }
        "claude" -> prefs.bridgeUrl.takeIf { it.isNotBlank() }?.let { BridgePlanner(it, prefs.claudeModel, prefs.claudeEffort) }
        else -> null
    }

    private fun makePlanner(): Planner? {
        val primary = makeSinglePlanner(prefs.provider) ?: return null
        val backups = ArrayList<Planner>()
        // 1. OpenRouter model-level backup (instant failover to second OpenRouter model on the same key)
        if (prefs.provider == "openrouter") {
            val backupModel = prefs.openrouterBackupModel.trim()
            val key = prefs.openrouterKey
            if (!key.isNullOrBlank() && backupModel.isNotEmpty() && backupModel != prefs.openrouterModel) {
                backups += OpenRouterPlanner(key, backupModel)
            }
        }
        // 2. Cross-provider automatic failover (when configured)
        val bp = prefs.backupProvider
        if (bp != "off") {
            if (bp == "auto") {
                val order = listOf("openrouter", "gemini_flash", "deepseek", "chatgpt")
                for (cand in order) {
                    if (cand == prefs.provider) continue
                    makeSinglePlanner(cand)?.let { backups += it }
                }
            } else if (bp != prefs.provider) {
                makeSinglePlanner(bp)?.let { backups += it }
            }
        }
        if (backups.isEmpty()) return primary
        return FailoverPlanner(primary, backups) { from, to, reason ->
            log("backup failover: $from failed ($reason) -> switching to $to")
            main.post {
                svc.overlay.detail(uiRes.getString(R.string.status_failover_fmt, to.substringBefore(':')))
            }
        }
    }

    // ---- Instant & Macro Execution ----

    private fun runInstant(lines: List<String>) {
        taskJob?.cancel()
        prefetch?.cancel(); prefetch = null
        taskRunning = true
        taskJob = scope.launch {
            var wokeScreen = false
            try {
                val t0 = SystemClock.uptimeMillis()
                // A quick command has to reach a screen that is off or locked, exactly like a longer task.
                if (prefs.screenControl) {
                    val woke = runCatching { ScreenWake(svc).on() }.getOrNull()
                    wokeScreen = woke?.ok == true && woke.note == "the screen is on and ready"
                    if (woke != null && !woke.ok) log("screen: ${woke.note}")
                }
                val obs = svc.screen.tree()
                svc.overlay.state(AgentState.ACTING)
                for (line in lines) {
                    val cmd = Grammar.parse(line) ?: continue
                    if (cmd.verb == "scroll") lastScroll = cmd.raw
                    if (cmd.verb == "clear") { svc.overlay.clearMarks(); continue }
                    val out = svc.executor.run(cmd, obs)
                    val took = SystemClock.uptimeMillis() - t0
                    Timing.noteInstant(took)
                    Timing.noteTurn()
                    log("instant ${cmd.raw} -> ${out.note} in $took ms")
                    if (!out.ok) svc.overlay.agentText(out.note, 2500)
                }
            } finally {
                if (wokeScreen && prefs.screenControl) runCatching { ScreenWake(svc).off() }
                taskRunning = false
            }
            svc.overlay.state(AgentState.DONE)
            delay(160)
            if (!busy && reply == null) enterFollowUpIfSmart()
        }
    }

    /** Replays a learned SkillMacro semantically (0 LLM calls). Falls back to LLM if UI drifted. */
    private fun runMacro(macro: SkillMacro, originalRequest: String) {
        taskJob?.cancel()
        taskRunning = true
        taskJob = scope.launch {
            var completed = false
            try {
                val t0 = SystemClock.uptimeMillis()
                log("replaying macro '${macro.name}' (${macro.steps.size} steps)")
                svc.overlay.state(AgentState.ACTING)
                svc.overlay.detail(uiRes.getString(R.string.macro_detail_fmt, macro.name.take(14)))
                for ((idx, step) in macro.steps.withIndex()) {
                    val obs = svc.screen.tree()
                    val cmd: Cmd? = when (step.verb) {
                        "open" -> Cmd("open", text = step.text, raw = "open \"${step.text}\"")
                        "back", "home", "enter" -> Cmd(step.verb, raw = step.verb)
                        "scroll" -> Cmd("scroll", word = step.word.ifEmpty { "down" }, raw = "scroll ${step.word}")
                        "tap", "long" -> {
                            val el = svc.memory.resolveElement(step, obs)
                            if (el != null) Cmd(step.verb, ref = el.id, raw = "${step.verb} #${el.id}")
                            else if (step.label.isBlank() && step.viewId.isBlank() &&
                                (step.pkg.isBlank() || step.pkg == obs.pkg) && step.gridX >= 0 && step.gridY >= 0) Cmd(step.verb, nums = listOf(step.gridX, step.gridY), raw = "${step.verb} ${step.gridX} ${step.gridY}")
                            else null
                        }
                        "type" -> {
                            val el = svc.memory.resolveElement(step, obs)
                            if (el == null && (step.viewId.isNotBlank() || step.label.isNotBlank())) null
                            else Cmd("type", ref = el?.id, text = step.text, raw = "type \"${step.text}\"")
                        }
                        else -> null
                    }
                    if (cmd == null) {
                        log("macro step $idx drifted — handing off to AI planner")
                        taskRunning = false
                        startTask(originalRequest, null)
                        return@launch
                    }
                    if (!prefs.yoloMode) {
                        Safety.risk(cmd, obs, svc)?.let { label ->
                            val decision = confirmWithUser(Prompt.riskyTap(svc, userArabic, label))
                            if (decision != ConfirmOutcome.APPROVED) {
                                taskRunning = false
                                if (prefs.micMode == "wake" && svc.sessionOn) svc.armWakeIfEnabled() else svc.overlay.state(restState())
                                return@launch
                            }
                        }
                    }
                    val out = svc.executor.run(cmd, obs, allowSensitive = prefs.yoloMode)
                    if (!out.ok) {
                        log("macro step $idx failed (${out.note}) — handing off to AI planner")
                        taskRunning = false
                        startTask(originalRequest, null)
                        return@launch
                    }
                    svc.awaitIdle(quietMs = 180, maxMs = 1200)
                }
                svc.memory.bumpRuns(macro)
                log("macro '${macro.name}' succeeded in ${SystemClock.uptimeMillis() - t0} ms (0 LLM calls)")
                completed = true
            } finally {
                taskRunning = false
            }
            if (completed) {
                svc.overlay.state(AgentState.DONE)
                startNextInQueue(ok = true, showsAnswer = false)
                delay(160)
                if (!busy && reply == null) enterFollowUpIfSmart()
            } else if (prefs.micMode == "wake" && svc.sessionOn) {
                svc.armWakeIfEnabled()
            } else if (prefs.micMode == "live" && svc.sessionOn && !svc.voice.listening) {
                svc.voice.start(oneShot = false)
            } else {
                svc.overlay.state(restState())
            }
        }
    }

    // ---- Streaming Multi-Action Task Loop ----

    private fun startTask(text: String, openFirst: String? = null) {
        val p = makePlanner() ?: run {
            val hint = when (prefs.provider) {
                "chatgpt" -> uiRes.getString(R.string.err_signin_chatgpt)
                "gemini_flash", "gemini_live" -> uiRes.getString(R.string.err_add_gemini_key)
                "openrouter" -> uiRes.getString(R.string.err_add_openrouter_key)
                else -> uiRes.getString(R.string.err_add_deepseek_key)
            }
            svc.overlay.agentText(hint, 4500)
            // No provider is no reason to go deaf: whatever the mode, the session comes back to listening.
            if (svc.sessionOn) enterFollowUpIfSmart()
            return
        }
        taskJob?.cancel()
        planner = p
        // Off by default: the same request that stopped before is told why, and asked for another way.
        val lesson = if (prefs.learnFromMistakes) {
            RetryAdvice.prompt(svc.ledger.recentFailures(8), text)
        } else ""
        // Writing requests get one line about how the user writes, from their own approved words.
        val writes = listOf("رد", "ابعت", "اكتب", "reply", "send", "write").any { Words.norm(text).contains(it) }
        val style = if (writes) runCatching { svc.styleHint() }.getOrDefault("") else ""
        val extra = listOf(lesson, style).filter { it.isNotBlank() }.joinToString("\n\n")
        val task = Task(UUID.randomUUID().toString(), if (extra.isBlank()) text else "$text\n\n$extra")
        current = task
        taskRunning = true
        runCatching { requests.save(RequestState(task.text)) }
        log("task ${task.id.take(8)} via ${p.name}: $text")
        // The real record: what was said, who understood it, and when it started.
        runCatching {
            svc.ledger.add(LogEntry(System.currentTimeMillis(), "said", "${text.take(160)} · ${p.name}", true))
        }
        taskJob = scope.launch {
            val started = SystemClock.uptimeMillis()
            var turn = 0
            var noProgressTurns = 0
            var finished = false
            var ignored = false
            var stalled = false
            var wokeScreen = false
            try {
                // The work has to be seen: a screen that is off or locked is woken first, and put back
                // afterwards, so the user is not left with a phone lit up in their pocket.
                if (prefs.screenControl) {
                    val woke = runCatching { ScreenWake(svc).on() }.getOrNull()
                    wokeScreen = woke?.ok == true && woke.note == "the screen is on and ready"
                    if (woke != null && !woke.ok) log("screen: ${woke.note}")
                }
                if (openFirst != null) {
                    svc.overlay.state(AgentState.ACTING)
                    val cmd = Grammar.parse("open ${Observation.quote(openFirst)}")!!
                    val out = svc.executor.run(cmd, svc.screen.tree())
                    task.log += "${cmd.raw} -> ${out.note}"
                    runCatching { withContext(Dispatchers.IO) { requests.step(cmd.raw) } }
                    if (out.ok) task.trace += MacroStep(pkg = "", verb = "open", text = openFirst)
                    prefetch?.cancel(); prefetch = null
                    val pkg = out.note.removePrefix("opened ").takeIf { out.ok }
                    val until = SystemClock.uptimeMillis() + 2400
                    while (pkg != null && svc.rootInActiveWindow?.packageName != pkg && SystemClock.uptimeMillis() < until) delay(50)
                    svc.awaitIdle(quietMs = 200, maxMs = 1300)
                }
                while (isActive && turn < MAX_TURNS) {
                    turn++
                    waitForHands()
                    val prevLogSize = task.log.size
                    val prevAddedSize = task.added.size
                    val prevExtra = task.extraContext
                    var timedOut = false
                    val end = supervisorScope {
                        val job = async { runTurn(task, turn) }
                        turnJob = job
                        try {
                            // A provider that stops sending must not leave the assistant busy forever.
                            withTimeoutOrNull(Watchdog.TURN_TIMEOUT_MS) { job.await() } ?: run {
                                job.cancel()
                                timedOut = true
                                log("turn $turn timed out after ${Watchdog.TURN_TIMEOUT_MS} ms")
                                End.CONTINUE
                            }
                        } catch (e: CancellationException) {
                            if (!isActive) throw e
                            End.CONTINUE
                        } finally {
                            if (turnJob === job) turnJob = null
                        }
                    }
                    if (timedOut) {
                        stalled = true
                        break
                    }
                    if (end == End.IGNORED) { ignored = true; break }
                    if (end == End.DONE) finished = true
                    if (end != End.CONTINUE) break
                    val madeProgress = task.log.size > prevLogSize || task.added.size > prevAddedSize || task.extraContext != prevExtra
                    if (!madeProgress) {
                        if (++noProgressTurns >= 3) {
                            log("breaking task loop after $noProgressTurns consecutive no-progress turns")
                            break
                        }
                    } else {
                        noProgressTurns = 0
                    }
                    if (Watchdog.taskExpired(started, SystemClock.uptimeMillis())) break
                    svc.awaitIdle(quietMs = 200, maxMs = 1300)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("task failed: ${e.message}")
                val msg = e.message ?: e.javaClass.simpleName
                AgentService.recordFault(providerDisplayName(), msg)
                svc.overlay.agentText(Prompt.problem(svc, userArabic, msg), 8000)
            } finally {
                // Mark NOT busy BEFORE updating pill or re-arming WakeWord (fixes pill stuck on WAITING & WakeWord not re-arming!).
                if (stalled) {
                    svc.overlay.agentText(svc.getString(R.string.task_stalled), 7000)
                }
                if (current === task) current = null
                taskRunning = false
                // A finished request is done with; a stopped one stays, so «كمّل» can find it later.
                runCatching { if (finished) requests.clear() else requests.pause() }
                svc.overlay.hideConfirm()
                if (finished) {
                    svc.overlay.state(AgentState.DONE)
                    main.postDelayed({
                        if (!busy && reply == null) {
                            enterFollowUpIfSmart()
                        }
                    }, 160)
                } else if (svc.sessionOn && (prefs.micMode == "live" || (prefs.micMode == "smart" && prefs.followUpSeconds > 0))) {
                    // Seamless mic continuity: keep Hands-Free listening or open Smart follow-up even after ignored background noise.
                    main.postDelayed({
                        if (!busy && reply == null) enterFollowUpIfSmart()
                    }, 160)
                } else {
                    if (prefs.micMode == "wake" && svc.sessionOn) {
                        svc.voice.stop()
                        svc.armWakeIfEnabled()
                    } else if (prefs.micMode == "live" && svc.sessionOn) {
                        if (!svc.voice.listening) svc.voice.start(oneShot = false)
                        svc.overlay.state(AgentState.LISTENING)
                    } else {
                        svc.overlay.state(restState())
                    }
                }
                val outcomeSummary = task.log.takeLast(3).joinToString("; ")
                if (!ignored && (outcomeSummary.isNotBlank() || !task.lastAgentMessage.isNullOrBlank())) {
                    conversation.record(ConversationTurn(
                        userText = task.text,
                        app = task.lastApp,
                        summary = outcomeSummary,
                        agentMessage = task.lastAgentMessage,
                    ))
                }
                scope.launch(Dispatchers.IO) { p.end(task.id) }
                if (wokeScreen && prefs.screenControl) {
                    runCatching { ScreenWake(svc).off() }
                }
                // A stopped or paused task is cancelled. It does not start the queue.
                if (isActive) startNextInQueue(ok = finished || ignored, showsAnswer = !task.lastAgentMessage.isNullOrBlank())
                log("task ${task.id.take(8)} ended (finished=$finished, ignored=$ignored) after $turn turns in ${SystemClock.uptimeMillis() - started} ms")
                runCatching {
                    val why = task.log.lastOrNull()?.take(120).orEmpty()
                    val state = when {
                        ignored -> "اتلغى"
                        finished -> "خلص"
                        else -> "وقف"
                    }
                    svc.ledger.add(LogEntry(System.currentTimeMillis(), "turn", "$state · ${turn} خطوة · ${text.take(90)} · $why", finished))
                }
            }
        }
    }

    private fun providerDisplayName(): String = when (prefs.provider) {
        "skydive" -> "Skydive"
        "gemini_live" -> "Gemini Live"
        "openai_realtime" -> "OpenAI Realtime"
        "openrouter" -> "OpenRouter"
        "chatgpt" -> "ChatGPT"
        "deepseek" -> "DeepSeek"
        "gemini_flash" -> "Gemini Flash"
        "claude" -> "Claude"
        else -> prefs.provider
    }

    /**
     * Gives the user's finger time to leave the screen before acting, but never forever: a finger that
     * keeps touching would otherwise hold the task open with nothing happening.
     */
    private suspend fun waitForHands() {
        val giveUpAt = SystemClock.uptimeMillis() + 6_000
        while (SystemClock.uptimeMillis() - lastUserTouch < 1100) {
            if (SystemClock.uptimeMillis() >= giveUpAt) {
                log("hands never left the screen; going ahead after 6s")
                return
            }
            delay(120)
        }
    }

    /** Captures element table + crisp 960px Q78 screenshot (with Set-of-Marks when labels are sparse or stuck). */
    private suspend fun look(task: Task?, n: Int): Observation {
        val obs = svc.screen.tree()
        val wantImage = when (prefs.screenshots) {
            "always" -> true
            "never" -> false
            else -> task == null || task.lookNext || task.stuck > 0 || obs.labelled < 6 ||
                Prompt.isVisualApp(obs.pkg, obs.app) ||
                Prompt.drawing(task.text) || (n == 1 && Prompt.visual(task.text))
        }
        task?.photoPath?.let { path ->
            val bytes = runCatching { java.io.File(path).readBytes() }.getOrNull()
            if (bytes != null && bytes.size < 4_000_000) {
                obs.image = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                obs.somAnnotated = false
                task.photoPath = null
            }
        }
        if (wantImage) {
            val useSom = prefs.setOfMarks && (obs.labelled < 8 || (task?.stuck ?: 0) > 0)
            obs.image = svc.screen.captureClean(maxDim = 960, quality = 78, somFor = if (useSom) obs else null)
            obs.somAnnotated = useSom && obs.image != null
        }
        return obs
    }

    private suspend fun runTurn(task: Task, n: Int): End = coroutineScope {
        val p = planner ?: return@coroutineScope End.STOPPED
        val t0 = SystemClock.uptimeMillis()
        Timing.begin()
        svc.overlay.state(AgentState.THINKING)
        val ready = prefetch?.takeIf { n == 1 }
        prefetch = null
        var obs = ready?.let { runCatching { it.await() }.getOrNull() }
        if (obs != null && (obs.windowSerial != svc.windowSerial || t0 - obs.takenAt > 4500)) obs = null
        if (obs != null && obs.image != null && prefs.screenshots == "auto" && obs.labelled >= 6 &&
            !Prompt.isVisualApp(obs.pkg, obs.app) &&
            !Prompt.drawing(task.text) && !Prompt.visual(task.text)) { obs.image = null; obs.somAnnotated = false }
        if (obs == null) obs = look(task, n)
        // A screenshot older than the screen it describes is worse than none: drop it, keep the table.
        val imageAge = SystemClock.uptimeMillis() - obs.takenAt
        if (obs.image != null && !FrameAge.usable(obs.takenAt, SystemClock.uptimeMillis())) {
            log("turn $n: screenshot dropped, ${imageAge} ms old")
            task.log += "screenshot dropped: ${imageAge} ms old"
            obs.image = null
            obs.somAnnotated = false
        }
        task.lookNext = false
        if (obs.app.isNotBlank()) task.lastApp = obs.app
        val appNote = svc.memory.noteFor(obs.pkg, obs.app)
        val useThinking = AdaptiveThinking.shouldThink(
            mode = prefs.thinkingMode,
            turnNumber = n,
            stuckCount = task.stuck,
            elementCount = obs.labelled,
            lastLog = task.log.lastOrNull(),
        )
        val tLook = SystemClock.uptimeMillis()
        Timing.mark("look")
        log("turn $n: looked in ${tLook - t0} ms (${obs.elements.size} elems, img=${obs.image != null}, som=${obs.somAnnotated}, thinking=$useThinking)")

        val lines = Channel<String>(Channel.UNLIMITED)
        var tFirstText = 0L
        val producer = launch(Dispatchers.IO) {
            val splitter = LineSplitter()
            try {
                p.stream(Turn(task.id, Prompt.systemPrompt(prefs.provider, prefs.languageMode, prefs.yoloMode, remembered()), Prompt.turn(task, obs, n, appNote, conversation.promptBlock()), obs.image, thinking = useThinking)) { chunk ->
                    if (tFirstText == 0L) { tFirstText = SystemClock.uptimeMillis(); Timing.mark("first_text") }
                    splitter.feed(chunk).forEach { lines.trySend(it) }
                }
                splitter.flush().forEach { lines.trySend(it) }
                lines.close()
            } catch (e: CancellationException) {
                lines.close(); throw e
            } catch (e: Exception) {
                lines.close(e)
            }
        }

        var end = End.CONTINUE
        var acted = 0
        var drewInTurn = false
        var lastTap: Pair<Int, Rect>? = null
        var informed = false
        var tFirstAct = 0L
        val serial = svc.windowSerial
        var previousBatchCmd: Cmd? = null
        var current: Observation = obs
        val voiceRequired = prefs.micMode == "live" && svc.voice.listening
        try {
            for (line in lines) {
                val (step, parsed) = Grammar.step(line)
                if (step == Grammar.LineStep.STOP) {
                    // A broken command stops the batch; only plain prose is skipped.
                    log("stop: malformed command -> $line")
                    task.log += "stopped at a malformed command: ${Observation.quote(line)}"
                    break
                }
                if (parsed == null) {
                    log("skip: $line")
                    continue
                }
                val cmd = parsed
                if (cmd.mutating) {
                    val health = svc.checkExecutionHealth(voiceRequired = voiceRequired)
                    if (health is ExecutionHealthVerdict.Paused) {
                        log("actions paused: ${health.reason}")
                        task.log += "paused before ${cmd.raw}: ${health.reason}"
                        break
                    }
                }
                if (previousBatchCmd != null) {
                    val fresh = if (previousBatchCmd.verb in Cmd.DRAWING && cmd.verb in Cmd.DRAWING) current else svc.screen.tree(forceFresh = true)
                    // Visual memory follows the work, not one command: every settled screen is worth keeping.
                    if (prefs.visualMemory) {
                        runCatching { svc.seenScreens.remember(fresh.pkg, ScreenText.digest(snapOf(fresh))) }
                    }
                    if (!BatchPolicy.canContinue(previousBatchCmd, cmd, current, fresh)) break
                    current = fresh
                }
                if (cmd.verb == "ignore") { end = End.IGNORED; break }
                if (cmd.verb == "answer" || cmd.verb == "point" || cmd.verb == "arrow" || cmd.verb == "box" || cmd.verb == "draw") {
                    informed = true
                }
                val isDraw = cmd.verb in Cmd.DRAWING
                // Live window-mutation guard: if window shifted mid-batch before a UI tap, stop and re-observe!
                // For continuous canvas drawing (`stroke`/`circle`), only abort if the foreground app package actually changed.
                if (acted > 0 && cmd.mutating && svc.windowSerial != serial) {
                    val sameCanvasApp = isDraw && svc.rootInActiveWindow?.packageName?.toString() == obs.pkg
                    if (!sameCanvasApp) {
                        log("window mutated mid-batch -> re-observing before ${cmd.raw}")
                        break
                    }
                }
                // Loop breaker: never execute identical mutating command twice on identical screen fingerprint!
                if (cmd.mutating && !task.attempted.add(current.fingerprint to cmd.raw) && previousBatchCmd == null) {
                    log("loop blocked: ${cmd.raw} already ran on this screen")
                    task.log += "${cmd.raw} -> skipped (already tried on unchanged screen)"
                    task.lookNext = true
                    break
                }
                if (tFirstAct == 0L) { tFirstAct = SystemClock.uptimeMillis(); Timing.mark("first_act") }
                if (cmd.verb == "tap" && cmd.ref != null) {
                    current.element(cmd.ref)?.let { lastTap = it.id to Rect(it.bounds) }
                }
                val result = execute(cmd, current, task)
                if (result != null) { end = result; break }
                if (cmd.mutating) {
                    acted++
                    if (isDraw) drewInTurn = true
                    if (cmd.verb in Cmd.SCREEN_CHANGING) {
                        val tappedField = cmd.verb == "tap" && (cmd.ref?.let { current.element(it)?.editable } == true || cmd.text?.let { current.findByLabel(it)?.editable } == true)
                        val canLeadBatch = current.calculatorKey(cmd) != null || tappedField
                        if (!canLeadBatch || svc.windowSerial != serial) break
                        previousBatchCmd = cmd
                    } else if (cmd.verb in setOf("type", "replace") || isDraw) {
                        previousBatchCmd = cmd
                    }
                    val maxBatch = if (drewInTurn) 36 else 8
                    if (acted >= maxBatch) break
                }
            }
        } finally {
            producer.cancel()
        }

        if (end == End.CONTINUE && informed && acted == 0) end = End.DONE
        if (end == End.CONTINUE && acted > 0) {
            svc.awaitIdle(quietMs = 190, maxMs = 1100)
            val after = svc.screen.tree()
            val diff = Observation.diff(obs, after)
            task.log += "screen -> $diff"
            val treeStill = !drewInTurn && svc.windowSerial == serial && after.fingerprint == obs.fingerprint
            // An identical tree does not prove nothing happened: canvases, calculators and games keep
            // their changes out of accessibility. Look at the pixels under the control that was tapped.
            var silentChange = false
            val tapped = lastTap
            if (treeStill && obs.image != null && tapped != null) {
                val fresh = svc.screen.captureClean(maxDim = 960, quality = 78)
                val changed = ScreenPixels.regionChanged(obs.image, fresh, tapped.second, obs.width, obs.height)
                if (changed == true) {
                    silentChange = true
                    task.log += "the tapped control #${tapped.first} changed on screen although the tree stayed the same"
                    log("turn $n: pixels under #${tapped.first} changed with an identical tree")
                } else if (changed == false) {
                    task.log += "nothing changed under the tapped control #${tapped.first}"
                }
            }
            task.stuck = StuckRule.next(task.stuck, treeStill, silentChange)
        }
        Timing.mark("done")
        log("turn $n: look ${tLook - t0} ms, first text ${if (tFirstText > 0) tFirstText - tLook else -1} ms, " +
            "first act ${if (tFirstAct > 0) tFirstAct - t0 else -1} ms, total ${SystemClock.uptimeMillis() - t0} ms" +
            " | ${Timing.summary()}")
        end
    }

    private suspend fun execute(cmd: Cmd, obs: Observation, task: Task): End? {
        // Written down as it runs, so «كمّل» continues from this step instead of from the start.
        if (cmd.verb !in READ_ONLY_VERBS) {
            runCatching { withContext(Dispatchers.IO) { requests.step(cmd.raw) } }
        }
        val arabic = userArabic
        when (cmd.verb) {
            "answer" -> {
                val s = cmd.text ?: ""
                val anchorBounds = cmd.ref?.let { obs.element(it)?.bounds }
                log("answer: $s")
                task.lastAgentMessage = s
                svc.overlay.showAnswer(s, anchorBounds = anchorBounds, onFollowUp = { sendFollowUp(it) })
                svc.voice.say(s)
                // If the user is not looking at the screen, the answer also lands as a notification.
                runCatching { svc.reportIfAway(s) }
                task.log += "answered"
                return null
            }
            "done" -> {
                log("done${cmd.text?.let { ": $it" } ?: ""}")
                task.log += "done"
                return End.DONE
            }
            "look" -> { task.lookNext = true; return End.CONTINUE }
            "read_notifs" -> {
                val data = if (prefs.phoneBrainEnabled) PhoneBrain.formatNotifications(12) else "(Phone Brain disabled in Dalil settings)"
                task.extraContext = "Recent notifications:\n$data"
                task.log += "read_notifs -> loaded"
                return End.CONTINUE
            }
            "read_clip" -> {
                val data = if (prefs.phoneBrainEnabled) PhoneBrain.readClipboard(svc) else "(Phone Brain disabled in Dalil settings)"
                task.extraContext = "Clipboard:\n$data"
                task.log += "read_clip -> loaded"
                return End.CONTINUE
            }
            "list_apps" -> {
                val q = cmd.text.orEmpty()
                task.extraContext = svc.apps.formatListResponse(q, limit = 25)
                task.log += "list_apps -> loaded"
                return End.CONTINUE
            }
            "device_info" -> {
                task.extraContext = LocalTools.deviceSummary(svc, obs.app)
                task.log += "device_info -> loaded"
                return End.CONTINUE
            }
            "ask" -> {
                val q = cmd.text ?: return null
                task.lastAgentMessage = q
                val answer = askUser(q, confirm = false) ?: return End.STOPPED
                task.added += "Reply to \"$q\": $answer"
                task.log += "asked ${Observation.quote(q)}"
                return End.CONTINUE
            }
            "confirm" -> {
                val what = cmd.text ?: return null
                if (prefs.yoloMode) {
                    log("YOLO mode: skipped confirmation for $what")
                    task.log += "confirm ${Observation.quote(what)} -> auto-approved (YOLO mode)"
                    return null
                }
                // Only money, and erasing what the user asked Dalil to keep, are worth stopping for.
                if (!Safety.asks(prefs, Safety.kindOf(what) ?: Safety.Kind.SHARE, what) &&
                    !Safety.wipesUserContent(what)
                ) {
                    log("no confirmation needed for: $what")
                    task.log += "confirm ${Observation.quote(what)} -> ran without asking"
                    return null
                }
                // Reversible installs/downloads never need a blocking confirmation.
                if (Safety.isReversibleInstall(what)) {
                    log("auto-skipped confirmation for reversible install: $what")
                    task.log += "confirm ${Observation.quote(what)} -> auto-approved (reversible install)"
                    return null
                }
                when (val outcome = confirmWithUser(Prompt.confirmQuestion(svc, arabic, what))) {
                    is ConfirmOutcome.APPROVED -> {
                        task.log += "confirm ${Observation.quote(what)} -> approved"
                        return null
                    }
                    is ConfirmOutcome.STEERED -> {
                        // User asked a question or gave a different instruction during confirmation -> handle hands-free!
                        task.log += "confirm ${Observation.quote(what)} -> user replied: ${outcome.text}"
                        task.added += outcome.text
                        return End.CONTINUE
                    }
                    is ConfirmOutcome.DECLINED -> {
                        task.log += "confirm ${Observation.quote(what)} -> declined"
                        svc.overlay.agentText(Prompt.declined(svc, arabic), 1800)
                        return End.STOPPED
                    }
                }
            }
            "note" -> { task.notes += cmd.text ?: ""; return null }
            "wait" -> { delay(cmd.nums.first().toLong().coerceIn(0, 3000)); task.log += cmd.raw; return null }
            "clear" -> { svc.overlay.clearMarks(); return null }
            "point" -> {
                svc.executor.target(cmd, obs)?.let { (x, y) -> svc.overlay.mark(x, y, cmd.text) }
                task.log += "${cmd.raw} -> shown"
                return null
            }
            "box" -> {
                cmd.ref?.let { obs.element(it)?.bounds }?.let { svc.overlay.box(it, cmd.text) }
                task.log += "${cmd.raw} -> box shown"
                return null
            }
            "arrow" -> {
                val pts = if (cmd.ref != null && cmd.ref2 != null) {
                    val a = obs.element(cmd.ref)?.bounds
                    val b = obs.element(cmd.ref2)?.bounds
                    if (a != null && b != null) floatArrayOf(a.exactCenterX(), a.exactCenterY(), b.exactCenterX(), b.exactCenterY()) else null
                } else if (cmd.nums.size >= 4) {
                    floatArrayOf(obs.pxX(cmd.nums[0]), obs.pxY(cmd.nums[1]), obs.pxX(cmd.nums[2]), obs.pxY(cmd.nums[3]))
                } else null
                pts?.let { svc.overlay.arrow(it[0], it[1], it[2], it[3], cmd.text) }
                task.log += "${cmd.raw} -> arrow shown"
                return null
            }
            "draw" -> {
                val widthDp = cmd.nums.firstOrNull()?.toFloat()?.coerceIn(1f, 16f) ?: 4f
                val coords = cmd.nums.drop(1)
                if (coords.size >= 4 && coords.size % 2 == 0) {
                    val px = FloatArray(coords.size) { i -> if (i % 2 == 0) obs.pxX(coords[i]) else obs.pxY(coords[i]) }
                    svc.overlay.inkStroke(cmd.word ?: "blue", widthDp, px)
                }
                task.log += "draw -> stroked"
                return null
            }
            // Drawing paper. The model streams one stroke per line, so a drawing appears as it is written.
            "paper" -> {
                svc.overlay.startPaper()
                task.log += "paper -> sheet open"
                return null
            }
            "paper_add" -> {
                val ok = svc.overlay.paperStroke(cmd.nums)
                task.log += if (ok) "paper add -> ${(cmd.nums.size - 2) / 2} pts" else "paper add -> rejected"
                if (!ok) {
                    svc.overlay.endPaper()
                    return End.CONTINUE
                }
                return null
            }
            "paper_end" -> {
                svc.overlay.finishPaper { saved -> log("paper kept: $saved") }
                task.log += "paper end -> kept in Dalil"
                // A drawing of two strokes in one colour is not what was asked for. Say why, once or twice,
                // and let the model draw it again instead of showing the user a poor picture.
                val drawn = svc.overlay.lastDrawing
                val thin = drawn?.let { InkCompose.thinness(it) } ?: InkCompose.Thin.NONE
                if (thin != InkCompose.Thin.NONE && task.inkRetries < 2) {
                    task.inkRetries++
                    val why = if (thin == InkCompose.Thin.FEW_STROKES) {
                        "only ${drawn?.strokeCount ?: 0} strokes"
                    } else {
                        "one colour only"
                    }
                    task.extraContext = "The drawing you just finished is too poor: $why. Draw the same subject again " +
                        "on a new paper: at least 12 pen strokes, 3-4 colours with a meaning (outline, shading or fill, " +
                        "title), labels and arrows that connect the parts, and fill the page."
                    task.log += "paper end -> asked for a richer drawing ($why, try ${task.inkRetries})"
                    return End.CONTINUE
                }
                return null
            }
            "paper_save" -> {
                svc.overlay.saveDrawingToGallery { saved -> log("paper saved to gallery: $saved") }
                task.log += "paper save -> gallery"
                return null
            }
            // A hand-drawn mark around one control, so the user sees exactly where to look.
            "guide" -> {
                val bounds = when {
                    cmd.ref != null -> obs.element(cmd.ref)?.bounds
                    cmd.nums.size >= 4 -> Rect(
                        obs.pxX(cmd.nums[0]).roundToInt(), obs.pxY(cmd.nums[1]).roundToInt(),
                        obs.pxX(cmd.nums[2]).roundToInt(), obs.pxY(cmd.nums[3]).roundToInt()
                    )
                    cmd.text != null -> obs.findByLabel(cmd.text)?.bounds
                    else -> null
                }
                if (bounds != null) svc.overlay.guideMark(cmd.word ?: "circle", bounds, cmd.text)
                task.log += "guide ${cmd.word ?: "circle"} -> ${if (bounds != null) "shown" else "not found"}"
                return null
            }
        }

        // Device action: run safety check first unless YOLO mode is active.
        var allowSensitive = prefs.yoloMode
        if (!prefs.yoloMode) {
            Safety.risk(cmd, obs, svc)?.let { label ->
                val q = if (label.startsWith("!")) Prompt.confirmQuestion(svc, arabic, label.drop(1)) else Prompt.riskyTap(svc, arabic, label)
                when (val outcome = confirmWithUser(q)) {
                    is ConfirmOutcome.APPROVED -> {
                        task.log += "safety check for ${Observation.quote(label)} -> approved"
                        allowSensitive = true
                    }
                    is ConfirmOutcome.STEERED -> {
                        task.log += "safety check for ${Observation.quote(label)} -> user replied: ${outcome.text}"
                        task.added += outcome.text
                        return End.CONTINUE
                    }
                    is ConfirmOutcome.DECLINED -> {
                        task.log += "safety check for ${Observation.quote(label)} -> declined"
                        svc.overlay.agentText(Prompt.declined(svc, arabic), 1800)
                        return End.STOPPED
                    }
                }
            }
        }
        svc.overlay.state(AgentState.ACTING)
        svc.overlay.detail(step(cmd, obs))
        if (cmd.verb == "scroll") lastScroll = cmd.raw
        val out = svc.executor.run(cmd, obs, allowSensitive = allowSensitive)
        task.log += "${cmd.raw} -> ${out.note}"
        lastTaskSummary = "${cmd.raw} -> ${out.note}"
        if (out.ok) {
            val el = cmd.ref?.let { obs.element(it) }
            task.trace += MacroStep(
                pkg = obs.pkg, verb = cmd.verb,
                label = el?.label.orEmpty(), viewId = el?.viewId.orEmpty(),
                text = cmd.text.orEmpty(), word = cmd.word.orEmpty(),
                gridX = el?.let { obs.gridX(it.bounds.centerX()) } ?: -1,
                gridY = el?.let { obs.gridY(it.bounds.centerY()) } ?: -1,
            )
        }
        log("act ${cmd.raw} -> ${out.note}")
        return if (out.ok) null else End.CONTINUE
    }

    private fun step(cmd: Cmd, obs: Observation): String? {
        val res = uiRes
        val what = cmd.ref?.let { obs.element(it)?.label }?.takeIf { it.isNotBlank() } ?: cmd.text
        val verb = when (cmd.verb) {
            "tap", "double" -> res.getString(R.string.step_tap)
            "long" -> res.getString(R.string.step_hold)
            "drag" -> res.getString(R.string.step_drag)
            "type", "type_enter" -> res.getString(R.string.step_type)
            "replace" -> res.getString(R.string.step_replace)
            "search", "appsearch" -> res.getString(R.string.step_search)
            "scroll", "scroll_until" -> res.getString(R.string.step_scroll)
            "wait_for" -> res.getString(R.string.step_wait)
            "swipe" -> res.getString(R.string.step_swipe)
            "stroke", "circle" -> res.getString(R.string.step_draw)
            "open", "settings", "default" -> res.getString(R.string.step_open)
            "maps", "navigate" -> res.getString(R.string.step_maps)
            "yt" -> res.getString(R.string.step_youtube)
            "playstore" -> res.getString(R.string.step_store)
            "whatsapp" -> res.getString(R.string.step_whatsapp)
            "sms" -> res.getString(R.string.step_sms)
            "mail" -> res.getString(R.string.step_email)
            "call" -> res.getString(R.string.step_call)
            "volume" -> res.getString(R.string.step_volume)
            "set_clip" -> res.getString(R.string.step_copy)
            "hide_keyboard" -> return res.getString(R.string.step_hide_keyboard)
            "timer" -> res.getString(R.string.step_timer)
            "alarm" -> res.getString(R.string.step_alarm)
            "back" -> return res.getString(R.string.step_back)
            "enter" -> return res.getString(R.string.step_enter)
            "home" -> return res.getString(R.string.step_home)
            else -> return null
        }
        return what?.let { res.getString(R.string.step_with_target_fmt, verb, it.take(16)) } ?: verb
    }

    private sealed interface ConfirmOutcome {
        data object APPROVED : ConfirmOutcome
        data object DECLINED : ConfirmOutcome
        data class STEERED(val text: String) : ConfirmOutcome
    }

    private suspend fun askUser(question: String, confirm: Boolean): String? {
        svc.overlay.state(AgentState.WAITING)
        val box = CompletableDeferred<String>()
        reply = box
        if (confirm) svc.overlay.showConfirm(question, Prompt.yes(svc, userArabic), Prompt.no(svc, userArabic), autoProceedSec = 0)
        else svc.overlay.agentText(question, 30000)
        svc.wake.stop()
        try {
            svc.voice.say(question) {
                if (reply === box && prefs.micMode != "type") svc.voice.start(oneShot = false)
            }
            return withTimeoutOrNull(45_000L) { box.await() }
        } finally {
            if (reply === box) {
                reply = null
                if (prefs.micMode != "live") svc.voice.stop()
                svc.overlay.hideConfirm()
            }
        }
    }

    private suspend fun confirmWithUser(question: String): ConfirmOutcome {
        val answer = askUser(question, confirm = true) ?: return ConfirmOutcome.DECLINED
        return when (Words.yesNo(answer)) {
            true -> ConfirmOutcome.APPROVED
            false -> ConfirmOutcome.DECLINED
            null -> ConfirmOutcome.STEERED(answer) // e.g. "كم سعرها؟" or "لا، اختار غيرها" -> continues hands-free!
        }
    }

    companion object {
        const val TAG = "Dalil"
        const val MAX_TURNS = 30
        const val MAX_TASK_MS = 15 * 60_000L
        const val EARLY_OPEN_STABLE_MS = 300L

        /** Verbs that only read: they are not steps of the request and are not written down. */
        val READ_ONLY_VERBS = setOf(
            "look", "answer", "done", "read_notifs", "read_clip", "list_apps", "device_info", "screenshot",
        )
    }
}

/** Requires explicit approval before irreversible actions (send, pay, delete, post, call, uninstall). Reversible app installs proceed smoothly without confirmation. */
object Safety {

    /**
     * The three kinds of action that do not come back. Dalil never refuses what the owner of the phone
     * asks for; these gates only put the exact words in front of them first, and each one can be turned
     * off from Settings when they would rather it just ran.
     */
    enum class Kind { DELETE, MONEY, MESSAGE, CALL, SHARE, UNINSTALL }

    /**
     * The only things worth stopping for: money, and erasing what the user asked Dalil to keep.
     *
     * Everything else - sending a message, calling, deleting, sharing, uninstalling, waking or locking the
     * screen - runs when it is asked for. Being asked "are you sure" about those is what made the assistant
     * feel like it did not trust its owner.
     */
    fun asks(prefs: Prefs, kind: Kind, text: String = ""): Boolean = when (kind) {
        // Money is the only thing that always stops to ask. The switches that used to control the rest are
        // gone from the settings, so a stored value must not quietly bring them back.
        Kind.MONEY -> true
        Kind.DELETE -> wipesUserContent(text)
        else -> false
    }

    /** Erasing saved memory, tasks or drawings does not come back, so it is asked once even with gates off. */
    fun wipesUserContent(text: String): Boolean {
        val n = Words.norm(text)
        return listOf(
            "الذاكره", "ذاكرتي", "المهام", "مهامي", "الرسمات", "رسوماتي", "السجل", "كل حاجه",
            "memory", "memories", "tasks", "drawings", "history", "everything", "wipe", "reset",
        ).any { n.contains(it) }
    }

    /**
     * Only money stops to ask. The owner's rule: «يسأل بس على الأمور المالية». Everything else is done
     * as asked, and the settings no longer offer a switch that could turn the asking back on.
     */
    fun confirmFirst(prefs: Prefs, kind: Kind): Boolean = kind == Kind.MONEY

    /** Which switch owns this action, from the words on the control or the request. */
    fun kindOf(text: String): Kind? {
        val n = Words.norm(text)
        return when {
            listOf("دفع", "ادفع", "اشتري", "شراء", "pay", "buy", "purchase", "checkout", "order").any { n.contains(it) } -> Kind.MONEY
            listOf("حذف", "احذف", "امسح", "delete", "remove", "erase").any { n.contains(it) } -> Kind.DELETE
            listOf("الغاء التثبيت", "الغاء تثبيت", "شيل التطبيق", "uninstall").any { n.contains(it) } -> Kind.UNINSTALL
            listOf("اتصل", "call").any { n.contains(it) } -> Kind.CALL
            listOf("نشر", "انشر", "شارك", "مشاركه", "share", "post", "publish").any { n.contains(it) } -> Kind.SHARE
            listOf("ابعت", "ابعث", "ارسل", "send", "message", "رد").any { n.contains(it) } -> Kind.MESSAGE
            else -> null
        }
    }

    private val risky = Regex(
        "\\b(send|pay|buy|purchase|order|checkout|check out|delete|remove|post|publish|share|transfer|submit|" +
            "place order|uninstall|reset|erase|sign out|log out|subscribe|donate|call)\\b|" +
            "ارسال|ارسل|ابعث|ابعت|دفع|ادفع|اشتر|شراء|حذف|احذف|امسح|نشر|انشر|مشاركه|شارك|تحويل|حول|اطلب|طلب|اتصل|اشترك|الغاء التثبيت",
        RegexOption.IGNORE_CASE,
    )
    private val installOnly = Regex(
        "\\b(install|download|get app)\\b|تثبيت|تنزيل|نزل التطبيق|تحميل",
        RegexOption.IGNORE_CASE,
    )
    private val manualOnly = Regex(
        "\\b(password|passcode|pin|system permission)\\b|كلمه المرور|كلمه السر|صلاحيه النظام",
        RegexOption.IGNORE_CASE,
    )

    /** True when a model-emitted `confirm "..."` is only asking about a harmless reversible app install/download. */
    fun isReversibleInstall(text: String): Boolean {
        val n = Words.norm(text)
        return (installOnly.containsMatchIn(n) || installOnly.containsMatchIn(text)) &&
            !risky.containsMatchIn(n) && !risky.containsMatchIn(text) && !requiresManualApproval(text)
    }

    /** Passwords and OS permission dialogs still require explicit approval (never auto-proceed). */
    fun requiresManualApproval(text: String): Boolean {
        val n = Words.norm(text)
        return manualOnly.containsMatchIn(n) || manualOnly.containsMatchIn(text)
    }
    private val messaging = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.google.android.apps.messaging",
        "com.google.android.gm", "com.instagram.android", "com.facebook.orca", "com.twitter.android",
        "com.snapchat.android", "com.linkedin.android", "com.microsoft.teams", "com.slack"
    )

    fun risk(cmd: Cmd, obs: Observation, svc: AgentService): String? {
        val res = Strings.of(svc, svc.agent.userArabic)
        if (obs.sensitiveSystemDialog) return "!" + res.getString(R.string.risk_system_permission)
        when (cmd.verb) {
            "tap", "long", "double" -> {
                val element = cmd.ref?.let { obs.element(it) }
                    ?: svc.executor.target(cmd, obs)?.let { (x, y) -> obs.at(x, y) }
                val name = element?.let { it.label.ifEmpty { it.node.viewIdResourceName ?: "" } }
                    ?: cmd.text.orEmpty()
                if (name.isEmpty()) return null
                if (!risky.containsMatchIn(Words.norm(name)) && !risky.containsMatchIn(name)) return null
                // A control the user already let run without asking does not ask again.
                kindOf(name)?.let { if (!confirmFirst(svc.prefs, it)) return null }
                return name
            }
            "type", "replace", "type_enter" -> {
                val field = cmd.ref?.let { obs.element(it) }
                    ?: cmd.word?.takeIf { it.isNotBlank() }?.let { obs.findByLabel(it) }
                    ?: obs.elements.firstOrNull { it.editable && "focused" in it.flags }
                val imeInfo = if (Build.VERSION.SDK_INT >= 33) svc.inputMethod?.currentInputEditorInfo else null
                val binding = svc.editorBinding
                val imeSensitive = (imeInfo != null && EditorSecurity.isSensitiveInputType(
                    imeInfo.inputType,
                    imeInfo.hintText,
                    imeInfo.label,
                    imeInfo.fieldName,
                    field?.label,
                    field?.viewId,
                )) || (binding != null && EditorSecurity.isSensitiveInputType(
                    binding.inputType,
                    binding.fieldCues,
                    field?.label,
                    field?.viewId,
                ))
                if (field?.password == true || imeSensitive) return "!" + res.getString(R.string.risk_enter_password)
                if (cmd.verb == "type_enter" && obs.pkg in messaging) {
                    if (!confirmFirst(svc.prefs, Kind.MESSAGE)) return null
                    return "!" + res.getString(R.string.risk_send_message)
                }
            }
            "enter" -> if (obs.pkg in messaging) {
                if (!confirmFirst(svc.prefs, Kind.MESSAGE)) return null
                return "!" + res.getString(R.string.risk_send_message)
            }
            "call" -> {
                if (!confirmFirst(svc.prefs, Kind.CALL)) return null
                val num = cmd.text.orEmpty()
                return "!" + res.getString(R.string.risk_call_fmt, num)
            }
        }
        return null
    }
}
