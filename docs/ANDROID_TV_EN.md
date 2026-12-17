# Aniko on Android TV and Google TV

[Русская версия](ANDROID_TV.md)

Aniko supports the TV form factor in the same Android app: no separate TV APK or manual mode switch
is required. Android TV/Google TV reports the television UI mode, and Aniko replaces its phone layout
with a fullscreen 10-foot interface featuring a dark theme, large controls, and remote navigation.

> **Status.** The TV interface is implemented in the current codebase and is being prepared for a
> release after v0.6.0. Public v0.6.0 already includes Glint integration, but not the new fullscreen
> TV interface. Until the next release is published, you can build the TV version from source.

## What works

- **Home:** a cinematic hero banner, continue watching, new episodes, trending titles, and personalized
  horizontal rails.
- **Catalog:** search using the system on-screen keyboard, All / New tabs, and an adaptive poster grid
  with a clearly visible focus indicator.
- **Title details:** synopsis, rating, favorites and watch lists, voice-over → source → episode selection,
  watched markers, and related / recommended titles.
- **Player:** fullscreen playback, remote controls, voice-over and quality panels, resume from the saved
  position, and episode navigation.
- **Sign-in:** username and password or QR sign-in confirmed on an Android phone.
- **Glint:** continue watching, history, favorites, and new episodes on the compatible launcher's home
  screen.

The first TV-specific stage focuses on the main “find a title → choose an episode → watch” path. Other
sections still use Aniko's shared adaptive screens and will receive dedicated TV polish in later stages.

## Installation and launch

Requirements match the regular Android version: **Android 8.0+ (API 26)** on a device recognized by
the system as Android TV or Google TV.

### From a published release

Once the TV interface is included in a release, install the regular `aniko-vX.Y.Z-android.apk`: the
same file supports phones and TVs. On TV, Aniko appears on the home screen through its
`LEANBACK_LAUNCHER` and TV banner.

### From source

```bash
./gradlew :composeApp:assembleDebug
adb install -r composeApp/build/outputs/apk/debug/composeApp-debug.apk
```

Open Aniko from the TV home screen after installation. The same APK still shows the regular adaptive
interface on a phone.

## Remote controls

| Button | Action |
|---|---|
| D-pad arrows | Move focus between sections, posters, and buttons |
| D-pad center / OK / Enter | Open the selected item or activate the action |
| Back | Go back; in the player, dismiss a panel or leave playback |
| Long-press OK on an episode | Mark the episode watched / unwatched |
| Menu on an episode | Toggle the same watched state |
| Play / Pause / Play-Pause | Play, pause, or toggle playback |
| Fast Forward / Rewind | Seek 10 seconds forward / backward |
| Next / Previous | Next / previous episode when available |

In the player, arrow keys primarily move focus through the on-screen controls. Hardware media buttons
work regardless of which button currently has focus.

## QR sign-in on TV

QR sign-in avoids entering a username and password with the remote. It requires an **Android phone
already signed in to Aniko**; scanning from an iPhone is not supported at this stage.

1. Connect the TV and Android phone to the same Wi-Fi network.
2. On the TV sign-in screen, choose **“Sign in with QR code.”**
3. On the phone, open **Aniko → Settings → Sign in on TV** and grant camera access.
4. Point the phone camera at the QR code on the TV.
5. Compare the six-digit code on both screens and tap **“Confirm sign-in”** on the phone.
6. Wait for the TV to open Home automatically. The session persists after a restart.

The QR code is valid for **120 seconds** and can be accepted only once. If it expires, choose
**“Refresh QR code”** on the TV and scan again. Username/password sign-in remains available.

### QR sign-in security

- The QR code contains the TV's local address, a one-time session ID, encryption key, expiration time,
  and confirmation code. **It contains neither the Anixart password nor the session token.**
- The phone displays the confirmation code and sends data only after explicit user confirmation.
- The current session token travels directly from phone to TV over local TCP inside AES-GCM; pairing
  does not use a separate backend.
- The TV validates the protocol version, expiration, confirmation code, and one-time use. Replaying the
  same offer is rejected.
- TV responses contain only an operation status, never the token, key, or internal error details.

If the TV cannot be reached, make sure both devices are on the same network. Guest Wi-Fi and router
client-isolation modes may block local connections between the phone and TV.

## Glint launcher integration

[Glint](https://github.com/ArkHak/glint) is a separate lightweight Android TV home screen. It is
optional: Aniko's TV interface works independently without it. Install Glint and Aniko on the same TV
device and sign in to Aniko. The launcher can display four feeds:

| Feed | What opens |
|---|---|
| Continue | The unfinished episode with its local position and saved favorite voice-over |
| History | A title from watch history |
| Favorites | A saved title |
| New episodes | A title from episode notifications or one with unwatched episodes |

Selecting a card uses an `aniko://release/…` link, so Glint opens the requested title or episode directly
in Aniko. Feeds refresh while using Aniko and when Glint requests them; a feed refresh failure does not
interrupt playback. The saved feed snapshot is cleared on sign-out.

Aniko exposes **read-only cards** to Glint: its provider accepts requests only from the
`tv.glint.home` package. Neither the session token nor the password is exposed through this interface.

## Current limitations

- Not every secondary section has a dedicated TV screen yet; the first stage prioritizes discovery and
  playback.
- QR pairing requires an Android phone and a reachable local network; it is not Internet-server sign-in.
- As on regular Android, quality, subtitle, and audio-track capabilities depend on the video source.
- The main UI has been verified on an Android TV API 34 emulator at 1920×1080; physical TVs and remotes
  from different manufacturers still require final acceptance before release.

## For developers

- Form-factor detection: `shared/player/.../AndroidTv.*.kt`, using Android's
  `Configuration.UI_MODE_TYPE_TELEVISION`.
- TV screens: `composeApp/src/commonMain/kotlin/com/aniko/app/feature/television/`.
- QR sign-in and scanner: `composeApp/src/.../feature/pairing/`; the shared protocol model lives in
  `shared/data/src/commonMain/kotlin/com/aniko/data/pairing/`.
- The manifest declares `LEANBACK_LAUNCHER`, a TV banner, and optional `leanback` / `touchscreen`
  features, keeping one APK compatible with phones and TV boxes without cameras.
- Glint: `GlintProvider.kt`, `GlintFeeds.kt`, and `content://com.aniko.app.glint/feeds`.

See [DEVELOPMENT_EN.md](DEVELOPMENT_EN.md) for builds and shared quality checks.
