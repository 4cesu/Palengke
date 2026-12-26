# Palengke

A grocery list that adds itself up, and knows what is at home. *Palengke* is Filipino for market.

**[Download the latest version](https://github.com/4cesu/Palengke/releases/latest)**

<p>
  <img src="design/screenshots/list.png" width="250" alt="A shopping list that looks like a receipt, with a running total">
  <img src="design/screenshots/pantry.png" width="250" alt="The pantry, with food to use soon and food running low">
  <img src="design/screenshots/list-dark.png" width="250" alt="The shopping list in the dark theme">
</p>

## What it does

**Shop**
- Type one line, such as "2 kg bangus", and it is on your list
- Your list is a receipt: tick an item and the total goes up, next to your budget
- Shopping mode has larger rows and keeps the screen on
- Several lists, and sharing a list as text

**Know what is at home**
- **Done shopping** moves what you bought to your pantry
- See what to use soon and what is running low, and put it back on your list with one tap
- A reminder two days before food reaches its date, and on the day

**Pay less**
- Remembers what each store charged, and compares per kilo, liter or piece
- Shows the cheapest store you have seen, always with the date

**Optional AI helper**
- Say "sinigang for 6" or paste a message, and get items for your list. It leaves out what is at home
- Uses your own API key from Google Gemini, OpenRouter, NVIDIA NIM, OpenAI, Anthropic Claude or a service like them
- Add several keys: when one has run out or expired, the next one takes over
- Off until you add a key, and nothing changes until you save. Some services charge for use

**Yours only**
- No account, ads or tracking. It works without signal
- Backup file for switching devices, with an optional password

Light and dark themes, for phones, foldables and tablets.

The app uses the internet to check GitHub for new versions, and for the AI helper when you ask it. It then gets what you typed
and the names of your items and pantry food. Keys are encrypted and never part of a backup. Dates are the ones you enter.
Palengke does not know whether food is still safe to eat.

## Install and update

1. On your Android phone or tablet, open the [latest release](https://github.com/4cesu/Palengke/releases/latest)
   and download the `.apk` file.
2. Open it. Android asks you to allow installing from your browser, because Palengke is not on the Play Store.
   Google Play Protect may say it has not seen the app before. Tap **Scan app** and continue when it finds nothing.
3. Later versions install from inside the app: tap **Update** when Palengke says one is ready.

Requires Android 8.0 or newer.

## Switch to a new device

On the old device: **More**, **Back up now**. Move the file to the new device, install Palengke there and
choose **I have a backup**. A forgotten backup password cannot be recovered.

## Built with

Kotlin, Jetpack Compose, Material 3, Room and OkHttp. See [plan.md](plan.md) for the full design.

## Build it yourself

Needs JDK 21 and the Android SDK.

```
./gradlew testDebugUnitTest assembleDebug
```
