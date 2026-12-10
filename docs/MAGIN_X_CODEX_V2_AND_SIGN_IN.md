# Codex v2, plugin concept and Google sign-in

## Codex v2

The owner console Skill creator offers a Codex v2 checkbox. Use the same optional AI question and drafting helper, edit the result, and explicitly publish. Select chat, website builds or both, plus optional activation for every Studio website turn and follow-up. Otherwise activation still requires matching triggers, personas or media switches. New drafts start off by default; each person can enable them in the existing Skills list. These records use the existing remote skill catalog; Each v2 instruction can be up to 8,000 characters, within the app's shared 24,000-character active-skill budget. They are not an executable plugin and do not get their own native Codex tab yet. Phones receive published instructions, so do not include secrets. Safety, truth and the user's own request retain priority.

Instructions may ask for, for example, a relevant car image below each title and restrained animations. They do not themselves obtain car images, provide a renderer or guarantee that a model follows the guidance. An actual source, permission and working renderer must be available for those results. AI questions and drafts use the configured text provider; review them carefully. The console, Edge function and updated Android build must all be deployed before this works end-to-end.

Old Android versions don't enforce v2 scope and truncate instructions to 2,000 characters. Publishing with the default on warns the owner. Leave v2 off by default until phones update; users who manually enable it on older versions can still see it activate beyond the chosen scope.

## Plugin design review

`prototypes/maginx/plugin-concept/index.html` is a mobile HTML proposal using sample data. Tabs and search only filter examples; no connection, installation, auth or system modification happens. Existing Installed, Discover, Skills, Add and Codex capabilities should be preserved during any later Android integration. This is not the Android UI and requires user review and approval before integration.

## Google sign-in

Credential Manager's quick account sheet returned a cancellation to the app in the report, including after the person says they selected an account. The screenshot does not prove why. The Google button now launches the explicit Google sign-in option rather than the quick sheet, and the message no longer asserts that the person cancelled. Genuine cancellation still stops without re-prompting or changing accounts. Only a verified server response establishes a MAGIN X session.

This change cannot register OAuth clients or prove Google sign-in works on a physical phone. Test on the affected device. If it still fails, check Google Play Services and the Google Cloud/Firebase Android OAuth registration for package `com.absolute.maginx` and the signing certificate of the installed build, as well as the web client ID and the server's accepted audience. The public debug-only seed used for the prior test APK has SHA-1 `75:EF:91:2E:AE:62:79:0C:C6:B5:20:06:0C:E7:91:2C:E5:FF:36:50`; release signatures may differ. Never ask the user to send passwords or tokens. Do not uninstall or clear data without backing up chats.
