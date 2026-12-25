package com.example.ui.screens

import android.util.Log
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.IOSSettingsGroup
import com.example.ui.components.IOSSettingsRow
import com.example.ui.components.IOSSwitch
import com.example.ui.theme.SumerTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateChannelSheet(
    isPublishing: Boolean,
    onDismiss: () -> Unit,
    onCreateChannel: (String, String, String, Boolean, (Boolean, String?) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val glass = SumerTheme.glass
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(false) }
    val successMsg = stringResource(R.string.create_success_channel)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = glass.glassElevated.copy(alpha = 0.96f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Campaign,
                contentDescription = null,
                tint = glass.accent,
                modifier = Modifier.size(30.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.create_tab_channel),
                style = MaterialTheme.typography.titleLarge,
                color = glass.textPrimary,
            )
            Spacer(Modifier.height(14.dp))
            GlassTextField(
                value = name,
                onValueChange = { name = it },
                label = stringResource(R.string.create_channel_name),
                testTag = "create_channel_name",
            )
            Spacer(Modifier.height(12.dp))
            GlassTextField(
                value = username,
                onValueChange = { username = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '@' } },
                label = stringResource(R.string.create_channel_username),
                testTag = "create_channel_username",
            )
            Spacer(Modifier.height(12.dp))
            GlassTextField(
                value = description,
                onValueChange = { description = it },
                label = stringResource(R.string.create_channel_desc),
                singleLine = false,
                maxLines = 4,
                testTag = "create_channel_desc",
            )
            Spacer(Modifier.height(12.dp))
            IOSSettingsGroup {
                IOSSettingsRow(
                    title = stringResource(R.string.create_channel_private),
                    trailing = {
                        IOSSwitch(
                            checked = isPrivate,
                            onCheckedChange = { isPrivate = it },
                            activeColor = glass.accent,
                        )
                    },
                )
            }
            Spacer(Modifier.height(16.dp))
            GlassPrimaryButton(
                text = stringResource(R.string.create_channel_cta),
                enabled = name.trim().length >= 2,
                loading = isPublishing,
                shape = CircleShape,
                onClick = {
                    onCreateChannel(name, username, description, isPrivate) { ok, err ->
                        if (ok) {
                            onShowMessage(successMsg)
                            onDismiss()
                        } else {
                            val rawErr = err?.takeIf { it.isNotBlank() } ?: "Channel insert failed."
                            runCatching { Log.e("SumerGramChannel", "Snackbar raw error: $rawErr") }
                            onShowMessage(rawErr)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                testTag = "create_channel_submit",
            )
        }
    }
}
