package it.polito.dsp.converter;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Transparency;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Classe di utilità che gestisce la logica di conversione delle immagini.
 * Logica recuperata dal Laboratorio 2, inclusa la gestione della trasparenza.
 */
public class ImageConverter {

    /**
     * Converte un array di byte da un formato a un altro.
     *
     * @param originalData I byte del file immagine originale.
     * @param targetFormat Il formato di destinazione (es. "PNG", "JPG", "GIF").
     * @return Un array di byte contenente l'immagine convertita.
     * @throws IOException Se la conversione fallisce (formato non supportato, dati corrotti, ecc.)
     */
    public static byte[] convert(byte[] originalData, String targetFormat) throws IOException {

        // 1. Legge i byte originali in un BufferedImage
        ByteArrayInputStream bais = new ByteArrayInputStream(originalData);
        BufferedImage imageReceived = ImageIO.read(bais);

        if (imageReceived == null) {
            throw new IOException("Impossibile leggere l'immagine dai dati forniti.");
        }

        // 2. Gestisce la trasparenza (logica presa dal Lab 2)
        // Se l'immagine ha pixel trasparenti e stiamo convertendo (es. in JPG),
        // riempiamo lo sfondo di bianco.
        if (imageReceived.getColorModel().getTransparency() != Transparency.OPAQUE) {
            imageReceived = fillTransparentPixels(imageReceived, Color.WHITE);
        }

        // 3. Scrive il BufferedImage nel formato di destinazione in un array di byte
        ByteArrayOutputStream baosImageToSend = new ByteArrayOutputStream();

        // ImageIO.write si aspetta "jpeg" e non "jpg"
        String format = targetFormat.equalsIgnoreCase("JPG") ? "jpeg" : targetFormat;

        boolean success = ImageIO.write(imageReceived, format, baosImageToSend);

        if (!success) {
            throw new IOException("Formato di destinazione non supportato: " + targetFormat);
        }

        // 4. Estrae i byte e li restituisce
        return baosImageToSend.toByteArray();
    }

    /**
     * Metodo helper (dal Lab 2) per riempire i pixel trasparenti di un'immagine
     * con un colore specifico (es. bianco), necessario per convertire
     * formati come PNG in formati come JPEG.
     *
     * @param image Immagine originale (possibilmente con trasparenza)
     * @param fillColor Colore con cui riempire lo sfondo
     * @return Nuova immagine senza trasparenza
     */
    public static BufferedImage fillTransparentPixels(BufferedImage image, Color fillColor) {
        int w = image.getWidth();
        int h = image.getHeight();
        BufferedImage image2 = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image2.createGraphics();
        g.setColor(fillColor);
        g.fillRect(0, 0, w, h);
        g.drawRenderedImage(image, null);
        g.dispose();
        return image2;
    }
}