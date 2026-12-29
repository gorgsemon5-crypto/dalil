package com.youssefhossam.dalil

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Region
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.EditorInfo
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.roundToInt

class Outcome(val ok: Boolean, val note: String)

/**
 * Turns device commands into Android input with:
 * - Android 13+ AccessibilityInputConnection (commitText, IME_ACTION_SEARCH/GO/NEXT, key chords), NodeKeys below 13
 * - Region-aware safe swipe routing (avoids keyboard, overlays, SeekBars)
 * - Continuous drag gestures & pre-dispatch target recheck
 * - Compound "open App -> tap/point Label" verified locally without a 2nd LLM turn
 * - Direct Android Intent Teleportation
 */
class Executor(private val svc: AgentService) {
    private var lastGestureEnd = 0L
    /** The field that Dalil changed last and its earlier text, for undo on Android 11 and 12. */
    private var lastEdit: Pair<AccessibilityNodeInfo, FieldText>? = null
    /** Where Dalil left the caret, for the rich web editors that always report it at the start. */
    private var lastCaret: Pair<AccessibilityNodeInfo, FieldText>? = null

    fun isPasswordInput(type: Int, vararg fieldCues: CharSequence?): Boolean =
        EditorSecurity.isSensitiveInputType(type, *fieldCues)

    suspend fun run(cmd: Cmd, obs: Observation, allowSensitive: Boolean = false): Outcome = when (cmd.verb) {
        "tap", "long", "double" -> pointer(cmd, obs)
        "drag" -> drag(cmd, obs)
        "swipe" -> {
            val n = cmd.nums
            val ok = swipe(obs.pxX(n[0]), obs.pxY(n[1]), obs.pxX(n[2]), obs.pxY(n[3]), (n.getOrNull(4) ?: 320).toLong().coerceIn(80, 3000))
            Outcome(ok, if (ok) "swiped" else "swipe failed")
        }
        "stroke" -> drawStroke(cmd, obs)
        "circle" -> drawCircle(cmd, obs)
        // The paper is the only way Dalil draws for the user, and the live voice providers hand every verb
        // they do not handle inline to this executor. Without these branches a drawing turn dies on its
        // first line as "unknown command" and nothing ever reaches the screen.
        "paper" -> if (svc.overlay.startPaper()) {
            Outcome(true, "blank paper is open on screen. Send paper add lines next.")
        } else {
            Outcome(false, "the paper could not open on this screen; say so instead of drawing")
        }
        "paper_add" -> if (svc.overlay.paperStroke(cmd.nums)) {
            Outcome(true, "stroke added (${(cmd.nums.size - 2) / 2} points)")
        } else {
            Outcome(false, "paper add rejected: send paper first, then at least two points in 0..1000")
        }
        "paper_end" -> {
            svc.overlay.finishPaper()
            Outcome(true, "drawing finished and kept in Dalil")
        }
        "paper_save" -> {
            svc.overlay.saveDrawingToGallery()
            Outcome(true, "drawing saved to the gallery")
        }
        // The older spelling carries a pen width first; the sheet picks its own pen, so drop it.
        "draw" -> if (cmd.nums.size < 5) {
            Outcome(false, "draw needs a width and at least two points")
        } else {
            drawStroke(cmd.copy(nums = cmd.nums.drop(1)), obs)
        }
        "guide" -> guide(cmd, obs)
        "read_notifs" -> Outcome(
            true,
            "Recent notifications:\n" + if (svc.prefs.phoneBrainEnabled) PhoneBrain.formatNotifications(12)
            else "(Phone Brain is off in Dalil settings)",
        )
        "brief" -> Outcome(true, svc.dailyBrief())
        "torch" -> {
            val ok = Torch.handle(svc, (cmd.word ?: cmd.text).orEmpty())
            Outcome(ok, if (ok) "torch ${if (Torch.isOn()) "on" else "off"}" else Torch.problem())
        }
        "read_clip" -> Outcome(
            true,
            "Clipboard:\n" + if (svc.prefs.phoneBrainEnabled) PhoneBrain.readClipboard(svc)
            else "(Phone Brain is off in Dalil settings)",
        )
        "wait" -> {
            delay((cmd.nums.firstOrNull() ?: 0).toLong().coerceIn(0, 3000))
            Outcome(true, "waited")
        }
        // The agent loop answers these itself. Reaching the executor means a live path sent one, and the
        // honest answer is that there is nothing to run, not that the command was unknown.
        "remember", "recall", "forget" -> longMemory(cmd)
        "media" -> MediaKeys(svc).run(cmd)
        "notif_list" -> Outcome(true, NotifReply(svc).describe())
        "notif_reply" -> NotifReply(svc).reply(cmd.text.orEmpty()).also { out ->
            // The user approved these words: they are the best sample of how they write.
            if (out.ok && svc.prefs.styleMemory) runCatching { svc.styleStore.record(cmd.text.orEmpty()) }
        }
        "contact" -> Outcome(true, Contacts(svc).describe(cmd.text.orEmpty()))
        "where" -> Place(svc).here()
        "devices" -> Devices(svc).describe()
        "tasks" -> Outcome(true, StandingGoal.describe(svc.standingTasks.all(), System.currentTimeMillis()))
        "task" -> {
            val words = (cmd.word ?: cmd.text ?: "").trim()
            if (words.isEmpty() || words == "list") {
                Outcome(true, StandingGoal.describe(svc.standingTasks.all(), System.currentTimeMillis()))
            } else {
                val stopped = runCatching { svc.standingTasks.stop(words) }.getOrNull()
                if (stopped == null) Outcome(false, "no standing task matches «$words»")
                else Outcome(true, "stopped: ${stopped.goal.take(80)}")
            }
        }
        "photo" -> photo()
        "transcribe" -> transcribe(cmd.text.orEmpty())
        "wake" -> ScreenWake(svc).on()
        "lock" -> ScreenWake(svc).off()
        "audio" -> Devices(svc).route(cmd.word ?: cmd.text ?: "")
        "bluetooth" -> Devices(svc).bluetoothPanel(cmd.word ?: cmd.text ?: "")
        "answer", "ask", "confirm", "done", "note", "look", "ignore", "play",
        -> Outcome(true, "nothing to execute for ${cmd.verb}; carry on with the next line")
        "scroll" -> scroll(cmd, obs)
        "scroll_until" -> scrollUntil(cmd.text ?: "", cmd.word ?: "down", obs)
        "wait_for" -> waitFor(cmd.text ?: "", (cmd.nums.firstOrNull() ?: 6000).toLong().coerceIn(500, 10_000))
        "type", "replace", "type_enter" -> type(cmd, obs, allowSensitive = allowSensitive)
        "search" -> inAppSearch(cmd.text ?: "", obs)
        "appsearch" -> appSearch(cmd.text ?: "", cmd.word ?: "")
        "key" -> sendKey(cmd.text ?: cmd.word ?: "")
        "enter" -> enter()
        "hide_keyboard" -> hideKeyboard(obs)
        "back" -> global(AccessibilityService.GLOBAL_ACTION_BACK, "went back")
        "home" -> global(AccessibilityService.GLOBAL_ACTION_HOME, "went home")
        "recents" -> global(AccessibilityService.GLOBAL_ACTION_RECENTS, "opened recent apps")
        "notifications" -> global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, "opened notifications")
        "quicksettings" -> global(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, "opened quick settings")
        "screenshot" -> takeSystemScreenshot()
        "open" -> open(cmd.text ?: "", cmd.word)
        "settings" -> Teleport.openSettings(svc, cmd.text ?: cmd.word ?: "")
        "default" -> Teleport.openDefaultApp(svc, cmd.text ?: cmd.word ?: "")
        "maps" -> Teleport.mapsSearch(svc, cmd.text ?: "", navigate = false)
        "navigate" -> Teleport.mapsSearch(svc, cmd.text ?: "", navigate = true)
        "yt" -> Teleport.youtubeSearch(svc, cmd.text ?: "")
        "playstore" -> Teleport.playStoreSearch(svc, cmd.text ?: "")
        "websearch" -> Teleport.webSearch(svc, cmd.text ?: "")
        "whatsapp" -> whatsapp(cmd.text ?: "", cmd.word ?: "")
        "sms" -> withNumber(cmd.text.orEmpty()) { n -> Teleport.smsDraft(svc, n, cmd.word ?: "") }
        "mail" -> Teleport.emailDraft(svc, cmd.text ?: "", cmd.word ?: "", cmd.extra ?: "")
        "call" -> withNumber(cmd.text.orEmpty()) { n -> Teleport.dialNumber(svc, n) }
        "set_clip" -> setClipboard(cmd.text ?: "")
        "volume" -> Teleport.adjustVolume(svc, cmd.text ?: cmd.word ?: "")
        "device_info" -> Outcome(true, LocalTools.deviceSummary(svc, obs.app))
        "list_apps" -> Outcome(true, svc.apps.formatListResponse(cmd.text.orEmpty(), limit = 25))
        "timer" -> Teleport.setTimer(svc, cmd.nums.firstOrNull() ?: 60, cmd.text)
        "alarm" -> Teleport.setAlarm(svc, cmd.nums.getOrNull(0) ?: 7, cmd.nums.getOrNull(1) ?: 0, cmd.text)
        "url" -> runCatching {
            svc.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(cmd.text)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Outcome(true, "opened link")
        }.getOrElse { Outcome(false, "could not open the link") }
        else -> {
            // A verb the grammar teaches but this executor never learned stops the model's whole batch
            // here, so it is worth a log line rather than a quiet "unknown".
            L.w(AgentService.TAG, "executor has no branch for verb '${cmd.verb}': ${cmd.raw}")
            Outcome(false, "unknown command")
        }
    }

    /** Screen point for a command: element #N, 0-1000 grid point, or named label ("Search", "Send"). */
    fun target(cmd: Cmd, obs: Observation): Pair<Float, Float>? {
        cmd.ref?.let { id ->
            val e = obs.element(id) ?: return null
            return e.bounds.exactCenterX() to e.bounds.exactCenterY()
        }
        if (cmd.nums.size >= 2) return obs.pxX(cmd.nums[0]) to obs.pxY(cmd.nums[1])
        cmd.text?.takeIf { it.isNotBlank() }?.let { label ->
            val e = findElementByLabel(label, obs) ?: return null
            return e.bounds.exactCenterX() to e.bounds.exactCenterY()
        }
        return null
    }

    private fun findElementByLabel(query: String, obs: Observation): Element? = obs.findByLabel(query)

    private fun refreshPoint(cmd: Cmd, obs: Observation): Pair<Float, Float>? {
        if (svc.windowSerial != obs.windowSerial || svc.screen.activeWindowId() != obs.windowId) return null
        if (cmd.ref == null && cmd.nums.size == 2) {
            if (cmd.nums.any { it !in 0..1000 }) return null
            return obs.pxX(cmd.nums[0]) to obs.pxY(cmd.nums[1])
        }
        val el = (if (cmd.ref != null) obs.element(cmd.ref) else obs.findByLabel(cmd.text.orEmpty())) ?: return null
        if (cmd.text != null && !el.label.trim().equals(cmd.text.trim(), true)) return null
        if (!el.node.refresh() || !el.node.isEnabled || !el.node.isVisibleToUser) return null
        val bounds = Rect().also(el.node::getBoundsInScreen)
        if (bounds.isEmpty || !bounds.intersect(0, 0, obs.width, obs.height) || bounds != el.bounds) return null
        if (!svc.screen.stillMatches(el)) return null
        return bounds.exactCenterX() to bounds.exactCenterY()
    }

    /**
     * The long memory: the assistant's own notes about the user, kept between sessions. It is off in
     * Settings until they turn it on, so nothing is remembered without them asking for it.
     */
    private fun longMemory(cmd: Cmd): Outcome {
        if (!svc.prefs.longMemory) return Outcome(false, "long memory is off in Dalil settings")
        val store = LongMemory.of(svc)
        val text = cmd.text?.trim().orEmpty()
        return when (cmd.verb) {
            "remember" -> when {
                text.isEmpty() -> Outcome(false, "remember needs a fact in quotes")
                store.remember(text) -> Outcome(true, "remembered: $text")
                else -> Outcome(true, "already known: $text")
            }
            "forget" -> {
                val n = store.forget(text)
                Outcome(n > 0, if (n > 0) "forgot $n fact(s)" else "nothing matched \"$text\"")
            }
            else -> {
                val facts = store.all()
                if (facts.isEmpty()) Outcome(true, "long memory is empty")
                else Outcome(true, "What Dalil remembers:\n" + facts.joinToString("\n") { "- ${it.text}" })
            }
        }
    }

    private suspend fun pointer(cmd: Cmd, obs: Observation): Outcome {
        if (obs.sensitiveSystemDialog) return Outcome(false, "blocked over system permission/install dialog")
        if (!svc.isDeviceInteractiveAndUnlocked()) return Outcome(false, "screen is locked or off")
        val (x, y) = refreshPoint(cmd, obs) ?: return Outcome(false, "target missing, ambiguous, disabled or changed. Inspect the latest screen.")
        // Zero-delay tap dispatch (Joyride pattern): cursor animates in parallel instead of stalling 60ms before every tap.
        svc.overlay.cursorTo(x, y, press = true)
        val gap = MIN_TAP_GAP_MS - (SystemClock.uptimeMillis() - lastGestureEnd)
        if (gap > 0) {
            delay(gap)
            if (refreshPoint(cmd, obs) != (x to y)) return Outcome(false, "target changed before gesture")
        }
        val ok = when (cmd.verb) {
            "long" -> stroke(x, y, x, y, 600)
            "double" -> doubleTap(x, y)
            else -> stroke(x, y, x, y, 45)
        }
        if (ok) svc.overlay.ripple(x, y)
        return Outcome(ok, if (ok) "${cmd.verb} done" else "${cmd.verb} failed")
    }

    /** Opens the default launcher's App Drawer directly via `Intent.ACTION_ALL_APPS` (Joyride spotlight pattern). */
    fun openAppDrawer(): Boolean = runCatching {
        val home = svc.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
        val pkg = home?.activityInfo?.packageName ?: return false
        svc.startActivity(Intent(Intent.ACTION_ALL_APPS).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    private suspend fun drag(cmd: Cmd, obs: Observation): Outcome {
        val (x1, y1, x2, y2) = if (cmd.ref != null && cmd.ref2 != null) {
            val a = obs.element(cmd.ref) ?: return Outcome(false, "element #${cmd.ref} not found")
            val b = obs.element(cmd.ref2) ?: return Outcome(false, "element #${cmd.ref2} not found")
            floatArrayOf(a.bounds.exactCenterX(), a.bounds.exactCenterY(), b.bounds.exactCenterX(), b.bounds.exactCenterY())
        } else if (cmd.nums.size >= 4) {
            floatArrayOf(obs.pxX(cmd.nums[0]), obs.pxY(cmd.nums[1]), obs.pxX(cmd.nums[2]), obs.pxY(cmd.nums[3]))
        } else return Outcome(false, "drag needs two targets or 4 coordinates")

        svc.overlay.cursorTo(x1, y1, press = true)
        delay(60)
        // Use Android's two-phase hold-then-slide gesture (like Joyride's continued stroke) so drag-and-drop engages reliably.
        val hold = GestureDescription.StrokeDescription(Path().apply { moveTo(x1, y1) }, 0, 260, true)
        val okHold = dispatch(GestureDescription.Builder().addStroke(hold).build(), 260, x1, y1)
        if (!okHold) return Outcome(false, "drag hold failed")
        svc.overlay.cursorTo(x2, y2, press = false)
        val move = hold.continueStroke(Path().apply { moveTo(x1, y1); lineTo(x2, y2) }, 0, 380, false)
        val okMove = dispatch(GestureDescription.Builder().addStroke(move).build(), 380, x2, y2)
        return Outcome(okMove, if (okMove) "dragged" else "drag failed")
    }

    private fun clickable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var n: AccessibilityNodeInfo? = node
        var depth = 0
        while (n != null && depth < 8) {
            if (n.isClickable) return n
            n = n.parent; depth++
        }
        return null
    }

    /** Region-aware safe scroll (subtracts keyboard, higher system layers, and SeekBars like Freedive's AgentGesture). */
    private suspend fun scroll(cmd: Cmd, obs: Observation): Outcome {
        val baseArea: Rect = cmd.ref?.let { obs.element(it)?.bounds }
            ?: obs.elements.filter { it.scrollable }.maxByOrNull { it.bounds.width().toLong() * it.bounds.height() }?.bounds
            ?: Rect(0, obs.height / 5, obs.width, obs.height * 4 / 5)

        val safe = Region(baseArea)
        // Subtract keyboard & system overlays above the app window.
        runCatching {
            val wins = svc.windows
            val appLayer = wins.firstOrNull { it.id == obs.windowId }?.layer ?: 0
            for (w in wins) {
                if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD ||
                    (w.id != obs.windowId && w.layer > appLayer && w.root?.packageName != svc.packageName)) {
                    val r = Rect().also(w::getBoundsInScreen)
                    safe.op(r, Region.Op.DIFFERENCE)
                }
            }
        }
        val area = safe.bounds.takeIf { !it.isEmpty && it.width() > 60 && it.height() > 100 } ?: baseArea
        val cx = area.exactCenterX(); val cy = area.exactCenterY()
        val dy = area.height() * 0.34f; val dx = area.width() * 0.34f
        val ok = when (cmd.word) {
            "up" -> swipe(cx, cy - dy, cx, cy + dy, 300)
            "left" -> swipe(cx - dx, cy, cx + dx, cy, 300)
            "right" -> swipe(cx + dx, cy, cx - dx, cy, 300)
            else -> swipe(cx, cy + dy, cx, cy - dy, 300)
        }
        return Outcome(ok, if (ok) "scrolled ${cmd.word}" else "scroll failed")
    }

    /**
     * Hybrid text entry:
     * 1. Focuses target field (waiting up to 900ms after a prior tap).
     * 2. Uses Android 13+ AccessibilityInputConnection.commitText when available (works in WebViews/Flutter/Compose!).
     * 3. Falls back to ACTION_SET_TEXT + caret placement.
     */
    private suspend fun type(cmd: Cmd, obs: Observation, allowSensitive: Boolean = false): Outcome {
        val text = cmd.text ?: return Outcome(false, "nothing to type")
        val targetEl: Element? = when {
            cmd.ref != null -> obs.element(cmd.ref)
                ?: return Outcome(false, "target field #${cmd.ref} not found on current screen; nothing was typed. Tap the field first.")
            !cmd.word.isNullOrBlank() -> findElementByLabel(cmd.word, obs)
                ?: return Outcome(false, "target field \"${cmd.word}\" not found on current screen; nothing was typed. Tap the field first.")
            else -> null
        }
        var node: AccessibilityNodeInfo? = targetEl?.node ?: focusedField()
        if (node != null) {
            node.refresh()
            if (!node.isEditable) node = editableInside(node)
        }
        // Focus target field first if needed.
        if (node != null && !node.isFocused) {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK) || node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            delay(140)
            node.refresh()
        }
        val shouldReplace = cmd.verb == "replace"
        val shouldSubmit = cmd.verb == "type_enter"
        // Check Android 13+ IME InputConnection (handles custom/tree-less editors & WebViews across all providers!).
        if (Build.VERSION.SDK_INT >= 33) {
            val ime = svc.inputMethod
            val info = ime?.currentInputEditorInfo
            val conn = if (ime != null && ime.currentInputStarted) ime.currentInputConnection else null
            val activeWinId = svc.screen.activeWindowId()
            val imeCues = info?.let {
                listOfNotNull(it.hintText, it.label, it.fieldName)
                    .map { s -> s.toString().trim() }
                    .filter { s -> s.isNotEmpty() }
                    .joinToString(" ")
            }.orEmpty()
            val nodeSensitive = node != null && (
                node.isPassword || EditorSecurity.isSensitiveInputType(
                    node.inputType,
                    node.hintText,
                    node.contentDescription,
                    node.viewIdResourceName,
                    runCatching { node.labeledBy?.text }.getOrNull(),
                    imeCues,
                )
            )
            val imeSensitive = info != null && EditorSecurity.isSensitiveInputType(
                info.inputType,
                info.hintText,
                info.label,
                info.fieldName,
                node?.hintText,
                node?.contentDescription,
                node?.viewIdResourceName,
            )
            val treeLessAllowed = node == null && info != null &&
                (allowSensitive || svc.editorBinding?.matches(activeWinId, info.packageName, info.inputType, imeCues) == true)
            val nodeAllowed = node != null && (allowSensitive || !nodeSensitive)
            val imeAllowed = info != null && (allowSensitive || !imeSensitive)
            if (conn != null && imeAllowed && (nodeAllowed || treeLessAllowed)) {
                val existing = node?.let { if (it.isShowingHintText) "" else it.text?.toString().orEmpty() } ?: ""
                if (shouldReplace && existing.isNotEmpty()) {
                    conn.performContextMenuAction(android.R.id.selectAll)
                }
                conn.commitText(text, 1, null)
                node?.let {
                    val r = Rect().also(it::getBoundsInScreen)
                    if (!r.isEmpty) svc.overlay.cursorTo(r.exactCenterX(), r.exactCenterY(), press = false)
                }
                if (shouldSubmit) {
                    delay(100)
                    val sub = enter()
                    return Outcome(true, "typed via IME and ${sub.note}")
                }
                return Outcome(true, if (shouldReplace) "replaced via IME" else "typed via IME")
            }
        }
        node ?: return Outcome(false, "no text field is focused; tap a field first")
        val fallbackSensitive = node.isPassword || EditorSecurity.isSensitiveInputType(
            node.inputType,
            node.hintText,
            node.contentDescription,
            node.viewIdResourceName,
            runCatching { node.labeledBy?.text }.getOrNull(),
        )
        if (!allowSensitive && fallbackSensitive) {
            return Outcome(false, "refused to type into password field without explicit approval")
        }
        // A password field shows dots in place of its text, so the dots must not be typed back.
        val existingText = if (node.isShowingHintText || (node.isPassword && Build.VERSION.SDK_INT < 33)) "" else node.text?.toString().orEmpty()
        val caret = readField(node)
        val (finalText, caretPos) = if (!shouldReplace && existingText.isNotEmpty()) {
            EditorSecurity.spliceText(existingText, caret.start, caret.end, text)
                ?: ((existingText + text) to (existingText.length + text.length))
        } else {
            text to text.length
        }
        rememberEdit(node)
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, finalText) }
        val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (ok) {
            val end = Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, caretPos)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, caretPos)
            }
            node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, end)
            rememberCaret(node, FieldText(finalText, caretPos, caretPos))
            val r = Rect().also(node::getBoundsInScreen)
            svc.overlay.cursorTo(r.exactCenterX(), r.exactCenterY(), press = false)
            if (shouldSubmit) {
                delay(100)
                val sub = enter()
                return Outcome(true, "typed and ${sub.note}")
            }
        }
        if (!ok && Build.VERSION.SDK_INT < 33) {
            if (shouldReplace) NodeKeys.select(node, 0, existingText.length)
            if (setClipboard(text).ok && node.performAction(AccessibilityNodeInfo.ACTION_PASTE)) {
                if (shouldSubmit) {
                    delay(100)
                    return Outcome(true, "pasted and ${enter().note}")
                }
                return Outcome(true, "pasted")
            }
        }
        return Outcome(ok, if (ok) (if (shouldReplace) "replaced" else "typed") else "the field refused the text")
    }

    /** Keyboard chords & editor navigation via Android 13+ AccessibilityInputConnection (ported from Joyride SkydiveEditor). */
    private suspend fun sendKey(raw: String): Outcome {
        val k = raw.trim().lowercase()
        if (Build.VERSION.SDK_INT >= 33) {
            val ime = svc.inputMethod
            val info = ime?.currentInputEditorInfo
            val conn = if (ime != null && ime.currentInputStarted) ime.currentInputConnection else null
            if (conn != null) {
                when (k) {
                    "clear", "clear_all" -> {
                        conn.performContextMenuAction(android.R.id.selectAll)
                        val now = SystemClock.uptimeMillis()
                        conn.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL, 0))
                        conn.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL, 0))
                        return Outcome(true, "cleared field")
                    }
                    "select_all", "ctrl+a" -> { conn.performContextMenuAction(android.R.id.selectAll); return Outcome(true, "selected all") }
                    "copy", "ctrl+c" -> { conn.performContextMenuAction(android.R.id.copy); return Outcome(true, "copied") }
                    "paste", "ctrl+v" -> { conn.performContextMenuAction(android.R.id.paste); return Outcome(true, "pasted") }
                    "cut", "ctrl+x" -> { conn.performContextMenuAction(android.R.id.cut); return Outcome(true, "cut") }
                    "undo", "ctrl+z" -> { conn.performContextMenuAction(android.R.id.undo); return Outcome(true, "undid") }
                    "tab" -> {
                        val nav = info?.let { EditorSecurity.safeNavigationAction("tab", it.imeOptions) }
                        if (nav != null) {
                            conn.performEditorAction(nav); return Outcome(true, "next field")
                        }
                    }
                    "search" -> { conn.performEditorAction(EditorInfo.IME_ACTION_SEARCH); return Outcome(true, "submitted search") }
                    "go" -> { conn.performEditorAction(EditorInfo.IME_ACTION_GO); return Outcome(true, "pressed go") }
                    "next" -> { conn.performEditorAction(EditorInfo.IME_ACTION_NEXT); return Outcome(true, "pressed next") }
                    "done" -> { conn.performEditorAction(EditorInfo.IME_ACTION_DONE); return Outcome(true, "pressed done") }
                }
                val keyCode = when (k) {
                    "backspace", "del" -> KeyEvent.KEYCODE_DEL
                    "delete", "forward_delete" -> KeyEvent.KEYCODE_FORWARD_DEL
                    "left" -> KeyEvent.KEYCODE_DPAD_LEFT
                    "right" -> KeyEvent.KEYCODE_DPAD_RIGHT
                    "up" -> KeyEvent.KEYCODE_DPAD_UP
                    "down" -> KeyEvent.KEYCODE_DPAD_DOWN
                    "home" -> KeyEvent.KEYCODE_MOVE_HOME
                    "end" -> KeyEvent.KEYCODE_MOVE_END
                    "enter", "return" -> KeyEvent.KEYCODE_ENTER
                    else -> -1
                }
                if (keyCode > 0) {
                    val now = SystemClock.uptimeMillis()
                    conn.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
                    conn.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
                    return Outcome(true, "pressed $k")
                }
            }
        }
        if (k == "clear" || k == "clear_all") {
            val node = focusedField()
            if (node != null) {
                rememberEdit(node)
                val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "") }
                if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return Outcome(true, "cleared field")
            }
        }
        if (k == "enter" || k == "search" || k == "go") return enter()
        if (Build.VERSION.SDK_INT < 33) return nodeKey(k)
        return Outcome(false, "no active keyboard connection for key \"$k\"")
    }

    private fun rememberEdit(node: AccessibilityNodeInfo) {
        lastEdit = if (node.isPassword) null else node to NodeKeys.read(node)
    }

    private fun rememberCaret(node: AccessibilityNodeInfo, field: FieldText) {
        lastCaret = if (node.isPassword || Build.VERSION.SDK_INT >= 33) null else node to field
    }

    private fun readField(node: AccessibilityNodeInfo): FieldText {
        val now = NodeKeys.read(node)
        val left = lastCaret?.takeIf { it.first == node }?.second ?: return now
        return if (now.start <= 0 && now.end <= 0 && now.text == left.text) left else now
    }

    /** The keys of [sendKey] on Android 11 and 12. */
    private suspend fun nodeKey(k: String): Outcome {
        if (k == "return") return enter()
        val node = focusedField() ?: return Outcome(false, "no text field is focused; tap a field first")
        node.refresh()
        fun outcome(ok: Boolean, note: String) = Outcome(ok, if (ok) note else "key \"$k\" failed in this field")
        when (k) {
            "copy", "ctrl+c" -> return outcome(node.performAction(AccessibilityNodeInfo.ACTION_COPY), "copied")
            "cut", "ctrl+x" -> { rememberEdit(node); return outcome(node.performAction(AccessibilityNodeInfo.ACTION_CUT), "cut") }
            "paste", "ctrl+v" -> { rememberEdit(node); return outcome(node.performAction(AccessibilityNodeInfo.ACTION_PASTE), "pasted") }
            "undo", "ctrl+z" -> {
                val before = lastEdit?.takeIf { it.first == node }?.second
                    ?: return Outcome(false, "nothing to undo in this field")
                lastEdit = null
                val ok = NodeKeys.setText(node, before.text)
                if (ok) NodeKeys.select(node, before.start.coerceIn(0, before.text.length), before.end.coerceIn(0, before.text.length))
                return outcome(ok, "undid the last change")
            }
            "up", "down" -> return outcome(NodeKeys.moveLine(node, up = k == "up"), "pressed $k")
            "tab", "next" -> return if (NodeKeys.focusNext(svc.rootInActiveWindow, node)) Outcome(true, "next field")
                else Outcome(false, "there is no next field on this screen")
            "done" -> return if (!NodeKeys.keyboardOpen(svc.windows)) Outcome(true, "keyboard already closed")
                else global(AccessibilityService.GLOBAL_ACTION_BACK, "hid keyboard")
        }
        val field = readField(node)
        val next = NodeKeys.edit(field, k)
            ?: return Outcome(false, "key \"$k\" needs Android 13 or later")
        if (next.text != field.text) {
            // The text of a password field is only dots here.
            if (node.isPassword) return Outcome(false, "can't edit part of a password; use replace")
            rememberEdit(node)
            if (!NodeKeys.setText(node, next.text)) return outcome(false, "")
        }
        val moved = NodeKeys.select(node, next.start, next.end)
        rememberCaret(node, next)
        return outcome(moved || next.text != field.text, "pressed $k")
    }

    private fun editableInside(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable) return node
        for (i in 0 until node.childCount) node.getChild(i)?.let { c -> editableInside(c)?.let { return it } }
        return null
    }

    private suspend fun focusedField(): AccessibilityNodeInfo? {
        val until = SystemClock.uptimeMillis() + 900
        while (true) {
            svc.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { if (it.isEditable) return it }
            // Chrome does not report a focused web field to findFocus. The field itself knows.
            if (Build.VERSION.SDK_INT < 33) {
                NodeKeys.editable(svc.rootInActiveWindow).firstOrNull { it.isFocused }?.let { return it }
            }
            if (SystemClock.uptimeMillis() > until) break
            delay(50)
        }
        return NodeKeys.editable(svc.rootInActiveWindow, maxDepth = 40).singleOrNull()
    }

    /** Submits search/go/next/enter using Android 13+ InputConnection first, then ACTION_IME_ENTER fallback. */
    private suspend fun enter(): Outcome {
        if (Build.VERSION.SDK_INT >= 33) {
            val ime = svc.inputMethod
            val info = ime?.currentInputEditorInfo
            val conn = if (ime != null && ime.currentInputStarted) ime.currentInputConnection else null
            if (conn != null && info != null) {
                val action = info.imeOptions and EditorInfo.IME_MASK_ACTION
                if (action in EditorInfo.IME_ACTION_GO..EditorInfo.IME_ACTION_PREVIOUS) {
                    conn.performEditorAction(action)
                    return Outcome(true, "submitted IME action")
                }
                val now = SystemClock.uptimeMillis()
                conn.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER, 0))
                conn.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER, 0))
                return Outcome(true, "pressed enter")
            }
        }
        val node = focusedField() ?: return Outcome(false, "no focused field for enter")
        var ok = node.performAction(AccessibilityAction.ACTION_IME_ENTER.id)
        if (!ok && Build.VERSION.SDK_INT < 33) {
            NodeKeys.enterKey(svc.windows)?.let { key ->
                ok = send(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(
                    Path().apply { moveTo(key.exactCenterX(), key.exactCenterY()) }, 0, 45)).build())
            }
        }
        return Outcome(ok, if (ok) "pressed enter" else "enter failed")
    }

    private suspend fun takeSystemScreenshot(): Outcome {
        if (!svc.isDeviceInteractiveAndUnlocked()) return Outcome(false, "screen is locked or off")
        val ok = svc.overlay.hiddenWhile {
            val dispatched = svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT)
            if (dispatched) delay(350)
            dispatched
        }
        return Outcome(ok, if (ok) "took screenshot" else "screenshot failed")
    }

    private fun global(action: Int, note: String): Outcome {
        val ok = svc.performGlobalAction(action)
        return Outcome(ok, if (ok) note else "$note failed")
    }

    /**
     * Opens an app. If [thenTapLabel] is given (compound "open App -> Tab"), waits for the app to settle
     * and taps the matching visible tab/button locally without burning a second LLM turn!
     */
    private fun setClipboard(text: String): Outcome = runCatching {
        val cm = svc.getSystemService(ClipboardManager::class.java) ?: return Outcome(false, "clipboard unavailable")
        cm.setPrimaryClip(ClipData.newPlainText("Dalil", text))
        Outcome(true, "copied \"${text.take(40)}\" to clipboard")
    }.getOrElse { Outcome(false, "clipboard write failed") }

    private fun hideKeyboard(obs: Observation): Outcome {
        if (!obs.keyboard) return Outcome(true, "keyboard already closed")
        return global(AccessibilityService.GLOBAL_ACTION_BACK, "hid keyboard")
    }

    /** Deterministic in-app search: finds search box/button, opens if needed, clears, types, and submits! */
    private suspend fun inAppSearch(query: String, obs: Observation): Outcome {
        if (query.isBlank()) return Outcome(false, "search requires a query")
        val hints = listOf("search", "find", "بحث", "ابحث", "البحث", "explore", "استكشف")
        fun isSearchLabel(lbl: String): Boolean {
            val n = Words.norm(lbl)
            return hints.any { n == it || n.startsWith("$it ") || n.contains("search") || n.contains("بحث") }
        }
        // 1. If an editable search field is already visible, replace & submit right away!
        val existingField = obs.elements.firstOrNull { it.editable && (isSearchLabel(it.label) || obs.elements.count { e -> e.editable } == 1) }
        if (existingField != null) {
            return type(Cmd("type_enter", ref = existingField.id, text = query, raw = "type_enter \"$query\" #${existingField.id}"), obs)
        }
        // 2. Otherwise tap the Search icon/button/bar, wait for the search field to appear, then type & submit!
        val searchBtn = obs.elements.firstOrNull { isSearchLabel(it.label) || it.viewId.contains("search", true) }
            ?: return Outcome(false, "no Search button or search box found on current screen")
        val tapRes = pointer(Cmd("tap", ref = searchBtn.id, raw = "tap #${searchBtn.id}"), obs)
        if (!tapRes.ok) return tapRes
        svc.awaitIdle(quietMs = 180, maxMs = 1000)
        val fresh = svc.screen.tree()
        val field = fresh.elements.firstOrNull { it.editable }
            ?: return Outcome(false, "tapped \"${searchBtn.label}\" but no search input opened yet")
        return type(Cmd("type_enter", ref = field.id, text = query, raw = "type_enter \"$query\" #${field.id}"), fresh)
    }

    /** Opens an app and searches inside it in ONE deterministic command (native ACTION_SEARCH or in-app search). */
    private suspend fun appSearch(appName: String, query: String): Outcome {
        val comp = svc.apps.find(appName) ?: run {
            val suggestions = svc.apps.search(appName, limit = 6)
            return Outcome(false, "no installed app matched \"$appName\". Closest: ${suggestions.joinToString(", ")}")
        }
        if (Teleport.nativeAppSearch(svc, comp, query)) {
            return Outcome(true, "searched \"$query\" in ${comp.packageName}")
        }
        if (!svc.apps.launch(comp)) return Outcome(false, "could not open \"$appName\"")
        val until = SystemClock.uptimeMillis() + 2600
        while (svc.rootInActiveWindow?.packageName?.toString() != comp.packageName && SystemClock.uptimeMillis() < until) delay(50)
        svc.awaitIdle(quietMs = 200, maxMs = 1200)
        val fresh = svc.screen.tree()
        val res = inAppSearch(query, fresh)
        return Outcome(res.ok, "opened ${comp.packageName} -> ${res.note}")
    }

    /** Scrolls deterministically up to 6 times until [target] appears on screen, returning its exact #N ID! */
    private suspend fun scrollUntil(target: String, direction: String, initialObs: Observation): Outcome {
        if (target.isBlank()) return Outcome(false, "scroll_until requires target text")
        fun findUniqueOrReport(obs: Observation): TargetResolution<Element> = TargetResolver.resolve(
            query = target,
            candidates = obs.elements,
            label = { it.label },
            enabled = { "disabled" !in it.flags },
            preferInteractive = { it.role != "text" },
            allowSubstring = true,
        )
        when (val hit = findUniqueOrReport(initialObs)) {
            is TargetResolution.Unique -> {
                val it = hit.item
                return Outcome(true, "\"${it.label}\" is already visible at #${it.id} (${initialObs.gridX(it.bounds.centerX())},${initialObs.gridY(it.bounds.centerY())})")
            }
            is TargetResolution.Ambiguous -> {
                val choices = hit.matches.take(4).joinToString(", ") { "#${it.id} \"${it.label}\"" }
                return Outcome(true, "multiple matches for \"$target\" already visible: $choices")
            }
            TargetResolution.NotFound -> {}
        }
        var obs = initialObs
        for (step in 1..6) {
            val beforeFp = obs.fingerprint
            val out = scroll(Cmd("scroll", word = direction, raw = "scroll $direction"), obs)
            if (!out.ok) return out
            svc.awaitIdle(quietMs = 180, maxMs = 1000)
            obs = svc.screen.tree(forceFresh = true)
            when (val hit = findUniqueOrReport(obs)) {
                is TargetResolution.Unique -> {
                    val it = hit.item
                    return Outcome(true, "found \"${it.label}\" at #${it.id} (${obs.gridX(it.bounds.centerX())},${obs.gridY(it.bounds.centerY())}) after $step scroll(s)")
                }
                is TargetResolution.Ambiguous -> {
                    val choices = hit.matches.take(4).joinToString(", ") { "#${it.id} \"${it.label}\"" }
                    return Outcome(true, "found multiple matches for \"$target\" after $step scroll(s): $choices")
                }
                TargetResolution.NotFound -> {}
            }
            if (obs.fingerprint == beforeFp) {
                return Outcome(false, "reached end of list after $step scroll(s); \"$target\" not found")
            }
        }
        return Outcome(false, "\"$target\" not visible after 6 scrolls $direction")
    }

    /** Waits deterministically up to [timeoutMs] for [target] text/element to appear on screen. */
    private suspend fun waitFor(target: String, timeoutMs: Long): Outcome {
        if (target.isBlank()) return Outcome(false, "wait_for requires target text")
        val until = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < until) {
            val obs = svc.screen.tree(forceFresh = true)
            when (val hit = TargetResolver.resolve(
                query = target,
                candidates = obs.elements,
                label = { it.label },
                enabled = { "disabled" !in it.flags },
                preferInteractive = { it.role != "text" },
                allowSubstring = true,
            )) {
                is TargetResolution.Unique -> {
                    val it = hit.item
                    return Outcome(true, "\"${it.label}\" appeared at #${it.id} (${obs.gridX(it.bounds.centerX())},${obs.gridY(it.bounds.centerY())})")
                }
                is TargetResolution.Ambiguous -> {
                    val choices = hit.matches.take(4).joinToString(", ") { "#${it.id} \"${it.label}\"" }
                    return Outcome(true, "multiple matches for \"$target\" appeared: $choices")
                }
                TargetResolution.NotFound -> {}
            }
            delay(250)
        }
        return Outcome(false, "timed out waiting ${timeoutMs}ms for \"$target\"")
    }

    /** Direct WhatsApp chat by number (wa.me draft) or by contact name (open WhatsApp + search + draft without sending). */
    /**
     * «حوّل الملف ده لنص»: the file is decoded to 16 kHz PCM here, then transcribed. The transcription
     * itself is the existing Gemini stream fed from the file instead of the microphone, which needs the
     * key; the on-device model is a separate download and is not wired yet, and this says so.
     */
    private suspend fun transcribe(path: String): Outcome {
        if (!svc.prefs.fileTranscribe) return Outcome(false, Failure.say(Failure.Why.SETTING_OFF, "audio files to text"))
        val source = java.io.File(path.trim())
        if (!source.exists()) return Outcome(false, Failure.say(Failure.Why.MISSING, "no file at that path"))
        if (!AudioFile.looksLikeAudio(source.name)) {
            return Outcome(false, Failure.say(Failure.Why.UNSUPPORTED, "that file is not an audio file I can read"))
        }
        if (svc.prefs.geminiKey.isNullOrBlank()) {
            return Outcome(false, Failure.say(Failure.Why.SETTING_OFF, "the on-device model is not downloaded yet, and no Gemini key is set for the network path"))
        }
        val pcm = java.io.File(svc.cacheDir, "stt-in.pcm")
        if (!AudioFile.toPcm16k(svc, source, pcm)) {
            return Outcome(false, Failure.say(Failure.Why.UNSUPPORTED, "the phone could not decode that audio"))
        }
        val done = kotlinx.coroutines.CompletableDeferred<String>()
        val failure = kotlinx.coroutines.CompletableDeferred<String>()
        val transcriber = GeminiTranscriber(svc, svc.prefs, object : GeminiTranscriber.Callbacks {
            override fun sttSpeechStart() {}
            override fun sttPartial(text: String) {}
            override fun sttLevel(level: Float) {}
            override fun sttSpeechEnd() {}
            override fun sttNoSpeech() { if (!done.isCompleted) failure.complete("no speech was found in that file") }
            override fun sttFailed(reason: String) { if (!done.isCompleted) failure.complete(reason) }
            override fun sttFinal(text: String) { if (!done.isCompleted) done.complete(text.trim()) }
        })
        transcriber.start(continuous = true, hold = false, noSpeechMs = 60_000L, vocabulary = emptyList(), testPcm = pcm)
        val text = kotlinx.coroutines.withTimeoutOrNull(120_000L) {
            kotlinx.coroutines.selects.select<String?> {
                done.onAwait { it }
                failure.onAwait { "!" + it }
            }
        }
        runCatching { transcriber.stop() }
        runCatching { pcm.delete() }
        return when {
            text == null -> Outcome(false, Failure.say(Failure.Why.NETWORK, "the transcription did not finish in time"))
            text.startsWith("!") -> Outcome(false, Failure.say(Failure.Why.NETWORK, text.removePrefix("!")))
            text.isBlank() -> Outcome(false, Failure.say(Failure.Why.UNSURE, "nothing was understood in that file"))
            else -> {
                svc.overlay.showAnswer(text, anchorBounds = null, onFollowUp = { svc.agent.sendFollowUp(it) })
                Outcome(true, "transcript: " + text.take(400))
            }
        }
    }

    /**
     * «صوّر»: one picture from the phone's own camera, through a visible foreground service — Android does
     * not allow a background camera without one, and this says so instead of failing quietly.
     */
    private suspend fun photo(): Outcome {
        if (!svc.prefs.cameraCapture) return Outcome(false, Failure.say(Failure.Why.SETTING_OFF, "camera capture"))
        if (svc.checkSelfPermission(android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return Outcome(false, Failure.say(Failure.Why.PERMISSION, "camera"))
        }
        CameraCapture.clear()
        val started = runCatching {
            svc.startForegroundService(android.content.Intent(svc, CameraService::class.java))
            true
        }.getOrDefault(false)
        if (!started) return Outcome(false, Failure.say(Failure.Why.UNSUPPORTED, "the camera service did not start"))
        val until = System.currentTimeMillis() + 8_000L
        while (System.currentTimeMillis() < until) {
            CameraCapture.lastPath?.let { return Outcome(true, "photo saved: $it") }
            CameraCapture.lastError?.let { return Outcome(false, Failure.say(Failure.Why.NOT_READY, it)) }
            kotlinx.coroutines.delay(120)
        }
        return Outcome(false, Failure.say(Failure.Why.NOT_READY, "the camera did not answer in time"))
    }

    /**
     * «كلم ماما» / «ابعت لمحمد»: a spoken name becomes the number the phone already has. When the phone
     * cannot say which person was meant, the answer names the candidates instead of dialling one.
     */
    private fun withNumber(target: String, dial: (String) -> Outcome): Outcome {
        val contacts = runCatching { Contacts(svc) }.getOrNull()
        val names = if (contacts?.allowed() == true) {
            runCatching { contacts.find(target, limit = 8).map { it.name to it.number } }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        return when (val pick = PhoneTarget.pick(target, names)) {
            is PhoneTarget.Pick.Number -> dial(pick.digits)
            is PhoneTarget.Pick.Contact -> dial(pick.digits).let { out ->
                if (out.ok) Outcome(true, out.note + " (${pick.name})") else out
            }
            is PhoneTarget.Pick.Many -> Outcome(false, "أكتر من اسم قريب من «$target»: " + pick.names.joinToString("، "))
            PhoneTarget.Pick.None ->
                if (contacts?.allowed() == false) Outcome(false, contacts.describe(target))
                else Outcome(false, "no contact matches «$target»; say the number")
        }
    }

    private suspend fun whatsapp(target: String, message: String): Outcome {
        val digits = target.filter { it.isDigit() }
        if (digits.length >= 7) return Teleport.whatsappNumber(svc, digits, message)
        val searchRes = appSearch("WhatsApp", target)
        if (!searchRes.ok || message.isBlank()) return searchRes
        // Do not silently drop `message`: wait for search results, require a UNIQUE matching contact row,
        // and type draft without sending (never guess when multiple contacts match!).
        svc.awaitIdle(quietMs = 200, maxMs = 1100)
        val resultsObs = svc.screen.tree(forceFresh = true)
        val rowPool = resultsObs.elements.filter { el ->
            !el.editable && "disabled" !in el.flags && resultsObs.gridY(el.bounds.centerY()) in 160..820 && el.label.isNotBlank()
        }
        when (val resolved = TargetResolver.resolve(
            query = target,
            candidates = rowPool,
            label = { it.label },
            enabled = { "disabled" !in it.flags },
            preferInteractive = { it.role != "text" },
            allowSubstring = true,
        )) {
            is TargetResolution.Unique -> {
                val contactRow = resolved.item
                val tapOut = pointer(Cmd("tap", ref = contactRow.id, raw = "tap #${contactRow.id}"), resultsObs)
                if (tapOut.ok) {
                    svc.awaitIdle(quietMs = 200, maxMs = 1100)
                    val chatObs = svc.screen.tree(forceFresh = true)
                    val compose = chatObs.elements.firstOrNull { it.editable && "disabled" !in it.flags }
                    if (compose != null) {
                        val typed = type(Cmd("type", ref = compose.id, text = message, raw = "type \"$message\" #${compose.id}"), chatObs)
                        if (typed.ok) {
                            return Outcome(true, "opened WhatsApp chat with \"${contactRow.label}\" and typed draft \"${message.take(40)}\" (not sent yet)")
                        }
                    }
                    return Outcome(false, "opened WhatsApp chat with \"${contactRow.label}\", but could not type \"${message.take(40)}\" — tap the message input and call `type`")
                }
            }
            is TargetResolution.Ambiguous -> {
                val choices = resolved.matches.take(5).joinToString(", ") { "#${it.id} \"${it.label}\"" }
                return Outcome(false, "ambiguous WhatsApp contact \"$target\" — multiple matches: $choices. Ask the user or tap the exact #N contact, then type the draft.")
            }
            TargetResolution.NotFound -> {}
        }
        return Outcome(false, "searched WhatsApp for \"$target\", but no unique matching contact appeared — inspect the screen, tap the right contact, then run `type`")
    }

    private suspend fun open(name: String, thenTapLabel: String? = null): Outcome {
        val component = svc.apps.find(name) ?: run {
            val suggestions = svc.apps.search(name, limit = 6)
            val hint = if (suggestions.isNotEmpty())
                " Closest installed apps: ${suggestions.joinToString(", ")}. Call open with one of those exact names or use list_apps."
            else " Use list_apps to see installed app names."
            return Outcome(false, "no installed app matched \"$name\".$hint")
        }
        if (!svc.apps.launch(component)) return Outcome(false, "could not open \"$name\"")
        // Wait briefly for the launched app window to actually move to the foreground so the model sees it immediately.
        val until = SystemClock.uptimeMillis() + if (thenTapLabel.isNullOrBlank()) 1600 else 2600
        while (svc.rootInActiveWindow?.packageName?.toString() != component.packageName && SystemClock.uptimeMillis() < until) {
            delay(50)
        }
        if (thenTapLabel.isNullOrBlank()) return Outcome(true, "opened ${component.packageName}")

        // Wait for the target package to settle, then tap the requested tab/control.
        svc.awaitIdle(quietMs = 200, maxMs = 1200)
        val fresh = svc.screen.tree()
        if (fresh.pkg != component.packageName) return Outcome(false, "target app is not in front")
        val match = fresh.findByLabel(thenTapLabel)
            ?: return Outcome(false, "opened ${component.packageName}, no unique enabled target")
        val cmd = Cmd("tap", ref = match.id, raw = "tap #${match.id}")
        if (!svc.prefs.yoloMode && Safety.risk(cmd, fresh, svc) != null) return Outcome(false, "request the tap separately for confirmation")
        val tapRes = pointer(cmd, fresh)
        return Outcome(tapRes.ok, "opened ${component.packageName}, ${tapRes.note}")
    }

    /** Closes the foreground app via Recents swipe-up, then returns home. */
    suspend fun closeCurrentApp(): Outcome {
        if (!svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)) {
            return Outcome(false, "could not open recent apps")
        }
        delay(440)
        val (w, h) = svc.screen.size()
        swipe(w * 0.50f, h * 0.62f, w * 0.50f, h * 0.14f, 220)
        delay(280)
        svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        return Outcome(true, "closed foreground app")
    }

    /** Closes all recent apps via the OEM Clear All button (or swipes up cards), then returns home. */
    suspend fun closeAllApps(): Outcome {
        if (!svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)) {
            return Outcome(false, "could not open recent apps")
        }
        delay(480)
        val obs = svc.screen.tree()
        val clearHints = listOf("clear all", "close all", "dismiss all", "مسح الكل", "إغلاق الكل", "اغلاق الكل")
        val clearBtn = obs.elements.firstOrNull { el ->
            val n = Words.norm(el.label)
            clearHints.any { n == it || n.contains(it) }
        }
        if (clearBtn != null) {
            pointer(Cmd("tap", ref = clearBtn.id, raw = "tap #${clearBtn.id}"), obs)
            delay(320)
        } else {
            val (w, h) = svc.screen.size()
            repeat(4) {
                swipe(w * 0.50f, h * 0.62f, w * 0.50f, h * 0.14f, 200)
                delay(240)
            }
        }
        svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        return Outcome(true, "closed recent apps")
    }

    /** Opens two installed apps side-by-side in Android split-screen mode. */
    suspend fun splitApps(firstApp: String, secondApp: String): Outcome {
        val c1 = svc.apps.find(firstApp) ?: return Outcome(false, "could not find \"$firstApp\"")
        val c2 = svc.apps.find(secondApp) ?: return Outcome(false, "could not find \"$secondApp\"")
        if (!svc.apps.launch(c1)) return Outcome(false, "could not open \"$firstApp\"")
        val until = SystemClock.uptimeMillis() + 2200
        while (svc.rootInActiveWindow?.packageName?.toString() != c1.packageName && SystemClock.uptimeMillis() < until) {
            delay(50)
        }
        delay(220)
        val toggled = svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
        delay(550)
        val ok2 = runCatching {
            val intent = Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(c2)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            svc.startActivity(intent)
            true
        }.getOrDefault(false)
        if (!ok2) svc.apps.launch(c2)
        return Outcome(toggled || ok2, "split ${c1.packageName} with ${c2.packageName}")
    }

    private suspend fun doubleTap(x: Float, y: Float): Boolean {
        val p = Path().apply { moveTo(x, y) }
        val d = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(p, 0, 40))
            .addStroke(GestureDescription.StrokeDescription(Path().apply { moveTo(x, y) }, 120, 40))
            .build()
        return dispatch(d, 220, x, y)
    }

    private suspend fun stroke(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long): Boolean {
        val path = Path().apply { moveTo(x1, y1); if (x1 != x2 || y1 != y2) lineTo(x2, y2) }
        return dispatch(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, ms)).build(), ms, x1, y1)
    }

    suspend fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long): Boolean {
        val (w, h) = svc.screen.size()
        fun cx(v: Float) = v.coerceIn(1f, w - 2f)
        fun cy(v: Float) = v.coerceIn(1f, h - 2f)
        svc.overlay.cursorTo(cx(x1), cy(y1), press = false)
        return stroke(cx(x1), cy(y1), cx(x2), cy(y2), ms)
    }

    /** Executes a normalized gesture translated from OpenAI Skydive's desktop command stream. */
    suspend fun executeSkydiveGesture(gesture: SkydiveGesture): Boolean {
        if (!svc.isDeviceInteractiveAndUnlocked()) return false
        val (w, h) = svc.screen.size()
        return when (gesture) {
            is SkydiveGesture.Hold -> {
                val x = (gesture.x.toFloat() * (w - 1)).coerceIn(1f, w - 2f)
                val y = (gesture.y.toFloat() * (h - 1)).coerceIn(1f, h - 2f)
                svc.overlay.cursorTo(x, y, press = true)
                stroke(x, y, x, y, (gesture.seconds * 1000).toLong())
            }
            is SkydiveGesture.Tap -> {
                val x = (gesture.x.toFloat() * (w - 1)).coerceIn(1f, w - 2f)
                val y = (gesture.y.toFloat() * (h - 1)).coerceIn(1f, h - 2f)
                svc.overlay.cursorTo(x, y, press = true)
                val ok = stroke(x, y, x, y, 45)
                if (ok) svc.overlay.ripple(x, y)
                ok
            }
            is SkydiveGesture.Drag -> if (gesture.via.isNotEmpty()) {
                val points = listOf(SkydivePoint(gesture.x1, gesture.y1)) + gesture.via + SkydivePoint(gesture.x2, gesture.y2)
                val line = StrokeGeometry.polyline(points.flatMap { listOf((it.x * 1000).roundToInt(), (it.y * 1000).roundToInt()) }, w.toFloat(), h.toFloat())
                line.size >= 2 && dispatchPath(line)
            } else {
                val x1 = (gesture.x1.toFloat() * (w - 1)).coerceIn(1f, w - 2f)
                val y1 = (gesture.y1.toFloat() * (h - 1)).coerceIn(1f, h - 2f)
                val x2 = (gesture.x2.toFloat() * (w - 1)).coerceIn(1f, w - 2f)
                val y2 = (gesture.y2.toFloat() * (h - 1)).coerceIn(1f, h - 2f)
                val ms = (gesture.durationSec * 1000.0).toLong().coerceIn(150L, 650L)
                swipe(x1, y1, x2, y2, ms)
            }
            is SkydiveGesture.Text -> {
                val obs = svc.screen.tree(forceFresh = true)
                type(Cmd(verb = "type", text = gesture.value, raw = "type \"${gesture.value}\""), obs).ok
            }
            SkydiveGesture.Enter -> enter().ok
            SkydiveGesture.Erase -> sendKey("backspace").ok
            SkydiveGesture.Home -> svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            SkydiveGesture.Spotlight -> openAppDrawer() || svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            SkydiveGesture.Switcher -> svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)
            SkydiveGesture.Screenshot -> takeSystemScreenshot().ok
            is SkydiveGesture.Open -> open(gesture.appName, null).ok
        }
    }

    /** A labelled guide mark over a control: by element ref, by 0..1000 box, or by visible label. */
    private fun guide(cmd: Cmd, obs: Observation): Outcome {
        val bounds = when {
            cmd.ref != null -> obs.element(cmd.ref)?.bounds
            cmd.nums.size >= 4 -> Rect(
                obs.pxX(cmd.nums[0]).roundToInt(), obs.pxY(cmd.nums[1]).roundToInt(),
                obs.pxX(cmd.nums[2]).roundToInt(), obs.pxY(cmd.nums[3]).roundToInt(),
            )
            cmd.text != null -> obs.findByLabel(cmd.text)?.bounds
            else -> null
        }
        if (bounds == null) return Outcome(false, "guide: nothing on screen matched ${cmd.text ?: cmd.raw}")
        svc.overlay.guideMark(cmd.word ?: "circle", bounds, cmd.text)
        return Outcome(true, "guide ${cmd.word ?: "circle"} shown")
    }

    private suspend fun drawStroke(cmd: Cmd, obs: Observation): Outcome {
        if (obs.sensitiveSystemDialog) return Outcome(false, "blocked over system permission/install dialog")
        val (w, h) = svc.screen.size()
        val pts = StrokeGeometry.polyline(cmd.nums, w.toFloat(), h.toFloat())
        if (pts.size < 2) return Outcome(false, "stroke needs at least 2 points")
        val ok = dispatchPath(pts)
        return Outcome(ok, if (ok) "stroked ${cmd.nums.size / 2} pts" else "stroke failed")
    }

    private suspend fun drawCircle(cmd: Cmd, obs: Observation): Outcome {
        if (obs.sensitiveSystemDialog) return Outcome(false, "blocked over system permission/install dialog")
        if (cmd.nums.size < 3) return Outcome(false, "circle needs cx cy r [ry]")
        val (w, h) = svc.screen.size()
        val pts = StrokeGeometry.circle(
            cx = cmd.nums[0],
            cy = cmd.nums[1],
            rx = cmd.nums[2],
            ry = cmd.nums.getOrNull(3),
            width = w.toFloat(),
            height = h.toFloat(),
        )
        if (pts.size < 2) return Outcome(false, "invalid circle dimensions")
        val ok = dispatchPath(pts)
        return Outcome(ok, if (ok) "drew circle" else "circle failed")
    }

    private suspend fun dispatchPath(pts: List<StrokeGeometry.Pt>): Boolean {
        val gap = MIN_DRAW_GAP_MS - (SystemClock.uptimeMillis() - lastGestureEnd)
        if (gap > 0) delay(gap)
        val path = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
        }
        val dur = StrokeGeometry.durationMs(pts)
        svc.overlay.cursorTo(pts.first().x, pts.first().y, press = false)
        return dispatch(
            GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, dur)).build(),
            dur,
            pts.first().x,
            pts.first().y,
        )
    }

    private suspend fun dispatch(gesture: GestureDescription, ms: Long, x: Float, y: Float): Boolean {
        svc.ownTouchUntil = SystemClock.uptimeMillis() + ms + 400
        svc.overlay.passThrough(true, x, y)
        try { return send(gesture) } finally {
            lastGestureEnd = SystemClock.uptimeMillis()
            withContext(NonCancellable) { svc.overlay.passThrough(false) }
        }
    }

    suspend fun testTap(x: Float, y: Float): Boolean {
        if (svc.sessionOn || !svc.isDeviceInteractiveAndUnlocked() ||
            svc.rootInActiveWindow?.packageName != svc.packageName) return false
        val path = Path().apply { moveTo(x, y) }
        return send(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 45)).build())
    }

    suspend fun testDrag(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long): Boolean {
        if (svc.sessionOn || !svc.isDeviceInteractiveAndUnlocked() ||
            svc.rootInActiveWindow?.packageName != svc.packageName) return false
        val path = Path().apply { moveTo(x1, y1); lineTo(x2, y2) }
        return send(GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, ms.coerceIn(80L, 1200L))).build())
    }

    private suspend fun send(gesture: GestureDescription): Boolean = suspendCancellableCoroutine { cont ->
        val sent = svc.dispatchGesture(gesture, object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(g: GestureDescription) { if (cont.isActive) cont.resume(true) }
            override fun onCancelled(g: GestureDescription) { if (cont.isActive) cont.resume(false) }
        }, null)
        if (!sent && cont.isActive) cont.resume(false)
    }

    companion object {
        const val MIN_TAP_GAP_MS = 45L
        const val MIN_DRAW_GAP_MS = 35L

        /**
         * Every verb [run] answers. The grammar teaches a verb the moment it is added to [Grammar.known],
         * and a verb the grammar teaches but the executor does not answer stops the model's whole batch as
         * "unknown command", so the test suite keeps this list and the grammar's list in step.
         */
        val VERBS: Set<String> = setOf(
            "tap", "long", "double", "drag", "swipe", "stroke", "circle", "draw", "guide",
            "paper", "paper_add", "paper_end", "paper_save",
            "scroll", "scroll_until", "wait_for", "wait", "type", "replace", "type_enter",
            "search", "appsearch", "key", "enter", "hide_keyboard", "back", "home", "recents",
            "notifications", "quicksettings", "screenshot", "open", "settings", "default", "maps",
            "navigate", "yt", "playstore", "websearch", "whatsapp", "sms", "mail", "call",
            "set_clip", "volume", "device_info", "list_apps", "timer", "alarm", "url",
            "read_notifs", "read_clip", "brief", "torch", "answer", "ask", "confirm", "done", "note", "look",
            "ignore", "play", "remember", "recall", "forget", "media", "notif_list", "notif_reply", "contact", "where",
            "devices", "audio", "bluetooth", "wake", "lock", "tasks", "task", "photo", "transcribe",
        )

        /** Verbs the live command loops answer before a line ever reaches the executor. */
        val HANDLED_UPSTREAM: Set<String> = setOf("point", "arrow", "box", "clear")
    }
}
