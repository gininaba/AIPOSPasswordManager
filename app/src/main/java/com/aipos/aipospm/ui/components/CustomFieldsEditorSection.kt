package com.aipos.aipospm.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShortText
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.aipos.aipospm.data.CustomFieldType
import com.aipos.aipospm.data.EntryFieldCodec
import com.aipos.aipospm.data.VaultCustomField
import com.aipos.aipospm.ui.theme.semanticColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Editable Custom Fields section for Add/Edit Password & API Key screens (#35).
 * Caller MUST hold [fields] in volatile `remember` (never `rememberSaveable`) so
 * unencrypted custom field values are never persisted to `savedInstanceState`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomFieldsEditorSection(
    fields: List<VaultCustomField>,
    onFieldsChange: (List<VaultCustomField>) -> Unit,
    modifier: Modifier = Modifier
) {
    var showAddTypeDialog by remember { mutableStateOf(false) }
    var datePickerTargetIndex by remember { mutableStateOf<Int?>(null) }
    val revealedMap = remember { mutableStateMapOf<Int, Boolean>() }

    // Type picker dialog for adding a new custom field
    if (showAddTypeDialog) {
        AlertDialog(
            onDismissRequest = { showAddTypeDialog = false },
            title = { Text("Add Custom Field") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "All custom field labels and values are encrypted at rest with AES-256-GCM.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    CustomFieldType.entries.forEach { fieldType ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (fields.size < EntryFieldCodec.MAX_CUSTOM_FIELDS) {
                                        onFieldsChange(
                                            fields + VaultCustomField(
                                                label = "",
                                                value = "",
                                                type = fieldType
                                            )
                                        )
                                    }
                                    showAddTypeDialog = false
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = customFieldTypeIcon(fieldType),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = fieldType.displayName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = customFieldTypeSubtitle(fieldType),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAddTypeDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Material 3 offline DatePickerDialog for CustomFieldType.DATE
    val activeDateIndex = datePickerTargetIndex
    if (activeDateIndex != null && activeDateIndex in fields.indices) {
        val currentValue = fields[activeDateIndex].value
        val initialMillis = remember(currentValue) { parseIsoDateToUtcMillis(currentValue) }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { datePickerTargetIndex = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = datePickerState.selectedDateMillis
                        if (selectedMillis != null && activeDateIndex in fields.indices) {
                            val formatted = formatUtcMillisToIsoDate(selectedMillis)
                            val updated = fields.toMutableList()
                            updated[activeDateIndex] = updated[activeDateIndex].copy(value = formatted)
                            onFieldsChange(updated)
                        }
                        datePickerTargetIndex = null
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { datePickerTargetIndex = null }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    IncognitoInputContainer {
        Column(modifier = modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (fields.isNotEmpty()) "Custom Fields (${fields.size})" else "Custom Fields",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Encrypted at rest",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                }
                TextButton(
                    onClick = { showAddTypeDialog = true },
                    enabled = fields.size < EntryFieldCodec.MAX_CUSTOM_FIELDS
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Field")
                }
            }

            if (fields.isEmpty()) {
                Text(
                    text = "Store extra structured details like Support PINs, Member IDs, Expiry Dates, or Recovery Phones — all encrypted at rest.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    fields.forEachIndexed { index, field ->
                        val isHiddenType = field.type == CustomFieldType.HIDDEN
                        val isRevealed = revealedMap[index] == true

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Type pill (tapping cycles Text -> Hidden -> Date -> Phone)
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                val allTypes = CustomFieldType.entries
                                                val nextType = allTypes[(allTypes.indexOf(field.type) + 1) % allTypes.size]
                                                val updated = fields.toMutableList()
                                                updated[index] = field.copy(type = nextType)
                                                onFieldsChange(updated)
                                            },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = customFieldTypeIcon(field.type),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = field.type.displayName,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }

                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                if (index > 0) {
                                                    val updated = fields.toMutableList()
                                                    val item = updated.removeAt(index)
                                                    updated.add(index - 1, item)
                                                    val prevReveal = revealedMap[index - 1]
                                                    val currReveal = revealedMap[index]
                                                    if (currReveal != null) revealedMap[index - 1] = currReveal else revealedMap.remove(index - 1)
                                                    if (prevReveal != null) revealedMap[index] = prevReveal else revealedMap.remove(index)
                                                    onFieldsChange(updated)
                                                }
                                            },
                                            enabled = index > 0,
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowUp,
                                                contentDescription = "Move field up",
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                if (index < fields.lastIndex) {
                                                    val updated = fields.toMutableList()
                                                    val item = updated.removeAt(index)
                                                    updated.add(index + 1, item)
                                                    val nextReveal = revealedMap[index + 1]
                                                    val currReveal = revealedMap[index]
                                                    if (currReveal != null) revealedMap[index + 1] = currReveal else revealedMap.remove(index + 1)
                                                    if (nextReveal != null) revealedMap[index] = nextReveal else revealedMap.remove(index)
                                                    onFieldsChange(updated)
                                                }
                                            },
                                            enabled = index < fields.lastIndex,
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowDown,
                                                contentDescription = "Move field down",
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                val updated = fields.toMutableList()
                                                updated.removeAt(index)
                                                revealedMap.clear()
                                                onFieldsChange(updated)
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "Remove custom field",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = field.label,
                                    onValueChange = { newLabel ->
                                        val updated = fields.toMutableList()
                                        updated[index] = field.copy(label = newLabel)
                                        onFieldsChange(updated)
                                    },
                                    label = { Text("Label") },
                                    placeholder = { Text(customFieldLabelPlaceholder(field.type)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                                    shape = RoundedCornerShape(10.dp)
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                OutlinedTextField(
                                    value = field.value,
                                    onValueChange = { newValue ->
                                        val updated = fields.toMutableList()
                                        updated[index] = field.copy(value = newValue)
                                        onFieldsChange(updated)
                                    },
                                    label = { Text("Value") },
                                    placeholder = { Text(customFieldValuePlaceholder(field.type)) },
                                    singleLine = field.type != CustomFieldType.TEXT,
                                    maxLines = if (field.type == CustomFieldType.TEXT) 3 else 1,
                                    modifier = Modifier.fillMaxWidth(),
                                    visualTransformation = if (isHiddenType && !isRevealed) {
                                        PasswordVisualTransformation()
                                    } else {
                                        VisualTransformation.None
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = when (field.type) {
                                            CustomFieldType.HIDDEN -> KeyboardType.Password
                                            CustomFieldType.PHONE -> KeyboardType.Phone
                                            CustomFieldType.DATE -> KeyboardType.Ascii
                                            CustomFieldType.TEXT -> KeyboardType.Text
                                        },
                                        autoCorrectEnabled = false
                                    ),
                                    trailingIcon = when (field.type) {
                                        CustomFieldType.HIDDEN -> {
                                            {
                                                IconButton(onClick = { revealedMap[index] = !isRevealed }) {
                                                    Icon(
                                                        imageVector = if (isRevealed) Icons.Default.VisibilityOff
                                                        else Icons.Default.Visibility,
                                                        contentDescription = if (isRevealed) "Hide value" else "Show value"
                                                    )
                                                }
                                            }
                                        }
                                        CustomFieldType.DATE -> {
                                            {
                                                IconButton(onClick = { datePickerTargetIndex = index }) {
                                                    Icon(
                                                        imageVector = Icons.Default.CalendarToday,
                                                        contentDescription = "Pick date from calendar"
                                                    )
                                                }
                                            }
                                        }
                                        else -> null
                                    },
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Read-only Custom Fields detail card for PasswordDetailScreen and ApiKeyDetailScreen (#35).
 * Masks [CustomFieldType.HIDDEN] values by default with per-row Show/Hide toggles and provides
 * 1-tap Copy (30s sensitive clipboard auto-clear handled by [onCopyField]).
 */
@Composable
fun CustomFieldsDetailCard(
    fields: List<VaultCustomField>,
    onCopyField: (label: String, value: String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (fields.isEmpty()) return

    val semantic = MaterialTheme.semanticColors
    val revealedMap = remember(fields) { mutableStateMapOf<Int, Boolean>() }
    var copiedIndex by remember(fields) { mutableStateOf<Int?>(null) }

    LaunchedEffect(copiedIndex) {
        if (copiedIndex != null) {
            kotlinx.coroutines.delay(1500)
            copiedIndex = null
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Custom Fields",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "Encrypted",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            fields.forEachIndexed { index, field ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                }

                val isHidden = field.type == CustomFieldType.HIDDEN
                val isRevealed = revealedMap[index] == true
                val isCopied = copiedIndex == index

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = customFieldTypeIcon(field.type),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = field.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isHidden && !isRevealed) {
                                "•".repeat(minOf(maxOf(field.value.length, 6), 20))
                            } else {
                                field.value
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            fontFamily = if (isHidden && isRevealed) FontFamily.Monospace else FontFamily.Default
                        )
                    }

                    if (isHidden) {
                        IconButton(onClick = { revealedMap[index] = !isRevealed }) {
                            Icon(
                                imageVector = if (isRevealed) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (isRevealed) "Hide ${field.label}" else "Show ${field.label}",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (field.value.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                onCopyField(field.label, field.value)
                                copiedIndex = index
                            }
                        ) {
                            Icon(
                                imageVector = if (isCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = if (isCopied) "Copied" else "Copy ${field.label}",
                                tint = if (isCopied) semantic.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun customFieldTypeIcon(type: CustomFieldType): ImageVector = when (type) {
    CustomFieldType.TEXT -> Icons.AutoMirrored.Filled.ShortText
    CustomFieldType.HIDDEN -> Icons.Default.Lock
    CustomFieldType.DATE -> Icons.Default.CalendarToday
    CustomFieldType.PHONE -> Icons.Default.Phone
}

private fun customFieldTypeSubtitle(type: CustomFieldType): String = when (type) {
    CustomFieldType.TEXT -> "Plain text label & value (e.g. Account ID, Org)"
    CustomFieldType.HIDDEN -> "Masked by default with show/hide toggle (e.g. PIN, Security Q&A)"
    CustomFieldType.DATE -> "Editable date with optional calendar picker (e.g. Expiry, DOB)"
    CustomFieldType.PHONE -> "Phone number with dial-pad keyboard (e.g. Recovery Phone)"
}

private fun customFieldLabelPlaceholder(type: CustomFieldType): String = when (type) {
    CustomFieldType.TEXT -> "e.g., Organization ID, Plan"
    CustomFieldType.HIDDEN -> "e.g., Support PIN, Security Answer"
    CustomFieldType.DATE -> "e.g., Renewal Date, Card Expiry"
    CustomFieldType.PHONE -> "e.g., Recovery Phone, Support Line"
}

private fun customFieldValuePlaceholder(type: CustomFieldType): String = when (type) {
    CustomFieldType.TEXT -> "Enter value"
    CustomFieldType.HIDDEN -> "Enter hidden value"
    CustomFieldType.DATE -> "YYYY-MM-DD (or MM/YY)"
    CustomFieldType.PHONE -> "+1 555 0100"
}

internal fun parseIsoDateToUtcMillis(raw: String): Long? {
    val trimmed = raw.trim()
    if (!trimmed.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))) return null
    return try {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }
        fmt.parse(trimmed)?.time
    } catch (_: Exception) {
        null
    }
}

internal fun formatUtcMillisToIsoDate(utcMillis: Long): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }
    return fmt.format(Date(utcMillis))
}

