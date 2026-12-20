package com.example.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import java.io.IOException

/**
 * Méthode d'intégration des sources de Downtify (metadata/acoustid.py, sources/slskd_outage.py) :
 * chaque source est « polie » et ne bloque jamais l'identification.
 *
 * - une cadence minimale entre deux requêtes d'une même source, partagée par tous les appelants ;
 * - quelques reprises (pause croissante) sur 429, 5xx ou réseau coupé ;
 * - un coupe-circuit : après [Policy.breakerThreshold] échecs d'affilée, la source est laissée de côté
 *   pendant [Policy.breakerCooldownMs], pour ne pas ralentir ni marteler un service en panne ;
 * - un 404 est une réponse normale (« inconnu »), pas un échec.
 */
object ProviderGate {

    data class Policy(
        val minIntervalMs: Long,
        val maxAttempts: Int = 3,
        val breakerThreshold: Int = 4,
        val breakerCooldownMs: Long = 5 * 60_000L
    )

    val DEEZER = Policy(minIntervalMs = 250L)
    val MUSICBRAINZ = Policy(minIntervalMs = 1_100L)

    private class State {
        val mutex = Mutex()
        var lastRequestAt = 0L
        var consecutiveFailures = 0
        var openUntil = 0L
    }

    private val states = HashMap<String, State>()

    /** Horloge et pause remplaçables pour les tests. */
    internal var clock: () -> Long = { System.currentTimeMillis() }
    internal var pause: suspend (Long) -> Unit = { delay(it) }

    @Synchronized
    private fun stateOf(provider: String): State = states.getOrPut(provider) { State() }

    fun isOpen(provider: String): Boolean = clock() < stateOf(provider).openUntil

    internal fun reset() = synchronized(this) { states.clear() }

    /** Résultat de [call] ; `value` est null pour « inconnu » (404) ou source indisponible. */
    suspend fun <T : Any> call(provider: String, policy: Policy, block: suspend () -> T): T? {
        val state = stateOf(provider)
        if (clock() < state.openUntil) return null
        var attempt = 0
        while (attempt < policy.maxAttempts) {
            attempt++
            val outcome: Result<T> = state.mutex.withLock {
                val wait = policy.minIntervalMs - (clock() - state.lastRequestAt)
                if (wait > 0) pause(wait)
                try {
                    Result.success(block())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Result.failure(e)
                } finally {
                    state.lastRequestAt = clock()
                }
            }
            val error = outcome.exceptionOrNull()
            if (error == null) {
                state.consecutiveFailures = 0
                return outcome.getOrNull()
            }
            if (error is HttpException && error.code() == 404) {
                state.consecutiveFailures = 0
                return null
            }
            val retryable = error is IOException ||
                (error is HttpException && (error.code() == 429 || error.code() in 500..599))
            if (!retryable) return null
            if (attempt < policy.maxAttempts) pause(2_000L * attempt)
        }
        state.consecutiveFailures++
        if (state.consecutiveFailures >= policy.breakerThreshold) {
            state.openUntil = clock() + policy.breakerCooldownMs
            state.consecutiveFailures = 0
        }
        return null
    }
}
