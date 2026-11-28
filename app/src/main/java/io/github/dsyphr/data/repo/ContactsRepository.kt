package io.github.dsyphr.data.repo

import io.github.dsyphr.data.SupabaseProvider
import io.github.dsyphr.data.model.ContactDto
import io.github.dsyphr.data.model.ContactSummaryDto
import io.github.jan.supabase.postgrest.postgrest

class ContactsRepository {

    private val supabase = SupabaseProvider.supabase

    suspend fun getContacts(): List<ContactSummaryDto> =
        supabase.postgrest.rpc("get_contacts").decodeList()

    suspend fun addContact(contactId: String) {
        val ownerId = SupabaseProvider.currentUserId() ?: return
        supabase.postgrest.from("contacts").insert(
            ContactDto(ownerId = ownerId, contactId = contactId)
        )
    }

    suspend fun removeContact(contactId: String) {
        val ownerId = SupabaseProvider.currentUserId() ?: return
        supabase.postgrest.from("contacts").delete {
            filter {
                eq("owner_id", ownerId)
                eq("contact_id", contactId)
            }
        }
    }
}
