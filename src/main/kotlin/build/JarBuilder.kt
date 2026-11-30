package build

import Publisher
import config.AppConfiguration
import org.eclipse.jgit.api.Git
import util.copyOrReplaceFile
import util.moveOrReplaceFile
import util.startChildProcess
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.io.path.absolutePathString

class JarBuilder {
    private val git: Git
    private val branch: String
    private val skipTests: Boolean
    private val logger: (String) -> Unit
    private val processLogger: (String) -> Unit
    private val onProcessStarted: (Process) -> Unit
    private val workingDirectory: File

    constructor(
        git: Git,
        workingDirectory: File,
        branch: String,
        skipTests: Boolean,
        logger: (String) -> Unit,
        processLogger: (String) -> Unit,
        onProcessStarted: (Process) -> Unit = {}
    ) {
        this.git = git
        this.workingDirectory = workingDirectory
        this.branch = branch
        this.skipTests = skipTests
        this.logger = logger
        this.processLogger = processLogger
        this.onProcessStarted = onProcessStarted
    }

    fun run() {
        Publisher.LOGGER.info("Building branch ${this.branch}")
        this.logger("开始")
        this.switch()
        this.archive()
        this.build()
        this.copyToStaging()
        Publisher.LOGGER.info("Finished building branch ${this.branch}")
        this.logger("完成")
    }

    private fun copyToStaging() {
        val files = AppConfiguration.getBuildOutputDirectory(this.workingDirectory).listFiles()
            ?: throw IllegalArgumentException("构建输出目录不存在")
        val jars = files.filter { file ->
            file.isFile && "sources" !in file.name && file.name.endsWith(".jar")
        }
        if (jars.size != 1) {
            throw IllegalStateException("构建产物应恰好包含一个jar，实际为${jars.size}个")
        }
        val file = jars.single()
        val from = file.toPath()
        val to = File(AppConfiguration.getStaging(), file.name).toPath()
        this.logger("正在复制文件：${file.name}")
        copyOrReplaceFile(from, to)
        Publisher.LOGGER.info("File ${from.absolutePathString()} has been copied to ${to.absolutePathString()}")
    }

    private fun archive() {
        val output = AppConfiguration.getBuildOutputDirectory(this.workingDirectory)
        val archive = File(output, "archive")
        if (!archive.exists()) {
            archive.mkdirs()
        }
        val files = output.listFiles()?.toList() ?: listOf()
        for (file in files) {
            if (file.isFile) {
                moveOrReplaceFile(file.toPath(), archive.resolve(file.name).toPath())
            }
        }
    }

    private fun switch() {
        Publisher.LOGGER.info("Checking out branch ${this.branch}")
        this.logger("切换到${this.branch}分支")
        this.git.checkout().setName(this.branch).call()
    }

    private fun build() {
        this.logger("开始构建：${this.branch}")
        var lastError: Exception? = null
        repeat(3) { attempt ->
            val number = attempt + 1
            this.logger("正在进行第${number}次尝试")
            Publisher.LOGGER.info("[${this.branch}] The $number attempt is currently underway")
            try {
                this.tryBuild()
                Publisher.LOGGER.info("[${this.branch}] Completed")
                return
            } catch (e: Exception) {
                lastError = e
                Publisher.LOGGER.warn("[${this.branch}] Build failed:", e)
            }
        }
        throw IllegalStateException("[${this.branch}] 构建失败，已尝试3次", lastError)
    }

    private fun tryBuild() {
        val command = buildList {
            add("gradlew")
            add("build")
            if (this@JarBuilder.skipTests) {
                add("-x")
                add("test")
            }
        }
        val javaVersion = AppConfiguration.getJavaDependVersion(this.branch)
        this.logger("Java版本：$javaVersion")
        val javaPath = AppConfiguration.getJavaPath(javaVersion)
        val process = startChildProcess(command, this.workingDirectory, javaPath) { line ->
            this.processLogger(line)
        }
        this.onProcessStarted(process)
        Publisher.LOGGER.info("JAVA_HOME=${javaPath.absolutePathString()}")
        Publisher.LOGGER.info("Working directory: ${this.workingDirectory}")
        // 为依赖下载留出时间
        val finished = process.waitFor(600, TimeUnit.SECONDS)
        if (finished) {
            val code = process.exitValue()
            if (code == 0) {
                this.logger("构建成功！")
                return
            } else {
                this.logger("构建失败，退出码：$code")
                throw IllegalStateException("[${this.branch}] Build jar failed, exit code: $code")
            }
        }
        process.destroyForcibly()
        throw IllegalStateException("[${this.branch}] Command execution timeout")
    }
}
