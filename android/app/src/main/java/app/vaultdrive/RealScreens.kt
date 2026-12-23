package app.vaultdrive

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Ready<T>(val value: T) : LoadState<T>
    data class Failed(val message: String) : LoadState<Nothing>
}

@Composable
private fun <T> rememberLoad(key: Any, loader: ((Result<T>) -> Unit) -> Unit): LoadState<T> {
    var state by remember(key) { mutableStateOf<LoadState<T>>(LoadState.Loading) }
    LaunchedEffect(key) {
        state = LoadState.Loading
        loader { result ->
            state = result.fold(
                onSuccess = { LoadState.Ready(it) },
                onFailure = { LoadState.Failed(it.message ?: "Could not load from Telegram.") }
            )
        }
    }
    return state
}

@Composable
private fun ScreenScaffold(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 18.dp, bottom = 24.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.headlineLarge)
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item { Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content) }
    }
}

@Composable
private fun <T> LoadContent(
    state: LoadState<T>,
    emptyIcon: androidx.compose.ui.graphics.vector.ImageVector,
    emptyTitle: String,
    emptyBody: String,
    isEmpty: (T) -> Boolean,
    content: @Composable (T) -> Unit
) {
    when (state) {
        LoadState.Loading -> SkeletonRows()
        is LoadState.Failed -> StateCard(Icons.Default.CloudOff, "Telegram data unavailable", state.message)
        is LoadState.Ready -> if (isEmpty(state.value)) StateCard(emptyIcon, emptyTitle, emptyBody) else content(state.value)
    }
}

@Composable
fun HomeScreen(client: TelegramClient, user: TelegramUser, dark: Boolean, toggleDark: () -> Unit) {
    val files = rememberLoad("home-files") { client.loadVaultFiles(it) }
    ScreenScaffold("Vault", "Signed in as ${user.displayName}") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PremiumCard(Modifier.weight(1f)) {
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(AccentBlue, AccentViolet)))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("TELEGRAM VAULT", color = Color.White.copy(alpha = .75f), style = MaterialTheme.typography.bodySmall)
                        Text("Your files, organised", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Text("Storage totals appear after Telegram indexing.", color = Color.White.copy(alpha = .85f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            IconBtn(if (dark) Icons.Default.LightMode else Icons.Default.DarkMode, "Appearance", toggleDark)
        }
        SectionTitle("Recent in Vault")
        LoadContent(files, Icons.Default.FolderOpen, "Vault is empty", "Copy files from Telegram chats and they will appear here.", { it.isEmpty() }) { list ->
            list.forEach { FileRow(it) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(client: TelegramClient) {
    var segment by remember { mutableIntStateOf(0) }
    val vaultFiles = rememberLoad("vault-files") { client.loadVaultFiles(it) }
    val chats = rememberLoad("chat-folders") { client.loadChatFolders(it) }
    ScreenScaffold("Files", if (segment == 0) "Your organised Vault" else "Every Telegram conversation as a folder") {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(selected = segment == 0, onClick = { segment = 0 }, shape = SegmentedButtonDefaults.itemShape(0, 2), icon = { Icon(Icons.Default.Folder, null, Modifier.size(19.dp)) }) { Text("Vault") }
            SegmentedButton(selected = segment == 1, onClick = { segment = 1 }, shape = SegmentedButtonDefaults.itemShape(1, 2), icon = { Icon(Icons.Default.Send, null, Modifier.size(19.dp)) }) { Text("Telegram") }
        }
        if (segment == 0) {
            LoadContent(vaultFiles, Icons.Default.FolderOpen, "No Vault files yet", "Folders and copied files will appear after your first copy to Vault.", { it.isEmpty() }) { list ->
                list.forEach { FileRow(it) }
            }
        } else {
            LoadContent(chats, Icons.Default.Forum, "No chats indexed yet", "Telegram conversations will appear here as folders after sign-in indexing.", { it.isEmpty() }) { list ->
                list.forEach { chat ->
                    PremiumCard(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(chat.colour), contentAlignment = Alignment.Center) {
                                Text(chat.initials, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                            }
                            Column(Modifier.weight(1f)) {
                                Text(chat.name, style = MaterialTheme.typography.bodyLarge)
                                Text("${chat.files} files · ${chat.size} · ${chat.last}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Default.ChevronRight, "Open chat folder", Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GalleryScreen(client: TelegramClient) {
    val files = rememberLoad("gallery-files") { client.loadVaultFiles(it) }
    ScreenScaffold("Gallery", "Photos and videos from your Vault") {
        LoadContent(files, Icons.Default.PhotoLibrary, "No media yet", "Photos and videos copied to Vault will build your timeline here.", { list -> list.none { it.kind == FileKind.Photo || it.kind == FileKind.Video } }) { list ->
            list.filter { it.kind == FileKind.Photo || it.kind == FileKind.Video }.forEach { FileRow(it) }
        }
    }
}

@Composable
fun TransfersScreen(client: TelegramClient) {
    val transfers = rememberLoad("transfers") { client.loadTransfers(it) }
    ScreenScaffold("Transfers", "Downloads, uploads and Vault copies") {
        LoadContent(transfers, Icons.Default.SwapVert, "No transfers", "Pause, resume, speed and ETA will appear here when a transfer starts.", { it.isEmpty() }) { list ->
            list.forEach { transfer ->
                PremiumCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(transfer.name, style = MaterialTheme.typography.bodyLarge)
                            Text(transfer.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            LinearProgressIndicator(progress = { transfer.progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                        }
                        Icon(
                            when (transfer.state) {
                                TransferState.Running -> Icons.Default.PauseCircle
                                TransferState.Paused -> Icons.Default.PlayCircle
                                TransferState.Failed -> Icons.Default.ErrorOutline
                                TransferState.Done -> Icons.Default.CheckCircle
                                TransferState.Queued -> Icons.Default.Schedule
                            },
                            transfer.state.name, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(user: TelegramUser, dark: Boolean, toggleDark: () -> Unit, onLogout: () -> Unit) {
    ScreenScaffold("Settings", "Account, appearance and security") {
        PremiumCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(AccentBlue, AccentViolet))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Person, "Account", Modifier.size(24.dp), tint = Color.White)
                }
                Column(Modifier.weight(1f)) {
                    Text(user.displayName, style = MaterialTheme.typography.bodyLarge)
                    Text(user.username?.let { "@$it" } ?: "Telegram account", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Badge("Signed in", SuccessGreen)
            }
        }
        PremiumCard(Modifier.fillMaxWidth(), onClick = toggleDark) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(if (dark) Icons.Default.LightMode else Icons.Default.DarkMode, "Appearance", Modifier.size(24.dp))
                Column(Modifier.weight(1f)) {
                    Text("Appearance", style = MaterialTheme.typography.bodyLarge)
                    Text(if (dark) "Night" else "Day", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = dark, onCheckedChange = { toggleDark() })
            }
        }
        PremiumCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Default.Lock, "Security", Modifier.size(24.dp), tint = AccentViolet)
                Column(Modifier.weight(1f)) {
                    Text("Credentials", style = MaterialTheme.typography.bodyLarge)
                    Text("API hash encrypted in Android Keystore", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) {
            Icon(Icons.Default.Logout, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Sign out")
        }
    }
}
