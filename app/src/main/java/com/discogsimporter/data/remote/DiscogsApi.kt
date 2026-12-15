package com.discogsimporter.data.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface DiscogsApi {
    @GET("oauth/identity")
    suspend fun identity(): Response<IdentityDto>

    @GET("database/search")
    suspend fun search(
        @Query("q") query: String? = null,
        @Query("barcode") barcode: String? = null,
        @Query("format") format: String? = null,
        @Query("page") page: Int = 1,
        @Query("per_page") perPage: Int = 50,
        @Query("type") type: String = "release",
    ): Response<SearchResponseDto>

    @GET("releases/{releaseId}")
    suspend fun release(@Path("releaseId") releaseId: Long): Response<ReleaseDto>

    @GET("users/{username}/collection/folders")
    suspend fun folders(@Path("username") username: String): Response<FoldersResponseDto>

    @POST("users/{username}/collection/folders/{folderId}/releases/{releaseId}")
    suspend fun addToCollection(
        @Path("username") username: String,
        @Path("folderId") folderId: Long,
        @Path("releaseId") releaseId: Long,
    ): Response<CollectionAdditionDto>
}
