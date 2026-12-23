package app.vaultdrive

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
            FileIcon(file.kind)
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
    PremiumCard(modifier.height(148.dp), onClick = onClick) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            FileIcon(file.kind)
            Spacer(Modifier.weight(1f))
            if (onDownload != null) {
                IconButton(onClick = onDownload, modifier = Modifier.size(48.dp)) {
                    Icon(
                        if (file.offline) Icons.Default.DownloadDone else Icons.Default.Download,
                        if (file.offline) "Downloaded" else "Download ${file.name}",
                        Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary
                    )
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
