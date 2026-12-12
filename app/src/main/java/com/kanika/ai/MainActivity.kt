package com.kanika.ai

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kanika.ai.domain.model.AppSettings
import com.kanika.ai.domain.model.KanikaThemePreset
import com.kanika.ai.navigation.NavRoute
import com.kanika.ai.presentation.backtest.BacktestScreen
import com.kanika.ai.presentation.backtest.BacktestViewModel
import com.kanika.ai.presentation.home.HomeScreen
import com.kanika.ai.presentation.home.HomeViewModel
import com.kanika.ai.presentation.market.MarketAnalyzerScreen
import com.kanika.ai.presentation.market.MarketViewModel
import com.kanika.ai.presentation.scanner.ScannerScreen
import com.kanika.ai.presentation.settings.FinancialControlScreen
import com.kanika.ai.presentation.settings.SettingsScreen
import com.kanika.ai.presentation.settings.SettingsViewModel
import com.kanika.ai.presentation.theme.LocalKanikaTheme
import com.kanika.ai.presentation.theme.KanikaTheme
import com.kanika.ai.presentation.trading.PaperAndRiskScreen
import com.kanika.ai.presentation.trading.TradingViewModel

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as KanikaApp).container
        setContent {
            val settings by container.settingsStore.settingsFlow.collectAsState(initial = AppSettings())
            var isUnlocked by remember { mutableStateOf(false) }

            KanikaTheme(preset = settings.themePreset) {
                if (settings.biometricLockEnabled && !isUnlocked) {
                    BiometricLockGate(
                        activity = this,
                        onUnlocked = { isUnlocked = true }
                    )
                } else {
                    KanikaMainScaffold(container = container)
                }
            }
        }
    }
}

@Composable
private fun BiometricLockGate(
    activity: FragmentActivity,
    onUnlocked: () -> Unit
) {
    val palette = LocalKanikaTheme.current
    var statusText by remember { mutableStateOf("Tap below to unlock KANIKA HUD") }

    val launchPrompt = {
        val manager = BiometricManager.from(activity)
        val canAuth = manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            onUnlocked()
        } else {
            val executor = ContextCompat.getMainExecutor(activity)
            val prompt = BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        super.onAuthenticationSucceeded(result)
                        onUnlocked()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        super.onAuthenticationError(errorCode, errString)
                        statusText = errString.toString()
                    }
                }
            )
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle("KANIKA Security Lock")
                .setSubtitle("Authenticate to access your trading & AI HUD")
                .setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
                .build()
            prompt.authenticate(info)
        }
    }

    LaunchedEffect(Unit) {
        launchPrompt()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(palette.cardDark)
                .border(1.dp, palette.primaryAccent.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Fingerprint,
                contentDescription = "Biometric Lock",
                tint = palette.primaryAccent,
                modifier = Modifier.size(56.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "KANIKA // LOCKED",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = palette.primaryAccent
            )
            Spacer(Modifier.height(6.dp))
            Text(statusText, fontSize = 12.sp, color = palette.textSecondary)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { launchPrompt() }) {
                Text("Unlock HUD")
            }
        }
    }
}

private data class BottomTab(val route: NavRoute, val icon: ImageVector)

@Composable
fun KanikaMainScaffold(container: AppContainer) {
    val palette = LocalKanikaTheme.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: NavRoute.Home.route

    val marketVm: MarketViewModel = viewModel(factory = MarketViewModel.Factory(container))

    val context = LocalContext.current
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMicPermission = granted
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val navigateTo: (NavRoute) -> Unit = { route ->
        if (currentRoute != route.route) {
            navController.navigate(route.route) {
                popUpTo(NavRoute.Home.route) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val tabs = listOf(
        BottomTab(NavRoute.Home, Icons.Default.AutoAwesome),
        BottomTab(NavRoute.Market, Icons.Default.CandlestickChart),
        BottomTab(NavRoute.Scanner, Icons.Default.QrCodeScanner),
        BottomTab(NavRoute.Trading, Icons.Default.AccountBalanceWallet),
        BottomTab(NavRoute.Backtest, Icons.Default.HistoryEdu),
        BottomTab(NavRoute.Settings, Icons.Default.Settings)
    )

    Scaffold(
        containerColor = palette.background,
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.background)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(palette.surfaceDark)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(28.dp))
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    tabs.forEach { tab ->
                        val selected = currentRoute == tab.route.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTo(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = tab.route.label) },
                            label = { Text(tab.route.label, fontSize = 9.sp, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = palette.primaryAccent,
                                selectedTextColor = palette.primaryAccent,
                                unselectedIconColor = palette.textSecondary,
                                unselectedTextColor = palette.textSecondary,
                                indicatorColor = palette.secondaryAccent.copy(alpha = 0.22f)
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(navController = navController, startDestination = NavRoute.Home.route) {
                composable(NavRoute.Home.route) {
                    val vm: HomeViewModel = viewModel(factory = HomeViewModel.Factory(container))
                    HomeScreen(
                        viewModel = vm,
                        hasMicPermission = hasMicPermission,
                        onRequestMicPermission = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onNavigate = navigateTo,
                        onOpenStock = { symbol ->
                            marketVm.selectSymbol(symbol)
                            navigateTo(NavRoute.Market)
                        }
                    )
                }
                // Theme 1 (Cyan Arc-Reactor): Markets & Scanner
                composable(NavRoute.Market.route) {
                    KanikaTheme(preset = KanikaThemePreset.JARVIS_CYAN) {
                        MarketAnalyzerScreen(viewModel = marketVm)
                    }
                }
                composable(NavRoute.Scanner.route) {
                    KanikaTheme(preset = KanikaThemePreset.JARVIS_CYAN) {
                        ScannerScreen(
                            container = container,
                            onOpenStock = { symbol ->
                                marketVm.selectSymbol(symbol)
                                navigateTo(NavRoute.Market)
                            }
                        )
                    }
                }
                // Theme 2 (Crimson Tactical): Paper Trading & Financial Guard
                composable(NavRoute.Trading.route) {
                    KanikaTheme(preset = KanikaThemePreset.ULTRON_CRIMSON) {
                        val vm: TradingViewModel = viewModel(factory = TradingViewModel.Factory(container))
                        PaperAndRiskScreen(viewModel = vm)
                    }
                }
                // Theme 3 (Emerald & Plasma Violet): Backtest & Settings
                composable(NavRoute.Backtest.route) {
                    KanikaTheme(preset = KanikaThemePreset.ALIEN_TECH) {
                        val vm: BacktestViewModel = viewModel(factory = BacktestViewModel.Factory(container))
                        BacktestScreen(viewModel = vm)
                    }
                }
                composable(NavRoute.Settings.route) {
                    KanikaTheme(preset = KanikaThemePreset.ALIEN_TECH) {
                        val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory(container))
                        SettingsScreen(
                            viewModel = vm,
                            onOpenFinancialControls = { navigateTo(NavRoute.Financial) }
                        )
                    }
                }
                composable(NavRoute.Financial.route) {
                    KanikaTheme(preset = KanikaThemePreset.ULTRON_CRIMSON) {
                        FinancialControlScreen(
                            container = container,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
