package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.computeInitials
import com.example.ui.components.AppLogoBadge
import com.example.ui.components.ExecutiveCard
import com.example.ui.components.SavedStatusPill
import com.example.ui.theme.AmberDark
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.AmberSoftBorder
import com.example.ui.theme.EmeraldDark
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.EmeraldSoftBorder
import com.example.ui.theme.IndigoDark
import com.example.ui.theme.IndigoPrimary
import com.example.ui.theme.IndigoSoft
import com.example.ui.theme.IndigoSoftBorder
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoseError
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate500
import com.example.ui.theme.Slate600
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate900
import com.example.ui.theme.SlateBackground
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateSurfaceMuted

@Composable
fun ProfileScreen(
    uiState: AcademicUiState,
    onSaveProfile: (name: String, studentId: String, branch: String, email: String) -> Unit,
    onToggleAutoSend: (Boolean) -> Unit,
    onSendCurrentReportNow: () -> Unit,
    onFlushOutboxNow: () -> Unit,
    onClearOutbox: () -> Unit,
    onExportJsonBackup: () -> Unit,
    onRestoreJsonBackup: () -> Unit,
    onSignOut: () -> Unit,
    isSigningOut: Boolean = false,
    modifier: Modifier = Modifier
) {
    val profile = uiState.studentProfile
    val focusManager = LocalFocusManager.current
    var nameInput by remember(profile.name) { mutableStateOf(profile.name) }
    var idInput by remember(profile.studentId) { mutableStateOf(profile.studentId) }
    var branchInput by remember(profile.branch) { mutableStateOf(profile.branch) }
    var emailInput by remember(profile.email) { mutableStateOf(profile.email) }

    LaunchedEffect(profile.name, profile.studentId, profile.branch, profile.email) {
        nameInput = profile.name
        idInput = profile.studentId
        branchInput = profile.branch
        emailInput = profile.email
    }

    val liveInitials = computeInitials(nameInput)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(SlateBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Header
            item(key = "profile_top_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        AppLogoBadge(size = 40.dp)
                        Column {
                            Text(
                                text = "Profile",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Slate900
                            )
                            Text(
                                text = "Student Identity, Reports & Backup",
                                style = MaterialTheme.typography.bodySmall,
                                color = Slate500
                            )
                        }
                    }

                    SavedStatusPill(visible = uiState.showSavedBadge)
                }
            }

            // Profile Header Card with Circular Avatar Initials
            item(key = "profile_header_card") {
                ExecutiveCard(contentPadding = PaddingValues(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            Color(0xFF4F46E5),
                                            Color(0xFF312E81)
                                        )
                                    )
                                )
                                .border(2.dp, IndigoSoftBorder, CircleShape)
                                .testTag("profile_avatar_initials")
                        ) {
                            Text(
                                text = liveInitials,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = PureWhite
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = nameInput.trim().ifBlank { "Student Profile" },
                                style = MaterialTheme.typography.titleLarge,
                                color = Slate900,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "ID: ${idInput.trim().ifBlank { "Not set" }}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Slate600,
                                    fontWeight = FontWeight.Medium
                                )
                                Surface(
                                    color = IndigoSoft,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, IndigoSoftBorder)
                                ) {
                                    Text(
                                        text = branchInput.trim().ifBlank { "Branch" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = IndigoDark,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (emailInput.isNotBlank()) {
                                Text(
                                    text = emailInput.trim(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Slate500,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Student Details Form Card
            item(key = "student_details_form") {
                ExecutiveCard(contentPadding = PaddingValues(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Badge,
                                contentDescription = null,
                                tint = IndigoPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Student Details",
                                style = MaterialTheme.typography.titleMedium,
                                color = Slate900
                            )
                        }

                        ProfileFormField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = "Full Name",
                            placeholder = "e.g. Surya Ponna",
                            capitalization = KeyboardCapitalization.Words,
                            testTag = "profile_name_input"
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ProfileFormField(
                                value = idInput,
                                onValueChange = { idInput = it },
                                label = "Student ID",
                                placeholder = "e.g. N210456",
                                capitalization = KeyboardCapitalization.Characters,
                                testTag = "profile_id_input",
                                modifier = Modifier.weight(1f)
                            )
                            ProfileFormField(
                                value = branchInput,
                                onValueChange = { branchInput = it },
                                label = "Branch",
                                placeholder = "e.g. CSE",
                                capitalization = KeyboardCapitalization.Characters,
                                testTag = "profile_branch_input",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        ProfileFormField(
                            value = emailInput,
                            onValueChange = { emailInput = it },
                            label = "Recipient Email",
                            placeholder = "student@example.com",
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done,
                            testTag = "profile_email_input"
                        )

                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                onSaveProfile(nameInput, idInput, branchInput, emailInput)
                            },
                            enabled = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = IndigoPrimary,
                                contentColor = PureWhite
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("save_profile_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Save,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Save Profile", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Email Report Controls Card
            item(key = "email_report_controls") {
                ExecutiveCard(contentPadding = PaddingValues(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Email,
                                    contentDescription = null,
                                    tint = IndigoPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Email Report Controls",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Slate900
                                )
                            }

                            Surface(
                                color = if (uiState.isNetworkAvailable) EmeraldSoft else AmberSoft,
                                shape = CircleShape,
                                border = BorderStroke(
                                    1.dp,
                                    if (uiState.isNetworkAvailable) EmeraldSoftBorder else AmberSoftBorder
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (uiState.isNetworkAvailable) {
                                            Icons.Outlined.CloudQueue
                                        } else {
                                            Icons.Outlined.CloudOff
                                        },
                                        contentDescription = null,
                                        tint = if (uiState.isNetworkAvailable) EmeraldDark else AmberDark,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (uiState.isNetworkAvailable) "Online" else "Offline",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (uiState.isNetworkAvailable) EmeraldDark else AmberDark,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Auto-Send Toggle Row
                        Surface(
                            color = SlateSurfaceMuted,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp)
                                ) {
                                    Text(
                                        text = "Auto-Send Email Report",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Slate900
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Sends marks automatically when a Semester SGPA or Academic Year is completed.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Slate500
                                    )
                                }
                                Switch(
                                    checked = profile.autoSendEnabled,
                                    onCheckedChange = onToggleAutoSend,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = PureWhite,
                                        checkedTrackColor = EmeraldPrimary,
                                        uncheckedThumbColor = PureWhite,
                                        uncheckedTrackColor = Slate400
                                    ),
                                    modifier = Modifier.testTag("auto_send_email_switch")
                                )
                            }
                        }

                        // Send Current Report Now Button
                        Button(
                            onClick = onSendCurrentReportNow,
                            enabled = !uiState.isSendingEmail,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("send_current_report_button")
                        ) {
                            if (uiState.isSendingEmail) {
                                CircularProgressIndicator(
                                    color = PureWhite,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sending Report...", fontWeight = FontWeight.SemiBold)
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Send Current Report Now", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        // Offline Outbox Queue Status
                        if (uiState.emailOutboxQueue.isNotEmpty()) {
                            Surface(
                                color = AmberSoft.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, AmberSoftBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("email_outbox_queue_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Offline Outbox (${uiState.emailOutboxQueue.size} queued)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = AmberDark,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            TextButton(
                                                onClick = onFlushOutboxNow,
                                                enabled = !uiState.isSendingEmail,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier.testTag("flush_outbox_button")
                                            ) {
                                                Text(
                                                    text = "Retry Now",
                                                    color = IndigoPrimary,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            TextButton(
                                                onClick = onClearOutbox,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                modifier = Modifier.testTag("clear_outbox_button")
                                            ) {
                                                Text(
                                                    text = "Clear",
                                                    color = RoseError,
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            }
                                        }
                                    }
                                    uiState.emailOutboxQueue.take(3).forEach { queued ->
                                        Text(
                                            text = "• ${queued.triggerLabel} → ${queued.toEmail}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Slate700,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Offline Outbox Queue: 0 pending • Queued reports send automatically when internet reconnects.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Slate500
                            )
                        }
                    }
                }
            }

            // Local JSON Backup & Restore Card
            item(key = "local_json_backup_card") {
                ExecutiveCard(contentPadding = PaddingValues(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Local JSON Backup & Restore",
                            style = MaterialTheme.typography.titleMedium,
                            color = Slate900
                        )
                        Text(
                            text = "Export all Academic Years, subjects, marks, grades, and profile settings to a local JSON file or restore from an existing backup.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate500
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onExportJsonBackup,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, IndigoSoftBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("export_json_backup_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = null,
                                    tint = IndigoPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Export JSON",
                                    color = IndigoPrimary,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = onRestoreJsonBackup,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, EmeraldSoftBorder),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("restore_json_backup_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.UploadFile,
                                    contentDescription = null,
                                    tint = EmeraldDark,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Restore JSON",
                                    color = EmeraldDark,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Account & Cloud Sync Sign Out Card
            item(key = "account_cloud_sync_card") {
                ExecutiveCard(contentPadding = PaddingValues(18.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VerifiedUser,
                                contentDescription = null,
                                tint = IndigoPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Cloud Account",
                                style = MaterialTheme.typography.titleMedium,
                                color = Slate900
                            )
                        }

                        Surface(
                            color = SlateSurfaceMuted,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SlateBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Signed in as",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Slate500
                                )
                                Text(
                                    text = uiState.signedInEmail.ifBlank { "Google Account" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Slate900,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("signed_in_email_text")
                                )
                                Text(
                                    text = if (uiState.isNetworkAvailable) {
                                        "Cloud Firestore sync active (offline cache enabled)"
                                    } else {
                                        "Offline mode active • Changes sync automatically when reconnected"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (uiState.isNetworkAvailable) EmeraldDark else AmberDark
                                )
                            }
                        }

                        if (!uiState.cloudSyncError.isNullOrBlank()) {
                            Text(
                                text = "Sync notice: ${uiState.cloudSyncError}",
                                style = MaterialTheme.typography.bodySmall,
                                color = RoseError
                            )
                        }

                        OutlinedButton(
                            onClick = onSignOut,
                            enabled = !isSigningOut,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RoseError.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("sign_out_button")
                        ) {
                            if (isSigningOut) {
                                CircularProgressIndicator(
                                    color = RoseError,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Signing Out…", color = RoseError, fontWeight = FontWeight.SemiBold)
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Logout,
                                    contentDescription = null,
                                    tint = RoseError,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Sign Out",
                                    color = RoseError,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            item(key = "profile_bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun ProfileFormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    testTag: String,
    modifier: Modifier = Modifier,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder, color = Slate400) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            capitalization = capitalization,
            keyboardType = keyboardType,
            imeAction = imeAction
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = IndigoPrimary,
            unfocusedBorderColor = SlateBorder,
            focusedContainerColor = SlateBackground,
            unfocusedContainerColor = SlateBackground
        ),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}
