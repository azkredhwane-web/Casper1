package com.casper.app.workspace

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class WorkspaceArea(val folder: String) {
    MODELS("models"),
    COMMANDS("commands"),
    MODIFICATIONS("modifications"),
    BACKUPS("backups"),
    UPDATES("updates"),
    KNOWLEDGE("knowledge"),
    EXPORTS("exports")
}

/**
 * Private on-device workspace for CASPER assets, command packs and versioned edits.
 * No network synchronization is performed by this class.
 */
class CasperWorkspace(context: Context) {
    private val root = File(context.applicationContext.filesDir, "CASPER_Workspace").apply { mkdirs() }
    private val manifest = File(root, "workspace_index.json")
    private val dateFormat = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)

    init {
        WorkspaceArea.values().forEach { area ->
            File(root, area.folder).mkdirs()
        }
        if (!manifest.exists()) {
            manifest.writeText(
                JSONObject()
                    .put("workspace", "CASPER Workspace")
                    .put("schema_version", 1)
                    .put("created_at", System.currentTimeMillis())
                    .put("items", JSONArray())
                    .toString(2)
            )
        }
    }

    fun rootDirectory(): File = root
    fun directory(area: WorkspaceArea): File = File(root, area.folder).apply { mkdirs() }

    /** Store bytes atomically in the selected private folder. */
    @Synchronized
    fun store(area: WorkspaceArea, name: String, bytes: ByteArray): File {
        val safeName = sanitize(name)
        require(safeName.isNotBlank()) { "اسم الملف غير صالح." }
        val target = File(directory(area), safeName)
        val temp = File(target.parentFile, safeName + ".tmp")
        temp.writeBytes(bytes)
        check(temp.renameTo(target)) { "تعذر حفظ الملف." }
        record(area, target, "stored")
        return target
    }

    /** Stream an imported GGUF model into private storage without loading it all into RAM. */
    @Synchronized
    fun importModel(displayName: String, input: InputStream): File {
        val name = sanitize(displayName.substringBeforeLast('.')) + ".gguf"
        require(name != ".gguf") { "اسم النموذج غير صالح." }
        val target = File(directory(WorkspaceArea.MODELS), name)
        val temporary = File(target.parentFile, name + ".part")
        input.use { source ->
            temporary.outputStream().buffered().use { output -> source.copyTo(output, 1024 * 1024) }
        }
        val valid = try {
            temporary.inputStream().use { stream ->
                val magic = ByteArray(4)
                stream.read(magic) == 4 && magic.contentEquals(byteArrayOf(0x47, 0x47, 0x55, 0x46))
            }
        } catch (_: Exception) { false }
        if (!valid) {
            temporary.delete()
            throw IllegalArgumentException("الملف ليس نموذج GGUF صالحاً.")
        }
        check(temporary.renameTo(target)) { "تعذر تثبيت ملف النموذج." }
        record(WorkspaceArea.MODELS, target, "imported")
        return target
    }

    @Synchronized
    fun saveCommand(name: String, text: String): File {
        require(text.isNotBlank()) { "الأمر فارغ." }
        return store(WorkspaceArea.COMMANDS, sanitize(name).ifBlank { "command" } + ".txt", text.toByteArray(Charsets.UTF_8))
    }

    @Synchronized
    fun saveKnowledge(name: String, text: String): File {
        require(text.isNotBlank()) { "المحتوى فارغ." }
        return store(WorkspaceArea.KNOWLEDGE, sanitize(name).ifBlank { "note" } + ".txt", text.toByteArray(Charsets.UTF_8))
    }

    /**
     * Save a new immutable revision. Existing versions are retained.
     * The latest pointer is updated only after the revision has been written.
     */
    @Synchronized
    fun saveRevision(relativeName: String, bytes: ByteArray, note: String = ""): File {
        val safeName = sanitize(relativeName).ifBlank { "change.bin" }
        val revisionId = dateFormat.format(Date()) + "_" + safeName
        val revision = File(directory(WorkspaceArea.MODIFICATIONS), revisionId)
        val temp = File(revision.parentFile, revision.name + ".tmp")
        temp.writeBytes(bytes)
        check(temp.renameTo(revision)) { "تعذر حفظ إصدار التعديل." }

        val latest = File(directory(WorkspaceArea.MODIFICATIONS), "LATEST.json")
        latest.writeText(
            JSONObject()
                .put("file", revision.name)
                .put("note", note)
                .put("saved_at", System.currentTimeMillis())
                .toString(2)
        )
        record(WorkspaceArea.MODIFICATIONS, revision, note)
        return revision
    }

    fun latestRevision(): File? = try {
        val pointer = File(directory(WorkspaceArea.MODIFICATIONS), "LATEST.json")
        if (!pointer.exists()) null
        else File(directory(WorkspaceArea.MODIFICATIONS), JSONObject(pointer.readText()).getString("file"))
            .takeIf { it.isFile }
    } catch (_: Exception) { null }

    fun list(area: WorkspaceArea): List<File> =
        directory(area).listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }
            ?.sortedByDescending { it.lastModified() }.orEmpty()

    fun availableBytes(): Long = root.usableSpace
    fun usedBytes(): Long = directoryBytes(root)

    fun delete(area: WorkspaceArea, fileName: String): Boolean {
        val file = File(directory(area), sanitize(fileName))
        if (!file.canonicalPath.startsWith(directory(area).canonicalPath + File.separator)) return false
        val deleted = file.delete()
        if (deleted) record(area, file, "deleted")
        return deleted
    }

    private fun record(area: WorkspaceArea, file: File, action: String) {
        val data = try { JSONObject(manifest.readText()) } catch (_: Exception) { JSONObject() }
        val items = data.optJSONArray("items") ?: JSONArray()
        items.put(
            JSONObject()
                .put("area", area.folder)
                .put("name", file.name)
                .put("action", action)
                .put("time", System.currentTimeMillis())
                .put("size", if (file.exists()) file.length() else 0L)
        )
        data.put("items", items)
        manifest.writeText(data.toString(2))
    }

    private fun sanitize(name: String): String =
        name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^\\p{L}\\p{N}._ -]"), "_")
            .trim().take(120)

    private fun directoryBytes(file: File): Long =
        if (file.isFile) file.length()
        else file.listFiles()?.sumOf(::directoryBytes) ?: 0L
}
