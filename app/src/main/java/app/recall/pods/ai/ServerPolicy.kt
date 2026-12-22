package app.recall.pods.ai

import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI

/** Scheme, host and effective port: what an API key is tied to. */
data class ServerOrigin(val scheme: String, val host: String, val port: Int) {
    override fun toString() = "$scheme://${if (':' in host) "[$host]" else host}:$port"
}

sealed interface ServerCheck {
    data class Allowed(val origin: ServerOrigin, val baseUrl: String, val loopback: Boolean) : ServerCheck
    data class Blocked(val reason: String) : ServerCheck
}

/** A model server request that must not be sent. The message is safe to show and has no secrets. */
class ServerBlocked(message: String) : IOException(message)

/** Where to send one request, and the key to send with it, if any. */
data class ServerTarget(val baseUrl: String, val apiKey: String?)

/**
 * The one set of rules for model server traffic: model lists, chat completions and settings.
 *
 * - https:// may go to any host.
 * - http:// may only go to this phone (loopback) or the home network (private and link-local IP
 *   addresses, and `.local` or `.home.arpa` names).
 * - An API key goes only to the exact origin it was entered for, and over http:// only to this phone.
 */
object ServerPolicy {
    const val NEEDS_HTTPS = "Plain http:// only works for this phone and your home network. Use https:// for other servers."
    const val KEY_NEEDS_HTTPS = "An API key needs an https:// address, unless the server runs on this phone."
    const val KEY_OTHER_ADDRESS = "The API key was entered for a different address. Enter it again."
    const val KEY_REENTER = "Enter your API key again. Keys are now tied to the server address they were entered for."

    fun check(raw: String): ServerCheck {
        val text = raw.trim()
        if (text.isEmpty()) return ServerCheck.Blocked("Enter the server's address.")
        val uri = runCatching { URI(text) }.getOrNull()
            ?: return ServerCheck.Blocked("That address isn't valid.")
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return ServerCheck.Blocked("Start the address with http:// or https://.")
        if (uri.rawUserInfo != null) return ServerCheck.Blocked("Remove the name or password from the address. Use the API key field.")
        val host = uri.host?.lowercase()?.removePrefix("[")?.removeSuffix("]")?.trimEnd('.')
        if (host.isNullOrEmpty()) return ServerCheck.Blocked("Enter a full address, for example http://192.168.1.20:11434.")
        if (uri.rawQuery != null || uri.rawFragment != null) return ServerCheck.Blocked("Remove anything after ? or # from the address.")
        val defaultPort = if (scheme == "https") 443 else 80
        val port = if (uri.port == -1) defaultPort else uri.port
        if (port !in 1..65535) return ServerCheck.Blocked("That port number isn't valid.")
        val loopback = isLoopback(host)
        if (scheme == "http" && !loopback && !isHomeNetwork(host)) return ServerCheck.Blocked(NEEDS_HTTPS)
        val hostPart = if (':' in host) "[$host]" else host
        val portPart = if (port == defaultPort) "" else ":$port"
        val path = uri.rawPath.orEmpty().trimEnd('/')
        return ServerCheck.Allowed(ServerOrigin(scheme, host, port), "$scheme://$hostPart$portPart$path", loopback)
    }

    /** The origin a key typed now would be tied to, or "" when the address is not allowed. */
    fun originOf(raw: String): String = (check(raw) as? ServerCheck.Allowed)?.origin?.toString().orEmpty()

    /** Checks the address and the key together. Throws [ServerBlocked] when nothing may be sent. */
    fun target(baseUrl: String, apiKey: String, keyOrigin: String): ServerTarget {
        val allowed = when (val c = check(baseUrl)) {
            is ServerCheck.Blocked -> throw ServerBlocked(c.reason)
            is ServerCheck.Allowed -> c
        }
        val key = apiKey.trim()
        if (key.isEmpty()) return ServerTarget(allowed.baseUrl, null)
        // A key saved before keys were tied to an address has no origin: it is never sent.
        if (keyOrigin.isBlank()) throw ServerBlocked(KEY_REENTER)
        if (keyOrigin != allowed.origin.toString()) throw ServerBlocked(KEY_OTHER_ADDRESS)
        if (allowed.origin.scheme == "http" && !allowed.loopback) throw ServerBlocked(KEY_NEEDS_HTTPS)
        return ServerTarget(allowed.baseUrl, key)
    }

    /** Settings-level form of [target], for a status line: null when requests may be sent. */
    fun problem(baseUrl: String, apiKey: String, keyOrigin: String): String? =
        runCatching { target(baseUrl, apiKey, keyOrigin) }.exceptionOrNull()?.message

    private val ipv4 = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    private fun ipv4Octets(host: String): List<Int>? =
        ipv4.matchEntire(host)?.groupValues?.drop(1)?.map { it.toInt() }?.takeIf { o -> o.all { it in 0..255 } }

    /** Only literal IPv6 addresses are parsed, so no name is ever looked up here. */
    private fun ipv6(host: String): InetAddress? =
        if (':' in host) runCatching { InetAddress.getByName(host) }.getOrNull() else null

    internal fun isLoopback(host: String): Boolean {
        if (host == "localhost") return true
        ipv4Octets(host)?.let { return it[0] == 127 }
        val v6 = ipv6(host) ?: return false
        return if (v6 is Inet4Address) isLoopback(v6.hostAddress.orEmpty()) else v6.isLoopbackAddress
    }

    internal fun isHomeNetwork(host: String): Boolean {
        if (host.endsWith(".local") || host.endsWith(".home.arpa")) return true
        ipv4Octets(host)?.let { (a, b) ->
            return a == 10 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254)
        }
        val v6 = ipv6(host) ?: return false
        if (v6 is Inet4Address) return isHomeNetwork(v6.hostAddress.orEmpty())
        val first = v6.address[0].toInt() and 0xff
        return v6.isLinkLocalAddress || (first and 0xfe) == 0xfc // fe80::/10, fc00::/7
    }
}
