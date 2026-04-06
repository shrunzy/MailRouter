package com.mail99.mailrouter.transport.disk

import android.util.Log
import com.mail99.mailrouter.transport.TunnelProvider
import com.mail99.mailrouter.transport.TunnelType
import kotlinx.coroutines.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class YandexDiskTunnel(
    private val oauthToken: String
) : TunnelProvider {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var keepAliveJob: Job? = null

    private var isConnected = false

    private val uploadedBytes = AtomicLong(0)
    private val downloadedBytes = AtomicLong(0)

    override var onTrafficUpdated: ((Long, Long) -> Unit)? = null

    // Публичные методы для получения текущей статистики
    fun getUploadedBytes(): Long = uploadedBytes.get()
    fun getDownloadedBytes(): Long = downloadedBytes.get()

    override fun connect(): Boolean {
        scope.launch {
            val success = testConnection()
            withContext(Dispatchers.Main) {
                isConnected = success
                if (success) {
                    onTrafficUpdated?.invoke(uploadedBytes.get(), downloadedBytes.get())
                    startKeepAlive()
                }
            }
        }
        return true
    }

    private fun startKeepAlive() {
        keepAliveJob?.cancel()
        keepAliveJob = scope.launch {
            while (isActive && isConnected) {
                val keepAliveData = ByteArray(32) { it.toByte() }
                val success = sendPacket(keepAliveData, 0L)

                if (success) {
                    withContext(Dispatchers.Main) {
                        onTrafficUpdated?.invoke(uploadedBytes.get(), downloadedBytes.get())
                    }
                }
                delay(25_000)
            }
        }
    }

    private suspend fun testConnection(): Boolean = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://cloud-api.yandex.net/v1/disk")
                .addHeader("Authorization", "OAuth $oauthToken")
                .build()

            client.newCall(request).execute().use { response ->
                val bodySize = response.body?.contentLength()?.coerceAtLeast(0) ?: 0
                downloadedBytes.addAndGet(bodySize)
                response.isSuccessful
            }
        } catch (e: Exception) {
            false
        }
    }

    override fun sendPacket(data: ByteArray, packetId: Long): Boolean {
        if (!isConnected) return false

        return try {
            val fileName = "keepalive_$packetId.bin"
            val getUrl = "https://cloud-api.yandex.net/v1/disk/resources/upload?path=app:/$fileName&overwrite=true"

            val getRequest = Request.Builder()
                .url(getUrl)
                .addHeader("Authorization", "OAuth $oauthToken")
                .build()

            val uploadUrl = client.newCall(getRequest).execute().use { response ->
                if (!response.isSuccessful) return false
                val bodyString = response.body?.string() ?: ""
                downloadedBytes.addAndGet(bodyString.length.toLong())
                JSONObject(bodyString).getString("href")
            }

            val body = data.toRequestBody("application/octet-stream".toMediaType())
            val putRequest = Request.Builder()
                .url(uploadUrl)
                .put(body)
                .build()

            client.newCall(putRequest).execute().use { response ->
                if (response.isSuccessful) {
                    uploadedBytes.addAndGet(data.size.toLong())
                    downloadedBytes.addAndGet(response.body?.contentLength()?.coerceAtLeast(0) ?: 0)
                    true
                } else {
                    false
                }
            }
        } catch (e: Exception) {
            false
        }
    }

    override fun receivePacket(timeoutMs: Long): ByteArray? = null
    override fun isConnected(): Boolean = isConnected

    override fun disconnect() {
        isConnected = false
        keepAliveJob?.cancel()
        scope.cancel()
    }

    override fun getType(): TunnelType = TunnelType.DISK
}
