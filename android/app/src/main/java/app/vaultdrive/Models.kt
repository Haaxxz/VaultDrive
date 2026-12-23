package app.vaultdrive

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

enum class FileKind(val label: String, val icon: ImageVector, val tint: Color) {
    Video("Videos", Icons.Default.PlayCircle, Color(0xFF2AABEE)),
    Photo("Photos", Icons.Default.Photo, Color(0xFF7C5CFF)),
    Audio("Audio", Icons.Default.Audiotrack, Color(0xFFF79009)),
    Document("Documents", Icons.Default.Description, Color(0xFF12B76A)),
    Pdf("PDF", Icons.Default.PictureAsPdf, Color(0xFFF04438)),
    Archive("Archives", Icons.Default.Archive, Color(0xFF6941C6)),
    App("Apps", Icons.Default.Android, Color(0xFF039855)),
    Link("Links", Icons.Default.Link, Color(0xFF175CD3))
}

data class VaultFile(
    val id: String, val name: String, val kind: FileKind, val size: String,
    val meta: String, val dateGroup: String = "Today",
    val inVault: Boolean = false, val offline: Boolean = false,
    val encrypted: Boolean = false, val owned: Boolean = false,
    val source: String = "",
    val sizeBytes: Long = 0L, val dateEpochSec: Long = 0L,
    val chatId: Long? = null, val messageId: Long? = null,
    val fileId: Int? = null, val localPath: String? = null,
    val mimeType: String = "",
    /** TDLib minithumbnail JPEG bytes (blurred preview), null when unavailable. */
    val thumbnail: ByteArray? = null
)

/** One page of chat files; [hasMore] means older files remain to page in. */
data class ChatFilesPage(val files: List<VaultFile>, val hasMore: Boolean)

data class VaultFolderItem(val name: String, val createdEpochSec: Long)

data class ChatFolder(
    val id: String, val name: String, val initials: String, val type: String,
    val files: Int, val size: String, val last: String, val badge: Int = 0,
    val pinned: Boolean = false, val archived: Boolean = false, val colour: Color,
    /** Chat photo minithumbnail JPEG bytes, null when the chat has no photo. */
    val thumbnail: ByteArray? = null
)

enum class TransferState { Running, Paused, Queued, Failed, Done }
data class TransferItem(
    val id: String, val name: String, val direction: String, val progress: Float,
    val detail: String, val state: TransferState
)

data class CollectionItem(val name: String, val count: String, val icon: ImageVector, val tint: Color)
