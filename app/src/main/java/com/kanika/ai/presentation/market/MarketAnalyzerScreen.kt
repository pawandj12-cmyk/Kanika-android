package com.kanika.ai.presentation.market

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kanika.ai.domain.model.AiAdapterVerdict
import com.kanika.ai.domain.model.AlertCondition
import com.kanika.ai.domain.model.FinalTradeAction
import com.kanika.ai.domain.model.Timeframe
import com.kanika.ai.domain.model.TrendBias
import com.kanika.ai.presentation.components.CandlestickAndVolumeChart
import com.kanika.ai.presentation.components.DemoModeBanner
import com.kanika.ai.presentation.components.KanikaCard
import com.kanika.ai.presentation.components.StatusPill
import com.kanika.ai.presentation.theme.LocalKanikaTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketAnalyzerScreen(viewModel: MarketViewModel) {
    val palette = LocalKanikaTheme.current
    val indexQuotes by viewModel.indexQuotes.collectAsState()
    val watchlist by viewModel.watchlist.collectAsState()
    val alerts by viewModel.alerts.collectAsState()
    val selectedSymbol by viewModel.selectedSymbol.collectAsState()
    val selectedTf by viewModel.selectedTimeframe.collectAsState()
    val snapshot by viewModel.snapshot.collectAsState()
    val marketStatus by viewModel.marketStatus.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val multiAiReport by viewModel.multiAiReport.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isAnalyzing by viewModel.isAnalyzingMultiAi.collectAsState()
    val quantSummary by viewModel.quantSummary.collectAsState()
    val isAnalyzingQuant by viewModel.isAnalyzingQuant.collectAsState()
    val quantError by viewModel.quantError.collectAsState()
    val errorMsg by viewModel.errorMessage.collectAsState()
    val alertBanner by viewModel.triggeredAlertBanner.collectAsState()

    var alertCondition by remember { mutableStateOf(AlertCondition.PRICE_ABOVE) }
    var alertThresholdText by remember { mutableStateOf("") }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.surfaceDark),
                title = {
                    Column {
                        Text("Stock Analyzer Pro", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(marketStatus.label, fontSize = 11.sp, color = palette.primaryAccent)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.toggleWatchlist(selectedSymbol) }) {
                        val inWatch = watchlist.any { it.nseSymbol == selectedSymbol.nseSymbol }
                        Icon(
                            imageVector = if (inWatch) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = "Watchlist",
                            tint = palette.primaryAccent
                        )
                    }
                    IconButton(onClick = { viewModel.refreshAll() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = palette.textPrimary)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(Modifier.height(2.dp)) }

            alertBanner?.let { banner ->
                item {
                    KanikaCard(highlightColor = palette.bullishGreen) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                banner,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.bullishGreen,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.dismissAlertBanner() }) {
                                Text("Dismiss", color = palette.primaryAccent)
                            }
                        }
                    }
                }
            }

            if (snapshot?.quote?.isDemo != false) {
                item {
                    DemoModeBanner(snapshot?.quote?.source ?: "Simulated Indian Market Engine")
                }
            }

            // Search Stocks
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.updateSearchQuery(it) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search NSE / BSE (e.g. RELIANCE, NIFTY, 500325)") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.primaryAccent) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.primaryAccent,
                        unfocusedBorderColor = palette.cardBorder
                    )
                )
                if (searchResults.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.cardDark)
                            .border(1.dp, palette.cardBorder, RoundedCornerShape(12.dp))
                    ) {
                        searchResults.take(6).forEach { sym ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.selectSymbol(sym)
                                        viewModel.updateSearchQuery("")
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(sym.displayName, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text("${sym.exchange.code}:${sym.nseSymbol}", fontSize = 12.sp, color = palette.primaryAccent)
                            }
                        }
                    }
                }
            }

            // Indices Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    indexQuotes.forEach { q ->
                        val up = q.change >= 0
                        val col = if (up) palette.bullishGreen else palette.bearishRed
                        Column(
                            modifier = Modifier
                                .width(156.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.cardDark)
                                .border(
                                    1.dp,
                                    if (q.symbol.nseSymbol == selectedSymbol.nseSymbol) palette.primaryAccent else palette.cardBorder,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable { viewModel.selectSymbol(q.symbol) }
                                .padding(12.dp)
                        ) {
                            Text(q.symbol.displayName, fontSize = 12.sp, color = palette.textSecondary)
                            Text("₹${"%.2f".format(q.currentPrice)}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "${if (up) "+" else ""}${"%.2f".format(q.change)} (${"%.2f".format(q.changePercent)}%)",
                                fontSize = 11.sp,
                                color = col
                            )
                        }
                    }
                }
            }

            // Watchlist Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    watchlist.forEach { sym ->
                        FilterChip(
                            selected = sym.nseSymbol == selectedSymbol.nseSymbol,
                            onClick = { viewModel.selectSymbol(sym) },
                            label = { Text(sym.nseSymbol, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = palette.primaryAccent.copy(alpha = 0.2f),
                                selectedLabelColor = palette.primaryAccent
                            )
                        )
                    }
                }
            }

            if (errorMsg != null) {
                item {
                    KanikaCard(highlightColor = palette.bearishRed) {
                        Text("Market Data Error", color = palette.bearishRed, fontWeight = FontWeight.Bold)
                        Text(errorMsg.orEmpty(), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (isLoading) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(color = palette.primaryAccent)
                    }
                }
            }

            snapshot?.let { snap ->
                item {
                    val q = snap.quote
                    val up = q.change >= 0
                    val changeColor = if (up) palette.bullishGreen else palette.bearishRed
                    KanikaCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(q.symbol.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${q.symbol.exchange.code}: ${q.symbol.nseSymbol} • BSE: ${q.symbol.bseCode}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            StatusPill(
                                label = q.freshness.label,
                                dotColor = if (q.isDemo) palette.amberWarn else palette.bullishGreen
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("₹${"%.2f".format(q.currentPrice)}", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "${if (up) "+" else ""}${"%.2f".format(q.change)} (${"%.2f".format(q.changePercent)}%)",
                                color = changeColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "O: ${"%.2f".format(q.open)}  H: ${"%.2f".format(q.high)}  L: ${"%.2f".format(q.low)}  Vol: ${q.volume}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Timeframe.entries.forEach { tf ->
                                FilterChip(
                                    selected = tf == selectedTf,
                                    onClick = { viewModel.selectTimeframe(tf) },
                                    label = { Text(tf.label, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = palette.secondaryAccent.copy(alpha = 0.25f),
                                        selectedLabelColor = palette.primaryAccent
                                    )
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        CandlestickAndVolumeChart(candles = snap.candles)
                    }
                }

                // Live Data Engine: F&O, News & Fundamental Context
                item {
                    KanikaCard {
                        Text("LIVE DATA & ANALYSIS CONTEXT", style = MaterialTheme.typography.titleMedium, color = palette.primaryAccent)
                        Spacer(Modifier.height(6.dp))
                        snap.fno?.let { fno ->
                            IndicatorRow(
                                "F&O PCR", fno.pcr?.let { "%.2f".format(it) } ?: "N/A",
                                "Max Pain / IV", "${fno.maxPain?.let { "₹%.0f".format(it) } ?: "N/A"} / ${fno.ivPercent?.let { "%.1f%%".format(it) } ?: "N/A"}"
                            )
                            Text("Call OI: ${fno.callOiChange}  |  Put OI: ${fno.putOiChange}", fontSize = 11.sp, color = palette.textSecondary)
                        }
                        snap.fundamental?.let { fund ->
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Fundamental: P/E ${fund.peRatio?.let { "%.1f".format(it) } ?: "N/A"} • ${fund.marketCapLabel} • Sector: ${fund.sectorTrend}",
                                fontSize = 11.sp,
                                color = palette.textSecondary
                            )
                        }
                        snap.news.forEach { itemNews ->
                            Spacer(Modifier.height(4.dp))
                            Text("News [${itemNews.sentiment.label}]: ${itemNews.headline}", fontSize = 11.sp, color = palette.amberWarn)
                        }
                    }
                }

                // Technical Indicators Card
                item {
                    val ind = snap.indicators
                    KanikaCard {
                        Text("Cross-Check Technical Indicators", style = MaterialTheme.typography.titleMedium, color = palette.primaryAccent)
                        Spacer(Modifier.height(8.dp))
                        IndicatorRow("RSI (14)", ind.rsi14?.let { "%.2f".format(it) } ?: "N/A",
                            "MACD Hist", ind.macd?.let { "%.2f".format(it.histogram) } ?: "N/A")
                        IndicatorRow("EMA 9 / 20", "${fmt(ind.ema9)} / ${fmt(ind.ema20)}",
                            "EMA 50 / 200", "${fmt(ind.ema50)} / ${fmt(ind.ema200)}")
                        IndicatorRow("SMA 20 / 50", "${fmt(ind.sma20)} / ${fmt(ind.sma50)}",
                            "VWAP", fmt(ind.vwap))
                        IndicatorRow("Bollinger U/L",
                            ind.bollinger?.let { "${"%.1f".format(it.upper)} / ${"%.1f".format(it.lower)}" } ?: "N/A",
                            "ATR (14)", fmt(ind.atr14))
                        IndicatorRow("Volume Ratio", ind.volumeRatio?.let { "${"%.2f".format(it)}x" } ?: "N/A",
                            "Trend Strength", "${ind.trendBias.label} (${ind.trendStrength}%)")

                        if (ind.supportLevels.isNotEmpty() || ind.resistanceLevels.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Support: ${ind.supportLevels.joinToString { "%.1f".format(it) }.ifEmpty { "-" }} | " +
                                    "Resistance: ${ind.resistanceLevels.joinToString { "%.1f".format(it) }.ifEmpty { "-" }}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (ind.detectedPatterns.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Patterns: ${ind.detectedPatterns.joinToString()}",
                                fontSize = 12.sp,
                                color = palette.amberWarn
                            )
                        }
                    }
                }

                // Strict 1:2 Risk-Reward Trade Setup Card
                item {
                    val setup = snap.tradeSetup
                    val biasColor = when (setup.bias) {
                        TrendBias.BULLISH -> palette.bullishGreen
                        TrendBias.BEARISH -> palette.bearishRed
                        TrendBias.NEUTRAL -> palette.amberWarn
                    }
                    KanikaCard(highlightColor = biasColor.copy(alpha = 0.55f)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Trade Setup (Strict 1:2 R:R)", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (setup.bias == TrendBias.NEUTRAL) "NO-TRADE / WAIT" else setup.bias.label,
                                color = biasColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        if (setup.isDataReliable && setup.bias != TrendBias.NEUTRAL) {
                            Text(
                                "Buying / Entry Price: ₹${"%.2f".format(setup.buyingPrice)} " +
                                    "(Zone: ₹${"%.2f".format(setup.entryZoneLow)} – ₹${"%.2f".format(setup.entryZoneHigh)})",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Stop Loss: ₹${"%.2f".format(setup.stopLoss)} " +
                                    "(${"%.2f".format(setup.stopLossPoints)} pts / ${"%.2f".format(setup.stopLossPercent)}%)",
                                fontSize = 13.sp,
                                color = palette.bearishRed,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Target (1:2): ₹${"%.2f".format(setup.target2)} " +
                                    "(${"%.2f".format(setup.targetPoints)} pts / ${"%.2f".format(setup.targetPercent)}%)",
                                fontSize = 13.sp,
                                color = palette.bullishGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Target 1 (1:1): ₹${"%.2f".format(setup.target1)}  |  Risk:Reward = 1 : ${"%.2f".format(setup.riskRewardRatio)}",
                                fontSize = 12.sp,
                                color = palette.primaryAccent
                            )
                        }
                        if (setup.confirmations.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Verification: ${setup.confirmations.joinToString(" • ")}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Rule: ${setup.invalidationCondition}", style = MaterialTheme.typography.bodySmall)
                        Text(setup.reliabilityNote, fontSize = 11.sp, color = palette.amberWarn)
                    }
                }

                // Python Quantitative Backend Engine (Real Computation)
                item {
                    KanikaCard(highlightColor = palette.primaryAccent.copy(alpha = 0.55f)) {
                        Text("Python Quantitative Engine (Backend API)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Annualized Volatility, Market Regime, Return Z-Score, Calibrated Probability & Autocorrelation.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { viewModel.runPythonQuantAnalysis() },
                            enabled = !isAnalyzingQuant && snapshot != null,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isAnalyzingQuant) "Computing Quant Metrics..." else "Run Python Quant Analysis")
                        }
                        quantError?.let { err ->
                            Spacer(Modifier.height(6.dp))
                            Text(err, fontSize = 11.sp, color = palette.bearishRed)
                        }
                        quantSummary?.let { q ->
                            Spacer(Modifier.height(8.dp))
                            Text("• Market Regime: ${q.marketRegime}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.primaryAccent)
                            Text("• Annualized Volatility: ${"%.2f".format(q.volatilityAnnualized)}%", fontSize = 12.sp)
                            Text("• Return Z-Score: ${"%.2f".format(q.returnZScore)}", fontSize = 12.sp)
                            Text("• Calibrated Probability: ${"%.1f".format(q.calibratedProbabilityPercent)}%", fontSize = 12.sp, color = palette.bullishGreen)
                            Text("• Autocorrelation (Lag-1): ${"%.3f".format(q.correlationAutolag1)}", fontSize = 12.sp)
                        }
                    }
                }

                // Multi-AI Consensus Engine + Final Trade Report
                item {
                    KanikaCard(highlightColor = palette.glowAccent.copy(alpha = 0.55f)) {
                        Text("3-AI Consensus Engine (ChatGPT • Gemini • Qwen)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "तीनों AI रिपोर्ट की तुलना, विरोधाभास की जाँच और Final Trade Report (BUY / SELL / WAIT)।",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { viewModel.runMultiAiConsensus() },
                            enabled = !isAnalyzing,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.secondaryAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Psychology, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (isAnalyzing) "Running ChatGPT + Gemini + Qwen..." else "Run Consensus Engine")
                        }

                        multiAiReport?.let { report ->
                            Spacer(Modifier.height(12.dp))
                            val fr = report.finalReport
                            val actionColor = when (fr.action) {
                                FinalTradeAction.BUY -> palette.bullishGreen
                                FinalTradeAction.SELL -> palette.bearishRed
                                FinalTradeAction.WAIT -> palette.amberWarn
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.surfaceDark)
                                    .border(1.dp, actionColor, RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("FINAL TRADE REPORT", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = palette.primaryAccent)
                                    Text(fr.action.label, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = actionColor)
                                }
                                Spacer(Modifier.height(6.dp))
                                if (fr.action != FinalTradeAction.WAIT) {
                                    Text("Entry: ₹${"%.2f".format(fr.entryPrice)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Target (1:2): ₹${"%.2f".format(fr.targetPrice)} (+${"%.2f".format(fr.targetPoints)} pts)", fontSize = 13.sp, color = palette.bullishGreen)
                                    Text("Stop Loss: ₹${"%.2f".format(fr.stopLossPrice)} (-${"%.2f".format(fr.stopLossPoints)} pts)", fontSize = 13.sp, color = palette.bearishRed)
                                }
                                Text("Probability: ${fr.probabilityPercent}%", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                                Text("Risk: ${fr.riskSummary}", fontSize = 12.sp)
                                Spacer(Modifier.height(4.dp))
                                Text(fr.consensusSummary, fontSize = 12.sp, color = palette.textSecondary)
                                if (fr.contradictions.isNotEmpty()) {
                                    Spacer(Modifier.height(4.dp))
                                    fr.contradictions.forEach { c ->
                                        Text("• विरोधाभास / Risk: $c", fontSize = 11.sp, color = palette.amberWarn)
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            AdapterCard(report.adapter1)
                            Spacer(Modifier.height(6.dp))
                            AdapterCard(report.adapter2)
                            Spacer(Modifier.height(6.dp))
                            AdapterCard(report.adapter3)
                        }
                    }
                }

                // Smart Price & RSI Alerts Card
                item {
                    KanikaCard(highlightColor = palette.primaryAccent.copy(alpha = 0.45f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = palette.primaryAccent)
                            Spacer(Modifier.width(8.dp))
                            Text("Smart Price & RSI Alerts (${selectedSymbol.nseSymbol})", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AlertCondition.entries.forEach { cond ->
                                FilterChip(
                                    selected = alertCondition == cond,
                                    onClick = { alertCondition = cond },
                                    label = { Text(cond.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = alertThresholdText,
                                onValueChange = { alertThresholdText = it },
                                label = {
                                    Text(
                                        if (alertCondition.name.startsWith("RSI")) "RSI Value (e.g. 70 or 30)"
                                        else "Target Price ₹"
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            Button(
                                onClick = {
                                    val valNum = alertThresholdText.toDoubleOrNull()
                                    if (valNum != null) {
                                        viewModel.addAlert(alertCondition, valNum)
                                        alertThresholdText = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
                            ) {
                                Text("Add", color = palette.background, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (alerts.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            alerts.forEach { alert ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val status = if (alert.isActive) "ACTIVE" else "TRIGGERED"
                                    Text(
                                        "${alert.symbol} • ${alert.condition} @ ${"%.2f".format(alert.threshold)} [$status]",
                                        fontSize = 12.sp,
                                        color = if (alert.isActive) palette.textPrimary else palette.textSecondary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { viewModel.deleteAlert(alert.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Alert", tint = palette.bearishRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun IndicatorRow(l1: String, v1: String, l2: String, v2: String) {
 val palette = LocalKanikaTheme.current


   Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text(l1, fontSize = 11.sp, color = palette.textSecondary)
            Text(v1, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.weight(1f)) {
            Text(l2, fontSize = 11.sp, color = palette.textSecondary)
            Text(v2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun AdapterCard(verdict: AiAdapterVerdict) {
    val palette = LocalKanikaTheme.current



Column(





        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(palette.surfaceDark)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(verdict.adapterName, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.primaryAccent)
            Text(
                "${verdict.bias.label} (${verdict.confidence}%)" + if (verdict.usedFallbackLocal) " • Local" else "",
                fontSize = 11.sp,
                color = palette.textSecondary
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(verdict.opinionSummary, fontSize = 12.sp)
    }
}

private fun fmt(v: Double?): String = v?.let { "%.2f".format(it) } ?: "N/A"
