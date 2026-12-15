package com.discogsimporter.data.remote

import java.io.IOException

/** Safe messages deliberately exclude credentials, response bodies, and request URLs. */
sealed class DiscogsException(message: String) : IOException(message) {
    class AuthenticationRequired : DiscogsException("Connect your Discogs account to continue.")
    class Forbidden : DiscogsException("Discogs denied access to this resource.")
    class NotFound : DiscogsException("The requested Discogs resource was not found.")
    class RateLimited(val retryAfterSeconds: Long?) :
        DiscogsException("Discogs request limit reached. Please try again later.")
    class Http(val statusCode: Int) : DiscogsException("Discogs returned HTTP $statusCode.")
    class Network : DiscogsException("Unable to reach Discogs. Check your connection.")
    class InvalidResponse : DiscogsException("Discogs returned an invalid response.")
    class UnsupportedFormat : DiscogsException("This release is not vinyl, cassette, or CD.")
    class CollectionUpdateUncertain :
        DiscogsException("The collection update could not be confirmed. Check Discogs before retrying.")
}
