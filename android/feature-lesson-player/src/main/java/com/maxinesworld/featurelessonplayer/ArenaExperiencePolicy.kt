package com.maxinesworld.featurelessonplayer

internal data class ArenaCopy(
    val isFilipino: Boolean,
    val correctHeader: String,
    val clueHeader: String,
    val correctTtsPrefix: String,
    val clueTtsPrefix: String,
    val hintFallback: String,
    val checkAnswer: String,
    val nextQuestion: String,
    val finishQuiz: String,
    val retry: String,
    val reviewClues: String,
    val ttsLanguage: String,
    val optionSpeechPrefix: String,
    val listen: String,
    val readExplanation: String,
    val hint: String,
    val hideHint: String,
    val voiceUnavailable: String,
)

internal fun isFilipinoArena(language: String?): Boolean {
    val value = language.orEmpty().trim().lowercase()
    return value == "fil" || value.startsWith("fil-") || value == "filipino" || value == "tagalog"
}

internal fun arenaCopy(language: String?): ArenaCopy {
    val filipino = isFilipinoArena(language)
    return if (filipino) ArenaCopy(
        true, "Tama! Napakagaling!", "Pahiwatig ni Milo:", "Tama! ", "Pahiwatig ni Milo: ",
        "Basahing mabuti ang bawat pagpipilian at alisin ang mga hindi tumutugma sa tanong.",
        "Tingnan ang Sagot", "Susunod na tanong", "Tapusin ang pagsusulit", "Muling subukan",
        "Balikan ang mga pahiwatig", "fil-PH", "Sagot", "Pakinggan", "Basahin ang Paliwanag",
        "Pahiwatig", "Itago ang Pahiwatig",
        "Walang boses na naka-install para sa Filipino. Basahin natin nang sabay!",
    ) else ArenaCopy(
        false, "Correct! Awesome job!", "Milo's learning clue:", "Correct! ", "Milo's Learning Clue: ",
        "Read each choice carefully and eliminate options that do not match the question requirements!",
        "Check Answer", "Next question", "Finish quiz", "Try Again", "Review clues", "en-US", "Option", "Listen",
        "Read Explanation", "Hint", "Hide Hint",
        "No voice is installed for this language. Let's read it together!",
    )
}

internal enum class ArenaSoundEffect { CORRECT, ENCOURAGEMENT, CELEBRATION }
internal fun arenaAnswerSound(isSubmitted: Boolean, isCorrect: Boolean): ArenaSoundEffect? =
    if (!isSubmitted) null else if (isCorrect) ArenaSoundEffect.CORRECT else ArenaSoundEffect.ENCOURAGEMENT

internal data class ArenaCompletionState(
    val message: String,
    val showRetry: Boolean,
    val showReviewClues: Boolean,
    val showMasteryRewards: Boolean,
    val soundEffect: ArenaSoundEffect,
)

internal fun arenaCompletionState(isPassed: Boolean, isFilipino: Boolean) = ArenaCompletionState(
    message = when {
        isPassed && isFilipino -> "Napakagaling! Ganap mo nang natutuhan ang hamon!"
        isPassed -> "Amazing work! You mastered this challenge!"
        isFilipino -> "Magaling na pagsisikap! Sa bawat subok, lalo kang gumagaling!"
        else -> "Great effort! Every try makes you stronger!"
    },
    showRetry = !isPassed,
    showReviewClues = !isPassed,
    showMasteryRewards = isPassed,
    soundEffect = if (isPassed) ArenaSoundEffect.CELEBRATION else ArenaSoundEffect.ENCOURAGEMENT,
)

internal fun sanctuaryTokensDescription(language: String?) =
    if (isFilipinoArena(language)) "Mga token ng santuwaryo" else "Sanctuary tokens"

internal fun sanctuaryGainedDescription(language: String?, piece: String) =
    if (isFilipinoArena(language)) "Nagkaroon ng bagong gamit ang santuwaryo ni Milo: $piece"
    else "Milo's sanctuary gained: $piece"
