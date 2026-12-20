package com.example.data.remote

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** Politique par service : débit minimal entre deux requêtes et durée de cache disque. */
internal data class HostPolicy(val minIntervalMs: Long, val cacheTtlSec: Long)

internal object HostPolicies {
    private const val HOUR = 3600L
    private val byHost = mapOf(
        "musicbrainz.org" to HostPolicy(minIntervalMs = 1_100L, cacheTtlSec = 24 * HOUR), // 1 req/s strict
        "api.jikan.moe" to HostPolicy(minIntervalMs = 400L, cacheTtlSec = 12 * HOUR),     // 3 req/s
        "graphql.anilist.co" to HostPolicy(minIntervalMs = 700L, cacheTtlSec = 0L),       // 90 req/min, POST
        "api.animethemes.moe" to HostPolicy(minIntervalMs = 700L, cacheTtlSec = 12 * HOUR), // 90 req/min
        "api.deezer.com" to HostPolicy(minIntervalMs = 110L, cacheTtlSec = 12 * HOUR),    // 50 req/5 s
        "itunes.apple.com" to HostPolicy(minIntervalMs = 250L, cacheTtlSec = 12 * HOUR),
        "api.tvmaze.com" to HostPolicy(minIntervalMs = 100L, cacheTtlSec = 12 * HOUR),
        "fr.wikipedia.org" to HostPolicy(minIntervalMs = 50L, cacheTtlSec = 24 * HOUR),
        "en.wikipedia.org" to HostPolicy(minIntervalMs = 50L, cacheTtlSec = 24 * HOUR),
        "lrclib.net" to HostPolicy(minIntervalMs = 0L, cacheTtlSec = 48 * HOUR),
        "api.lyrics.ovh" to HostPolicy(minIntervalMs = 0L, cacheTtlSec = 48 * HOUR)
    )
    private val default = HostPolicy(minIntervalMs = 0L, cacheTtlSec = 6 * HOUR)

    fun of(host: String): HostPolicy = byHost[host] ?: default
}

/**
 * Un seul intercepteur applicatif pour :
 *  1. **Coupe-circuit** : après 4 échecs réseau/5xx consécutifs, le service est ignoré 60 s
 *     (échec immédiat au lieu d'attendre 10–25 s de timeouts à chaque morceau).
 *  2. **Limitation de débit** par service (quotas Jikan, MusicBrainz, AniList…), file équitable.
 *  3. **Nouvelle tentative** unique : 429 (en respectant `Retry-After`, ≤ 5 s), 502/503/504 et
 *     erreurs réseau sur les GET (les POST ne sont rejoués que sur 429).
 */
internal class HostPolicyInterceptor(
    private val clock: () -> Long = System::currentTimeMillis,
    private val sleeper: (Long) -> Unit = { Thread.sleep(it) }
) : Interceptor {

    private class HostState {
        var nextSlotAt = 0L
        var consecutiveFailures = 0
        var openUntil = 0L
    }

    private val states = ConcurrentHashMap<String, HostState>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val host = request.url.host
        val policy = HostPolicies.of(host)
        val state = states.getOrPut(host) { HostState() }

        synchronized(state) {
            if (state.openUntil > clock()) throw IOException("Service $host temporairement ignoré (coupe-circuit)")
        }

        awaitSlot(state, policy)
        var response = try {
            chain.proceed(request)
        } catch (io: IOException) {
            if (request.method != "GET") { recordFailure(state); throw io }
            sleeper(500L)
            awaitSlot(state, policy)
            try {
                chain.proceed(request)
            } catch (io2: IOException) {
                recordFailure(state)
                throw io2
            }
        }

        val code = response.code
        if (code == 429 || (request.method == "GET" && code in RETRYABLE_5XX)) {
            val waitMs = if (code == 429) {
                (response.header("Retry-After")?.trim()?.toLongOrNull() ?: 1L).coerceIn(1L, 5L) * 1_000L
            } else 600L
            response.close()
            sleeper(waitMs)
            awaitSlot(state, policy)
            response = try {
                chain.proceed(request)
            } catch (io: IOException) {
                recordFailure(state)
                throw io
            }
        }

        if (response.code >= 500) recordFailure(state) else if (response.code != 429) recordSuccess(state)
        return response
    }

    private fun awaitSlot(state: HostState, policy: HostPolicy) {
        if (policy.minIntervalMs <= 0L) return
        val waitMs = synchronized(state) {
            val now = clock()
            val slot = maxOf(now, state.nextSlotAt)
            state.nextSlotAt = slot + policy.minIntervalMs
            slot - now
        }
        if (waitMs > MAX_QUEUE_WAIT_MS) throw IOException("File d'attente saturée pour ce service")
        if (waitMs > 0L) sleeper(waitMs)
    }

    private fun recordFailure(state: HostState) = synchronized(state) {
        state.consecutiveFailures++
        if (state.consecutiveFailures >= FAILURES_TO_OPEN) {
            state.openUntil = clock() + OPEN_DURATION_MS
            state.consecutiveFailures = 0
        }
    }

    private fun recordSuccess(state: HostState) = synchronized(state) { state.consecutiveFailures = 0 }

    private companion object {
        val RETRYABLE_5XX = setOf(502, 503, 504)
        const val FAILURES_TO_OPEN = 4
        const val OPEN_DURATION_MS = 60_000L
        const val MAX_QUEUE_WAIT_MS = 30_000L
    }
}

/** Intercepteur réseau : impose un cache disque (TTL par service) sur les GET réussis. */
internal class ForceCacheInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (chain.request().method != "GET" || response.code != 200) return response
        val ttl = HostPolicies.of(chain.request().url.host).cacheTtlSec
        if (ttl <= 0L) return response
        return response.newBuilder()
            .removeHeader("Pragma")
            .removeHeader("Expires")
            .header("Cache-Control", "public, max-age=$ttl")
            .build()
    }
}
