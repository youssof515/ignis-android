# IGNIS Architecture Rules

1. Screens are split into a `Route` (gets the ViewModel) and a `Screen` (stateless).
2. Screens never contain business logic or call repositories.
3. ViewModels expose one `StateFlow<UiState>`, receive events through functions, and never hold `Context` or composables.
4. ViewModels talk to use cases / repository interfaces, never to data-layer classes directly.
5. `domain/` is pure Kotlin: no Android imports.
6. Every new screen = `<Name>Screen.kt` + `<Name>ViewModel.kt` + `<Name>UiState.kt`.
7. Dependencies are provided by Hilt modules in `di/`.
8. `ComingSoonScreen` is a temporary placeholder; a tab gets its own Screen/ViewModel/UiState in its own mission.
