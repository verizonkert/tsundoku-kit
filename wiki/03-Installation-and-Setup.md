# 03. Installation & Setup

## Requirements

- **minSdk**: `26`
- **compileSdk**: `36` (required by `com.squareup.okhttp3:okhttp-android:5.4.0`)
- **Java**: `17`
- **Kotlin**: `2.1.0+`

## Gradle Setup

Include `:tsundoku-kit` in your `settings.gradle.kts`:

```kotlin
include(":tsundoku-kit")
```

And add the dependency in your app module's `build.gradle.kts`:

```kotlin
dependencies {
    implementation(project(":tsundoku-kit"))
}
```

Ensure JitPack is enabled in `dependencyResolutionManagement` (required for `injekt-core` and `quickjs-android`):

```kotlin
repositories {
    google()
    mavenCentral()
    maven { url = uri("https://jitpack.io") }
}
```

## Application Initialization

Call `TsundokuKit.init(...)` once in `Application.onCreate()`:

```kotlin
class MyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        TsundokuKit.init(
            application = this,
            appVersionCode = BuildConfig.VERSION_CODE,
            appVersionName = BuildConfig.VERSION_NAME,
        )
    }
}
```
