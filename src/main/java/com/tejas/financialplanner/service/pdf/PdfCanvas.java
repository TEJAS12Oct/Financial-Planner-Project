package com.tejas.financialplanner.service.pdf;

import java.awt.Color;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

/**
 * A small drawing layer over PDFBox: millimetre units, origin at the top-left,
 * a current position, and Cell/MultiCell text placement.
 */
final class PdfCanvas implements AutoCloseable {

    static final float PAGE_WIDTH = 210f;
    static final float PAGE_HEIGHT = 297f;
    static final float LEFT_MARGIN = 18f;
    /** fpdf's default cell padding (1/10 of its 1 cm default margin). */
    private static final float CELL_MARGIN = 1.0f;
    private static final float POINTS_PER_MM = 72f / 25.4f;

    enum Align { LEFT, CENTER, RIGHT }

    private final PDDocument document;
    private final PDFont regular;
    private final PDFont bold;
    private final Map<Integer, Boolean> glyphCache = new HashMap<>();
    private PDPageContentStream stream;
    private PDFont font;
    private float fontSize = 12;
    private Color textColor = Color.BLACK;
    private Color fillColor = Color.WHITE;
    private Color drawColor = Color.BLACK;
    private float lineWidth = 0.2f;
    private float x;
    private float y;

    PdfCanvas(PDDocument document, PDFont regular, PDFont bold) {
        this.document = document;
        this.regular = regular;
        this.bold = bold;
        this.font = regular;
    }

    void addPage() throws IOException {
        closeStream();
        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        stream = new PDPageContentStream(document, page);
        x = LEFT_MARGIN;
        y = 18f;
    }

    // ---- state ----

    void setFont(boolean isBold, float size) {
        font = isBold ? bold : regular;
        fontSize = size;
    }

    void setTextColor(int r, int g, int b) {
        textColor = new Color(r, g, b);
    }

    void setFillColor(int r, int g, int b) {
        fillColor = new Color(r, g, b);
    }

    void setDrawColor(int r, int g, int b) {
        drawColor = new Color(r, g, b);
    }

    void setLineWidth(float width) {
        lineWidth = width;
    }

    void setXY(float newX, float newY) {
        x = newX;
        y = newY;
    }

    void setX(float newX) {
        x = newX;
    }

    float getY() {
        return y;
    }

    /** Width of the text in millimetres with the current font. */
    float stringWidth(String text) {
        try {
            return font.getStringWidth(printable(text)) / 1000f * fontSize / POINTS_PER_MM;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ---- shapes ----

    void fillRect(float rx, float ry, float w, float h) throws IOException {
        stream.setNonStrokingColor(fillColor);
        stream.addRect(pt(rx), pt(PAGE_HEIGHT - ry - h), pt(w), pt(h));
        stream.fill();
    }

    void strokeRect(float rx, float ry, float w, float h) throws IOException {
        stream.setStrokingColor(drawColor);
        stream.setLineWidth(pt(lineWidth));
        stream.addRect(pt(rx), pt(PAGE_HEIGHT - ry - h), pt(w), pt(h));
        stream.stroke();
    }

    void line(float x1, float y1, float x2, float y2) throws IOException {
        stream.setStrokingColor(drawColor);
        stream.setLineWidth(pt(lineWidth));
        stream.moveTo(pt(x1), pt(PAGE_HEIGHT - y1));
        stream.lineTo(pt(x2), pt(PAGE_HEIGHT - y2));
        stream.stroke();
    }

    void fillPolygon(List<float[]> points) throws IOException {
        stream.setNonStrokingColor(fillColor);
        float[] first = points.get(0);
        stream.moveTo(pt(first[0]), pt(PAGE_HEIGHT - first[1]));
        for (int i = 1; i < points.size(); i++) {
            stream.lineTo(pt(points.get(i)[0]), pt(PAGE_HEIGHT - points.get(i)[1]));
        }
        stream.closePath();
        stream.fill();
    }

    void fillCircle(float cx, float cy, float radius) throws IOException {
        List<float[]> points = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            double a = 2 * Math.PI * i / 120;
            points.add(new float[] {(float) (cx + radius * Math.cos(a)), (float) (cy + radius * Math.sin(a))});
        }
        fillPolygon(points);
    }

    /** Draws a PNG; a height of 0 keeps the image's aspect ratio. */
    void image(byte[] png, String name, float ix, float iy, float w, float h) throws IOException {
        PDImageXObject image = PDImageXObject.createFromByteArray(document, png, name);
        float height = h > 0 ? h : w * image.getHeight() / image.getWidth();
        stream.drawImage(image, pt(ix), pt(PAGE_HEIGHT - iy - height), pt(w), pt(height));
    }

    // ---- text ----

    /**
     * fpdf CellFormat without border or fill: text in a w x h box at the current
     * position, vertically centred. {@code newLine} moves to the next line at
     * the left margin; otherwise the position moves right by w.
     */
    void cell(float w, float h, String text, Align align, boolean newLine) throws IOException {
        String value = printable(text).replace('\n', ' ');
        if (!value.isEmpty()) {
            float width = stringWidth(value);
            float dx = switch (align) {
                case RIGHT -> w - CELL_MARGIN - width;
                case CENTER -> (w - width) / 2;
                case LEFT -> CELL_MARGIN;
            };
            float baseline = y + 0.5f * h + 0.3f * (fontSize / POINTS_PER_MM);
            stream.beginText();
            stream.setFont(font, fontSize);
            stream.setNonStrokingColor(textColor);
            stream.newLineAtOffset(pt(x + dx), pt(PAGE_HEIGHT - baseline));
            stream.showText(value);
            stream.endText();
        }
        if (newLine) {
            x = LEFT_MARGIN;
            y += h;
        } else {
            x += w;
        }
    }

    /** fpdf MultiCell: wraps text to the width, one line of height h per row, then returns to the margin. */
    void multiCell(float w, float h, String text, Align align) throws IOException {
        float startX = x;
        for (String line : wrap(printable(text), w - 2 * CELL_MARGIN)) {
            x = startX;
            cell(w, h, line, align, false);
            y += h;
        }
        x = LEFT_MARGIN;
    }

    List<String> wrap(String text, float maxWidth) {
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split(" ", -1)) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (stringWidth(candidate) <= maxWidth) {
                    line.setLength(0);
                    line.append(candidate);
                    continue;
                }
                if (!line.isEmpty()) {
                    lines.add(line.toString());
                    line.setLength(0);
                }
                // A word wider than the line is split by characters, as fpdf does.
                for (int i = 0; i < word.length(); i++) {
                    if (!line.isEmpty() && stringWidth(line.toString() + word.charAt(i)) > maxWidth) {
                        lines.add(line.toString());
                        line.setLength(0);
                    }
                    line.append(word.charAt(i));
                }
            }
            lines.add(line.toString());
        }
        return lines;
    }

    /** Replaces characters the embedded fonts cannot draw with '?', so rendering never fails. */
    String printable(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(text.length());
        text.codePoints().forEach(cp -> {
            if (cp == '\n' || hasGlyph(cp)) {
                out.appendCodePoint(cp);
            } else if (Character.isWhitespace(cp)) {
                out.append(' ');
            } else {
                out.append('?');
            }
        });
        return out.toString();
    }

    private boolean hasGlyph(int codePoint) {
        return glyphCache.computeIfAbsent(codePoint, cp -> {
            try {
                String s = new String(Character.toChars(cp));
                regular.encode(s);
                bold.encode(s);
                return true;
            } catch (IOException | IllegalArgumentException e) {
                return false;
            }
        });
    }

    private static float pt(float mm) {
        return mm * POINTS_PER_MM;
    }

    private void closeStream() throws IOException {
        if (stream != null) {
            stream.close();
            stream = null;
        }
    }

    @Override
    public void close() throws IOException {
        closeStream();
    }
}
