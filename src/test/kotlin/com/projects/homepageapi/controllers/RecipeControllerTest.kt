package com.projects.homepageapi.controllers

import com.projects.homepageapi.models.PendingRecipe
import com.projects.homepageapi.models.PendingRecipeStatus
import com.projects.homepageapi.repositories.PendingRecipeRepository
import com.projects.homepageapi.services.GithubDispatchService
import com.projects.homepageapi.services.PendingRecipeStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.InjectMocks
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.springframework.http.HttpStatus
import java.util.Optional

internal class RecipeControllerTest {
    @Mock
    lateinit var pendingRecipeRepository: PendingRecipeRepository

    @Mock
    lateinit var githubDispatchService: GithubDispatchService

    @Mock
    lateinit var pendingRecipeStore: PendingRecipeStore

    @InjectMocks
    lateinit var controller: RecipeController

    @BeforeEach
    fun setUp() {
        MockitoAnnotations.openMocks(this)
    }

    @Test
    fun `should save submitted payload as json waiting for review`() {
        val saved = PendingRecipe(id = 1, jsonPayload = """{"name":"Chili"}""")
        whenever(pendingRecipeRepository.save(any<PendingRecipe>())).thenReturn(saved)

        val response = controller.createPendingRecipe(
            mapOf("name" to "Chili", "ingredients" to listOf(mapOf("amount" to 0.5, "name" to "onion")))
        )

        val recipeCaptor = argumentCaptor<PendingRecipe>()
        verify(pendingRecipeRepository).save(recipeCaptor.capture())
        verify(pendingRecipeStore).save(recipeCaptor.firstValue)
        assertTrue(recipeCaptor.firstValue.id > 0)
        assertEquals("""{"name":"Chili","ingredients":[{"amount":0.5,"name":"onion"}]}""", recipeCaptor.firstValue.jsonPayload)
        assertEquals(PendingRecipeStatus.PENDING, recipeCaptor.firstValue.status)
        assertEquals(HttpStatus.CREATED, response.statusCode)
        assertEquals(saved, response.body)
    }

    @Test
    fun `should not wake family-recipes when a recipe is only submitted`() {
        whenever(pendingRecipeRepository.save(any<PendingRecipe>())).thenReturn(PendingRecipe(id = 1))

        controller.createPendingRecipe(mapOf("name" to "Chili"))

        verify(githubDispatchService, never()).dispatchRecipeSubmitted()
    }

    @Test
    fun `should delete a pending recipe that exists`() {
        whenever(pendingRecipeRepository.existsById(1L)).thenReturn(true)

        val response = controller.deletePendingRecipe(1L)

        verify(pendingRecipeStore).delete(1L)
        verify(pendingRecipeRepository).deleteById(1L)
        assertEquals(HttpStatus.NO_CONTENT, response.statusCode)
    }

    @Test
    fun `should not save a submission the GitHub store couldn't keep`() {
        whenever(pendingRecipeStore.save(any<PendingRecipe>())).thenThrow(IllegalStateException("GitHub down"))

        val response = controller.createPendingRecipe(mapOf("name" to "Chili"))

        assertEquals(HttpStatus.BAD_GATEWAY, response.statusCode)
        verify(pendingRecipeRepository, never()).save(any<PendingRecipe>())
    }

    @Test
    fun `should keep a recipe the GitHub store couldn't delete`() {
        whenever(pendingRecipeRepository.existsById(1L)).thenReturn(true)
        whenever(pendingRecipeStore.delete(1L)).thenThrow(IllegalStateException("GitHub down"))

        val response = controller.deletePendingRecipe(1L)

        assertEquals(HttpStatus.BAD_GATEWAY, response.statusCode)
        verify(pendingRecipeRepository, never()).deleteById(any<Long>())
    }

    @Test
    fun `should hand out increasing ids even within the same millisecond`() {
        val ids = (1..50).map { controller.nextId() }

        assertEquals(ids.sorted(), ids)
        assertEquals(50, ids.toSet().size)
    }

    @Test
    fun `should not delete and return not found when pending recipe is missing`() {
        whenever(pendingRecipeRepository.existsById(1L)).thenReturn(false)

        val response = controller.deletePendingRecipe(1L)

        verify(pendingRecipeRepository, never()).deleteById(any<Long>())
        assertEquals(HttpStatus.NOT_FOUND, response.statusCode)
    }

    @Test
    fun `should get all pending recipes when no status is given`() {
        val recipes = listOf(PendingRecipe(id = 1, jsonPayload = """{"name":"Chili"}"""))
        whenever(pendingRecipeRepository.findAll()).thenReturn(recipes)

        val response = controller.getAllPendingRecipes(null)

        assertEquals(HttpStatus.OK, response.statusCode)
        assertEquals(recipes, response.body)
    }

    @Test
    fun `should get only recipes with the given status`() {
        val approved = listOf(PendingRecipe(id = 2, status = PendingRecipeStatus.APPROVED))
        whenever(pendingRecipeRepository.findAllByStatus(PendingRecipeStatus.APPROVED)).thenReturn(approved)

        val response = controller.getAllPendingRecipes(PendingRecipeStatus.APPROVED)

        verify(pendingRecipeRepository, never()).findAll()
        assertEquals(approved, response.body)
    }

    @Test
    fun `should count recipes waiting for review`() {
        whenever(pendingRecipeRepository.countByStatus(PendingRecipeStatus.PENDING)).thenReturn(3)

        val response = controller.countPendingRecipes()

        assertEquals(HttpStatus.OK, response.statusCode)
        assertEquals(mapOf("pending" to 3L), response.body)
    }

    @Test
    fun `should approve a recipe and wake family-recipes`() {
        val recipe = PendingRecipe(id = 1, jsonPayload = """{"name":"Chili"}""")
        whenever(pendingRecipeRepository.findById(1L)).thenReturn(Optional.of(recipe))
        whenever(pendingRecipeRepository.save(any<PendingRecipe>())).thenAnswer { it.arguments[0] }

        val response = controller.approvePendingRecipe(1L)

        assertEquals(HttpStatus.OK, response.statusCode)
        assertEquals(PendingRecipeStatus.APPROVED, response.body?.status)
        verify(pendingRecipeStore).save(recipe.copy(status = PendingRecipeStatus.APPROVED))
        verify(githubDispatchService).dispatchRecipeSubmitted()
    }

    @Test
    fun `should return not found when approving a missing recipe`() {
        whenever(pendingRecipeRepository.findById(1L)).thenReturn(Optional.empty())

        val response = controller.approvePendingRecipe(1L)

        assertEquals(HttpStatus.NOT_FOUND, response.statusCode)
        verify(pendingRecipeRepository, never()).save(any<PendingRecipe>())
        verify(githubDispatchService, never()).dispatchRecipeSubmitted()
    }
}
