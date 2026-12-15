package com.discogsimporter.data.repository

import com.discogsimporter.data.remote.DiscogsApi
import com.discogsimporter.data.remote.DiscogsException
import com.discogsimporter.data.remote.SearchReleaseDto
import com.discogsimporter.domain.model.CollectionAddition
import com.discogsimporter.domain.model.CollectionFolder
import com.discogsimporter.domain.model.MediaFormat
import com.discogsimporter.domain.model.Release
import com.discogsimporter.domain.model.ReleaseSearchPage
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import retrofit2.Response

class DiscogsReleaseRepository(private val api: DiscogsApi) : ReleaseRepository {
    override suspend fun search(query: String, format: MediaFormat?): List<Release> =
        searchPage(query, format).releases

    override suspend fun searchPage(
        query: String,
        format: MediaFormat?,
        page: Int,
        perPage: Int,
    ): ReleaseSearchPage {
        require(query.isNotBlank()) { "Search query must not be blank" }
        return search(query.trim(), null, format, page, perPage)
    }

    override suspend fun searchBarcode(
        barcode: String,
        format: MediaFormat?,
        page: Int,
        perPage: Int,
    ): ReleaseSearchPage {
        val normalized = barcode.filterNot { it.isWhitespace() || it == '-' }
        require(normalized.length in setOf(8, 12, 13, 14) && normalized.all { it in '0'..'9' }) {
            "Barcode must contain 8, 12, 13, or 14 digits"
        }
        return search(null, normalized, format, page, perPage)
    }

    private suspend fun search(
        query: String?,
        barcode: String?,
        format: MediaFormat?,
        page: Int,
        perPage: Int,
    ): ReleaseSearchPage {
        require(page > 0) { "Page must be positive" }
        require(perPage in 1..100) { "Page size must be between 1 and 100" }
        return request {
            val response = api.search(query, barcode, format?.discogsValue, page, perPage).requiredBody()
            ReleaseSearchPage(
                releases = response.results
                    .filter { it.type == "release" }
                    .mapNotNull { it.toRelease(format) }
                    .distinctBy { it.id },
                page = response.pagination.page,
                pages = response.pagination.pages,
                perPage = response.pagination.perPage,
                totalResults = response.pagination.items,
            )
        }
    }

    override suspend fun getRelease(releaseId: Long): Release {
        require(releaseId > 0) { "Release ID must be positive" }
        return request {
            val release = api.release(releaseId).requiredBody()
            val formats = supportedFormats(release.formats.map { it.name })
            Release(
                id = release.id,
                title = release.title,
                artist = buildString {
                    release.artists.forEachIndexed { index, artist ->
                        append(artist.name)
                        if (index < release.artists.lastIndex) {
                            append(" ").append(artist.join.ifBlank { "," }).append(" ")
                        }
                    }
                },
                format = formats.firstOrNull() ?: throw DiscogsException.UnsupportedFormat(),
                formats = formats,
                year = release.year?.takeIf { it > 0 },
                label = release.labels.firstOrNull()?.name,
                catalogNumber = release.labels.firstOrNull()?.catno,
                country = release.country,
            )
        }
    }

    override suspend fun getCollectionFolders(): List<CollectionFolder> = request {
        val username = api.identity().requiredBody().username
        api.folders(username).requiredBody().folders.filter { it.id > 0 }.map {
            CollectionFolder(it.id, it.name, it.count)
        }
    }

    override suspend fun addToCollection(releaseId: Long, folderId: Long): CollectionAddition {
        require(releaseId > 0) { "Release ID must be positive" }
        require(folderId > 0) { "Folder 0 is read-only; choose a writable folder" }
        // Resolve identity each time so changed credentials cannot reuse another account's username.
        val username = request { api.identity().requiredBody().username }
        return request(mutation = true) {
            val added = api.addToCollection(username, folderId, releaseId).requiredBody()
            if (added.instanceId <= 0) throw DiscogsException.InvalidResponse()
            CollectionAddition(releaseId, added.instanceId, folderId)
        }
    }

    private fun SearchReleaseDto.toRelease(requestedFormat: MediaFormat?): Release? {
        val formats = supportedFormats(format)
        val primary = requestedFormat?.takeIf { it in formats }
            ?: formats.firstOrNull() ?: return null
        if (requestedFormat != null && requestedFormat !in formats) return null
        // Search results combine artist and title; release details are authoritative.
        val separator = title.indexOf(" - ")
        return Release(
            id = id,
            artist = if (separator >= 0) title.substring(0, separator) else "",
            title = if (separator >= 0) title.substring(separator + 3) else title,
            format = primary,
            formats = formats,
            year = year?.toIntOrNull()?.takeIf { it > 0 },
            label = label.firstOrNull(),
            catalogNumber = catno,
            country = country,
        )
    }

    private fun supportedFormats(names: List<String>): Set<MediaFormat> =
        names.mapNotNull { name ->
            MediaFormat.entries.firstOrNull { it.discogsValue.equals(name, ignoreCase = true) }
        }.toSet()

    private fun <T> Response<T>.requiredBody(): T {
        if (!isSuccessful) throw HttpException(this)
        return body() ?: throw DiscogsException.InvalidResponse()
    }

    private suspend fun <T> request(mutation: Boolean = false, block: suspend () -> T): T {
        try {
            return block()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: DiscogsException) {
            throw if (mutation && exception is DiscogsException.InvalidResponse) {
                DiscogsException.CollectionUpdateUncertain()
            } else {
                exception
            }
        } catch (exception: HttpException) {
            val retryAfter = exception.response()?.headers()?.get("Retry-After")
                ?.toLongOrNull()?.coerceAtLeast(0)
            exception.response()?.errorBody()?.close()
            throw when (exception.code()) {
                401 -> DiscogsException.AuthenticationRequired()
                403 -> DiscogsException.Forbidden()
                404 -> DiscogsException.NotFound()
                429 -> DiscogsException.RateLimited(retryAfter)
                in 500..599 -> if (mutation) DiscogsException.CollectionUpdateUncertain()
                    else DiscogsException.Http(exception.code())
                else -> DiscogsException.Http(exception.code())
            }
        } catch (exception: SerializationException) {
            throw if (mutation) DiscogsException.CollectionUpdateUncertain()
                else DiscogsException.InvalidResponse()
        } catch (exception: IOException) {
            throw if (mutation) DiscogsException.CollectionUpdateUncertain()
                else DiscogsException.Network()
        }
    }
}
