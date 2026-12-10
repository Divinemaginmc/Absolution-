# InstaDM experiment: integration stage 1

This is an **unfinished, opt-in, read-only integration**, not a replacement for Zernio. The plugin listed under Plugins → Discover → Experimental has two tool definitions; normal builds have no InstaDM core or Instagram sign-in configured. Installing it cannot connect, read, or send. Tool calls return a clear not-connected error. The tool interface does not accept credentials. The model cannot invoke a send operation through this connector.

## Switch and limitations

Plugins → Installed → InstaDM (experimental) → toggle off blocks subsequent calls, including calls made with an old tool-list snapshot. Uninstall also blocks those stale calls. It does not disable Zernio. A call already in progress at the instant of switching off may finish; the switch does not guarantee cancellation or undo a completed action. This first stage has no live Instagram session and no network client attached.

## What is built

- A read-only adapter matching the gomobile client from GoldRift/InstaDM at commit `58362f7e5ba498815726a18f22d08f94360d8939`, plus a fake-reader test seam.
- An optional `-PinstaDmAar=/absolute/path/igcore.aar` Gradle build input, used exclusively in the isolated CI probe. Ordinary app builds do not bundle this library.
- Unit tests for opt-in behavior, disconnected status, the switch with stale tool lists, removal, exact thread IDs, input bounds and error redaction. The Android probe compiles the pinned core and checks its actual binding with fake cookies and a request rejected before networking. No Instagram account is contacted.

## Still required before a phone/live test

1. Review AGPL-3.0 and all transitive dependency licenses, app distribution/source-offer obligations, notices and owner approval before distributing a combined APK. The upstream source and license are at https://github.com/GoldRift/InstaDM/tree/58362f7e5ba498815726a18f22d08f94360d8939; the build script and pinned inputs are in `.github/workflows/instadm-integration-probe.yml`. This document is not a legal conclusion or a substitute for compliance.
2. Implement explicit, user-initiated Instagram login and encrypted Android Keystore/no-backup session storage, including safe cookie rotation, account switching, logout/deletion, and no credential exposure to models/logs/backups. Assess WebView cookie isolation before choosing a login method.
3. Integrate the reader and lifecycle with the switch, then test on a disposable account. Instagram may challenge/restrict an account; group access and reads remain unverified.
4. Sending is deliberately absent. Before adding it, bind each exact full draft to a concrete account, thread, recipient and chat; use short-lived, single-use app-controlled approval, reject ambiguous/stale/mismatched drafts, and never retry an uncertain send automatically. The existing chat skill and optional generic confirmation are not that gate.

## Phone test when a suitable build exists

Do not try to sign in or paste session cookies into the current placeholder. After a later secure-login build is delivered: back up MAGIN X data; verify the signing key/package before upgrading (do not uninstall if signatures differ). Start with a disposable Instagram account. Install the experimental connector, sign in only inside its dedicated UI, and request an inbox read followed by a specific group read. Compare results to Instagram; do not assume an empty list proves no messages. Toggle InstaDM off and repeat the read: it must refuse without a new request. Confirm Zernio is still enabled. If access fails or behaves like phone control, leave the switch off; do not send any message until a separate tested approval flow exists.
