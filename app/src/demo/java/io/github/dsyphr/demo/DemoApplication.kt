package io.github.dsyphr.demo

import io.github.dsyphr.DsyphrApplication
import io.github.dsyphr.di.AppContainer

/** Screenshot-only application; never selected by debug or release builds. */
class DemoApplication : DsyphrApplication() {
    override fun createContainer(): AppContainer = DemoAppContainer(this)
}
