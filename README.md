# RhymeFlow Android project

## New in this version
- Automatic local saving of each song notebook using Android SharedPreferences.
- Create and switch between multiple song notebooks.
- Responsive layout: editor and word suggestions sit side by side on wider screens and stack on phones.
- Live rhyme, synonym, and antonym lookup while typing.
- Tap a suggestion to replace the final word in the lyrics.

## Build
Open this folder in Android Studio, let Gradle sync, then choose Build > Build Bundle(s) / APK(s) > Build APK(s).
The APK is normally created at `app/build/outputs/apk/debug/app-debug.apk`.

Live word lookups require internet access and use the public Datamuse API. Song text is saved locally on the device.
