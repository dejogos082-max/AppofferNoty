package com.example.domain.mcp

import android.util.Log
import com.example.data.model.AffiliateOffer
import com.example.data.model.OfferCategory
import com.example.data.model.PromoCampaign
import com.example.domain.intelligence.MkGlobalMemoryItem
import com.example.domain.intelligence.MkIntelligenceIntentParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class McpCatalogSnapshot(
    val offers: List<AffiliateOffer> = emptyList(),
    val categories: List<OfferCategory> = emptyList(),
    val campaigns: List<PromoCampaign> = emptyList(),
    val globalMemories: List<MkGlobalMemoryItem> = emptyList()
)

data class McpEndpointTestResult(
    val success: Boolean,
    val endpointUrl: String,
    val protocolVersion: String = "",
    val toolsCount: Int = 0,
    val activeOffersCount: Int = 0,
    val latencyMs: Long = 0L,
    val message: String = ""
)

data class McpLocalMirrorStatus(
    val isRunning: Boolean = false,
    val localUrl: String = "",
    val port: Int = DEFAULT_LOCAL_MCP_PORT,
    val servedRequestsCount: Int = 0,
    val lastError: String? = null
) {
    companion object {
        const val DEFAULT_LOCAL_MCP_PORT = 8787
    }
}

/**
 * Open Model Context Protocol (MCP JSON-RPC 2.0) Engine & Optional Embedded HTTP Mirror
 * for FrontMK Offers.
 *
 * - Provides the exact same 7 open tools & 4 public resources as the Cloudflare Worker public
 *   internet MCP server (`/mcp` & `/mcp/manifest.json`).
 * - Can run a lightweight local Wi-Fi/LAN HTTP MCP mirror (`http://<ip>:8787/mcp`, CORS `*`, zero auth)
 *   for instant testing with local AI agents & bots, AND tests any public internet MCP server URL live!
 */
@Singleton
class MkOpenMcpServer @Inject constructor() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    @Volatile
    private var latestSnapshot: McpCatalogSnapshot = McpCatalogSnapshot()

    private val _mirrorStatus = MutableStateFlow(McpLocalMirrorStatus())
    val mirrorStatus: StateFlow<McpLocalMirrorStatus> = _mirrorStatus.asStateFlow()

    private val testHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    fun updateCatalogSnapshot(snapshot: McpCatalogSnapshot) {
        latestSnapshot = snapshot
    }

    fun startLocalMirror(port: Int = McpLocalMirrorStatus.DEFAULT_LOCAL_MCP_PORT) {
        if (serverSocket != null && _mirrorStatus.value.isRunning) return
        stopLocalMirror()

        acceptJob = scope.launch {
            try {
                val socket = ServerSocket(port)
                serverSocket = socket
                val ip = resolveDeviceLanIpv4() ?: "127.0.0.1"
                val url = "http://$ip:$port/mcp"
                _mirrorStatus.value = McpLocalMirrorStatus(
                    isRunning = true,
                    localUrl = url,
                    port = port,
                    servedRequestsCount = _mirrorStatus.value.servedRequestsCount,
                    lastError = null
                )
                Log.i(TAG, "Open Local MCP Mirror started on $url")

                while (isActive && !socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    launch {
                        handleHttpClient(client, url)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start local MCP HTTP mirror", e)
                _mirrorStatus.value = McpLocalMirrorStatus(
                    isRunning = false,
                    localUrl = "",
                    port = port,
                    lastError = e.localizedMessage ?: "Porta $port indisponível"
                )
            }
        }
    }

    fun stopLocalMirror() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptJob?.cancel()
        acceptJob = null
        _mirrorStatus.value = _mirrorStatus.value.copy(isRunning = false, localUrl = "")
    }

    private fun handleHttpClient(socket: Socket, endpointUrl: String) {
        socket.use { client ->
            client.soTimeout = 8_000
            val input = BufferedInputStream(client.getInputStream())
            val output = client.getOutputStream()

            val headerBytes = readUntilHeaderEnd(input) ?: return
            val headerText = String(headerBytes, Charsets.UTF_8)
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull().orEmpty().split(" ")
            if (requestLine.size < 2) return

            val method = requestLine[0].uppercase()
            val path = requestLine[1].substringBefore("?")
            val contentLength = lines
                .firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                ?.substringAfter(":")
                ?.trim()
                ?.toIntOrNull()
                ?.coerceIn(0, 256 * 1024)
                ?: 0

            val bodyString = if (contentLength > 0) {
                val buf = ByteArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val n = input.read(buf, read, contentLength - read)
                    if (n <= 0) break
                    read += n
                }
                String(buf, 0, read, Charsets.UTF_8)
            } else {
                ""
            }

            if (method == "OPTIONS") {
                writeHttpResponse(output, 204, "No Content", "")
                return
            }

            _mirrorStatus.value = _mirrorStatus.value.copy(
                servedRequestsCount = _mirrorStatus.value.servedRequestsCount + 1
            )

            if (method == "GET" && (path == "/mcp" || path == "/mcp/" || path == "/mcp/manifest.json" || path == "/")) {
                val manifest = buildDiscoveryManifest(endpointUrl).toString(2)
                writeHttpResponse(output, 200, "OK", manifest)
                return
            }

            if (method == "POST" && (path == "/mcp" || path == "/mcp/")) {
                val rpcReply = handleJsonRpc(bodyString, latestSnapshot)
                if (rpcReply == null) {
                    writeHttpResponse(output, 202, "Accepted", "")
                } else {
                    writeHttpResponse(output, 200, "OK", rpcReply)
                }
                return
            }

            val notFound = JSONObject()
                .put("ok", false)
                .put("error", "Use GET /mcp/manifest.json ou POST /mcp (JSON-RPC 2.0)")
                .toString()
            writeHttpResponse(output, 404, "Not Found", notFound)
        }
    }

    private fun readUntilHeaderEnd(input: BufferedInputStream): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        var matched = 0
        val delimiter = byteArrayOf('\r'.code.toByte(), '\n'.code.toByte(), '\r'.code.toByte(), '\n'.code.toByte())
        while (out.size() < 32 * 1024) {
            val b = input.read()
            if (b == -1) return if (out.size() > 0) out.toByteArray() else null
            out.write(b)
            matched = if (b.toByte() == delimiter[matched]) matched + 1 else if (b.toByte() == delimiter[0]) 1 else 0
            if (matched == delimiter.size) return out.toByteArray()
        }
        return out.toByteArray()
    }

    private fun writeHttpResponse(output: OutputStream, status: Int, reason: String, body: String) {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $status $reason\r\n")
            append("Content-Type: application/json; charset=utf-8\r\n")
            append("Content-Length: ${bodyBytes.size}\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type, Accept, Mcp-Session-Id\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(Charsets.UTF_8))
        if (bodyBytes.isNotEmpty()) output.write(bodyBytes)
        output.flush()
    }

    /**
     * Executes a real live MCP JSON-RPC 2.0 handshake (`initialize` -> `tools/list` ->
     * `tools/call(get_catalog_overview)`) against any HTTP MCP server URL (public Cloudflare
     * Worker on the internet OR local mirror).
     */
    suspend fun testMcpEndpointLive(rawUrl: String): McpEndpointTestResult = withContext(Dispatchers.IO) {
        val cleanUrl = sanitizeMcpEndpointUrl(rawUrl)
        if (cleanUrl.isBlank()) {
            return@withContext McpEndpointTestResult(
                success = false,
                endpointUrl = rawUrl,
                message = "Informe uma URL HTTP/HTTPS válida do servidor MCP."
            )
        }
        val startMs = System.currentTimeMillis()
        try {
            val mediaType = "application/json; charset=utf-8".toMediaType()

            fun postRpc(payload: JSONObject): JSONObject {
                val req = Request.Builder()
                    .url(cleanUrl)
                    .post(payload.toString().toRequestBody(mediaType))
                    .header("Accept", "application/json")
                    .build()
                testHttpClient.newCall(req).execute().use { res ->
                    val text = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        throw IllegalStateException("Servidor respondeu HTTP ${res.code}")
                    }
                    return JSONObject(text)
                }
            }

            // 1. initialize
            val initJson = postRpc(
                JSONObject()
                    .put("jsonrpc", "2.0")
                    .put("id", 1)
                    .put("method", "initialize")
                    .put(
                        "params",
                        JSONObject()
                            .put("protocolVersion", MCP_PROTOCOL_VERSION)
                            .put("capabilities", JSONObject())
                            .put("clientInfo", JSONObject().put("name", "frontmk-android-tester").put("version", "1.0"))
                    )
            )
            val initResult = initJson.optJSONObject("result")
                ?: throw IllegalStateException(initJson.optJSONObject("error")?.optString("message") ?: "Resposta initialize inválida")
            val protocol = initResult.optString("protocolVersion", MCP_PROTOCOL_VERSION)

            // 2. tools/list
            val toolsJson = postRpc(
                JSONObject().put("jsonrpc", "2.0").put("id", 2).put("method", "tools/list")
            )
            val toolsArr = toolsJson.optJSONObject("result")?.optJSONArray("tools") ?: JSONArray()

            // 3. tools/call(get_catalog_overview)
            val overviewJson = postRpc(
                JSONObject()
                    .put("jsonrpc", "2.0")
                    .put("id", 3)
                    .put("method", "tools/call")
                    .put(
                        "params",
                        JSONObject()
                            .put("name", "get_catalog_overview")
                            .put("arguments", JSONObject())
                    )
            )
            val structured = overviewJson.optJSONObject("result")?.optJSONObject("structuredContent")
            val offersCount = structured?.optInt("totalActiveOffers", 0) ?: 0
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)

            McpEndpointTestResult(
                success = true,
                endpointUrl = cleanUrl,
                protocolVersion = protocol,
                toolsCount = toolsArr.length(),
                activeOffersCount = offersCount,
                latencyMs = latency,
                message = "MCP ativo ($protocol) • ${toolsArr.length()} ferramentas • $offersCount ofertas ao vivo (${latency}ms)"
            )
        } catch (e: Exception) {
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            McpEndpointTestResult(
                success = false,
                endpointUrl = cleanUrl,
                latencyMs = latency,
                message = "Falha ao conectar: ${e.localizedMessage?.take(110) ?: e.javaClass.simpleName}"
            )
        }
    }

    companion object {
        private const val TAG = "MkOpenMcpServer"
        const val MCP_PROTOCOL_VERSION = "2024-11-05"
        const val DEFAULT_PUBLIC_MCP_PLACEHOLDER = "https://appoffer-media-api.frontmk-rafael.workers.dev/mcp"

        val EXPOSED_TOOL_SUMMARIES: List<Pair<String, String>> = listOf(
            "get_catalog_overview" to "Resumo completo do catálogo, totais e descontos",
            "list_categories" to "Categorias ativas e contagem de ofertas",
            "list_new_promotions" to "Novas promoções e campanhas públicas recentes",
            "list_flash_deals" to "Ofertas relâmpago ordenadas por desconto",
            "search_offers" to "Busca por termo, categoria, loja, preço e desconto",
            "get_offer_details" to "Detalhes completos da oferta e histórico de preços",
            "get_trending_memory" to "Tendências e descobertas coletivas da MK"
        )

        fun sanitizeMcpEndpointUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isBlank()) return ""
            if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return ""
            return if (trimmed.endsWith("/mcp")) trimmed else "$trimmed/mcp"
        }

        fun buildMcpClientConfigJson(endpointUrl: String): String {
            val target = endpointUrl.ifBlank { DEFAULT_PUBLIC_MCP_PLACEHOLDER }
            return JSONObject()
                .put(
                    "mcpServers",
                    JSONObject().put(
                        "frontmk-offers",
                        JSONObject()
                            .put("url", target)
                            .put("transport", "http")
                    )
                )
                .toString(2)
        }

        fun resolveDeviceLanIpv4(): String? {
            return try {
                val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                interfaces.asSequence()
                    .filter { it.isUp && !it.isLoopback }
                    .flatMap { it.inetAddresses.toList().asSequence() }
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress }
                    ?.hostAddress
            } catch (_: Exception) {
                null
            }
        }

        fun buildDiscoveryManifest(endpointUrl: String): JSONObject {
            val toolsArr = JSONArray()
            EXPOSED_TOOL_SUMMARIES.forEach { (name, desc) ->
                toolsArr.put(JSONObject().put("name", name).put("description", desc))
            }
            return JSONObject()
                .put("ok", true)
                .put("protocol", "MCP")
                .put("protocolVersion", MCP_PROTOCOL_VERSION)
                .put("transport", "streamable-http-jsonrpc")
                .put("auth", "none (open public read-only)")
                .put("cors", "*")
                .put("endpoint", endpointUrl)
                .put(
                    "serverInfo",
                    JSONObject()
                        .put("name", "frontmk-offers-open-mcp")
                        .put("version", "1.0.0")
                )
                .put("tools", toolsArr)
        }

        /**
         * Pure JSON-RPC 2.0 MCP request dispatcher against the live [McpCatalogSnapshot].
         * Returns `null` for JSON-RPC notifications (HTTP 202), or a serialized JSON-RPC 2.0 response string.
         */
        fun handleJsonRpc(rawRequestBody: String, snapshot: McpCatalogSnapshot): String? {
            val body = try {
                JSONObject(rawRequestBody)
            } catch (_: Exception) {
                return JSONObject()
                    .put("jsonrpc", "2.0")
                    .put("id", JSONObject.NULL)
                    .put("error", JSONObject().put("code", -32700).put("message", "Parse error: JSON inválido."))
                    .toString()
            }

            val id: Any = if (body.has("id") && !body.isNull("id")) body.get("id") else JSONObject.NULL
            val method = body.optString("method", "")
            val params = body.optJSONObject("params") ?: JSONObject()

            if (method.startsWith("notifications/")) return null

            return try {
                when (method) {
                    "initialize" -> JSONObject()
                        .put("jsonrpc", "2.0")
                        .put("id", id)
                        .put(
                            "result",
                            JSONObject()
                                .put("protocolVersion", MCP_PROTOCOL_VERSION)
                                .put(
                                    "capabilities",
                                    JSONObject()
                                        .put("tools", JSONObject().put("listChanged", false))
                                        .put("resources", JSONObject().put("subscribe", false).put("listChanged", false))
                                )
                                .put(
                                    "serverInfo",
                                    JSONObject()
                                        .put("name", "frontmk-offers-open-mcp")
                                        .put("version", "1.0.0")
                                )
                        )
                        .toString()

                    "ping" -> JSONObject()
                        .put("jsonrpc", "2.0")
                        .put("id", id)
                        .put("result", JSONObject().put("status", "ok"))
                        .toString()

                    "tools/list" -> {
                        val toolsArr = JSONArray()
                        EXPOSED_TOOL_SUMMARIES.forEach { (name, desc) ->
                            toolsArr.put(
                                JSONObject()
                                    .put("name", name)
                                    .put("description", desc)
                                    .put("inputSchema", JSONObject().put("type", "object").put("properties", JSONObject()))
                            )
                        }
                        JSONObject()
                            .put("jsonrpc", "2.0")
                            .put("id", id)
                            .put("result", JSONObject().put("tools", toolsArr))
                            .toString()
                    }

                    "tools/call" -> {
                        val toolName = params.optString("name", "")
                        val toolArgs = params.optJSONObject("arguments") ?: JSONObject()
                        val data = executeTool(toolName, toolArgs, snapshot)
                        val contentArr = JSONArray().put(
                            JSONObject()
                                .put("type", "text")
                                .put("text", data.toString(2))
                        )
                        JSONObject()
                            .put("jsonrpc", "2.0")
                            .put("id", id)
                            .put(
                                "result",
                                JSONObject()
                                    .put("content", contentArr)
                                    .put("structuredContent", data)
                                    .put("isError", false)
                            )
                            .toString()
                    }

                    "resources/list" -> {
                        val resources = JSONArray()
                            .put(JSONObject().put("uri", "frontmk://catalog/overview").put("name", "Catalog Overview").put("mimeType", "application/json"))
                            .put(JSONObject().put("uri", "frontmk://offers/active").put("name", "Active Offers Feed").put("mimeType", "application/json"))
                            .put(JSONObject().put("uri", "frontmk://offers/flash").put("name", "Flash Deals Feed").put("mimeType", "application/json"))
                            .put(JSONObject().put("uri", "frontmk://categories").put("name", "Catalog Categories").put("mimeType", "application/json"))
                        JSONObject()
                            .put("jsonrpc", "2.0")
                            .put("id", id)
                            .put("result", JSONObject().put("resources", resources))
                            .toString()
                    }

                    "resources/read" -> {
                        val uri = params.optString("uri", "")
                        val data = readResource(uri, snapshot)
                        val contents = JSONArray().put(
                            JSONObject()
                                .put("uri", uri)
                                .put("mimeType", "application/json")
                                .put("text", data.toString(2))
                        )
                        JSONObject()
                            .put("jsonrpc", "2.0")
                            .put("id", id)
                            .put("result", JSONObject().put("contents", contents))
                            .toString()
                    }

                    else -> JSONObject()
                        .put("jsonrpc", "2.0")
                        .put("id", id)
                        .put("error", JSONObject().put("code", -32601).put("message", "Método MCP não suportado: $method"))
                        .toString()
                }
            } catch (e: Exception) {
                JSONObject()
                    .put("jsonrpc", "2.0")
                    .put("id", id)
                    .put("error", JSONObject().put("code", -32603).put("message", e.message ?: "Erro interno MCP"))
                    .toString()
            }
        }

        private fun offerToJson(o: AffiliateOffer): JSONObject = JSONObject()
            .put("id", o.id)
            .put("title", o.title)
            .put("description", o.description)
            .put("category", o.category)
            .put("platform", o.platform)
            .put("promoPrice", o.promoPrice)
            .put("originalPrice", o.originalPrice)
            .put("discountPercent", o.discountPercent)
            .put("couponCode", o.couponCode)
            .put("flashDeal", o.flashDeal)
            .put("stockCount", o.stockCount)
            .put("affiliateUrl", o.affiliateUrl)

        private fun buildOverviewJson(snapshot: McpCatalogSnapshot): JSONObject {
            val active = snapshot.offers.filter { it.active }
            val byCat = active.groupBy { it.category.ifBlank { "Geral" } }
            val catArr = JSONArray()
            val allNames = (snapshot.categories.map { it.name } + byCat.keys).distinct()
            allNames.forEach { catName ->
                val list = byCat[catName].orEmpty()
                catArr.put(
                    JSONObject()
                        .put("name", catName)
                        .put("activeOffersCount", list.size)
                        .put("maxDiscountPercent", list.maxOfOrNull { it.discountPercent } ?: 0)
                )
            }
            return JSONObject()
                .put("app", "FrontMK Offers")
                .put("accessPolicy", "open-public-read-only")
                .put("totalActiveOffers", active.size)
                .put("flashDealsCount", active.count { it.flashDeal })
                .put("maxDiscountPercent", active.maxOfOrNull { it.discountPercent } ?: 0)
                .put("categoriesCount", allNames.size)
                .put("categories", catArr)
        }

        private fun executeTool(name: String, args: JSONObject, snapshot: McpCatalogSnapshot): JSONObject {
            val active = snapshot.offers.filter { it.active }
            return when (name) {
                "get_catalog_overview" -> buildOverviewJson(snapshot)

                "list_categories" -> {
                    val ov = buildOverviewJson(snapshot)
                    JSONObject()
                        .put("totalCategories", ov.optInt("categoriesCount"))
                        .put("categories", ov.optJSONArray("categories"))
                }

                "list_new_promotions" -> {
                    val limit = args.optInt("limit", 15).coerceIn(1, 50)
                    val catNorm = MkIntelligenceIntentParser.normalizeText(args.optString("category", ""))
                    val offersArr = JSONArray()
                    active
                        .filter { catNorm.isBlank() || MkIntelligenceIntentParser.normalizeText(it.category).contains(catNorm) }
                        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                        .take(limit)
                        .forEach { offersArr.put(offerToJson(it)) }

                    val campaignsArr = JSONArray()
                    snapshot.campaigns
                        .filter { it.targetSegment == "ALL" || it.targetSegment.isBlank() }
                        .take(10)
                        .forEach { c ->
                            campaignsArr.put(
                                JSONObject()
                                    .put("id", c.id)
                                    .put("title", c.title)
                                    .put("message", c.message)
                            )
                        }

                    JSONObject()
                        .put("totalReturned", offersArr.length())
                        .put("newestOffers", offersArr)
                        .put("activeCampaigns", campaignsArr)
                }

                "list_flash_deals" -> {
                    val limit = args.optInt("limit", 15).coerceIn(1, 50)
                    val arr = JSONArray()
                    active
                        .filter { it.flashDeal }
                        .sortedWith(compareByDescending<AffiliateOffer> { it.discountPercent }.thenBy { it.promoPrice })
                        .take(limit)
                        .forEach { arr.put(offerToJson(it)) }
                    JSONObject()
                        .put("totalFlashDeals", arr.length())
                        .put("flashDeals", arr)
                }

                "search_offers" -> {
                    val limit = args.optInt("limit", 15).coerceIn(1, 50)
                    val queryNorm = MkIntelligenceIntentParser.normalizeText(args.optString("query", ""))
                    val tokens = queryNorm.split(Regex("\\s+")).filter { it.isNotBlank() }
                    val catNorm = MkIntelligenceIntentParser.normalizeText(args.optString("category", ""))
                    val platNorm = MkIntelligenceIntentParser.normalizeText(args.optString("platform", ""))
                    val maxPrice = args.optDouble("maxPrice", 0.0)
                    val minDiscount = args.optInt("minDiscount", 0)

                    val matched = active.filter { o ->
                        if (catNorm.isNotBlank() && !MkIntelligenceIntentParser.normalizeText(o.category).contains(catNorm)) return@filter false
                        if (platNorm.isNotBlank() && !MkIntelligenceIntentParser.normalizeText(o.platform).contains(platNorm)) return@filter false
                        if (maxPrice > 0.0 && o.promoPrice > maxPrice) return@filter false
                        if (minDiscount > 0 && o.discountPercent < minDiscount) return@filter false
                        if (tokens.isNotEmpty()) {
                            val hay = MkIntelligenceIntentParser.normalizeText("${o.title} ${o.description} ${o.category} ${o.platform} ${o.couponCode}")
                            tokens.all { hay.contains(it) }
                        } else true
                    }
                        .sortedWith(compareByDescending<AffiliateOffer> { it.flashDeal }.thenByDescending { it.discountPercent })
                        .take(limit)

                    val arr = JSONArray()
                    matched.forEach { arr.put(offerToJson(it)) }
                    JSONObject()
                        .put("query", args.optString("query", ""))
                        .put("totalMatched", arr.length())
                        .put("offers", arr)
                }

                "get_offer_details" -> {
                    val offerId = args.optString("offerId", "").trim()
                    val found = active.firstOrNull { it.id == offerId }
                    if (found == null) {
                        JSONObject().put("found", false).put("offerId", offerId)
                    } else {
                        JSONObject().put("found", true).put("offer", offerToJson(found))
                    }
                }

                "get_trending_memory" -> {
                    val limit = args.optInt("limit", 10).coerceIn(1, 30)
                    val arr = JSONArray()
                    snapshot.globalMemories
                        .sortedByDescending { it.usageCount }
                        .take(limit)
                        .forEach { m ->
                            arr.put(
                                JSONObject()
                                    .put("id", m.id)
                                    .put("displayLabel", m.displayLabel)
                                    .put("category", m.category)
                                    .put("winningOfferTitle", m.winningOfferTitle)
                                    .put("usageCount", m.usageCount)
                            )
                        }
                    JSONObject().put("totalReturned", arr.length()).put("trendingTopics", arr)
                }

                else -> throw IllegalArgumentException("Ferramenta MCP desconhecida: $name")
            }
        }

        private fun readResource(uri: String, snapshot: McpCatalogSnapshot): JSONObject {
            val active = snapshot.offers.filter { it.active }
            return when (uri) {
                "frontmk://catalog/overview" -> buildOverviewJson(snapshot)
                "frontmk://offers/active" -> {
                    val arr = JSONArray()
                    active.forEach { arr.put(offerToJson(it)) }
                    JSONObject().put("totalActiveOffers", arr.length()).put("offers", arr)
                }
                "frontmk://offers/flash" -> {
                    val arr = JSONArray()
                    active.filter { it.flashDeal }.forEach { arr.put(offerToJson(it)) }
                    JSONObject().put("totalFlashDeals", arr.length()).put("flashDeals", arr)
                }
                "frontmk://categories" -> {
                    val ov = buildOverviewJson(snapshot)
                    JSONObject()
                        .put("totalCategories", ov.optInt("categoriesCount"))
                        .put("categories", ov.optJSONArray("categories"))
                }
                else -> throw IllegalArgumentException("Recurso MCP desconhecido: $uri")
            }
        }
    }
}
