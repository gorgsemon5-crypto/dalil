package com.youssefhossam.dalil

import androidx.annotation.RequiresApi
import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.InputMethod
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.service.quicksettings.TileService
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.EditorInfo
import android.widget.Toast
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Core Accessibility Service owning the session:
 * - Android 13+ onCreateInputMethod() for reliable AccessibilityInputConnection typing
 * - Hardware Volume-Down Walkie-Talkie PTT & double-press Emergency Stop (onKeyEvent)
 * - Instant touch takeover (TYPE_TOUCH_INTERACTION_START)
 * - Teach-by-Showing live Accessibility recorder
 * - Auto-resume after vivo pauses Accessibility in Settings
 */
class AgentService : AccessibilityService(), Voice.Listener {
    lateinit var prefs: Prefs
    lateinit var memory: Memory
    lateinit var screen: Screen
    lateinit var executor: Executor
    lateinit var overlay: Overlay
    lateinit var voice: Voice
    lateinit var wake: WakeWord
    lateinit var agent: Agent
    lateinit var apps: Apps
    lateinit var projectionStream: MediaProjectionStream
    private val uncaught = CoroutineExceptionHandler { _, e -> L.w(TAG, "uncaught service coroutine error: ${e.message ?: e.javaClass.simpleName}") }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + uncaught)
    private var healthJob: kotlinx.coroutines.Job? = null
    /** Last time each sender was written down as "no rule matched", so the report stays readable. */
    private val ar2Seen = HashMap<String, Long>()
    private var resumeJob: kotlinx.coroutines.Job? = null
    @Volatile private var lastActivityAt = SystemClock.uptimeMillis()

    @Volatile var lastEventAt = 0L
    @Volatile var windowSerial = 0
    @Volatile var contentSerial = 0
    @Volatile var ownTouchUntil = 0L
    @Volatile var micHealthy = true
    @Volatile var voiceSessionActive = false
    @Volatile var editorBinding: EditorBinding? = null
    @Volatile var pendingProjectionIntent: Intent? = null
    private var treeRefreshJob: kotlinx.coroutines.Job? = null
    private var screenOffRegistered = false
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // The screen timing out used to end the whole session and take the microphone with it.
            // Now it only parks the wake model; the service, the orb and the session stay alive.
            wake.stop()
            if (sessionOn && !agent.busy) overlay.state(AgentState.IDLE)
        }
    }
    private val screenOnReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!sessionOn) return
            if (prefs.micMode == "wake") armWakeIfEnabled()
            else if (prefs.micMode == "live" && !voice.listening && !agent.busy) voice.start(oneShot = false)
        }
    }
    private var sessionId = 0L
    var sessionOn = false
        private set

    /** Android's own message when it hides an app from a screen share, in the language of the phone. */
    private val hiddenFromShareText: String?
        get() = runCatching {
            val res = android.content.res.Resources.getSystem()
            res.getString(res.getIdentifier("screen_not_shared_sensitive_content", "string", "android"))
        }.getOrNull()

    /** The app below Dalil's own card and pill. */
    fun frontApp(): String? {
        val root = rootInActiveWindow?.packageName?.toString()
        if (root != null && root != packageName) return root
        return runCatching { windows }.getOrDefault(emptyList())
            .filter { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }
            .maxByOrNull { it.layer }?.root?.packageName?.toString() ?: root
    }

    fun isDeviceInteractiveAndUnlocked(): Boolean {
        val km = getSystemService(android.app.KeyguardManager::class.java)
        val pm = getSystemService(android.os.PowerManager::class.java)
        return km?.isKeyguardLocked != true && pm?.isInteractive != false
    }

    fun checkExecutionHealth(voiceRequired: Boolean = voiceSessionActive): ExecutionHealthVerdict {
        if (!isDeviceInteractiveAndUnlocked()) {
            return ExecutionHealthVerdict.Paused("screen is locked or off")
        }
        return ExecutionHealthGate.check(
            screenReady = instance != null && (rootInActiveWindow != null || projectionStream.isActive),
            inputReady = instance != null && sessionOn,
            voiceRequired = voiceRequired,
            micHealthy = micHealthy,
        )
    }

    private fun scheduleBackgroundTreeRefresh() {
        if (!sessionOn || !::screen.isInitialized) return
        treeRefreshJob?.cancel()
        treeRefreshJob = scope.launch(Dispatchers.Default) {
            delay(90)
            screen.refreshCacheInBackground()
        }
    }

    // Volume-Down Walkie-Talkie PTT & Double-Tap Emergency Stop state.
    private var volDownAt = 0L
    private var lastVolPressAt = 0L
    private var volPttActive = false

    override fun onServiceConnected() {
        L.init(filesDir)
        prefs = Prefs(this)
        prefs.migrateConfirmDefaults()
        memory = Memory(this)
        screen = Screen(this)
        executor = Executor(this)
        overlay = Overlay(this)
        apps = Apps(this)
        projectionStream = MediaProjectionStream(this)
        voice = Voice(this, prefs, this)
        overlay.speechActive = { voice.tts.speaking }
        overlay.userTalking = { voice.listening }
        wake = WakeWord(this) { report -> onWakeWordDetected(report) }
        agent = Agent(this)
        instance = this
        // During study the phone stays quiet: a nudge landing then would break the promise it just made.
        PhoneBrain.onNudge = { text ->
            if (!studying() && ::overlay.isInitialized) overlay.agentText(text, 7000)
        }
        Instant.userCommands = UserCommands.of(this)
        ledger = ActionLog.of(this)
        startResumeWatch()
        dayTicker.postDelayed(dayTick, DAY_TICK_MS)
        placeWatches = PlaceTriggers.of(this)
        smartWatches = SmartWatches.of(this)
        styleStore = StyleStore.of(this)
        seenScreens = VisualMemory.of(this)
        study = StudyMode.of(this)
        deviceWatches = DeviceWatches.of(this)
        autoReplies = AutoReplyStore.of(this)
        standingTasks = StandingTaskStore.of(this)
        router = FastRouter.load(this)
        brain = runCatching { assets.open("family_brain.bin").use { FastRouter.from(it.readBytes()) } }.getOrNull()
        PhoneBrain.onNotification = { pkg, title, body -> checkWatch(pkg, title, body) }
        PhoneBrain.onNotificationKey = { key, pkg, title, body -> checkAutoReply(key, pkg, title, body) }
        dayTicker.postDelayed(placeTick, PLACE_TICK_MS)
        dayTicker.postDelayed(studyTick, STUDY_TICK_MS)
        dayTicker.postDelayed(tasksTick, TASKS_TICK_MS)
        runCatching {
            LocalSpeech.probe(this, prefs.language)
            L.i(TAG, "speech: " + LocalSpeech.line(LocalSpeech.status(), LocalSpeech.lastFallback, prefs.language.startsWith("ar")))
        }
        // The on-device engine reads a 47 MB model: load it now, in the background, so the first sentence is not
        // the one that pays for it.
        runCatching {
            L.i(TAG, "tinyasr: " + TinyAsrModel.line(this) + if (prefs.tinyAsr) "" else " · متوقف من الإعدادات")
            if (prefs.tinyAsr) TinyAsrSpeech.warmUp(this)
        }
        if (prefs.deviceWatches) registerDeviceWatches()
        onStateChanged?.invoke()
        if (BuildConfig.DEBUG) {
            registerReceiver(debug, IntentFilter(DEBUG_ACTION), "android.permission.DUMP", null, Context.RECEIVER_EXPORTED)
        }
        TileService.requestListeningState(this, ComponentName(this, StartTile::class.java))
        L.i(TAG, "Dalil 10x service connected")
        // The setup sent the user to the Accessibility settings. Bring Dalil back for the next step.
        // The switch works, so a later visit to the setup needs only the last step of the guide.
        prefs.restrictedStage = 2
        val sentAt = prefs.accessSetupAt
        if (sentAt != 0L) {
            prefs.accessSetupAt = 0L
            if (System.currentTimeMillis() - sentAt < 10 * 60_000L) {
                runCatching {
                    startActivity(Intent(this, MainActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    ))
                }.onFailure { L.i(TAG, "return to setup failed: ${it.message}") }
            }
        }
        if (prefs.resumeUntil > System.currentTimeMillis()) {
            prefs.resumeUntil = 0
            L.i(TAG, "auto-resuming session after system Settings pause")
            startSession(listenNow = false)
        }
    }

    /** Enables Android 13+ direct AccessibilityInputConnection & tracks EditorBinding for tree-less editors (Joyride pattern). */
    @RequiresApi(33)
    override fun onCreateInputMethod(): InputMethod = object : InputMethod(this) {
        override fun onStartInput(attribute: EditorInfo, restarting: Boolean) {
            super.onStartInput(attribute, restarting)
            lastEventAt = SystemClock.uptimeMillis()
            val win = runCatching { windows.firstOrNull { it.isFocused && it.isActive } }.getOrNull()
            val pkg = attribute.packageName
            editorBinding = if (win != null && !pkg.isNullOrBlank()) {
                val cues = listOfNotNull(attribute.hintText, attribute.label, attribute.fieldName)
                    .map { it.toString().trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")
                EditorBinding(win.id, pkg, attribute.inputType, cues)
            } else {
                null
            }
            // Moving between two inputs in the same window retires cached screen trees immediately.
            contentSerial++
            if (::screen.isInitialized) screen.invalidateCache()
            if (sessionOn) agent.onScreenMutated()
        }

        override fun onFinishInput() {
            super.onFinishInput()
            editorBinding = null
            contentSerial++
            if (sessionOn) agent.onScreenMutated()
        }
    }

    /** Volume-Down Walkie-Talkie PTT (hold >220ms) & Double-Tap Emergency Stop (<380ms). */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!sessionOn || !prefs.volumePtt || event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return super.onKeyEvent(event)
        val now = SystemClock.uptimeMillis()
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    if (now - lastVolPressAt < 380 && (agent.busy || agent.waiting)) {
                        lastVolPressAt = 0L
                        agent.stopTask(spoken = false)
                        return true
                    }
                    volDownAt = now
                    lastVolPressAt = now
                } else if (!volPttActive && now - volDownAt > 200) {
                    volPttActive = true
                    agent.pttDown()
                    return true
                }
                if (volPttActive) return true
            }
            KeyEvent.ACTION_UP -> {
                if (volPttActive) {
                    volPttActive = false
                    agent.pttUp()
                    return true
                }
            }
        }
        return super.onKeyEvent(event)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        // Android unbinds (and often disables) an accessibility service whose callback throws, so the
        // whole handler is fenced: a bad event costs one event, never the service.
        try {
            handleEvent(event)
        } catch (t: Throwable) {
            L.w(TAG, "accessibility event dropped: ${t.message ?: t.javaClass.simpleName}")
        }
    }

    private fun handleEvent(event: AccessibilityEvent) {
        lastActivityAt = SystemClock.uptimeMillis()
        val pkg = event.packageName?.toString().orEmpty()
        if (pkg == packageName) return
        lastEventAt = SystemClock.uptimeMillis()
        when (event.eventType) {
            AccessibilityEvent.TYPE_TOUCH_INTERACTION_START -> agent.userTouched()
            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED -> {
                val hidden = hiddenFromShareText
                if (sessionOn && hidden != null && event.className == "android.widget.Toast" && event.text.any { it?.toString() == hidden }) {
                    agent.onHiddenFromShare()
                }
                return
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                windowSerial++
                contentSerial++
                if (::screen.isInitialized) screen.invalidateCache()
                if (sessionOn) {
                    agent.onWindowChanged()
                    scheduleBackgroundTreeRefresh()
                }
                if (memory.isRecording && pkg.isNotEmpty()) {
                    val label = runCatching {
                        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
                    }.getOrDefault(pkg)
                    memory.recordAppSwitch(pkg, label)
                }
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                contentSerial++
                if (sessionOn) {
                    agent.onScreenMutated()
                    scheduleBackgroundTreeRefresh()
                }
            }
            // Android 13 and later report a new input through onStartInput.
            AccessibilityEvent.TYPE_VIEW_FOCUSED -> if (Build.VERSION.SDK_INT < 33) {
                contentSerial++
                if (::screen.isInitialized) screen.invalidateCache()
                if (sessionOn) agent.onScreenMutated()
            }
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                if (memory.isRecording) {
                    val src = event.source
                    val label = (src?.text ?: src?.contentDescription ?: event.text.firstOrNull())?.toString()?.trim().orEmpty()
                    val vid = src?.viewIdResourceName.orEmpty()
                    val r = Rect().also { src?.getBoundsInScreen(it) }
                    val (w, h) = screen.size()
                    val gx = if (!r.isEmpty && w > 0) (r.centerX() * 1000 / w) else -1
                    val gy = if (!r.isEmpty && h > 0) (r.centerY() * 1000 / h) else -1
                    val role = src?.className?.toString()?.substringAfterLast('.')?.take(40).orEmpty()
                    val path = runCatching {
                        val parts = ArrayList<String>()
                        var node = src?.parent
                        while (node != null && parts.size < 3) {
                            parts += (node.viewIdResourceName?.substringAfterLast('/')
                                ?: node.className?.toString()?.substringAfterLast('.')).orEmpty().take(30)
                            node = node.parent
                        }
                        parts.reversed().joinToString(">")
                    }.getOrDefault("")
                    memory.recordTap(pkg, label, vid, gx, gy, role, path)
                }
            }
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> {
                if (memory.isRecording) {
                    val src = event.source
                    if (src != null && !src.isPassword) {
                        val txt = event.text.firstOrNull()?.toString().orEmpty()
                        val label = (src.hintText ?: src.contentDescription)?.toString().orEmpty()
                        memory.recordText(pkg, label, src.viewIdResourceName.orEmpty(), txt)
                    }
                }
            }
        }
    }

    override fun onInterrupt() {}

    // A rotation moves the drawing sheet with the screen instead of leaving it behind.
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (::overlay.isInitialized) runCatching { overlay.onConfigurationChanged() }
    }

    /**
     * The one paragraph about today, built from what the phone already told us: messages that look like
     * they want an answer, and nothing else. Empty string when there is nothing worth saying.
     */
    fun dailyBrief(): String {
        if (!prefs.phoneBrainEnabled) return "Phone Brain is off in Dalil settings"
        val now = System.currentTimeMillis()
        val messages = PhoneBrain.recent(20).map {
            DayMessage(app = it.pkg, who = it.title, text = it.text, at = it.postedAt)
        }
        // A pile of notifications becomes three lines before it becomes a paragraph.
        val summary = if (messages.size > 4) NotifSummary.text(messages, now) else ""
        val day = if (summary.isNotBlank()) summary else DailyBrief.build(DayInput(messages = messages), now = now)
        val appointments = if (prefs.calendarRead) CalendarRead.text(CalendarRead.today(this, now), now) else ""
        val text = listOf(day, appointments).filter { it.isNotBlank() }.joinToString(" و")
        return text.ifBlank { "مفيش حاجة مستاهلة النهاردة" }
    }

    lateinit var ledger: ActionLog
    private val dayTicker = android.os.Handler(android.os.Looper.getMainLooper())

    /** Every half hour while the service runs: is the morning, night or weekly line due? */
    private val dayTick = object : Runnable {
        override fun run() {
            runCatching { checkDayLines() }
            dayTicker.postDelayed(this, DAY_TICK_MS)
        }
    }

    lateinit var placeWatches: PlaceTriggers

    /** Every five minutes: is the user at a place they asked to be told about? */
    private val placeTick = object : Runnable {
        override fun run() {
            // Nothing to do when the capability is off: a five-minute wake-up that only reads a flag is
            // battery spent for nothing.
            if (::prefs.isInitialized && prefs.placeTriggers) runCatching { checkPlaces() }
            dayTicker.postDelayed(this, PLACE_TICK_MS)
        }
    }

    /** Every minute: the standing tasks whose trigger is a time of day. */
    private val tasksTick = object : Runnable {
        override fun run() {
            if (::prefs.isInitialized && prefs.standingTasks) runCatching { checkStandingTasks() }
            dayTicker.postDelayed(this, TASKS_TICK_MS)
        }
    }

    /** A time task fires in its minute, once, within its daily cap, and says what it did. */
    private fun checkStandingTasks() {
        if (!::prefs.isInitialized || !prefs.standingTasks || !::standingTasks.isInitialized) return
        val now = System.currentTimeMillis()
        for (task in standingTasks.active()) {
            if (!StandingGoal.dueNow(task, now)) continue
            if (!StandingGoal.allowed(task, now)) continue
            scope.launch { runStandingTask(task, now) }
        }
    }

    /** Runs one standing task and records it, so «إيه اللي عملته؟» has an answer. */
    suspend fun runStandingTask(task: StandingTask, now: Long) {
        standingTasks.save(StandingGoal.afterRun(task, now))
        val said = when {
            task.action.startsWith("say:") -> task.action.removePrefix("say:")
            task.action.startsWith("command:") -> {
                val line = task.action.removePrefix("command:")
                val out = runCatching { executor.run(Grammar.parse(line) ?: return, screen.tree()) }.getOrNull()
                out?.note ?: "ran $line"
            }
            task.action.startsWith("reply:") -> "a reply is waiting for a message from ${task.trigger.removePrefix("message:")}"
            else -> task.action
        }
        if (studying()) return
        if (::overlay.isInitialized) overlay.agentText(said.take(140), 7000)
        runCatching { if (said.isNotBlank()) voice.say(said.take(200)) }
        if (::ledger.isInitialized) ledger.add(LogEntry(now, "task", "${task.goal.take(60)}: ${said.take(80)}", true))
    }

    /** Every minute while the service runs: has a study session run out? Then say how long it was, once. */
    private val studyTick = object : Runnable {
        override fun run() {
            if (::prefs.isInitialized && prefs.studyMode) runCatching { checkStudyEnd() }
            dayTicker.postDelayed(this, STUDY_TICK_MS)
        }
    }

    /** «قوللي لما السماعة تفصل»: the phone's own connect/disconnect broadcast, matched once. */
    fun onDeviceEvent(intent: android.content.Intent) {
        if (!::prefs.isInitialized || !prefs.deviceWatches) return
        val state = intent.getIntExtra(android.bluetooth.BluetoothProfile.EXTRA_STATE, -1)
        val device = intent.getParcelableExtra(android.bluetooth.BluetoothDevice.EXTRA_DEVICE) as? android.bluetooth.BluetoothDevice
        // Reading the name needs BLUETOOTH_CONNECT on 12+; without it the event still fires, unnamed.
        val canRead = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val name = if (canRead) runCatching { device?.name }.getOrNull().orEmpty() else ""
        val (event, label) = DeviceEvent.of(intent.action.orEmpty(), state, name) ?: return
        val now = System.currentTimeMillis()
        if (label == lastDeviceEvent.second && event == lastDeviceEvent.first && now - lastDeviceEvent.third < 20_000L) return
        lastDeviceEvent = Triple(event, label, now)
        val hit = DeviceEvent.hit(deviceWatches.all(), event, label) ?: return
        deviceWatches.save(hit.copy(fired = true))
        val text = if (event == "connect") "اتوصلت ${hit.label}" else "${hit.label} فصلت"
        if (::overlay.isInitialized) overlay.agentText(text, 6000)
        if (::ledger.isInitialized) ledger.add(LogEntry(now, "device", text, true))
        runCatching { deviceWatches.delete(hit.id) }
    }

    private fun registerDeviceWatches() {
        if (deviceWatchesOn) return
        val filter = android.content.IntentFilter().apply {
            addAction(android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(android.bluetooth.BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(android.bluetooth.BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(deviceWatchReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                registerReceiver(deviceWatchReceiver, filter)
            }
            deviceWatchesOn = true
        }
    }

    private fun checkStudyEnd() {
        if (!::prefs.isInitialized || !prefs.studyMode || !::study.isInitialized) return
        val session = study.current() ?: return
        if (session.ended || System.currentTimeMillis() < session.endsAt) return
        study.stop()
        val line = study.finishedLine(session)
        if (::overlay.isInitialized) overlay.agentText(line, 6000)
        if (::ledger.isInitialized) ledger.add(LogEntry(System.currentTimeMillis(), "study", line, true))
        runCatching { voice.say(line) }
    }

    /** The family brain; null when the asset is missing, in which case nothing changes. */
    var brain: FastRouter? = null

    /** The on-device command router; null when the asset is missing, in which case nothing changes. */
    var router: FastRouter? = null

    lateinit var study: StudyMode

    lateinit var deviceWatches: DeviceWatches

    lateinit var standingTasks: StandingTaskStore

    lateinit var autoReplies: AutoReplyStore
    private val autoReplySeen = AutoReplySeen()
    private val deviceWatchReceiver = DeviceWatchReceiver()
    private var deviceWatchesOn = false

    /** The last device event, so ACL and A2DP announcing the same connect is said once. */
    private var lastDeviceEvent: Triple<String, String, Long> = Triple("", "", 0L)

    /** True while a study session runs: nothing proactive speaks, but a direct request is still answered. */
    fun studying(): Boolean = ::study.isInitialized && study.active()

    lateinit var seenScreens: VisualMemory

    lateinit var styleStore: StyleStore

    /** The line a drafting prompt gets, or "" when the switch is off or there is not enough to be true. */
    fun styleHint(): String = if (prefs.styleMemory) styleStore.profile().hint() else ""
    lateinit var smartWatches: SmartWatches

    /** «قوللي لما محمد يبعت»: one notification, one line, and the watch is spent. */
    /**
     * The result of a finished task, posted when the user is not looking at the screen.
     * Called from the agent when a task ends with something to say.
     */
    fun reportIfAway(text: String) {
        if (!::prefs.isInitialized || !prefs.resultNotify) return
        if (studying()) return
        if (text.isBlank()) return
        val km = getSystemService(android.app.KeyguardManager::class.java)
        val locked = km?.isKeyguardLocked == true
        val power = getSystemService(android.os.PowerManager::class.java)
        val screenOn = power?.isInteractive != false
        val inFront = !locked && screenOn
        if (!ResultNotifier.shouldNotify(screenOn && !locked, inFront)) return
        ResultNotifier.show(this, "دليل", text)
        if (::ledger.isInitialized) ledger.add(LogEntry(System.currentTimeMillis(), "notify", text.take(120), true))
    }

    /**
     * «كل ما محمد يبعت، رُد عليه: مشغول هكلمك». One reply per message, through the reply action the app
     * published, and only while the switch is on.
     */
    private fun checkAutoReply(key: String, pkg: String, title: String, body: String) {
        if (!::prefs.isInitialized) return
        fun note(code: String, text: String, ok: Boolean) {
            if (::ledger.isInitialized) ledger.add(LogEntry(System.currentTimeMillis(), "autoreply", "$code $text", ok))
        }
        // Two capabilities share this hook: a standing task answers even when only that switch is on.
        if (!prefs.autoReply && !prefs.standingTasks) return
        if (studying()) {
            note("AR-1", "held: a study session is on", false)
            return
        }
        if (pkg == packageName) return
        // A standing task about this person answers first: it is the promise the user made.
        val task = standingTaskFor(title) ?: standingTaskFor(body)
        if (task == null && (standingTasks.active().isNotEmpty() || autoReplies.all().isNotEmpty())) {
            // There is a rule and this notification is not it. Once per sender per minute is enough to
            // see what was compared without burying the report in every message.
            val who = title.ifBlank { pkg }
            val now = System.currentTimeMillis()
            val last = ar2Seen[who] ?: 0L
            if (now - last > 60_000L) {
                ar2Seen[who] = now
                note("AR-2", "no rule matched «${title.take(24)}» / «${body.take(24)}»", false)
            }
        }
        if (task != null) {
            val now = System.currentTimeMillis()
            if (!StandingGoal.allowed(task, now)) {
                note("AR-7", "${task.goal.take(40)}: the daily cap stopped it (${task.runs}/${task.perDay})", false)
                return
            }
            if (!autoReplySeen.first(once(key, body))) return
            val reply = task.action.removePrefix("reply:")
            if (reply.isBlank()) {
                note("AR-4", "${task.goal.take(50)}: the task has no reply words", false)
                return
            }
            val out = runCatching { NotifReply(this).replyTo(key, reply, requireAutoSwitch = false) }
                .getOrNull() ?: run {
                    note("AR-3", "the reply call threw", false)
                    return
                }
            note(if (out.ok) "AR-6" else "AR-5", "${task.goal.take(30)}: ${out.note.take(80)}", out.ok)
            standingTasks.save(StandingGoal.afterRun(task, now))
            if (::ledger.isInitialized) ledger.add(LogEntry(now, "task", "${task.goal.take(60)}: ${out.note.take(70)}", out.ok))
            if (::overlay.isInitialized) overlay.agentText(if (out.ok) "رديت على ${title.take(20)}" else out.note.take(90), 4000)
            return
        }
        if (!prefs.autoReply) return
        val rule = autoReplies.forSender(title) ?: autoReplies.forSender(body) ?: return
        if (!AutoReplyRules.matches(rule, title, body)) return
        if (!autoReplySeen.first(once(key, body))) return
        val out = runCatching { NotifReply(this).replyTo(key, rule.text) }.getOrNull() ?: run {
            note("AR-3", "the reply call threw for ${rule.who}", false)
            return
        }
        note(if (out.ok) "AR-6" else "AR-5", "${rule.who}: ${out.note.take(80)}", out.ok)
        val now = System.currentTimeMillis()
        if (::ledger.isInitialized) ledger.add(LogEntry(now, "autoreply", "${rule.who}: ${out.note.take(80)}", out.ok))
        if (::overlay.isInitialized) overlay.agentText(if (out.ok) "رديت على ${rule.who}" else out.note.take(90), 4000)
    }

    /**
     * One reply per message. WhatsApp keeps a single notification per chat and rewrites it, so the
     * notification key stays the same across messages; the words are what tell them apart.
     */
    private fun once(key: String, body: String): String = key + "|" + Words.norm(body).take(80)

    /** The standing task about this place, if there is one. */
    private fun standingTaskForPlace(label: String): StandingTask? {
        if (!::standingTasks.isInitialized) return null
        val said = Words.norm(label)
        if (said.isBlank()) return null
        return standingTasks.active().firstOrNull { t ->
            t.trigger.startsWith("place:") && Words.norm(t.trigger.removePrefix("place:")) == said
        }
    }

    /** The standing task that watches this sender, if the switch is on and one exists. */
    private fun standingTaskFor(sender: String): StandingTask? {
        if (!::prefs.isInitialized || !prefs.standingTasks || !::standingTasks.isInitialized) return null
        val said = Words.norm(sender)
        if (said.isBlank()) return null
        return standingTasks.active().firstOrNull { t ->
            t.trigger.startsWith("message:") &&
                Words.norm(t.trigger.removePrefix("message:")).let { who -> who.isNotBlank() && said.contains(who) }
        }
    }

    private fun checkWatch(pkg: String, title: String, body: String) {
        if (!::prefs.isInitialized || !prefs.smartWatch) return
        if (studying()) return
        val now = System.currentTimeMillis()
        val watches = smartWatches.all()
        if (watches.isEmpty()) return
        val hit = SmartWatches.hit(watches, pkg, title, body, now) ?: return
        smartWatches.save(hit.copy(fired = true))
        val text = "وصل اللي قلت عليه: ${title.ifBlank { body }}".take(120)
        if (::overlay.isInitialized) overlay.agentText(text, 7000)
        if (::ledger.isInitialized) ledger.add(LogEntry(now, "watch", "${hit.phrase}: ${title.take(60)}", true))
        runCatching { smartWatches.delete(hit.id) }
    }

    private fun checkPlaces() {
        if (!::prefs.isInitialized || !prefs.placeTriggers) return
        if (studying()) return
        val watches = placeWatches.all().filter { it.action.isNotBlank() }
        if (watches.isEmpty()) return
        scope.launch {
            // The numbers, not the sentence: parsing the answer's words broke whenever the address was missing.
            val at = runCatching { Place(this@AgentService).position(8_000L, explicit = false) }.getOrNull()
                ?: return@launch
            val lat = at.latitude
            val lon = at.longitude
            val now = System.currentTimeMillis()
            for (watch in watches) {
                if (!PlaceTriggers.fires(watch, lat, lon, now)) {
                    placeWatches.save(PlaceTriggers.after(watch, lat, lon, now))
                    continue
                }
                placeWatches.save(PlaceTriggers.after(watch, lat, lon, now))
                // One list of promises: if the place is a standing task, the task runs it and is counted.
                val task = if (prefs.standingTasks) standingTaskForPlace(watch.label) else null
                if (task != null && StandingGoal.allowed(task, now)) {
                    overlay.agentText("وصلت «${watch.label}»", 5000)
                    ledger.add(LogEntry(now, "place", "${watch.label}: ${task.goal.take(50)}", true))
                    runStandingTask(task, now)
                    continue
                }
                overlay.agentText("وصلت «${watch.label}»: ${watch.action}", 6000)
                ledger.add(LogEntry(now, "place", "${watch.label}: ${watch.action}", true))
                runCatching { executor.run(Grammar.parse(watch.action) ?: return@runCatching, screen.tree()) }
            }
        }
    }

    private fun checkDayLines() {
        if (!::prefs.isInitialized || !::overlay.isInitialized) return
        if (studying()) return
        val now = System.currentTimeMillis()
        if (prefs.dayRoutines) {
            when (DayRoutines.due(now, prefs.lastMorning, prefs.lastNight)) {
                DayRoutines.Kind.MORNING -> {
                    val text = DayRoutines.morning(dailyBrief())
                    prefs.lastMorning = now
                    overlay.agentText(text, 9000)
                    ledger.add(LogEntry(now, "morning", text, true))
                }
                DayRoutines.Kind.NIGHT -> {
                    val since = now - 24 * 60 * 60_000L
                    val (done, stuck) = ledger.stats(since)
                    val text = DayRoutines.night(done, stuck)
                    prefs.lastNight = now
                    overlay.agentText(text, 9000)
                    ledger.add(LogEntry(now, "night", text, true))
                }
                null -> Unit
            }
        }
        if (prefs.weeklyReport && now - prefs.lastWeekly >= 6 * 86_400_000L) {
            val since = now - 7 * 86_400_000L
            val entries = ledger.since(since)
            val days = entries.groupBy { it.at / 86_400_000L }.map { (_, list) ->
                WeeklyReport.Day(
                    start = list.first().at,
                    done = list.count { it.ok },
                    stuck = list.count { !it.ok },
                )
            }
            val text = WeeklyReport.build(days, now = now)
            if (text.isNotBlank()) {
                prefs.lastWeekly = now
                overlay.agentText(text, 9000)
                ledger.add(LogEntry(now, "weekly", text, true))
            }
        }
    }

    override fun onDestroy() {
        instance = null
        PhoneBrain.onNudge = null
        PhoneBrain.onNotification = null
        PhoneBrain.onNotificationKey = null
        runCatching { dayTicker.removeCallbacks(dayTick) }
        runCatching { dayTicker.removeCallbacks(placeTick) }
        runCatching { dayTicker.removeCallbacks(studyTick) }
        runCatching { dayTicker.removeCallbacks(tasksTick) }
        if (deviceWatchesOn) runCatching { unregisterReceiver(deviceWatchReceiver) }
        onStateChanged?.invoke()
        if (BuildConfig.DEBUG) runCatching { unregisterReceiver(debug) }
        if (::agent.isInitialized) {
            if (sessionOn) {
                prefs.resumeUntil = System.currentTimeMillis() + RESUME_WINDOW_MS
                Toast.makeText(
                    applicationContext,
                    Strings.of(applicationContext, prefs).getString(R.string.toast_paused_in_settings),
                    Toast.LENGTH_SHORT
                ).show()
            }
            val wasWanted = ::prefs.isInitialized && prefs.sessionWanted
            endSession("service destroyed"); agent.shutdown(); voice.release(); wake.release()
            // The settings card is gone, so the one place the user learns the service stopped is a notice.
            if (wasWanted) runCatching {
                ResultNotifier.show(this, "دليل", Strings.of(this, prefs).getString(R.string.service_stopped_notice))
            }
        }
        scope.cancel()
        super.onDestroy()
    }

    /**
     * Starts a Dalil session.
     * In SMART mode (default), mic starts OFF unless [listenNow]=true (e.g. triggered by Assistant/Widget)!
     * When [projectionIntent] is provided, upgrades the foreground service with `mediaProjection` so
     * Skydive gets 30 FPS hardware WebRTC video and all other providers get ~5 ms GPU screenshots.
     */
    fun startSession(listenNow: Boolean = false, projectionIntent: Intent? = null) {
        lastActivityAt = SystemClock.uptimeMillis()
        startHealthCheck()
        // A request paused before the app was closed is still the one to continue.
        runCatching { agent.restorePausedRequest() }
        if (!prefs.hasActiveCredentials || (prefs.provider == "skydive" && projectionIntent == null &&
            pendingProjectionIntent == null && !prefs.screenshotConsent)) {
            if (sessionOn) endSession("sharing permission needed")
            val intent = Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            startActivity(intent)
            return
        }
        if (projectionIntent != null) {
            pendingProjectionIntent = projectionIntent
        }
        val withProjection = pendingProjectionIntent != null || projectionStream.isActive
        if (!sessionOn) {
            sessionId++
            sessionOn = true
            prefs.sessionWanted = true
            lastFault = null
            onStateChanged?.invoke()
            overlay.show()
            if (!screenOffRegistered) {
                runCatching {
                    registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF), Context.RECEIVER_NOT_EXPORTED)
                    runCatching { registerReceiver(screenOnReceiver, IntentFilter(Intent.ACTION_SCREEN_ON), Context.RECEIVER_NOT_EXPORTED) }
                    screenOffRegistered = true
                }
            }
            val vsIntent = Intent(this, VoiceService::class.java)
                .putExtra(VoiceService.EXTRA_WITH_PROJECTION, withProjection)
            runCatching { startForegroundService(vsIntent) }
                .onFailure { L.w(TAG, "foreground service failed: ${it.message}") }
            agent.warm()
            apps.preload()
            TileService.requestListeningState(this, ComponentName(this, StartTile::class.java))
            L.i(TAG, "session started (provider=${prefs.provider}, micMode=${prefs.micMode}, projection=$withProjection)")
        } else if (projectionIntent != null) {
            val vsIntent = Intent(this, VoiceService::class.java)
                .putExtra(VoiceService.EXTRA_WITH_PROJECTION, true)
            runCatching { startForegroundService(vsIntent) }
        }
        // For non-Skydive providers, start the shared 30 FPS MediaProjection ImageReader stream if granted.
        if (prefs.provider != "skydive" && pendingProjectionIntent != null && !projectionStream.isActive) {
            val grant = pendingProjectionIntent
            pendingProjectionIntent = null
            if (grant != null) {
                val (w, h) = screen.size()
                val dpi = resources.displayMetrics.densityDpi
                val id = sessionId
                scope.launch {
                    val ready = VoiceService.awaitProjectionReady()
                    if (!sessionOn || sessionId != id || projectionStream.isActive) return@launch
                    val started = ready && projectionStream.start(grant, w, h, dpi) {
                        scope.launch {
                            if (sessionId == id && sessionOn) endSession("screen sharing stopped")
                        }
                    }
                    if (!started) endSession("screen sharing failed")
                }
            }
        }
        if ((prefs.provider == "skydive" && prefs.skydiveSignedIn) ||
            (prefs.provider == "gemini_live" && !prefs.geminiKey.isNullOrBlank()) ||
            (prefs.provider == "openai_realtime" && !prefs.openaiKey.isNullOrBlank())) {
            if (agent.startLiveIfSelected()) {
                if (listenNow) agent.liveClient?.setMicActive(true)
                else if (prefs.micMode == "wake") armWakeIfEnabled()
                return
            }
        }
        when {
            prefs.micMode == "live" -> {
                stopWake()
                voice.start(oneShot = false)
                overlay.state(AgentState.LISTENING)
            }
            prefs.micMode == "type" -> {
                stopWake()
                voice.stop()
                overlay.state(AgentState.IDLE)
                if (listenNow) overlay.showCommandBar()
            }
            listenNow -> {
                stopWake()
                voice.start(oneShot = true)
                overlay.state(AgentState.LISTENING)
            }
            prefs.micMode == "wake" -> {
                voice.stop()
                armWakeIfEnabled()
            }
            else -> {
                stopWake()
                voice.stop()
                overlay.state(AgentState.IDLE)
            }
        }
    }

    /** Call after the provider, the Live model, or the microphone mode changes. It restarts the listening setup. */
    fun applySettings() {
        if (!sessionOn) return
        if (prefs.provider == "skydive" && projectionStream.isActive) {
            projectionStream.stop()
        }
        agent.stopLive()
        voice.stop()
        stopWake()
        agent.warm()
        startSession(listenNow = false)
        L.i(TAG, "settings applied (provider=${prefs.provider}, micMode=${prefs.micMode}, live model=${prefs.geminiLiveModel})")
    }

    /** Arms the offline «دليل» model when micMode == "wake" and the microphone is otherwise idle. */
    fun armWakeIfEnabled() {
        if (!sessionOn || prefs.micMode != "wake" || agent.busy || agent.waiting || memory.isRecording || voice.listening) return
        if (agent.liveClient?.micStreaming == true) return
        // Never arm the wake model while Dalil is talking: it would hear the speaker and fire on itself.
        if (voice.tts.speaking) return
        wake.start()
        overlay.state(AgentState.WAKE)
    }

    private fun stopWake() {
        wake.stop()
    }

    /**
     * Every few seconds, look at the session and repair a state that has stopped moving. A stuck turn,
     * a voice that never finishes or a microphone left open all end here instead of needing a restart.
     */
    /** Every minute: is the session the user asked for still running? If not, start it again. */
    private fun startResumeWatch() {
        resumeJob?.cancel()
        resumeJob = scope.launch {
            while (coroutineContext.isActive) {
                kotlinx.coroutines.delay(60_000)
                resumeIfWanted("watchdog")
            }
        }
    }

    private fun startHealthCheck() {
        healthJob?.cancel()
        healthJob = scope.launch {
            while (coroutineContext.isActive) {
                kotlinx.coroutines.delay(5_000)
                if (!sessionOn) continue
                val snapshot = SessionHealth.Snapshot(
                    busy = agent.busy || agent.waiting,
                    listening = voice.listening,
                    speaking = voice.tts.speaking,
                    msSinceActivity = SystemClock.uptimeMillis() - lastActivityAt,
                )
                // Live and smart modes keep the microphone open; anything else decides for itself.
                val wantsListening = sessionOn && !agent.waiting && (
                    prefs.micMode == "live" ||
                        (prefs.micMode == "smart" && prefs.followUpSeconds > 0)
                    )
                // The wake listener is a capability of the session, not a one-shot: if the microphone
                // closed and nothing re-armed it, this brings «دليل» back within five seconds.
                if (prefs.micMode == "wake" && !voice.listening && !agent.busy && !agent.waiting && !voice.tts.speaking && !wake.active) {
                    armWakeIfEnabled()
                }
                when (SessionHealth.actionFor(snapshot, wantsListening)) {
                    SessionHealth.Action.NONE -> {}
                    SessionHealth.Action.STOP_TTS -> {
                        L.w(TAG, "health: stopping a voice that would not finish (${SessionHealth.describe(snapshot)})")
                        voice.quiet(); lastActivityAt = SystemClock.uptimeMillis()
                    }
                    SessionHealth.Action.CLEAR_BUSY -> {
                        L.w(TAG, "health: clearing a stuck task (${SessionHealth.describe(snapshot)})")
                        agent.stopTask(spoken = false)
                        overlay.agentText(getString(R.string.task_stalled), 6000)
                        lastActivityAt = SystemClock.uptimeMillis()
                    }
                    SessionHealth.Action.RESET_VOICE -> {
                        L.w(TAG, "health: resetting the microphone (${SessionHealth.describe(snapshot)})")
                        voice.stop()
                        if (prefs.micMode == "live") voice.start(oneShot = false) else armWakeIfEnabled()
                        lastActivityAt = SystemClock.uptimeMillis()
                    }
                    SessionHealth.Action.RESUME_LISTENING -> {
                        // The microphone closed itself and nothing brought it back. This is the silence the
                        // user used to fix by saying «دليل» again.
                        L.w(TAG, "health: the microphone had gone quiet; opening it again (${SessionHealth.describe(snapshot)})")
                        if (agent.liveClient != null) {
                            agent.liveClient?.setMicActive(true)
                        } else if (prefs.micMode == "live") {
                            voice.start(oneShot = false)
                        } else {
                            voice.start(oneShot = true, followUpMs = prefs.followUpSeconds * 1000L)
                        }
                        overlay.state(AgentState.LISTENING)
                        lastActivityAt = SystemClock.uptimeMillis()
                    }
                }
            }
        }
    }

    /**
     * Brings the session back when the phone took it away.
     *
     * Samsung kills background work aggressively; the accessibility service itself is restarted by the
     * system, so the moment it reconnects is the right moment to reopen the session the user asked for.
     */
    private fun resumeIfWanted(where: String) {
        if (!::prefs.isInitialized) return
        if (sessionOn || !prefs.sessionWanted) return
        if (!prefs.hasActiveCredentials) return
        val hasMic = checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasMic && prefs.micMode != "type") {
            L.w(TAG, "$where: session wanted but the microphone permission is missing")
            return
        }
        L.i(TAG, "$where: bringing the session back by itself")
        runCatching { startSession(listenNow = true) }
            .onFailure { L.w(TAG, "$where: could not start the session: ${it.message}") }
    }

    /** Called by [BootReceiver]: the phone restarted, so a session the user wanted comes back. */
    fun resumeAfterBoot() = resumeIfWanted("boot")

    private fun onWakeWordDetected(report: WakeReport) {
        // Every activation is written with its confidence and loudness: the report turns those into numbers.
        if (::ledger.isInitialized) {
            ledger.add(
                LogEntry(
                    System.currentTimeMillis(),
                    "wake",
                    "${report.source} · ثقة ${"%.2f".format(report.confidence)} · مستوى ${report.rms.toInt()}",
                    true,
                )
            )
        }
        if (!sessionOn) {
            // The session was closed while the microphone was shut: «دليل» brings it back, by the same rule.
            if (prefs.sessionWanted || prefs.micMode == "wake") {
                startSession()
                return
            }
            if (::ledger.isInitialized) {
                ledger.add(LogEntry(System.currentTimeMillis(), "wake", "${report.source} ignored: الجلسة مقفولة", false))
            }
            return
        }
        if (agent.busy || agent.waiting) {
            if (::ledger.isInitialized) {
                ledger.add(LogEntry(System.currentTimeMillis(), "wake", "${report.source} ignored: مشغول", false))
            }
            armWakeIfEnabled()
            return
        }
        // The wake model must not be listening while the cue plays, or it hears the speaker as a new wake.
        stopWake()
        // No spoken reply at all: a short chime, then the microphone. «موجود» is gone.
        WakeChime.play { scope.launch { startListeningAfterWake() } }
    }

    /** Opens the microphone for the command after the «موجود» reply has finished. */
    private fun startListeningAfterWake(attempt: Int = 0) {
        if (!sessionOn || agent.busy || agent.waiting) return
        // The reply has to be over in the air, not just queued: opening the microphone on the completion
        // callback alone let it hear «موجود» itself and answer its own voice.
        if (voice.tts.speaking && attempt < 25) {
            scope.launch {
                delay(120)
                startListeningAfterWake(attempt + 1)
            }
            return
        }
        if (agent.liveClient != null) {
            agent.liveClient?.setMicActive(true)
            overlay.state(AgentState.LISTENING)
        } else {
            voice.start(oneShot = true)
            overlay.state(AgentState.LISTENING)
        }
    }

    fun startRecordingMacro(name: String) {
        if (!sessionOn) startSession(listenNow = false)
        stopWake()
        voice.stop()
        memory.startRecording(name)
        overlay.state(AgentState.RECORDING)
        overlay.detail(name.take(16))
        overlay.agentText(
            Strings.of(this, prefs).getString(R.string.macro_recording_fmt, name),
            3500
        )
    }

    fun endSession(reason: String = "unknown", notice: String? = null) {
        if (reason != "service destroyed") prefs.resumeUntil = 0
        // Only a deliberate stop clears the wish; the system taking the service away must not.
        if (reason != "service destroyed") prefs.sessionWanted = false
        if (!sessionOn) return
        healthJob?.cancel()
        sessionOn = false
        onStateChanged?.invoke()
        if (screenOffRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            runCatching { unregisterReceiver(screenOnReceiver) }
            screenOffRegistered = false
        }
        editorBinding = null
        pendingProjectionIntent = null
        projectionStream.stop()
        memory.stopRecording(save = false)
        agent.stopLive()
        agent.stopTask(spoken = false)
        stopWake()
        voice.stop()
        val showPill = reason == "screen locked" || reason.contains("timed out", ignoreCase = true)
        if (notice != null) {
            overlay.showEndPill(notice, 7_000L)
        } else if (showPill) {
            overlay.showEndPill(reason)
        } else {
            overlay.hide()
        }
        stopService(Intent(this, VoiceService::class.java))
        TileService.requestListeningState(this, ComponentName(this, StartTile::class.java))
        L.i(TAG, "session ended ($reason)")
    }

    suspend fun awaitIdle(quietMs: Long = 220, maxMs: Long = 1500) {
        val start = SystemClock.uptimeMillis()
        delay(60)
        while (SystemClock.uptimeMillis() - start < maxMs) {
            // Count the quiet time from the action, not from an old event: an old event made this
            // return after 60 ms, before the new screen showed.
            if (SystemClock.uptimeMillis() - maxOf(lastEventAt, start) >= quietMs) return
            delay(35)
        }
    }

    // Voice.Listener
    override fun onSpeechStart() = agent.onSpeechStart()
    override fun onSpeech(text: String, final: Boolean, nearField: Boolean) = agent.onSpeech(text, final, nearField)
    /** The home screen's mark listens to the same microphone the overlay's bars do. */
    var onLevel: ((Float) -> Unit)? = null

    /** The state the floating bar shows, so the home screen can draw the same one. */
    val uiState: AgentState get() = overlay.state

    override fun onLevel(rms: Float) {
        overlay.level(rms)
        onLevel?.invoke(rms)
    }
    override fun onSpeechEnd() { if (overlay.state == AgentState.HEARING) overlay.state(AgentState.FINISHING) }
    override fun onListening(on: Boolean, followUp: Boolean) {
        if (!sessionOn || agent.busy || agent.waiting || memory.isRecording) return
        if (on) {
            overlay.state(if (followUp) AgentState.FOLLOW_UP else AgentState.LISTENING)
        } else if (prefs.micMode == "wake") {
            armWakeIfEnabled()
        } else {
            overlay.state(AgentState.IDLE)
        }
    }
    override fun onVoiceProblem(message: String) { overlay.agentText(message, 7000) }

    private val debug = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val relisten = intent.hasExtra("provider") || intent.hasExtra("mic_mode") || intent.hasExtra("live_model") || intent.hasExtra("openai_realtime_model") || intent.hasExtra("language_mode") || intent.hasExtra("app_language")
            intent.getStringExtra("app_language")?.let { prefs.appLanguage = it }
            intent.getStringExtra("provider")?.let { prefs.provider = it }
            intent.getStringExtra("mic_mode")?.let { prefs.micMode = it }
            intent.getStringExtra("language_mode")?.let { prefs.languageMode = it }
            intent.getStringExtra("live_model")?.let { prefs.geminiLiveModel = it }
            intent.getStringExtra("openai_realtime_model")?.let { prefs.openaiRealtimeModel = it }
            intent.getStringExtra("chatgpt_effort")?.let { prefs.setChatGptEffort(prefs.chatGptModel, it) }
            intent.getStringExtra("while_busy")?.let { prefs.whileBusy = it }
            intent.getStringExtra("live_mic")?.let { prefs.liveMicSource = it }
            intent.getStringExtra("tts_mode")?.let { prefs.ttsMode = it }
            intent.getStringExtra("model")?.let {
                when (prefs.provider) {
                    "deepseek" -> prefs.deepseekModel = it
                    "chatgpt" -> prefs.chatGptModel = it
                    "gemini_flash" -> prefs.geminiFlashModel = it
                    "gemini_live" -> prefs.geminiLiveModel = it
                    "openai_realtime" -> prefs.openaiRealtimeModel = it
                    else -> prefs.claudeModel = it
                }
            }
            intent.getStringExtra("bridge")?.let { prefs.bridgeUrl = it }
            intent.getStringExtra("deepseek_key")?.let { prefs.deepseekKey = it; L.i(TAG, "DeepSeek key saved") }
            intent.getStringExtra("gemini_key")?.let { prefs.geminiKey = it; L.i(TAG, "Gemini key saved") }
            intent.getStringExtra("openai_key")?.let { prefs.openaiKey = it; L.i(TAG, "OpenAI key saved") }
            intent.getStringExtra("languages")?.let { prefs.languages = it }
            intent.getStringExtra("stt")?.let { prefs.sttEngine = it }
            intent.getStringExtra("stt_model")?.let { prefs.sttModel = it }
            intent.getStringExtra("pause_ms")?.toIntOrNull()?.let { prefs.pauseMs = it }
            intent.getStringExtra("effort")?.let { prefs.claudeEffort = it }
            intent.getStringExtra("screenshots")?.let { prefs.screenshots = it }
            if (intent.hasExtra("speak")) prefs.speakReplies = intent.getBooleanExtra("speak", false)
            if (intent.hasExtra("yolo_mode")) prefs.yoloMode = intent.getBooleanExtra("yolo_mode", false)
            if (relisten || intent.hasExtra("yolo_mode")) applySettings()
            when (intent.getStringExtra("session")) {
                "start" -> startSession(listenNow = false)
                "listen" -> startSession(listenNow = true)
                "end" -> endSession("debug", intent.getStringExtra("notice"))
            }
            // Runs one device command, such as: key "backspace". It needs no AI account.
            intent.getStringExtra("cmd")?.let { line ->
                scope.launch {
                    val cmd = Grammar.parse(line)
                    val result = cmd?.let { executor.run(it, screen.tree(forceFresh = true)) }
                    L.i(TAG, "cmd [$line] -> ${result?.let { "${it.ok}: ${it.note}" } ?: "not a command"}")
                }
            }
            // Takes two pictures in a row, because old Android versions limit how often that works.
            if (intent.getBooleanExtra("shots", false)) scope.launch {
                repeat(2) {
                    val t0 = SystemClock.uptimeMillis()
                    val image = screen.captureClean()
                    L.i(TAG, "shot ${it + 1}: ${image?.length ?: 0} chars in ${SystemClock.uptimeMillis() - t0} ms")
                }
            }
            if (intent.getBooleanExtra("dump", false)) scope.launch {
                val t0 = SystemClock.uptimeMillis()
                val obs = screen.tree()
                L.i(TAG, "tree in ${SystemClock.uptimeMillis() - t0} ms, app ${obs.app} (${obs.pkg})\n${obs.describe()}")
            }
            intent.getStringExtra("partial")?.let { agent.onSpeech(it, false, true) }
            intent.getStringExtra("say")?.let { agent.onSpeech(it, true, true) }
            intent.getStringExtra("task")?.let { if (!sessionOn) startSession(listenNow = false); agent.handle(it) }
            if (intent.getBooleanExtra("stop", false)) agent.stopTask(spoken = false)
            // Speech-to-text test without a voice. "stt_pcm" logs the text only. "stt_pcm_run" also runs the request.
            intent.getStringExtra("stt_pcm")?.let { path -> stopWake(); voice.testPcm(java.io.File(path), dry = true) }
            intent.getStringExtra("stt_pcm_next")?.let { path -> voice.testPcmNext(java.io.File(path)) }
            intent.getStringExtra("stt_pcm_run")?.let { path ->
                if (!sessionOn) startSession(listenNow = false)
                stopWake()
                voice.testPcm(java.io.File(path), dry = false)
            }
        }
    }

    companion object {
        const val TAG = "Dalil"
        const val DEBUG_ACTION = "com.youssefhossam.dalil.DEBUG"
        const val RESUME_WINDOW_MS = 15 * 60_000L
        const val DAY_TICK_MS = 30 * 60_000L
        const val PLACE_TICK_MS = 5 * 60_000L
        const val STUDY_TICK_MS = 60_000L
        const val TASKS_TICK_MS = 60_000L
        @Volatile var instance: AgentService? = null
        @Volatile var onStateChanged: (() -> Unit)? = null
        @Volatile var lastFault: SessionFault? = null

        fun recordFault(provider: String, message: String) {
            lastFault = SessionFault.classify(provider, message)
            onStateChanged?.invoke()
        }

        fun clearFault() {
            if (lastFault != null) {
                lastFault = null
                onStateChanged?.invoke()
            }
        }
    }
}
