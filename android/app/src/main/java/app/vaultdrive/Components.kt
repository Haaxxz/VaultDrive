package app.vaultdrive

import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable fun IconBtn(icon: ImageVector, label: String, onClick: () -> Unit = {}, filled: Boolean = false) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
        .background(if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))) {
        Icon(icon, label, Modifier.size(22.dp), tint = if (filled) Color.White else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable fun SectionTitle(title: String, actionIcon: ImageVector? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (actionIcon != null) IconButton(onClick = onAction, modifier = Modifier.size(40.dp)) { Icon(actionIcon, title, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.primary) }
    }
}

@Composable fun PremiumCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Card(modifier = modifier.then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        shape = shape, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable fun FileIcon(kind: FileKind) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(kind.tint.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
        Icon(kind.icon, kind.label, Modifier.size(22.dp), tint = kind.tint)
    }
}


/**
 * Fixed-geometry thumbnail: decoded minithumbnail crossfades over the tinted
 * icon fallback, so rows/tiles never change size when a preview appears.
 */
@Composable
fun ThumbTile(file: VaultFile, modifier: Modifier = Modifier, corner: Int = 14) {
    val bitmap = remember(file.id, file.thumbnail?.contentHashCode()) {
        file.thumbnail?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }
    }
    Box(
        modifier.clip(RoundedCornerShape(corner.dp))
            .background(file.kind.tint.copy(alpha = .14f)),
        contentAlignment = Alignment.Center
    ) {
        Crossfade(targetState = bitmap, animationSpec = tween(220), label = "thumb") { bmp ->
            if (bmp != null) {
                Image(bmp.asImageBitmap(), file.name, Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(file.kind.icon, file.kind.label, Modifier.size(24.dp), tint = file.kind.tint)
                }
            }
        }
        if (bitmap != null && file.kind == FileKind.Video) {
            Box(Modifier.align(Alignment.Center).size(26.dp).clip(CircleShape)
                .background(Color.Black.copy(alpha = .45f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.PlayArrow, "Video", Modifier.size(16.dp), tint = Color.White)
            }
        }
    }
}

/** Chat avatar: photo minithumbnail when present, coloured initials otherwise. */
@Composable
fun ChatAvatar(chat: ChatFolder, size: Int = 52) {
    val bitmap = remember(chat.id, chat.thumbnail?.contentHashCode()) {
        chat.thumbnail?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }
    }
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape(16.dp)).background(chat.colour),
        contentAlignment = Alignment.Center
    ) {
        Crossfade(targetState = bitmap, animationSpec = tween(220), label = "avatar") { bmp ->
            if (bmp != null) {
                Image(bmp.asImageBitmap(), chat.name, Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(chat.initials, color = Color.White,
                        style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable fun Badge(text: String, colour: Color) {
    Surface(shape = RoundedCornerShape(999.dp), color = colour.copy(alpha = .14f)) {
        Text(text, Modifier.padding(horizontal = 8.dp, vertical = 3.dp), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colour)
    }
}

@Composable fun FileRow(file: VaultFile, selected: Boolean = false, selectionMode: Boolean = false,
    onClick: () -> Unit = {}, onLongClick: () -> Unit = {}, onActions: () -> Unit = {},
    onDownload: (() -> Unit)? = null) {
    PremiumCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (selectionMode) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                    if (selected) Icon(Icons.Default.Check, "Selected", Modifier.size(17.dp), tint = Color.White)
                }
            }
            ThumbTile(file, Modifier.size(52.dp))
            Column(Modifier.weight(1f)) {
                Text(file.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${file.size} · ${file.meta}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                    if (file.inVault) Badge("In Vault ✓", SuccessGreen)
                    if (file.offline) Badge("Offline", AccentBlue)
                    if (file.encrypted) Badge("Encrypted", AccentViolet)
                }
            }
            if (onDownload != null) {
                IconButton(onClick = onDownload, modifier = Modifier.size(48.dp)) {
                    Icon(
                        if (file.offline) Icons.Default.DownloadDone else Icons.Default.Download,
                        if (file.offline) "Downloaded" else "Download ${file.name}",
                        Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            IconButton(onClick = onActions, modifier = Modifier.size(48.dp)) { Icon(Icons.Default.MoreVert, "File actions", Modifier.size(22.dp)) }
        }
    }
}

@Composable fun CollectionTile(item: CollectionItem, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    PremiumCard(modifier.height(118.dp), onClick = onClick) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(item.tint.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
            Icon(item.icon, item.name, Modifier.size(22.dp), tint = item.tint)
        }
        Spacer(Modifier.height(12.dp))
        Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(item.count, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable fun StateCard(icon: ImageVector, title: String, body: String, action: String? = null, onAction: () -> Unit = {}) {
    PremiumCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                Icon(icon, title, Modifier.size(27.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.height(14.dp)); Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (action != null) { Spacer(Modifier.height(14.dp)); Button(onClick = onAction, shape = RoundedCornerShape(14.dp)) { Text(action) } }
        }
    }
}

@Composable fun SkeletonRows() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(4) {
            PremiumCard(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.fillMaxWidth(.72f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
                        Box(Modifier.fillMaxWidth(.45f).height(11.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
                    }
                }
            }
        }
    }
}


@Composable fun FileTile(file: VaultFile, modifier: Modifier = Modifier,
    onClick: () -> Unit = {}, onDownload: (() -> Unit)? = null) {
    PremiumCard(modifier.height(176.dp), onClick = onClick) {
        Box(Modifier.fillMaxWidth()) {
            ThumbTile(file, Modifier.fillMaxWidth().height(84.dp), corner = 14)
            if (onDownload != null) {
                IconButton(onClick = onDownload,
                    modifier = Modifier.align(Alignment.TopEnd).size(48.dp)) {
                    Box(Modifier.size(34.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = .92f)),
                        contentAlignment = Alignment.Center) {
                        Icon(
                            if (file.offline) Icons.Default.DownloadDone else Icons.Default.Download,
                            if (file.offline) "Downloaded" else "Download ${file.name}",
                            Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(file.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text("${file.size} · ${file.meta}", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (file.inVault) { Spacer(Modifier.height(6.dp)); Badge("In Vault ✓", SuccessGreen) }
    }
}

@Composable fun FolderTile(folder: VaultFolderItem, modifier: Modifier = Modifier, onClick: () -> Unit = {}) {
    PremiumCard(modifier.height(118.dp), onClick = onClick) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(AccentBlue.copy(alpha = .14f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Folder, "Folder ${folder.name}", Modifier.size(22.dp), tint = AccentBlue)
        }
        Spacer(Modifier.height(12.dp))
        Text(folder.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("Vault folder", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
