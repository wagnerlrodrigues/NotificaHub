package com.wagner.notificahub

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wagner.notificahub.data.CapturedNotification
import com.wagner.notificahub.service.BankingNotificationListenerService
import com.wagner.notificahub.ui.ChangelogScreen
import com.wagner.notificahub.ui.NotificaHubTheme
import com.wagner.notificahub.ui.NotificationViewModel
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BankingNotificationListenerService.ensureListenerConnected(this)
        setContent {
            NotificaHubTheme {
                var showChangelog by remember { mutableStateOf(false) }
                if (showChangelog) {
                    ChangelogScreen(onBack = { showChangelog = false })
                } else {
                    NotificationHubScreen(onOpenChangelog = { showChangelog = true })
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        BankingNotificationListenerService.ensureListenerConnected(this)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationHubScreen(
    viewModel: NotificationViewModel = viewModel(),
    onOpenChangelog: () -> Unit
) {
    val context = LocalContext.current
    val pending by viewModel.pending.collectAsState()
    val processed by viewModel.processed.collectAsState()
    var tab by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }

    // Status da permissão de leitura, atualizado ao voltar para a tela.
    var accessGranted by remember {
        mutableStateOf(BankingNotificationListenerService.isNotificationAccessGranted(context))
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessGranted = BankingNotificationListenerService.isNotificationAccessGranted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Permissão de postar o alerta "compra detectada" (Android 13+).
    val postPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            postPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NotificaHub") },
                actions = {
                    IconButton(onClick = onOpenChangelog) {
                        Icon(Icons.Default.Info, contentDescription = "Novidades e Correções")
                    }
                    IconButton(onClick = { viewModel.simulate() }) {
                        Icon(Icons.Default.Notifications, contentDescription = "Simular notificação")
                    }
                    IconButton(onClick = { confirmClear = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Limpar tudo")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            StatusCard(
                accessGranted = accessGranted,
                connected = BankingNotificationListenerService.isServiceConnected,
                pendingCount = pending.size,
                onOpenSettings = {
                    BankingNotificationListenerService.openNotificationAccessSettings(context)
                },
                onReconnect = {
                    BankingNotificationListenerService.ensureListenerConnected(context)
                    accessGranted =
                        BankingNotificationListenerService.isNotificationAccessGranted(context)
                },
                onSimulate = { viewModel.simulate() }
            )
            Spacer(Modifier.height(16.dp))
            SdValueSyncCard(viewModel)
            Spacer(Modifier.height(16.dp))
            TabRow(
                selectedTabIndex = tab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Tab(selected = tab == 0, onClick = { tab = 0 },
                    text = { Text("Pendentes (${pending.size})") })
                Tab(selected = tab == 1, onClick = { tab = 1 },
                    text = { Text("Revisadas (${processed.size})") })
            }
            Spacer(Modifier.height(12.dp))
            val list = if (tab == 0) pending else processed
            if (list.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (tab == 0) "Nenhuma notificação pendente."
                        else "Nada revisado ainda.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        "Conceda o acesso a notificações e faça uma compra/Pix, " +
                            "ou toque no sino para simular uma captura.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.id }) { item ->
                        CapturedCard(
                            item = item,
                            onToggleProcessed = {
                                if (item.isProcessed) viewModel.markAsPending(item.id)
                                else viewModel.markAsProcessed(item.id)
                            },
                            onDelete = { viewModel.delete(item.id) },
                            onSend = { viewModel.sendOne(item) }
                        )
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Limpar todas as capturas?") },
            text = { Text("Isso apaga pendentes e revisadas deste aparelho. Não dá para desfazer.") },
            confirmButton = {
                TextButton(onClick = { viewModel.clearAll(); confirmClear = false }) {
                    Text("Limpar")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun StatusCard(
    accessGranted: Boolean,
    connected: Boolean,
    pendingCount: Int,
    onOpenSettings: () -> Unit,
    onReconnect: () -> Unit,
    onSimulate: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (accessGranted) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.errorContainer
        )
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                when {
                    !accessGranted -> "Acesso a notificações não concedido"
                    connected -> "Leitor ativo e conectado"
                    else -> "Acesso concedido, reconectando o leitor…"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (accessGranted)
                    "Capturando notificações de bancos e carteiras. $pendingCount pendente(s) para revisar."
                else
                    "Sem esse acesso o Android não entrega as notificações dos bancos para o app.",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!accessGranted) {
                    Button(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = null)
                        Text("  Conceder acesso")
                    }
                } else {
                    OutlinedButton(onClick = onReconnect) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Text("  Reconectar")
                    }
                }
                OutlinedButton(onClick = onSimulate) { Text("Simular captura") }
            }
        }
    }
}

@Composable
private fun CapturedCard(
    item: CapturedNotification,
    onToggleProcessed: () -> Unit,
    onDelete: () -> Unit,
    onSend: () -> Unit
) {
    val currency = remember { NumberFormat.getCurrencyInstance(Locale("pt", "BR")) }
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    item.parsedMerchant.ifBlank { item.bankName },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    if (item.parsedAmount > 0)
                        (if (item.isExpense) "- " else "+ ") + currency.format(item.parsedAmount)
                    else "valor a confirmar",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (item.isExpense) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                listOfNotNull(
                    item.transactionType,
                    item.bankName,
                    item.accountType.ifBlank { null },
                    item.parsedCategory,
                    item.parsedPaymentMethod,
                    item.cardLastDigits?.let { "final $it" },
                    item.installments,
                    dateFormat.format(Date(item.timestamp))
                ).joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (item.rawTitle.isNotBlank() || item.rawText.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    listOf(item.rawTitle, item.rawText).filter { it.isNotBlank() }
                        .joinToString(" — "),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                when {
                    item.sentToSdValue -> "✓ No SD.Value (Para Confirmar)"
                    item.syncError != null -> "⚠ Não enviada: ${item.syncError}"
                    else -> "Ainda não enviada ao SD.Value"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (item.sentToSdValue) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!item.sentToSdValue) {
                    Button(onClick = onSend) { Text("Enviar ao SD.Value") }
                }
                Button(onClick = onToggleProcessed) {
                    Icon(Icons.Default.Check, contentDescription = null)
                    Text(if (item.isProcessed) "  Voltar p/ pendentes" else "  Marcar revisada")
                }
                OutlinedButton(onClick = onDelete) { Text("Excluir") }
            }
        }
    }
}


@Composable
private fun SdValueSyncCard(viewModel: NotificationViewModel) {
    val config = viewModel.syncConfig
    var url by remember { mutableStateOf(config.supabaseUrl) }
    var anonKey by remember { mutableStateOf(config.supabaseAnonKey) }
    var autoSend by remember { mutableStateOf(config.autoSend) }
    val message by viewModel.syncMessage.collectAsState()

    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "Comunicação com o SD.Value",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Cada captura vai como sugestão pendente para a tabela " +
                    "sd_value_pending_inbox do seu Supabase e aparece no " +
                    "\"Para Confirmar\" do SD.Value. Use a mesma URL e anon key " +
                    "da aba Cloud do SD.Value.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("URL do Supabase") },
                placeholder = { Text("https://xxxx.supabase.co") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = anonKey,
                onValueChange = { anonKey = it },
                label = { Text("Anon key") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Enviar automaticamente", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = autoSend, onCheckedChange = { autoSend = it })
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { viewModel.saveSyncConfig(url, anonKey, autoSend) }) {
                    Text("Salvar e testar")
                }
                OutlinedButton(onClick = { viewModel.sendUnsent() }) {
                    Text("Enviar pendentes")
                }
            }
            if (message != null) {
                Spacer(Modifier.height(8.dp))
                Text(message!!, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
