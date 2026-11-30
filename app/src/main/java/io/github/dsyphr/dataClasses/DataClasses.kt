package io.github.dsyphr.dataClasses

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.ui.graphics.vector.ImageVector

data class User(val username: String, val uid: String, val profileImg: ImageVector = Icons.Filled.AccountCircle)

data class UserProfile(val username: String, val email: String)

data class MessageItem(
    val message: String,
    val sender: User,
    val seconds: Long? = 0,
    val originalMessage: String,
    /** English pivot stored with the message, if any. */
    val pivotMessage: String? = null,
    /** Supabase message id. */
    val id: String = "",
    /** True when the recipient has read this message. */
    val read: Boolean = false,
    /** Heuristic flag for a translation that should be checked by the reader. */
    val lowConfidence: Boolean = false,
    /** True when the source message was romanized before translation. */
    val transliterated: Boolean = false,
)
