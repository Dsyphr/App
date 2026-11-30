package io.github.dsyphr

import android.app.Application
import io.github.dsyphr.di.AppContainer

open class DsyphrApplication : Application() {
    val container: AppContainer by lazy { createContainer() }

    protected open fun createContainer(): AppContainer = AppContainer(this)
}
