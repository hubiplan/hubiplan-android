package de.hubiplan.app

import com.sun.net.httpserver.HttpServer
import de.hubiplan.app.data.AdminClient
import de.hubiplan.app.data.Api
import de.hubiplan.app.data.ApiException
import de.hubiplan.app.data.json
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.LinkedBlockingQueue

/** Stammdaten gehen mit der geladenen Fassung an den Server; 409 bleibt ein Fehler. Erfundene Daten. */
class GleichzeitigBearbeitenTest {
    private data class Reply(val body: String, val status: Int = 200)
    private data class Request(val method: String, val path: String, val body: String)
    private val replies = LinkedBlockingQueue<Reply>()
    private val requests = LinkedBlockingQueue<Request>()
    private lateinit var server: HttpServer
    private lateinit var api: Api

    @Before fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            requests.add(Request(exchange.requestMethod, exchange.requestURI.path, exchange.requestBody.bufferedReader().readText()))
            val reply = replies.poll() ?: Reply("{}", 500)
            val bytes = reply.body.toByteArray()
            exchange.sendResponseHeaders(reply.status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        api = Api("http://127.0.0.1:${server.address.port}")
    }

    @After fun stop() { server.stop(0) }

    private fun body(request: Request) = json.parseToJsonElement(request.body).jsonObject

    @Test fun stammdatenSendenDieGeladeneFassung() = runBlocking {
        val client = AdminClient(api, 7)
        replies.add(Reply("""{"id":12,"version":3,"last_name":"Muster"}"""))
        val geladen = client.member(12)
        assertEquals(3, geladen.version)
        requests.take()
        replies.add(Reply("""{"id":12,"version":4,"last_name":"Muster"}"""))
        val neu = client.update(12, mapOf("city" to JsonPrimitive("Musterdorf")), geladen.version)
        assertEquals(4, neu.value.version)
        val request = requests.take()
        assertEquals("PATCH", request.method)
        assertEquals("/api/app/v1/admin/u/7/members/12/", request.path)
        assertEquals("3", body(request)["version"]?.jsonPrimitive?.content)
        assertEquals("Musterdorf", body(request)["city"]?.jsonPrimitive?.content)
    }

    @Test fun ohneFassungBleibtDerRumpfWieBisher() = runBlocking {
        val client = AdminClient(api, 7)
        // Server ohne Fassung (ältere Instanz) und einzelne Schalter
        replies.add(Reply("""{"id":12,"last_name":"Muster"}"""))
        assertEquals(0, client.member(12).version)
        requests.take()
        replies.add(Reply("""{"id":12}"""))
        client.update(12, mapOf("pays_fee_self" to JsonPrimitive(false)))
        assertFalse(body(requests.take()).containsKey("version"))
    }

    @Test fun abteilungSendetDieFassungUndKonfliktIstEinFehler() = runBlocking {
        val client = AdminClient(api, 9, scope = "d")
        replies.add(Reply("""{"detail":"Die Mitgliedsdaten wurden inzwischen geändert. Bitte neu laden."}""", 409))
        try {
            client.deptUpdate(12, mapOf("phone" to JsonPrimitive("01234 5678")), 2)
            fail("409 erwartet")
        } catch (e: ApiException) {
            assertEquals(409, e.status)
            assertTrue(e.message.orEmpty().contains("inzwischen geändert"))
        }
        val request = requests.take()
        assertEquals("/api/app/v1/admin/d/9/members/12/", request.path)
        assertEquals("2", body(request)["version"]?.jsonPrimitive?.content)
    }
}
