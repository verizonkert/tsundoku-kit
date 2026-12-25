# 10. Data Models & Types

All models in `eu.kanade.tachiyomi.source.model` match NovelSourcery `1.6`:

- **`SManga`** (`SManga.create()` -> `SMangaImpl`): `url`, `title`, `thumbnail_url`, `artist`, `author`, `status` (`UNKNOWN`, `ONGOING`, `COMPLETED`, `LICENSED`, `PUBLISHING_FINISHED`, `CANCELLED`, `ON_HIATUS`), `description`, `genre`, `update_strategy` (`UpdateStrategy`), `memo` (`JsonObject`), `initialized`.
- **`SChapter`** (`SChapter.create()` -> `SChapterImpl`): `url`, `name`, `chapter_number`, `scanlator`, `date_upload`, `memo` (`JsonObject`).
- **`Page`**: `index`, `url`, `imageUrl`, `uri`.
- **`MangasPage`**: `mangas: List<SManga>`, `hasNextPage: Boolean`.
- **`SMangaUpdate`**: `manga: SManga`, `chapters: List<SChapter>`.
- **`Filter` / `FilterList`**: `Header`, `Separator`, `Select`, `Text`, `CheckBox`, `TriState`, `Group`, `Sort`.
