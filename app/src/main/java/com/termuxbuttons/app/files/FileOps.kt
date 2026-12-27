package com.termuxbuttons.app.files

import android.webkit.MimeTypeMap
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Operacoes de arquivo do explorador (tudo bloqueante: chamar em IO). */
object FileOps {

    enum class SortMode(val label: String) {
        NAME("Nome"),
        NAME_DESC("Nome (Z-A)"),
        SIZE("Tamanho"),
        DATE("Data recente"),
        TYPE("Tipo")
    }

    data class Item(
        val file: File,
        val name: String,
        val isDir: Boolean,
        val size: Long,
        val modified: Long,
        val ext: String,
        val childCount: Int = 0
    )

    fun extension(name: String): String {
        val dot = name.lastIndexOf('.')
        return if (dot > 0 && dot < name.length - 1) name.substring(dot + 1).lowercase(Locale.ROOT) else ""
    }

    fun list(dir: File, showHidden: Boolean, sort: SortMode): List<Item> {
        val children = dir.listFiles() ?: return emptyList()
        val items = children.filter { showHidden || !it.name.startsWith(".") }.map { f ->
            Item(
                file = f,
                name = f.name,
                isDir = f.isDirectory,
                size = if (f.isDirectory) -1L else f.length(),
                modified = f.lastModified(),
                ext = extension(f.name),
                childCount = if (f.isDirectory) runCatching { f.listFiles()?.size ?: 0 }.getOrDefault(0) else 0
            )
        }
        return when (sort) {
            SortMode.NAME -> items.sortedWith(compareBy<Item> { !it.isDir }.thenBy { it.name.lowercase(Locale.ROOT) })
            SortMode.NAME_DESC -> items.sortedWith(compareBy<Item> { !it.isDir }.thenByDescending { it.name.lowercase(Locale.ROOT) })
            SortMode.SIZE -> items.sortedWith(compareBy<Item> { !it.isDir }.thenByDescending { it.size })
            SortMode.DATE -> items.sortedWith(compareBy<Item> { !it.isDir }.thenByDescending { it.modified })
            SortMode.TYPE -> items.sortedWith(compareBy<Item> { !it.isDir }.thenBy { it.ext }.thenBy { it.name.lowercase(Locale.ROOT) })
        }
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 0) return "—"
        if (bytes == 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.toDouble()
        var unit = 0
        while (value >= 1024.0 && unit < units.size - 1) {
            value /= 1024.0
            unit++
        }
        return if (unit == 0) "${bytes} ${units[unit]}"
        else String.format(Locale.getDefault(), "%.1f %s", value, units[unit])
    }

    fun formatDate(millis: Long): String {
        if (millis <= 0L) return "—"
        return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(millis))
    }

    fun mimeFor(file: File): String {
        val ext = extension(file.name)
        val fromMap = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        if (!fromMap.isNullOrEmpty()) return fromMap
        return when (ext) {
            "zip" -> "application/zip"
            "tar" -> "application/x-tar"
            "gz", "tgz" -> "application/gzip"
            "apk" -> "application/vnd.android.package-archive"
            "sh" -> "application/x-sh"
            "txt", "md", "log" -> "text/plain"
            "json" -> "application/json"
            "html", "htm" -> "text/html"
            else -> if (file.isDirectory) "inode/directory" else "application/octet-stream"
        }
    }

    fun isArchive(file: File): Boolean {
        val n = file.name.lowercase(Locale.ROOT)
        return n.endsWith(".zip") || n.endsWith(".tar") || n.endsWith(".tar.gz") || n.endsWith(".tgz")
    }

    /** Tamanho total da arvore (arquivos). Limitado para nao travar em arvores gigantes. */
    fun treeSize(root: File): Long {
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.addLast(root)
        var visited = 0
        while (stack.isNotEmpty()) {
            val f = stack.removeLast()
            visited++
            if (visited > 200_000) break
            if (f.isDirectory) {
                f.listFiles()?.forEach { stack.addLast(it) }
            } else {
                total += f.length()
            }
        }
        return total
    }

    fun uniqueIn(dir: File, desiredName: String, isDir: Boolean): File {
        var candidate = File(dir, desiredName)
        if (!candidate.exists()) return candidate
        val ext = extension(desiredName)
        val base = if (ext.isNotEmpty()) desiredName.dropLast(ext.length + 1) else desiredName
        var i = 1
        while (true) {
            val name = if (ext.isNotEmpty() && !isDir) "$base ($i).$ext" else "$base ($i)"
            candidate = File(dir, name)
            if (!candidate.exists()) return candidate
            i++
        }
    }

    class CancelledException : Exception("cancelado")

    private fun checkCancelled(isCancelled: () -> Boolean) {
        if (isCancelled()) throw CancelledException()
    }

    fun copyRecursively(
        src: File,
        dst: File,
        onProgress: (doneBytes: Long) -> Unit = {},
        isCancelled: () -> Boolean = { false }
    ) {
        if (src.isDirectory) {
            dst.mkdirs()
            val children = src.listFiles() ?: return
            for (child in children) {
                checkCancelled(isCancelled)
                copyRecursively(child, File(dst, child.name), onProgress, isCancelled)
            }
        } else {
            dst.parentFile?.mkdirs()
            FileInputStream(src).use { input ->
                FileOutputStream(dst).use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        onProgress(n.toLong())
                        checkCancelled(isCancelled)
                    }
                }
            }
            runCatching { dst.setLastModified(src.lastModified()) }
        }
    }

    fun moveRecursively(
        src: File,
        dst: File,
        onProgress: (doneBytes: Long) -> Unit = {},
        isCancelled: () -> Boolean = { false }
    ) {
        checkCancelled(isCancelled)
        if (src.renameTo(dst)) return
        copyRecursively(src, dst, onProgress, isCancelled)
        deleteRecursively(src, isCancelled)
    }

    fun deleteRecursively(file: File, isCancelled: () -> Boolean = { false }) {
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                checkCancelled(isCancelled)
                deleteRecursively(child, isCancelled)
            }
        }
        file.delete()
    }

    // ------------------------------------------------------------- ZIP

    fun zipTo(
        sources: List<File>,
        zipFile: File,
        onProgress: (doneBytes: Long) -> Unit = {},
        isCancelled: () -> Boolean = { false }
    ) {
        zipFile.parentFile?.mkdirs()
        val zipCanonical = zipFile.canonicalPath
        ZipOutputStream(FileOutputStream(zipFile).buffered()).use { zos ->
            zos.setLevel(6)
            for (src in sources) {
                val base = src.parentFile ?: src
                zipInto(zos, src, entryName = src.name, baseDir = base, zipCanonical, onProgress, isCancelled)
            }
        }
    }

    private fun zipInto(
        zos: ZipOutputStream,
        file: File,
        entryName: String,
        baseDir: File,
        zipCanonical: String,
        onProgress: (Long) -> Unit,
        isCancelled: () -> Boolean
    ) {
        checkCancelled(isCancelled)
        if (file.canonicalPath == zipCanonical) return
        val rel = file.relativeTo(baseDir).path.replace(File.separatorChar, '/')
        val name = if (file.isDirectory) "$rel/" else rel
        val entry = ZipEntry(name)
        entry.time = file.lastModified()
        zos.putNextEntry(entry)
        if (file.isDirectory) {
            zos.closeEntry()
            file.listFiles()?.forEach { child ->
                zipInto(zos, child, child.name, baseDir, zipCanonical, onProgress, isCancelled)
            }
        } else {
            FileInputStream(file).use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    zos.write(buf, 0, n)
                    onProgress(n.toLong())
                }
            }
            zos.closeEntry()
        }
    }

    fun unzipTo(
        zipFile: File,
        destDir: File,
        onProgress: (doneBytes: Long) -> Unit = {},
        isCancelled: () -> Boolean = { false }
    ) {
        destDir.mkdirs()
        val destCanon = destDir.canonicalPath
        ZipInputStream(FileInputStream(zipFile).buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                checkCancelled(isCancelled)
                val outFile = File(destDir, entry.name)
                val outCanon = outFile.canonicalPath
                if (outCanon == destCanon || outCanon.startsWith(destCanon + File.separator)) {
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { out ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                val n = zis.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                onProgress(n.toLong())
                                checkCancelled(isCancelled)
                            }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }

    // ------------------------------------------------------------- TAR

    fun extractArchive(
        archive: File,
        destDir: File,
        onProgress: (doneBytes: Long) -> Unit = {},
        isCancelled: () -> Boolean = { false }
    ) {
        val lower = archive.name.lowercase(Locale.ROOT)
        destDir.mkdirs()
        if (lower.endsWith(".zip")) {
            unzipTo(archive, destDir, onProgress, isCancelled)
            return
        }
        val raw: InputStream = FileInputStream(archive).buffered()
        val stream: InputStream = if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz")) {
            java.util.zip.GZIPInputStream(raw)
        } else {
            raw
        }
        stream.use { extractTar(it, destDir, onProgress, isCancelled) }
    }

    private fun extractTar(
        input: InputStream,
        destDir: File,
        onProgress: (Long) -> Unit,
        isCancelled: () -> Boolean
    ) {
        val destCanon = destDir.canonicalPath
        val header = ByteArray(512)
        var pendingName: String? = null
        var zeroBlocks = 0
        while (true) {
            checkCancelled(isCancelled)
            val read = readFullyOrEof(input, header)
            if (read < 512) break
            var headerZero = true
            for (hb in header) { if (hb != 0.toByte()) { headerZero = false; break } }
            if (headerZero) {
                zeroBlocks++
                if (zeroBlocks >= 2) break
                continue
            }
            zeroBlocks = 0
            var name = readTarString(header, 0, 100)
            val prefix = readTarString(header, 345, 155)
            if (prefix.isNotEmpty()) name = "$prefix/$name"
            val size = parseTarOctal(header, 124, 12)
            val type = header[156].toInt().toChar()
            val dataBytes = if (type == 'L') {
                val data = ByteArray(minOf(size, 4096L).toInt())
                readExactly(input, data, data.size)
                onProgress(data.size.toLong())
                skipFully(input, size - data.size)
                pendingName = String(data, Charsets.UTF_8).trim('\u0000')
                -1L // marcador: ja consumido
            } else {
                size
            }

            if (type == 'L') {
                continue
            }
            val entryName = pendingName ?: name
            pendingName = null
            val outFile = File(destDir, entryName)
            val outCanon = outFile.canonicalPath
            val safe = outCanon == destCanon || outCanon.startsWith(destCanon + File.separator)

            if (type == '5') {
                if (safe) outFile.mkdirs()
                skipFully(input, padded(size))
            } else {
                var remaining = size
                if (safe && (type == '0' || type == '\u0000' || type == '7')) {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (remaining > 0) {
                            val n = input.read(buf, 0, minOf(buf.size.toLong(), remaining).toInt())
                            if (n < 0) break
                            out.write(buf, 0, n)
                            onProgress(n.toLong())
                            remaining -= n
                            checkCancelled(isCancelled)
                        }
                    }
                } else {
                    // symlinks/hardlinks/tipos especiais: apenas pula os dados
                    if (safe && type == '2') {
                        // symlink nao restaurado por seguranca
                    }
                    skipFully(input, remaining)
                }
                skipFully(input, padded(size) - size)
            }
            if (dataBytes == -1L) continue
        }
    }

    private fun padded(size: Long): Long = ((size + 511) / 512) * 512

    private fun readTarString(block: ByteArray, offset: Int, length: Int): String {
        var end = offset
        val limit = offset + length
        while (end < limit && block[end] != 0.toByte()) end++
        return String(block, offset, end - offset, Charsets.UTF_8)
    }

    private fun parseTarOctal(block: ByteArray, offset: Int, length: Int): Long {
        val s = readTarString(block, offset, length).trim()
        if (s.isEmpty()) return 0L
        return s.toLongOrNull(8) ?: 0L
    }

    /** Le ate encher o buffer ou EOF. Retorna quantos bytes foram lidos. */
    private fun readFullyOrEof(input: InputStream, buf: ByteArray): Int {
        var total = 0
        while (total < buf.size) {
            val n = input.read(buf, total, buf.size - total)
            if (n < 0) break
            total += n
        }
        return total
    }

    private fun readExactly(input: InputStream, buf: ByteArray, length: Int) {
        var total = 0
        while (total < length) {
            val n = input.read(buf, total, length - total)
            if (n < 0) break
            total += n
        }
    }

    private fun skipFully(input: InputStream, count: Long) {
        var remaining = count
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                val b = ByteArray(minOf(8192L, remaining).toInt())
                val n = input.read(b)
                if (n < 0) break
                remaining -= n
            }
        }
    }

    /** Aspas simples estilo shell: 'a'\''b' */
    fun shellQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"
}
