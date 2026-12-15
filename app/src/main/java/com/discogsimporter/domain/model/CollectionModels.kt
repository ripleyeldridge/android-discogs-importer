package com.discogsimporter.domain.model

data class CollectionFolder(val id: Long, val name: String, val count: Int)

data class CollectionAddition(val releaseId: Long, val instanceId: Long, val folderId: Long)

data class ReleaseSearchPage(
    val releases: List<Release>,
    val page: Int,
    val pages: Int,
    val perPage: Int,
    /** Discogs total before unsupported formats are filtered from this page. */
    val totalResults: Int,
) {
    val hasNextPage: Boolean get() = page < pages
}
