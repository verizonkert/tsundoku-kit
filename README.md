# tsundoku-kit Maven Repository (`mvn-repo`)

This branch hosts the published Maven artifacts for **`com.github.verizonkert:tsundoku-kit`** so Android and Kotlin projects can resolve it directly via Gradle or Apache Maven without Maven Central, JitPack, or a GitHub Packages token.

Artifacts are automatically published here by [`.github/workflows/publish.yml`](https://github.com/verizonkert/tsundoku-kit/blob/main/.github/workflows/publish.yml) with `keep_files: true`, preserving previous versions alongside new releases.

## Usage

### Gradle (Kotlin DSL)

Add the repository to `settings.gradle.kts` (or `build.gradle.kts`):
```kotlin
dependencyResolutionManagement {
    repositories {
        maven { url = uri("https://raw.githubusercontent.com/verizonkert/tsundoku-kit/mvn-repo/") }
    }
}
```

Add the dependency:
```kotlin
dependencies {
    implementation("com.github.verizonkert:tsundoku-kit:1.3.0")
}
```

### Apache Maven (`pom.xml`)

```xml
<repositories>
    <repository>
        <id>tsundoku-kit-mvn-repo</id>
        <url>https://raw.githubusercontent.com/verizonkert/tsundoku-kit/mvn-repo/</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>com.github.verizonkert</groupId>
        <artifactId>tsundoku-kit</artifactId>
        <version>1.3.0</version>
    </dependency>
</dependencies>
```

## Contents

- `com/github/verizonkert/tsundoku-kit/<version>/` — `.aar`, `-sources.jar`, `.pom`, `.module`, and checksums (`.md5`, `.sha1`, `.sha256`, `.sha512`)
- `com/github/verizonkert/tsundoku-kit/maven-metadata.xml` — Published version metadata

For source code and full documentation, see the [`main`](https://github.com/verizonkert/tsundoku-kit/tree/main) branch and [Wiki](https://github.com/verizonkert/tsundoku-kit/wiki).
