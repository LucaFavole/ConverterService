package it.polito.dsp.client;

import java.io.*;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Classe principale per il ConversionRequest client.
 * Questo client si connette al ConverterService, invia un'immagine
 * e riceve la versione convertita.
 */
public class ClientMain {

    // Indirizzo e porta del server.
    // "localhost" (o 127.0.0.1) significa che il server
    // sta girando sulla *stessa* macchina del client.
    private static final String SERVER_HOST = "localhost";
    private static final int SERVER_PORT = 2001; // Deve corrispondere a quella del server [cite: 28, 138]

    // Timeout per la connessione e per la lettura dei dati
    private static final int TIMEOUT_MS = 10000; // 10 secondi

    public static void main(String[] args) {

        // --- FASE 1: VALIDAZIONE ARGOMENTI ---

        // Il client riceve tre parametri da riga di comando [cite: 40, 142]
        if (args.length != 3) {
            System.err.println("Errore: Servono esattamente 3 argomenti.");
            System.err.println("Uso: java ClientMain <tipo_orig> <tipo_dest> <percorso_file>");
            System.err.println("Esempio: java ClientMain PNG JPG \"immagini/mio-test.png\"");
            return; // Termina il programma
        }

        String originalType = args[0].toUpperCase(); // es. "PNG"
        String targetType = args[1].toUpperCase();   // es. "JPG"
        String filePath = args[2];                   // es. "immagini/test.png"

        // Controllo base sulla lunghezza dei tipi
        if (originalType.length() != 3 || targetType.length() != 3) {
            System.err.println("Errore: I tipi media devono essere di 3 caratteri (es. PNG, JPG, GIF).");
            return;
        }

        // --- FASE 2: LETTURA FILE IMMAGINE ---

        Path path = Paths.get(filePath);
        byte[] fileData;
        try {
            // Verifichiamo che il file esista e sia leggibile
            if (!Files.exists(path) || !Files.isReadable(path)) {
                System.err.println("Errore: Il file non esiste o non può essere letto: " + filePath);
                return;
            }
            // Leggiamo l'intero file in un array di byte
            fileData = Files.readAllBytes(path);
        } catch (IOException e) {
            System.err.println("Errore durante la lettura del file: " + e.getMessage());
            return;
        }

        System.out.println("File " + filePath + " letto (" + fileData.length + " bytes).");
        System.out.println("Tentativo di connessione a " + SERVER_HOST + ":" + SERVER_PORT + "...");

        // --- FASE 3: COMUNICAZIONE CON IL SERVER ---

        // Stabiliamo una connessione TCP con il Converter service
        // Usiamo un try-with-resources per chiudere automaticamente
        // socket e stream alla fine.
        try (Socket socket = new Socket(SERVER_HOST, SERVER_PORT);
             DataOutputStream dos = new DataOutputStream(socket.getOutputStream());
             DataInputStream dis = new DataInputStream(socket.getInputStream())) {

            // Impostiamo il timeout [cite: 108, 188]
            socket.setSoTimeout(TIMEOUT_MS);

            System.out.println("Connessione stabilita. Invio richiesta di conversione...");

            // --- INVIO RICHIESTA (Client -> Server) ---
            // Seguiamo il protocollo alla lettera

            // 1. Tre ASCII char per tipo originale [cite: 60, 149]
            dos.write(originalType.getBytes(StandardCharsets.US_ASCII));

            // 2. Tre ASCII char per tipo destinazione [cite: 61, 151]
            dos.write(targetType.getBytes(StandardCharsets.US_ASCII));

            // 3. Un intero 4-byte (network byte order) per la lunghezza [cite: 62, 153]
            dos.writeInt(fileData.length);

            // 4. I byte del file [cite: 63, 154]
            dos.write(fileData);

            // Fondamentale: assicuriamo che i dati siano inviati subito
            dos.flush();

            System.out.println("Richiesta inviata. Attesa risposta dal server...");

            // --- RICEZIONE RISPOSTA (Server -> Client) ---

            // 1. Leggiamo il codice di stato (1 byte) [cite: 161, 173]
            byte statusCode = dis.readByte();

            if (statusCode == '0') {
                // --- Caso SUCCESSO --- [cite: 78]
                System.out.println("Risposta server: Successo ('0')");

                // 2. Leggiamo la lunghezza del file convertito (4 byte int) [cite: 79, 162]
                int convertedLength = dis.readInt();
                System.out.println("Dimensione file convertito: " + convertedLength + " bytes.");

                // 3. Leggiamo i dati del file convertito [cite: 80, 163]
                byte[] convertedData = new byte[convertedLength];
                dis.readFully(convertedData); // Legge esattamente 'convertedLength' byte

                // 4. Salviamo il file [cite: 165]
                String outputFileName = getOutputFileName(filePath, targetType);
                Files.write(Paths.get(outputFileName), convertedData);

                System.out.println("Conversione completata!");
                System.out.println("File convertito salvato come: " + outputFileName);

            } else {
                // --- Caso ERRORE --- [cite: 94]
                System.err.println("Risposta server: Errore (codice '" + (char) statusCode + "')");

                // 2. Leggiamo la lunghezza del messaggio d'errore (4 byte int) [cite: 95, 174]
                int errorLength = dis.readInt();

                // 3. Leggiamo il messaggio d'errore [cite: 96, 175]
                byte[] errorData = new byte[errorLength];
                dis.readFully(errorData);
                String errorMessage = new String(errorData, StandardCharsets.US_ASCII);

                System.err.println("Dettagli errore: " + errorMessage);
            }

        } catch (UnknownHostException e) {
            System.err.println("Errore: Host non trovato. " + SERVER_HOST);
            System.err.println("Verifica che il server sia in esecuzione.");
        } catch (SocketTimeoutException e) {
            System.err.println("Errore: Timeout! Il server non ha risposto in tempo (" + TIMEOUT_MS + "ms).");
        } catch (IOException e) {
            System.err.println("Errore di I/O durante la comunicazione con il server: " + e.getMessage());
            System.err.println("Possibile causa: Il server è spento o ha chiuso la connessione.");
        }
    }

    /**
     * Metodo di utilità per generare un nome file di output.
     * Es: "immagini/test.png" + "JPG" -> "immagini/test_converted.jpg"
     */
    private static String getOutputFileName(String originalPath, String targetType) {
        String baseName = originalPath;
        // Rimuove la vecchia estensione
        int dotIndex = originalPath.lastIndexOf('.');
        if (dotIndex > 0) {
            baseName = originalPath.substring(0, dotIndex);
        }
        // Aggiunge la nuova estensione
        return baseName + "_converted." + targetType.toLowerCase();
    }
}