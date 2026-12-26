<div align="center">

<img src=".github/logo.svg" width="128" alt="Sonara logo">

# Sonara

System-wide audio effects for Android 14 and newer, without root and without screen capture.

</div>

Sonara uses `DynamicsProcessing`, an audio effect built into Android. It shapes sound inside the phone's own audio system, so it never records or reads what you play.

> **Status:** early version, tested on the Nothing Phone (3) running Nothing OS 5.0 (Android 17). Other phones and Android versions may behave differently.

<table>
  <tr>
    <td align="center"><img src=".github/screenshots/simple.png" width="160" alt="Simple view with a gain slider, sound curve and presets"><br>Simple view</td>
    <td align="center"><img src=".github/screenshots/effects.png" width="160" alt="Loudness, de-esser, reverb and widening controls"><br>Effects</td>
    <td align="center"><img src=".github/screenshots/advanced.png" width="160" alt="Advanced view with an equalizer curve"><br>Advanced view</td>
    <td align="center"><img src=".github/screenshots/presets.png" width="160" alt="Presets page with starred presets"><br>Presets</td>
    <td align="center"><img src=".github/screenshots/expressive.png" width="160" alt="Simple view in the Expressive look, in light blue"><br>Expressive look</td>
  </tr>
</table>

<table>
  <tr>
    <td align="center"><img src=".github/screenshots/widget-nothing.png" width="400" alt="Wide widget with the current preset, bypass and power buttons, and three presets, in small capitals on gray"><br>Widget, Nothing-inspired look</td>
    <td align="center"><img src=".github/screenshots/widget-expressive.png" width="400" alt="The same widget with a wide, heavy title on near black"><br>Widget, Expressive look</td>
  </tr>
</table>

## What it does

- **Simple view:** presets, an overall gain slider, and Bass, Clarity, Vocals and Loudness controls in dB, up or down from the middle, each with several modes, plus Dynamic bass and a De-esser
- **Advanced view:** parametric EQ (32 filters, per ear if you like), 10-band graphic EQ, preamp with auto headroom, balance, compressor, multiband compressor and limiter
- **Presets:** save, star, rename, reorder and share your own. Switch from Quick Settings or the notification without opening the app
- **Widgets:** a small and a wide one for the home screen. They follow the look you chose, and each wide one can have its own three presets
- **Shortcuts:** hold the app icon to turn effects or quiet listening on or off, or to open Headphones or the blind A/B
- **Preset schedule:** one preset between two times each day, then back to your usual sound
- **Headphone correction:** search over 6,000 models from AutoEq, offline. The correction stays on underneath every preset, and only on those headphones. Turn its strength down to keep some of their own character
- **New headphones:** Sonara offers to set them up the first time they connect
- **Quiet listening:** adds a little bass and treble back as you turn the volume down
- **Reverb and widening:** Room, Hall or Plate reverb, and a wider sound on headphones. Only in Non-Legacy mode
- **Hold to compare:** hold a button under the curve to hear the original sound
- **Imports:** ViPER DDC (`.vdc`), impulse responses (`.irs`, `.wav`), AutoEq parametric and graphic EQ, or a `.zip` of several files
- **Exports:** AutoEq parametric and graphic EQ
- **Speaker presets:** five presets for small phone speakers, including one for high volume
- **Listening tests:** a hearing test that makes an EQ for each ear, and a blind A/B that hides which sound is which
- **Per app and per output:** different presets for apps, and different sounds for speaker, earbuds and so on
- **Safety:** limiter on by default, gradual gain changes, warnings for big boosts, and a quick bypass in the notification and Quick Settings

The hearing test is not a medical test.

## ViPER4Android features compared

Android's built-in effect can change how loud each frequency is, and control loudness over time. It cannot add new sound, delay sound or mix the left and right channels. That decides what is possible here.

### Exact

| ViPER4Android | In Sonara |
|---|---|
| Output volume | Preamp |
| Channel pan | Balance |

### Approximate

| ViPER4Android | In Sonara | What differs |
|---|---|---|
| Equalizer | Graphic and parametric EQ | Same kind of curve, applied in 127 frequency bands. Phase is not reproduced |
| ViPER-DDC | DDC import | The file's tone curve, in the same 127 bands. Phase is not reproduced |
| Convolver | Impulse response import | Tone only. No reverb, echo, timing or stereo effects |
| ViPER Bass | Bass: Natural, Punchy, Subwoofer | Sonara's own EQ curves, not ViPER's processing |
| ViPER Clarity | Clarity: Natural, Ozone, Hi-Fi | Modes with a similar aim, made with Sonara's own EQ curves and no added harmonics |
| Reverberation | Reverb: Room, Hall, Plate | Android's own reverb, so the sound depends on the phone |
| Headphone Surround+ | Widening (headphones) | Android's own effect, simpler than ViPER's. Newer Android versions may drop it |
| FET Compressor | Compressor | Similar controls, different character |
| Playback gain control | Loudness, or the compressor | Evens out volume, but does not aim for a set level |
| Limiter | Limiter | Android's limiter, not ViPER's |
| Speaker optimization | Speaker presets | Sonara's own tuning, not measured for any one phone |

### Impossible with this method

| ViPER4Android | Why |
|---|---|
| Spectrum Extension, Tube Simulator, AnalogX | They add harmonics, which are new sound |
| Field Surround, Differential Surround | Need delay, or mixing of the left and right channels |
| Auditory System Protection (Cure) | Crossfeed mixes the left and right channels |
| Dynamic System | Changes its processing with the music in ways this effect does not offer |

## Install

Download the APK from [Releases](https://github.com/itsyvintsyspider/Sonara/releases) and open it on your phone. Android asks you to allow installs from your browser or file manager the first time.

Releases are signed with this certificate (SHA-256):

```
ae0ac0ebb53d65ee98d259fd3d0ef907528d1675df45cbe816aba3efb3119da5
```

If you built Sonara yourself, save a backup in Settings and uninstall it first. Android does not install a release over a build signed with a different key.

## Set up

The first launch walks you through this and shows what is granted.

1. **DUMP permission:** lets Sonara find audio from apps that do not announce it. Grant it once, in either way:
   - **From a computer:**
     ```
     adb shell pm grant io.github.itsyvintsyspider.sonara android.permission.DUMP
     ```
   - **On the phone:** with [Shizuku](https://shizuku.rikka.app/), using the button in the app
2. **Notifications:** for the status and quick bypass
3. **Run in the background:** so Android does not stop the effects

You can skip any of these. Sonara tells you what will be limited.

## Two modes

| Mode | What it affects | Good to know |
|---|---|---|
| **Legacy** (default) | All sound | Needs no DUMP. Android has deprecated this method, and some phones ignore it |
| **Non-Legacy** | Only apps you choose | Finds more apps with DUMP. Allows a preset per app |

They never run together. **Diagnostics** shows what Sonara actually attached to.

## Report a problem

In the app, open Settings → Diagnostics → **Report on GitHub**. It opens a new issue in your browser with your phone model, Android version and Sonara's report filled in. App names are left out. Issues are public, and you need a free GitHub account.

## Good to know

- Effects can add about 40 ms of delay.
- Turn off other equalizers. Only one app can control this effect at a time.
- Boosts lower the overall volume, because auto headroom makes room for them to avoid distortion.
- Some phones or apps may not work, for example if the phone's maker has changed Android's audio system.

## Build

You need the Android SDK (platform 37.2) and a JDK. It is developed with JDK 25.

```
git clone https://github.com/itsyvintsyspider/Sonara.git
cd Sonara
echo "sdk.dir=/path/to/Android/Sdk" > local.properties
./gradlew test
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. With USB debugging on and the phone connected, install it with `adb install -r` and that path.

The sound maths and `dumpsys audio` parsing are in `core`, which has no Android code and is covered by unit tests. The app is in `app`.

## Privacy

Sonara has no internet permission. Diagnostics stay on your phone unless you share or report them, and you see the text first.

## Credits

**Used in the app**
- [EasyEffects-Presets](https://github.com/JackHack96/EasyEffects-Presets) by JackHack96, © 2018 Matteo Iervasi (MIT): the basis of Speaker Auto Gain, Speaker Perfect EQ and Speaker Boosted. The original "Perfect EQ" and "Boosted" follow [Ziyad Nazem's EQ settings](https://www.ziyadnazem.com/post/956431457/the-perfect-eq-settings-unmasking-the-eq)
- [AutoEq](https://github.com/jaakkopasanen/AutoEq) by Jaakko Pasanen (MIT): the built-in headphone corrections, made from measurements by oratory1990, crinacle, Rtings, Innerfidelity, Super Review and others. Sonara shows who measured each model
- [Shizuku API](https://github.com/RikkaApps/Shizuku-API) by RikkaApps: granting the permission on the phone
- [Jetpack Compose and AndroidX](https://developer.android.com/jetpack) by Google, and [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization) by JetBrains
- Fonts, all under the SIL Open Font License: [Google Sans Flex](https://github.com/googlefonts/googlesans-flex), [Inter Tight](https://github.com/rsms/inter-tight), [Instrument Serif](https://github.com/Instrument/instrument-serif) and [Geist Mono](https://github.com/vercel/geist-font), by their project authors

**Methods and file formats**
- Robert Bristow-Johnson's Audio EQ Cookbook: the EQ filter formulas
- ISO 226: the typical hearing levels used by the hearing test
- AutoEq, credited above: the headphone correction files Sonara imports and exports
- ViPER4Android by ViPER's Audio: the DDC format, and the features compared above

**Ideas and inspiration**
- [EasyEffects](https://github.com/wwmm/easyeffects) by Wellington Wallace: its effects are what the presets above were made for
- Wavelet and [RootlessViPER4Android](https://github.com/alienware377/RootlessViPER4Android) by alienware377: showing what is possible without root. Its README, and that of [Pah-0's version](https://github.com/Pah-0/RootlessViPER4Android), helped with the feature comparison
- Nothing: the design language behind the Nothing-inspired look
- The author of a modified Nothing OS ROM, whose name we do not have: their description of a speaker correction led to Speaker Clean

Sonara contains no code from ViPER4Android, Wavelet, JamesDSP or their forks. It is not affiliated with any project or company named here.

## License

Copyright © 2026 itsyvintsyspider

Sonara is free software under the [GNU General Public License v3.0](LICENSE). You may use, change and share it, but if you share a modified version, you must share its source code under the same license. It comes with no warranty.

The presets, libraries and fonts listed under Credits keep their own licenses.

## AI disclosure

> [!CAUTION]
> **Sonara was built with AI.** Its code, tests and this README were written by Claude, Anthropic's AI model, using Claude Code. I had the idea, directed the work, made the design choices and tested it on a real phone.
>
> AI can make mistakes. The unit tests cover the sound maths and file reading, but not how every phone behaves. Start at a low volume, and review the code yourself before relying on it.
