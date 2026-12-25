package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.VerificationRequest
import com.example.domain.VerificationStatus
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.SGStatusPill
import com.example.ui.theme.SGColors
import com.example.ui.theme.SumerTheme
import com.example.ui.theme.bidiLtr

/**
 * Modal sheet letting users submit a real verification request and track past decisions.
 * Users can never self-verify; approval is strictly backend-gated to developer admins.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerificationRequestSheet(
    isAlreadyVerified: Boolean,
    requests: List<VerificationRequest>,
    onSubmit: (category: String, reason: String, referenceUrl: String?, (Boolean, String?) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val glass = SumerTheme.glass
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val categories = remember { listOf("creator", "public_figure", "business", "developer", "journalist") }
    var selectedCategory by remember { mutableStateOf("creator") }
    var reason by remember { mutableStateOf("") }
    var referenceUrl by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }

    val hasPending = remember(requests) { requests.any { it.status == VerificationStatus.PENDING } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = glass.glassElevated.copy(alpha = 0.97f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Verified, contentDescription = null, tint = SGColors.VerifiedBlue, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.verification_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = glass.textPrimary,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (isAlreadyVerified) stringResource(R.string.verification_already_desc) else stringResource(R.string.verification_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = glass.textSecondary,
            )

            if (!isAlreadyVerified && !hasPending) {
                Spacer(Modifier.height(14.dp))
                Text(stringResource(R.string.verification_category_label), style = MaterialTheme.typography.labelLarge, color = glass.textSecondary)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(categories) { cat ->
                        val active = selectedCategory == cat
                        FilterChip(
                            selected = active,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.replace("_", " ").replaceFirstChar { it.uppercase() }) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SGColors.VerifiedBlue.copy(alpha = 0.2f),
                                selectedLabelColor = SGColors.VerifiedBlue,
                            ),
                            shape = CircleShape,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                GlassTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = stringResource(R.string.verification_reason_hint),
                    singleLine = false,
                    maxLines = 4,
                    testTag = "verification_reason_input",
                )
                Spacer(Modifier.height(10.dp))
                GlassTextField(
                    value = referenceUrl,
                    onValueChange = { referenceUrl = it },
                    label = stringResource(R.string.verification_url_hint),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    testTag = "verification_url_input",
                )
                Spacer(Modifier.height(14.dp))
                GlassPrimaryButton(
                    text = stringResource(R.string.verification_submit_cta),
                    enabled = reason.trim().length >= 8,
                    loading = submitting,
                    shape = CircleShape,
                    testTag = "verification_submit_button",
                    onClick = {
                        submitting = true
                        onSubmit(
                            selectedCategory,
                            reason.trim(),
                            referenceUrl.trim().takeIf { it.isNotBlank() },
                        ) { ok, err ->
                            submitting = false
                            if (ok) {
                                reason = ""
                                referenceUrl = ""
                                onShowMessage("Verification request submitted.")
                            } else {
                                onShowMessage(err ?: "Unable to submit request.")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (requests.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.verification_history_title), style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                Spacer(Modifier.height(8.dp))
                requests.forEach { req ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = req.category.replace("_", " ").replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelLarge,
                                color = glass.textPrimary,
                            )
                            val pillColor = when (req.status) {
                                VerificationStatus.APPROVED -> glass.online
                                VerificationStatus.REJECTED, VerificationStatus.REVOKED -> glass.destructive
                                else -> glass.warning
                            }
                            SGStatusPill(text = req.status.wireValue.uppercase(), color = pillColor)
                        }
                        if (req.reason.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(req.reason, style = MaterialTheme.typography.bodySmall, color = glass.textSecondary)
                        }
                        if (!req.referenceUrl.isNullOrBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = bidiLtr(req.referenceUrl),
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.textTertiary,
                            )
                        }
                        if (!req.adminNote.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${stringResource(R.string.verification_admin_note)}: ${req.adminNote}",
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.accentSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}
