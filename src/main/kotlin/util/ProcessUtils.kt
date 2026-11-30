package util

import Publisher
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import kotlin.io.path.absolutePathString

fun startChildProcess(
    command: List<String>,
    directory: File,
    javaPath: Path,
    logger: (String) -> Unit = {}
): Process {
    val list = ArrayList<String>()
    list.add("cmd")
    list.add("/c")
    list.addAll(command)
    val processBuilder = ProcessBuilder(list)
    processBuilder.directory(directory)
    processBuilder.redirectErrorStream(true)
    processBuilder.environment()["JAVA_HOME"] = javaPath.absolutePathString()
    val process = processBuilder.start()
    Thread({
        try {
            process.inputStream.bufferedReader(StandardCharsets.UTF_8).use { reader ->
                while (true) {
                    val line = reader.readLine() ?: break
                    logger(line)
                }
            }
        } catch (e: Exception) {
            Publisher.LOGGER.warn("Failed to read child process output: ", e)
        }
    }, "Child Process Output").apply {
        this.isDaemon = true
        this.start()
    }
    return process
}

private val ANSI_ESCAPE = Regex("\u001B\\[[0-?]*[ -/]*[@-~]")

/**
 * 去除子进程输出中的终端控制序列。
 */
fun String.stripTerminalControl(): String {
    return this.replace(ANSI_ESCAPE, "")
        .replace("\r", "")
        .filter { it == '\t' || (it.code >= 0x20 && it.code != 0x7F) }
}
