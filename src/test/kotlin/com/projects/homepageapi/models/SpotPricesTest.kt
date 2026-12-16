package com.projects.homepageapi.models

import org.jsoup.Jsoup
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SpotPricesTest {
    @Test
    fun `should read ounce bid from kitco weights table`() {
        val doc = Jsoup.parse(
            """
            <h3 class="mr-auto flex items-center">Gold Price</h3>
            <table class="CommodityPrice_weights__haaKe">
              <thead><tr><th scope="col">Unit</th><th scope="col">Bid</th><th scope="col">Change</th></tr></thead>
              <tbody>
                <tr><th scope="row">Ounce</th><td>3,634.90</td><td>-67.90</td></tr>
                <tr><th scope="row">Gram</th><td>116.86</td><td>-2.18</td></tr>
              </tbody>
            </table>
            """.trimIndent()
        )

        assertEquals("3,634.90", SpotPrices.getElement(doc))
    }

    @Test
    fun `should return null when weights table missing`() {
        assertNull(SpotPrices.getElement(Jsoup.parse("<h3>Gold Price</h3>")))
    }
}
