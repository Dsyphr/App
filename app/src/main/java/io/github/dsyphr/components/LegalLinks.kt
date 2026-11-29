package io.github.dsyphr.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign

/** Public Dsyphr pages linked from the app. */
object DsyphrLinks {
    const val PRIVACY = "https://dsyphr.github.io/privacy/"
    const val TERMS = "https://dsyphr.github.io/terms/"
    const val SUPPORT = "https://dsyphr.github.io/support/"
    const val LICENSES = "https://dsyphr.github.io/licenses/"
    const val DELETE_ACCOUNT = "https://dsyphr.github.io/delete-account/"

    fun open(context: Context, url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            Log.w("Dsyphr", "Could not open $url", it)
        }
    }
}

/** Consent line shown on the login screen. */
@Composable
fun LegalFooter(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "By continuing, you agree to our",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { DsyphrLinks.open(context, DsyphrLinks.TERMS) }) {
                Text("Terms", style = MaterialTheme.typography.bodySmall)
            }
            Text("·", color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { DsyphrLinks.open(context, DsyphrLinks.PRIVACY) }) {
                Text("Privacy policy", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
