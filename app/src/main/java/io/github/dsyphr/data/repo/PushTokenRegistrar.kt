package io.github.dsyphr.data.repo

import android.content.Context

interface PushTokenRegistrar {
    suspend fun register()
    suspend fun unregister()
}

class AndroidPushTokenRegistrar(
    private val context: Context,
) : PushTokenRegistrar {
    override suspend fun register() {
        PushRepository.registerCurrentToken(context.applicationContext)
    }

    override suspend fun unregister() {
        PushRepository.unregisterCurrentToken(context.applicationContext)
    }
}
