# KANIKA — Change Log

## Release Candidate (`KANIKA_FINAL_RELEASE_CANDIDATE.zip`)
- **Complete KANIKA Rebrand**: Replaced all user-facing `PAWAN AI` branding with **KANIKA** across `strings.xml`, UI screens, voice wake words (`Hi Kanika` / `हाय कनिका`), `README.md`, `ARCHITECTURE.md`, `CHANGELOG.md`, and `.github/workflows/build-apk.yml` (preserving internal `com.kanika.ai` package ID and Room DB compatibility).
- **Approved Visual Themes Preserved**: Kept `kanika_hud_backdrop.webp`, `CircularVoiceWaveButton`, `HudMessageBubble` Neural Obsidian Chat, and the 3 per-module themes (`KANIKA CYAN`, `KANIKA CRIMSON`, `KANIKA EMERALD`) untouched.
- **Hardware Profiler (`HardwareProfiler.kt`)**: Added real Android CPU, RAM, and storage detection with honest GPU/VRAM workstation expansion reporting.
- **Voice Studio Adapters (`VoiceStudioAdapters.kt`)**: Added modular `VoiceProviderAdapter` & `VoiceStudioRegistry` for local Hindi/English TTS (`ACTIVE`) and gated cloud/workstation slots (`MANUAL_SETUP_REQUIRED` / `FUTURE_WORKSTATION`).
- **Expanded Plugin Registry (`PluginRegistry.kt`)**: Added `PluginDescriptor` metadata (version, dependencies, compatibility, hardware requirements, permissions, status, enable/disable) including honest `FUTURE_WORKSTATION` contracts for Software Dev, Game Dev, and Video/Image Studio.
- **Financial Control (`FinancialGuard`)**: Preserved default-DENIED financial permissions, `FORCE_OFFLINE` default mode, two-step approval dialog, spend caps, emergency kill switch, and Room `version = 4` (`MIGRATION_3_4`) audit log.
- **Unit Tests**: Updated `VoiceRouterAndPluginTest.kt` for KANIKA wake words and added `HardwareAndPluginExpansionTest.kt`.
