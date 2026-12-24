# LockChess

LockChess is een native Kotlin/Compose Android-schaakbord voor twee spelers op één apparaat. De app werkt volledig offline en heeft geen accounts, server, chat, uitnodigingen, matchmaking of computertegenstander. De interface is Nederlands.

## Bouwen en CI

De vaste toolchain is Gradle 9.7.1, Android Gradle Plugin 9.1.1, Kotlin 2.3.21, JDK 17, compileSdk 37, targetSdk 36 en minSdk 27. Chesslib 1.3.7 komt via JitPack onder Apache-2.0.

GitHub Actions voert de unit tests inclusief deep perft uit, bouwt de debug-APK en androidTest-APK, controleert hun handtekeningen en weigert `INTERNET`, `SYSTEM_ALERT_WINDOW` en netwerkstatusrechten. Android-builds horen uitsluitend in Actions, niet in de Vibe-sandbox of op de Pi.

## Vergrendelen en de accessibility-overlay

De vergrendelactie begint altijd met een expliciete tik op **Vergrendel**. Hiervoor moet de gebruiker zelf:

1. het apparaatbeheer van LockChess met uitsluitend de policy `force-lock` activeren; en
2. de accessibilityservice **LockChess-overlay** inschakelen bij Android-toegankelijkheid.

Als een voorwaarde ontbreekt, opent de app het bijbehorende systeemscherm en meldt de status wat nog moet gebeuren. De app activeert apparaatbeheer of accessibility niet stilletjes zelf.

Bij een complete configuratie toont `LockChessOverlayService` eerst de volledige Compose-interface in een echte `AccessibilityService`-window van het type `TYPE_ACCESSIBILITY_OVERLAY`. Daarna roept `LockController` `DevicePolicyManager.lockNow()` aan. De Activity en de overlay delen dezelfde ViewModel, zodat bord, klokken en zetten niet uiteenlopen.

De overlay gebruikt windowvlaggen voor zichtbaarheid boven de keyguard, scherm aanhouden en het scherm aanzetten, plus een eigen wake lock. Dit is geen vervanging door een `MainActivity` met `showWhenLocked`, screen-pinning of een gewone systeemoverlay. De app vraagt nooit `requestDismissKeyguard()` en omzeilt geen PIN, patroon of wachtwoord.

`LockController` meldt eerst dat het verzoek is verzonden en controleert daarna via `KeyguardManager` of Android de keyguard werkelijk heeft vergrendeld. De interface onderscheidt een bevestigde secure keyguard, een vergrendeling zonder secure keyguard en een verzoek zonder bevestiging. Vóór de eerste actie staat er eerlijk: “Nog niet vergrendeld. Tik op Vergrendel.”

De service heeft `canRetrieveWindowContent="false"`. `onAccessibilityEvent` doet niets en de overlay opent nooit automatisch vanuit een accessibility-event of een oude preference. Een show-request bestaat alleen in het actieve proces, wordt één keer verbruikt en wordt geannuleerd als de service niet draait. De app heeft geen `INTERNET`- of `SYSTEM_ALERT_WINDOW`-recht.

## Emulatorvalidatie

De applicatiecode in commit `3505d254ab3e73d1e0ca4759de25d74fff7a3097` is gecontroleerd met:

- [LockChess CI run 51597216500](https://github.com/bren-uijl/lockchess/actions/runs/51597216500);
- [geïsoleerde redroid-simulatorrun 51597801235](https://github.com/bren-uijl/ios-launcher-sim/actions/runs/51597801235) op simulatorcommit `e79ec1e5370a1e62e219724dfb4ff08c789a1d5f`.

De simulatorrun doorliep zowel de offline regressietest als de accessibility-overlaytest volledig. Het bewijsartefact is `17773552767` met SHA-256 `adfe2a2a256a740b84228516931adbee3e3dadf243c4d5cbb3a30bda0810a40d`; het joblog heeft SHA-256 `8b6eb4d8fb5ef4db649bcf579084c74ea15e79eaa3630f3cabc055201b0fefbf`. Onafhankelijke controle van de bewaarde ruwe dumps en XML bevestigde:

- display ON direct en vijf seconden na het vergrendelen;
- een secure keyguard met `showing=true`, `goingAway=false` en zonder dismissal;
- een zichtbare en gefocuste interactieve window van type 4 met de titel `LockChess overlay`;
- exact één zichtbare **Vergrendel**-actie en de eerlijke idle- en bevestigde lockstatussen;
- een legale e2-e4-zet via echte `MotionEvent`-input, de automatische bordflip en zichtbare SAN `1. e4`.

De screenshots vóór het vergrendelen, direct daarna, na vijf seconden en na de zet zijn ook visueel gecontroleerd. Dit is uitsluitend emulatorbewijs voor de vastgepinde commits, geen claim over universeel gedrag op fysieke apparaten. Commits die alleen documentatie wijzigen, veranderen de applicatiecode niet; iedere commit wordt opnieuw via dezelfde Actions-route gecontroleerd.

## Opslagformaat

Een opslagbestand bevat de begin-FEN, iedere UCI-zet met SAN, klokstanden, de resultaatstatus en de verwachte eind-FEN. Herstellen speelt alle zetten vanaf de begin-FEN opnieuw af, berekent iedere SAN opnieuw en verwerpt iedere afwijking in plaats van het opgeslagen bord zonder controle te vertrouwen.
