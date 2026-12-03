# PatchCart Google Play Store Release Checklist (`v1.0.0-rc1`)

Audited against [`mjmirza/app-store-compliance`](https://github.com/mjmirza/app-store-compliance) (Android / Google Play rules & 2026–2027 regulatory deadlines).

## 1. Technical & Build Compliance (Automated in CI)
- [x] **Target API Level (`GOOGLE-PLAY-TARGET-API-36`):** `compileSdk = 36`, `targetSdk = 36` (Android 16 — mandatory for submissions after Aug 31, 2026).
- [x] **16 KB ELF Page-Size Alignment (Android 15+/16+ mandatory):** `-Wl,-z,max-page-size=16384` in `app/src/main/cpp/CMakeLists.txt`, `jniLibs.useLegacyPackaging = false`, verified automatically in CI via `llvm-readelf -l` (`Align >= 0x4000` on `arm64-v8a` and `x86_64`).
- [x] **64-Bit ABIs (`ANDROID-64BIT-ABI-MISSING`):** Ships `arm64-v8a` + `x86_64` (zero 32-bit-only libraries).
- [x] **R8 Optimization, Shrinking & Native Symbols (`ANDROID-R8-OPTIMIZATION-MISSING`):** `isMinifyEnabled = true`, `isShrinkResources = true`, `proguard-rules.pro`, `debugSymbolLevel = "SYMBOL_TABLE"`, `isDebuggable = false`.
- [x] **Scoped Backup Rules (`ANDROID-INSECURE-BACKUP`):** Explicit `data_extraction_rules.xml` & `backup_rules.xml` backing up only `patches/` + `prefs/` and excluding `recordings/` + `cache/`.
- [x] **Foldable & Large-Screen Adaptive (`GOOGLE-ADAPTIVE-TIER3-ORIENTATION-LOCK`):** `resizeableActivity = true`, no fixed `screenOrientation`, `onConfigurationChanged` state preservation, auto `SPLIT VIEW` for unfolded foldables/tablets (`smallestScreenWidthDp >= 560`).
- [x] **Runtime Permission Rationale (`ANDROID-RUNTIME-PERMISSIONS`):** `RECORD_AUDIO` requested dynamically only when unmuting `MIC·1`, with plain-language on-device rationale dialog and graceful mute fallback on denial.
- [x] **Adaptive & Material You Launcher Icon:** `mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml` with `<foreground>`, `<background>`, and `<monochrome>` layers.
- [x] **Zero Network/Tracking Surface:** No `INTERNET` permission, no ads, no analytics, no accounts, zero AndroidX bloat.
- [x] **Trademark & Brand Hygiene:** 100% original module, preset, and system names enforced in `CoreTests.kt`.

## 2. Signing & Play App Signing (One-Time Developer Setup)
Generate a dedicated upload keystore locally (never commit `.jks` or `keystore.properties` — both are gitignored):

```bash
keytool -genkeypair -v \
  -keystore patchcart-upload.jks \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -alias patchcart-upload
```

Configure signing via either local `keystore.properties` (for local release builds) or GitHub Actions repository secrets (`PATCHCART_KEYSTORE_BASE64`, `PATCHCART_KEYSTORE_PASSWORD`, `PATCHCART_KEY_ALIAS`, `PATCHCART_KEY_PASSWORD`) so CI automatically signs `app-release.aab` and `app-beta.apk`.

## 3. Google Play Console Submission Steps
- [ ] **App Package Name (`org.patchcart`):** Register under your Play Developer account & complete Android Developer Verification.
- [ ] **Privacy Policy URL:** Set to `https://github.com/esko997/patchcart/blob/main/docs/PRIVACY_POLICY.md` (verify publicly reachable before submission).
- [ ] **Data Safety Form:** Declare **"No, this app does not collect or share any user data"** (matches zero-network manifest & runtime behavior).
- [ ] **Content Rating (IARC):** Complete questionnaire (Everyone / PEGI 3 — offline music tool, no UGC/chat/ads/IAP).
- [ ] **Target Audience:** Select appropriate non-child-directed music-creation age bands (or verify Families policy if including under-13; no ad SDKs present).
- [ ] **Closed Test (`GOOGLE-12-TESTER-RULE`):** If publishing on a personal Play Developer account, run Closed Testing with **≥ 12 opted-in testers for 14 consecutive days** before applying for Production access.
- [ ] **Store Listing Assets:**
  - App icon (512×512 PNG exported from Cartridge vector)
  - Feature graphic (1024×500 PNG)
  - Phone, 7"/10" Tablet, and Foldable screenshots (landscape & portrait — can reuse/refresh from `docs/screenshots/`)
  - Short description (≤ 80 chars) & Full description highlighting 100 modules, 100% offline C++ DSP, CV Expander Wings, Mixing Desk, and zero subscriptions/ads.
- [ ] **Upload Signed `app-release.aab`:** Verify Play Console's Pre-Launch Report + R8 optimization status + 16 KB page-size badge show all green.
