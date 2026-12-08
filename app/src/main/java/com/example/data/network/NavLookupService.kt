package com.example.data.network

import com.example.domain.engine.InvestmentEngine
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

object NavLookupService {

    private val SCHEME_CODE_PATTERN = Regex("[A-Za-z0-9_-]{1,32}")

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    internal fun buildNavRequestUrl(schemeCode: String): String? {
        val clean = schemeCode.trim()
        if (!SCHEME_CODE_PATTERN.matches(clean)) return null
        return "https://api.mfapi.in/mf/$clean"
    }

    /**
     * Fetches the latest NAV (in paise) for an Indian Mutual Fund or NPS scheme code via mfapi.in.
     * Returns null when offline, unknown scheme code, or invalid response.
     */
    suspend fun fetchLatestNavPaise(schemeCode: String): Long? {
        val url = buildNavRequestUrl(schemeCode) ?: return null
        val req = Request.Builder()
            .url(url)
            .get()
            .build()
        return try {
            val body = executeText(req) ?: return null
            InvestmentEngine.parseNavResponsePaise(body)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun executeText(request: Request): String? = suspendCancellableCoroutine { cont ->
        val call = client.newCall(request)
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { resp ->
                    val text = if (resp.isSuccessful) resp.body?.string() else null
                    if (cont.isActive) cont.resume(text)
                }
            }
        })
    }
}
