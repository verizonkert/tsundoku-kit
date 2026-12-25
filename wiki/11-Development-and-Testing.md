# 11. Development & Testing

## Build & Unit Tests

Run the standard unit test suite and release AAR build:

```bash
gradle --no-daemon :tsundoku-kit:testDebugUnitTest :tsundoku-kit:assembleRelease --console=plain
```

## Live Extension Audit

`ExtensionAuditTest` fetches the live `NovelSourcery/extensions` index, downloads all 201 JARs into `tsundoku-kit/build/extension-jars/`, instantiates all 217 sources, and calls `getPopular(1)` on each:

```bash
gradle --no-daemon :tsundoku-kit:testDebugUnitTest --tests com.tsundokukit.ExtensionAuditTest "-DrunExtensionAudit=true" --console=plain
```

Unit tests automatically extract the host OS/architecture native library from `com.squareup.zstd:zstd-kmp-jvm:0.4.0` into `build/zstd-natives/` and add it to `java.library.path`.
