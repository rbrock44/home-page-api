package com.projects.homepageapi.controllers

import com.fasterxml.jackson.databind.ObjectMapper
import com.projects.homepageapi.*
import com.projects.homepageapi.models.PendingRecipe
import com.projects.homepageapi.models.PendingRecipeStatus
import com.projects.homepageapi.repositories.PendingRecipeRepository
import com.projects.homepageapi.services.GithubDispatchService
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.CrossOrigin
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("recipe/pending")
@CrossOrigin(
    originPatterns = [
        angularOrigin,
        wildcardOrigin,
        addFamilyRecipeOrigin,
        homePageOrigin,
        "https://github.com/"
    ],
    methods = [
        org.springframework.web.bind.annotation.RequestMethod.GET,
        org.springframework.web.bind.annotation.RequestMethod.POST,
        org.springframework.web.bind.annotation.RequestMethod.DELETE
    ],
    allowedHeaders = ["*"],
    allowCredentials = "true",
    maxAge = maxAge
)
class RecipeController(
    @Autowired private val pendingRecipeRepository: PendingRecipeRepository,
    @Autowired private val githubDispatchService: GithubDispatchService
) {
    private val objectMapper = ObjectMapper()

    // Submitted from add-recipe; waits for review before family-recipes will publish it
    @PostMapping("")
    fun createPendingRecipe(@RequestBody jsonPayload: Map<String, Any?>): ResponseEntity<PendingRecipe> {
        val pendingRecipe = PendingRecipe(jsonPayload = objectMapper.writeValueAsString(jsonPayload))
        val saved = pendingRecipeRepository.save(pendingRecipe)
        return ResponseEntity(saved, HttpStatus.CREATED)
    }

    @DeleteMapping("/{id}")
    fun deletePendingRecipe(@PathVariable id: Long): ResponseEntity<Void> {
        if (pendingRecipeRepository.existsById(id)) {
            pendingRecipeRepository.deleteById(id)
            return ResponseEntity(HttpStatus.NO_CONTENT)
        }
        return ResponseEntity(HttpStatus.NOT_FOUND)
    }

    // All recipes, or only one status when `status` is given (family-recipes asks for APPROVED)
    @GetMapping("")
    fun getAllPendingRecipes(@RequestParam(required = false) status: PendingRecipeStatus?): ResponseEntity<List<PendingRecipe>> {
        val recipes = if (status == null) pendingRecipeRepository.findAll() else pendingRecipeRepository.findAllByStatus(status)
        return ResponseEntity(recipes, HttpStatus.OK)
    }

    // Recipes still waiting for review, polled by home-page for its badge
    @GetMapping("/count")
    fun countPendingRecipes(): ResponseEntity<Map<String, Long>> {
        return ResponseEntity(mapOf("pending" to pendingRecipeRepository.countByStatus(PendingRecipeStatus.PENDING)), HttpStatus.OK)
    }

    // Marks a recipe ready to publish, then wakes family-recipes so it doesn't wait for its hourly run
    @PostMapping("/{id}/approve")
    fun approvePendingRecipe(@PathVariable id: Long): ResponseEntity<PendingRecipe> {
        val recipe = pendingRecipeRepository.findById(id).orElse(null) ?: return ResponseEntity(HttpStatus.NOT_FOUND)
        val approved = pendingRecipeRepository.save(recipe.copy(status = PendingRecipeStatus.APPROVED))
        githubDispatchService.dispatchRecipeSubmitted()
        return ResponseEntity(approved, HttpStatus.OK)
    }
}
