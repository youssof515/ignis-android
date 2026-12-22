package com.ignis.app.data.remote

import com.ignis.app.BuildConfig
import com.ignis.app.core.common.debugLog
import com.ignis.app.domain.repository.ScanRepository
import com.ignis.app.domain.scan.ScanError
import com.ignis.app.domain.scan.ScanException
import com.ignis.app.domain.scan.ScanResponseParser
import com.ignis.app.domain.scan.ScanResult
import com.ignis.app.domain.usecase.isNetworkError
import com.ignis.app.domain.usecase.retryOnNetwork
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
private data class ConsentDto(val version: Int)

/**
 * The scanner on Supabase. Consent and the daily count are plain RPCs / a select (RLS: own row only). The scan itself is
 * a POST to the scan-food Edge Function with the user's token; the Gemini key never comes near the app.
 * Nothing here logs the photo or the answer.
 */
@Singleton
class SupabaseScanRepository @Inject constructor(
    private val client: SupabaseClient,
) : ScanRepository {

    /** Our own small HTTP client: the function can take up to 25 s, and the upload may be slow on mobile data. */
    private val http: HttpClient by lazy {
        HttpClient(Android) {
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 40_000
                requestTimeoutMillis = 45_000
            }
            expectSuccess = false
        }
    }

    override suspend fun consentVersion(): Result<Int?> = call {
        // RLS returns only the caller's own row
        net { client.from("ai_consents").select(Columns.raw("version")).decodeList<ConsentDto>() }.maxOfOrNull { it.version }
    }

    override suspend fun acceptConsent(version: Int): Result<Unit> = call {
        net { client.postgrest.rpc("accept_scan_consent", buildJsonObject { put("p_version", version) }) }
        Unit
    }

    override suspend fun revokeConsent(): Result<Unit> = call {
        net { client.postgrest.rpc("revoke_scan_consent") }
        Unit
    }

    override suspend fun scansLeft(): Result<Int> = call {
        net { client.postgrest.rpc("my_scans_left").decodeAs<Int>() }
    }

    /**
     * Never retried on a network error: the first request may already have counted a scan. Retried once after a 401
     * (expired token): the gateway refuses before the function runs, so nothing was counted.
     */
    override suspend fun scan(jpeg: ByteArray): Result<ScanResult> = call {
        val body = buildJsonObject {
            put("image_base64", Base64.getEncoder().encodeToString(jpeg))
            put("mime", "image/jpeg")
        }.toString()
        var (status, text) = post(body)
        if (status == 401) {
            runCatching { client.auth.refreshCurrentSession() }
            val again = post(body)
            status = again.first
            text = again.second
        }
        debugLog { "scan-food status $status" }
        ScanResponseParser.parse(status, text).getOrThrow()
    }

    private suspend fun post(body: String): Pair<Int, String?> {
        val token = client.auth.currentAccessTokenOrNull() ?: throw ScanException(ScanError.SIGNED_OUT)
        val response = http.post("${BuildConfig.SUPABASE_URL}/functions/v1/scan-food") {
            header(HttpHeaders.Authorization, "Bearer $token")
            header("apikey", BuildConfig.SUPABASE_ANON_KEY)
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        val text = runCatching { response.bodyAsText() }.getOrNull()
        return response.status.value to text
    }

    // ------------------------------------------------------------------ helpers

    private suspend fun <T> net(block: suspend () -> T): T =
        retryOnNetwork(isRetryable = { it.isNetworkError() || it.isTransport() }, block = block)

    private fun Throwable.isTransport(): Boolean =
        this is io.github.jan.supabase.exceptions.HttpRequestException || this is HttpRequestTimeoutException

    private suspend fun <T> call(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: ScanException) {
        Result.failure(e)
    } catch (e: Exception) {
        Result.failure(ScanException(e.toScanError(), e))
    }

    private fun Throwable.toScanError(): ScanError {
        val text = (message ?: "").lowercase()
        return when {
            generateSequence(this) { it.cause }.take(10).any { it is HttpRequestTimeoutException } -> ScanError.TIMEOUT
            isNetworkError() || isTransport() -> ScanError.NETWORK
            "athletes only" in text -> ScanError.ATHLETES_ONLY
            "not signed in" in text || "jwt" in text -> ScanError.SIGNED_OUT
            else -> ScanError.UNKNOWN
        }
    }
}
