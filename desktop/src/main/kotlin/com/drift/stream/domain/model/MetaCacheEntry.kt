package com.drift.stream.domain.model

data class MetaCacheEntry(
    val metaId: String,
    val json: String,
    val fetchedAt: Long,
)
