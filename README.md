# LockChess

LockChess is a native Kotlin/Compose Android chess board for two real players sharing one device. It is fully offline: the app has no INTERNET permission, accounts, server, chat, invitations, matchmaking, or computer opponent. The interface is Dutch.

## Build

The intended toolchain is Gradle 9.7.1, Android Gradle Plugin 9.1.1, Kotlin 2.3.21, JDK 17, compileSdk 37, targetSdk 36 and minSdk 27. Chesslib 1.3.7 is loaded from JitPack under Apache-2.0.

GitHub Actions runs the unit tests (including deep perft), assembles the debug APK, verifies its signature with `apksigner`, dumps permissions with `aapt`, rejects INTERNET, and uploads `lockchess-debug-apk`.

## Lock-screen boundary

The lock action is always initiated by the user. The launcher activity declares `showWhenLocked="true"` and `turnScreenOn="true"` in the manifest and also applies `setShowWhenLocked(true)` and `setTurnScreenOn(true)` before Compose creates the UI. "Toon hier" enables a private keep-screen-on preference. "Vergrendel" uses `DevicePolicyManager.lockNow()` when the user has enabled the app's `force-lock` device-admin policy, turns the screen on, and immediately reorders the existing activity to the front. The full interface is the same Compose activity, not an overlay or background service.

While that activity is resumed it can occlude the system keyguard, so the app remains visible and operable while Android stays locked. The explicit unlock button is the only place that calls `requestDismissKeyguard()`. The app never bypasses a PIN, pattern, password, or other secure keyguard. Physical-device behavior, especially screen wake and manufacturer-specific keyguard policy, still requires testing on the device itself.

## Emulator validation

The app source at `d39b854762c770ab3ceccb280585e6bfcbd3da62` passed [LockChess CI](https://github.com/bren-uijl/lockchess/actions/runs/50780713703) and the isolated [redroid 15 simulator run](https://github.com/bren-uijl/ios-launcher-sim/actions/runs/50788903854). The simulator run passed eleven unit tests including deep perft and produced ten baseline PASS lines and seven lock-screen PASS lines. Raw system dumps verified a secure keyguard that stayed locked and occluded without a dismissal request, display ON immediately and after five seconds, resumed `MainActivity`, and a legal move with SAN update while locked. The evidence artifact has SHA-256 `5358d17a7922bab659e7e8fc87e49e67311815c9fe9d23f2c9ee861a513d33fd`.

This is emulator evidence only, not a claim of universal behavior on physical devices.

## Save format

A save contains the initial FEN, every UCI move and its SAN, clock snapshots, result state, and the expected final FEN. Restoring replays every move from the initial FEN, recomputes and compares every SAN, and rejects any mismatch instead of trusting the saved board.
