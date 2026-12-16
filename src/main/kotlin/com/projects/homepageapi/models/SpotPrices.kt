package com.projects.homepageapi.models

import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.select.Elements
import java.time.Instant
import com.projects.homepageapi.*

data class SpotPrices(
    val gold: Double,
    val silver: Double,
    val platinum: Double = -1.0,
    val palladium: Double = -1.0,
    val goldback: Double = -1.0,
    val description: String = "",
    val platinumSource: String = platinumSpotOrigin,
    val palladiumSource: String = palladiumSpotOrigin,
    val silverSource: String = silverSpotOrigin,
    val goldSource: String = goldSpotOrigin,
    val timeStamp: String = Instant.now().toString()
) {
    companion object {
        @JvmStatic
        fun getElement(doc: Document): String? {
           // CSS-module class carries a build hash suffix, so match on the prefix
           return doc.selectFirst("table[class^=CommodityPrice_weights] tbody tr:first-child td")?.text()?.trim()
        }
    }
}
