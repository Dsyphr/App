package io.github.dsyphr.data.repo

import android.content.Context

interface PushTokenRegistrar {
    suspend fun register()
}

class AndroidPushTokenRegistrar(
    private val context: Context,
) : PushTokenRegistrar {
    override suspend fun register() {
        PushRepository.registerCurrentToken(context.applicationContext)
    }
}
