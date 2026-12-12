package com.kanika.ai.presentation.trading

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kanika.ai.presentation.components.KanikaCard
import com.kanika.ai.presentation.theme.LocalKanikaTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaperAndRiskScreen(viewModel: TradingViewModel) {
    val palette = LocalKanikaTheme.current
    val settings by viewModel.settings.collectAsState()
    val stats by viewModel.portfolioStats.collectAsState()
    val openPositions by viewModel.openPositions.collectAsState()
    val tradeHistory by viewModel.tradeHistory.collectAsState()
    val riskPreview by viewModel.riskPreview.collectAsState()
    val statusMsg by viewModel.statusMessage.collectAsState()
    val journal by viewModel.journalEntries.collectAsState()

    var symbol by remember { mutableStateOf("RELIANCE") }
    var entryText by remember { mutableStateOf("2950") }
    var slText by remember { mutableStateOf("2910") }
    var targetText by remember { mutableStateOf("3030") }
    var qtyText by remember { mutableStateOf("25") }
    var journalNote by remember { mutableStateOf("") }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMsg) {
        statusMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        containerColor = palette.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.surfaceDark),
                title = {
                    Column {
                        Text("Paper Trading & Risk", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Virtual Capital Only • No Real Orders", fontSize = 11.sp, color = palette.amberWarn)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Portfolio Summary
            item {
                KanikaCard(highlightColor = palette.primaryAccent.copy(alpha = 0.5f)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Virtual Capital", fontSize = 12.sp, color = palette.textSecondary)
                            Text("₹${"%.2f".format(stats.virtualCapital)}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        }
                        Column {
                            Text("Realized P&L", fontSize = 12.sp, color = palette.textSecondary)
                            val pnlCol = if (stats.realizedPnl >= 0) palette.bullishGreen else palette.bearishRed
                            Text("₹${"%.2f".format(stats.realizedPnl)}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = pnlCol)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Trades: ${stats.totalTrades} • Win Rate: ${"%.1f".format(stats.winRatePercent)}% • Max DD: ${"%.2f".format(stats.maxDrawdownPercent)}%",
                        fontSize = 12.sp,
                        color = palette.textSecondary
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { viewModel.resetPaperAccount() }) {
                        Text("Reset Paper Account")
                    }
                }
            }

            // Risk Calculator & Order Ticket
            item {
                KanikaCard {
                    Text(
                        "Position Sizing & Paper Order (Risk ${settings.riskConfig.riskPerTradePercent}%)",
                        fontWeight = FontWeight.Bold,
                        color = palette.primaryAccent
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = symbol,
                        onValueChange = { symbol = it },
                        label = { Text("NSE/BSE Symbol") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = entryText,
                            onValueChange = { entryText = it },
                            label = { Text("Entry") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = slText,
                            onValueChange = { slText = it },
                            label = { Text("Stop Loss") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = targetText,
                            onValueChange = { targetText = it },
                            label = { Text("Target") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("Quantity") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Button(
                            onClick = {
                                val e = entryText.toDoubleOrNull() ?: 0.0
                                val sl = slText.toDoubleOrNull() ?: 0.0
                                val tgt = targetText.toDoubleOrNull() ?: 0.0
                                viewModel.calculateRisk(e, sl, tgt)
                            },
                            modifier = Modifier.padding(top = 6.dp)
                        ) {
                            Text("Calc Risk")
                        }
                    }

                    riskPreview?.let { r ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Recommended Qty: ${r.recommendedQty} | Risk Amt: ₹${"%.2f".format(r.riskAmount)} | R:R = 1:${"%.2f".format(r.riskRewardRatio)}",
                            fontSize = 12.sp,
                            color = palette.primaryAccent
                        )
                        r.warnings.forEach { w ->
                            Text("Warning: $w", fontSize = 11.sp, color = palette.amberWarn)
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                viewModel.placePaperOrder(
                                    symbol, "BUY",
                                    qtyText.toIntOrNull() ?: 0,
                                    entryText.toDoubleOrNull() ?: 0.0,
                                    slText.toDoubleOrNull() ?: 0.0,
                                    targetText.toDoubleOrNull() ?: 0.0
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.bullishGreen),
                            modifier = Modifier.weight(1f)
                        ) { Text("Paper BUY") }

                        Button(
                            onClick = {
                                viewModel.placePaperOrder(
                                    symbol, "SELL",
                                    qtyText.toIntOrNull() ?: 0,
                                    entryText.toDoubleOrNull() ?: 0.0,
                                    slText.toDoubleOrNull() ?: 0.0,
                                    targetText.toDoubleOrNull() ?: 0.0
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = palette.bearishRed),
                            modifier = Modifier.weight(1f)
                        ) { Text("Paper SELL") }
                    }
                }
            }

            // Open Positions
            if (openPositions.isNotEmpty()) {
                item {
                    Text("Open Paper Positions (${openPositions.size})", fontWeight = FontWeight.Bold)
                }
                items(openPositions, key = { it.id }) { pos ->
                    KanikaCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("${pos.side} ${pos.symbol} x${pos.quantity}", fontWeight = FontWeight.Bold)
                                Text(
                                    "Entry: ₹${pos.entryPrice} | SL: ₹${pos.stopLoss} | Tgt: ₹${pos.targetPrice}",
                                    fontSize = 12.sp,
                                    color = palette.textSecondary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { viewModel.closePaperPosition(pos, pos.targetPrice) }) {
                                    Text("Exit Tgt", fontSize = 11.sp)
                                }
                                OutlinedButton(onClick = { viewModel.closePaperPosition(pos, pos.stopLoss) }) {
                                    Text("Exit SL", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }

            // Trade Journal
            item {
                KanikaCard {
                    Text("Trade Journal", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = journalNote,
                        onValueChange = { journalNote = it },
                        label = { Text("Setup / Discipline Note") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = {
                            viewModel.addJournalNote(
                                symbol, "PLANNED", journalNote,
                                entryText.toDoubleOrNull() ?: 0.0,
                                slText.toDoubleOrNull() ?: 0.0,
                                targetText.toDoubleOrNull() ?: 0.0
                            )
                            journalNote = ""
                        }
                    ) { Text("Save Journal Entry") }
                }
            }

            items(journal.take(5)) { j ->
                KanikaCard {
                    Text("${j.symbol} (${j.bias}) • Risk ${j.riskPercent}%", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Text(j.setupNotes, fontSize = 12.sp, color = palette.textSecondary)
                }
            }

            // Trade History
            if (tradeHistory.isNotEmpty()) {
                item { Text("Closed Paper Trades", fontWeight = FontWeight.Bold) }
                items(tradeHistory.take(10), key = { it.id }) { t ->
                    val col = if (t.netPnl >= 0) palette.bullishGreen else palette.bearishRed
                    KanikaCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${t.side} ${t.symbol} x${t.quantity}", fontWeight = FontWeight.SemiBold)
                            Text("₹${"%.2f".format(t.netPnl)}", color = col, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            "Entry ₹${t.entryPrice} → Exit ₹${t.exitPrice} (Charges: ₹${"%.2f".format(t.brokerageAndCharges)})",
                            fontSize = 11.sp,
                            color = palette.textSecondary
                        )
                    }
                }
            }
        }
    }
}
