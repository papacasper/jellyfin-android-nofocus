# Jellyfin Android (nofocus)

[Jellyfin for Android](https://github.com/jellyfin/jellyfin-android) with one behavior change: **video keeps playing at full volume during phone calls** instead of pausing.

Stock Jellyfin lets ExoPlayer manage audio focus, so a phone call pauses the video until the call ends. This build handles focus the way TikTok's feed player does (read from TikTok 47.1.4): it asks for plain media focus, and when focus is lost it **never pauses** and keeps the player at its own full volume (restored as-is when focus returns). There is no call detection, audio rerouting or audio-type switching, which is what made earlier revisions glitchy.

While the player is open, the volume keys always change the media volume in fifteenths, with the player's own volume indicator instead of the system panel. Like TikTok, this does not check for a call, so during a call the keys keep controlling the video instead of the call volume.

## Install

Download the APK from [Releases](../../releases). It installs as `org.jellyfin.mobile.nofocus`, next to the stock app, with its own login and settings. Releases are signed release builds (minified) with a fixed key, so each new release updates over the previous one.

## How it stays up to date

This branch holds only the changes, not the Jellyfin source:

- `patches/` — the patch series applied on top of upstream (`git am` on the upstream tag)
- `.github/workflows/sync-build.yml` — the build recipe. GitHub Actions is disabled for this repository (no hosted CI), so releases are built and published locally with the same steps: apply the patches to the newest stable upstream tag, `./gradlew :app:assembleProprietaryRelease -Pjellyfin.version=<tag>.<N>` with the release key, and publish release `<tag>.<N>`, where N is the number of commits touching `patches/`.

## Changes

1. `MediaExtensions.kt`: ExoPlayer audio focus handling turned off; `app/build.gradle.kts`: app ID suffix `.nofocus`.
2. `app/build.gradle.kts`: `.nofocus` suffix for release builds too.
3. `VersionUtils.kt`: version code = upstream code × 100 + patch revision.
4. `VersionUtils.kt`: version name as four numbers (`2.7.3.N`) for Obtainium.
5. New `TikTokAudioFocus.kt`, wired into `PlayerViewModel.kt`: legacy `requestAudioFocus(STREAM_MUSIC, AUDIOFOCUS_GAIN)`; on any loss the player volume is saved and kept at `saved × 1.0` (no pause), restored on gain. `MainActivity.kt`: volume keys step `STREAM_MUSIC` by max/15 with `FLAG_REMOVE_SOUND_AND_VIBRATE` while the player is open; `PlayerGestureHelper.kt` / `PlayerFragment.kt`: show the player's volume indicator.

Only the native video player is changed. Licensed under GPL v2 like upstream.
