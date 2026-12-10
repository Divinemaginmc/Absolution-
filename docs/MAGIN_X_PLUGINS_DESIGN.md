# Plugin interface

The approved HTML concepts in `prototypes/maginx/plugin-concept/` are the visual direction for the Android Plugins screen. Android keeps the existing plugin host and external Termux integration: Installed, Discover, Skills, Add and Codex are still separate sections. The compact installed cards retain enable switches, statuses and access to details. Discover keeps catalog filters, registry search, installation and example actions. Detail retains settings, sign-in/out, refresh, tools and confirmed removal. Skill toggles and exact-rule expansion, Add's preview/import flow and Codex tool actions are unchanged in purpose.

On Add, tapping an example now fills the input without automatically contacting its source; Check is explicit. A real check can contact the source, and compatibility/permissions vary. The UI supports light and dark themes. The mockups use sample data and are not screenshots of an actual account.

A test APK should be installed only after backing up chats; a failed signature match is not a reason to uninstall. It is built with a public debug-only key when the release key is unavailable. Emulator checks cannot verify a particular physical phone, Google account, remote plugin server or Termux installation.
