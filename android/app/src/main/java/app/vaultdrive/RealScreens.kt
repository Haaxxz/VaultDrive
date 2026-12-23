package app.vaultdrive

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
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

private enum class SortKey(val label: String) {
    DateDesc("Date · newest"), DateAsc("Date · oldest"),
    NameAsc("Name · A–Z"), NameDesc("Name · Z–A"),
    SizeDesc("Size · largest"), SizeAsc("Size · smallest"),
    TypeAsc("Type")
}

private fun sortFiles(files: List<VaultFile>, key: SortKey): List<VaultFile> = when (key) {
    SortKey.DateDesc -> files.sortedByDescending { it.dateEpochSec }
    SortKey.DateAsc -> files.sortedBy { it.dateEpochSec }
    SortKey.NameAsc -> files.sortedBy { it.name.lowercase() }
    SortKey.NameDesc -> files.sortedByDescending { it.name.lowercase() }
    SortKey.SizeDesc -> files.sortedByDescending { it.sizeBytes }
    SortKey.SizeAsc -> files.sortedBy { it.sizeBytes }
    SortKey.TypeAsc -> files.sortedWith(compareBy({ it.kind.label }, { it.name.lowercase() }))
}

private fun filterFiles(files: List<VaultFile>, query: String, kind: FileKind?): List<VaultFile> =
    files.filter { file ->
        (kind == null || file.kind == kind ||
            (kind == FileKind.Document && file.kind == FileKind.Pdf)) &&
            (query.isBlank() || file.name.contains(query.trim(), ignoreCase = true))
    }

private fun kindForUpload(name: String, mime: String): FileKind {
    val ext = name.substringAfterLast('.', "").lowercase()
    return when {
        mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "webm", "avi") -> FileKind.Video
        mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "heic") -> FileKind.Photo
        mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "ogg", "flac", "wav", "opus") -> FileKind.Audio
        mime == "application/pdf" || ext == "pdf" -> FileKind.Pdf
        ext in setOf("zip", "rar", "7z", "tar", "gz", "xz") -> FileKind.Archive
        ext in setOf("apk", "aab", "ipa") -> FileKind.App
        else -> FileKind.Document
    }
}

private fun formatUploadSize(bytes: Long): String = when {
    bytes <= 0L -> "—"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024 -> "%.1f KB".format(java.util.Locale.US, bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(java.util.Locale.US, bytes / (1024.0 * 1024))
    else -> "%.2f GB".format(java.util.Locale.US, bytes / (1024.0 * 1024 * 1024))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilesToolbar(
    searchOpen: Boolean, query: String, onQuery: (String) -> Unit, onToggleSearch: () -> Unit,
    grid: Boolean, onToggleGrid: () -> Unit,
    sort: SortKey, onSort: (SortKey) -> Unit,
    showVaultActions: Boolean, onAddFolder: () -> Unit, onUpload: () -> Unit
) {
    var sortOpen by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconBtn(Icons.Default.Search, if (searchOpen) "Close search" else "Search files", onToggleSearch, filled = searchOpen)
            Box {
                IconBtn(Icons.Default.Sort, "Sort files", { sortOpen = true })
                DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                    SortKey.entries.forEach { key ->
                        DropdownMenuItem(
                            text = { Text(key.label) },
                            leadingIcon = {
                                if (key == sort) Icon(Icons.Default.Check, "Selected sort", Modifier.size(20.dp))
                            },
                            onClick = { onSort(key); sortOpen = false }
                        )
                    }
                }
            }
            IconBtn(
                if (grid) Icons.Default.ViewList else Icons.Default.GridView,
                if (grid) "List view" else "Grid view", onToggleGrid
            )
            Spacer(Modifier.weight(1f))
            if (showVaultActions) {
                IconBtn(Icons.Default.CreateNewFolder, "Add folder", onAddFolder)
                IconBtn(Icons.Default.Upload, "Upload files", onUpload, filled = true)
            }
        }
        if (searchOpen) {
            OutlinedTextField(
                value = query, onValueChange = onQuery, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search files") },
                leadingIcon = { Icon(Icons.Default.Search, null, Modifier.size(22.dp)) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQuery("") }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Close, "Clear search", Modifier.size(22.dp))
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterChips(selected: FileKind?, onSelect: (FileKind?) -> Unit) {
    val options: List<Pair<String, FileKind?>> = listOf(
        "All" to null, "Videos" to FileKind.Video, "Photos" to FileKind.Photo,
        "Audio" to FileKind.Audio, "Documents" to FileKind.Document,
        "Archives" to FileKind.Archive
    )
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (label, kind) ->
            FilterChip(
                selected = selected == kind,
                onClick = { onSelect(kind) },
                label = { Text(label) },
                leadingIcon = {
                    Icon(kind?.icon ?: Icons.Default.FolderOpen, null, Modifier.size(18.dp))
                }
            )
        }
    }
}

@Composable
private fun FileListOrGrid(
    files: List<VaultFile>, grid: Boolean,
    folders: List<VaultFolderItem> = emptyList(),
    onDownload: (VaultFile) -> Unit
) {
    if (grid) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            items(folders, key = { "folder:${it.name}" }) { folder ->
                FolderTile(folder, Modifier.fillMaxWidth())
            }
            items(files, key = { it.id }) { file ->
                FileTile(file, Modifier.fillMaxWidth(), onDownload = { onDownload(file) })
            }
        }
    } else {
        LazyColumn(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            items(folders, key = { "folder:${it.name}" }) { folder ->
                PremiumCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
                                .background(AccentBlue.copy(alpha = .14f)),
                            contentAlignment = Alignment.Center
                        ) { Icon(Icons.Default.Folder, "Folder ${folder.name}", Modifier.size(24.dp), tint = AccentBlue) }
                        Column(Modifier.weight(1f)) {
                            Text(folder.name, style = MaterialTheme.typography.bodyLarge)
                            Text("Vault folder", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(Icons.Default.ChevronRight, "Open folder", Modifier.size(22.dp))
                    }
                }
            }
            items(files, key = { it.id }) { file ->
                FileRow(file, onDownload = { onDownload(file) })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilesScreen(client: TelegramClient) {
    val context = LocalContext.current
    val store = remember { VaultStore(context.applicationContext) }
    var segment by remember { mutableIntStateOf(0) }
    var openChat by remember { mutableStateOf<ChatFolder?>(null) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var kindFilter by remember { mutableStateOf<FileKind?>(null) }
    var grid by remember { mutableStateOf(store.gridMode) }
    var sort by remember {
        mutableStateOf(runCatching { SortKey.valueOf(store.sortKey) }.getOrDefault(SortKey.DateDesc))
    }
    var folders by remember { mutableStateOf(store.folders()) }
    var localUploads by remember { mutableStateOf(store.uploads()) }
    var showAddFolder by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var vaultReload by remember { mutableIntStateOf(0) }

    val vaultFiles = rememberLoad("vault-files-$vaultReload") { client.loadVaultFiles(it) }
    val chats = rememberLoad("chat-folders") { client.loadChatFolders(it) }
    val chatFiles = rememberLoad("chat-files-${openChat?.id ?: "none"}") { callback ->
        val chat = openChat
        if (chat == null) callback(Result.success(emptyList()))
        else client.loadChatFiles(chat.id, callback)
    }

    fun download(file: VaultFile) {
        status = "Downloading ${file.name}…"
        client.downloadFile(file) { result ->
            status = result.fold(onSuccess = { it },
                onFailure = { it.message ?: "Download failed." })
        }
    }

    val uploadLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        status = "Preparing ${uris.size} file(s) for upload…"
        Thread {
            uris.forEach { uri ->
                runCatching {
                    var name = "Uploaded file"
                    var size = 0L
                    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                            if (nameIdx >= 0) cursor.getString(nameIdx)?.let { name = it }
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                        }
                    }
                    val mime = context.contentResolver.getType(uri) ?: ""
                    val dir = java.io.File(context.filesDir, "vault-uploads").apply { mkdirs() }
                    val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                    val target = java.io.File(dir, "${System.currentTimeMillis()}-$safeName")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Could not read $name")
                    if (size <= 0L) size = target.length()
                    val now = System.currentTimeMillis() / 1000L
                    val item = VaultFile(
                        id = "upload:${target.absolutePath}", name = name,
                        kind = kindForUpload(name, mime), size = formatUploadSize(size),
                        meta = "Uploaded", inVault = true, offline = true, owned = true,
                        source = "Uploaded", sizeBytes = size, dateEpochSec = now,
                        localPath = target.absolutePath, mimeType = mime
                    )
                    localUploads = store.addUpload(item)
                    client.uploadToVault(target.absolutePath, name) { result ->
                        status = result.fold(onSuccess = { it },
                            onFailure = { "Saved locally; Telegram upload failed: ${it.message}" })
                        if (result.isSuccess) vaultReload++
                    }
                }.onFailure { error -> status = "Upload failed: ${error.message}" }
            }
        }.start()
    }

    if (showAddFolder) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddFolder = false },
            icon = { Icon(Icons.Default.CreateNewFolder, null, Modifier.size(28.dp)) },
            title = { Text("Add folder") },
            text = {
                OutlinedTextField(
                    value = folderName, onValueChange = { folderName = it },
                    singleLine = true, label = { Text("Folder name") },
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        folders = store.addFolder(folderName)
                        status = "Folder “${folderName.trim()}” created in Vault"
                        showAddFolder = false
                    },
                    enabled = folderName.isNotBlank(), shape = RoundedCornerShape(14.dp)
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showAddFolder = false }) { Text("Cancel") }
            },
            shape = RoundedCornerShape(24.dp)
        )
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (openChat != null) {
                IconBtn(Icons.Default.ArrowBack, "Back to chats", { openChat = null; query = "" })
            }
            Column(Modifier.weight(1f)) {
                Text(openChat?.name ?: "Files", style = MaterialTheme.typography.headlineLarge,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text(
                    when {
                        openChat != null -> "Files in this ${openChat!!.type.lowercase()}"
                        segment == 0 -> "Your organised Vault"
                        else -> "Every Telegram conversation as a folder"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        if (openChat == null) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(selected = segment == 0, onClick = { segment = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    icon = { Icon(Icons.Default.Folder, null, Modifier.size(19.dp)) }) { Text("Vault") }
                SegmentedButton(selected = segment == 1, onClick = { segment = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    icon = { Icon(Icons.Default.Send, null, Modifier.size(19.dp)) }) { Text("Telegram") }
            }
        }
        FilesToolbar(
            searchOpen = searchOpen, query = query, onQuery = { query = it },
            onToggleSearch = { searchOpen = !searchOpen; if (!searchOpen) query = "" },
            grid = grid,
            onToggleGrid = { grid = !grid; store.gridMode = grid },
            sort = sort, onSort = { sort = it; store.sortKey = it.name },
            showVaultActions = openChat == null && segment == 0,
            onAddFolder = { showAddFolder = true },
            onUpload = { uploadLauncher.launch(arrayOf("*/*")) }
        )
        FilterChips(kindFilter) { kindFilter = it }
        status?.let { message ->
            PremiumCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Info, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    IconButton(onClick = { status = null }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, "Dismiss", Modifier.size(22.dp))
                    }
                }
            }
        }
        Box(Modifier.weight(1f)) {
            when {
                openChat != null -> {
                    LoadContent(chatFiles, Icons.Default.FolderOpen, "No files in this chat",
                        "Videos, photos, audio and documents shared here will appear as files.",
                        { it.isEmpty() }) { list ->
                        val shown = sortFiles(filterFiles(list, query, kindFilter), sort)
                        if (shown.isEmpty()) {
                            StateCard(Icons.Default.SearchOff, "No matching files",
                                "Try a different search or filter.")
                        } else {
                            FileListOrGrid(shown, grid, onDownload = ::download)
                        }
                    }
                }
                segment == 0 -> {
                    val serverFiles = (vaultFiles as? LoadState.Ready)?.value ?: emptyList()
                    val merged = (serverFiles + localUploads).distinctBy { file ->
                        if (file.sizeBytes > 0) "${file.name.lowercase()}:${file.sizeBytes}" else file.id
                    }
                    val shownFolders = if (kindFilter == null) folders.filter {
                        query.isBlank() || it.name.contains(query.trim(), ignoreCase = true)
                    } else emptyList()
                    val shown = sortFiles(filterFiles(merged, query, kindFilter), sort)
                    when {
                        vaultFiles is LoadState.Loading && merged.isEmpty() && shownFolders.isEmpty() ->
                            SkeletonRows()
                        vaultFiles is LoadState.Failed && merged.isEmpty() && shownFolders.isEmpty() ->
                            StateCard(Icons.Default.CloudOff, "Vault unavailable", vaultFiles.message)
                        shown.isEmpty() && shownFolders.isEmpty() ->
                            StateCard(Icons.Default.FolderOpen, "No Vault files yet",
                                "Upload local files, add a folder, or copy files from Telegram chats.")
                        else -> FileListOrGrid(shown, grid, shownFolders, onDownload = ::download)
                    }
                }
                else -> {
                    LoadContent(chats, Icons.Default.Forum, "No chats indexed yet",
                        "Telegram conversations will appear here as folders after sign-in indexing.",
                        { it.isEmpty() }) { list ->
                        val shownChats = list.filter {
                            query.isBlank() || it.name.contains(query.trim(), ignoreCase = true)
                        }
                        if (shownChats.isEmpty()) {
                            StateCard(Icons.Default.SearchOff, "No matching chats",
                                "Try a different search.")
                        } else if (grid) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2), modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(bottom = 24.dp)
                            ) {
                                items(shownChats, key = { it.id }) { chat ->
                                    PremiumCard(Modifier.fillMaxWidth().height(148.dp),
                                        onClick = { openChat = chat; query = "" }) {
                                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
                                            .background(chat.colour), contentAlignment = Alignment.Center) {
                                            Text(chat.initials, color = Color.White,
                                                style = MaterialTheme.typography.bodyLarge)
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Text(chat.name, style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                        Text(chat.type, style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        } else {
                            LazyColumn(Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(bottom = 24.dp)) {
                                items(shownChats, key = { it.id }) { chat ->
                                    PremiumCard(Modifier.fillMaxWidth(),
                                        onClick = { openChat = chat; query = "" }) {
                                        Row(verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp))
                                                .background(chat.colour), contentAlignment = Alignment.Center) {
                                                Text(chat.initials, color = Color.White,
                                                    style = MaterialTheme.typography.bodyLarge)
                                            }
                                            Column(Modifier.weight(1f)) {
                                                Text(chat.name, style = MaterialTheme.typography.bodyLarge)
                                                Text(chat.type, style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Icon(Icons.Default.ChevronRight, "Open chat folder", Modifier.size(22.dp))
                                        }
                                    }
                                }
                            }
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
