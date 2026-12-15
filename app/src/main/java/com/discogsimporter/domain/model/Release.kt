package com.discogsimporter.domain.model

data class Release(
    val id: Long,
    val title: String,
    val artist: String,
    val format: MediaFormat,
    val year: Int? = null,
    val label: String? = null,
    val catalogNumber: String? = null,
    val formats: Set<MediaFormat> = setOf(format),
    val country: String? = null,
)
