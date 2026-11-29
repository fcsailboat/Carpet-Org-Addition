package util

import Publisher
import config.AppConfiguration
import java.awt.Desktop
import java.io.File
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.zip.ZipInputStream
import kotlin.io.path.absolutePathString
import kotlin.io.path.inputStream

fun moveOrReplaceFile(from: Path, to: Path) {
    if (!from.toFile().isFile) {
        throw IllegalArgumentException("${from.absolutePathString()} is not a file")
    }
    Files.createDirectories(to.parent)
    if (Files.exists(to) && (!Files.isRegularFile(to) || !fileEquivalent(from, to))) {
        throw FileAlreadyExistsException(to.toString())
    }
    Files.move(from, to, StandardCopyOption.REPLACE_EXISTING)
}

fun copyOrReplaceFile(from: Path, to: Path) {
    if (!from.toFile().isFile) {
        throw IllegalArgumentException("${from.absolutePathString()} is not a file")
    }
    Files.createDirectories(to.parent)
    if (Files.exists(to) && (!Files.isRegularFile(to) || !fileEquivalent(from, to))) {
        throw FileAlreadyExistsException(to.toString())
    }
    Files.copy(from, to, StandardCopyOption.REPLACE_EXISTING)
}

fun archiveStagingFile(file: File) {
    archiveStagingFile(file, AppConfiguration.getArchive())
}

fun archiveStagingFile(file: File, archiveDirectory: File) {
    moveOrReplaceFile(file.toPath(), archiveDirectory.toPath().resolve(file.name))
}

private fun fileEquivalent(path1: Path, path2: Path): Boolean {
    if (Files.mismatch(path1, path2) == -1L) {
        return true
    }
    return try {
        zipContentAsByteArrays(path1) == zipContentAsByteArrays(path2)
    } catch (_: Exception) {
        false
    }
}

private fun zipContentAsByteArrays(zip: Path): List<EqualityByteArray> {
    val list = ArrayList<EqualityByteArray>()
    ZipInputStream(zip.inputStream().buffered()).use { input ->
        while (true) {
            val entry = input.nextEntry ?: break
            list.add(EqualityByteArray(entry.name.toByteArray(Charsets.UTF_8)))
            list.add(EqualityByteArray(input.readAllBytes()))
        }
    }
    return list
}

private class EqualityByteArray(arr: ByteArray) {
    private val bytes: ByteArray = arr

    override operator fun equals(other: Any?): Boolean {
        if (this === other) {
            return true
        }
        if (other === null || this.javaClass !== other.javaClass) {
            return false
        }
        return other is EqualityByteArray && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        return bytes.contentHashCode()
    }
}

fun revealInFileManager(file: File) {
    try {
        if (System.getProperty("os.name").lowercase().contains("win")) {
            Runtime.getRuntime().exec(arrayOf("explorer", "/select,", file.absolutePath))
        } else {
            try {
                Desktop.getDesktop().browseFileDirectory(file)
            } catch (_: Exception) {
                Desktop.getDesktop().open(if (file.isFile) file.parentFile else file)
            }
        }
    } catch (e: Exception) {
        Publisher.LOGGER.warn("Cannot reveal file in file manager: ${file.absolutePath}", e)
    }
}
