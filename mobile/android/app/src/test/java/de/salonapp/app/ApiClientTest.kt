package de.salonapp.app

import de.salonapp.app.data.ApiClient
import de.salonapp.app.data.ApiException
import de.salonapp.app.data.InMemorySessionStore
import de.salonapp.app.data.NetworkException
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class ApiClientTest {
    private lateinit var server: MockWebServer
    private lateinit var session: InMemorySessionStore
    private lateinit var api: ApiClient

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        session = InMemorySessionStore()
        api = ApiClient(server.url("/app-api.php").toString(), session, "test")
    }

    @After fun tearDown() { server.shutdown() }

    @Test fun verifyStoresTokenAndSendsBearer() = runTest {
        server.enqueue(MockResponse().setBody("""{"ok":true,"token":"sal_abc","customer":{"id":"c1","phone":"+4915111111111","profile_complete":true,"unknown":1}}"""))
        val c = api.verifyCode("0151", "123456", "Pixel")
        assertEquals("c1", c.id)
        assertEquals("sal_abc", session.token)
        server.enqueue(MockResponse().setBody("""{"ok":true,"unread_total":3}"""))
        assertEquals(3, api.unread())
        server.takeRequest()
        val r = server.takeRequest()
        assertEquals("Bearer sal_abc", r.getHeader("Authorization"))
        assertEquals("unread", r.requestUrl?.queryParameter("r"))
    }

    @Test fun serverErrorBecomesApiException() = runTest {
        server.enqueue(MockResponse().setResponseCode(409).setBody("""{"ok":false,"error":"overlap","message":"Vergeben"}"""))
        try { api.book("mann", "haare", "2026-10-24", "10:00", "A", "B", "req-12345678"); fail() }
        catch (e: ApiException) { assertEquals(409, e.httpCode); assertEquals("overlap", e.error); assertEquals("Vergeben", e.message) }
        assertTrue(server.takeRequest().body.readUtf8().contains("\"request_id\":\"req-12345678\""))
    }

    @Test fun unauthorizedClearsSession() = runTest {
        session.token = "sal_old"
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"ok":false,"error":"unauthorized","message":"x"}"""))
        try { api.appointments(); fail() } catch (e: ApiException) { assertEquals(401, e.httpCode) }
        assertNull(session.token)
    }

    @Test fun connectionFailureIsNetworkException() = runTest {
        server.shutdown()
        try { api.config(); fail() } catch (e: NetworkException) { /* erwartet */ }
    }
}
