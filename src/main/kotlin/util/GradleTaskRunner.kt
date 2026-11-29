package util

import Publisher
import java.io.File
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/**
 * 统一执行构建页和合并页的 Gradle 任务。
 */
object GradleTaskRunner {
    fun exists(workingDirectory: File, javaPath: Path, task: String): Boolean {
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
        isCancelled: () -> Boolean
    ): Int? {
        val process = startChildProcess(
            listOf("gradlew", task),
            workingDirectory,
            javaPath,
            logger
        )
        while (process.isAlive) {
            if (isCancelled()) {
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
        if (exitCode == 0) {
            logger("完成")
        }
        return exitCode
    }
}
