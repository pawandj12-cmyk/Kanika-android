package com.kanika.ai.presentation.scanner

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.kanika.ai.AppContainer
import com.kanika.ai.domain.model.AppSettings
import com.kanika.ai.domain.model.StockSymbol
import com.kanika.ai.domain.model.Timeframe
import com.kanika.ai.domain.model.TrendBias
import com.kanika.ai.presentation.components.KanikaCard
import com.kanika.ai.presentation.theme.LocalKanikaTheme
import com.kanika.ai.scanner.QrAndDocumentScanner
import com.kanika.ai.scanner.ScannerFilter
import com.kanika.ai.scanner.ScannerResultItem
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    container: AppContainer,
    onOpenStock: (StockSymbol) -> Unit
) {
    val palette = LocalKanikaTheme.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val settings by container.settingsStore.settingsFlow.collectAsState(initial = AppSettings())

    var biasFilter by remember { mutableStateOf<TrendBias?>(null) }
    var requireVolumeSurge by remember { mutableStateOf(false) }
    var requireEmaCross by remember { mutableStateOf(false) }
    var requireAboveVwap by remember { mutableStateOf(false) }
    var isScanningStocks by remember { mutableStateOf(false) }
    var scanResults by remember { mutableStateOf<List<ScannerResultItem>>(emptyList()) }

    var qrResultText by remember { mutableStateOf<String?>(null) }
    var docScanStatus by remember { mutableStateOf<String?>(null) }
    var cameraMode by remember { mutableStateOf("QR") }

    val cameraPreviewLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap == null) return@rememberLauncherForActivityResult
        if (cameraMode == "QR") {
            QrAndDocumentScanner.scanQrAndBarcodes(
                bitmap = bitmap,
                onResult = { values ->
                    qrResultText = if (values.isEmpty()) {
                        "No QR code or barcode detected in image."
                    } else {
                        values.joinToString("\n")
                    }
                },
                onError = { err -> qrResultText = "QR Error: $err" }
            )
        } else {
            val saved = QrAndDocumentScanner.saveBitmapAsPdf(context, bitmap)
            docScanStatus = saved.fold(
                onSuccess = { f -> "Saved scanned PDF: ${f.name} (${f.length() / 1024} KB)" },
                onFailure = { err -> "Document scan failed: ${err.message}" }
            )
        }
    }

    val camPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) cameraPreviewLauncher.launch(null)
    }

    val launchCamera: (String) -> Unit = { mode ->
        cameraMode = mode
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) cameraPreviewLauncher.launch(null)
        else camPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.surfaceDark),
                title = {
                    Column {
                        Text("Stock, QR & Document Scanner", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Configurable Filters • Camera QR • PDF Doc Scan", fontSize = 11.sp, color = palette.primaryAccent)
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
            // QR & Document Scanner Card
            item {
                KanikaCard(highlightColor = palette.primaryAccent.copy(alpha = 0.45f)) {
                    Text("Camera QR / Barcode & Document Scanner", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { launchCamera("QR") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Scan QR", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { launchCamera("DOC") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.DocumentScanner, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Scan PDF Doc", fontSize = 12.sp)
                        }
                    }
                    qrResultText?.let { res ->
                        Spacer(Modifier.height(8.dp))
                        Text("QR/Barcode Result: $res", fontSize = 12.sp, color = palette.bullishGreen)
                        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(res)) }) {
                            Text("Copy QR Text", fontSize = 11.sp)
                        }
                    }
                    docScanStatus?.let { st ->
                        Spacer(Modifier.height(6.dp))
                        Text(st, fontSize = 12.sp, color = palette.primaryAccent)
                    }
                }
            }

            // Stock Scanner Filters Card
            item {
                KanikaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Radar, contentDescription = null, tint = palette.primaryAccent)
                        Spacer(Modifier.width(8.dp))
                        Text("NSE / BSE Stock Scanner", fontWeight = FontWeight.Bold, color = palette.primaryAccent)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = biasFilter == null,
                            onClick = { biasFilter = null },
                            label = { Text("All Trends", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = biasFilter == TrendBias.BULLISH,
                            onClick = { biasFilter = TrendBias.BULLISH },
                            label = { Text("Bullish", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = biasFilter == TrendBias.BEARISH,
                            onClick = { biasFilter = TrendBias.BEARISH },
                            label = { Text("Bearish", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = requireVolumeSurge,
                            onClick = { requireVolumeSurge = !requireVolumeSurge },
                            label = { Text("Vol >= 1.2x", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = requireEmaCross,
                            onClick = { requireEmaCross = !requireEmaCross },
                            label = { Text("EMA 9 > 20", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = requireAboveVwap,
                            onClick = { requireAboveVwap = !requireAboveVwap },
                            label = { Text("Above VWAP", fontSize = 11.sp) }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                isScanningStocks = true
                                val filter = ScannerFilter(
                                    biasFilter = biasFilter,
                                    minVolumeRatio = if (requireVolumeSurge) 1.2 else 0.0,
                                    requireEma9Above20 = requireEmaCross,
                                    requireAboveVwap = requireAboveVwap
                                )
                                scanResults = container.stockScannerEngine.scan(filter, Timeframe.M15, settings)
                                isScanningStocks = false
                            }
                        },
                        enabled = !isScanningStocks,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isScanningStocks) "Scanning Indian Stocks..." else "Run Stock Scanner")
                    }
                }
            }

            if (isScanningStocks) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(color = palette.primaryAccent)
                    }
                }
            }

            items(scanResults) { item ->
                val biasColor = when (item.bias) {
                    TrendBias.BULLISH -> palette.bullishGreen
                    TrendBias.BEARISH -> palette.bearishRed
                    TrendBias.NEUTRAL -> palette.amberWarn
                }
                KanikaCard(
                    highlightColor = biasColor.copy(alpha = 0.45f),
                    modifier = Modifier.clickable { onOpenStock(item.symbol) }
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(item.symbol.nseSymbol, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                "₹${"%.2f".format(item.price)} • ${if (item.isDemo) "DEMO" else "LIVE"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${item.bias.label} (${item.trendStrength}%)", color = biasColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                "RSI: ${item.rsi14?.let { "%.1f".format(it) } ?: "N/A"} | Vol: ${item.volumeRatio?.let { "%.2fx".format(it) } ?: "N/A"}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}
