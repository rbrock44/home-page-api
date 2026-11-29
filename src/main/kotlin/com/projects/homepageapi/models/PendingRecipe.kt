package com.projects.homepageapi.models

import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Lob

enum class PendingRecipeStatus {
    PENDING,
    APPROVED
}

@Entity
data class PendingRecipe(
    // Assigned by the controller, not the database, so ids stay the same after a restart reloads
    // recipes from the GitHub store
    @Id
    val id: Long = 0,

    // The submitted recipe as JSON text
    @Lob
    val jsonPayload: String = "",

    // New submissions wait for review; family-recipes only publishes approved ones
    @Enumerated(EnumType.STRING)
    val status: PendingRecipeStatus = PendingRecipeStatus.PENDING
)
