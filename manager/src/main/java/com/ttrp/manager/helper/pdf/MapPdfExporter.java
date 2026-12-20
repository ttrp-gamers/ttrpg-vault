package com.ttrp.manager.helper.pdf;

import com.ttrp.manager.entity.map.Map;
import com.ttrp.manager.entity.map.MapObject;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Component
public class MapPdfExporter {

    private static final int SCALE = 2; // 2 = sharper PDF, 1 = smaller file

    @Value("${app.storage.location:./storage}")
    private String storageLocation;

    public byte[] export(Map map) {
        int cell = map.getGridSize() * SCALE;
        int width = map.getColumns() * cell;
        int height = map.getRows() * cell;

        // 1) draw the whole map onto one picture
        BufferedImage canvas = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = canvas.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            g.setColor(new Color(0xF0F0F0));
            g.fillRect(0, 0, width, height);

            BufferedImage background = readImage(map.getBackgroundPath());
            if (background != null) {
                g.drawImage(background, 0, 0, width, height, null);
            }

            // grid (delete these 4 lines if you want a PDF without grid)
            g.setColor(new Color(0, 0, 0, 102));
            g.setStroke(new BasicStroke(SCALE));
            for (int c = 0; c <= map.getColumns(); c++) g.drawLine(c * cell, 0, c * cell, height);
            for (int r = 0; r <= map.getRows(); r++) g.drawLine(0, r * cell, width, r * cell);

            // objects, lowest zIndex first so higher ones are drawn on top
            List<MapObject> objects = new ArrayList<>(map.getObjects());
            objects.sort(Comparator.comparing(MapObject::getZIndex));
            for (MapObject o : objects) {
                BufferedImage img = readImage(o.getAsset().getAssetPath());
                if (img == null) continue;

                int x = o.getGridX() * cell;
                int y = o.getGridY() * cell;
                int w = o.getWidthInCells() * cell;
                int h = o.getHeightInCells() * cell;

                AffineTransform before = g.getTransform();
                g.rotate(Math.toRadians(o.getRotation()), x + w / 2.0, y + h / 2.0);
                g.drawImage(img, x, y, w, h, null);
                g.setTransform(before);
            }
        } finally {
            g.dispose();
        }

        // 2) put the picture on one PDF page
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(new PDRectangle(width, height));
            doc.addPage(page);
            PDImageXObject pdfImage = JPEGFactory.createFromImage(doc, canvas, 0.9f);
            try (PDPageContentStream content = new PDPageContentStream(doc, page)) {
                content.drawImage(pdfImage, 0, 0, width, height);
            }
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to create the PDF.", e);
        }
    }

    // "/files/objects/table1.png" -> <storage>/objects/table1.png (null if missing or unreadable)
    private BufferedImage readImage(String webPath) {
        if (webPath == null || !webPath.startsWith("/files/")) return null;
        Path root = Paths.get(storageLocation).toAbsolutePath().normalize();
        Path file = root.resolve(webPath.substring("/files/".length())).normalize();
        if (!file.startsWith(root) || !Files.isRegularFile(file)) return null; // blocks "../"
        try {
            return ImageIO.read(file.toFile());
        } catch (IOException e) {
            return null;
        }
    }
}