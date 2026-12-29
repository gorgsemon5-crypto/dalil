package com.youssefhossam.dalil

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Answering a notification without opening the app it came from.
 *
 * It reads the notifications the listener already sees, takes the reply action the app itself published,
 * and sends the words through it. Nothing is sent on its own: the exact text and who it goes to are put in
 * front of the user first, and only their «أيوه» sends it. If they do not answer in time, nothing happens.
 *
 * Off in Settings until the user turns it on, and every failure is a sentence they can read.
 */
class NotifReply(private val svc: AgentService) {

    data class Repliable(
        val key: String,
        val app: String,
        val title: String,
        val text: String,
        val action: Notification.Action,
        val remote: RemoteInput,
    )

    /** Notifications that carry a free-text reply action, newest first. */
    fun repliable(): List<Repliable> {
        val live = DalilNotificationService.instance?.live() ?: return emptyList()
        return live.mapNotNull { sbn ->
            val n = sbn.notification ?: return@mapNotNull null
            if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0) return@mapNotNull null
            val action = n.actions?.firstOrNull { a ->
                a.remoteInputs?.any { it.allowFreeFormInput } == true
            } ?: return@mapNotNull null
            val remote = action.remoteInputs?.firstOrNull { it.allowFreeFormInput } ?: return@mapNotNull null
            val extras = n.extras
            Repliable(
                key = sbn.key,
                app = runCatching {
                    svc.packageManager.getApplicationLabel(
                        svc.packageManager.getApplicationInfo(sbn.packageName, 0),
                    ).toString()
                }.getOrDefault(sbn.packageName.substringAfterLast('.')),
                title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty(),
                text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty(),
                action = action,
                remote = remote,
            )
        }
    }

    /** The line the model (and the user) sees when it asks what can be answered. */
    /** The listener can be granted access and still not be running after the phone restarted it. */
    fun listening(): Boolean = DalilNotificationService.instance != null

    fun describe(): String {
        if (!svc.prefs.notifReply) return "replying to notifications is off in Dalil settings"
        if (!PhoneBrain.isEnabled(svc)) return "notification access is off in Dalil settings"
        if (!listening()) return "Dalil's notification listener is not running; open Dalil once and ask again"
        val list = repliable()
        if (list.isEmpty()) return "nothing on screen can be replied to right now"
        return list.take(6).withIndex().joinToString("\n") { (i, r) ->
            "${i + 1}. ${r.app} · ${r.title}: ${r.text.take(80)}"
        }
    }

    /**
     * Sends [text] to the notification with this key, with no question asked: the user already approved
     * these exact words when they made the rule. Returns a sentence either way.
     */
    fun replyTo(key: String, text: String, requireAutoSwitch: Boolean = true): Outcome {
        if (requireAutoSwitch && !svc.prefs.autoReply) {
            return Outcome(false, "automatic replies are off in Dalil settings")
        }
        val clean = text.trim()
        if (clean.isEmpty()) return Outcome(false, "a reply needs some words")
        val target = repliable().firstOrNull { it.key == key }
            ?: return Outcome(false, "that notification no longer accepts a reply")
        return runCatching {
            val intent = Intent().addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val results = android.os.Bundle().apply { putCharSequence(target.remote.resultKey, clean) }
            RemoteInput.addResultsToIntent(arrayOf(target.remote), intent, results)
            target.action.actionIntent.send(svc, 0, intent)
            if (svc.prefs.styleMemory) runCatching { svc.styleStore.record(clean) }
            Outcome(true, "replied to ${target.app}: $clean")
        }.getOrElse { Outcome(false, "the reply failed: ${it.message ?: it.javaClass.simpleName}") }
    }

    /**
     * Sends [text] as a reply to the newest notification that accepts one, after the user confirms the
     * exact words. Returns what happened in a sentence the model can pass on.
     */
    suspend fun reply(text: String, timeoutMs: Long = 90_000L): Outcome {
        if (!svc.prefs.notifReply) return Outcome(false, "replying to notifications is off in Dalil settings")
        if (!PhoneBrain.isEnabled(svc)) return Outcome(false, "notification access is off in Dalil settings")
        if (!listening()) return Outcome(false, "Dalil's notification listener is not running; open Dalil once and ask again")
        val clean = text.trim()
        if (clean.isEmpty()) return Outcome(false, "a reply needs some words")
        val target = repliable().firstOrNull() ?: return Outcome(false, "nothing on screen accepts a reply")

        // The message gate: off means the user already said "just send it" for this kind of action.
        if (!Safety.confirmFirst(svc.prefs, Safety.Kind.MESSAGE)) return send(target, clean)

        val answer = CompletableDeferred<Boolean>()
        svc.overlay.showConfirm(
            question = svc.getString(R.string.reply_confirm_fmt, target.app, target.title.ifBlank { target.text.take(40) }, clean),
            yes = svc.getString(R.string.reply_send),
            no = svc.getString(R.string.btn_cancel),
            autoProceedSec = 0,
        ) { yes -> answer.complete(yes) }

        val allowed = withTimeoutOrNull(timeoutMs) { answer.await() } ?: false
        if (!allowed) return Outcome(false, "the reply was not sent: no confirmation")

        return send(target, clean)
    }

    /** The send itself, shared by the confirmed path and the ungated one. */
    private fun send(target: Repliable, clean: String): Outcome =
        runCatching {
            val intent = Intent().addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val results = android.os.Bundle().apply { putCharSequence(target.remote.resultKey, clean) }
            RemoteInput.addResultsToIntent(arrayOf(target.remote), intent, results)
            target.action.actionIntent.send(svc, 0, intent)
            // Words the user approved are the truest sample of how they write.
            if (svc.prefs.styleMemory) runCatching { svc.styleStore.record(clean) }
            Outcome(true, "replied to ${target.app}: $clean")
        }.getOrElse { Outcome(false, "the reply failed: ${it.message ?: it.javaClass.simpleName}") }
}
