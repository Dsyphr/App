package io.github.dsyphr.data.repo

import io.github.dsyphr.data.model.ContactDto
import io.github.dsyphr.data.model.ContactSummaryDto
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.util.UUID

interface ContactsRepository {
    suspend fun getContacts(): List<ContactSummaryDto>
    suspend fun addContact(contactId: String)
    suspend fun removeContact(contactId: String)

    /** Emits whenever a message may have changed a contact summary. */
    fun observeContactChanges(): Flow<Unit>
}

class SupabaseContactsRepository(
    private val supabase: SupabaseClient,
    private val currentUserId: () -> String?,
) : ContactsRepository {

    override suspend fun getContacts(): List<ContactSummaryDto> =
        supabase.postgrest.rpc("get_contacts").decodeList()

    override suspend fun addContact(contactId: String) {
        val ownerId = currentUserId() ?: return
        supabase.postgrest.from("contacts").insert(
            ContactDto(ownerId = ownerId, contactId = contactId)
        )
    }

    override suspend fun removeContact(contactId: String) {
        val ownerId = currentUserId() ?: return
        supabase.postgrest.from("contacts").delete {
            filter {
                eq("owner_id", ownerId)
                eq("contact_id", contactId)
            }
        }
    }

    override fun observeContactChanges(): Flow<Unit> = flow {
        val channel = supabase.channel("home:${currentUserId()}:${UUID.randomUUID()}")
        val changes = channel.postgresChangeFlow<PostgresAction>("public") {
            table = "messages"
        }
        try {
            channel.subscribe(blockUntilSubscribed = true)
            changes.collect { emit(Unit) }
        } finally {
            withContext(NonCancellable) {
                runCatching { channel.unsubscribe() }
            }
        }
    }
}
