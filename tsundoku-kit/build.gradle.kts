import java.io.File
import java.util.jar.JarFile

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
    `maven-publish`
}

group = "com.github.verizonkert"
version = System.getenv("LIB_VERSION") ?: "1.3.0"

android {
    namespace = "com.tsundokukit"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.isReturnDefaultValues = true
        unitTests.all {
            it.systemProperty(
                "runExtensionAudit",
                System.getProperty("runExtensionAudit") ?: "false",
            )
            val nativesDir = layout.buildDirectory.dir("zstd-natives").get().asFile
            val existingPath = System.getProperty("java.library.path") ?: ""
            it.systemProperty("java.library.path", "${nativesDir.absolutePath}${File.pathSeparator}$existingPath")
            it.doFirst {
                val zstdJvmJar = it.classpath.files
                    .firstOrNull { f -> f.name.startsWith("zstd-kmp-jvm-") && f.extension == "jar" }
                if (zstdJvmJar != null) {
                    val os = System.getProperty("os.name").lowercase()
                    val arch = System.getProperty("os.arch").lowercase()
                    val archDir = if ("aarch64" in arch || "arm64" in arch) "aarch64" else if ("mac" in os && ("x86_64" in arch || "amd64" in arch)) "x86_64" else "amd64"
                    val libName = when {
                        "win" in os -> "zstd-kmp.dll"
                        "mac" in os -> "libzstd-kmp.dylib"
                        else -> "libzstd-kmp.so"
                    }
                    val entryPath = "jni/$archDir/$libName"
                    nativesDir.mkdirs()
                    JarFile(zstdJvmJar).use { jf ->
                        jf.getJarEntry(entryPath)?.let { entry ->
                            jf.getInputStream(entry).use { input ->
                                nativesDir.resolve(libName).outputStream().use { out -> input.copyTo(out) }
                            }
                        }
                    }
                }
            }
            it.testLogging {
                showStandardStreams = true
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("maven") {
                groupId = "com.github.verizonkert"
                artifactId = "tsundoku-kit"
                version = System.getenv("LIB_VERSION") ?: project.version.toString()
                from(components["release"])
            }
        }
        repositories {
            maven {
                name = "LocalRepo"
                url = uri(rootProject.layout.buildDirectory.dir("repo"))
            }
        }
    }
}

dependencies {
    api(libs.coroutines.core)
    api(libs.coroutines.android)
    api(libs.kotlin.json)
    api(libs.kotlin.json.okio)
    api(libs.kotlin.protobuf)
    api(libs.okhttp.core)
    api(libs.okhttp.brotli)
    api(libs.okhttp.zstd)
    api(libs.zstd.kmp.okio)
    api(libs.jsoup)
    api(libs.injekt.core)
    api(libs.quickjs)
    api(libs.androidx.preference)
    api(libs.androidx.core)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.zstd.kmp.jvm)
}
