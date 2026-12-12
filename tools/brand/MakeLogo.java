import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.TextAttribute;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Draws src/main/resources/brand/tejas-logo.png: a rising-sun mark, the
 * TEJAS wordmark and FINANCIAL PLANNER underneath, on a transparent background.
 * Run from the project root: java tools/brand/MakeLogo.java
 */
public class MakeLogo {
    private static final Color INK = new Color(0x14, 0x29, 0x3d);
    private static final Color ACCENT = new Color(0x8F, 0x3B, 0x1A);
    private static final Color SUN = new Color(0xE8, 0x8A, 0x1A);

    public static void main(String[] args) throws Exception {
        int width = 2400;
        int height = 760;
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);

        // Mark: a sun rising over a growth line, in a 560 x 560 box.
        int markX = 20;
        int markY = 100;
        int mark = 560;
        int cx = markX + mark / 2;
        int horizon = markY + 380;
        g.setColor(SUN);
        g.fillArc(cx - 170, horizon - 170, 340, 340, 0, 180);
        g.setStroke(new BasicStroke(34, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 5; i++) {
            double angle = Math.toRadians(25 + i * 32.5);
            g.drawLine(cx + (int) (225 * Math.cos(angle)), horizon - (int) (225 * Math.sin(angle)),
                    cx + (int) (290 * Math.cos(angle)), horizon - (int) (290 * Math.sin(angle)));
        }
        g.setColor(ACCENT);
        g.setStroke(new BasicStroke(46, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        Path2D growth = new Path2D.Double();
        growth.moveTo(markX + 10, horizon + 130);
        growth.lineTo(markX + 200, horizon + 40);
        growth.lineTo(markX + 330, horizon + 90);
        growth.lineTo(markX + mark - 20, horizon - 40);
        g.draw(growth);
        g.fillPolygon(new int[] {markX + mark + 30, markX + mark - 80, markX + mark - 20},
                new int[] {horizon - 75, horizon - 70, horizon + 30}, 3);

        // Wordmark.
        int textX = markX + mark + 90;
        Font word = new Font("Arial Black", Font.PLAIN, 380)
                .deriveFont(Map.of(TextAttribute.TRACKING, 0.04));
        g.setFont(word);
        g.setColor(INK);
        FontMetrics wm = g.getFontMetrics();
        int baseline = 450;
        g.drawString("TEJAS", textX, baseline);
        int wordWidth = wm.stringWidth("TEJAS");

        Font tag = new Font("Arial", Font.BOLD, 112).deriveFont(Map.of(TextAttribute.TRACKING, 0.16));
        g.setFont(tag);
        g.setColor(ACCENT);
        FontMetrics tm = g.getFontMetrics();
        String tagline = "FINANCIAL PLANNER";
        double scale = Math.min(1.0, (double) wordWidth / tm.stringWidth(tagline));
        g.setFont(tag.deriveFont((float) (112 * scale)));
        g.drawString(tagline, textX + 6, baseline + 175);
        g.dispose();

        int right = textX + Math.max(wordWidth, g.getFontMetrics(tag).stringWidth(tagline)) + 20;
        BufferedImage cropped = image.getSubimage(0, 150, Math.min(width, right), 510);
        File out = new File("src/main/resources/brand/tejas-logo.png");
        ImageIO.write(cropped, "png", out);
        System.out.println("wrote " + out + " " + cropped.getWidth() + "x" + cropped.getHeight());
    }
}
