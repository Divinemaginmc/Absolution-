# MAGIN X HTML interface preview

A standalone, mobile-friendly prototype for reviewing the interface before implementing approved changes in the Android app. Open `index.html` in a browser, or run `python3 -m http.server 8000` in this directory.

The chat, Termux, Google sign-in, owner data, Brain and feedback form are **not connected** to real services. Owner and Brain content is illustrative sample data. The feedback form only demonstrates interaction; it does not save or send text. Navigation, starter prompts and the settings switch work locally in the page. Nothing here changes the Android application or its configuration.

After the design is approved, translate the chosen changes into the existing native Compose screens and connect them to real app functionality. A browser preview does not validate Android-specific behavior such as keyboards, Google Credential Manager or Termux PTY input.

The Website Studio page adds three real, self-contained starter files in `templates/`. The preview and Save HTML links open/download those sample files. The brief box is visual only: it is **not** connected to an AI model and does not generate or modify the starter files.
