# Extension Preferences

Some extensions implement `ConfigurableSource` (for mirror URLs, custom base URLs, or locked-chapter toggles):

```kotlin
val configurable = source.configurableSource
if (configurable != null) {
    // Pass an androidx.preference.PreferenceScreen from your PreferenceFragmentCompat
    configurable.setupPreferenceScreen(preferenceScreen)
}
```
