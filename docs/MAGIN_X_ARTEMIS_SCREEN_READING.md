# Optional ARTEMIS screen reading

MAGIN X can use the separately installed Google ARTEMIS accessibility helper for phone screen hierarchies. It is **off by default**. Termux and the helper must run on the phone being controlled; wireless ADB must also be connected. The benchmark helper is not bundled or installed by MAGIN X.

1. Install the ARTEMIS helper separately (the phone-only benchmark installs the pinned version when explicitly requested).
2. Manually enable **ARTEMIS Accessibility Helper** in Android Accessibility settings. This grants the helper access to the screen and other accessibility capabilities; Android retains control of this permission.
3. In MAGIN X → Termux → Phone, turn on **Use ARTEMIS helper**, then Connect. Screen contents used for a task can be sent to the configured AI provider.
4. Run Speed Lab to see whether an ARTEMIS screen read succeeds. If unavailable, unauthorized, empty or malformed, MAGIN X falls back to ADB. Taps, typing and the other actions still use ADB. A fast read does not prove equivalent screen coverage or a faster end-to-end task.

Turning the MAGIN X switch off prevents new helper reads by its phone server. It does **not** disable the separate Android service. Stop latches MAGIN X phone tools off until Connect, but the helper remains enabled in Android; disable it in Accessibility settings to revoke its access. MAGIN X does not intentionally replace a token already owned by another helper client. Since the helper's token API has no atomic claim operation, independent clients must not start sessions concurrently. The token is stored privately in Termux for reattachment; disabling the Android service resets the helper's in-memory token.

The device benchmark measured median screen reads of 2,632 ms with ADB and 24 ms with ARTEMIS on one screen, with different element counts (14 vs 63). This is not a full-agent comparison. Automated tests cannot establish behavior on every phone or screen.
