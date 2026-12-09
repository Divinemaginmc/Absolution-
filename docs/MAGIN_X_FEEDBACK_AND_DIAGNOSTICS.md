# MAGIN X feedback and troubleshooting

Settings → Help improve MAGIN X has a bug report and feature request. Sending is explicit. The server receives the entered text, report type, app version, installation ID, and (when signed in) the associated account; it does not attach conversations or logs. Don't include passwords or sensitive information. Reports are visible to the owner in the app's Owner console and can be marked done. They use the existing `mx_report` RPC and are limited by the server to 20 per install per hour. A failed send leaves the description in the dialog for retry.

## Google sign-in

The app uses Credential Manager with a **web** OAuth client ID. The `maginx-auth` server must allow that same ID in its `MX_GOOGLE_CLIENT_IDS` secret, and the Android OAuth registration must cover the app package and signing certificate. Do not paste tokens or secret values into bug reports. A mismatch error now explicitly points to the app/server configuration; a Google developer-configuration error can also be a package/certificate mismatch. This change does not configure Google Cloud or prove that the currently deployed secret matches the APK.

For this project's public debug-only test key the package is `com.absolute.maginx` and certificate SHA-1 is `75:EF:91:2E:AE:62:79:0C:C6:B5:20:06:0C:E7:91:2C:E5:FF:36:50`. Production and other installed builds may use different certificates. Check the actual APK signer before changing OAuth registrations. Test on the affected device, noting whether the failure appears before or after the Google account picker and its exact non-sensitive error.

## Termux

Clipboard and IME text are no longer interpreted as named special keys (such as `ENTER`). A failed PTY input delivery stops queued input and warns that delivery is uncertain instead of silently swallowing errors; it is not automatically retried because it may already have reached the shell. Check the terminal before resending, and reopen the session. The intermittent duplicate-paste issue has not been reproduced or established as fixed: if it persists, report the keyboard model, Android version, whether the keyboard or MAGIN X paste button was used, and steps to reproduce without sharing private clipboard data.
