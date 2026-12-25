# Repository JSON Examples

## `repo.json`

```json
{
  "index_v2": "https://github.com/NovelSourcery/extensions/raw/repo/index.pb",
  "meta": {
    "name": "NovelSourcery",
    "website": "https://novelsourcery.github.io"
  }
}
```

## `index.json` (excerpt)

```json
{
  "name": "NovelSourcery",
  "badgeLabel": "NS",
  "signingKey": "4281820d4866bb71bed3dec5224aad9cf4633d44a113682cfb0c3b1cfd71702d",
  "extensionList": {
    "extensions": [
      {
        "name": "Asianfanfics",
        "packageName": "eu.kanade.tachiyomi.novelextension.all.asianfanfics",
        "resources": {
          "apkUrl": "https://github.com/NovelSourcery/extensions/releases/download/838a38c/tachiyomi-all.asianfanfics-v1.6.1.apk",
          "iconUrl": "https://cdn.jsdelivr.net/gh/novelsourcery/extensions-source@main/src/all/asianfanfics/res/mipmap-xhdpi/ic_launcher.png",
          "jarUrl": "https://github.com/NovelSourcery/extensions/releases/download/838a38c/tachiyomi-all.asianfanfics-v1.6.1.jar"
        },
        "extensionLib": "1.6",
        "versionCode": "106001",
        "versionName": "1.6.1",
        "contentWarning": "CONTENT_WARNING_MIXED",
        "sources": [
          {
            "id": "1209875535310282845",
            "name": "Asianfanfics",
            "language": "all",
            "homeUrl": "https://www.asianfanfics.com"
          }
        ],
        "isNovel": true
      }
    ]
  }
}
```
