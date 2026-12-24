# PatchCart Privacy Policy

**Effective December 23, 2026**

**App Name:** PatchCart (`org.patchcart`)  
**Source Repository:** https://github.com/esko997/patchcart  

## Summary
PatchCart is a 100% offline modular synthesizer. **We do not collect, store, transmit, sell, or share any personal data, analytics, telemetry, crash reports, advertising identifiers, or audio recordings.**

PatchCart does not even request Android's `INTERNET` permission.

## Data Collection & Network Access
- **Personal Information:** None collected. No accounts, sign-ins, or tracking SDKs.
- **Analytics & Advertising:** None. No third-party analytics, crash-reporting, or ad SDKs are included.
- **Network Permissions:** PatchCart requests no internet or network access permissions.

## Device Permissions
PatchCart requests only two optional hardware permissions:

1. **Microphone (`android.permission.RECORD_AUDIO`) — Optional, Opt-In Only:**
   - Requested dynamically **only** if you explicitly unmute the live `MIC·1` module inside a patch.
   - Used strictly for real-time local audio processing (envelope following, filtering, vocoding, or local 24-bit WAV tape recording initiated by you via `REC·1` or `DESK`).
   - Audio is processed entirely on your device and never leaves your device unless you explicitly export or share a WAV recording yourself.

2. **Vibration (`android.permission.VIBRATE`):**
   - Used solely for optional mechanical haptic feedback when turning knobs, snapping to musical pitch notches, or interacting with controls (adjustable or disableable anytime in `CONF` → `HAPTICS`).

## Local Files, Backups & User-Initiated Sharing
- MIDI ports start disconnected. Choosing an output lets the patch send notes, controller values and clock or transport messages to that port. Learned input mappings are stored in local preferences. Use **CONF → MIDI** to disconnect.
- Loading a sample or impulse response reads the WAV you choose. Shared patch files contain settings and scene data. They do not embed your recordings.
- Patches, autosaves, preferences, and 24-bit WAV takes are stored locally on your device.
- Standard Android device backup rules back up only your saved patches and app preferences (`patches/` and `prefs/`), excluding audio recordings and temporary cache files.
- When you tap **Share** or **Export to Music** (`MediaStore` → `Music/PatchCart/`), or **Import JSON** (Android Storage Access Framework), files are transferred strictly at your request using Android's built-in system dialogs.

## Children's Privacy
PatchCart collects no data from anyone of any age, including children under 13.

## Open Source Verification
PatchCart is open source under GPL-3.0-or-later. Anyone can audit the complete source code and manifest at https://github.com/esko997/patchcart.

## Contact
For privacy questions or support, please open an issue at https://github.com/esko997/patchcart/issues.
