package publish

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import version.MinecraftVersion
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

class ModMetadata {
    val file: File
    val version: String
    val mcVersion: MinecraftVersion
    val id: String
    val subtitle: String
    val gameVersions: List<String>
    val timestamp: Long

    constructor(file: File) {
        this.file = file
        val zip = ZipFile(file)
        zip.use { zip ->
            val entry: ZipEntry = zip.getEntry("fabric.mod.json") ?: throw IllegalArgumentException()
            val input = zip.getInputStream(entry)
            input.use { stream ->
                val json = GSON.fromJson(String(stream.readAllBytes()), JsonObject::class.java)
                this.version = json.get("version").asString
                this.id = json.get("id").asString
                val mcVersion = json.getAsJsonObject("depends").get("minecraft").asString
                this.mcVersion = MinecraftVersion(this.parseMcVersion(mcVersion))
                val custom: JsonObject? = json.get("custom")?.asJsonObject
                val buildTimestamp = (custom?.get("build_timestamp") ?: custom?.get("buildTimestamp"))?.asString
                if (buildTimestamp == null) {
                    this.timestamp = 0L
                } else {
                    val formatter = DateTimeFormatter.ofPattern("yyMMddHHmm").withZone(ZoneOffset.UTC)
                    val accessor = formatter.parse(buildTimestamp)
                    this.timestamp = Instant.from(accessor).toEpochMilli()
                }
            }
            this.subtitle = "${this.id}-mc${this.mcVersion}-${this.version}"
            this.gameVersions = this.allDependGameVersions()
        }
    }

    @Suppress("unused")
    constructor(file: File, unit: Unit) {
        this.file = file
        this.version = "0.0.0"
        this.mcVersion = MinecraftVersion("?")
        this.id = "???"
        this.subtitle = "???"
        this.gameVersions = listOf()
        this.timestamp = 0L
    }

    private fun allDependGameVersions(): List<String> {
        return JarUploader.versions.filter { this.match(it) }.reversed()
    }

    private fun match(version: String): Boolean {
        val mcVersion = this.mcVersion.toString()
        if (mcVersion == version) {
            return true
        }
        val arr = mcVersion.split(".")
        if (arr.size == 3 && (arr[2] == "x" || arr[2] == "X" || arr[2] == "*")) {
            val regex = Regex("${arr[0]}\\.${arr[1]}(\\.\\d+)?")
            return version.matches(regex)
        } else {
            return false
        }
    }

    private fun parseMcVersion(mcVersion: String): String {
        if ("alpha." in mcVersion) {
            return mcVersion.replace("alpha.", "snapshot-")
        }
        if ("pre." in mcVersion) {
            return mcVersion.replace("pre.", "pre-")
        }
        if ("rc." in mcVersion) {
            return mcVersion.replace("rc.", "rc-")
        }
        if ("*" in mcVersion) {
            return mcVersion.replace("*", "x")
        }
        return mcVersion
    }

    fun getFormatTime(): String {
        return Instant.ofEpochMilli(this.timestamp).atZone(ZoneOffset.UTC).format(TIME_PRINT_FORMATTER)
    }

    operator fun compareTo(other: ModMetadata): Int {
        if (this === other) {
            return 0
        }
        val n = this.mcVersion.compareTo(other.mcVersion)
        if (n == 0) {
            return this.file.compareTo(other.file)
        }
        return n
    }

    override fun equals(other: Any?): Boolean {
        if (other == null) {
            return false
        }
        if (this === other) {
            return true
        }
        if (this.javaClass == other.javaClass) {
            return this.file == (other as ModMetadata).file
        }
        return false
    }

    override fun hashCode(): Int {
        return this.file.hashCode()
    }

    companion object {
        private val GSON: Gson = GsonBuilder().create()
        private val TIME_PRINT_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    }
}
