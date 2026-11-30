package io.github.dsyphr.demo

import android.content.Context
import io.github.dsyphr.data.repo.AccountDeleter
import io.github.dsyphr.data.repo.AuthActions
import io.github.dsyphr.data.repo.AuthSessionSource
import io.github.dsyphr.data.repo.ChatProfileSource
import io.github.dsyphr.data.repo.ChatRepository
import io.github.dsyphr.data.repo.ContactsRepository
import io.github.dsyphr.data.repo.ProfileDirectory
import io.github.dsyphr.data.repo.PushTokenRegistrar
import io.github.dsyphr.data.repo.SafetyRepository
import io.github.dsyphr.data.repo.SettingsAuthSource
import io.github.dsyphr.data.repo.SettingsProfileSource
import io.github.dsyphr.di.AppContainer

/** Seeded, offline container used only by the `demo` build type. */
class DemoAppContainer(context: Context) : AppContainer(context) {
    private val profiles = DemoProfiles()
    private val auth = DemoAuth()

    override val chatRepository: ChatRepository by lazy { DemoChatRepository() }

    override val contactsRepository: ContactsRepository by lazy { DemoContactsRepository() }

    override val authSession: AuthSessionSource get() = auth

    override val settingsAuth: SettingsAuthSource get() = auth

    override val authActions: AuthActions get() = auth

    override val profileSource: ChatProfileSource get() = profiles

    override val profileDirectory: ProfileDirectory get() = profiles

    override val settingsProfile: SettingsProfileSource get() = profiles

    override val pushTokenRegistrar: PushTokenRegistrar get() = DemoPushTokenRegistrar

    override val accountDeleter: AccountDeleter get() = DemoAccountDeleter

    override val safetyRepository: SafetyRepository get() = DemoSafetyRepository

    override val currentUserId: String? get() = auth.currentUserId()
}
