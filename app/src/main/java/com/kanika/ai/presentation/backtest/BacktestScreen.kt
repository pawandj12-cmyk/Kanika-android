package com.kanika.ai.presentation.backtest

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import com.kanika.ai.domain.model.BacktestConfig
import com.kanika.ai.presentation.components.KanikaCard
import com.kanika.ai.presentation.theme.LocalKanikaTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BacktestScreen(viewModel: BacktestViewModel) {
    val palette = LocalKanikaTheme.current
    val csvInput by viewModel.csvInput.collectAsState()
    val result by viewModel.result.collectAsState()
    val status by viewModel.status.collectAsState()

    var fastEma by remember { mutableStateOf("9") }
    var slowEma by remember { mutableStateOf("20") }
    var slPct by remember { mutableStateOf("1.5") }
    var tgtPct by remember { mutableStateOf("3.0") }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.surfaceDark),
                title = {
                    Column {
                        Text("Strategy Backtester", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Causal Bar-by-Bar Simulation", fontSize = 11.sp, color = palette.primaryAccent)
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
            item {
                KanikaCard {
                    Text("Strategy Parameters (EMA Crossover + RSI)", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = fastEma,
                            onValueChange = { fastEma = it },
                            label = { Text("Fast EMA") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = slowEma,
                            onValueChange = { slowEma = it },
                            label = { Text("Slow EMA") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = slPct,
                            onValueChange = { slPct = it },
                            label = { Text("SL %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = tgtPct,
                            onValueChange = { tgtPct = it },
                            label = { Text("Tgt %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = csvInput,
                        onValueChange = { viewModel.updateCsv(it) },
                        label = { Text("Historical Candles CSV (timestamp,open,high,low,close,volume)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.loadSampleHistoricalCsv() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Load Demo CSV")
                        }
                        Button(
                            onClick = {
                                viewModel.runBacktest(
                                    BacktestConfig(
                                        symbol = "BACKTEST",
                                        fastEma = fastEma.toIntOrNull() ?: 9,
                                        slowEma = slowEma.toIntOrNull() ?: 20,
                                        stopLossPercent = slPct.toDoubleOrNull() ?: 1.5,
                                        targetPercent = tgtPct.toDoubleOrNull() ?: 3.0
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Run Backtest")
                        }
                    }
                    status?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(it, fontSize = 12.sp, color = palette.amberWarn)
                    }
                }
            }

            result?.let { res ->
                item {
                    KanikaCard(highlightColor = palette.primaryAccent.copy(alpha = 0.5f)) {
                        Text("Performance Report", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                        Spacer(Modifier.height(6.dp))
                        val pnlCol = if (res.netProfit >= 0) palette.bullishGreen else palette.bearishRed
                        Text("Net Profit: ₹${"%.2f".format(res.netProfit)} | Final Capital: ₹${"%.2f".format(res.finalCapital)}", color = pnlCol, fontWeight = FontWeight.Bold)
                        Text("Total Trades: ${res.totalTrades} (Wins: ${res.winningTrades}, Losses: ${res.losingTrades})")
                        Text("Win Rate: ${"%.1f".format(res.winRatePercent)}% | Profit Factor: ${"%.2f".format(res.profitFactor)}")
                        Text("Max Drawdown: ${"%.2f".format(res.maxDrawdownPercent)}%", color = palette.amberWarn)
                    }
                }
                items(res.trades.take(15)) { t ->
                    val col = if (t.netPnl >= 0) palette.bullishGreen else palette.bearishRed
                    KanikaCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${t.exitReason} • Entry ₹${"%.2f".format(t.entryPrice)} → ₹${"%.2f".format(t.exitPrice)}", fontSize = 12.sp)
                            Text("₹${"%.2f".format(t.netPnl)}", color = col, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
