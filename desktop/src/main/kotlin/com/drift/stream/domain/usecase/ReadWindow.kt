package com.drift.stream.domain.usecase

data class ReadWindow(
    val position: Long,
    val lastSeenMs: Long,
)
