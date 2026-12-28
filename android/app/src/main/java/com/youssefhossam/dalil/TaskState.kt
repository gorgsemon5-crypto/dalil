package com.youssefhossam.dalil

import java.io.File

/**
 * One long request broken into the points it asks for, and the memory of how far it got.
 *
 * It is written to disk after every change, so a task survives the app being closed or the service being
 * killed: when the user comes back, Dalil can say «كنت بعمل كذا ووصلت لكذا» and carry on from the same
 * point instead of starting over. Plain text, one line per point, so it stays readable and deletable.
 */
class TaskState(
    val id: String,
    val request: String,
    val points: MutableList<Point> = ArrayList(),
    var status: Status = Status.RUNNING,
    var startedAt: Long = System.currentTimeMillis(),
    var updatedAt: Long = System.currentTimeMillis(),
) {

    enum class Status { RUNNING, PAUSED, BLOCKED, DONE, CANCELLED }

    enum class PointStatus { PENDING, DOING, DONE, FAILED, SKIPPED }

    data class Point(val goal: String, var status: PointStatus = PointStatus.PENDING, var note: String = "")

    val done: Int get() = points.count { it.status == PointStatus.DONE || it.status == PointStatus.SKIPPED }
    val remaining: List<Point> get() = points.filter { it.status == PointStatus.PENDING || it.status == PointStatus.DOING }
    val isFinished: Boolean get() = status == Status.DONE || status == Status.CANCELLED

    /** The line the user sees while it runs: what is done, what is left, and where it is now. */
    fun summary(): String {
        if (points.isEmpty()) return request
        val current = points.firstOrNull { it.status == PointStatus.DOING }
        val left = remaining.filter { it !== current }.map { it.goal }
        return buildString {
            append("خلصت ").append(done).append(" من ").append(points.size)
            if (current != null) append(" · بشتغل على: ").append(current.goal)
            if (left.isNotEmpty()) append(" · لسه: ").append(left.joinToString("، "))
        }
    }

    /** What Dalil says after an interruption, so the user never has to remember where it stopped. */
    fun resumeLine(): String {
        val current = points.firstOrNull { it.status == PointStatus.DOING }
        val last = points.lastOrNull { it.status == PointStatus.DONE }
        return buildString {
            append("كنت بعمل: ").append(request)
            when {
                last != null -> append(" · وصلت لـ: ").append(last.goal)
                else -> append(" · لسه ما خلصتش أول نقطة")
            }
            if (current != null) append(" · كنت واقف عند: ").append(current.goal)
            append(" · أكمّل؟")
        }
    }

    fun start(index: Int): Point? {
        val p = points.getOrNull(index) ?: return null
        p.status = PointStatus.DOING
        touch()
        return p
    }

    fun finish(index: Int, note: String = "") {
        points.getOrNull(index)?.let {
            it.status = PointStatus.DONE
            if (note.isNotBlank()) it.note = note
        }
        if (remaining.isEmpty()) status = Status.DONE
        touch()
    }

    fun fail(index: Int, note: String = "") {
        points.getOrNull(index)?.let {
            it.status = PointStatus.FAILED
            if (note.isNotBlank()) it.note = note
        }
        touch()
    }

    fun skip(index: Int, note: String = "") {
        points.getOrNull(index)?.let {
            it.status = PointStatus.SKIPPED
            if (note.isNotBlank()) it.note = note
        }
        if (remaining.isEmpty()) status = Status.DONE
        touch()
    }

    private fun touch() {
        updatedAt = System.currentTimeMillis()
    }

    fun toText(): String = buildString {
        append("id\t").append(clean(id)).append('\n')
        append("request\t").append(clean(request)).append('\n')
        append("status\t").append(status.name).append('\n')
        append("started\t").append(startedAt).append('\n')
        append("updated\t").append(updatedAt).append('\n')
        for (p in points) append("point\t").append(p.status.name).append('\t').append(clean(p.goal))
            .append('\t').append(clean(p.note)).append('\n')
    }

    /** Saves the whole task next to the other state files. Never throws: a failed save is logged by the caller. */
    fun save(dir: File): Boolean = runCatching {
        dir.mkdirs()
        File(dir, "$id.task").writeText(toText())
    }.isSuccess

    companion object {
        private fun clean(s: String) = s.replace('\t', ' ').replace('\n', ' ').trim()

        fun load(file: File): TaskState? = runCatching {
            if (!file.exists()) return null
            var id = file.nameWithoutExtension
            var request = ""
            var status = Status.RUNNING
            var started = 0L
            var updated = 0L
            val points = ArrayList<Point>()
            for (line in file.readLines()) {
                val parts = line.split('\t')
                when (parts.getOrNull(0)) {
                    "id" -> id = parts.getOrNull(1) ?: id
                    "request" -> request = parts.getOrNull(1) ?: ""
                    "status" -> status = runCatching { Status.valueOf(parts[1]) }.getOrDefault(Status.PAUSED)
                    "started" -> started = parts.getOrNull(1)?.toLongOrNull() ?: 0L
                    "updated" -> updated = parts.getOrNull(1)?.toLongOrNull() ?: 0L
                    "point" -> {
                        val st = runCatching { PointStatus.valueOf(parts[1]) }.getOrDefault(PointStatus.PENDING)
                        points += Point(parts.getOrNull(2) ?: "", st, parts.getOrNull(3) ?: "")
                    }
                }
            }
            TaskState(id, request, points, status, started, updated)
        }.getOrNull()

        /** Every unfinished task on disk, newest first: what the app offers to resume at launch. */
        fun unfinished(dir: File): List<TaskState> = runCatching {
            (dir.listFiles { f -> f.isFile && f.name.endsWith(".task") } ?: emptyArray())
                .mapNotNull { load(it) }
                .filter { !it.isFinished }
                .sortedByDescending { it.updatedAt }
        }.getOrDefault(emptyList())
    }
}
