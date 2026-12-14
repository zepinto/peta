# Peta

Two truths and a fib, for one phone. On their turn a player says three things about themselves, on topics the phone
gives them: two are true and one is made up. The others have to find the fib, and along the way everybody learns
things they did not know. For 3 to 12 players, in English, European Portuguese and Spanish ("peta" is Portuguese for
a fib).

## How it plays

1. Add the players, choose the packs of topics and how many times each player tells (1, 2 or 3).
2. The phone goes to the teller, who gets three topics ("My first job", "The time I normally go to bed"…), writes
   something about themselves on each and marks the one they made up. A topic can be swapped for another.
3. The three statements are shown in another order. The teller reads them out loud and the others ask questions;
   the fib can be defended.
4. The others guess in one of two ways:
   - **Secret vote**: the phone goes round and each player taps the statement they think is the fib.
   - **With fingers**: on the count of three everybody shows 1, 2 or 3 fingers, and the group taps who was right.
5. Whoever spots the fib scores 1 point. The teller scores 1 point for every player they fooled.
6. When everybody has told, the player with the most points wins; there is also a best fibber and a fib detector.

## The topics

190 topics in three packs, each in the three languages, in `app/src/main/assets/topics/`:

| Pack | Topics | For |
|---|---|---|
| 🌤️ Light | 70 | everyday facts and habits |
| 💬 Deeper | 70 | childhood, firsts, proud moments, odd experiences |
| 🌶️ Spicy | 50 | close friends: embarrassing moments, guilty pleasures |

A topic is three lines and an empty line:

    en: My first job
    pt: O meu primeiro emprego
    es: Mi primer trabajo

To add topics, add blocks to a file; the unit tests check that every block is well formed. The game deals the topics
not seen lately first. What the players write stays on the phone only for their turn and is not stored.

## Build

    ./gradlew testDebugUnitTest assembleRelease     # app/build/outputs/apk/release/app-release.apk

Android 8 (API 26) or later; Kotlin and Jetpack Compose. The release is signed with the debug key, for sharing
among friends. The game needs no permissions and no network.

## Layout

- `Game.kt`: the topics, the players and the rules (`Engine`), free of Android.
- `GameViewModel.kt`: what is on the screen, the sounds, and what is remembered between games.
- `Screens.kt`: the screens. `Kit.kt`, `Fx.kt`, `Theme.kt`, `Sfx.kt`, `Mascot.kt`: the look and the sounds, shared with
  the other pass-the-phone games.
- `Strings.kt`: every text, in English, European Portuguese and Spanish.

## Known limits

- Tried on an emulator only, not yet on a real phone.
- The topics were written with AI models and checked for format, not one by one.
- A game is not saved: closing the app ends it.

## Licences

The Fredoka typeface is under the SIL Open Font License (`licenses/`). Sound effects and music made with ElevenLabs.
