package com.example.platform.auth

import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.common.api.Scope
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class GoogleProfile(val name: String, val email: String, val photoUrl: String?)

/**
 * "Sign in with Google" on the same OAuth client as Gmail statements: basic openid/email/profile
 * scopes only (non-sensitive, no extra Cloud setup). The token is used once to read the profile.
 */
object GoogleAccount {
    fun authorizationRequest(): AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope("openid"), Scope("email"), Scope("profile")))
        .build()

    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

    /** Blocking; call off the main thread. */
    fun fetchProfile(accessToken: String): GoogleProfile? = runCatching {
        http.newCall(
            Request.Builder().url("https://www.googleapis.com/oauth2/v3/userinfo")
                .header("Authorization", "Bearer $accessToken").build()
        ).execute().use { r ->
            if (!r.isSuccessful) return null
            val o = JSONObject(r.body?.string().orEmpty())
            GoogleProfile(
                name = o.optString("name"),
                email = o.optString("email"),
                photoUrl = o.optString("picture").ifBlank { null }
            )
        }
    }.getOrNull()
}
