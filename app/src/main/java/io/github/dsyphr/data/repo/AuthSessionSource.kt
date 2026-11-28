package io.github.dsyphr.data.repo

import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.StateFlow

interface AuthSessionSource {
    val sessionStatus: StateFlow<SessionStatus>
    fun currentUserId(): String?
}
