import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Рисует мастер-иконку приложения 1024×1024 (сетка macOS "big sur": тело 824 px, поля 100 px).
 * Использование: java tools/IconGen.java out.png
 */
public class IconGen {
    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        int s = 1024;
        BufferedImage img = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        // Тень
        for (int i = 0; i < 24; i++) {
            g.setColor(new Color(0, 0, 0, 3));
            g.fill(new RoundRectangle2D.Double(100 - i / 2.0, 112 - i / 2.0 + 6, 824 + i, 824 + i, 190 + i, 190 + i));
        }
        // Тело
        RoundRectangle2D body = new RoundRectangle2D.Double(100, 100, 824, 824, 185, 185);
        g.setPaint(new GradientPaint(100, 100, new Color(0x2B, 0x2F, 0x4A), 924, 924, new Color(0x12, 0x14, 0x22)));
        g.fill(body);
        g.setClip(body);
        // Свечение акцента
        g.setPaint(new GradientPaint(100, 924, new Color(0x5B, 0x8C, 0xFF, 160), 700, 300, new Color(0xB0, 0x6A, 0xFF, 0)));
        g.fill(body);
        g.setClip(null);
        g.setStroke(new BasicStroke(3f));
        g.setColor(new Color(255, 255, 255, 30));
        g.draw(body);

        // Форма ценника (повёрнутая) за нотой
        Graphics2D t = (Graphics2D) g.create();
        t.rotate(Math.toRadians(-20), 512, 512);
        Path2D tag = new Path2D.Double();
        tag.moveTo(330, 300);
        tag.lineTo(640, 300);
        tag.lineTo(760, 512);
        tag.lineTo(640, 724);
        tag.lineTo(330, 724);
        tag.closePath();
        t.setPaint(new GradientPaint(330, 300, new Color(0x6E, 0xA8, 0xFF), 760, 724, new Color(0x9B, 0x6B, 0xFF)));
        RoundStroke.fillRounded(t, tag);
        t.setColor(new Color(0x12, 0x14, 0x22));
        t.fill(new Ellipse2D.Double(690 - 28, 512 - 28, 56, 56));
        t.dispose();

        // Нота (белая), смещена влево и вниз, чтобы лечь в тело ценника
        g.translate(-48, 20);
        g.setColor(Color.WHITE);
        // штили + перекладина
        GeneralPath beam = new GeneralPath();
        beam.moveTo(440, 380);
        beam.lineTo(600, 340);
        beam.lineTo(600, 392);
        beam.lineTo(440, 432);
        beam.closePath();
        g.fill(beam);
        g.fillRect(440, 400, 26, 240);
        g.fillRect(574, 360, 26, 240);
        // головки
        Graphics2D h = (Graphics2D) g.create();
        h.rotate(Math.toRadians(-22), 420, 640);
        h.fill(new Ellipse2D.Double(372, 606, 100, 72));
        h.dispose();
        h = (Graphics2D) g.create();
        h.rotate(Math.toRadians(-22), 554, 600);
        h.fill(new Ellipse2D.Double(506, 566, 100, 72));
        h.dispose();

        g.dispose();
        ImageIO.write(img, "png", new File(args[0]));
    }

    /** Заливает многоугольник со смягчёнными углами, обводя его скруглённым соединением. */
    static final class RoundStroke {
        static void fillRounded(Graphics2D g, Path2D p) {
            g.fill(p);
            g.setStroke(new BasicStroke(56, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(p);
        }
    }
}
