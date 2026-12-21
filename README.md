# 오픈가계부 (OpenBudgetBook)

Personal Android budget book inspired by Realbyte Money Manager (편한가계부), tuned for Galaxy S25+
(Android 15+, One UI 7+, edge-to-edge, AMOLED dark theme).

## Build

```sh
JAVA_HOME=/Library/Java/JavaVirtualMachines/zulu-17.jdk/Contents/Home ./gradlew assembleDebug testDebugUnitTest
```

| Tool | Version |
| --- | --- |
| Gradle (wrapper, sha256 pinned) | 9.6.0 |
| Android Gradle Plugin (built-in Kotlin) | 9.5.3 |
| Kotlin / Compose compiler / Serialization plugin | 2.4.21 |
| KSP | 2.3.16 |
| compileSdk / targetSdk / minSdk | 37 / 36 / 26 (build-tools 36.0.0) |
| Compose BOM | 2026.09.00 (Compose UI 1.12.1, Material3 1.4.0) |

Compose BOM 2026.11+ (Compose 1.13) needs compileSdk 37.1; stay on 2026.09.00 until that platform is installed.

## Architecture

Manual DI: `OpenBudgetBookApp.container` (`AppContainer`) exposes `budgetRepository`, `settingsRepository`,
`database`, `databaseSeeder` and `applicationScope`. Compose screens use `LocalAppContainer` or
`appViewModel { container -> MyViewModel(container.budgetRepository) }`; services use `context.appContainer`.

| Package | Contents |
| --- | --- |
| `data.db` | Enums, Room entities, DAOs (Flow queries), `BudgetDatabase` |
| `data.preferences` | `ThemeMode`, `LedgerSubTab`, `UserPreferences`, `SettingsRepository` (DataStore) |
| `data.seed` | `DatabaseSeeder` (default Korean groups, accounts, categories; idempotent) |
| `data.repository` | `BudgetRepository` (all CRUD + aggregates), `AccountBalanceCalculator` (double-entry) |
| `ui.theme` | `OpenBudgetBookTheme`, `OpenBudgetBookTheme.budgetColors` (income / expense / transfer) |
| `ui.common` | `CurrencyFormatter`, `DateFormatters`, `CategoryIconMapper`, `LocalAppContainer`, `PlaceholderScreen` |
| `ui.navigation` | `TopLevelDestination` (4 tabs), `OpenBudgetBookAppRoot` (NavigationBar + NavHost) |
| `feature.{ledger,stats,assets,settings}` | Tab graph (`xxxGraph`) and screen; replace the screen, add sub-routes inside the graph |
| `notification` | `BudgetNotificationListenerService` stub |

Money is `Long` KRW. Balance rules: INCOME `A += x`, EXPENSE `A -= x` (negative card balance = card debt),
TRANSFER `A -= x, B += x`. Positive balances are assets, negative balances are liabilities,
`netWorth = totalAssets - totalLiabilities`.

The bottom bar shows only on each tab's home route; sub-routes added in a feature graph get the full screen.
