# InstaDM experimental integration

This is an opt-in, **read-only experimental implementation**, separate from Zernio. It is not a finished messaging connector. No send operation is exposed. No real Instagram login, inbox, group, phone install or account restrictions have been tested.

## Current implementation

The Android app can supply a local session to the native reader when built with the optional pinned InstaDM core. The installed plugin has a connect button only if the core exists, Android is 9+ and the plugin is on. The login page is in a non-exported activity in a separate process with a separate WebView data directory; cookies never enter model tool arguments, intents, plugin settings or logs. The user must tap to capture a session after login. The captured copy is encrypted with Android Keystore AES-GCM and placed in no-backup storage. Users can delete the local session; uninstall also deletes the encrypted copy. Local deletion is not server-side revocation. Zernio remains independent.

The normal MAGIN X build **does not include the core**, so it cannot connect or sign in. A core-enabled build requires `-PinstaDmAar=/absolute/path/igcore.aar`, built from upstream GoldRift/InstaDM at `58362f7e5ba498815726a18f22d08f94360d8939`. The CI probe builds a temporary AAR and does not publish a combined APK. AGPL-3.0 and transitive license/source distribution obligations must be reviewed before publishing one.

The WebView attempts to clear its own cookies and storage on exit/start. Android may terminate the process before cleanup; the isolated WebView's own data can persist on device until next startup or app data removal. It is separate from the encrypted captured session and is not included by MAGIN X's backup rules. WebView login may not work with Instagram challenges. A saved session is not proof of successful authentication. Rotated cookies are not yet persisted, so sign-in may expire. This experimental login and isolation have not had a security audit.

The plugin switch blocks new calls, including stale tool-list snapshots, but cannot cancel a request already in flight. Uninstall blocks new calls. No guaranteed reliability or bypass of Instagram rules is claimed.

## Testing and remaining work

`.github/workflows/instadm-integration-probe.yml` builds the pinned upstream AAR and runs unit and Android emulator tests with fake credentials and networking disabled during the emulator test. It does not test an Instagram account. Check the workflow result before relying on changes.

Before a real phone test: complete license review and deliver an appropriate core-enabled APK; audit/test WebView lifecycle, abrupt termination, logout, account changes, session rotation and error handling. Verify package/signing key before upgrading; do not uninstall to solve a signature mismatch without backing up. On a disposable account, open Plugins → Discover → Experimental → InstaDM, enable it, open details and connect on-device. Never paste credentials in chat. Then request a read and compare it with Instagram, switch off and confirm subsequent reads refuse, and check Zernio remains enabled. In-flight calls can finish. Treat all results as unverified until actually tested.

Sending remains deliberately absent. It requires a tested, short-lived, single-use approval bound to the chat, account, exact thread, recipient and entire message, with ambiguity/staleness rejection and no automatic retry after uncertain outcomes. The existing general confirmation is not equivalent. Do not claim that replying with OK sends until this is implemented.
