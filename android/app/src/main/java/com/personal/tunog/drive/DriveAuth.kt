package com.personal.tunog.drive

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.personal.tunog.BuildConfig
import com.personal.tunog.data.Prefs
import com.personal.tunog.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Google sign-in without Play Services (the M500's Play Services lacks the Identity API).
 * OAuth 2.0 for installed apps: the browser signs in, Google redirects to a loopback
 * server inside this app (http://127.0.0.1:<port>), and we swap the code for tokens (PKCE).
 * The refresh token is kept in app-private storage; access tokens only in memory.
 */
class DriveAuth(
    private val context: Context,
    private val prefs: Prefs,
    private val scope: CoroutineScope,
    private val oauthScope: String = DRIVE_READONLY,
    private val tokenKey: String = "google_refresh",
    private val grantText: String = "Phoenix Vinyl can now read your Google Drive music.",
) {
    private var storedRefresh: String?
        get() = prefs.token(tokenKey)
        set(v) = prefs.setToken(tokenKey, v)
    sealed interface SignIn {
        data object Idle : SignIn
        data object Waiting : SignIn
        data class Failed(val message: String) : SignIn
    }

    private val _connected = MutableStateFlow(storedRefresh != null)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _signIn = MutableStateFlow<SignIn>(SignIn.Idle)
    val signIn: StateFlow<SignIn> = _signIn.asStateFlow()

    @Volatile private var accessToken: String? = null
    @Volatile private var expiresAt = 0L
    private var signInJob: Job? = null
    private val lock = Any()

    val isConfigured: Boolean get() = BuildConfig.GOOGLE_CLIENT_ID.isNotBlank()

    /** Opens Google sign-in in the browser and waits for the redirect. */
    fun startSignIn() {
        signInJob?.cancel()
        signInJob = scope.launch(Dispatchers.IO) {
            try {
                ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
                    server.soTimeout = 15 * 60 * 1000
                    val redirect = "http://127.0.0.1:${server.localPort}"
                    val verifier = randomString(64)
                    val state = randomString(24)
                    val url = AUTH_URL + "?" + form(
                        "client_id" to BuildConfig.GOOGLE_CLIENT_ID,
                        "redirect_uri" to redirect,
                        "response_type" to "code",
                        "scope" to oauthScope,
                        "code_challenge" to challenge(verifier),
                        "code_challenge_method" to "S256",
                        "state" to state,
                        "access_type" to "offline",
                        "prompt" to "consent",
                    )
                    _signIn.value = SignIn.Waiting
                    withContext(Dispatchers.Main) {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                    val code = awaitCode(server, state)
                    // Come back to the front before talking to Google: while the browser is in
                    // front, some phones (Xiaomi's HyperOS) cut a background app off the network,
                    // and the lookup fails with "Unable to resolve host". The code stays valid for
                    // minutes, so give the network a few tries.
                    returnToApp()
                    var attempt = 0
                    while (true) {
                        try {
                            exchange(code, verifier, redirect); break
                        } catch (e: java.net.UnknownHostException) {
                            if (++attempt >= 6) throw e
                        } catch (e: java.net.ConnectException) {
                            if (++attempt >= 6) throw e
                        }
                        kotlinx.coroutines.delay(1500L * attempt)
                    }
                }
                _signIn.value = SignIn.Idle
            } catch (e: SocketTimeoutException) {
                _signIn.value = SignIn.Failed("Sign-in timed out. Try again.")
            } catch (e: Exception) {
                Log.w(TAG, "sign-in failed", e)
                _signIn.value = SignIn.Failed(e.message ?: e.toString())
            }
        }
    }

    /** Serves the loopback redirect; returns the authorization code. */
    private fun awaitCode(server: ServerSocket, expectedState: String): String {
        while (true) {
            server.accept().use { sock ->
                val requestLine = sock.getInputStream().bufferedReader().readLine() ?: return@use
                val target = requestLine.split(' ').getOrNull(1) ?: "/"
                val query = Uri.parse("http://localhost$target")
                val code = query.getQueryParameter("code")
                val error = query.getQueryParameter("error")
                val ok = code != null && query.getQueryParameter("state") == expectedState
                val body = when {
                    ok -> page("Signed in", grantText)
                    error != null -> page("Sign-in cancelled", "Google said: $error")
                    else -> null
                }
                val out = sock.getOutputStream()
                if (body == null) {
                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                } else {
                    val bytes = body.toByteArray()
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                    out.write(bytes)
                }
                out.flush()
                if (ok) return code!!
                if (error != null) throw IOException("Google sign-in was cancelled ($error)")
            }
        }
    }

    private fun page(title: String, text: String) = """
        <!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>$title</title></head>
        <body style="font-family:sans-serif;background:#111;color:#eee;text-align:center;padding:48px 20px">
        <h2>$title</h2><p>$text</p>
        <p><a style="color:#8ab4f8;font-size:20px" href="intent://signed-in#Intent;scheme=phoenixvinyl;package=${context.packageName};end">Return to Phoenix Vinyl</a></p>
        </body></html>
    """.trimIndent()

    private fun returnToApp() {
        runCatching {
            context.startActivity(
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            )
        }
    }

    private fun exchange(code: String, verifier: String, redirect: String) {
        val json = post(
            TOKEN_URL,
            "code" to code,
            "client_id" to BuildConfig.GOOGLE_CLIENT_ID,
            "client_secret" to BuildConfig.GOOGLE_CLIENT_SECRET,
            "redirect_uri" to redirect,
            "grant_type" to "authorization_code",
            "code_verifier" to verifier,
        )
        val refresh = json.optString("refresh_token").ifEmpty { null }
            ?: throw IOException("Google didn't return a refresh token")
        synchronized(lock) {
            storedRefresh = refresh
            accept(json)
        }
        _connected.value = true
    }

    private fun accept(json: JSONObject) {
        accessToken = json.getString("access_token")
        expiresAt = System.currentTimeMillis() + json.optLong("expires_in", 3600) * 1000
    }

    /** Current access token, refreshed when needed. Blocking: never call on the main thread. */
    fun tokenBlocking(): String? = synchronized(lock) {
        val t = accessToken
        if (t != null && System.currentTimeMillis() < expiresAt - 60_000) return t
        val refresh = storedRefresh ?: return null
        try {
            accept(
                post(
                    TOKEN_URL,
                    "client_id" to BuildConfig.GOOGLE_CLIENT_ID,
                    "client_secret" to BuildConfig.GOOGLE_CLIENT_SECRET,
                    "refresh_token" to refresh,
                    "grant_type" to "refresh_token",
                )
            )
            accessToken
        } catch (e: TokenRejected) {
            // Revoked or expired (Testing-mode apps get 7-day refresh tokens): sign in again.
            Log.w(TAG, "refresh token rejected: ${e.message}")
            storedRefresh = null
            accessToken = null
            _connected.value = false
            null
        } catch (e: Exception) {
            Log.w(TAG, "token refresh failed", e)
            null
        }
    }

    fun invalidate() {
        accessToken = null
    }

    fun disconnect() {
        val refresh = storedRefresh
        synchronized(lock) {
            storedRefresh = null
            accessToken = null
        }
        _connected.value = false
        if (refresh != null) scope.launch(Dispatchers.IO) {
            runCatching { post(REVOKE_URL, "token" to refresh) }
        }
    }

    private class TokenRejected(message: String) : IOException(message)

    private fun post(url: String, vararg fields: Pair<String, String>): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.doOutput = true
        c.connectTimeout = 15_000
        c.readTimeout = 20_000
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        try {
            c.outputStream.use { it.write(form(*fields).toByteArray()) }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            if (code == 400 || code == 401) {
                val err = runCatching { JSONObject(text).optString("error") }.getOrDefault("")
                if (err == "invalid_grant") throw TokenRejected(text.take(200))
            }
            if (code !in 200..299) throw IOException("Google token HTTP $code ${text.take(200)}")
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            c.disconnect()
        }
    }

    private fun form(vararg fields: Pair<String, String>) =
        fields.joinToString("&") { (k, v) -> URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8") }

    private fun randomString(bytes: Int): String {
        val b = ByteArray(bytes)
        SecureRandom().nextBytes(b)
        return Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun challenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    companion object {
        const val DRIVE_READONLY = "https://www.googleapis.com/auth/drive.readonly"
        const val YOUTUBE_READONLY = "https://www.googleapis.com/auth/youtube.readonly"
        private const val AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth"
        private const val TOKEN_URL = "https://oauth2.googleapis.com/token"
        private const val REVOKE_URL = "https://oauth2.googleapis.com/revoke"
        private const val TAG = "DriveAuth"
    }
}
