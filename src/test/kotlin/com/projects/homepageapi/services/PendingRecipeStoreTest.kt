package com.projects.homepageapi.services

import com.fasterxml.jackson.databind.ObjectMapper
import com.projects.homepageapi.models.PendingRecipe
import com.projects.homepageapi.models.PendingRecipeStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.ByteBuffer
import java.util.Base64
import java.util.concurrent.Flow

internal class PendingRecipeStoreTest {
    private val objectMapper = ObjectMapper()
    private val base = "https://api.github.com/repos/owner/pending/contents"

    private data class Call(val method: String, val url: String, val accept: String?, val body: String)

    // Answers each request from `routes` ("METHOD url" -> status and body) and records it
    private fun storeWith(routes: Map<String, Pair<Int, String>>, calls: MutableList<Call> = mutableListOf()): PendingRecipeStore {
        val client = mock<HttpClient>()
        whenever(client.send(any<HttpRequest>(), any<HttpResponse.BodyHandler<String>>())).thenAnswer { invocation ->
            val request = invocation.arguments[0] as HttpRequest
            val key = "${request.method()} ${request.uri()}"
            calls.add(Call(request.method(), request.uri().toString(), request.headers().firstValue("Accept").orElse(null), bodyOf(request)))
            val (status, body) = routes[key] ?: (404 to "")
            mock<HttpResponse<String>>().also {
                whenever(it.statusCode()).thenReturn(status)
                whenever(it.body()).thenReturn(body)
            }
        }
        return PendingRecipeStore(token = "token", repo = "owner/pending").also { it.client = client }
    }

    private fun bodyOf(request: HttpRequest): String {
        val publisher = request.bodyPublisher().orElse(null) ?: return ""
        val out = StringBuilder()
        publisher.subscribe(object : Flow.Subscriber<ByteBuffer> {
            override fun onSubscribe(subscription: Flow.Subscription) = subscription.request(Long.MAX_VALUE)
            override fun onNext(item: ByteBuffer) { out.append(Charsets.UTF_8.decode(item)) }
            override fun onError(throwable: Throwable) {}
            override fun onComplete() {}
        })
        return out.toString()
    }

    private fun decodedContent(body: String): String =
        String(Base64.getDecoder().decode(objectMapper.readTree(body).path("content").asText()))

    @Test
    fun `does nothing without a token`() {
        val store = PendingRecipeStore(token = "", repo = "owner/pending")

        assertFalse(store.enabled)
        store.save(PendingRecipe(id = 1, jsonPayload = "{}"))
        store.delete(1)
        assertEquals(emptyList<PendingRecipe>(), store.loadAll())
    }

    @Test
    fun `creates a new file for a new recipe`() {
        val calls = mutableListOf<Call>()
        val store = storeWith(mapOf("PUT $base/recipes/7.json" to (201 to "{}")), calls)

        store.save(PendingRecipe(id = 7, jsonPayload = """{"name":"Chili"}"""))

        val put = calls.single { it.method == "PUT" }
        val body = objectMapper.readTree(put.body)
        assertFalse(body.has("sha"))
        val file = objectMapper.readTree(decodedContent(put.body))
        assertEquals(7, file.path("id").asLong())
        assertEquals("PENDING", file.path("status").asText())
        assertEquals("Chili", file.path("recipe").path("name").asText())
    }

    @Test
    fun `updates the existing file when a recipe is approved`() {
        val calls = mutableListOf<Call>()
        val store = storeWith(
            mapOf(
                "GET $base/recipes/7.json" to (200 to """{"sha":"abc"}"""),
                "PUT $base/recipes/7.json" to (200 to "{}")
            ),
            calls
        )

        store.save(PendingRecipe(id = 7, jsonPayload = """{"name":"Chili"}""", status = PendingRecipeStatus.APPROVED))

        val put = objectMapper.readTree(calls.single { it.method == "PUT" }.body)
        assertEquals("abc", put.path("sha").asText())
        assertEquals("approve recipe 7", put.path("message").asText())
    }

    @Test
    fun `fails loudly when GitHub rejects a save`() {
        val store = storeWith(mapOf("PUT $base/recipes/7.json" to (422 to "nope")))

        assertThrows<IllegalStateException> { store.save(PendingRecipe(id = 7, jsonPayload = "{}")) }
    }

    @Test
    fun `deletes the file with its sha, and skips files that are already gone`() {
        val calls = mutableListOf<Call>()
        val store = storeWith(
            mapOf(
                "GET $base/recipes/7.json" to (200 to """{"sha":"abc"}"""),
                "DELETE $base/recipes/7.json" to (200 to "{}")
            ),
            calls
        )

        store.delete(7)
        store.delete(8)

        val delete = calls.single { it.method == "DELETE" }
        assertEquals("abc", objectMapper.readTree(delete.body).path("sha").asText())
        assertTrue(calls.none { it.method == "DELETE" && it.url.endsWith("8.json") })
    }

    @Test
    fun `loads every recipe file, keeping ids and status`() {
        val calls = mutableListOf<Call>()
        val store = storeWith(
            mapOf(
                "GET $base/recipes" to (200 to """[{"name":"7.json"},{"name":"README.md"},{"name":"9.json"}]"""),
                "GET $base/recipes/7.json" to (200 to """{"id":7,"status":"PENDING","recipe":{"name":"Chili"}}"""),
                "GET $base/recipes/9.json" to (200 to """{"id":9,"status":"APPROVED","recipe":{"name":"Pie"}}""")
            ),
            calls
        )

        val recipes = store.loadAll()

        assertEquals(listOf(7L, 9L), recipes.map { it.id })
        assertEquals(listOf(PendingRecipeStatus.PENDING, PendingRecipeStatus.APPROVED), recipes.map { it.status })
        assertEquals("""{"name":"Chili"}""", recipes[0].jsonPayload)
        assertTrue(calls.filter { it.url.endsWith(".json") }.all { it.accept == "application/vnd.github.raw+json" })
    }

    @Test
    fun `an empty store loads nothing`() {
        val store = storeWith(emptyMap())

        assertEquals(emptyList<PendingRecipe>(), store.loadAll())
    }
}
