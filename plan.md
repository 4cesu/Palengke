# Palengke: plan

The single source of truth for this app. If code and this file disagree, this file wins.
To change a decision, edit this file first, then the code.

Status: **version 1.1.1.** Written 2026-12-26, 1.0.0 finished that day, 1.1.0 (AI) on 2026-12-27. Build order: 2 of 8 (Ipon's utang feature is 3).

## 1. What it is

An Android grocery list that also knows what is at home, what expires soon and which store is cheaper.

**Main loop:** make a list → tick items while shopping → they move to the pantry → low or expiring items come back to the list.

**Why it is worth making:** List, pantry and prices work as one, and it works with no signal inside a store.

## 2. Decisions

"Chosen" = the user picked it. "Proposed" = a default the user can still change.

| Topic | Decision | State |
|---|---|---|
| Name | Palengke | Chosen |
| Icon | Bayong basket, green (`design/icon.svg`) | Chosen |
| Themes | Light and true black dark, with one accent colour. Follows the phone, can be fixed in Settings | Chosen |
| Account | None. Data stays on the device | Chosen |
| Backup | Export and restore from a file | Chosen |
| Screens | All Android sizes: phones, foldables, tablets, portrait, landscape, split screen | Chosen |
| Updates | From inside the app | Chosen |
| Repo and release | Public `4cesu/Palengke`, APK on GitHub Releases | Chosen |
| Currency | One symbol for the whole app, peso by default | Proposed |
| Ulam link | Shares pantry with Ulam only when the user agrees | Chosen |
| Look | A, Resibo (`design/DESIGN.md`) | Chosen |
| Always free | No ads, no tracking | Proposed |
| App ID | `io.github.x4cesu.palengke`. Cannot change after the first release | Proposed |
| Android version | 8.0 (API 26) and up | Proposed |
| Language | English | Proposed |
| Licence | None, same as Ipon | Proposed |

## 3. Rules

Each rule that can be tested gets a test.

1. Money is stored in centavos as whole numbers.
2. Prices are compared only between units that convert, such as g and kg. Never between kilo and piece.
3. Ticking twice never adds to the pantry twice.
4. The same item in the same unit is merged. Different units stay separate.
5. Expiry dates are the user's own entries. The app never says food is safe to eat.

## 4. Features in version 1

### 4.1 Lists
- Several lists, items with quantity, unit and aisle group. Suggestions from past items.
- Large tick targets and a keep-screen-on shopping mode. Undo on every action.
- Running total against an optional budget. Share a list as plain text.

### 4.2 Pantry
- Ticked items can go to the pantry with quantity and optional expiry date.
- "Use soon" and "Running low" groups. Low items can be added to the list in one tap.
- One daily reminder for food that expires soon. Can be turned off.

### 4.3 Prices
- Save price, amount and store. Compares price per kilo, litre or piece.
- Shows the last and lowest price seen per store, always with its date.

### 4.4 Ulam link
- Ulam can ask for the pantry. Palengke shows what will be shared and asks each time.
- Ulam can send missing ingredients. Palengke shows them before adding.

### 4.5 Backup and restore
- One file, `Palengke-2026-12-26.palengke`, with all data and settings. Saved with Android's file picker or shared.
- A password is optional. The app says that a forgotten password cannot be recovered.
- Restore checks the whole file first, shows its date and contents, then replaces everything or nothing.
  A safety copy of the current data is made first.
- A backup from a newer app version is refused with a message to update.
- The app suggests a backup when the last one is over 30 days old. Can be turned off.

### 4.6 In-app updates
- Checks GitHub at most once every 12 hours, and from **Check for updates** in Settings.
- Shows what changed, with **Update** and **Later**. Downloads inside the app with a progress bar.
- Before installing, checks SHA-256, app ID, higher version and same signing key. A mismatch is deleted and explained.
- Android asks the user to confirm. Data is kept. The app works normally without internet.
- Must be in the very first release, or that version can never update itself.

### 4.7 Settings and screen sizes
- Theme, reminders where used, backup, updates, about, and **Delete all data** with confirmation.
- Phone: bottom bar. From 700 dp wide: side bar and two columns.
- Rotating, folding or resizing never loses what is being typed.

### 4.9 AI helper, added in 1.1.0
- AI is off until the user adds a key, and asks only after a tap. It turns a wish or a pasted text into items, without what is in the pantry.
- The answer only fills in a form. Nothing is stored until the user saves it.
- Google Gemini, OpenRouter, NVIDIA NIM, OpenAI, Anthropic Claude, or another service with OpenAI's format. The first
  ready key is asked. A key at its limit rests, an expired one or one without credit is skipped until the user fixes it.
- A key goes only to the service it was saved for, over https, without redirects. It is encrypted with the Android
  Keystore, in its own file, and never in a backup or log. The code is the same as in Sabi.
- Not tested: a real answer from a service. No key was available, so the tests use a pretend one.

### 4.8 Ease of use, added during the build
- One line is enough: "2 kg bangus" fills in the item, amount and unit. About 60 common market items are suggested.
- Items follow the order of a walk through the market. A missing price is filled in from the last one seen.
- **Done shopping** saves prices for the store, moves food to the pantry and clears ticked items in one step.
- Undo takes back only its own change, so items ticked afterwards stay ticked.

## 5. Not in version 1

Barcode scanning, live store prices, shared lists between phones. Also accounts, cloud sync, ads, iOS and Play Store release.

## 6. How it is built

| Part | Choice |
|---|---|
| Language and screens | Kotlin, Jetpack Compose, Material 3 |
| Storage | Room for records, DataStore for settings |
| Reminders | AlarmManager with a restart receiver, where the app has reminders |
| Backup | Versioned JSON. Password: PBKDF2-HMAC-SHA256 and AES-256-GCM, adapted from Ipon |
| Updates | GitHub Releases and PackageInstaller, adapted from Ipon |
| Tests | JUnit, Robolectric, Compose UI tests |
| Versions | Same as MedChime: Gradle 9.4.1, AGP 9.2.1, Kotlin 2.2.10, Compose BOM 2025.10.01, SDK 36 |

**Data**

| Table | Holds |
|---|---|
| `shopping_list` | name, budget, archived |
| `list_item` | list, product, quantity, unit, ticked time |
| `product` | name, aisle group, default unit, low level |
| `pantry_item` | product, quantity, unit, expiry date, source list item |
| `price` | product, store, amount in centavos, quantity, unit, date |

- Database upgrades use tested migrations. Never wipe data on update.
- Android's own cloud backup is off, so data does not leave the phone unnoticed.
- Backup files and anything from another app are size-limited and fully checked before use.

**Permissions:** notifications, run after restart, internet (updates and the AI helper) and install updates.

## 7. Releases and signing

- Tags like `v1.0.0`, file `Palengke-1.0.0.apk`. The version code goes up every release.
- Own signing key in a private folder outside the project, never in the repo. **If it is lost, installed
  copies can never update.** The user keeps two backups.
- The user approved publishing the repo and `v1.0.0` when the app is complete (2026-12-26).
- Commits use GitHub's private no-reply email.

## 8. Phases

Work in order. A phase is finished only when its "Done when" is true.

- [x] **Phase 0: Plan.** Name, icon and plan.
- [x] **Phase 1: Look.** Phone and tablet mock-ups, light and dark, three looks for the main screen.
      *Done when:* the user picks a look, and colours, fonts and spacing are in `design/DESIGN.md`.
- [x] **Phase 2: Setup.** Project, themes, navigation, tests, public repo with README, About text and topics.
      *Done when:* it opens on phone and tablet emulators in both themes.
- [x] **Phase 3: Rules and data.**
      *Done when:* unit, price, merge and double-tick tests pass.
- [x] **Phase 4: Lists and shopping mode.**
      *Done when:* a full shopping trip can be done offline with one hand.
- [x] **Phase 5: Pantry, prices and reminders.**
      *Done when:* ticked items reach the pantry once, and expiry reminders arrive with the app closed.
- [x] **Phase 6: Backup and updates.**
      *Done when:* a phone backup restores the same on a tablet, damaged files change nothing, an older
      version updates with data kept, and a wrong key or tampered file is refused.
- [x] **Phase 7: Polish and release.** Accessibility, large text, all sizes, code and security review.
      *Done when:* `v1.0.0` is on GitHub Releases with its APK, and the README has real screenshots.

## 9. Quality bar

- Tests before code for rules, backup and updates. At least 80% of that code covered.
- Checked on small phone, normal phone and tablet sizes, in light and dark.
- Tap targets at least 48 dp. Works at 200% text size and with TalkBack. Status never by colour alone.
- Errors in plain words. Nothing fails silently.
- No secrets or real personal data in the repo, tests or screenshots.
- One app at a time: one Gradle build and one emulator running, both stopped before the next app.

## 10. Needs the user

| When | What |
|---|---|
| Before release | Object to any "Proposed" row in section 2 |
| After release | Copy the signing key folder to two safe places, and try the app on a real phone |
