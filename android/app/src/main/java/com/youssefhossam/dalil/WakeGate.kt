package com.youssefhossam.dalil

/**
 * The one decision that turns model scores into a wake, and the reasons it says no.
 *
 * Accuracy beats sensitivity, by the owner's own rule: a miss costs him saying «دليل» again, a false wake
 * costs him trusting the phone. So every rule here is written to refuse when in doubt, and each refusal
 * carries a reason that goes into the report so the thresholds can be tuned with numbers, not guesses.
 *
 * A wake needs all of these at once:
 *  - a frame at [THRESHOLD] (0.93): a single frame of the word, not a near miss;
 *  - [SUPPORT_FRAMES] frames at [SUPPORT] or better in the last [WINDOW] frames: the whole word, not a click;
 *  - [SPEECH_FRAMES] frames of real speech energy: the voice activity check, so a knock or a hum never counts;
 *  - a near-field voice: a loudness floor on the peak and on the average of the word's frames, which is what
 *    a whisper and a television across the room fail;
 *  - a microphone no other app is recording from (keyboard dictation, a call, a voice note);
 *  - the cooldown since the last wake.
 */
object WakeGate {
    /** How many classifier frames the decision looks back over (80 ms each). */
    const val WINDOW = 16

    const val THRESHOLD = 0.88f
    const val SUPPORT = 0.60f
    const val SUPPORT_FRAMES = 4

    /** Speech energy, in int16 RMS. Below this a frame is room noise. */
    const val SPEECH_RMS = 220.0
    const val SPEECH_FRAMES = 8

    /** A voice close to the phone. A whisper lands far under this; so does a voice from across the room. */
    const val NEAR_FIELD_PEAK_RMS = 450.0
    const val NEAR_FIELD_MEAN_RMS = 280.0

    const val COOLDOWN_MS = 1_500L

    /** One decision, with the reason kept for the report. */
    data class Verdict(val fire: Boolean, val why: String, val confidence: Float)

    fun decide(
        scores: List<Float>,
        rms: List<Double>,
        sinceLastFireMs: Long,
        micBusy: String? = null,
        /** Calibrated from this person's own voice; the constants above are only the starting point. */
        peakFloor: Double = NEAR_FIELD_PEAK_RMS,
        meanFloor: Double = NEAR_FIELD_MEAN_RMS,
    ): Verdict {
        val recent = scores.takeLast(WINDOW)
        val levels = rms.takeLast(WINDOW)
        val peak = recent.maxOrNull() ?: 0f
        if (recent.size < WINDOW / 2) return Verdict(false, "لسه بيسمع", peak)
        if (peak < THRESHOLD) return Verdict(false, "الثقة قليلة", peak)
        if (micBusy != null) return Verdict(false, "المايك مع $micBusy", peak)
        if (sinceLastFireMs < COOLDOWN_MS) return Verdict(false, "قريب من تفعيل قبله", peak)
        val support = recent.count { it >= SUPPORT }
        if (support < SUPPORT_FRAMES) return Verdict(false, "الكلمة ناقصة ($support إطار)", peak)
        val speech = levels.count { it >= SPEECH_RMS }
        if (speech < SPEECH_FRAMES) return Verdict(false, "مفيش كلام واضح ($speech إطار)", peak)
        val wordLevels = levels.filterIndexed { i, _ -> (recent.getOrNull(i) ?: 0f) >= SUPPORT }
        val wordPeak = wordLevels.maxOrNull() ?: 0.0
        val wordMean = if (wordLevels.isEmpty()) 0.0 else wordLevels.average()
        if (wordPeak < peakFloor) return Verdict(false, "صوت بعيد أو همس (${wordPeak.toInt()})", peak)
        if (wordMean < meanFloor) return Verdict(false, "طاقة قليلة (${wordMean.toInt()})", peak)
        return Verdict(true, "واضحة", peak)
    }
}
