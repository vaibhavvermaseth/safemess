---
name: safeMess
description: Private self-hosted zero-knowledge E2EE Android messenger built on Material You and Telegram conversation ergonomics.
colors:
  sapphire-primary: "#0b57d0"
  on-sapphire: "#ffffff"
  sapphire-container: "#d3e3fd"
  on-sapphire-container: "#041e49"
  cerulean-secondary-container: "#cfe5ff"
  on-cerulean-secondary-container: "#001d33"
  emerald-tertiary: "#146c2e"
  crimson-error: "#b3261e"
  crimson-error-container: "#f9dedc"
  on-crimson-error-container: "#410e0b"
  light-surface: "#ffffff"
  light-on-surface: "#1f1f1f"
  light-on-surface-variant: "#444746"
  light-surface-low: "#f8fafd"
  light-surface-container: "#f0f4f9"
  light-surface-high: "#e9eef6"
  light-surface-highest: "#e1e7f0"
  light-outline-variant: "#c4c7c5"
  light-chat-canvas: "#ebf0f6"
  light-outgoing-meta: "#163d6b"
  online-signal-light: "#16a34a"
  online-text-light: "#147236"
  dark-sapphire-primary: "#a8c7fa"
  dark-on-primary: "#062e6f"
  dark-sapphire-container: "#1f4e82"
  dark-on-sapphire-container: "#e3eeff"
  dark-error: "#f2b8b5"
  dark-error-container: "#8c1d18"
  dark-surface: "#0e1621"
  dark-on-surface: "#f1f4f8"
  dark-on-surface-variant: "#9aa8b8"
  dark-surface-lowest: "#090f17"
  dark-surface-low: "#131d29"
  dark-surface-container: "#17212b"
  dark-surface-high: "#1e2b39"
  dark-surface-highest: "#253546"
  dark-outline-variant: "#1e2b3a"
  online-signal-dark: "#4ade80"
  online-text-dark: "#6ee7a0"
  avatar-sapphire: "#1e64d8"
  avatar-teal: "#0f766e"
  avatar-amber: "#b45309"
  avatar-indigo: "#6d28d9"
  avatar-rose: "#be185d"
  avatar-forest: "#2e7d32"
  avatar-cerulean: "#0369a1"
  avatar-violet: "#9333ea"
  media-scrim: "rgba(0, 0, 0, 0.56)"
  media-seen-tick: "#8ce99a"
typography:
  headline-medium:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "26px"
    fontWeight: 600
    lineHeight: 1.23
    letterSpacing: "-0.25px"
  title-large:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "20px"
    fontWeight: 500
    lineHeight: 1.3
    letterSpacing: "0px"
  title-medium:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "16px"
    fontWeight: 600
    lineHeight: 1.375
    letterSpacing: "0.1px"
  title-small:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "14px"
    fontWeight: 500
    lineHeight: 1.43
    letterSpacing: "0.1px"
  body-large:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "15.5px"
    fontWeight: 400
    lineHeight: 1.35
    letterSpacing: "0.15px"
  body-medium:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "14px"
    fontWeight: 400
    lineHeight: 1.36
    letterSpacing: "0.15px"
  body-small:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "12.5px"
    fontWeight: 400
    lineHeight: 1.28
    letterSpacing: "0.2px"
  label-large:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "14px"
    fontWeight: 500
    lineHeight: 1.43
    letterSpacing: "0.1px"
  label-medium:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "12px"
    fontWeight: 500
    lineHeight: 1.33
    letterSpacing: "0.3px"
    fontFeature: "tnum"
  label-small:
    fontFamily: "Roboto, system-ui, sans-serif"
    fontSize: "11px"
    fontWeight: 400
    lineHeight: 1.27
    letterSpacing: "0.2px"
    fontFeature: "tnum"
  mono:
    fontFamily: "ui-monospace, 'Roboto Mono', monospace"
    fontSize: "14px"
    fontWeight: 500
    lineHeight: 1.43
    letterSpacing: "0px"
rounded:
  bubble-tail: "4px"
  bubble-grouped: "5px"
  reply-quote: "10px"
  field: "14px"
  fab: "16px"
  bubble-outer: "18px"
  auth-badge: "22px"
  composer: "24px"
  pill-cta: "26px"
  full: "9999px"
spacing:
  hairline: "0.5px"
  xs: "4px"
  sm: "8px"
  md: "12px"
  gutter: "16px"
  lg: "20px"
  sheet: "24px"
  divider-inset: "80px"
components:
  button-primary:
    backgroundColor: "{colors.sapphire-primary}"
    textColor: "{colors.on-sapphire}"
    typography: "{typography.label-large}"
    rounded: "{rounded.pill-cta}"
    height: "52px"
    padding: "0px 24px"
  fab-start-chat:
    backgroundColor: "{colors.sapphire-container}"
    textColor: "{colors.on-sapphire-container}"
    typography: "{typography.label-large}"
    rounded: "{rounded.fab}"
    height: "56px"
    padding: "0px 16px"
  top-search-pill:
    backgroundColor: "{colors.light-surface-high}"
    textColor: "{colors.light-on-surface-variant}"
    typography: "{typography.title-medium}"
    rounded: "{rounded.full}"
    height: "50px"
    padding: "0px 4px"
  conversation-row:
    backgroundColor: "{colors.light-surface}"
    textColor: "{colors.light-on-surface}"
    typography: "{typography.title-medium}"
    height: "74px"
    padding: "10px 16px"
  bubble-outgoing:
    backgroundColor: "{colors.sapphire-container}"
    textColor: "{colors.on-sapphire-container}"
    typography: "{typography.body-large}"
    rounded: "{rounded.bubble-outer}"
    padding: "8px 12px"
  bubble-incoming:
    backgroundColor: "{colors.light-surface}"
    textColor: "{colors.light-on-surface}"
    typography: "{typography.body-large}"
    rounded: "{rounded.bubble-outer}"
    padding: "8px 12px"
  composer-pill:
    backgroundColor: "{colors.light-surface-high}"
    textColor: "{colors.light-on-surface}"
    typography: "{typography.body-large}"
    rounded: "{rounded.composer}"
    height: "46px"
    padding: "11px 16px"
  reaction-chip:
    backgroundColor: "{colors.light-surface-high}"
    textColor: "{colors.light-on-surface-variant}"
    typography: "{typography.label-medium}"
    rounded: "{rounded.full}"
    padding: "4px 9px"
  reaction-chip-active:
    backgroundColor: "{colors.sapphire-container}"
    textColor: "{colors.on-sapphire-container}"
  input-outlined:
    backgroundColor: "{colors.light-surface}"
    textColor: "{colors.light-on-surface}"
    typography: "{typography.body-large}"
    rounded: "{rounded.field}"
    padding: "14px 16px"
  sheet-surface:
    backgroundColor: "{colors.light-surface-low}"
    textColor: "{colors.light-on-surface}"
    rounded: "{rounded.composer}"
    padding: "0px 24px 28px"
---

# Design System: safeMess

## Overview

**Creative North Star: "Quiet Encrypted Craft"**

safeMess is a native Android end-to-end encrypted messenger built in Jetpack Compose and Material 3, marrying Google Messages' Material You surface clarity with Telegram's high-velocity conversation ergonomics. Rather than wrapping messaging behind security theater or boxed cards, the visual language treats encryption as silent infrastructure: everyday conversations open directly to full-bleed, scannable contact rows and calm tinted speech bubbles, while key fingerprints, `@username` handles, Block/Report safety controls, Advanced server endpoints, and OTA updates live one tap away inside modal sheets and the navigation drawer.

Every surface rejects decorative 1dp box borders, emoji chrome icons, and Slack-style left gutters in favor of tonal surface stepping, hairline inset dividers, asymmetric grouped message tails, and crisp 24dp vector iconography (`SafeMessIcons`). Light mode anchors on crisp white and cool sapphire-tinted containers; dark mode shifts to a low-glare obsidian-slate hierarchy inspired by Telegram Night, with full Android 12+ (`API 31+`) Dynamic Color support adapting the same tonal relationships to the user's wallpaper.

**Key Characteristics:**
- Material You dynamic color (`dynamicLightColorScheme` / `dynamicDarkColorScheme`) on Android 12+, with a calm Android Sapphire light palette and Obsidian Slate dark fallback.
- Full-bleed edge-to-edge layout respecting status bar, navigation bar, display cutout, and IME keyboard insets.
- Zero 1dp card borders; depth relies on five stepped Material 3 surface containers and `0.5dp` hairline dividers inset `80dp` under contact rows.
- Asymmetric grouped speech bubbles (`18dp` outer corners, `5dp` stacked inner corners, `4dp` sharp tail corner) with corner-tucked tabular timestamps and ✓/✓✓ delivery states.
- Native Android controls throughout: top search pill bar, `310dp` modal navigation drawer, collapsing extended FAB, docked pill composer, and modal bottom sheets.

## Colors

The palette pairs calm Android Sapphire accents with a disciplined five-step neutral container ramp in both Light and Telegram-Night Dark modes, reserving saturated color strictly for primary actions, outgoing bubble containers, active states, and live presence signals.

### Primary
- **Sapphire Primary** (`#0b57d0` light / `#a8c7fa` dark): Primary CTAs, active send button, reply indicator bar, UID copy links, encryption shield/lock accent, and seen (`✓✓`) receipt ticks.
- **Sapphire Container** (`#d3e3fd` light / `#1f4e82` dark, `14%` primary-lerped in dark): Outgoing message bubble fill, Extended Start-Chat FAB, active emoji reaction chip background, and auth/empty-state icon badges.
- **On Sapphire Container** (`#041e49` light / `#e3eeff` dark): High-contrast message body text on outgoing bubbles and FAB/badge foregrounds; outgoing metadata (`#163d6b` in static light fallback, `18%` lerped toward container at runtime) softens timestamps without losing legibility.

### Secondary
- **Cerulean Secondary Container** (`#cfe5ff` light / `#1b3a57` dark): Quiet offline/reconnecting status banner beneath the top search bar, paired with **On Cerulean Secondary Container** (`#001d33` light / `#d0e7ff` dark).

### Tertiary
- **Emerald Tertiary** (`#146c2e` light) & **Online Signal** (`#16a34a` dot / `#147236` text light; `#4ade80` dot / `#6ee7a0` text dark): Reserved exclusively for live WebSocket presence dots on avatars and `"online"` / `"Online · End-to-end encrypted"` status text.
- **Crimson Error** (`#b3261e` light / `#f2b8b5` dark) & **Error Container** (`#f9dedc` light / `#8c1d18` dark): Error snackbars, message decryption failure text, update download errors, and destructive actions (`Delete`, `Log out`).
- **Avatar Palette** (`#1e64d8`, `#0f766e`, `#b45309`, `#6d28d9`, `#be185d`, `#2e7d32`, `#0369a1`, `#9333ea`): Eight balanced hues selected deterministically from `username.lowercase().hashCode()` whenever a user has no custom photo.

### Neutral
- **Light Surface Ramp**: Base surface `#ffffff`, `surfaceContainerLow` `#f8fafd` (modal sheets, drawer body), `surfaceContainer` `#f0f4f9` (chat top bar, composer dock, reply/edit strip), `surfaceContainerHigh` `#e9eef6` (top search pill, composer input pill, drawer header, reaction chips), `surfaceContainerHighest` `#e1e7f0` (disabled send circle), text `#1f1f1f`, secondary text `#444746`, and `0.5dp` hairline dividers derived from `#c4c7c5` at 50% alpha.
- **Dark Obsidian-Slate Ramp**: Base surface `#0e1621`, `surfaceContainerLowest` `#090f17`, `surfaceContainerLow` `#131d29`, `surfaceContainer` `#17212b`, `surfaceContainerHigh` `#1e2b39` (incoming bubbles, search pill, composer input, drawer header), `surfaceContainerHighest` `#253546` (date pills at 85% alpha, disabled send circle), text `#f1f4f8`, secondary text `#9aa8b8`, and `0.5dp` hairline dividers from `#1e2b3a` at 50% alpha.
- **Chat Canvas & Media Scrims**: Thread background tints neutrally (`#ebf0f6` static light fallback; runtime `lerp(surfaceContainer, primary, 0.04f)` in light and `lerp(surfaceContainerLowest, primary, 0.04f)` in dark). Image timestamp pills use `rgba(0, 0, 0, 0.56)` with `#ffffff` text and `#8ce99a` seen ticks; full-screen photo inspection uses `rgba(0, 0, 0, 0.94)`.

### Named Rules
**The Silent Accent Rule.** Saturated primary blue appears only on interactive commitments—send button, primary CTAs, active chips, seen ticks, and reply bars—never as decorative chrome or multi-color card strips.
**The Tonal Separation Rule.** Adjacent regions separate through stepped `surfaceContainer*` values or `0.5dp` 50%-alpha hairlines rather than heavy borders.
**The Dynamic Parity Rule.** On Android 12+, `LocalMessengerColors` derives `chatCanvas`, `outgoingBubble`, `outgoingMeta`, `datePillBg`, and `hairlineDivider` dynamically from `MaterialTheme.colorScheme` so wallpaper theming preserves bubble contrast and legibility.

## Typography

**Display & Body Font:** `Roboto` / Android system `FontFamily.SansSerif`
**Label & Mono Font:** `FontFamily.Monospace` (`Roboto Mono` on Android) for shareable UIDs, ECDH public-key fingerprints, Message Info timestamps, and inline `` `code` `` spans inside messages.

**Character:** Compact, scannable Android Material 3 type scaled strictly in `sp` so user font-size accessibility settings flow through every screen without clipping.

### Hierarchy
- **Headline Medium** (SemiBold 600, `26sp`, line height `32sp`, tracking `-0.25sp`): Brand wordmark (`safeMess`) on the authentication screen.
- **Title Large** (Medium 500, `20sp`, line height `26sp`): Modal bottom sheet headers, peer security header title, and navigation drawer account username.
- **Title Medium** (SemiBold 600, `16sp`, line height `22sp`, tracking `0.1sp`): Contact names in conversation rows, active chat peer name, and top search pill placeholder.
- **Title Small** (Medium 500, `14sp`, line height `20sp`, tracking `0.1sp`): Attachment file titles inside bubbles and monospace shareable UIDs in bottom sheets.
- **Body Large** (Regular 400, `15.5sp`, line height `21sp`, tracking `0.15sp`): Message bubble body copy, composer input text, search input text, and bottom-sheet action labels.
- **Body Medium** (Regular 400, `14sp`, line height `19sp`, tracking `0.15sp`): Single-line conversation list previews, sheet descriptions, and detail rows.
- **Body Small** (Regular 400, `12.5sp`, line height `16sp`, tracking `0.2sp`): Chat header status subtitle (`online`, `typing...`, `end-to-end encrypted`), pinned/reply snippet previews, and security notice copy.
- **Label Large** (Medium 500, `14sp`, line height `20sp`, tracking `0.1sp`): Primary buttons and drawer switch labels.
- **Label Medium** (Medium 500, `12sp`, line height `16sp`, tracking `0.3sp`, `tnum`): Date separator pills, reaction counters, pinned/reply titles, and connection banner copy.
- **Label Small** (Regular 400, `11sp`, line height `14sp`, tracking `0.2sp`, `tnum`): Corner-tucked bubble timestamps, `edited` markers, conversation list timestamps, and drawer version badge.

### Named Rules
**The Tabular Time Rule.** `labelMedium` and `labelSmall` enforce `fontFeatureSettings = "tnum"` so timestamps, message counters, and receipt rows align without horizontal jitter during live updates.

## Layout

safeMess runs edge-to-edge (`enableEdgeToEdge()`, `Scaffold` `contentWindowInsets = WindowInsets(0, 0, 0, 0)`) and consumes `statusBarsPadding()`, `navigationBarsPadding()`, `imePadding()`, and `displayCutout` horizontal insets directly per screen so content flows behind translucent system bars while controls stay clear of hardware cutouts and keyboards.

- **Auth Screen:** Vertically and horizontally centered scrollable column constrained to `420dp` max width, `24dp` outer padding, `20dp` section spacing, and `12dp` field spacing.
- **Chats List (`ChatsScreen`):** Top `50dp` search pill with `16dp` horizontal and `10dp` vertical margin above a full-bleed `LazyColumn` of `74dp` min-height contact rows (`16dp` horizontal / `10dp` vertical padding) and `96dp` bottom list padding to clear the anchored bottom-end Extended FAB (`16dp` inset).
- **Navigation Drawer (`DrawerMenuContent`):** `310dp` `ModalDrawerSheet` width, edge-swipe gestures active only on the root Chats screen (`AppScreen.PEOPLE`), scrolling action column above a pinned footer divider and `Log out` item.
- **Conversation Thread (`ChatScreen`):** `64dp` min-height top app bar + optional collapsible search pill (`48dp`) + optional pinned message strip; `LazyColumn` thread with `10dp` horizontal/vertical padding, `7dp` top gap between sender groups, `2dp` gap within same-sender bursts, and `312dp` max bubble width (`160dp–260dp` width, `320dp` max height for image media); docked multi-line composer (`46dp–140dp` height, up to 5 visible lines) riding directly above the IME keyboard.
- **Touch Target Floor:** All icon buttons, detail rows, UID copy bars, and reaction chips maintain a `48dp` minimum interactive footprint.

### Named Rules
**The Inset Hairline Rule.** Conversation list dividers (`0.5dp`) start at `80dp` (`16dp` row padding + `50dp` avatar + `14dp` gap) so lines begin directly under contact text and never slice beneath circular avatars.

## Elevation & Depth

Depth is expressed through flat Material 3 tonal layering rather than drop shadows or card outlines. Modal sheets (`surfaceContainerLow`), docked bars (`surfaceContainer`), and interactive pills (`surfaceContainerHigh`) step cleanly above the base `#ffffff` / `#0e1621` canvas without strokes.

### Shadow Vocabulary
- **Chat Bubble Micro-Lift** (`shadowElevation: 0.5.dp`, `tonalElevation: 1.dp` incoming / `0.dp` outgoing): Subtle physical separation lifting incoming bubbles above the tinted `chatCanvas`.
- **Top App Bar Tonal Lift** (`tonalElevation: 1.dp` on `surfaceContainer`): Anchors the active peer header above scrolling thread messages, closed cleanly by a `0.5dp` hairline divider.
- **Media & Overlay Scrims** (`rgba(0, 0, 0, 0.56)` pill / `rgba(0, 0, 0, 0.94)` lightbox): Guarantees white timestamp legibility over bright photos and isolates full-screen image inspection.
- **Native Platform Floating Layers**: `ExtendedFloatingActionButton`, `SmallFloatingActionButton` (scroll-to-bottom), `ModalBottomSheet`, `ModalDrawerSheet`, and `AlertDialog` use native Material 3 elevation defaults.

### Named Rules
**The No-Border Layering Rule.** Never wrap chat rows, auth forms, or setting groups in `1dp` stroked cards; establish containment solely through `surfaceContainer*` tonal steps and `0.5dp` inset hairlines.

## Shapes

The shape system balances soft pill affordances for navigation/actions against crisp, directional geometry for grouped conversation streams:

- **Asymmetric Grouped Bubbles:** Outer corners round to `18dp`; consecutive messages from the same sender tighten touching inner edges to `5dp`; the final bubble in a burst anchors a `4dp` sharp bottom-inner tail corner (`bottomEnd` for outgoing, `bottomStart` for incoming). A reply attachment starts a fresh visual group.
- **Nested & Form Radii:** Quoted reply blocks inside bubbles use `10dp` corners (`2dp` radius on the `3dp` vertical accent bar); `OutlinedTextField` inputs and inline image thumbnails use `14dp` (`12dp` in server endpoint alert); the Extended FAB and security banner surface use `16dp`; the Auth screen lock badge uses `22dp`; the docked composer pill and primary modal sheet actions use `24dp` (`26dp` on the `52dp` Auth CTA).
- **Full Circles (`CircleShape`):** Avatars (`32dp` header, `40dp` chat bar, `50dp` list row, `58dp` security sheet, `62dp` drawer), online presence dots (`10dp–14dp` with `2dp` surface cutout border), top search pill, reaction chips, date separator pills, send button (`42dp`), document icon badge (`40dp`), and scroll-to-bottom button.

### Named Rules
**The Asymmetric Tail Rule.** Only the final bubble in an uninterrupted same-sender sequence drops its bottom-inner corner to `4dp`, visually chaining multi-message bursts into a single conversational turn.

## Components

### Buttons
- **Shape:** Full pill (`26dp` radius at `52dp` height on Auth CTA; `24dp` radius at `48dp` height on Add-by-UID sheet; native Material 3 pill on dialog/sheet buttons) and `16dp` squircle on the `56dp` Extended FAB.
- **Primary:** `sapphire-primary` fill with `on-sapphire` `labelLarge` text (`AuthScreen`, sheet confirm actions); `sapphire-container` fill with `on-sapphire-container` text on the Extended FAB.
- **Motion / State:** The Extended FAB automatically collapses from icon+label to icon-only once the chat list scrolls past item 0 offset 40px. The composer send circle (`42dp` inside `48dp` target) scales via spring (`DampingRatioMediumBouncy`) from `0.92f` (disabled `surfaceContainerHighest`) to `1.0f` (`primary`) when draft text is non-blank.
- **Secondary / Ghost:** `OutlinedButton` (copy own `@username` in empty state, Block/Report actions in `PeerSecuritySheet`, `"Close"` in security sheet) and `TextButton` (`"Advanced"`, `"Self-hosted server URL"`, `"Cancel"`, `"Later"`).

### Chips
- **Style:** `CircleShape` pills (`4dp 9dp` padding) displaying an emoji (`13sp`) and `labelMedium` count.
- **State:** Unselected chips sit on `surfaceContainerHigh` with `onSurfaceVariant` text; active chips (user reacted) switch to `primaryContainer` / `onPrimaryContainer` and animate scale to `1.05f` using `Spring.DampingRatioMediumBouncy`. Long-press opens a `ModalBottomSheet` with a 6-emoji quick-reaction strip (`44dp` circles inside `48dp` targets).

### Cards / Containers
- **Corner Style:** Asymmetric `18dp`/`5dp`/`4dp` for message bubbles; `16dp` for the Peer Security E2EE notice banner; `24dp` top corners (Material 3 default) for `ModalBottomSheet`s (`surfaceContainerLow`).
- **Background:** Outgoing bubbles use `primaryContainer` (with `14%` primary lerp in dark); incoming bubbles use `surfaceContainerLowest` in light (`#ffffff`) and `surfaceContainerHigh` (`#1e2b39`) in dark.
- **Shadow Strategy:** `0.5dp` `shadowElevation` on bubbles; zero stroke borders.
- **Internal Padding:** `12dp` horizontal / `8dp` vertical on text & file bubbles; `4dp` perimeter padding around image media (`14dp` clipped image).

### Inputs / Fields
- **Style:** Auth and sheet inputs use `OutlinedTextField` with `14dp` corner radius; inline search (`ChatsScreen`, `ChatScreen`) and the multi-line message composer (`ChatScreen`) use borderless `BasicTextField` inside `CircleShape` or `24dp` `surfaceContainerHigh` pills.
- **Focus:** `SolidColor(MaterialTheme.colorScheme.primary)` cursor and Material 3 active outline focus indicator on `OutlinedTextField`s; search and UID sheets auto-request focus on open.
- **Composer Behavior:** Multi-line composer expands vertically from `46dp` to `140dp` (`maxLines = 5`), flanked by a `48dp` attachment icon button and the `48dp` spring-animated send button, with an animated reply/edit context banner sliding directly above it.

### Navigation
- **Top Search Pill Bar (`ChatsScreen`):** `50dp` min-height `CircleShape` bar on `surfaceContainerHigh` housing a `48dp` menu/back trigger on the left, clickable `"safeMess"` search trigger + `20dp` search icon in the center, and `32dp` user `AvatarCircle` on the right.
- **Chat Top App Bar (`ChatScreen`):** `64dp` min-height `surfaceContainer` bar with `48dp` back arrow, clickable `40dp` peer avatar + two-line title/status block (opens `PeerSecuritySheet`), search toggle, and primary-tinted lock icon, followed by collapsible search pill and `28dp`-accented pinned message bar.
- **Modal Navigation Drawer (`DrawerMenuContent`):** `310dp` sheet (`surfaceContainerLow`) topped by a `surfaceContainerHigh` header band containing `62dp` avatar (with online dot), quick Light/Dark toggle button, username, and monospace UID copy pill; followed by Material 3 `NavigationDrawerItem`s, a `Notifications` `Switch`, a 3-way `Auto / Light / Dark` `SingleChoiceSegmentedButtonRow`, and an error-tinted `Log out` footer item.

### Signature Components
- **`AvatarCircle`:** Circular user photo (decoded Base64) or deterministic 8-hue initial badge (`40%` of diameter in SemiBold white), optionally sporting a bottom-end online green dot (`27%` diameter clamped `10dp–14dp`) ringed with a `2dp` cutout matching its host surface.
- **`DeliveryTickIcon`:** Compact `14dp–15dp` vector check (`Check` for sent, `DoneAll` for delivered/seen) tinted `metaFg` by default and `primary` (or `#8ce99a` over photos) when `seenAt != null`.
- **`SheetDetailRow`:** `48dp` min-height two-column key-value row (`38%` label / `62%` value) supporting monospace formatting and one-tap clipboard copy with a `16dp` copy icon.

## Do's and Don'ts

### Do:
- **Do** use `MaterialTheme.colorScheme` and `LocalMessengerColors.current` so every screen honors both Android 12+ Dynamic Color and the Light / Obsidian-Slate Dark theme switch.
- **Do** keep `48dp` minimum touch targets on every icon button, copyable detail row, reaction pill, and drawer action.
- **Do** express conversational grouping through asymmetric bubble corners (`18dp` outer, `5dp` stacked inner, `4dp` final tail) and `2dp` vs `7dp` vertical gaps.
- **Do** apply `fontFeatureSettings = "tnum"` on timestamps and counters, and `FontFamily.Monospace` on UIDs, key fingerprints, and inline `` `code` `` spans.
- **Do** use `SafeMessIcons` (`ImageVector`) for all UI chrome icons and reserve emoji strictly for user message content and message reactions.

### Don't:
- **Don't** add `1dp` box borders or card outlines around chat rows, auth forms, or message groups; rely on `surfaceContainer*` tonal stepping and `0.5dp` inset hairlines.
- **Don't** stretch `HorizontalDivider` under contact avatars in the chat list; always inset `80dp` (`padding(start = 80.dp)`) to align with the contact title.
- **Don't** surface cryptographic details (fingerprints, AES-GCM specs, server URLs) on the main conversation list; keep them inside `PeerSecuritySheet`, `MessageInfoBottomSheet`, and the drawer.
- **Don't** hardcode screen-level top/bottom spacing in place of `statusBarsPadding()`, `navigationBarsPadding()`, `imePadding()`, and `displayCutout` insets.
- **Don't** exceed `312dp` max width on chat bubbles or `420dp` max width on the auth form so line lengths stay comfortable across phones and landscape orientations.
