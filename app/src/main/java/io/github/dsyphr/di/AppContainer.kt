package io.github.dsyphr.di

import android.content.Context
import io.github.dsyphr.TranslationManager
import io.github.dsyphr.TranslationProvider
import io.github.dsyphr.data.SupabaseProvider
import io.github.dsyphr.data.repo.ChatProfileSource
import io.github.dsyphr.data.repo.ContactsRepository
import io.github.dsyphr.data.repo.ProfileDirectory
import io.github.dsyphr.data.repo.SupabaseContactsRepository
import io.github.dsyphr.data.repo.ChatRepository
import io.github.dsyphr.data.repo.ProfileRepository
import io.github.dsyphr.data.repo.SupabaseChatRepository

/**
 * Manual dependency container. Deliberately small: the app has six screens and
 * a handful of repositories, so Hilt/Koin would cost more than it saves.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val chatRepository: ChatRepository by lazy {
        SupabaseChatRepository(SupabaseProvider.supabase)
    }

    val profileRepository: ProfileRepository by lazy { ProfileRepository() }

    val profileSource: ChatProfileSource get() = profileRepository

    val profileDirectory: ProfileDirectory get() = profileRepository

    val contactsRepository: ContactsRepository by lazy {
        SupabaseContactsRepository(SupabaseProvider.supabase) {
            SupabaseProvider.currentUserId()
        }
    }

    val translations: TranslationProvider by lazy {
        TranslationManager.getInstance(appContext)
    }
}
