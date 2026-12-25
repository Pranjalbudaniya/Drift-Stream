package com.drift.stream.domain.usecase

import com.drift.stream.domain.model.ParsedStream
import com.drift.stream.domain.model.SourceFingerprint

sealed interface ResumeDecider

sealed interface ResumeStep : ResumeDecider {
    data object NotApplicable : ResumeStep

    data object Waiting : ResumeStep

    data class Start(
        val stream: ParsedStream,
    ) : ResumeStep

    data object NotFound : ResumeStep
}

data class ResumeProgress(
    val addonAnswered: Boolean = false,
    val allDone: Boolean = false,
    val waitExpired: Boolean = false,
    val userPicked: Boolean = false,
    val handled: Boolean = false,
)

data class ResumeInput(
    val autoResume: Boolean = true,
    val fingerprint: SourceFingerprint?,
    val streams: List<ParsedStream> = emptyList(),
    val progress: ResumeProgress = ResumeProgress(),
)

fun decideResume(input: ResumeInput): ResumeStep {
    val progress = input.progress
    val notApplicable = !input.autoResume || input.fingerprint == null || progress.userPicked
    if (notApplicable || progress.handled) return ResumeStep.NotApplicable
    val match = matchSource(input.fingerprint, input.streams)
    return when {
        match != null -> ResumeStep.Start(match.stream)
        progress.addonAnswered || progress.allDone || progress.waitExpired -> ResumeStep.NotFound
        else -> ResumeStep.Waiting
    }
}

fun lastUsedKey(
    fingerprint: SourceFingerprint?,
    streams: List<ParsedStream>,
): String? = fingerprint?.let { matchSource(it, streams)?.stream?.key }
