package eu.kanade.tachiyomi

@Suppress("Unused")
object AppInfo {
    @Volatile
    internal var versionCode: Int = 1

    @Volatile
    internal var versionName: String = "1.0.0"

    fun getVersionCode(): Int = versionCode

    fun getVersionName(): String = versionName
}
