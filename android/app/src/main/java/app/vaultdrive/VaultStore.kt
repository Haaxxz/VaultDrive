package app.vaultdrive

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Local persistence for Vault folders and uploaded-file metadata.
 * Folder structure is local until a vault manifest syncs to Telegram;
 * uploaded bytes themselves go to Saved Messages via TDLib.
 */
class VaultStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("vaultdrive_vault", Context.MODE_PRIVATE)

    fun folders(): List<VaultFolderItem> {
        val raw = prefs.getString(KEY_FOLDERS, "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        return (0 until array.length()).mapNotNull { i ->
            val obj = array.optJSONObject(i) ?: return@mapNotNull null
            val name = obj.optString("name")
            if (name.isBlank()) null else VaultFolderItem(name, obj.optLong("created"))
        }
    }

    fun addFolder(name: String): List<VaultFolderItem> {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return folders()
        val updated = (folders().filterNot { it.name.equals(trimmed, ignoreCase = true) } +
            VaultFolderItem(trimmed, System.currentTimeMillis() / 1000L))
            .sortedBy { it.name.lowercase() }
        val array = JSONArray()
        updated.forEach { folder ->
            array.put(JSONObject().put("name", folder.name).put("created", folder.createdEpochSec))
        }
        prefs.edit().putString(KEY_FOLDERS, array.toString()).apply()
        return updated
    }

    fun uploads(): List<VaultFile> {
        val raw = prefs.getString(KEY_UPLOADS, "[]") ?: "[]"
        val array = runCatching { JSONArray(raw) }.getOrDefault(JSONArray())
        return (0 until array.length()).mapNotNull { i ->
            val obj = array.optJSONObject(i) ?: return@mapNotNull null
            val name = obj.optString("name")
            if (name.isBlank()) return@mapNotNull null
            val kind = runCatching { FileKind.valueOf(obj.optString("kind")) }
                .getOrDefault(FileKind.Document)
            val sizeBytes = obj.optLong("sizeBytes")
            val date = obj.optLong("date")
            VaultFile(
                id = obj.optString("id", "upload:$name:$date"),
                name = name, kind = kind,
                size = obj.optString("size", "—"),
                meta = obj.optString("meta", "Uploaded"),
                inVault = true, offline = true, owned = true, source = "Uploaded",
                sizeBytes = sizeBytes, dateEpochSec = date,
                localPath = obj.optString("localPath").ifBlank { null },
                mimeType = obj.optString("mime")
            )
        }
    }

    fun addUpload(file: VaultFile): List<VaultFile> {
        val updated = (listOf(file) + uploads().filterNot { it.id == file.id })
        val array = JSONArray()
        updated.take(500).forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id).put("name", item.name).put("kind", item.kind.name)
                    .put("size", item.size).put("meta", item.meta)
                    .put("sizeBytes", item.sizeBytes).put("date", item.dateEpochSec)
                    .put("localPath", item.localPath ?: "").put("mime", item.mimeType)
            )
        }
        prefs.edit().putString(KEY_UPLOADS, array.toString()).apply()
        return updated
    }

    var gridMode: Boolean
        get() = prefs.getBoolean(KEY_GRID, false)
        set(value) { prefs.edit().putBoolean(KEY_GRID, value).apply() }

    var sortKey: String
        get() = prefs.getString(KEY_SORT, "date_desc") ?: "date_desc"
        set(value) { prefs.edit().putString(KEY_SORT, value).apply() }

    private companion object {
        const val KEY_FOLDERS = "folders"
        const val KEY_UPLOADS = "uploads"
        const val KEY_GRID = "grid_mode"
        const val KEY_SORT = "sort_key"
    }
}
