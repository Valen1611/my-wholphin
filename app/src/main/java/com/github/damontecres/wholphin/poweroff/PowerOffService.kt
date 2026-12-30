package com.github.damontecres.wholphin.poweroff

import com.github.damontecres.wholphin.services.hilt.StandardOkHttpClient
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.jellyfin.sdk.api.client.ApiClient
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Fork: asks the auto-off program on the server's PC to turn it off. See FORK_NOTES.md
 *
 * The PC decides: it refuses if another device is using it.
 */
@Singleton
class PowerOffService
    @Inject
    constructor(
        private val api: ApiClient,
        @param:StandardOkHttpClient private val okHttpClient: OkHttpClient,
    ) {
        sealed interface Result {
            data object TurningOff : Result

            data class Refused(
                val reasons: List<String>,
            ) : Result

            data object Unreachable : Result
        }

        suspend fun turnOff(): Result =
            withContext(WholphinDispatchers.IO) {
                try {
                    val url = powerOffUrl(api.baseUrl) ?: return@withContext Result.Unreachable
                    val request =
                        Request
                            .Builder()
                            .url(url)
                            .header("X-Emby-Token", api.accessToken.orEmpty())
                            .header("X-Device-Id", api.deviceInfo.id)
                            .post(ByteArray(0).toRequestBody())
                            .build()
                    val client = okHttpClient.newBuilder().callTimeout(30, TimeUnit.SECONDS).build()
                    client.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            parseAnswer(response.body.string())
                        } else {
                            Timber.w("Power off: answered %s", response.code)
                            Result.Unreachable
                        }
                    }
                } catch (ex: CancellationException) {
                    throw ex
                } catch (ex: Exception) {
                    Timber.w(ex, "Power off: request failed")
                    Result.Unreachable
                }
            }

        companion object {
            private const val PORT = 47801

            /** auto-off listens on the same machine as Jellyfin, always with plain HTTP */
            fun powerOffUrl(serverUrl: String?): HttpUrl? =
                serverUrl?.toHttpUrlOrNull()?.let {
                    HttpUrl
                        .Builder()
                        .scheme("http")
                        .host(it.host)
                        .port(PORT)
                        .addPathSegments("v1/off")
                        .build()
                }

            fun parseAnswer(body: String): Result {
                val answer = Json.parseToJsonElement(body).jsonObject
                return if (answer.getValue("off").jsonPrimitive.boolean) {
                    Result.TurningOff
                } else {
                    Result.Refused(answer["reasons"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty())
                }
            }
        }
    }
