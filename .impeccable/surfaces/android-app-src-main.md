---
version: 1
slug: "android-app-src-main"
primary_target: "android/app/src/main"
related_targets: []
---

# Surface Brief — safeMess Android

- **Scope:** Whole Android app (`AuthScreen`, `Chats / People` home, `ModalNavigationDrawer`, `ChatScreen`, modal bottom sheets, update & security dialogs).
- **Visitor mode:** Operate (`android`, native Kotlin + Jetpack Compose + Material Design 3).
- **Audience & job:** Friends, family, and close private circles opening safeMess on their phones to triage chats, find a peer by memorable UID, and message/react/reply rapidly in Light or Dark mode.
- **Constraints:** Preserve every `SafeMessViewModel`, `E2eeCryptoManager`, and `SafeMessApi` contract; honor system Light/Dark + manual toggle, Dynamic Color (Android 12+), system font scaling (`sp`), edge-to-edge window + IME insets, ≥48dp touch targets, and system Back.

## Direction contract

THESIS:
Native Android conversation ergonomics over silent E2EE: refuse boxed cards, 1dp borders, emoji-in-UI-chrome, and Slack-style left-gutter lists in favor of full-bleed edge-to-edge Material 3 + Telegram lists and asymmetric grouped speech bubbles.

OWN-WORLD:
Canon Material You (`dynamicLightColorScheme` / `dynamicDarkColorScheme` on API 31+, anchored to deep sapphire `#0B57D0` / `#D3E3FD` fallback light and `#0E1621` / `#1E2C3A` obsidian-slate dark surface hierarchy), strict Material 3 `Typography` scale in `sp`, zero 1dp box borders, inset `1px`/`0.5.dp` list dividers aligned under contact text (`80.dp` start offset), asymmetric bubble corners (sharp bottom-inner corner at `4.dp` vs `18.dp` elsewhere on consecutive same-sender bursts), and crisp vector `ImageVector` icons only.

STORY:
Opening the app feels immediately familiar to any Android Telegram/Messages/Signal user: a clean search pill + avatar top bar leads straight into scannable 72dp contact rows with real cached message previews and delivery ticks, tapping opens an edge-to-edge conversation canvas with spring-animated grouped bubbles and a docked pill composer, while own UID copy, key fingerprints, dark theme switch, server URL, and app updates live effortlessly in the Navigation Drawer and Top Bar info sheet.

FIRST VIEWPORT:
Compact single-line Material 3 Top Search Pill bar (`safeMess`, hamburger menu trigger on left, search trigger + user avatar on right, matching `.impeccable/mocks/decision/canon-r2.html`) above an edge-to-edge `LazyColumn` of 72dp chat rows (48dp circular avatar with online dot, `TitleMedium` sender name + tabular `LabelSmall` timestamp/ticks, `BodyMedium` single-line preview) and a primary Material 3 rounded-square `FloatingActionButton` (`56.dp`, `16.dp` corner radius) at bottom-right for `+ Start chat` (UID entry bottom sheet).

FORM:
Material You + Telegram Baseline (Canon chosen alongside Telegram, Google Messages, and Signal), position canon, `seed:16c59f630339c53b`.

FINISH:
unreviewed and undocumented is unfinished; this build ends with the finish review, the verdict, DESIGN.md, and every shipping raster carrying its provenance
