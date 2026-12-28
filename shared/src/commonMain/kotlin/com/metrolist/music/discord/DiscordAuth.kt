package com.metrolist.music.discord

import java.util.Base64
import com.metrolist.music.BuildConfig
import com.metrolist.music.discord.DiscordDefaults.DISCORD_OAUTH_AUTHORIZE
import com.metrolist.music.discord.DiscordDefaults.DISCORD_OAUTH_TOKEN
import com.metrolist.music.discord.DiscordDefaults.DISCORD_SCOPES
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.parameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import org.json.JSONObject
import timber.log.Timber
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

data class DiscordAuthResult(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSec: Long,
    val scope: String,
)

data class PkcePair(val verifier: String, val challenge: String)

sealed class DiscordAuthException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class UserCancelled(message: String = "User cancelled authorization") : DiscordAuthException(message)
    class NetworkFailure(cause: Throwable) : DiscordAuthException("Network failure: ${cause.message}", cause)
    class InvalidGrant(message: String = "Invalid or expired grant") : DiscordAuthException(message)
    class StateMismatch : DiscordAuthException("OAuth state mismatch")
    class NoBrowser(message: String = "No browser available") : DiscordAuthException(message)
}

private const val TAG = "DiscordSvc"
const val REDIRECT_URI = "lindalediscord://oauth2/callback"

private fun createDefaultClient(): HttpClient = HttpClient {
    install(HttpTimeout) {
        requestTimeoutMillis = 15_000L
        connectTimeoutMillis = 10_000L
        socketTimeoutMillis = 15_000L
    }
    expectSuccess = false
}

fun generatePkcePair(): PkcePair {
    val bytes = ByteArray(64)
    SecureRandom().nextBytes(bytes)
    val verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
        MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(StandardCharsets.UTF_8))
    )
    return PkcePair(verifier = verifier, challenge = challenge)
}

private fun generateState(): String {
    val bytes = ByteArray(16)
    SecureRandom().nextBytes(bytes)
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}

class DiscordAuth(
    private val httpClient: HttpClient = createDefaultClient(),
) {

    suspend fun authorize(): DiscordAuthResult {
        val pkce = generatePkcePair()
        val state = generateState()
        DiscordOAuthCallback.newDeferred()
        val receiver = runCatching { DiscordOAuthCallback.platformReceiver?.invoke() }
            .onFailure { Timber.tag(TAG).e(it, "authorize: callback receiver failed to start") }
            .getOrNull()

        try {
            val authUrl = buildAuthorizeUrl(
                clientId = BuildConfig.DISCORD_APP_ID,
                redirectUri = REDIRECT_URI,
                state = state,
                challenge = pkce.challenge,
            )

            Timber.tag(TAG).i("authorize: launching URL (clientId prefix=%s)", BuildConfig.DISCORD_APP_ID.toString().take(8))

            if (!java.awt.Desktop.isDesktopSupported() ||
                !java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)
            ) {
                throw DiscordAuthException.NoBrowser()
            }
            java.awt.Desktop.getDesktop().browse(java.net.URI(authUrl))
            val callback = DiscordOAuthCallback.awaitCode(timeoutMs = 120_000L)

            if (callback.state != state) {
                Timber.tag(TAG).w(
                    "authorize: state mismatch (expected=%s, got=%s)",
                    state.take(8),
                    callback.state.take(8),
                )
                throw DiscordAuthException.StateMismatch()
            }

            return exchangeAuthorizationCode(
                code = callback.code,
                verifier = pkce.verifier,
                redirectUri = REDIRECT_URI,
            )
        } catch (e: TimeoutCancellationException) {
            throw DiscordAuthException.UserCancelled()
        } catch (e: CancellationException) {
            Timber.tag(TAG).i("authorize: cancelled (%s)", e.message)
            throw DiscordAuthException.UserCancelled()
        } finally {
            runCatching { receiver?.close() }
        }
    }

    fun cancel() {
        DiscordOAuthCallback.cancelPending()
    }

    fun close() {
        runCatching { httpClient.close() }
    }

    suspend fun refresh(refreshToken: String): DiscordAuthResult = refreshAccessToken(refreshToken)

    private suspend fun exchangeAuthorizationCode(
        code: String,
        verifier: String,
        redirectUri: String,
    ): DiscordAuthResult = performTokenExchange(
        grantType = "authorization_code",
        extraParams = parameters {
            append("code", code)
            append("redirect_uri", redirectUri)
            append("code_verifier", verifier)
        },
    )

    private suspend fun refreshAccessToken(refreshToken: String): DiscordAuthResult =
        performTokenExchange(
            grantType = "refresh_token",
            extraParams = parameters {
                append("refresh_token", refreshToken)
            },
        )

    private suspend fun performTokenExchange(
        grantType: String,
        extraParams: io.ktor.http.Parameters,
    ): DiscordAuthResult {
        val response: HttpResponse = httpClient.submitForm(
            url = DISCORD_OAUTH_TOKEN,
            formParameters = parameters {
                append("client_id", BuildConfig.DISCORD_APP_ID.toString())
                append("grant_type", grantType)
                extraParams.forEach { name, values ->
                    values.forEach { value -> append(name, value) }
                }
            },
        )

        val status = response.status
        val body = response.bodyAsText()

        if (status.value in 200..299) {
            val json = JSONObject(body)
            val accessToken = json.getString("access_token")
            val refreshToken = json.optString("refresh_token", "")
            val expiresIn = json.optLong("expires_in", 0L)
            val scope = json.optString("scope", DISCORD_SCOPES)
            Timber.tag(TAG).i(
                "token exchange: success (accessToken length=%d, refreshToken present=%s, expiresIn=%d)",
                accessToken.length,
                refreshToken.isNotEmpty(),
                expiresIn,
            )
            return DiscordAuthResult(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresInSec = expiresIn,
                scope = scope,
            )
        }

        val errorCode = runCatching { JSONObject(body).optString("error", "") }
            .getOrDefault("")
        // DESKTOP: when refreshing, invalid_client / unauthorized_client are just as final as
        // invalid_grant: the same token gets the same answer forever. They used to count as a network
        // failure, so an expired login was retried around the clock.
        val rejected = errorCode == "invalid_grant" ||
            (grantType == "refresh_token" && errorCode in setOf("invalid_client", "unauthorized_client"))
        if (status.value in 400..401 && rejected) {
            Timber.tag(TAG).w("token exchange: %s on %s", errorCode, grantType)
            throw DiscordAuthException.InvalidGrant()
        }
        Timber.tag(TAG).w(
            "token exchange: HTTP %d (grantType=%s, error=%s, body=%s)",
            status.value,
            grantType,
            errorCode,
            body.take(200),
        )
        throw DiscordAuthException.NetworkFailure(IOException("HTTP ${status.value}: $body"))
    }

    private fun buildAuthorizeUrl(
        clientId: Long,
        redirectUri: String,
        state: String,
        challenge: String,
    ): String {
        val encodedRedirect = URLEncoder.encode(redirectUri, StandardCharsets.UTF_8.name())
        val encodedScope = URLEncoder.encode(DISCORD_SCOPES, StandardCharsets.UTF_8.name())
        return buildString {
            append(DISCORD_OAUTH_AUTHORIZE)
            append("?client_id=").append(clientId)
            append("&response_type=code")
            append("&redirect_uri=").append(encodedRedirect)
            append("&scope=").append(encodedScope)
            append("&state=").append(state)
            append("&code_challenge_method=S256")
            append("&code_challenge=").append(challenge)
        }
    }
}
