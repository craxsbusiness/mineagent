# Screen contract (binding for all Phase-2 screen work)

Every screen is **self-contained**: one file (plus its ViewModel) in
`com.currychawal.ui.screens.<x>`, owning its Composable + ViewModel + any
private child composables. The `NavHost` (owned by the app root) calls each
screen by its top-level composable, passing only navigation callbacks.
**Match these signatures exactly or the host will not compile.**

## Shared building blocks (already written — import, do not rewrite)

- `com.currychawal.ui.components`: `AppLogo(size, modifier)`, `AppLogoMark(size, modifier)`,
  `ScreenToolbar(title, onBack?, actions?, modifier)`, `EmptyState(icon, title, subtitle, modifier, actionLabel?, onAction?)`,
  `ConfirmDialog(title, message, confirmLabel, cancelLabel, onConfirm, onCancel)`,
  `ChatBubble(text, isUser, modifier, isStreaming)`.
- `com.currychawal.ui.components.MarkdownText(text, color, modifier)` — chat/answer body.
- `com.currychawal.ui.theme`: `CurryChawalTheme`, `Dimens`, `Durations`, `fun Int.dp(): Dp`.
- `com.currychawal.ui.navigation.Routes` — all route constants.
- Data layer: `ChatRepository`, `ModelCatalog`, `ModelDownloader`, `SettingsRepository`
  (see their files for exact APIs). `ChatRepository.from(context)`, `SettingsRepository(context.settingsDataStore)`,
  `ModelDownloader(context)`, `ModelCatalog` (object) with `.byId`, `.default`, `.list`.

## Mandatory rules

- **Spacing/radius**: always `Dimens.SpaceXs.dp()` etc. — never a raw literal `dp` except via these.
- **Colors**: always `MaterialTheme.colorScheme.*` / `MaterialTheme.typography.*`. No hardcoded `Color(0x…)`.
- **Logo**: use `AppLogo` / `AppLogoMark` (the ported vectors). **Never redraw the logo.**
- **No dead buttons.** Every clickable element must do something real (navigate, call a VM, dismiss).
- **No placeholder-as-finished.** Real content, real state, real error text.
- **Never block the main thread.** All IO/engine calls happen in the ViewModel on its scope, not in `@Composable`.
- Long text must wrap / scroll inside its container — never overflow the screen.
- Use `MarkdownText` for any AI/assistant message body.
- Destructive actions (delete) are gated behind `ConfirmDialog`.

## ViewModel factory pattern (use this exact shape — no DI framework)

```kotlin
@Composable
fun XScreen(/* callbacks */) {
    val context = LocalContext.current
    val vm: XViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                @Suppress("UNCHECKED_CAST")
                return XViewModel(context.applicationContext).let { it as T }
            }
        }
    )
    // …
}
```
Imports: `androidx.lifecycle.ViewModel`, `androidx.lifecycle.ViewModelProvider`,
`androidx.lifecycle.viewmodel.compose.viewModel`, `androidx.compose.ui.platform.LocalContext`.

## Exact top-level screen signatures (the NavHost compiles against these)

```kotlin
// package com.currychawal.ui.screens.chat
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    onOpenModelManager: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
)

// package com.currychawal.ui.screens.models
@Composable
fun ModelManagerScreen(onBack: () -> Unit)

// package com.currychawal.ui.screens.settings
@Composable
fun SettingsScreen(onBack: () -> Unit)

// package com.currychawal.ui.screens.history
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onOpenChat: (chatId: Long) -> Unit,
)
```

`ChatScreen` is the **only** one that takes its ViewModel as a required
parameter — it is expensive (engine + streaming) and is created once by the app
root so the engine survives navigation. The other three create their own VMs
via the factory pattern above.

## ChatViewModel (public, created by the app root — pin this constructor)

```kotlin
// package com.currychawal.ui.screens.chat
class ChatViewModel(applicationContext: Context) : ViewModel()
```

The app root builds it exactly once (survives leaving/returning to chat). The
chat agent owns both `ChatScreen` and `ChatViewModel` in the `chat` package.
Everything else the root needs from it is exposed on `ChatViewModel` as
`val state: StateFlow<ChatUiState>` plus the public functions the screen calls.
The root does not touch engine internals — it only holds the VM and passes it
to `ChatScreen`.

## Design language (binding — reconcile every screen to this)

The brief pins the palette (ivory `#F8F5EF`, coffee `#493326`, saffron
`#D99A32`, espresso dark theme) and bans gradients, card kits and
over-rounded styling. What remains open is resolved like this:

- **Typography:** system sans only (offline app, no bundled fonts). Deliberate
  scale via `MaterialTheme.typography` roles. **No all-caps labels**, no
  single-word accent in a headline, no tracked-out eyebrow strings.
- **Structure:** left-aligned content, hairline dividers, quiet hierarchy.
  No "SaaS card kit" (identical rounded shadow cards everywhere). List rows
  use `Divider` hairlines, not card tiles. The welcome screen's three points
  are **quiet stacked rows with one leading icon each** — not cards.
- **One memorable moment:** the chat empty state (large `AppLogo` + four
  suggestion chips). Every other screen stays disciplined.
- **Motion:** only in response to user action (composer expansion, dialog
  open/close, scroll-to-bottom FAB appearing). No auto fade/slide choreography
  on screen entry.
- **Copy rules:** sentence case; buttons name the outcome ("Download model",
  not "Submit"); empty states are invitations to act, not mood ("No model
  yet — download one to start chatting"); errors state what happened and the
  fix, never apologize, never vague; one job per string.
