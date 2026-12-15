package com.discogsimporter.data.auth

interface TokenStore {
    suspend fun read(): String?
    suspend fun write(token: String)
    suspend fun clear()
}

class TokenStorageException : Exception("Secure account storage is unavailable. Reset the saved account and reconnect.")
