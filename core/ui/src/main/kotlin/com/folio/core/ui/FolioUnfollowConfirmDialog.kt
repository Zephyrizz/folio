package com.folio.core.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable

fun formatUnfollowConfirmMessage(screenName: String): String {
    val cleanName = screenName.trim().ifBlank { "该用户" }
    return "确认取关 $cleanName 吗？"
}

@Composable
fun FolioUnfollowConfirmDialog(
    screenName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("取消关注") },
        text = { Text(formatUnfollowConfirmMessage(screenName)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("确认取关", color = tokens.semanticRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
