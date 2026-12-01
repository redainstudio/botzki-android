# Botzki Android SDK (`com.github.redainstudio:botzki-android`)

Official Kotlin & Jetpack Compose SDK for integrating Botzki autonomous AI agents, real-time SSE streaming chat, interactive micro-widgets, 2-step action confirmation cards, live human support handoff, and WebRTC voice calling into native Android applications (with XML `View` support).

## Requirements
- **Minimum SDK**: Android 7.0 (API 24)
- **Compile SDK**: Android 15+ (API 35+, or 37 if using `androidx.core:core-ktx:1.19.0+`)
- **Kotlin**: 2.0+
- **Java**: 17

## Installation

Add JitPack repository in `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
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
    implementation("com.github.redainstudio:botzki-android:0.1.7")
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

## Key Features
- **Real-Time SSE Streaming** with cancellation and retry
- **Interactive Micro-Widgets**: Pricing Calculator (`calculator`), Demo/Call Scheduler (`scheduler`), NPS/CSAT Poll (`nps_poll`), and Lead Capture (`lead_capture`)
- **Live Human Handoff & WebRTC Voice Calls** over SignalR
- **Image Attachments** via Android Photo Picker + fullscreen preview
- **Full Theme & Header Customization** (`WAVE`, `CURVE`, `SLANT`, `STRAIGHT`, `NONE`)

## License
MIT
