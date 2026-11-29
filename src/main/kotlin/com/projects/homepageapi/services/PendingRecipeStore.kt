package com.projects.homepageapi.services

import com.fasterxml.jackson.databind.ObjectMapper
import com.projects.homepageapi.models.PendingRecipe
import com.projects.homepageapi.models.PendingRecipeStatus
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Service
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.Base64

/**
 * Keeps pending recipes as one JSON file each in a private GitHub repo, so they survive Heroku
 * restarts (the database is in-memory). Every change is written here first; the database is
 * refilled from here on startup. Without a token (local dev) it does nothing.
 */
@Service
class PendingRecipeStore(
    @Value("\${github.pending.token:}") private val token: String,
    @Value("\${github.pending.repo:rbrock44/family-recipes-pending}") private val repo: String
) {
    internal var client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .build()

    private val objectMapper = ObjectMapper()
    private val folder = "recipes"

    val enabled: Boolean
        get() = token.isNotBlank()

    fun save(recipe: PendingRecipe) {
        if (!enabled) return
        val path = pathFor(recipe.id)
        val body = objectMapper.createObjectNode()
            .put("message", "${if (recipe.status == PendingRecipeStatus.APPROVED) "approve" else "add"} recipe ${recipe.id}")
            .put("content", Base64.getEncoder().encodeToString(toFile(recipe).toByteArray()))
        shaOf(path)?.let { body.put("sha", it) }

        val response = send(request(path).PUT(HttpRequest.BodyPublishers.ofString(body.toString())))
        check(response.statusCode() in 200..201) { "Saving $path to $repo failed: ${response.statusCode()} ${response.body()}" }
    }

    fun delete(id: Long) {
        if (!enabled) return
        val path = pathFor(id)
        val sha = shaOf(path) ?: return
        val body = objectMapper.createObjectNode()
            .put("message", "remove recipe $id")
            .put("sha", sha)

        val response = send(request(path).method("DELETE", HttpRequest.BodyPublishers.ofString(body.toString())))
        check(response.statusCode() == 200) { "Deleting $path from $repo failed: ${response.statusCode()} ${response.body()}" }
    }

    fun loadAll(): List<PendingRecipe> {
        if (!enabled) return emptyList()
        val listing = send(request(folder).GET())
        if (listing.statusCode() == 404) return emptyList()
        check(listing.statusCode() == 200) { "Listing $folder in $repo failed: ${listing.statusCode()} ${listing.body()}" }

        return objectMapper.readTree(listing.body())
            .map { it.path("name").asText() }
            .filter { it.endsWith(".json") }
            .map { name ->
                val file = send(request("$folder/$name").setHeader("Accept", "application/vnd.github.raw+json").GET())
                check(file.statusCode() == 200) { "Reading $folder/$name from $repo failed: ${file.statusCode()}" }
                fromFile(file.body())
            }
    }

    internal fun toFile(recipe: PendingRecipe): String {
        val node = objectMapper.createObjectNode()
            .put("id", recipe.id)
            .put("status", recipe.status.name)
        node.set<com.fasterxml.jackson.databind.JsonNode>("recipe", objectMapper.readTree(recipe.jsonPayload))
        return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(node)
    }

    internal fun fromFile(text: String): PendingRecipe {
        val node = objectMapper.readTree(text)
        return PendingRecipe(
            id = node.path("id").asLong(),
            jsonPayload = objectMapper.writeValueAsString(node.path("recipe")),
            status = PendingRecipeStatus.valueOf(node.path("status").asText(PendingRecipeStatus.PENDING.name))
        )
    }

    private fun shaOf(path: String): String? {
        val response = send(request(path).GET())
        if (response.statusCode() == 404) return null
        check(response.statusCode() == 200) { "Reading $path from $repo failed: ${response.statusCode()} ${response.body()}" }
        return objectMapper.readTree(response.body()).path("sha").asText().ifBlank { null }
    }

    private fun pathFor(id: Long) = "$folder/$id.json"

    private fun request(path: String): HttpRequest.Builder =
        HttpRequest.newBuilder()
            .uri(URI.create("https://api.github.com/repos/$repo/contents/$path"))
            .header("Accept", "application/vnd.github+json")
            .header("Authorization", "Bearer $token")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .timeout(Duration.ofSeconds(10))

    private fun send(builder: HttpRequest.Builder): HttpResponse<String> =
        client.send(builder.build(), HttpResponse.BodyHandlers.ofString())
}
