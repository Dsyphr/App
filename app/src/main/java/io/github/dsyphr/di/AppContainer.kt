package io.github.dsyphr.di

import android.content.Context
import io.github.dsyphr.TranslationManager
import io.github.dsyphr.TranslationProvider
import io.github.dsyphr.data.SupabaseProvider
import io.github.dsyphr.data.repo.AccountDeleter
import io.github.dsyphr.data.repo.AndroidPushTokenRegistrar
import io.github.dsyphr.data.repo.AuthActions
import io.github.dsyphr.data.repo.AuthRepository
import io.github.dsyphr.data.repo.AuthSessionSource
import io.github.dsyphr.data.repo.ChatProfileSource
import io.github.dsyphr.data.repo.ChatRepository
import io.github.dsyphr.data.repo.ContactsRepository
import io.github.dsyphr.data.repo.ProfileDirectory
import io.github.dsyphr.data.repo.ProfileRepository
import io.github.dsyphr.data.repo.PushTokenRegistrar
import io.github.dsyphr.data.repo.SafetyRepository
import io.github.dsyphr.data.repo.SettingsAuthSource
import io.github.dsyphr.data.repo.SettingsProfileSource
import io.github.dsyphr.data.repo.SupabaseAccountRepository
import io.github.dsyphr.data.repo.SupabaseChatRepository
import io.github.dsyphr.data.repo.SupabaseContactsRepository
import io.github.dsyphr.data.repo.SupabaseSafetyRepository
import io.github.dsyphr.update.UpdateManager

/**
 * Manual dependency container. Deliberately small: the app has six screens and
 * a handful of repositories, so Hilt/Koin would cost more than it saves.
 */
open class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    open val chatRepository: ChatRepository by lazy {
        SupabaseChatRepository(SupabaseProvider.supabase)
    }

    open val authRepository: AuthRepository by lazy { AuthRepository() }

    open val authSession: AuthSessionSource get() = authRepository

    open val authActions: AuthActions get() = authRepository

    open val profileRepository: ProfileRepository by lazy { ProfileRepository() }

    open val pushTokenRegistrar: PushTokenRegistrar by lazy {
        AndroidPushTokenRegistrar(appContext)
    }

    open val profileSource: ChatProfileSource get() = profileRepository

    open val profileDirectory: ProfileDirectory get() = profileRepository

    open val settingsProfile: SettingsProfileSource get() = profileRepository

    open val settingsAuth: SettingsAuthSource get() = authRepository

    open val accountDeleter: AccountDeleter by lazy { SupabaseAccountRepository() }

    open val safetyRepository: SafetyRepository by lazy { SupabaseSafetyRepository() }

    open val contactsRepository: ContactsRepository by lazy {
        SupabaseContactsRepository(SupabaseProvider.supabase) {
            SupabaseProvider.currentUserId()
        }
    }

    open val translations: TranslationProvider by lazy {
        TranslationManager.getInstance(appContext)
    }

    open val updateManager: UpdateManager by lazy {
        UpdateManager(appContext, translations) {
            profileSource.currentProfile()?.language
        }
    }

    /** Identity used by screens; demo builds override this without Supabase. */
    open val currentUserId: String? get() = authRepository.currentUserId()
}
