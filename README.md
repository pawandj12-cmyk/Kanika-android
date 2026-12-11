# KANIKA — Advanced AI Intelligence, Automation & Quantitative Research Platform

**Native Android Application** built with **Kotlin**, **Jetpack Compose (Material 3)**, **MVVM**, **Room (SQLite v4)**, **DataStore**, **Retrofit/OkHttp**, **Android Keystore (`AES-256-GCM`)**, **BiometricPrompt**, **ML Kit Barcode Scanning**, and **SpeechRecognizer / TextToSpeech** — paired with a modular Python FastAPI Quantitative Research Backend (`backend/`).

> **Application ID Migration Note**: The Android `applicationId` and `namespace` have been migrated cleanly to **`com.kanika.ai`**. Because Android identifies apps by `applicationId`, installing this build creates a **new, separate app** alongside any older `com.pawan.ai` installation (your old local Room DB/preferences from `com.pawan.ai` will not automatically merge into `com.kanika.ai`).

## Implemented & Verified Modules
- **5-Engine Trading Intelligence**: Live/Demo Data Engine (`DemoMarketDataProvider`, `UpstoxAnalyticsMarketProvider`, `ConfigurableRestMarketProvider`), Technical Analysis (`IndicatorEngine`), Multi-AI Orchestrator (Gemini, ChatGPT, Qwen, OpenRouter Free Tier, DeepSeek, Claude), Python Quantitative Backend (`QuantBackendClient` -> `backend/app/quant.py`), and Consensus & Risk Engine.
- **Python Quant Backend Integration (`QuantBackendClient`, `MarketViewModel`, `MarketAnalyzerScreen`)**:
  - Computes real **Annualized Volatility**, **Market Regime**, **Return Z-Score**, **Calibrated Probability**, and **Autocorrelation (Lag-1)** from actual OHLCV candle series.
  - Configurable Base URL & optional `X-Kanika-Backend-Key` inside **Settings -> Python Quant Backend (FastAPI)** with **Test Health** button.
  - **Base URL Guide**:
    - **Android Emulator**: `http://10.0.2.2:8000`
    - **Physical Android Phone (same Wi-Fi)**: `http://<YOUR-PC-LAN-IP>:8000` (start backend locally via `uvicorn app.main:app --host 0.0.0.0 --port 8000`)
  - Never auto-provisions any cloud server; displays clear offline/error status if unreachable.
- **Data Integrity & Options/Futures Honesty**: `DataIntegrityMonitor` validates OHLC consistency, duplicate timestamps, and stale feeds. Options/Futures metrics (`OI`, `PCR`, `Max Pain`, `Greeks`, `IV`) are shown **only** when supplied by a user-configured authorized live feed; Demo mode never presents simulated OI/PCR as live NSE/BSE data.
- **Voice Studio & Commands (`VoiceManager`, `VoiceCommandRouter`, `VoiceStudioRegistry`)**:
  - Local Android Neural TTS (`hi-IN`, `en-IN`) with live **Speaking Rate**, **Pitch**, and **Offline Voice Preview** in Settings.
  - Real `OkHttpClient` adapters (`testConnection` + `synthesizeSpeech`) for **ElevenLabs**, **Google Cloud TTS**, **Azure Speech**, and **Open-Source Piper/XTTS** — all external paid providers default **OFF** and require `FinancialGuard` approval.
  - Wake words (`Hi Kanika`, `Hey Kanika`, `हाय कनिका`) work during active listening/hands-free sessions (not always-on background DSP hotword).
- **Hardware Profiler (`HardwareProfiler`)**: Real Android CPU cores, RAM (`ActivityManager`), and storage (`StatFs`) inspection.

## Future Workstation Expansion Contracts (`FUTURE_WORKSTATION`)
Registered in `KanikaModuleRegistry` (`PluginRegistry.kt`) as disabled-by-default modular contracts:
- **Software Development Studio** (`software_dev_studio`)
- **Game Development Studio — Godot / Unity / Unreal** (`game_dev_studio`)
- **Image & Video Generation Studio** (`video_image_studio`)

## Security & Financial Control (`FinancialGuard`)
- **Default Financial Permission: DENIED**: All 9 central permissions (`API`, `Cloud AI`, `Server Rental`, `GPU Rental`, `Subscription`, `Storage Purchase`, `Paid Upgrade`, `Auto-Renewal`, `Paid Deployment`) and all cloud AI/Voice providers start **OFF / Disabled**.
- **Default Mode**: `FORCE_OFFLINE`. Two-step cost approval dialog, spend caps, zero auto-fallback, one-tap **Emergency Kill Switch**, and Room `financial_audit_logs` (keys never logged or stored in source).

## Build & Test Commands
```bash
# 1. Python Quantitative Backend (Local)
cd backend
pip install -r requirements.txt
python3 -m unittest discover -s tests -v
uvicorn app.main:app --host 0.0.0.0 --port 8000

# 2. Android Unit Tests & Debug APK (JDK 17 + Android SDK 34)
./gradlew testDebugUnitTest --no-daemon --stacktrace
./gradlew assembleDebug --no-daemon --stacktrace
```
