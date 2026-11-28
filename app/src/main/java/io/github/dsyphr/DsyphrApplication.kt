package io.github.dsyphr

import android.app.Application
import io.github.dsyphr.di.AppContainer

class DsyphrApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
