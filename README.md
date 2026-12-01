# Botzki Android SDK (`com.botzki:botzki-android`)

Official Kotlin & Jetpack Compose SDK for integrating Botzki autonomous AI agents, real-time SSE streaming chat, 2-step action confirmation cards, and live human support handoff into native Android applications (with XML `View` support).

## Requirements
- **Minimum SDK**: Android 7.0 (API 24)
- **Compile SDK**: Android 15 (API 35)
- **Kotlin**: 2.0+
- **Java**: 17

## Installation

Add JitPack / Maven repository in `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

Add the dependency in your module `build.gradle.kts`:

```kotlin
dependencies {
    // Via JitPack (replace <username> with your GitHub username/org)
    implementation("com.github.<username>:botzki-android:0.1.0")
}
```

## Quick Start

### 1. Initialize in `Application.onCreate()`

```kotlin
Botzki.initialize(
    context = applicationContext,
    config = BotzkiConfig(
        botId = "YOUR_BOT_ID",
        publishableKey = "botz_pk_live_...",
        apiHost = "https://api.botzki.com"
    )
)
```

### 2. Drop in Jetpack Compose

```kotlin
@Composable
fun HomeScreen() {
    Box(modifier = Modifier.fillMaxSize()) {
        // Your app content...

        BotzkiWidget(
            title = "Support Assistant",
            themeMode = BotzkiThemeMode.AUTO,
            primaryColor = "#0EA5E9"
        )
    }
}
```

Or embed directly with `BotzkiChatView(...)`, or use `BotzkiWidgetView` in traditional XML layouts.

## License
MIT
