package com.parachord.shared

import com.parachord.shared.api.LastFmClient
import com.parachord.shared.api.LastFmRateLimitedException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.*
import kotlinx.coroutines.runBlocking
import kotlin.test.*
import org.junit.Test

// Real Ktor request building, signing, JSON decoding and cooldown logic.
// MockEngine replaces only the remote server; no account or live network needed.
class ProviderHttpBehaviorTest {
    @Test fun artistLookupSendsAllParametersAndDecodesTheActualResponse() = runBlocking {
        val http = HttpClient(MockEngine { request ->
            assertEquals("ws.audioscrobbler.com", request.url.host)
            assertEquals(HttpMethod.Get, request.method)
            assertEquals("artist.gettoptracks", request.url.parameters["method"])
            assertEquals("Björk", request.url.parameters["artist"])
            assertEquals("test-key", request.url.parameters["api_key"])
            assertEquals("json", request.url.parameters["format"])
            assertEquals("3", request.url.parameters["limit"])
            respond("""{"toptracks":{"track":[{"name":"Jóga","artist":{"name":"Björk"}}]},"extra":"ignored"}""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            val result = LastFmClient(http).getArtistTopTracks("Björk", "test-key", 3)
            assertEquals("Jóga", result.toptracks?.track?.single()?.name)
            assertEquals("Björk", result.toptracks?.track?.single()?.artist?.name)
        } finally { http.close() }
    }

    @Test fun scrobblePostsTheCorrectWireFieldsAndSignature() = runBlocking {
        val http = HttpClient(MockEngine { request ->
            assertEquals(HttpMethod.Post, request.method)
            val fields = parseQueryString((request.body as FormDataContent).bytes().decodeToString())
            assertEquals("track.scrobble", fields["method"])
            assertEquals("Artist", fields["artist[0]"])
            assertEquals("Song", fields["track[0]"])
            assertEquals("123", fields["timestamp[0]"])
            assertEquals("test-session", fields["sk"])
            // Independent fixed vector: MD5 of sorted wire fields + secret,
            // excluding format; computed outside the production signer.
            assertEquals("bf4ca7f1f2cd805186eac8540c760323", fields["api_sig"])
            assertEquals("json", fields["format"])
            respond("""{"scrobbles":{"@attr":{"accepted":"1","ignored":"0"}}}""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            assertTrue(LastFmClient(http).scrobble("Artist", "Song", 123L, "test-key", "test-session", "test-secret"))
        } finally { http.close() }
    }

    @Test fun rateLimitShortCircuitsTheNextRequestInsteadOfHittingTheServerAgain() = runBlocking {
        var requests = 0
        val http = HttpClient(MockEngine {
            requests++
            respond("", HttpStatusCode.TooManyRequests, headersOf(HttpHeaders.RetryAfter, "20"))
        })
        try {
            val client = LastFmClient(http)
            assertEquals(20L, assertFailsWith<LastFmRateLimitedException> {
                client.getArtistTopTracks("Artist", "test-key")
            }.retryAfterSeconds)
            assertFailsWith<LastFmRateLimitedException> { client.getArtistTopTracks("Artist", "test-key") }
            assertEquals(1, requests)
        } finally { http.close() }
    }

    @Test fun anApiErrorInsideHttp200IsReportedAsAFailedScrobble() = runBlocking {
        val http = HttpClient(MockEngine {
            respond("""{"error":9,"message":"Invalid session key"}""",
                HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        try {
            assertFalse(LastFmClient(http).scrobble("Artist", "Song", 123L, "test-key", "expired-session", "test-secret"))
        } finally { http.close() }
    }
}
