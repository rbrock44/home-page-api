package com.projects.homepageapi.configs

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.io.PrintWriter
import java.io.StringWriter

internal class ApiKeyInterceptorTest {
    private val interceptor = ApiKeyInterceptor(
        recipeApiKey = "admin",
        recipeSubmitApiKey = "submit",
        cleaningScheduleApiKey = "cleaning"
    )

    private fun allowed(method: String, path: String, key: String?): Boolean {
        val request = mock<HttpServletRequest>()
        whenever(request.method).thenReturn(method)
        whenever(request.requestURI).thenReturn(path)
        whenever(request.getHeader("X-API-Key")).thenReturn(key)
        val response = mock<HttpServletResponse>()
        whenever(response.writer).thenReturn(PrintWriter(StringWriter()))
        return interceptor.preHandle(request, response, Any())
    }

    @Test
    fun `submitting a recipe takes the submit key, not the admin key`() {
        assertEquals(true, allowed("POST", "/recipe/pending", "submit"))
        assertEquals(true, allowed("POST", "/recipe/pending/", "submit"))
        assertEquals(false, allowed("POST", "/recipe/pending", "admin"))
        assertEquals(false, allowed("POST", "/recipe/pending", null))
    }

    @Test
    fun `the submit key cannot read, approve or delete`() {
        assertEquals(false, allowed("GET", "/recipe/pending", "submit"))
        assertEquals(false, allowed("GET", "/recipe/pending/count", "submit"))
        assertEquals(false, allowed("POST", "/recipe/pending/1/approve", "submit"))
        assertEquals(false, allowed("DELETE", "/recipe/pending/1", "submit"))
    }

    @Test
    fun `the admin key can read, approve and delete`() {
        assertEquals(true, allowed("GET", "/recipe/pending", "admin"))
        assertEquals(true, allowed("GET", "/recipe/pending/count", "admin"))
        assertEquals(true, allowed("POST", "/recipe/pending/1/approve", "admin"))
        assertEquals(true, allowed("DELETE", "/recipe/pending/1", "admin"))
    }

    @Test
    fun `an unset submit key rejects every submission`() {
        val unset = ApiKeyInterceptor(recipeApiKey = "admin", recipeSubmitApiKey = "", cleaningScheduleApiKey = "")
        val request = mock<HttpServletRequest>()
        whenever(request.method).thenReturn("POST")
        whenever(request.requestURI).thenReturn("/recipe/pending")
        whenever(request.getHeader("X-API-Key")).thenReturn("")
        val response = mock<HttpServletResponse>()
        whenever(response.writer).thenReturn(PrintWriter(StringWriter()))

        assertEquals(false, unset.preHandle(request, response, Any()))
    }

    @Test
    fun `open routes need no key`() {
        assertEquals(true, allowed("GET", "/spot-price", null))
    }
}
