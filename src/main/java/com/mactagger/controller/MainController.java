package com.mactagger.controller;

import com.mactagger.model.Artwork;
import com.mactagger.model.TagData;
import com.mactagger.model.Track;
import com.mactagger.service.FilenameParser;
import com.mactagger.service.ImageOps;
import com.mactagger.service.MetadataService;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.application.Platform;
import javafx.beans.Observable;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.paint.ImagePattern;
import javafx.scene.shape.Rectangle;
import javafx.geometry.Rectangle2D;
import javafx.scene.image.PixelFormat;
import javafx.scene.input.Clipboard;
import javafx.scene.input.DragEvent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.prefs.Preferences;

/**
 * Связывает UI с моделью {@link Track} и {@link MetadataService}.
 *
 * <p>Модель редактирования: ввод в поле сразу записывает значение в каждый выбранный
 * {@link Track} (помечая его изменённым). На диск ничего не пишется до сохранения (⌘S). Именно
 * так работает пакетное редактирование: выберите 5 треков, введите "2024" в поле Year, нажмите ⌘S.
 */
public class MainController {

    private static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif");
    private static final String MULTIPLE = "‹Multiple values›";
    private static final int ADD_BATCH = 25;

    private static final double COVER_BOX = 212;

    // ------------------------------------------------------------------ FXML
    @FXML private StackPane root;
    @FXML private Menu themeMenu;
    @FXML private MenuItem saveMenuItem, saveAllMenuItem, revertMenuItem, removeMenuItem;
    @FXML private MenuItem pasteCoverMenuItem, chooseCoverMenuItem, removeCoverMenuItem, autoFillMenuItem;
    @FXML private MenuItem cropCoverMenuItem, grayCoverMenuItem;
    @FXML private Button saveButton, saveAllButton, revertButton, removeButton, removeCoverButton, exportCoverButton;
    @FXML private Button cropButton, grayButton, themeButton;
    @FXML private TextField searchField;
    @FXML private TableView<Track> trackTable;
    @FXML private TableColumn<Track, Boolean> dirtyCol;
    @FXML private TableColumn<Track, String> fileCol, titleCol, artistCol;
    @FXML private VBox emptyPane;
    @FXML private Label emptyTitle, emptySubtitle;
    @FXML private ScrollPane editorScroll;
    @FXML private StackPane coverPane;
    @FXML private Rectangle coverArt;
    @FXML private Label coverPlaceholder, coverInfoLabel, selectionLabel, pathLabel, audioInfoLabel;
    @FXML private GridPane formGrid;
    @FXML private ComboBox<String> patternBox;
    @FXML private Label patternPreview;
    @FXML private CheckBox useFilenameTitle;
    @FXML private Label statusLabel, countLabel;
    @FXML private ProgressBar progressBar;
    @FXML private VBox dropOverlay, toastBox;

    // ------------------------------------------------------------------ состояние
    private final MetadataService metadata = new MetadataService();
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "metadata-io");
        t.setDaemon(true);
        return t;
    });
    private final Preferences prefs = AppPrefs.node();
    private ChooserGateway chooser = ChooserGateway.NATIVE;
    private Label tablePlaceholder;

    /** Extractor заставляет список обновляться, когда у трека меняется флаг изменения. */
    private final ObservableList<Track> tracks =
            FXCollections.observableArrayList(t -> new Observable[]{t.dirtyProperty()});
    private final Set<String> loadedPaths = new HashSet<>();
    private final Map<Track.Field, TextInputControl> editors = new EnumMap<>(Track.Field.class);
    private FilteredList<Track> filtered;
    private Stage stage;
    private boolean populating;
    private int runningTasks;

    // ================================================================== настройка

    @FXML
    private void initialize() {
        setUpTable();
        buildForm();
        setUpCover();
        setUpAutoFill();
        setUpThemeMenu();

        updateCounts();
        refreshForm();
    }

    /** Вызывается приложением, когда сцена и окно уже созданы. */
    public void attach(Stage stage) {
        this.stage = stage;
        Scene scene = stage.getScene();

        // Перетаскивание аудиофайлов и папок в любое место окна
        scene.setOnDragOver(e -> {
            if (e.getDragboard().hasFiles()) {
                e.acceptTransferModes(TransferMode.COPY);
                dropOverlay.setVisible(true);
            }
            e.consume();
        });
        scene.setOnDragExited(e -> dropOverlay.setVisible(false));
        scene.setOnDragDropped(e -> {
            dropOverlay.setVisible(false);
            Dragboard db = e.getDragboard();
            boolean ok = db.hasFiles();
            if (ok) {
                addFiles(db.getFiles());
            }
            e.setDropCompleted(ok);
            e.consume();
        });

        // ⌘V вставляет обложку, если в буфере обмена изображение; иначе обычная вставка текста.
        KeyCombination paste = new KeyCodeCombination(KeyCode.V, KeyCombination.SHORTCUT_DOWN);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (paste.match(e) && clipboardHasImage() && hasSelection()) {
                e.consume();
                onPasteCover();
            }
        });

        stage.setOnCloseRequest(e -> {
            List<Track> dirty = dirtyTracks();
            if (dirty.isEmpty()) {
                return;
            }
            e.consume();
            ButtonType save = new ButtonType("Save All", ButtonBar.ButtonData.YES);
            ButtonType discard = new ButtonType("Discard", ButtonBar.ButtonData.NO);
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "", save, discard, ButtonType.CANCEL);
            alert.initOwner(stage);
            skin(alert);
            alert.setHeaderText(dirty.size() + (dirty.size() == 1 ? " file has" : " files have") + " unsaved changes");
            alert.setContentText("Save them before quitting?");
            alert.showAndWait().ifPresent(bt -> {
                if (bt == save) {
                    saveTracks(dirty, failures -> {
                        if (failures == 0) {
                            Platform.exit();
                        }
                    });
                } else if (bt == discard) {
                    Platform.exit();
                }
            });
        });
    }

    public void shutdown() {
        io.shutdownNow();
    }

    private void setUpTable() {
        filtered = new FilteredList<>(tracks, t -> true);
        SortedList<Track> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(trackTable.comparatorProperty());
        trackTable.setItems(sorted);
        trackTable.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        trackTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        tablePlaceholder = new Label();
        tablePlaceholder.getStyleClass().add("info-label");
        tablePlaceholder.setStyle("-fx-text-alignment: center;");
        VBox placeholderZone = new VBox(tablePlaceholder);
        placeholderZone.setId("tablePlaceholder");
        placeholderZone.setAlignment(Pos.CENTER);
        placeholderZone.getStyleClass().add("drop-zone");
        placeholderZone.setOnMouseClicked(this::onEmptyZoneClicked);
        trackTable.setPlaceholder(placeholderZone);

        dirtyCol.setCellValueFactory(c -> c.getValue().dirtyProperty());
        dirtyCol.setCellFactory(col -> new TableCell<>() {
            {
                getStyleClass().add("dirty-dot");
                setAlignment(Pos.CENTER);
            }

            @Override
            protected void updateItem(Boolean dirty, boolean empty) {
                super.updateItem(dirty, empty);
                setText(!empty && Boolean.TRUE.equals(dirty) ? "●" : null);
                setTooltip(!empty && Boolean.TRUE.equals(dirty) ? new Tooltip("Unsaved changes") : null);
            }
        });
        fileCol.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().getFileName()));
        titleCol.setCellValueFactory(c -> c.getValue().property(Track.Field.TITLE));
        artistCol.setCellValueFactory(c -> c.getValue().property(Track.Field.ARTIST));

        trackTable.setRowFactory(tv -> {
            TableRow<Track> row = new TableRow<>() {
                @Override
                protected void updateItem(Track t, boolean empty) {
                    super.updateItem(t, empty);
                    setTooltip(empty || t == null ? null : new Tooltip(t.getFile().getAbsolutePath()));
                }
            };
            return row;
        });

        MenuItem reveal = new MenuItem("Reveal in Finder");
        reveal.setOnAction(e -> revealInFinder());
        MenuItem remove = new MenuItem("Remove from List");
        remove.setOnAction(e -> onRemoveFromList());
        MenuItem revert = new MenuItem("Revert to Saved");
        revert.setOnAction(e -> onRevert());
        MenuItem selectAll = new MenuItem("Select All");
        selectAll.setOnAction(e -> trackTable.getSelectionModel().selectAll());
        trackTable.setContextMenu(new ContextMenu(selectAll, new SeparatorMenuItem(), reveal, revert,
                new SeparatorMenuItem(), remove));

        trackTable.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DELETE || e.getCode() == KeyCode.BACK_SPACE) {
                onRemoveFromList();
                e.consume();
            }
        });

        trackTable.getSelectionModel().getSelectedItems().addListener((ListChangeListener<Track>) c -> {
            refreshForm();
            updateCounts();
        });
        tracks.addListener((ListChangeListener<Track>) c -> updateCounts());

        searchField.textProperty().addListener((obs, o, n) -> {
            String q = n == null ? "" : n.trim().toLowerCase(Locale.ROOT);
            filtered.setPredicate(q.isEmpty() ? t -> true : t ->
                    t.getFileName().toLowerCase(Locale.ROOT).contains(q)
                            || t.get(Track.Field.TITLE).toLowerCase(Locale.ROOT).contains(q)
                            || t.get(Track.Field.ARTIST).toLowerCase(Locale.ROOT).contains(q)
                            || t.get(Track.Field.ALBUM).toLowerCase(Locale.ROOT).contains(q));
        });
    }

    private void buildForm() {
        ColumnConstraints labelCol = new ColumnConstraints();
        labelCol.setMinWidth(90);
        ColumnConstraints fieldCol = new ColumnConstraints();
        fieldCol.setHgrow(Priority.ALWAYS);
        fieldCol.setMinWidth(80);
        ColumnConstraints labelCol2 = new ColumnConstraints();
        labelCol2.setMinWidth(70);
        ColumnConstraints fieldCol2 = new ColumnConstraints();
        fieldCol2.setHgrow(Priority.ALWAYS);
        fieldCol2.setMinWidth(80);
        formGrid.getColumnConstraints().setAll(labelCol, fieldCol, labelCol2, fieldCol2);

        int row = 0;
        for (Track.Field f : List.of(Track.Field.TITLE, Track.Field.ARTIST, Track.Field.ALBUM, Track.Field.ALBUM_ARTIST)) {
            formGrid.add(label(f), 0, row);
            formGrid.add(editor(f), 1, row, 3, 1);
            row++;
        }
        formGrid.add(label(Track.Field.YEAR), 0, row);
        formGrid.add(editor(Track.Field.YEAR), 1, row);
        formGrid.add(label(Track.Field.GENRE), 2, row);
        formGrid.add(editor(Track.Field.GENRE), 3, row);
        row++;
        formGrid.add(label(Track.Field.TRACK), 0, row);
        formGrid.add(editor(Track.Field.TRACK), 1, row);
        formGrid.add(label(Track.Field.DISC), 2, row);
        formGrid.add(editor(Track.Field.DISC), 3, row);
        row++;
        Label commentLabel = label(Track.Field.COMMENT);
        GridPane.setValignment(commentLabel, javafx.geometry.VPos.TOP);
        formGrid.add(commentLabel, 0, row);
        formGrid.add(editor(Track.Field.COMMENT), 1, row, 3, 1);

        // Проверка ввода числовых полей
        editors.get(Track.Field.TRACK).setTextFormatter(new TextFormatter<>(
                ch -> ch.getControlNewText().matches("\\d{0,4}(/\\d{0,4})?") ? ch : null));
        editors.get(Track.Field.DISC).setTextFormatter(new TextFormatter<>(
                ch -> ch.getControlNewText().matches("\\d{0,4}(/\\d{0,4})?") ? ch : null));
        editors.get(Track.Field.YEAR).setTextFormatter(new TextFormatter<>(
                ch -> ch.getControlNewText().matches("[0-9\\-T:]{0,19}") ? ch : null));
        ((TextField) editors.get(Track.Field.TRACK)).setPromptText("e.g. 3 or 3/12");
        ((TextField) editors.get(Track.Field.DISC)).setPromptText("e.g. 1 or 1/2");
    }

    private Label label(Track.Field f) {
        Label l = new Label(f.label());
        l.getStyleClass().add("form-label");
        return l;
    }

    private TextInputControl editor(Track.Field f) {
        TextInputControl c;
        if (f == Track.Field.COMMENT) {
            TextArea ta = new TextArea();
            ta.setPrefRowCount(3);
            ta.setWrapText(true);
            c = ta;
        } else {
            c = new TextField();
        }
        c.setMaxWidth(Double.MAX_VALUE);
        c.textProperty().addListener((obs, o, n) -> {
            if (!populating) {
                onFieldEdited(f, n);
            }
        });
        editors.put(f, c);
        return c;
    }

    private void setUpCover() {
        coverPane.setOnDragOver(e -> {
            if (hasSelection() && imageFrom(e.getDragboard()) != null) {
                e.acceptTransferModes(TransferMode.COPY);
                if (!coverPane.getStyleClass().contains("drop-target")) {
                    coverPane.getStyleClass().add("drop-target");
                }
                e.consume(); // не даём обработчику «добавить треки» уровня окна увидеть это
            }
        });
        coverPane.setOnDragExited(e -> coverPane.getStyleClass().remove("drop-target"));
        coverPane.setOnDragDropped(this::onCoverDropped);
        coverPane.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                onChooseCover();
            }
        });
        Tooltip.install(coverPane, new Tooltip("Drop a JPG/PNG, paste with ⌘V, or double-click to choose"));
    }

    private void setUpAutoFill() {
        patternBox.getItems().setAll(FilenameParser.PRESETS);
        patternBox.setValue(prefs.get("pattern", FilenameParser.SMART));
        patternBox.setMaxWidth(Double.MAX_VALUE);
        patternBox.getEditor().textProperty().addListener((o, a, b) -> updatePatternPreview());
        patternBox.valueProperty().addListener((o, a, b) -> updatePatternPreview());
        useFilenameTitle.setSelected(prefs.getBoolean("filenameAsTitle", false));
        useFilenameTitle.selectedProperty().addListener((o, a, on) -> {
            prefs.putBoolean("filenameAsTitle", on);
            if (on) {
                applyFilenameTitles(tracks);
                refreshForm();
                updateCounts();
            }
        });
    }

    /** Заполняет пустой Title (из имени файла) и пустой Artist (автор по умолчанию); существующие теги не перезаписывает. */
    private void applyDefaults(Track t) {
        if (prefs.getBoolean("defaultTitleFromFilename", true) && t.get(Track.Field.TITLE).isBlank()) {
            t.edit(Track.Field.TITLE, FilenameParser.titleFromFileName(t.getFileName()));
        }
        String author = prefs.get("defaultAuthor", "").trim();
        if (!author.isEmpty() && t.get(Track.Field.ARTIST).isBlank()) {
            t.edit(Track.Field.ARTIST, author);
        }
    }

    @FXML
    private void onDefaultsDialog() {
        Dialog<ButtonType> d = new Dialog<>();
        d.initOwner(stage);
        d.setTitle("Defaults");
        d.setHeaderText("Defaults for tracks you add");
        skin(d);
        CheckBox title = new CheckBox("Title defaults to the filename (without extension)");
        title.setId("defaultTitleCheck");
        title.setSelected(prefs.getBoolean("defaultTitleFromFilename", true));
        TextField author = new TextField(prefs.get("defaultAuthor", ""));
        author.setId("defaultAuthorField");
        author.setPromptText("Default author / artist (leave empty for none)");
        Label note = new Label("Applied only to tracks whose Title / Artist is empty. You can still edit or clear them.");
        note.setWrapText(true);
        note.getStyleClass().add("info-label");
        VBox box = new VBox(10, title, author, note);
        box.setPrefWidth(420);
        d.getDialogPane().setContent(box);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        d.showAndWait().filter(b -> b == ButtonType.OK).ifPresent(b -> {
            prefs.putBoolean("defaultTitleFromFilename", title.isSelected());
            prefs.put("defaultAuthor", author.getText().trim());
            setStatus("Defaults saved — they apply to tracks you add from now on", false);
        });
    }

    /** Задаёт Title как имя файла без расширения для каждого указанного трека. */
    private void applyFilenameTitles(List<Track> list) {
        int changed = 0;
        for (Track t : list) {
            String title = FilenameParser.titleFromFileName(t.getFileName());
            if (!title.equals(t.get(Track.Field.TITLE))) {
                t.edit(Track.Field.TITLE, title);
                changed++;
            }
        }
        if (changed > 0) {
            setStatus("Title set from filename on " + changed + " track(s) — ⌘S / ⇧⌘S to save", false);
        }
    }

    private void setUpThemeMenu() {
        ThemeManager.install(root);
        ToggleGroup group = new ToggleGroup();
        Map<ThemeManager.Mode, RadioMenuItem> items = new java.util.EnumMap<>(ThemeManager.Mode.class);
        for (ThemeManager.Mode m : ThemeManager.Mode.values()) {
            String name = m.name().charAt(0) + m.name().substring(1).toLowerCase(Locale.ROOT);
            RadioMenuItem item = new RadioMenuItem(m == ThemeManager.Mode.SYSTEM ? "Appearance: Match System" : "Appearance: " + name);
            item.setToggleGroup(group);
            item.setSelected(m == ThemeManager.mode());
            item.setOnAction(ev -> ThemeManager.setMode(m));
            items.put(m, item);
            themeMenu.getItems().add(item);
        }
        MenuItem toggle = new MenuItem("Toggle Light / Dark");
        toggle.setAccelerator(new KeyCodeCombination(KeyCode.D, KeyCombination.SHORTCUT_DOWN, KeyCombination.SHIFT_DOWN));
        toggle.setOnAction(ev -> onToggleTheme());
        themeMenu.getItems().addAll(new SeparatorMenuItem(), toggle);
        // Срабатывает при изменениях откуда угодно (панель, меню, диалог обрезки): синхронизирует кнопку и пункты-переключатели.
        ThemeManager.addListener(() -> {
            items.get(ThemeManager.mode()).setSelected(true);
            updateThemeButton();
        });
        updateThemeButton();
    }

    @FXML
    private void onToggleTheme() {
        ThemeManager.setMode(ThemeManager.isDark() ? ThemeManager.Mode.LIGHT : ThemeManager.Mode.DARK);
    }

    private void updateThemeButton() {
        boolean dark = ThemeManager.isDark();
        themeButton.setText(dark ? "☀" : "☾");
        themeButton.setTooltip(new Tooltip(dark ? "Switch to light appearance (⇧⌘D)" : "Switch to dark appearance (⇧⌘D)"));
    }

    // ================================================================== форма

    private List<Track> selected() {
        return new ArrayList<>(trackTable.getSelectionModel().getSelectedItems().filtered(Objects::nonNull));
    }

    private boolean hasSelection() {
        return !trackTable.getSelectionModel().getSelectedItems().isEmpty();
    }

    private void onFieldEdited(Track.Field field, String value) {
        List<Track> sel = selected();
        if (sel.isEmpty()) {
            return;
        }
        for (Track t : sel) {
            t.edit(field, value);
        }
        TextInputControl c = editors.get(field);
        c.getStyleClass().remove("mixed");
        c.setPromptText(promptFor(field));
        if (!c.getStyleClass().contains("edited")) {
            c.getStyleClass().add("edited");
        }
        updateActionState();
    }

    /** Заново заполняет редактор по текущему выделению (общее значение или "multiple values"). */
    private void refreshForm() {
        List<Track> sel = selected();
        boolean any = !sel.isEmpty();
        emptyPane.setVisible(!any);
        editorScroll.setVisible(any);
        if (tracks.isEmpty()) {
            emptyTitle.setText("Drop audio files or folders here");
            emptySubtitle.setText("or click to browse  (⌥-click to choose a folder)\nMP3 · FLAC · M4A · OGG · WAV · AIFF");
        } else {
            emptyTitle.setText("Select a track to edit its tags");
            emptySubtitle.setText("⇧/⌘-click to select several and edit them together");
        }
        updateEmptyZones();
        updateActionState();
        if (!any) {
            return;
        }

        populating = true;
        try {
            for (Track.Field f : Track.Field.values()) {
                TextInputControl c = editors.get(f);
                c.getStyleClass().removeAll("mixed", "edited");
                String first = sel.get(0).get(f);
                boolean same = sel.stream().allMatch(t -> t.get(f).equals(first));
                if (same) {
                    c.setText(first);
                    c.setPromptText(promptFor(f));
                } else {
                    c.setText("");
                    c.setPromptText(MULTIPLE);
                    c.getStyleClass().add("mixed");
                }
            }
        } finally {
            populating = false;
        }

        if (sel.size() == 1) {
            Track t = sel.get(0);
            selectionLabel.setText(t.getFileName());
            pathLabel.setText(t.getFile().getParent());
            audioInfoLabel.setText(t.getAudioInfo() == null ? "" : t.getAudioInfo().summary());
        } else {
            selectionLabel.setText(sel.size() + " tracks selected");
            pathLabel.setText("Edits apply to all selected tracks. Fields showing " + MULTIPLE
                    + " differ between tracks and are left alone unless you type in them.");
            audioInfoLabel.setText("");
        }
        refreshCover(sel);
        updatePatternPreview();
    }

    private String promptFor(Track.Field f) {
        return switch (f) {
            case TRACK -> "e.g. 3 or 3/12";
            case DISC -> "e.g. 1 or 1/2";
            default -> "";
        };
    }

    private void refreshCover(List<Track> sel) {
        Artwork first = sel.get(0).getArtwork();
        boolean same = sel.stream().allMatch(t -> Objects.equals(t.getArtwork(), first));
        coverArt.setVisible(false);
        coverArt.setFill(null);
        coverPane.getStyleClass().remove("has-cover");
        coverInfoLabel.setText("");
        if (!same) {
            coverPlaceholder.setText("Multiple covers\nDrop or paste to replace all");
            coverPlaceholder.setVisible(true);
        } else if (first == null) {
            coverPlaceholder.setText("No cover\nDrop an image here or press ⌘V");
            coverPlaceholder.setVisible(true);
        } else {
            Image img = new Image(new ByteArrayInputStream(first.data()));
            if (img.isError() || img.getWidth() < 1) {
                coverPlaceholder.setText("Cover can't be displayed\n(" + first.formatName() + ")");
                coverPlaceholder.setVisible(true);
            } else {
                // Вписываем в квадратную рамку с полями и рисуем в скруглённый Rectangle.
                double k = Math.min(COVER_BOX / img.getWidth(), COVER_BOX / img.getHeight());
                coverArt.setWidth(Math.round(img.getWidth() * k));
                coverArt.setHeight(Math.round(img.getHeight() * k));
                coverArt.setFill(new ImagePattern(img));
                coverArt.setVisible(true);
                coverPlaceholder.setVisible(false);
                coverPane.getStyleClass().add("has-cover");
                coverInfoLabel.setText(String.format("%d × %d  ·  %s  ·  %s",
                        (int) img.getWidth(), (int) img.getHeight(), first.formatName(), humanSize(first.size())));
            }
        }
        boolean anyCover = sel.stream().anyMatch(t -> t.getArtwork() != null);
        removeCoverButton.setDisable(!anyCover);
        removeCoverMenuItem.setDisable(!anyCover);
        grayButton.setDisable(!anyCover);
        grayCoverMenuItem.setDisable(!anyCover);
        boolean allGray = anyCover && sel.stream().filter(t -> t.getArtwork() != null).allMatch(Track::isGrayscale);
        grayButton.setText(allGray ? "Restore Colour" : "Black & White");
        grayCoverMenuItem.setText(allGray ? "Restore Cover Colour" : "Convert Cover to Black & White");
        if (allGray && !grayButton.getStyleClass().contains("active")) {
            grayButton.getStyleClass().add("active");
        } else if (!allGray) {
            grayButton.getStyleClass().remove("active");
        }
        boolean cropOk = same && first != null;
        cropButton.setDisable(!cropOk);
        cropCoverMenuItem.setDisable(!cropOk);
        exportCoverButton.setDisable(!cropOk);
    }

    private void updatePatternPreview() {
        List<Track> sel = selected();
        if (sel.isEmpty() || patternPreview == null) {
            return;
        }
        Track t = sel.get(0);
        String pattern = currentPattern();
        Map<Track.Field, String> parsed = FilenameParser.parse(relativeName(t), pattern);
        if (parsed.isEmpty()) {
            patternPreview.setText("Preview: “" + t.getFileName() + "” doesn't match this pattern");
        } else {
            StringBuilder sb = new StringBuilder("Preview: ");
            parsed.forEach((f, v) -> sb.append(f.label()).append(" = “").append(v).append("”   "));
            patternPreview.setText(sb.toString().trim());
        }
    }

    private String currentPattern() {
        String p = patternBox.getEditor().getText();
        return p == null || p.isBlank() ? FilenameParser.SMART : p.trim();
    }

    private static String relativeName(Track t) {
        File parent = t.getFile().getParentFile();
        return (parent == null ? "" : parent.getName() + "/") + t.getFileName();
    }

    private void updateActionState() {
        boolean sel = hasSelection();
        boolean selDirty = trackTable.getSelectionModel().getSelectedItems().stream()
                .anyMatch(t -> t != null && t.isDirty());
        boolean anyDirty = tracks.stream().anyMatch(Track::isDirty);
        saveButton.setDisable(!selDirty);
        saveMenuItem.setDisable(!selDirty);
        saveAllButton.setDisable(!anyDirty);
        saveAllMenuItem.setDisable(!anyDirty);
        revertButton.setDisable(!sel);
        revertMenuItem.setDisable(!sel);
        removeButton.setDisable(!sel);
        removeMenuItem.setDisable(!sel);
        pasteCoverMenuItem.setDisable(!sel);
        chooseCoverMenuItem.setDisable(!sel);
        autoFillMenuItem.setDisable(!sel);
        if (!sel) {
            removeCoverMenuItem.setDisable(true);
            cropCoverMenuItem.setDisable(true);
            grayCoverMenuItem.setDisable(true);
        }
    }

    private void updateCounts() {
        int total = tracks.size();
        int sel = trackTable.getSelectionModel().getSelectedItems().size();
        long dirty = tracks.stream().filter(Track::isDirty).count();
        StringBuilder sb = new StringBuilder(total + (total == 1 ? " track" : " tracks"));
        if (sel > 0) {
            sb.append("  ·  ").append(sel).append(" selected");
        }
        if (dirty > 0) {
            sb.append("  ·  ").append(dirty).append(" unsaved");
        }
        countLabel.setText(sb.toString());
        updateEmptyZones();
        updateActionState();
    }

    /** Области пустого состояния кликабельны, только пока список пуст. */
    private void updateEmptyZones() {
        boolean empty = tracks.isEmpty();
        tablePlaceholder.setText(empty ? "Drop audio files or folders here\nor click to browse"
                : "No tracks match the filter");
        setClickable(emptyPane, empty);
        setClickable(trackTable.getPlaceholder(), empty);
    }

    private static void setClickable(Node zone, boolean clickable) {
        if (zone == null) {
            return;
        }
        zone.getStyleClass().remove("clickable");
        if (clickable) {
            zone.getStyleClass().add("clickable");
        }
    }

    // ================================================================== импорт

    @FXML
    private void onAddFiles() {
        List<File> files = chooser.chooseFiles(stage, initialDir().orElse(null));
        if (files != null && !files.isEmpty()) {
            rememberDir(files.get(0).getParentFile());
            addFiles(files);
        }
    }

    @FXML
    private void onAddFolder() {
        File dir = chooser.chooseFolder(stage, initialDir().orElse(null));
        if (dir != null) {
            rememberDir(dir.getParentFile());
            addFiles(List.of(dir));
        }
    }

    /** Заменяет нативные диалоги выбора (используется в UI-тестах). */
    public void setChooserGateway(ChooserGateway gateway) {
        this.chooser = gateway == null ? ChooserGateway.NATIVE : gateway;
    }

    /** Клик по зоне пустого состояния: открыть выбор файлов (⌥-клик: выбор папки). */
    @FXML
    private void onEmptyZoneClicked(MouseEvent e) {
        if (e.getButton() != MouseButton.PRIMARY || !tracks.isEmpty()) {
            return;
        }
        e.consume();
        if (e.isAltDown()) {
            onAddFolder();
        } else {
            onAddFiles();
        }
    }

    private java.util.Optional<File> initialDir() {
        File d = new File(prefs.get("lastDir", System.getProperty("user.home") + "/Music"));
        return d.isDirectory() ? java.util.Optional.of(d) : java.util.Optional.empty();
    }

    private void rememberDir(File d) {
        if (d != null) {
            prefs.put("lastDir", d.getAbsolutePath());
        }
    }

    /** Сканирует и читает файлы в фоновом потоке, добавляя треки в таблицу пакетами. */
    public void addFiles(List<File> roots) {
        Set<String> known = new HashSet<>(loadedPaths);
        boolean selectFirst = !hasSelection();

        Task<int[]> task = new Task<>() {
            @Override
            protected int[] call() throws Exception {
                updateMessage("Scanning…");
                List<File> files = metadata.collectAudioFiles(roots);
                files.removeIf(f -> !known.add(f.getAbsolutePath()));
                int added = 0;
                int failed = 0;
                List<Track> batch = new ArrayList<>();
                for (int i = 0; i < files.size(); i++) {
                    if (isCancelled()) {
                        break;
                    }
                    File f = files.get(i);
                    updateMessage("Reading " + (i + 1) + " of " + files.size() + ": " + f.getName());
                    updateProgress(i, files.size());
                    try {
                        MetadataService.ReadResult r = metadata.read(f);
                        Track t = new Track(f);
                        batch.add(t);
                        // Безопасно вне потока FX: трек не виден UI до appendTracks().
                        t.load(r.data(), r.info());
                        added++;
                    } catch (Exception ex) {
                        failed++;
                    }
                    if (batch.size() >= ADD_BATCH || i == files.size() - 1) {
                        List<Track> chunk = List.copyOf(batch);
                        batch.clear();
                        Platform.runLater(() -> appendTracks(chunk, selectFirst));
                    }
                }
                updateProgress(files.size(), files.size());
                return new int[]{added, failed, files.size()};
            }
        };
        task.setOnSucceeded(e -> {
            int[] r = task.getValue();
            if (r[2] == 0) {
                setStatus("No new supported audio files found", false);
                toast("No new audio files found", "error");
            } else if (r[1] > 0) {
                setStatus("Added " + r[0] + " tracks, " + r[1] + " could not be read", true);
                toast(r[1] + " file(s) could not be read", "error");
            } else {
                setStatus("Added " + r[0] + (r[0] == 1 ? " track" : " tracks"), false);
            }
            refreshForm();
        });
        task.setOnFailed(e -> {
            setStatus("Import failed: " + message(task.getException()), true);
            toast("Import failed", "error");
        });
        run(task);
    }

    private void appendTracks(List<Track> chunk, boolean selectFirst) {
        boolean wasEmpty = tracks.isEmpty();
        for (Track t : chunk) {
            if (loadedPaths.add(t.getFile().getAbsolutePath())) {
                if (useFilenameTitle.isSelected()) {
                    applyFilenameTitles(List.of(t));
                }
                applyDefaults(t);
                tracks.add(t);
            }
        }
        if (selectFirst && (wasEmpty || !hasSelection()) && !chunk.isEmpty()) {
            trackTable.getSelectionModel().clearSelection();
            trackTable.getSelectionModel().select(chunk.get(0));
            trackTable.scrollTo(chunk.get(0));
        }
    }

    @FXML
    private void onRemoveFromList() {
        List<Track> sel = selected();
        if (sel.isEmpty()) {
            return;
        }
        long dirty = sel.stream().filter(Track::isDirty).count();
        if (dirty > 0 && !confirm("Remove " + sel.size() + " track(s) from the list?",
                dirty + " of them have unsaved changes that will be lost. Files on disk are not touched.")) {
            return;
        }
        trackTable.getSelectionModel().clearSelection();
        tracks.removeAll(sel);
        sel.forEach(t -> loadedPaths.remove(t.getFile().getAbsolutePath()));
        setStatus("Removed " + sel.size() + " track(s) from the list", false);
    }

    @FXML
    private void onClearList() {
        if (tracks.isEmpty()) {
            return;
        }
        long dirty = tracks.stream().filter(Track::isDirty).count();
        if (dirty > 0 && !confirm("Clear the list?", dirty + " track(s) have unsaved changes that will be lost.")) {
            return;
        }
        trackTable.getSelectionModel().clearSelection();
        tracks.clear();
        loadedPaths.clear();
        refreshForm();
    }

    @FXML
    private void onFocusSearch() {
        searchField.requestFocus();
        searchField.selectAll();
    }

    private void revealInFinder() {
        List<Track> sel = selected();
        if (sel.isEmpty()) {
            return;
        }
        try {
            new ProcessBuilder("open", "-R", sel.get(0).getFile().getAbsolutePath()).start();
        } catch (IOException ex) {
            setStatus("Could not open Finder: " + ex.getMessage(), true);
        }
    }

    // ================================================================== сохранение / откат

    @FXML
    private void onSave() {
        List<Track> targets = selected().stream().filter(Track::isDirty).toList();
        if (targets.isEmpty()) {
            setStatus("No unsaved changes in the selection", false);
            return;
        }
        saveTracks(targets, null);
    }

    @FXML
    private void onSaveAll() {
        List<Track> targets = dirtyTracks();
        if (targets.isEmpty()) {
            setStatus("Nothing to save", false);
            return;
        }
        saveTracks(targets, null);
    }

    private List<Track> dirtyTracks() {
        return tracks.stream().filter(Track::isDirty).toList();
    }

    private void saveTracks(List<Track> targets, Consumer<Integer> onDone) {
        // Снимок в потоке FX; воркер видит только неизменяемые данные.
        Map<Track, TagData> snapshots = new LinkedHashMap<>();
        targets.forEach(t -> snapshots.put(t, t.toTagData()));

        Task<Map<Track, String>> task = new Task<>() {
            @Override
            protected Map<Track, String> call() {
                Map<Track, String> errors = new LinkedHashMap<>();
                int i = 0;
                for (Map.Entry<Track, TagData> e : snapshots.entrySet()) {
                    updateMessage("Saving " + (i + 1) + " of " + snapshots.size() + ": " + e.getKey().getFileName());
                    updateProgress(i++, snapshots.size());
                    try {
                        metadata.write(e.getKey().getFile(), e.getValue());
                    } catch (Exception ex) {
                        errors.put(e.getKey(), message(ex));
                    }
                }
                updateProgress(snapshots.size(), snapshots.size());
                return errors;
            }
        };
        task.setOnSucceeded(e -> {
            Map<Track, String> errors = task.getValue();
            snapshots.forEach((t, snap) -> {
                // Сбрасываем флаг изменения, только если пользователь не редактировал снова во время сохранения.
                if (!errors.containsKey(t) && t.toTagData().equals(snap)) {
                    t.markSaved();
                }
            });
            int ok = snapshots.size() - errors.size();
            if (errors.isEmpty()) {
                String msg = "Saved " + ok + (ok == 1 ? " file" : " files") + " successfully";
                setStatus(msg, false);
                toast("✓ " + msg, "success");
            } else {
                Map.Entry<Track, String> first = errors.entrySet().iterator().next();
                String msg = "Error saving " + errors.size() + " of " + snapshots.size() + " file(s) — "
                        + first.getKey().getFileName() + ": " + first.getValue();
                setStatus(msg, true);
                toast("✕ Error saving " + errors.size() + " file(s)", "error");
            }
            updateCounts();
            refreshForm();
            if (onDone != null) {
                onDone.accept(errors.size());
            }
        });
        task.setOnFailed(e -> {
            setStatus("Save failed: " + message(task.getException()), true);
            toast("✕ Error saving files", "error");
        });
        run(task);
    }

    @FXML
    private void onRevert() {
        List<Track> targets = selected();
        if (targets.isEmpty()) {
            return;
        }
        Task<Map<Track, MetadataService.ReadResult>> task = new Task<>() {
            @Override
            protected Map<Track, MetadataService.ReadResult> call() throws Exception {
                Map<Track, MetadataService.ReadResult> out = new LinkedHashMap<>();
                for (int i = 0; i < targets.size(); i++) {
                    updateMessage("Reloading " + targets.get(i).getFileName());
                    updateProgress(i, targets.size());
                    out.put(targets.get(i), metadata.read(targets.get(i).getFile()));
                }
                return out;
            }
        };
        task.setOnSucceeded(e -> {
            task.getValue().forEach((t, r) -> t.load(r.data(), r.info()));
            setStatus("Reloaded " + targets.size() + " track(s) from disk", false);
            updateCounts();
            refreshForm();
        });
        task.setOnFailed(e -> setStatus("Reload failed: " + message(task.getException()), true));
        run(task);
    }

    // ================================================================== автозаполнение

    @FXML
    private void onAutoFill() {
        List<Track> sel = selected();
        if (sel.isEmpty()) {
            return;
        }
        String pattern = currentPattern();
        if (!patternBox.getItems().contains(pattern)) {
            patternBox.getItems().add(pattern);
        }
        prefs.put("pattern", pattern);
        int matched = 0;
        for (Track t : sel) {
            Map<Track.Field, String> parsed = FilenameParser.parse(relativeName(t), pattern);
            if (!parsed.isEmpty()) {
                matched++;
                parsed.forEach(t::edit);
            }
        }
        refreshForm();
        updateCounts();
        if (matched == 0) {
            setStatus("No filenames matched “" + pattern + "”", true);
            toast("No filenames matched the pattern", "error");
        } else {
            setStatus("Auto-filled " + matched + " of " + sel.size() + " track(s) from filename — review, then ⌘S to save", false);
        }
    }

    // ================================================================== обложка

    @FXML
    private void onPasteCover() {
        if (!hasSelection()) {
            return;
        }
        Artwork art = imageFrom(Clipboard.getSystemClipboard());
        if (art == null) {
            setStatus("Clipboard doesn't contain an image", true);
            toast("No image on the clipboard", "error");
            return;
        }
        applyCover(art, "Pasted cover art");
    }

    @FXML
    private void onChooseCover() {
        if (!hasSelection()) {
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setTitle("Choose Cover Image");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images", "*.jpg", "*.jpeg", "*.png"));
        initialDir().ifPresent(fc::setInitialDirectory);
        File f = fc.showOpenDialog(stage);
        if (f != null) {
            Artwork art = readImageFile(f);
            if (art != null) {
                applyCover(art, "Cover set from " + f.getName());
            }
        }
    }

    @FXML
    private void onRemoveCover() {
        List<Track> sel = selected();
        if (sel.isEmpty()) {
            return;
        }
        sel.forEach(t -> t.editArtwork(null));
        refreshForm();
        updateCounts();
        setStatus("Cover art removed from " + sel.size() + " track(s) — ⌘S to save", false);
    }

    @FXML
    private void onCropCover() {
        List<Track> sel = selected();
        if (sel.isEmpty() || sel.get(0).getArtwork() == null) {
            return;
        }
        Artwork art = sel.get(0).getArtwork();
        if (!sel.stream().allMatch(t -> Objects.equals(t.getArtwork(), art))) {
            setStatus("Selected tracks have different covers — select tracks that share one to crop", true);
            return;
        }
        Image img = new Image(new ByteArrayInputStream(art.data()));
        if (img.isError()) {
            setStatus("This cover can't be decoded for cropping", true);
            return;
        }
        CropDialog.show(stage, img).ifPresent((Rectangle2D r) -> {
            int x = (int) r.getMinX();
            int y = (int) r.getMinY();
            int w = (int) r.getWidth();
            int h = (int) r.getHeight();
            try {
                // Обрезаем цветной оригинал, чтобы чёрно-белый режим можно было потом выключить.
                Map<Artwork, Artwork> croppedByOriginal = new java.util.HashMap<>();
                for (Track t : sel) {
                    Artwork color = t.getColorArtwork();
                    Artwork cropped = croppedByOriginal.get(color);
                    if (cropped == null) {
                        cropped = ImageOps.crop(color, x, y, w, h);
                        croppedByOriginal.put(color, cropped);
                    }
                    boolean wasGray = t.isGrayscale();
                    t.editArtwork(cropped);
                    if (wasGray) {
                        t.setGrayscale(ImageOps.grayscale(cropped));
                    }
                }
                refreshForm();
                updateCounts();
                setStatus("Cropped cover to " + w + " × " + h + " for " + sel.size() + " track(s) — ⌘S to save", false);
            } catch (IOException ex) {
                setStatus("Crop failed: " + ex.getMessage(), true);
                toast("Crop failed", "error");
            }
        });
    }

    /** Переключает чёрно-белый режим: если все выбранные обложки уже ч/б, восстанавливает цветные оригиналы. */
    @FXML
    private void onGrayscaleCover() {
        List<Track> withCover = selected().stream().filter(t -> t.getArtwork() != null).toList();
        if (withCover.isEmpty()) {
            setStatus("The selection has no cover art to convert", true);
            return;
        }
        boolean allGray = withCover.stream().allMatch(Track::isGrayscale);
        if (allGray) {
            withCover.forEach(Track::clearGrayscale);
            refreshForm();
            updateCounts();
            setStatus("Restored colour on " + withCover.size() + " cover(s) — ⌘S to save", false);
            return;
        }
        Map<Artwork, Artwork> cache = new java.util.HashMap<>();
        try {
            for (Track t : withCover) {
                if (t.isGrayscale()) {
                    continue;
                }
                Artwork color = t.getColorArtwork();
                Artwork gray = cache.get(color);
                if (gray == null) {
                    gray = ImageOps.grayscale(color);
                    cache.put(color, gray);
                }
                t.setGrayscale(gray);
            }
        } catch (IOException ex) {
            setStatus("Black & white conversion failed: " + ex.getMessage(), true);
            toast("Conversion failed", "error");
        }
        refreshForm();
        updateCounts();
        setStatus("Converted " + withCover.size() + " cover(s) to black & white — click again to restore colour", false);
    }

    @FXML
    private void onExportCover() {
        List<Track> sel = selected();
        if (sel.isEmpty() || sel.get(0).getArtwork() == null) {
            return;
        }
        Artwork art = sel.get(0).getArtwork();
        FileChooser fc = new FileChooser();
        fc.setTitle("Export Cover Art");
        String ext = art.formatName().equals("PNG") ? "png" : art.formatName().equals("GIF") ? "gif" : "jpg";
        fc.setInitialFileName("cover." + ext);
        File f = fc.showSaveDialog(stage);
        if (f != null) {
            try {
                Files.write(f.toPath(), art.data());
                setStatus("Exported cover to " + f.getName(), false);
            } catch (IOException ex) {
                setStatus("Export failed: " + ex.getMessage(), true);
            }
        }
    }

    private void onCoverDropped(DragEvent e) {
        coverPane.getStyleClass().remove("drop-target");
        Artwork art = imageFrom(e.getDragboard());
        boolean ok = art != null && hasSelection();
        if (ok) {
            applyCover(art, "Cover art dropped");
        }
        e.setDropCompleted(ok);
        e.consume();
    }

    private void applyCover(Artwork art, String what) {
        List<Track> sel = selected();
        sel.forEach(t -> t.editArtwork(art));
        refreshForm();
        updateCounts();
        setStatus(what + " for " + sel.size() + " track(s) — ⌘S to save", false);
    }

    private boolean clipboardHasImage() {
        Clipboard cb = Clipboard.getSystemClipboard();
        if (cb.hasImage()) {
            return true;
        }
        return cb.hasFiles() && cb.getFiles().stream().anyMatch(MainController::isImageFile);
    }

    /** Извлекает изображение из буфера обмена или dragboard: файлы изображений используются как есть, «сырые» изображения кодируются в JPEG. */
    private Artwork imageFrom(Clipboard cb) {
        if (cb.hasFiles()) {
            for (File f : cb.getFiles()) {
                if (isImageFile(f)) {
                    return readImageFile(f);
                }
            }
        }
        if (cb.hasImage() && cb.getImage() != null) {
            try {
                return new Artwork(encodeJpeg(cb.getImage()), "image/jpeg");
            } catch (IOException ex) {
                setStatus("Could not read image: " + ex.getMessage(), true);
            }
        }
        return null;
    }

    private static boolean isImageFile(File f) {
        String n = f.getName().toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        return f.isFile() && dot > 0 && IMAGE_EXTENSIONS.contains(n.substring(dot + 1));
    }

    private Artwork readImageFile(File f) {
        try {
            byte[] bytes = Files.readAllBytes(f.toPath());
            Image probe = new Image(new ByteArrayInputStream(bytes));
            if (probe.isError()) {
                setStatus(f.getName() + " is not a readable image", true);
                return null;
            }
            return Artwork.of(bytes);
        } catch (IOException ex) {
            setStatus("Could not read " + f.getName() + ": " + ex.getMessage(), true);
            return null;
        }
    }

    /** Кодирует изображение JavaFX в JPEG высокого качества (альфа-канал заливается белым). */
    static byte[] encodeJpeg(Image img) throws IOException {
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        int[] argb = new int[w * h];
        img.getPixelReader().getPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), argb, 0, w);
        for (int i = 0; i < argb.length; i++) {
            int p = argb[i];
            int a = p >>> 24;
            if (a != 255) {
                int r = ((p >> 16 & 0xFF) * a + 255 * (255 - a)) / 255;
                int g = ((p >> 8 & 0xFF) * a + 255 * (255 - a)) / 255;
                int b = ((p & 0xFF) * a + 255 * (255 - a)) / 255;
                argb[i] = r << 16 | g << 8 | b;
            }
        }
        BufferedImage bi = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        bi.setRGB(0, 0, w, h, argb, 0, w);

        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(0.92f);
            writer.write(null, new IIOImage(bi, null, null), param);
        } finally {
            writer.dispose();
        }
        return out.toByteArray();
    }

    // ================================================================== обратная связь и помощники

    private void run(Task<?> task) {
        runningTasks++;
        progressBar.setVisible(true);
        progressBar.setManaged(true);
        progressBar.progressProperty().bind(task.progressProperty());
        statusLabel.textProperty().bind(task.messageProperty());
        statusLabel.getStyleClass().removeAll("success", "error");
        task.runningProperty().addListener((obs, was, running) -> {
            if (!running) {
                runningTasks--;
                statusLabel.textProperty().unbind();
                if (runningTasks == 0) {
                    progressBar.progressProperty().unbind();
                    progressBar.setVisible(false);
                    progressBar.setManaged(false);
                }
            }
        });
        io.submit(task);
    }

    private void setStatus(String msg, boolean error) {
        if (statusLabel.textProperty().isBound()) {
            statusLabel.textProperty().unbind();
        }
        statusLabel.setText(msg);
        statusLabel.getStyleClass().removeAll("success", "error");
        if (error) {
            statusLabel.getStyleClass().add("error");
        }
    }

    private void toast(String msg, String kind) {
        Label l = new Label(msg);
        l.getStyleClass().addAll("toast", kind);
        l.setOpacity(0);
        toastBox.getChildren().add(l);
        FadeTransition in = new FadeTransition(Duration.millis(160), l);
        in.setToValue(1);
        FadeTransition out = new FadeTransition(Duration.millis(400), l);
        out.setToValue(0);
        SequentialTransition seq = new SequentialTransition(in, new PauseTransition(Duration.seconds(2.4)), out);
        seq.setOnFinished(e -> toastBox.getChildren().remove(l));
        seq.play();
    }

    /** Подключает к диалогу таблицу стилей приложения и текущую (обновляемую) тему. */
    private void skin(Dialog<?> d) {
        d.getDialogPane().getStylesheets().addAll(stage.getScene().getStylesheets());
        ThemeManager.style(d.getDialogPane());
    }

    private boolean confirm(String header, String content) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, content, ButtonType.OK, ButtonType.CANCEL);
        a.initOwner(stage);
        skin(a);
        a.setHeaderText(header);
        return a.showAndWait().filter(b -> b == ButtonType.OK).isPresent();
    }

    private static String message(Throwable t) {
        if (t == null) {
            return "unknown error";
        }
        String m = t.getMessage();
        return m == null || m.isBlank() ? t.getClass().getSimpleName() : m;
    }

    private static String humanSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return (bytes / 1024) + " KB";
        }
        return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
    }

}
