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
