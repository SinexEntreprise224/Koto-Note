package com.example

import com.example.data.remote.HostPolicyInterceptor
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class HostPolicyInterceptorTest {

    private fun reply(req: Request, code: Int, headers: Map<String, String> = emptyMap()): Response =
        Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("m")
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .body("{}".toResponseBody()).build()

    private class Env(val handler: (Request, Int) -> Response) {
        var now = 1_000_000L
        val sleeps = mutableListOf<Long>()
        var calls = 0
        val client: OkHttpClient = OkHttpClient.Builder()
            .addInterceptor(HostPolicyInterceptor(clock = { now }, sleeper = { sleeps.add(it); now += it }))
            .addInterceptor(Interceptor { chain -> calls++; handler(chain.request(), calls) })
            .build()
    }

    @Test fun retriesOnceOn429HonouringRetryAfter() {
        lateinit var env: Env
        env = Env { req, n -> reply(req, if (n == 1) 429 else 200, if (n == 1) mapOf("Retry-After" to "2") else emptyMap()) }
        env.client.newCall(Request.Builder().url("https://api.example.test/x").build()).execute().use {
            assertEquals(200, it.code)
        }
        assertEquals(2, env.calls)
        assertTrue(env.sleeps.contains(2_000L))
    }

    @Test fun musicBrainzIsThrottledToOneRequestPerSecond() {
        val env = Env { req, _ -> reply(req, 200) }
        repeat(2) { env.client.newCall(Request.Builder().url("https://musicbrainz.org/ws/2/x").build()).execute().close() }
        assertTrue("second call must wait ~1.1 s", env.sleeps.any { it in 1_000L..1_100L })
    }

    @Test fun circuitOpensAfterRepeatedFailuresAndFailsFast() {
        val env = Env { _, _ -> throw IOException("down") }
        val req = Request.Builder().url("https://dead.example.test/x").build()
        repeat(4) { try { env.client.newCall(req).execute(); fail() } catch (_: IOException) {} }
        val before = env.calls
        try { env.client.newCall(req).execute(); fail() } catch (e: IOException) {
            assertTrue(e.message!!.contains("coupe-circuit"))
        }
        assertEquals("no request must reach the network while open", before, env.calls)
        env.now += 61_000L
        try { env.client.newCall(req).execute(); fail() } catch (e: IOException) {
            assertEquals("down", e.message)
        }
    }
}
