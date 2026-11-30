package util

import Publisher
import java.io.File
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/**
 * Gradle 任务执行器。
 */
object GradleTaskRunner {
    fun exists(workingDirectory: File, javaPath: Path, task: String): Boolean {
        Publisher.LOGGER.debug("Checking Gradle task '$task' in ${workingDirectory.absolutePath}")
        val process = try {
            startChildProcess(
                listOf("gradlew", "-q", "help", "--task", task),
                workingDirectory,
                javaPath
            )
        } catch (e: Exception) {
            Publisher.LOGGER.warn("Cannot check Gradle task: $task", e)
            return false
        }
        return try {
            if (!process.waitFor(30, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                return false
            }
            process.exitValue() == 0
        } catch (_: InterruptedException) {
            process.destroyForcibly()
            Thread.currentThread().interrupt()
            false
        }
    }

    fun run(
        workingDirectory: File,
        javaPath: Path,
        task: String,
        logger: (String) -> Unit,
        isCancelled: () -> Boolean,
        noDaemon: Boolean = false,
        onStarted: (Process) -> Unit = {}
    ): Int? {
        Publisher.LOGGER.info("Running Gradle task '$task' in ${workingDirectory.absolutePath}")
        val command = ArrayList<String>()
        command.add("gradlew")
        if (noDaemon) {
            command.add("--no-daemon")
        }
        command.add(task)
        val process = startChildProcess(
            command,
            workingDirectory,
            javaPath,
            logger
        )
        onStarted(process)
        while (process.isAlive) {
            if (isCancelled()) {
                Publisher.LOGGER.warn("Gradle task '$task' cancelled")
                process.destroy()
                process.destroyForcibly()
                return null
            }
            try {
                process.waitFor(200, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                process.destroyForcibly()
                Thread.currentThread().interrupt()
                return null
            }
        }
        val exitCode = process.exitValue()
        Publisher.LOGGER.info("Gradle task '$task' exited with code $exitCode")
        return exitCode
    }
}
