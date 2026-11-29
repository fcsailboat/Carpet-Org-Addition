import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import publish.MinecraftVersion
import java.io.BufferedInputStream
import java.io.File
import java.net.URI
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.absolutePathString

class AppConfiguration {
    companion object {
        private val GSON: Gson = GsonBuilder().setPrettyPrinting().create()
        private lateinit var configJson: JsonObject

        private val configSnapshot = ScopedValue.newInstance<JsonObject>()

        fun <T> withConfigSnapshot(block: () -> T): T {
            val operation = ScopedValue.CallableOp<T, RuntimeException> { block() }
            return ScopedValue.where(this.configSnapshot, this.copyConfig()).call(operation)
        }

        private fun copyConfig(): JsonObject {
            return GSON.fromJson(GSON.toJson(this.readConfig()), JsonObject::class.java)
        }

        fun getToken(): String {
            return readConfig().get("token")?.asString ?: ""
        }

        fun getGithubUsername(): String {
            return this.readConfig().get("github_username")?.asString
                ?.takeIf { it.isNotBlank() }
                ?: "x-access-token"
        }

        fun getGithubToken(): String {
            return this.readConfig().get("github_token")?.asString ?: ""
        }

        fun getDefaultSelectionVersions(): List<String> {
            val array: JsonArray = readConfig().get("selection_versions").asJsonArray
            return array.asList().stream().map { it.asString }.toList()
        }

        fun getDefaultSkipTests(): Boolean {
            return this.readConfig().get("default_skip_tests")?.asBoolean ?: false
        }

        fun getStagingConflictStrategy(): StagingConflictStrategy {
            return StagingConflictStrategy.fromConfigValue(
                this.readConfig().get("staging_conflict_strategy")?.asString
            )
        }

        fun isAutoArchiveAfterPublish(): Boolean {
            return this.readConfig().get("auto_archive_after_publish")?.asBoolean ?: false
        }

        fun getMixinAuditTarget(): MixinAuditTarget {
            return MixinAuditTarget.fromConfigValue(
                this.readConfig().get("mixin_audit_target")?.asString
            )
        }

        fun isRestoreBranchAfterTest(): Boolean {
            return this.readConfig().get("restore_branch_after_test")?.asBoolean ?: true
        }

        fun saveSettings(
            workingDirectory: File,
            selectionVersions: List<String>,
            javaPaths: Map<String, Path>,
            javaDepends: Map<String, Int>,
            githubUsername: String,
            stagingDirectory: File,
            archiveDirectory: File,
            defaultSkipTests: Boolean,
            stagingConflictStrategy: StagingConflictStrategy,
            mixinAuditTarget: MixinAuditTarget,
            autoArchiveAfterPublish: Boolean,
            restoreBranchAfterTest: Boolean
        ) {
            val file = this.getConfigFile()
            val json = if (file.isFile) {
                try {
                    GSON.fromJson(
                        Files.readString(file.toPath(), StandardCharsets.UTF_8),
                        JsonObject::class.java
                    )
                } catch (e: Exception) {
                    Publisher.LOGGER.warn("Failed to read config before saving: ", e)
                    this.readConfig()
                }
            } else {
                this.readConfig()
            }
            json.addProperty("working_directory", workingDirectory.absoluteFile.normalize().absolutePath)
            val array = JsonArray()
            selectionVersions.forEach { array.add(it) }
            json.add("selection_versions", array)
            val paths = JsonObject()
            javaPaths.forEach { (key, path) ->
                paths.addProperty(key, path.toAbsolutePath().normalize().absolutePathString())
            }
            json.add("java_paths", paths)
            val depends = JsonObject()
            javaDepends.forEach { (expression, version) -> depends.addProperty(expression, version) }
            json.add("java_depends", depends)
            json.addProperty("github_username", githubUsername)
            json.addProperty("staging_directory", stagingDirectory.absoluteFile.normalize().absolutePath)
            json.addProperty("archive_directory", archiveDirectory.absoluteFile.normalize().absolutePath)
            json.addProperty("default_skip_tests", defaultSkipTests)
            json.addProperty("staging_conflict_strategy", stagingConflictStrategy.configValue)
            json.addProperty("mixin_audit_target", mixinAuditTarget.configValue)
            json.addProperty("auto_archive_after_publish", autoArchiveAfterPublish)
            json.addProperty("restore_branch_after_test", restoreBranchAfterTest)
            file.parentFile.mkdirs()
            Files.writeString(file.toPath(), GSON.toJson(json), StandardCharsets.UTF_8)
            this.configJson = json
        }

        private fun getConfigDirectory(): File {
            return File("./publisher", "config")
        }

        fun getConfigFile(): File {
            return File(this.getConfigDirectory(), "config.json")
        }

        fun getRoot(): File {
            return File(".").absoluteFile.normalize()
        }

        fun getDefaultWorkingDirectory(): File {
            val json = this.readConfig()
            val path = json.getAsJsonPrimitive("working_directory")?.asString ?: "."
            return Path.of(path).toFile().absoluteFile.normalize()
        }

        fun getBuildOutput(workingDirectory: File): File {
            return File(workingDirectory, "build/libs")
        }

        fun getStaging(): File {
            return this.getConfiguredDirectory("staging_directory", File(this.getPublisher(), "dist/staging"))
        }

        fun getArchive(): File {
            return this.getConfiguredDirectory("archive_directory", File(this.getPublisher(), "dist/archive"))
        }

        private fun getConfiguredDirectory(key: String, default: File): File {
            val value = this.readConfig().get(key)?.asString
            val directory = if (value.isNullOrBlank()) default else File(value)
            val normalized = directory.absoluteFile.normalize()
            if (!normalized.exists()) {
                normalized.mkdirs()
            }
            return normalized
        }

        private fun getPublisher(): File {
            return File(this.getRoot(), "publisher")
        }

        fun getJavaPath(version: Int): Path {
            val map = this.readConfig().get("java_paths")
                ?.asJsonObject?.entrySet()
                ?.associate { (key, value) -> key to Path.of(value.asString) }
                ?: mapOf()
            return map["java_$version"]
                ?: throw IllegalArgumentException("Missing or invalid 'java_paths' for version $version")
        }

        fun getJavaPaths(): Map<String, Path> {
            return this.readConfig().get("java_paths")
                ?.asJsonObject
                ?.entrySet()
                ?.associate { (key, value) -> key to Path.of(value.asString) }
                ?: mapOf()
        }

        fun getJavaDepends(): LinkedHashMap<String, Int> {
            val map = LinkedHashMap<String, Int>()
            this.readConfig().get("java_depends")
                ?.asJsonObject
                ?.entrySet()
                ?.forEach { (key, value) -> map[key] = value.asInt }
            return map
        }

        fun getJavaDependVersion(minecraftVersion: String): Int {
            val entries = this.readConfig().get("java_depends")?.asJsonObject?.entrySet() ?: setOf()
            for ((key, value) in entries) {
                val predicate = this.parseJavaDependVersion(key)
                if (predicate(minecraftVersion)) {
                    return value.asJsonPrimitive.asInt
                }
            }
            throw IllegalArgumentException(minecraftVersion)
        }

        private fun parseJavaDependVersion(expression: String): (String) -> Boolean {
            val rule = JavaDependRule.parse(expression)
            return { version -> rule.contains(MinecraftVersion(version)) }
        }

        fun getFreshCachedVersionSupport(): List<String>? {
            val file = File(this.getConfigDirectory(), "cache.json")
            if (!file.isFile) {
                return null
            }
            return try {
                val json = GSON.fromJson(
                    Files.readString(file.toPath(), StandardCharsets.UTF_8),
                    JsonObject::class.java
                )
                val timestamp = json.get("timestamp")?.asJsonPrimitive?.asLong ?: 0L
                if (System.currentTimeMillis() - timestamp >= 3600L * 1000) {
                    return null
                }
                json.getAsJsonArray("versions")?.map { it.asString }
            } catch (e: Exception) {
                Publisher.LOGGER.warn("Failed to read game version cache: ", e)
                null
            }
        }

        fun getCachedVersionSupport(): List<String>? {
            val file = File(this.getConfigDirectory(), "cache.json")
            if (!file.isFile) {
                return null
            }
            return try {
                val json = GSON.fromJson(
                    Files.readString(file.toPath(), StandardCharsets.UTF_8),
                    JsonObject::class.java
                )
                json.getAsJsonArray("versions")?.map { it.asString }
            } catch (e: Exception) {
                Publisher.LOGGER.warn("Failed to read game version cache: ", e)
                null
            }
        }

        fun getVersionSupport(): List<String> {
            val cached = this.getFreshCachedVersionSupport()
            if (!cached.isNullOrEmpty()) {
                return cached
            }
            val versions = this.listMinecraftVersions()
            val file = File(this.getConfigDirectory(), "cache.json")
            file.parentFile.mkdirs()
            val json = JsonObject()
            json.addProperty("timestamp", System.currentTimeMillis())
            val array = JsonArray()
            versions.forEach { array.add(it) }
            json.add("versions", array)
            Files.writeString(file.toPath(), GSON.toJson(json), StandardCharsets.UTF_8)
            return versions
        }

        private fun listMinecraftVersions(): List<String> {
            Publisher.LOGGER.info("Getting game version online")
            val url = URI.create("https://api.modrinth.com/v3/loader_field?loader_field=game_versions").toURL()
            val connection = url.openConnection()
            connection.connectTimeout = 5000
            connection.readTimeout = 10000
            val input = BufferedInputStream(connection.getInputStream())
            val result: String
            input.use {
                val bytes = it.readAllBytes()
                result = String(bytes, StandardCharsets.UTF_8)
            }
            val array = GSON.fromJson(result, JsonArray::class.java)
            return array.asList().stream()
                .map { it.asJsonObject }
                .map { it.get("value") }
                .map { it.asString }
                .toList()
        }

        private fun readConfig(): JsonObject {
            if (this.configSnapshot.isBound()) {
                return this.configSnapshot.get()
            }
            if (this::configJson.isInitialized) {
                return this.configJson
            }
            val file = File(this.getConfigDirectory(), "config.json")
            if (!file.exists()) {
                val json = initConfig()
                file.parentFile.mkdirs()
                file.writeText(GSON.toJson(json))
            }
            val text = file.readText()
            this.configJson = GSON.fromJson(text, JsonObject::class.java)
            return this.configJson
        }

        private fun initConfig(): JsonObject {
            val json = JsonObject()
            json.add("selection_versions", JsonArray())
            json.addProperty("token", "*".repeat(64))
            json.addProperty("working_directory", Path.of(".").absolutePathString())
            val javaPaths = JsonObject()
            javaPaths.addProperty("java_${Runtime.version().feature()}", System.getProperty("java.home"))
            json.add("java_paths", javaPaths)
            val javaDepends = JsonObject()
            javaDepends.addProperty("1.20.4-", 17)
            javaDepends.addProperty("1.20.5-1.21.11", 21)
            javaDepends.addProperty("26.1+", 25)
            json.add("java_depends", javaDepends)
            Publisher.LOGGER.info("Init config/config.json")
            return json
        }
    }
}
