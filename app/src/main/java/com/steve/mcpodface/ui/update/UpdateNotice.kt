package com.steve.mcpodface.ui.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kyant.shapes.RoundedRectangle
import com.steve.mcpodface.data.prefs.SettingsRepository
import com.steve.mcpodface.data.update.AppRelease
import com.steve.mcpodface.data.update.UpdateChecker
import com.steve.mcpodface.ui.components.glass.GlassButton
import com.steve.mcpodface.ui.components.glass.GlassStyle
import com.steve.mcpodface.ui.components.glass.glassCard
import com.steve.mcpodface.ui.theme.AppTheme
import com.steve.mcpodface.ui.theme.Spacing
import com.steve.mcpodface.ui.theme.ThemePreviews
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The "new version" card at the top of Latest (docs/BUILDING.md, Releases). */
@HiltViewModel
class UpdateNoticeViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val updates: UpdateChecker,
) : ViewModel() {

    val update: StateFlow<AppRelease?> = combine(
        settings.settings,
        flow { emit(null); emit(updates.newerRelease(dismissedVersionCode = 0)) },
    ) { s, release ->
        release?.takeIf { it.versionCode != s.dismissedUpdateVersionCode }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun dismiss(versionCode: Int) {
        viewModelScope.launch { settings.update { it.copy(dismissedUpdateVersionCode = versionCode) } }
    }
}

/** Opens the APK link in the browser; Android then offers to install it over this app. */
fun Context.openUpdateDownload(release: AppRelease) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, release.apkUrl.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // No browser: nothing to open it with.
    }
}

@Composable
fun UpdateCard(release: AppRelease, onDownload: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val shape = remember { RoundedRectangle(28.dp) }
    Column(
        modifier.fillMaxWidth().glassCard(shape).padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Text("McPodface ${release.versionName} is available", style = MaterialTheme.typography.titleMedium)
        Text(
            release.notes.ifBlank { "A newer version is ready to download." },
            style = MaterialTheme.typography.bodySmall,
            color = AppTheme.colors.textSecondary,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            GlassButton(onClick = onDownload, style = GlassStyle.Prominent) { Text("Download") }
            GlassButton(onClick = onDismiss) { Text("Dismiss") }
        }
    }
}

@ThemePreviews
@Composable
private fun UpdateCardPreview() {
    AppTheme {
        Surface {
            UpdateCard(
                release = AppRelease(10100, "1.1.0", UpdateChecker.APK_URL, "Faster refresh and a new sleep timer."),
                onDownload = {},
                onDismiss = {},
                modifier = Modifier.padding(Spacing.m),
            )
        }
    }
}
