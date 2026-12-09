# Android section for https://privacy.mikeconaway.xyz/sideline/

Add this to the policy page as its own section (after the existing sections, before "Contact" works well), and change the
page's "Last updated" date. It covers what's different on Android, so the existing iOS wording can stay as it is.

---

## Sideline for Android

The Android version of Sideline works a little differently from the iPhone version. This section applies to the Android app
and takes the place of the iPhone-specific parts above (Sign in with Apple, account syncing, Live Activities, Home Screen
widgets and iOS speech).

**No account.** The Android app has no sign-in and no account, and nothing is synced to a server. Your followed teams, your
team and your settings are stored only on your device and are deleted when you uninstall the app.

**Scores and images.** To show games, the app requests public scores, schedules, plays and stats from ESPN, and team helmet
images from GitHub. These requests contain only team and game identifiers, never personal information. As with any internet
request, those services can see your device's IP address.

**Listen to the Game.** Plays are read aloud with your phone's built-in text-to-speech. On phones that support it, the
commentary is written by Google's Gemini Nano model, which runs entirely on your device through Google's ML Kit; the plays
and commentary are not sent anywhere.

**Google ML Kit diagnostics.** The ML Kit library used for Gemini Nano sends Google limited diagnostic and usage information,
such as your device model and Android version, the app's version, installation identifiers, performance measurements and
error codes. Google uses it to maintain and improve ML Kit; it is encrypted in transit and is not shared with third parties.
Details: https://developers.google.com/ml-kit/android-data-disclosure. Apart from this, the Android app uses no analytics,
advertising or tracking services.

**Deleting your data.** Because the Android app keeps your information only on your device, uninstalling the app (or clearing
its storage in Android Settings > Apps > Sideline) deletes it.
