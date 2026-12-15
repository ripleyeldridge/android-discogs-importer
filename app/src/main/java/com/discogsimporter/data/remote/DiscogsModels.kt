package com.discogsimporter.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class IdentityDto(val id: Long, val username: String)

@Serializable
data class PaginationDto(
    val page: Int = 1,
    val pages: Int = 1,
    @SerialName("per_page") val perPage: Int = 50,
    val items: Int = 0,
)

@Serializable
data class SearchResponseDto(
    val pagination: PaginationDto,
    val results: List<SearchReleaseDto>,
)

@Serializable
data class SearchReleaseDto(
    val id: Long,
    val title: String,
    val type: String = "release",
    val format: List<String> = emptyList(),
    val year: String? = null,
    val label: List<String> = emptyList(),
    val catno: String? = null,
    val country: String? = null,
    @SerialName("cover_image") val coverImage: String? = null,
)

@Serializable
data class ReleaseDto(
    val id: Long,
    val title: String,
    val artists: List<ArtistDto> = emptyList(),
    val formats: List<FormatDto> = emptyList(),
    val labels: List<LabelDto> = emptyList(),
    val year: Int? = null,
    val country: String? = null,
)

@Serializable
data class ArtistDto(val name: String, val join: String = "")

@Serializable
data class FormatDto(val name: String)

@Serializable
data class LabelDto(val name: String, val catno: String? = null)

@Serializable
data class FoldersResponseDto(val folders: List<FolderDto>)

@Serializable
data class FolderDto(val id: Long, val name: String, val count: Int = 0)

@Serializable
data class CollectionAdditionDto(@SerialName("instance_id") val instanceId: Long)
