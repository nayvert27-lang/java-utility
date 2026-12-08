package com.mactagger.controller;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Window;

import java.util.Optional;

/**
 * Модальный редактор обрезки. Пользователь перетаскивает выделение над изображением (перемещает
 * внутри, меняет размер угловыми маркерами или рисует новое за пределами) и может зафиксировать пропорции.
 * Возвращает выбранный прямоугольник в пиксельных координатах исходного изображения.
 */
public final class CropDialog {

    private static final double MAX_W = 640;
    private static final double MAX_H = 440;
    private static final double HANDLE = 9;
    private static final double MIN_SIZE = 12; // пиксели отображения; меньшие выделения применить нельзя

    private record Ratio(String label, double value) {
        @Override
        public String toString() {
            return label;
        }
    }

    private enum Mode {NONE, MOVE, RESIZE}

    private final Image image;
    private final double scale;
    private final double dw;
    private final double dh;
    private final Canvas canvas;
    private final Label sizeLabel = new Label();
    private final ComboBox<Ratio> ratioBox = new ComboBox<>();
    private javafx.scene.Node applyButton;

    // выделение в координатах отображения
    private double sx;
    private double sy;
    private double sw;
    private double sh;

    private Mode mode = Mode.NONE;
    private double anchorX;
    private double anchorY;
    private double grabDx;
    private double grabDy;

    private CropDialog(Image image) {
        this.image = image;
        this.scale = Math.min(MAX_W / image.getWidth(), MAX_H / image.getHeight());
        this.dw = Math.round(image.getWidth() * scale);
        this.dh = Math.round(image.getHeight() * scale);
        this.canvas = new Canvas(dw, dh);
    }

    /** Показывает диалог и возвращает прямоугольник обрезки в пикселях изображения или пустое значение при отмене. */
    public static Optional<Rectangle2D> show(Window owner, Image image) {
        return new CropDialog(image).run(owner);
    }

    private Optional<Rectangle2D> run(Window owner) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Crop Cover");
        dialog.setHeaderText(null);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.APPLY);
        if (owner != null && owner.getScene() != null) {
            dialog.getDialogPane().getStylesheets().addAll(owner.getScene().getStylesheets());
        }
        dialog.getDialogPane().getStyleClass().add("crop-dialog");
        ThemeManager.style(dialog.getDialogPane());

        ratioBox.getItems().addAll(
                new Ratio("Free", 0), new Ratio("Square 1:1", 1), new Ratio("4:3", 4.0 / 3),
                new Ratio("3:4", 3.0 / 4), new Ratio("16:9", 16.0 / 9));
        ratioBox.getSelectionModel().select(1);
        ratioBox.valueProperty().addListener((o, a, b) -> resetSelection());

        Label hint = new Label("Drag to move · drag corners to resize · drag outside to draw a new area");
        hint.getStyleClass().add("info-label");
        sizeLabel.getStyleClass().add("info-label");

        // Переключатель темы остаётся доступным, пока этот модальный диалог блокирует главное окно.
        javafx.scene.control.Button themeBtn = new javafx.scene.control.Button();
        themeBtn.getStyleClass().add("icon-button");
        Runnable syncTheme = () -> {
            boolean dark = ThemeManager.isDark();
            themeBtn.setText(dark ? "☀" : "☾");
            themeBtn.setTooltip(new javafx.scene.control.Tooltip(dark ? "Switch to light appearance" : "Switch to dark appearance"));
        };
        syncTheme.run();
        themeBtn.setOnAction(e -> {
            ThemeManager.setMode(ThemeManager.isDark() ? ThemeManager.Mode.LIGHT : ThemeManager.Mode.DARK);
            syncTheme.run();
        });
        javafx.scene.layout.Region spacer = new javafx.scene.layout.Region();
        HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        HBox bar = new HBox(10, new Label("Aspect"), ratioBox, spacer, themeBtn);
        bar.setAlignment(Pos.CENTER_LEFT);

        StackPane stage = new StackPane(canvas);
        stage.getStyleClass().add("crop-stage");
        stage.setPadding(new Insets(10));
        stage.setMaxWidth(dw + 20);

        VBox box = new VBox(12, bar, stage, sizeLabel, hint);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(4));
        dialog.getDialogPane().setContent(box);

        canvas.setOnMousePressed(this::pressed);
        canvas.setOnMouseDragged(this::dragged);
        canvas.setOnMouseReleased(e -> mode = Mode.NONE);
        canvas.setOnMouseMoved(this::hover);

        applyButton = dialog.getDialogPane().lookupButton(ButtonType.APPLY);
        resetSelection();

        boolean ok = dialog.showAndWait().filter(b -> b == ButtonType.APPLY).isPresent();
        if (!ok) {
            return Optional.empty();
        }
        double iw = image.getWidth();
        double ih = image.getHeight();
        int x = (int) Math.round(Math.max(0, sx / scale));
        int y = (int) Math.round(Math.max(0, sy / scale));
        int w = (int) Math.round(Math.min(iw - x, sw / scale));
        int h = (int) Math.round(Math.min(ih - y, sh / scale));
        return Optional.of(new Rectangle2D(x, y, Math.max(1, w), Math.max(1, h)));
    }

    // ------------------------------------------------------------ логика выделения

    private double aspect() {
        Ratio r = ratioBox.getValue();
        return r == null ? 0 : r.value();
    }

    /** Наибольшее центрированное выделение с текущими пропорциями (всё изображение при "Free"). */
    private void resetSelection() {
        double a = aspect();
        if (a <= 0) {
            sx = 0;
            sy = 0;
            sw = dw;
            sh = dh;
        } else {
            sw = Math.min(dw, dh * a);
            sh = sw / a;
            sx = (dw - sw) / 2;
            sy = (dh - sh) / 2;
        }
        redraw();
    }

    private void pressed(MouseEvent e) {
        double x = clamp(e.getX(), 0, dw);
        double y = clamp(e.getY(), 0, dh);
        // Угловые маркеры → изменение размера с якорем в противоположном углу
        double[][] corners = {{sx, sy}, {sx + sw, sy}, {sx, sy + sh}, {sx + sw, sy + sh}};
        for (int i = 0; i < 4; i++) {
            if (Math.abs(x - corners[i][0]) <= HANDLE + 3 && Math.abs(y - corners[i][1]) <= HANDLE + 3) {
                double[] opposite = corners[3 - i];
                anchorX = opposite[0];
                anchorY = opposite[1];
                mode = Mode.RESIZE;
                return;
            }
        }
        if (x >= sx && x <= sx + sw && y >= sy && y <= sy + sh) {
            mode = Mode.MOVE;
            grabDx = x - sx;
            grabDy = y - sy;
        } else {
            mode = Mode.RESIZE; // начинаем новое выделение с этой точки
            anchorX = x;
            anchorY = y;
            sx = x;
            sy = y;
            sw = 0;
            sh = 0;
        }
    }

    private void dragged(MouseEvent e) {
        double x = clamp(e.getX(), 0, dw);
        double y = clamp(e.getY(), 0, dh);
        if (mode == Mode.MOVE) {
            sx = clamp(x - grabDx, 0, dw - sw);
            sy = clamp(y - grabDy, 0, dh - sh);
        } else if (mode == Mode.RESIZE) {
            resizeFromAnchor(x, y);
        }
        redraw();
    }

    private void resizeFromAnchor(double mx, double my) {
        double dx = mx - anchorX;
        double dy = my - anchorY;
        double signX = dx < 0 ? -1 : 1;
        double signY = dy < 0 ? -1 : 1;
        double availW = signX > 0 ? dw - anchorX : anchorX;
        double availH = signY > 0 ? dh - anchorY : anchorY;
        double w = Math.min(Math.abs(dx), availW);
        double h = Math.min(Math.abs(dy), availH);
        double a = aspect();
        if (a > 0) {
            h = w / a;
            if (h > availH) {
                h = availH;
                w = h * a;
            }
        }
        sw = w;
        sh = h;
        sx = signX > 0 ? anchorX : anchorX - w;
        sy = signY > 0 ? anchorY : anchorY - h;
    }

    private void hover(MouseEvent e) {
        double x = e.getX();
        double y = e.getY();
        boolean corner = false;
        for (double cx : new double[]{sx, sx + sw}) {
            for (double cy : new double[]{sy, sy + sh}) {
                corner |= Math.abs(x - cx) <= HANDLE + 3 && Math.abs(y - cy) <= HANDLE + 3;
            }
        }
        boolean inside = x >= sx && x <= sx + sw && y >= sy && y <= sy + sh;
        canvas.setCursor(corner ? javafx.scene.Cursor.CROSSHAIR
                : inside ? javafx.scene.Cursor.MOVE : javafx.scene.Cursor.DEFAULT);
    }

    // ------------------------------------------------------------ отрисовка

    private void redraw() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        g.clearRect(0, 0, dw, dh);
        g.drawImage(image, 0, 0, dw, dh);
        g.setFill(Color.rgb(0, 0, 0, 0.58));
        g.fillRect(0, 0, dw, dh);

        if (sw >= 1 && sh >= 1) {
            // перерисовываем выделенную часть без затемнения
            g.drawImage(image, sx / scale, sy / scale, sw / scale, sh / scale, sx, sy, sw, sh);

            // направляющие правила третей
            g.setStroke(Color.rgb(255, 255, 255, 0.35));
            g.setLineWidth(1);
            for (int i = 1; i <= 2; i++) {
                double gx = Math.round(sx + sw * i / 3) + 0.5;
                double gy = Math.round(sy + sh * i / 3) + 0.5;
                g.strokeLine(gx, sy, gx, sy + sh);
                g.strokeLine(sx, gy, sx + sw, gy);
            }
            g.setStroke(Color.WHITE);
            g.setLineWidth(2);
            g.strokeRect(sx + 1, sy + 1, Math.max(0, sw - 2), Math.max(0, sh - 2));

            g.setFill(Color.WHITE);
            for (double cx : new double[]{sx, sx + sw}) {
                for (double cy : new double[]{sy, sy + sh}) {
                    g.fillOval(cx - HANDLE / 2, cy - HANDLE / 2, HANDLE, HANDLE);
                }
            }
        }
        if (applyButton != null) {
            applyButton.setDisable(sw < MIN_SIZE || sh < MIN_SIZE);
        }
        long pw = Math.round(sw / scale);
        long ph = Math.round(sh / scale);
        sizeLabel.setText("Selection: " + pw + " × " + ph + " px   (original "
                + (int) image.getWidth() + " × " + (int) image.getHeight() + ")");
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
