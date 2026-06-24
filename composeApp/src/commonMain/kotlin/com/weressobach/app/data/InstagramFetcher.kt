package com.weressobach.app.data

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readRawBytes

object InstagramFetcher {

    private val client = HttpClient {
        install(HttpTimeout) {
            requestTimeoutMillis = 5000
            connectTimeoutMillis = 3000
        }
    }

    /**
     * Fetches the Instagram profile picture for a given username.
     * Returns the image as a ByteArray (JPEG), or null if the fetch fails.
     *
     * Approach: fetch the public profile page HTML, parse the og:image meta tag,
     * then download that image URL.
     */
    suspend fun fetchProfilePic(username: String): ByteArray? {
        return try {
            val html = client.get("https://www.instagram.com/$username/") {
                header("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1")
                header("Accept", "text/html,application/xhtml+xml")
                header("Accept-Language", "en-US,en;q=0.9")
            }.bodyAsText()

            val imageUrl = parseOgImage(html) ?: return null
            val imageBytes = client.get(imageUrl) {
                header("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)")
            }.readRawBytes()

            if (imageBytes.isNotEmpty()) imageBytes else null
        } catch (_: Exception) {
            null
        }
    }

    private fun parseOgImage(html: String): String? {
        // Look for <meta property="og:image" content="..." />
        val regex = Regex("""<meta\s+property\s*=\s*"og:image"\s+content\s*=\s*"([^"]+)"""")
        val match = regex.find(html)
        if (match != null) return match.groupValues[1]

        // Also try reversed attribute order: content before property
        val regex2 = Regex("""<meta\s+content\s*=\s*"([^"]+)"\s+property\s*=\s*"og:image"""")
        return regex2.find(html)?.groupValues?.get(1)
    }
}
