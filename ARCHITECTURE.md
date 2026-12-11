# KANIKA — Complete Technical Architecture

## 1. System Overview
**KANIKA** is a modular personal AI Intelligence, Automation, Quantitative Research, and Future Studio Platform built on two coordinated layers communicating via a common normalized JSON schema:

1. **Android Client (`app/`)**: Kotlin, Jetpack Compose, Material 3, Room (SQLite v4), DataStore, Android Keystore (`AES-256-GCM`), BiometricPrompt, SpeechRecognizer / Neural TTS, ML Kit, AppWidget.
2. **Quantitative & Research Backend (`backend/`)**: Python 3, FastAPI, Pandas, NumPy, SciPy.

**Priority Hierarchy**:
`SECURITY & MANUAL AUTHORIZATION > DATA ACCURACY > DATA VERIFICATION > ANALYSIS QUALITY > RISK MANAGEMENT > AI CONSENSUS > USER EXPERIENCE`

---

## 2. Five Independent Quantitative Engines & Common Schema

```
[1. LIVE DATA ENGINE]  --->  [Data Integrity Gate: LIVE / DELAYED / STALE / MISSING / DEMO]
         |
         v
[2. ANALYSIS ENGINE]   --->  Technical (1m..1D) + Smart Money/Order Flow + Fundamental + News
         |
         +---------------------------+
         |                           |
         v                           v
[3. MULTI-AI ENGINE]         [4. QUANTITATIVE ENGINE (Python)]
Gemini • OpenAI • Qwen       Pandas • NumPy • SciPy • Calibration
OpenRouter • DeepSeek • Claude
         |                           |
         +-------------+-------------+
                       |
                       v
         [5. CONSENSUS & DECISION ENGINE]
         Contradiction Check + 1% Risk / 1:2 R:R
                       |
                       v
         [FINAL TRADE REPORT: BUY / SELL / WAIT]
```

### Common Normalized Schema (`backend/app/schemas.py` <-> `app/.../domain/model/Models.kt`)
- **Metadata on every market record**: `source`, `timestamp_utc`, `exchange` (`NSE`/`BSE`), `symbol`, `timeframe` (`1m`, `3m`, `5m`, `15m`, `30m`, `1h`, `1D`), `data_status`, `delay_status`.
- **Single Snapshot ID Rule**: Multi-AI orchestration shares one verified `snapshotId` so no two providers analyze conflicting timestamps.
- **Integrity Gate**: Any `STALE`, `MISSING`, duplicate, or inconsistent candle record forces `FinalTradeAction.WAIT` (never fabricates `BUY`/`SELL`).

---

## 3. Modular Core, Voice Studio, Hardware & Security Layers
- **Financial Guard (`security/FinancialGuard.kt`)**: Default-DENIED financial permissions, `FORCE_OFFLINE` default mode, two-step cost approval dialog, spend caps, zero auto-fallback, and Room-backed `financial_audit_logs`.
- **Voice Intelligence (`ai/VoiceCommandRouter.kt`, `ai/VoiceManager.kt`, `ai/VoiceStudioAdapters.kt`)**: `Kanika` wake words (Hindi/English/Hinglish), active local Android TTS (`hi-IN`, `en-IN`), and modular adapter contracts for ElevenLabs, Google Cloud TTS, Azure Speech, and Open-Source Piper/XTTS.
- **Hardware Profiler (`core/HardwareProfiler.kt`)**: Real Android CPU/RAM/Storage inspection + workstation tier definitions (32–256 GB RAM / 24–256 GB VRAM).
- **Plugin & Extension Registry (`core/PluginRegistry.kt`)**: Versioned `PluginDescriptor` metadata with dependencies, compatibility, hardware requirements, permissions, and honest `ACTIVE` / `MANUAL_SETUP_REQUIRED` / `FUTURE_WORKSTATION` status gating (covering Software Dev, Game Dev, and Image/Video Studio expansion contracts).
