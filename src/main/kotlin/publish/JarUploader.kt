package publish

import Publisher
import com.google.gson.Gson
import config.AppConfiguration
import org.apache.hc.client5.http.classic.methods.HttpPost
import org.apache.hc.client5.http.config.ConnectionConfig
import org.apache.hc.client5.http.config.RequestConfig
import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder
import org.apache.hc.client5.http.impl.classic.HttpClients
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder
import org.apache.hc.core5.http.ContentType
import org.apache.hc.core5.http.HttpEntity
import org.apache.hc.core5.http.io.entity.EntityUtils
import org.apache.hc.core5.util.Timeout
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.*

class JarUploader {
    private val file: File
    private val metadata: ModMetadata
    private val logger: (String) -> Unit

    constructor(metadata: ModMetadata, logger: (String) -> Unit) {
        this.file = metadata.file
        this.metadata = metadata
        this.logger = logger
    }

    fun upload(listed: Boolean): Int {
        if (this.metadata.gameVersions.isEmpty()) {
            throw ModMetadataException("${this.metadata.subtitle} is not applicable to any Minecraft version")
        }
        val code = this.request(listed)
        this.logger("完成发布")
        return code
    }

    private fun request(listed: Boolean): Int {
        this.logger("正在创建请求")
        val body: HashMap<String, Any> = HashMap()
        body["name"] = this.metadata.subtitle
        body["version_number"] = this.metadata.version
        body["version_type"] = "release"
        body["dependencies"] = this.depend()
        body["game_versions"] = this.metadata.gameVersions
        body["loaders"] = Collections.singletonList("fabric")
        body["project_id"] = PROJECT
        body["file_parts"] = Collections.singletonList(this.file.name)
        body["primary_file"] = this.file.name
        body["featured"] = true
        body["status"] = if (listed) "listed" else "unlisted"
        val json: String = GSON.toJson(body)
        val connectionConfig = ConnectionConfig.custom()
            .setConnectTimeout(Timeout.ofSeconds(10))
            .build()
        val connectionManager = PoolingHttpClientConnectionManagerBuilder.create()
            .setDefaultConnectionConfig(connectionConfig)
            .build()
        val httpClient = HttpClients.custom()
            .setConnectionManager(connectionManager)
            .build()
        httpClient.use { httpClient ->
            val post = HttpPost(URL)
            post.config = RequestConfig.custom()
                .setResponseTimeout(Timeout.ofSeconds(60))
                .build()
            post.setHeader("Authorization", AppConfiguration.getToken())
            post.setHeader("User-Agent", "https://github.com/fcsailboat/Carpet-Org-Addition")
            val builder = MultipartEntityBuilder.create()
            builder.addBinaryBody(
                "data",
                json.toByteArray(StandardCharsets.UTF_8),
                ContentType.APPLICATION_JSON,
                "data.json"
            )
            builder.addBinaryBody(
                this.file.name,
                this.file,
                ContentType.APPLICATION_OCTET_STREAM,
                this.file.name
            )
            val entity: HttpEntity = builder.build()
            post.entity = entity
            this.logger("正在发布")
            val response = httpClient.execute(post) {
                val entity = it.entity
                val message = if (entity == null) null else EntityUtils.toString(entity)
                if (it.code != EFFECTIVE_RESPONSE && entity != null) {
                    Publisher.LOGGER.error(message)
                }
                return@execute Pair(it.code, message)
            }
            if (response.first != EFFECTIVE_RESPONSE) {
                throw ModrinthPublishException(response.first, response.second)
            }
            return response.first
        }
    }

    private fun depend(): List<Map<String, Any>> {
        return listOf(
            mapOf("project_id" to CARPET, "dependency_type" to "required"),
            mapOf("project_id" to FABRIC_API, "dependency_type" to "required")
        )
    }

    companion object {
        private const val CARPET = "TQTTVgYE"
        private const val FABRIC_API = "P7dR8mSH"
        private const val PROJECT = "L0bOPIqR"
        private const val URL = "https://api.modrinth.com/v2/version"
        private const val EFFECTIVE_RESPONSE = 200
        private val GSON: Gson = Gson()
        val versions: List<String> = AppConfiguration.getVersionSupport()

        /**
         * 提前触发版本列表的初始化，避免首次解析模组元数据时在JavaFX线程上读取缓存或联网。
         */
        fun ensureVersionSupportLoaded(): List<String> {
            return versions
        }
    }
}
