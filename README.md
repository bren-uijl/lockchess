# LockChess

LockChess is a native Kotlin/Compose Android chess board for two real players sharing one device. It is fully offline: the app has no INTERNET permission, accounts, server, chat, invitations, matchmaking, or computer opponent. The interface is Dutch.

## Build

The intended toolchain is Gradle 9.7.1, Android Gradle Plugin 9.1.1, Kotlin 2.3.21, JDK 17, compileSdk 37, targetSdk 36 and minSdk 27. Chesslib 1.3.7 is loaded from JitPack under Apache-2.0.

GitHub Actions runs the unit tests (including deep perft), assembles the debug APK, verifies its signature with `apksigner`, dumps permissions with `aapt`, rejects INTERNET, and uploads `lockchess-debug-apk`.

## Lock-screen boundary

The lock action is always initiated by the user. The app only uses `setShowWhenLocked(true)`, `setTurnScreenOn(true)`, and optional `DevicePolicyManager.lockNow()` with the `force-lock` policy. An explicit unlock button is the only place that calls `requestDismissKeyguard()`. The app never bypasses a PIN, pattern, password, or other secure keyguard and does not use overlays or background activity launches. Secure-keyguard behavior must be tested on the physical device; it is not claimed to be universal.

## Save format

A save contains the initial FEN, every UCI move and its SAN, clock snapshots, result state, and the expected final FEN. Restoring replays every move from the initial FEN, recomputes and compares every SAN, and rejects any mismatch instead of trusting the saved board.
