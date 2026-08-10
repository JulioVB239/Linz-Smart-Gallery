package com.linz.smartgallery.ui.operations

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.linz.smartgallery.domain.util.formatBytes
import com.linz.smartgallery.operations.MediaOperationType
import com.linz.smartgallery.operations.ValidatedMediaOperation

@Composable
fun OperationConfirmationDialog(
    operation: ValidatedMediaOperation,
    maySuppressForSession: Boolean,
    onConfirm: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var suppress by remember(operation) { mutableStateOf(false) }
    val permanent = operation.type == MediaOperationType.DELETE_PERMANENTLY
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(operationTitle(operation)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${operation.subjects.size} ${if (operation.subjects.size == 1) "item" else "itens"}")
                Text("Tamanho total")
                Text(formatBytes(operation.totalKnownSizeBytes), fontWeight = FontWeight.Bold)
                if (operation.unknownSizeCount > 0) Text("${operation.unknownSizeCount} sem tamanho conhecido")
                operation.commonOrigin?.let { Text("Origem: $it") }
                operation.destinationRelativePath?.let { Text("Destino: $it") }
                operation.resolvedDisplayName?.let { Text("Novo nome: $it") }
                if (permanent) Text("Esta operação não poderá ser desfeita.", fontWeight = FontWeight.Bold)
                if (maySuppressForSession) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = suppress, onCheckedChange = { suppress = it })
                        Text("Não perguntar novamente nesta sessão")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(suppress) }) {
                Text(if (permanent) "Excluir permanentemente" else "Continuar")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
@Composable
fun OperationProgressDialog(state: MediaOperationUiState.Running) {
    AlertDialog(
        onDismissRequest = {},
        confirmButton = {},
        title = { Text("Processando com segurança…") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator()
                Text("${state.itemCount} ${if (state.itemCount == 1) "item" else "itens"}")
            }
        },
    )
}

@Composable
fun OperationRejectedDialog(state: MediaOperationUiState.Rejected, onDismiss: () -> Unit) {
    val grouped = state.failures.groupingBy { it.message }.eachCount()
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
        title = { Text("A operação não foi executada") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                grouped.forEach { (message, count) -> Text(if (count == 1) message else "$count itens: $message") }
            }
        },
    )
}

@Composable
fun RenameDialog(currentName: String?, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var value by remember(currentName) { mutableStateOf(currentName.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Renomear mídia") },
        text = {
            TextField(
                value = value,
                onValueChange = { value = it },
                singleLine = true,
                label = { Text("Novo nome") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(value) }, enabled = value.isNotBlank()) { Text("Continuar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun DestinationDialog(
    title: String,
    paths: List<String>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                paths.forEach { path ->
                    TextButton(onClick = { onSelect(path) }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(path, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (paths.isEmpty()) Text("Nenhuma pasta de mídia disponível como destino.")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

private fun operationTitle(operation: ValidatedMediaOperation): String = when (operation.type) {
    MediaOperationType.TRASH -> "Mover para a lixeira?"
    MediaOperationType.RESTORE_FROM_TRASH -> "Restaurar da lixeira?"
    MediaOperationType.DELETE_PERMANENTLY -> "Excluir permanentemente?"
    MediaOperationType.RENAME -> "Renomear esta mídia?"
    MediaOperationType.MOVE -> "Mover para outra pasta?"
    MediaOperationType.COPY -> "Copiar para outra pasta?"
}
