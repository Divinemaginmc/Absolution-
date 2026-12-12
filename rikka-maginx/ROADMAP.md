# MAGIN X Next — rebuild plan and acceptance gates

This is an engineering plan, not a claim that these features have shipped. The existing `maginx/` remains the reference implementation and must not be overwritten while Next is experimental.

## 1. Foundation (in progress)

- Reconstruct a pinned, hash-checked Rikka-based tree with our explicit patch. Keep the original MIT notice and RikkaHub AGPL terms, then review provenance of all inherited code/assets and actual dependency notices before distributing.
- Build a debug APK and run it on a network-disabled emulator; test application ID, manifest, onboarding, empty and populated chats, navigation, settings, and light/dark/accessibility settings. The emulator smoke check is only the first of these tests.
- Establish a non-production identity and signing approach. The test build uses dummy Firebase configuration; don't claim Google sign-in works. Its `.next.debug` app ID stores its own data. Never ask users to uninstall or overwrite an existing app to try it.
- Audit Rikka's permissions, embedded providers, update checks, external connections, telemetry, backup and exported services. Keep security-sensitive integrations disabled or unconfigured until understood and tested. The upstream update prompt is disabled in this experiment; other inherited integrations remain unaudited.

## 2. MAGIN X visual system

- Keep the familiar chat-first layout and dark, neutral, blue-accent identity while refining spacing, contrast, hierarchy and mobile responsiveness. Preserve real functions when changing navigation and composer controls.
- Complete fresh launcher/splash, chat home, drawer, model/assistant selection, message actions and settings. Provide light and dark modes, font scaling, screen reader labels, keyboard and landscape/tablet behavior. Test actual screens rather than a mockup.
- Inventory existing MAGIN X assets by origin, rights and usage. Remove unused duplicated branding only after verifying references; keep required third-party notices. Do not copy personal knowledge files or secret-bearing configuration into a new distribution without review.

## 3. Features and migration

- Compare current MAGIN X capabilities with Rikka's existing equivalents; map each feature to keep, adapt, replace or defer. First protect basic conversation, models, MCP approvals and settings, then bring over high-priority plugins, creative tools and account functionality one at a time with tests.
- Build explicit import/export and recovery plans for chats, settings and credentials. Do not silently copy tokens or assume the two packages can read each other's private storage. Show users what is imported and handle conflicts.
- Keep Rikka's Linux/workspace capability optional; no Linux or Termux is needed for Instagram. Review inherited services and permissions before presenting any capability as safe or complete.

## 4. Instagram Inbox port (not started in Next)

- Port the isolated session lifecycle and only then the read-only native connector. Avoid exposing cookies or an unguarded sender to the model. Add fake backend and offline Android tests, then verify actual reading on a phone only with the owner's consent.
- Adapt the current app-owned exact-draft review and same-chat `OK` single-use gate to Rikka's conversation lifecycle and UI. Bind account, complete recipient/thread identity, immutable text, chat and session revision; preflight just before send, consume the approval before dispatch, never auto-retry ambiguous outcomes, and report uncertainty honestly.
- Treat process restarts, session replacement, chat switching, edited previews, group membership and concurrent operations as safety cases. Races with in-flight operations cannot be represented as atomic when they are not. Group sends stay blocked until identity/membership completeness is independently verified.
- Repeat the InstaDM AGPL, source/notice and dependency review for this actual build; no distributable APK or real send is implied by the earlier offline tests of the separate app.

## 5. Release readiness

Run automated unit, fake-client and Android UI regression tests; test low-memory behavior and real devices separately. Review data/credentials, permissions, network behavior and third-party assets; finish corresponding source, license notices and signing checks. Only then consider an explicitly labeled test APK and phone testing.
