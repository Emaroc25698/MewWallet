# Working on MewWallet

A gift app for one person (Mew). Correct money first, kind tone second, features third.

## Commands
`./gradlew testDebugUnitTest` · `./gradlew lintDebug` · `./gradlew assembleDebug` · `./gradlew connectedDebugAndroidTest`

## Rules that must not be broken
- Money is `Long` satang (`Money`). Never Float/Double.
- Only `TxStatus.CONFIRMED` rows count. A row without a type or account can never be confirmed (`Ledger.validate`).
- Transfers and card payments are not income or expense. Savings contributions never change balances.
- Never merge or delete because amounts match. Merge needs the same reference or the same evidence; everything else asks Mew.
- Unreadable means null. Never fill in a guess, and never say a slip is verified by a bank.
- The internet is used only by `service/update/Updater.kt` (GET two public files). Never send anything about Mew. No logging of financial text, no OTP/PIN handling, no Accessibility Service.
- Never use `fallbackToDestructiveMigration`. Schema change = bump `VERSION`, add a `Migration` and a migration test using `app/schemas`.
- A bank parser may be marked `TESTED` only when unit tests hold real, masked samples from that bank.
- No fake data in production code. Test data is invented.

## Layout
- `domain/` pure Kotlin rules, runs on the JVM. `data/` Room, DataStore, `WalletRepository` (only writer of money).
- `service/` notification listener, parsers, OCR, QR, WorkManager. `backup/` CSV/XLSX/PDF/encrypted backup. `security/` Keystore, biometric.
- `ui/` one package per screen; shared parts in `ui/components`. `MewApp.kt` holds the hand-written dependency graph.
- Entities double as domain models on purpose: the app is small and they only carry Room annotations.

## Conventions
- UI text: `t("ไทย", "English")`. Thai first, short, warm, never blaming. Address her as มิว via `wallet.nickname`.
- Screens start work through `vm.act { }` so errors are always shown.
- Income/expense always show + or −, not colour alone. Text uses `incomeText`/`expenseText` for contrast.
- Pictures: edit `tools/make_art.py`, run it, commit the XML. Do not hand-edit generated drawables.

## Adding a bank rule
1. Get a masked sample (Automation > Sample mode). 2. Add it as a test. 3. Put the wording in that bank's parser class. 4. Raise its `ParserSupport`.
