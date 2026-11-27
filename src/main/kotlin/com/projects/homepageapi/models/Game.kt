package com.projects.homepageapi.models

data class Game(
    val opponent: String,
    val opponentImageLink: String,
    val opponentTeamLink: String,
    val opponentRecord: String,
    val home: String,
    val homeImageLink: String,
    val homeTeamLink: String,
    val homeRecord: String,
    val time: String,
    // the game is being played right now
    val live: Boolean = false,
    // running score while live, e.g. "DAL 17, SEA 21"; empty otherwise
    val score: String = "",
    // ESPN's page for this matchup; empty when ESPN doesn't list one
    val gameLink: String = ""
)
