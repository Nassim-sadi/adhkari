package com.ns.adhkari.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ns.adhkari.model.TasbihPreset

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasbihPresetDialog(
    editingPreset: TasbihPreset?,
    onDismiss: () -> Unit,
    onSave: (phraseAr: String, subtitleAr: String, targetCount: Int) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var phrase by remember(editingPreset) { mutableStateOf(editingPreset?.phraseAr.orEmpty()) }
    var subtitle by remember(editingPreset) { mutableStateOf(editingPreset?.subtitleAr.orEmpty()) }
    var targetText by remember(editingPreset) {
        mutableStateOf(
            when (val t = editingPreset?.targetCount ?: 33) {
                0 -> ""
                else -> t.toString()
            }
        )
    }
    var isOpenMode by remember(editingPreset) {
        mutableStateOf(editingPreset?.targetCount == 0)
    }

    val quickTargets = listOf(33, 99, 100, 1000)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (editingPreset == null) "إضافة ذِكر مخصص" else "تعديل الذكر المخصص",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = phrase,
                    onValueChange = { phrase = it },
                    label = { Text("نص الذكر") },
                    placeholder = { Text("مثال: سبحان الله وبحمده") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tasbih_preset_phrase_input")
                )

                OutlinedTextField(
                    value = subtitle,
                    onValueChange = { subtitle = it },
                    label = { Text("وصف أو فضل قصير (اختياري)") },
                    placeholder = { Text("مثال: غفر الله ذنوبه وإن كانت مثل زبد البحر") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tasbih_preset_subtitle_input")
                )

                Text(
                    text = "الهدف لكل دورة",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    quickTargets.forEach { presetCount ->
                        FilterChip(
                            selected = !isOpenMode && targetText == presetCount.toString(),
                            onClick = {
                                isOpenMode = false
                                targetText = presetCount.toString()
                            },
                            label = { Text(presetCount.toString()) }
                        )
                    }
                    FilterChip(
                        selected = isOpenMode,
                        onClick = {
                            isOpenMode = true
                            targetText = ""
                        },
                        label = { Text("مفتوح ∞") }
                    )
                }

                if (!isOpenMode) {
                    OutlinedTextField(
                        value = targetText,
                        onValueChange = { input ->
                            targetText = input.filter { it.isDigit() }.take(5)
                        },
                        label = { Text("عدد مخصص") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tasbih_preset_target_input")
                    )
                }

                if (onDelete != null && editingPreset?.isCustom == true) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(
                            onClick = onDelete,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.testTag("tasbih_preset_delete_button")
                        ) {
                            Text("حذف هذا الذكر")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = phrase.isNotBlank(),
                onClick = {
                    val parsedTarget = if (isOpenMode) {
                        0
                    } else {
                        targetText.toIntOrNull()?.coerceIn(1, 100_000) ?: 33
                    }
                    onSave(phrase.trim(), subtitle.trim(), parsedTarget)
                },
                modifier = Modifier.testTag("tasbih_preset_save_button")
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    )
}
