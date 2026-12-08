# Mac Music Tagger – QA test cases

Legend: **A** = automated (class in `src/test/java/com/mactagger/…`), **M** = manual only.
Run everything with `./mvnw test`. Allure results land in `target/allure-results`
(`allure serve target/allure-results` after `brew install allure`).

| Layer | Package | Runs on | Speed |
|---|---|---|---|
| Unit / integration | `metadata`, `image` | plain JVM, temp files | < 1 s each class |
| UI (TestFX) | `ui` | JavaFX **Monocle** headless platform – no display needed | ~10 s each class |

Use `./mvnw test -Pvisible-ui` to watch the UI tests on a real screen.
Tags: `unit`, `integration`, `ui` (e.g. `-Dgroups=ui`).

## 1. Import

| ID | Case | Expected | Type |
|---|---|---|---|
| IMP-01 | Folder containing nested folders, `.txt`, `.jpg`, `._x.mp3` | Only supported audio found, recursively; resource-fork files skipped | A `FileCollectionTest` |
| IMP-02 | Extensions `.MP3`, `.Wav` | Matched case-insensitively | A `FileCollectionTest` |
| IMP-03 | Import 4 tagged files via picker | All appear, tags shown, first auto-selected | A `LibraryUiTest` |
| IMP-04 | Drag files/folders from Finder onto the window | Tracks added, overlay shown while dragging | M (native DnD not scriptable headless) |
| IMP-05 | Drop 50+ files | UI stays responsive, tracks stream in | M |

## 2. Empty-state drop zone

| ID | Case | Expected | Type |
|---|---|---|---|
| EMP-01 | Launch with no tracks | "Drop audio files or folders here" shown | A `EmptyStateDropZoneUiTest` |
| EMP-02 | Hover the zone | Hand cursor + subtle highlight | A |
| EMP-03 | Click the zone | File picker opens; chosen files imported | A |
| EMP-04 | ⌥-click the zone | Folder picker opens | A |
| EMP-05 | Click the left-hand list placeholder | File picker opens | A |
| EMP-06 | Cancel the picker | Nothing changes | A |
| EMP-07 | Filter with no results while tracks exist | Shows "No tracks match the filter"; click does **not** open picker | A |
| EMP-08 | Real native macOS picker appears and returns files | Dialog is the system one | M |

## 3. Tag read / write (WAV, MP3, FLAC; M4A on macOS)

| ID | Case | Expected | Type |
|---|---|---|---|
| TAG-01 | Write Title, Artist, Album, Album Artist, Year, Genre, Track, Disc, Comment (incl. unicode) and read back | Identical values | A `MetadataRoundTripTest` |
| TAG-02 | Untagged file | All fields empty, no cover | A |
| TAG-03 | Change one field | Other fields preserved | A |
| TAG-04 | Empty / blank a field | Removed from file | A |
| TAG-05 | Save twice | Same result (idempotent) | A |
| TAG-06 | Track/disc `7` and `2/9` | Round trip | A |
| TAG-07 | Track `abc`, disc `1/x` | Rejected with message, file untouched | A |
| TAG-08 | Read-only file | "read-only" error, nothing corrupted | A |
| TAG-09 | Tags visible in Finder Get Info / Music.app | Matches | M |

## 4. Editing, batch, save, revert

| ID | Case | Expected | Type |
|---|---|---|---|
| EDT-01 | Select track | Form shows its tags | A `LibraryUiTest` |
| EDT-02 | Type in Title | Track marked unsaved (●), Save enabled, count "1 unsaved" | A |
| EDT-03 | Save | File written, "Saved 1 file successfully", Save disabled | A |
| EDT-04 | Revert | Original values restored, unsaved cleared | A + `BatchWorkflowTest` |
| EDT-05 | Select 5 tracks, Year = 2024, Save All | All 5 files have 2024; other fields unchanged | A |
| EDT-06 | Multi-select with differing Title | "‹Multiple values›" prompt; left alone unless typed | A |
| EDT-07 | Save All only rewrites changed files | Untouched files keep mtime | A `BatchWorkflowTest` |
| EDT-08 | One read-only file in a batch | Others saved, failed one stays unsaved | A |
| EDT-09 | Same value typed | Not marked dirty | A |
| EDT-10 | Track field rejects letters | Input filtered | A |
| EDT-11 | ⌘S shortcut saves | Same as Save button | M (system menu bar) |
| EDT-12 | Quit with unsaved changes | Save / Discard / Cancel prompt | M |

## 5. Filtering & auto-fill

| ID | Case | Expected | Type |
|---|---|---|---|
| FLT-01 | Filter by title / artist / album / filename | List narrows, case-insensitive | A |
| FLT-02 | Clear filter | All tracks back | A |
| AUT-01 | `03 - Daft Punk - One More Time.mp3` + Apply | Track 3, artist, title filled | A |
| AUT-02 | Smart cases: `50 Cent - …`, `Jay-Z - …`, underscores, `(Remix)` | Parsed correctly | A `FilenameParserTest` |
| AUT-03 | Custom `%artist% - %album% - %track% - %title%`, `%album%/…` | Parsed | A |

## 6. Cover art

| ID | Case | Expected | Type |
|---|---|---|---|
| COV-01 | Embed JPEG / PNG | Bytes + MIME identical on read-back | A `CoverArtEmbedTest` |
| COV-02 | Export cover | File identical to embedded image | A |
| COV-03 | Replace cover | Exactly one cover remains | A |
| COV-04 | Remove cover | None on read-back; tools disabled | A |
| COV-05 | Text-only save | Existing cover preserved | A |
| COV-06 | Paste (⌘V) image from clipboard | Becomes the cover | M |
| COV-07 | Drag an image file onto the cover | Becomes the cover | M |
| CRP-01 | Crop dimensions, clamping, pixel content | Correct | A `ImageOpsTest` |
| CRP-02 | Crop dialog: default 1:1 selection → Apply | 60×60 from a 100×60 cover | A `CoverToolsUiTest` |
| CRP-03 | Crop dialog: Cancel | Cover unchanged | A |
| CRP-04 | Drag/resize selection with the mouse | Selection follows, aspect respected | M |
| BW-01 | B&W on | Cover is greyscale, button reads "Restore Colour" | A |
| BW-02 | B&W off | **Original colours restored exactly** | A `GrayscaleToggleTest`, `CoverToolsUiTest` |
| BW-03 | Toggle 5× | Original never degrades | A |
| BW-04 | Crop while B&W, then B&W off | Crop kept, colour back | A |
| BW-05 | Save grey, then restore colour and save | File holds grey, then colour | A |
| BW-06 | Revert after toggling | Disk cover shown, filter off | A |

## 7. Appearance

| ID | Case | Expected | Type |
|---|---|---|---|
| THM-01 | Start in saved light mode | `light` class, Cupertino Light | A `ThemeUiTest` |
| THM-02 | Toggle light ⇄ dark | Classes, user-agent sheet, ☀/☾ icon, saved preference | A |
| THM-03 | Dark palette | Window `#1E1E1E`, cards `#282828`, primary `#FF764D` with dark label | A |
| THM-04 | Light palette | Translucent white glass, blue accent | A |
| THM-05 | View → Appearance: Match System / Light / Dark | Items present and switch theme | A |
| THM-06 | Toggle with no tracks / during cover editing | Always enabled | A |
| THM-07 | Toggle from inside the crop dialog | Dialog **and** main window restyle | A |
| THM-08 | Visual quality of glass / rounded corners in both themes | Looks right, no artefacts | M |
| THM-09 | "Match System" follows macOS appearance | Follows | M |

## 8. Packaging

| ID | Case | Expected | Type |
|---|---|---|---|
| PKG-01 | `./build-mac.sh` | `.app` and `.dmg` produced | M / CI optional |
| PKG-02 | Launch `.app` from Finder, no Terminal | App opens, dock icon shown | M |
