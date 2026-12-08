# Mac Music Tagger

**Contents:** [Русский](#русский) · [English](#english)

<a id="русский"></a>

# Mac Music Tagger — документация на русском

[↓ English](#english)

Быстрый современный редактор тегов для macOS: Java 21 + JavaFX 21 + AtlantaFX (светлая и тёмная темы), метаданные — через JAudiotagger.

Поддерживаются: **MP3** (ID3v2.3), **FLAC / OGG** (комментарии Vorbis), **M4A / M4B** (MP4), **WAV** (ID3 + INFO), **AIFF**.

## Сборка и запуск

Нужен JDK 21 (подойдёт и 17+). Maven устанавливать не требуется — его скачает wrapper.

```bash
./mvnw javafx:run          # запуск из исходников
./mvnw test                # 131 тест: unit, интеграционные с реальными файлами, headless UI (TestFX)
./build-mac.sh             # → target/dist/Mac Music Tagger.app  +  Mac Music Tagger-1.0.0.dmg
```

В `.app` встроен урезанный Java-рантайм (~92 МБ; DMG ~39 МБ), поэтому Java у пользователей не нужна.
jpackage собирает под архитектуру JDK, которым запущен: для Apple Silicon используйте arm64 JDK,
для Intel — x64 JDK.

Приложение не подписано. Сборки, сделанные на вашем Mac, открываются как обычно; скачанную из
интернета копию при первом запуске нужно открыть через правый клик → **Открыть** (либо подписать и
нотаризовать с `--mac-sign`).

## Использование

| Действие | Как |
|---|---|
| Добавить треки | Перетащите файлы или папки в любое место окна либо ⌘O / ⇧⌘O; пустую область со словами «Drop audio files…» можно просто кликнуть (⌥-клик — выбор папки) |
| Редактирование | Выберите трек и вводите данные. Изменения хранятся в памяти (● — несохранённый трек) |
| **Пакетное редактирование** | ⇧/⌘-клик по нескольким трекам, ввод в поле применяется ко всем выбранным. Поля с разными значениями показывают *‹Multiple values›* и не меняются, пока вы в них не введёте текст |
| Сохранить | ⌘S (выбранные) · ⇧⌘S (все несохранённые) |
| Отменить правки | ⌘R перечитывает выбранные треки с диска |
| Обложка | ⌘V вставляет изображение (или скопированный файл), перетащите JPG/PNG на обложку, двойной клик — выбор файла, а также «Remove» / «Export» |
| Редактирование обложки | **Crop…** (⌘K) — обрезка; **Black & White** (⇧⌘B) — обратимый переключатель: повторное нажатие возвращает исходные цвета (обрезка сохраняется) |
| Имя файла как название | Отметьте **Use filename as title** в блоке автозаполнения: поле Title становится именем файла без расширения — для всех треков в списке и для добавленных позже (сохраните ⌘S / ⇧⌘S). Настройка запоминается |
| Автозаполнение по имени файла | ⌘E. Режим *Smart* распознаёт `Artist - Title (Remix)`, `01 - Artist - Title`, `01. Title` и т. д.; либо задайте шаблон вроде `%track% - %artist% - %title%` (также `%album%`, `%year%`, `%genre%`, `%disc%`, `%skip%`, а `%album%/…` — имя родительской папки). Результат виден в предпросмотре |
| Значения по умолчанию | Edit → **Defaults…**: Title по умолчанию берётся из имени файла (включено по умолчанию), а необязательное имя автора по умолчанию подставляется в пустое поле Artist при импорте. Существующие теги не затираются, всё можно править |
| Фильтр | ⌘F |
| Тема | Меню View (System / Light / Dark), ⇧⌘D или кнопка на панели; доступна и в окне обрезки обложки |

Track и Disc принимают `3` или `3/12`. При выходе с несохранёнными изменениями приложение предложит сохранить или отбросить их.

## Структура проекта

```
src/main/java/com/mactagger/
├── Launcher.java              # обычный main(), чтобы JavaFX работал с classpath (без module-info)
├── MusicTaggerApp.java        # JavaFX Application: тема, FXML, окно
├── controller/                # MainController (логика UI, drag & drop, буфер обмена, пакетное редактирование,
│                              #   фоновые задачи), ThemeManager, CropDialog, AppPrefs, ChooserGateway
├── model/                     # Track (observable), TagData (неизменяемый снимок), Artwork, AudioInfo
└── service/
    ├── MetadataService.java   # чтение/запись через JAudiotagger
    ├── FilenameParser.java    # имя файла → теги
    └── ImageOps.java          # обрезка и чёрно-белое преобразование обложки
src/main/resources/com/mactagger/view/  # main.fxml, app.css
src/main/packaging/            # MacMusicTagger.icns (пересоздаётся через tools/make-icns.sh)
```

Весь файловый ввод-вывод выполняется в одном фоновом потоке (JavaFX `Task`), поэтому импорт сотен
файлов не подвешивает интерфейс: треки появляются порциями по мере чтения.

## Тестирование

```bash
./mvnw test                  # всё сразу (UI-тесты идут headless на JavaFX Monocle — дисплей не нужен)
./mvnw test -Dgroups=ui      # только UI-тесты   (теги: unit, integration, ui)
./mvnw test -Pvisible-ui     # смотреть UI-тесты на реальном экране
allure serve target/allure-results   # отчёт Allure (brew install allure)
```

Стек: JUnit 5, AssertJ, TestFX + Monocle, Allure. Тесты лежат в `src/test/java/com/mactagger/`
(`metadata/`, `image/`, `ui/`, общие фикстуры — в `support/`) и сами создают WAV/MP3/FLAC-файлы.
Тесты используют отдельный узел настроек и никогда не трогают ваши реальные. Тест-кейсы:
[docs/qa/test_cases.md](docs/qa/test_cases.md), примеры баг-репортов:
[docs/qa/bug_reports.md](docs/qa/bug_reports.md). CI: `.github/workflows/java-tests.yml`.

---

<a id="english"></a>

# Mac Music Tagger — English documentation

[↑ Русский](#русский)

A fast, modern tag editor for macOS: Java 21 + JavaFX 21 + AtlantaFX (light & dark), JAudiotagger for metadata.

Supported: **MP3** (ID3v2.3), **FLAC / OGG** (Vorbis comments), **M4A / M4B** (MP4), **WAV** (ID3 + INFO), **AIFF**.

## Build & run

Requires a JDK 21 (or 17+). Maven is not required — the wrapper downloads it.

```bash
./mvnw javafx:run          # run from source
./mvnw test                # 131 tests: unit, real-file integration, headless UI (TestFX)
./build-mac.sh             # → target/dist/Mac Music Tagger.app  +  Mac Music Tagger-1.0.0.dmg
```

The `.app` bundles a trimmed Java runtime (~92 MB; the DMG is ~39 MB), so users don't need Java.
jpackage builds for the architecture of the JDK running it: build with an arm64 JDK for Apple
Silicon and with an x64 JDK for Intel Macs.

The app is unsigned. Builds made on your own Mac open normally; a copy downloaded from the internet
needs right-click → **Open** the first time (or signing/notarization with `--mac-sign`).

## Using it

| Action | How |
|---|---|
| Add tracks | Drag files or folders anywhere onto the window, or ⌘O / ⇧⌘O |
| Edit | Select a track and type. Changes are kept in memory (● marks unsaved tracks) |
| **Batch edit** | ⇧/⌘-click several tracks, type in a field → applies to all selected. Fields that differ show *‹Multiple values›* and are left alone unless you type in them |
| Save | ⌘S (selected tracks) · ⇧⌘S (all unsaved) |
| Revert | ⌘R reloads the selected tracks from disk |
| Cover art | ⌘V pastes an image (or a copied image file), drop a JPG/PNG on the cover, double-click to choose, or Remove / Export |
| Auto-fill from filename | ⌘E. *Smart* recognises `Artist - Title (Remix)`, `01 - Artist - Title`, `01. Title`…; or type a pattern like `%track% - %artist% - %title%` (also `%album%`, `%year%`, `%genre%`, `%disc%`, `%skip%`, and `%album%/…` for the parent folder). A live preview shows the result |
| Cover editing | **Crop…** (⌘K) and **Black & White** (⇧⌘B, a reversible toggle) |
| Filename as title | Tick **Use filename as title** in the auto-fill box: Title becomes the filename without its extension, for every track in the list and for tracks added later (save with ⌘S / ⇧⌘S) |
| Filter | ⌘F |
| Theme | View menu  |

Track/Disc accept `3` or `3/12`. Quitting with unsaved changes asks to save or discard.

## Project layout

```
src/main/java/com/mactagger/
├── Launcher.java              # plain main() so JavaFX runs from the classpath (no module-info)
├── MusicTaggerApp.java        # JavaFX Application: theme, FXML, stage
├── controller/MainController.java  # UI logic, drag & drop, clipboard, batch editing, background tasks
├── model/                     # Track (observable), TagData (immutable snapshot), Artwork, AudioInfo
└── service/
    ├── MetadataService.java   # JAudiotagger read/write
    └── FilenameParser.java    # filename → tags
src/main/resources/com/mactagger/view/  # main.fxml, app.css
src/main/packaging/            # MacMusicTagger.icns (regenerate with tools/make-icns.sh)
```

All file I/O runs on a single background thread (JavaFX `Task`), so importing hundreds of files
keeps the UI responsive; tracks appear in batches as they're read.

## Testing

```bash
./mvnw test                  # everything (UI tests run headless on JavaFX Monocle – no display needed)
./mvnw test -Dgroups=ui      # only UI tests   (tags: unit, integration, ui)
./mvnw test -Pvisible-ui     # watch UI tests on a real screen
allure serve target/allure-results   # Allure report (brew install allure)
```

Stack: JUnit 5, AssertJ, TestFX + Monocle, Allure. Tests live in `src/test/java/com/mactagger/`
(`metadata/`, `image/`, `ui/`, shared fixtures in `support/`) and create their own WAV/MP3/FLAC files.
Tests use a scratch preferences node, never your real settings. Test cases: [docs/qa/test_cases.md](docs/qa/test_cases.md),
sample bug reports: [docs/qa/bug_reports.md](docs/qa/bug_reports.md). CI: `.github/workflows/java-tests.yml`.
