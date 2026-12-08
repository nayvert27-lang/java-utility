# Sample bug reports

Real defects found and fixed while building the app, written up in the team template.
Use `TEMPLATE` for new reports.

---

## TEMPLATE

| Field | |
|---|---|
| **ID** | BUG-nnn |
| **Title** | One line: what is wrong, where |
| **Severity** | Blocker / Critical / Major / Minor / Trivial |
| **Priority** | P0–P3 |
| **Status** | New / In progress / Fixed / Verified / Won't fix |
| **Found in** | version / commit, macOS version, Java version |
| **Component** | Import / Tags / Cover / Theme / Packaging … |

**Steps to reproduce**
1.
2.

**Expected result**

**Actual result**

**Evidence** (screenshot, log, Allure link)

**Regression test**

---

## BUG-001 – Turning Black & White off does not restore the colour cover

| Field | |
|---|---|
| **Severity** | Major |
| **Priority** | P1 |
| **Status** | Fixed – Verified |
| **Component** | Cover art |

**Steps**
1. Select a track that has a coloured cover.
2. Click **Black & White**. Cover turns grey (correct).
3. Click **Black & White** again.

**Expected** Colour cover returns (crop, if any, kept).
**Actual** Cover stays grey. The filter overwrote the only copy of the image, so colour was lost until Revert.
**Root cause** The grey image replaced the track's artwork; no colour original was retained.
**Fix** `Track` keeps `colorArtwork` and a `grayscale` flag; B&W is a reversible layer; crop operates on the colour original.
**Regression tests** `GrayscaleToggleTest.switchingOffRestoresTheOriginalColours`, `…cropAppliedWhileGrayIsKept…`, `CoverToolsUiTest.blackAndWhiteCanBeSwitchedOffAgain…`

---

## BUG-002 – Empty-state drop zone shows no hover highlight or hand cursor

| Field | |
|---|---|
| **Severity** | Minor |
| **Priority** | P2 |
| **Status** | Fixed – Verified (found by automated UI test) |
| **Component** | Import / UI |

**Steps**
1. Launch with no tracks.
2. Hover over "Drop audio files or folders here".

**Expected** Hand cursor and a subtle highlight.
**Actual** Plain arrow cursor, no highlight.
**Root cause** In `main.fxml` the style classes were written space-separated (`styleClass="empty-pane drop-zone"`). FXML requires commas, so the node received a single class literally named `empty-pane drop-zone` and the CSS never matched.
**Fix** `styleClass="empty-pane, drop-zone"`.
**Regression tests** `EmptyStateDropZoneUiTest.zoneShowsAHandCursor`, `zoneGetsASubtleHighlightOnHover`

---

## BUG-003 – Theme toggle unreachable while the Crop dialog is open

| Field | |
|---|---|
| **Severity** | Minor |
| **Priority** | P2 |
| **Status** | Fixed – Verified |
| **Component** | Theme |

**Steps**
1. Select a track with a cover, click **Crop…**.
2. Try to switch light/dark.

**Expected** Theme can be changed at any time.
**Actual** The modal dialog blocks the main window's toggle; and a dialog opened in one theme did not restyle if the theme changed.
**Fix** Theme toggle inside the dialog; `ThemeManager` tracks open dialog panes and restyles them live.
**Regression test** `CoverToolsUiTest.cropDialogHasItsOwnThemeToggleThatRestylesBothWindows`

---

## BUG-004 – Placeholder says "Drop audio files here" when a filter hides every track

| Field | |
|---|---|
| **Severity** | Trivial |
| **Priority** | P3 |
| **Status** | Fixed – Verified |
| **Component** | Track list |

**Steps** Load tracks, type a filter that matches nothing.
**Expected** "No tracks match the filter".
**Actual** The empty-library drop message (and, after the drop-zone change, a click would have opened the picker).
**Fix** Placeholder text and clickability depend on whether the library, not the filtered view, is empty.
**Regression test** `LibraryUiTest.noMatchShowsAFilterMessageNotTheDropPrompt`, `EmptyStateDropZoneUiTest.zoneStopsBeingClickable…`

---

## BUG-005 – Test runs overwrite the user's real appearance preference

| Field | |
|---|---|
| **Severity** | Major (test infrastructure) |
| **Priority** | P1 |
| **Status** | Fixed – Verified |
| **Component** | Preferences |

**Actual** Interrupted test/screenshot runs left `appearance=DARK` in the user's real preferences.
**Fix** All preference access goes through `AppPrefs`; surefire sets `-Dmactagger.prefs.node=/com/mactagger/test`; UI tests delete that node afterwards. `ThemeManager` reads the node per access so it survives deletion between test classes.
