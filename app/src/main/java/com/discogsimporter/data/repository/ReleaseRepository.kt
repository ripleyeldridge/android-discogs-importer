package com.discogsimporter.data.repository

import com.discogsimporter.domain.model.MediaFormat
import com.discogsimporter.domain.model.Release
import com.discogsimporter.domain.model.CollectionAddition
import com.discogsimporter.domain.model.CollectionFolder
import com.discogsimporter.domain.model.ReleaseSearchPage

interface ReleaseRepository {
    suspend fun search(query: String, format: MediaFormat? = null): List<Release>

    suspend fun searchPage(
        query: String,
        format: MediaFormat? = null,
        page: Int = 1,
        perPage: Int = 50,
    ): ReleaseSearchPage

    suspend fun searchBarcode(
        barcode: String,
        format: MediaFormat? = null,
        page: Int = 1,
        perPage: Int = 50,
    ): ReleaseSearchPage

    suspend fun getRelease(releaseId: Long): Release

    suspend fun getCollectionFolders(): List<CollectionFolder>

    /** Each successful call creates a copy; callers must confirm before retrying an uncertain update. */
    suspend fun addToCollection(releaseId: Long, folderId: Long = 1): CollectionAddition
}
