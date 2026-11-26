package com.personal.padcraft

import android.app.Application
import com.personal.padcraft.data.storage.AssetFileStore
import com.personal.padcraft.data.storage.ConfigJsonRepository
import com.personal.padcraft.system.lifecycle.CrashLogStore
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class PadCraftApp : Application() {

    lateinit var assetStore: AssetFileStore
        private set

    lateinit var repository: ConfigJsonRepository
        private set

    private val backgroundExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        CrashLogStore.record("appScope", throwable)
    }

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + backgroundExceptionHandler)

    override fun onCreate() {
        super.onCreate()
        CrashLogStore.init(this)
        assetStore = AssetFileStore(filesDir)
        repository = ConfigJsonRepository(filesDir, assetStore)
    }
}
