# میری سنو — Meri Suno

**Meri Suno** is an Urdu-first Android communication assistant prototype. It is designed to make conversations easier between people who communicate using gestures and people who do not know sign language.

## First prototype

- Simple, large-button Urdu interface.
- User-provided Gemini API key, stored only in the app's private preferences.
- Camera preview and user-triggered photo capture.
- Experimental Gemini image interpretation (one still image, not continuous sign-language translation).
- Gemini native text-to-speech output; Android's built-in TTS engine is not used.
- Minimum Android version: Android 7.0 (API 24).

## Important accuracy notice

This first build is **not a trained Pakistan Sign Language (PSL) translator**. A single image cannot reliably capture motion, facial expression, grammar, or context. AI output can be wrong. The interface must show uncertainty and should not be used for emergency, medical, legal, or other high-stakes communication. A proper PSL recognizer requires licensed, representative, labelled video data and testing with PSL users.

## Build

GitHub Actions builds a debug APK on each push to `main`. Open the repository's **Releases** page to download the latest test APK.

## API key and privacy

Create a Gemini API key in Google AI Studio and add it inside the app. Never commit an API key to this repository. When the user taps **اشارہ سمجھیں**, one compressed camera photo is sent to Google's Gemini API over HTTPS for analysis. No continuous video is uploaded.

## Project credit

Made By Qasim Mirza
