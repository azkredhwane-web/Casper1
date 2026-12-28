package com.casper.app.search

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class CasperSearchResult(
    val title: String,
    val url: String,
    val snippet: String
)

class CasperSearchRepository(context: Context) {
    private val appContext = context.applicationContext
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
    private val historyFile = File(appContext.filesDir, "casper_search_history.json")

    suspend fun search(query: String): List<CasperSearchResult> = withContext(Dispatchers.IO) {
        require(query.isNotBlank()) { "اكتب عبارة البحث أولاً." }
        val results = runCatching { searchGoogle(query) }
            .getOrNull()?.takeIf { it.isNotEmpty() }
            ?: searchDuckDuckGo(query)
        saveHistory(query, results)
        results
    }

    private fun searchGoogle(query: String): List<CasperSearchResult> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val request = Request.Builder()
            .url("https://www.google.com/search?hl=ar&num=20&q=$encoded")
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36")
            .header("Accept-Language", "ar,en;q=0.8")
            .build()
        return client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Google HTTP " + response.code }
            val html = response.body?.string() ?: error("لم تصل صفحة نتائج Google.")
            val document = Jsoup.parse(html)
            document.select("a:has(h3)").mapNotNull { link ->
                val href = link.absUrl("href").trim()
                val title = link.selectFirst("h3")?.text()?.trim().orEmpty()
                if (!href.startsWith("http") || title.isBlank() ||
                    href.contains("google.com/search") || href.contains("accounts.google.com")) {
                    return@mapNotNull null
                }
                val container = link.parents().firstOrNull { it.selectFirst("h3") != null }
                val snippet = container?.selectFirst("div.VwiC3b, div.IsZvec")?.text()?.trim().orEmpty()
                CasperSearchResult(title, href, snippet)
            }.distinctBy { it.url }.take(20)
        }
    }

    private fun searchDuckDuckGo(query: String): List<CasperSearchResult> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val request = Request.Builder()
            .url("https://html.duckduckgo.com/html/?q=$encoded")
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
            .header("Accept-Language", "ar,en;q=0.8")
            .build()
        return client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "تعذر البحث الاحتياطي: HTTP " + response.code }
            val html = response.body?.string() ?: error("لم تصل نتائج البحث.")
            val document = Jsoup.parse(html)
            document.select("div.result").mapNotNull { item ->
                val link = item.selectFirst("a.result__a") ?: return@mapNotNull null
                val href = link.attr("href").trim()
                val title = link.text().trim()
                if (!href.startsWith("http") || title.isBlank()) return@mapNotNull null
                CasperSearchResult(title, href, item.selectFirst(".result__snippet")?.text()?.trim().orEmpty())
            }.distinctBy { it.url }.take(20)
        }
    }

    fun savedSearches(): List<Pair<String, List<CasperSearchResult>>> {
        if (!historyFile.exists()) return emptyList()
        return try {
            val array = JSONArray(historyFile.readText())
            (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                val results = item.optJSONArray("results") ?: JSONArray()
                val parsed = (0 until results.length()).map { i ->
                    val r = results.getJSONObject(i)
                    CasperSearchResult(r.optString("title"), r.optString("url"), r.optString("snippet"))
                }
                item.optString("query") to parsed
            }
        } catch (_: Exception) { emptyList() }
    }

    private fun saveHistory(query: String, results: List<CasperSearchResult>) {
        val previous = savedSearches().filterNot { it.first.equals(query, true) }.take(19)
        val array = JSONArray()
        (listOf(query to results) + previous).forEach { (q, entries) ->
            val resultArray = JSONArray()
            entries.forEach { result ->
                resultArray.put(JSONObject()
                    .put("title", result.title)
                    .put("url", result.url)
                    .put("snippet", result.snippet))
            }
            array.put(JSONObject().put("query", q).put("results", resultArray))
        }
        historyFile.writeText(array.toString())
    }
}
