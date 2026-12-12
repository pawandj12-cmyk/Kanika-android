package com.kanika.ai.market

import com.kanika.ai.domain.model.NewsSentiment
import com.kanika.ai.domain.model.TrendBias
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class NewsAndFundamentalRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) {
    private val rssFeeds = listOf(
        "Economic Times Markets" to "https://economictimes.indiatimes.com/markets/rssfeeds/1977021501.cms",
        "Livemint Markets" to "https://www.livemint.com/rss/markets"
    )

    private val bullishWords = listOf("rally", "surge", "gain", "profit", "beat", "upgrade", "bullish", "high", "growth")
    private val bearishWords = listOf("fall", "drop", "loss", "miss", "downgrade", "bearish", "slump", "cut", "crash")

    suspend fun fetchLiveMarketNews(symbolFilter: String? = null, limit: Int = 8): List<NewsSentiment> =
        withContext(Dispatchers.IO) {
            val collected = mutableListOf<NewsSentiment>()
            for ((sourceName, url) in rssFeeds) {
                runCatching {
                    val req = Request.Builder().url(url).get().build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use
                        val xml = resp.body?.string().orEmpty()
                        collected += parseRssItems(xml, sourceName)
                    }
                }
            }
            val deduped = collected.distinctBy { it.headline.lowercase().take(60) }
            val filtered = if (!symbolFilter.isNullOrBlank()) {
                val key = symbolFilter.lowercase()
                val matches = deduped.filter { it.headline.lowercase().contains(key) }
                matches.ifEmpty { deduped }
            } else {
                deduped
            }
            filtered.take(limit)
        }

    private fun parseRssItems(xml: String, sourceName: String): List<NewsSentiment> {
        val itemRegex = Regex("""<item>(.*?)</item>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val titleRegex = Regex("""<title>(?:<!\[CDATA\[)?(.*?)(?:\]\]>)?</title>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val pubDateRegex = Regex("""<pubDate>(.*?)</pubDate>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

        return itemRegex.findAll(xml).take(10).mapNotNull { match ->
            val block = match.groupValues[1]
            val title = titleRegex.find(block)?.groupValues?.getOrNull(1)?.trim()?.replace(Regex("\\s+"), " ")
                ?: return@mapNotNull null
            if (title.isBlank()) return@mapNotNull null
            val pub = pubDateRegex.find(block)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val sentiment = classifySentiment(title)
            val src = if (pub.isNotBlank()) "$sourceName • $pub" else sourceName
            NewsSentiment(headline = title, sentiment = sentiment, source = src)
        }.toList()
    }

    private fun classifySentiment(text: String): TrendBias {
        val lower = text.lowercase()
        val bull = bullishWords.count { lower.contains(it) }
        val bear = bearishWords.count { lower.contains(it) }
        return when {
            bull > bear -> TrendBias.BULLISH
            bear > bull -> TrendBias.BEARISH
            else -> TrendBias.NEUTRAL
        }
    }
}
