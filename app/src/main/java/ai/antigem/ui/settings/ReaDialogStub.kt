package ai.antigem.ui.settings

import androidx.compose.runtime.Composable

/**
 * Placeholder for the REA server dialog. Website analysis (REA) and its MCP server are not part of Open-Vid, so the
 * dialog is never shown: the call sites stay, but nothing opens.
 */
@Composable
internal fun ReaServerDialog(
    agent: String,
    existing: Map<String, Map<String, String>>,
    takenNames: Set<String>,
    canReplace: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, env: Map<String, String>) -> Unit,
    onOpenRea: (() -> Unit)? = null,
    onOpenGroups: (() -> Unit)? = null
) {
    onDismiss()
}
