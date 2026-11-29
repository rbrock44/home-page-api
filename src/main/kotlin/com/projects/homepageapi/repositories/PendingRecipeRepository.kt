package com.projects.homepageapi.repositories

import com.projects.homepageapi.models.PendingRecipe
import com.projects.homepageapi.models.PendingRecipeStatus
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

@Repository
interface PendingRecipeRepository : JpaRepository<PendingRecipe, Long> {
    fun findAllByStatus(status: PendingRecipeStatus): List<PendingRecipe>
    fun countByStatus(status: PendingRecipeStatus): Long
}
