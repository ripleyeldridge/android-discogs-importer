package com.discogsimporter

import android.app.Application
import com.discogsimporter.data.auth.DiscogsSessions
import com.discogsimporter.data.auth.KeystoreTokenStore

class DiscogsImporterApplication : Application() {
    val sessions by lazy { DiscogsSessions(KeystoreTokenStore(this)) }
}
