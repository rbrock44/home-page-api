package com.projects.homepageapi.configs

import com.projects.homepageapi.services.CleaningScheduleService
import com.projects.homepageapi.services.HomeMediaService
import com.projects.homepageapi.repositories.PendingRecipeRepository
import com.projects.homepageapi.services.PendingRecipeStore
import org.springframework.boot.CommandLineRunner
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class StartupConfig {

    @Bean
    fun initMeetingDatabase(service: CleaningScheduleService): CommandLineRunner {
        return CommandLineRunner {
            service.getMeetingsFromRepo()
        }
    }

    @Bean
    fun initMediaFileDatabase(service: HomeMediaService): CommandLineRunner {
        return CommandLineRunner {
            service.getMediaFilesFromRepo()
        }
    }

    // Refills the in-memory database with recipes still waiting in the GitHub store. A failure here
    // shouldn't stop the rest of the API from starting, so it's logged instead.
    @Bean
    fun initPendingRecipes(store: PendingRecipeStore, repository: PendingRecipeRepository): CommandLineRunner {
        return CommandLineRunner {
            try {
                val recipes = store.loadAll()
                repository.saveAll(recipes)
                println("Loaded ${recipes.size} pending recipe(s) from the GitHub store")
            } catch (e: Exception) {
                println("Could not load pending recipes from the GitHub store: ${e.message}")
            }
        }
    }
}
