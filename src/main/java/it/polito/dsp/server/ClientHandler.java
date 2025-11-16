package it.polito.dsp.server;

import it.polito.dsp.converter.ImageConverter; // Importiamo la nostra classe di conversione

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/**
 * Gestisce la logica di comunicazione per un singolo client connesso.
 */
public class ClientHandler implements Runnable {

    // Lista dei formati supportati, come da specifica [cite: 31, 139]
    private static final List<String> SUPPORTED_TYPES = Arrays.asList("PNG", "JPG", "GIF");

    // Timeout in millisecondi. Se il client non invia dati per 10 secondi,
    // chiudiamo la connessione per liberare la risorsa (come da suggerimento ).
    private static final int SOCKET_TIMEOUT_MS = 10000;

    private final Socket clientSocket;

    public ClientHandler(Socket socket) {
        this.clientSocket = socket;
    }

    @Override
    public void run() {
        System.out.println("Handler avviato per il client: " + clientSocket.getRemoteSocketAddress());

        // Usiamo un try-with-resources *anche* sul clientSocket.
        // Questo assicura che il socket venga chiuso in ogni caso (successo, errore, o timeout)
        // non appena usciamo dal blocco try.
        try (Socket s = this.clientSocket; // Il socket verrà chiuso automaticamente
             // DataInputStream e DataOutputStream ci aiutano a leggere/scrivere
             // tipi primitivi Java (come int) e array di byte.
             DataInputStream dis = new DataInputStream(s.getInputStream());
             DataOutputStream dos = new DataOutputStream(s.getOutputStream())) {

            // Impostiamo il timeout di lettura
            s.setSoTimeout(SOCKET_TIMEOUT_MS);

            // --- FASE 1: LETTURA RICHIESTA CLIENT ---
            // Il protocollo dice: 3 byte TIPO_ORIGINE, 3 byte TIPO_DESTINAZIONE [cite: 60, 61, 149, 151]

            byte[] originalTypeBytes = new byte[3];
            dis.readFully(originalTypeBytes);
            String originalType = new String(originalTypeBytes, StandardCharsets.US_ASCII);

            byte[] targetTypeBytes = new byte[3];
            dis.readFully(targetTypeBytes);
            String targetType = new String(targetTypeBytes, StandardCharsets.US_ASCII);

            // Validazione della richiesta
            if (!SUPPORTED_TYPES.contains(originalType) || !SUPPORTED_TYPES.contains(targetType)) {
                String error = "Tipi non supportati: " + originalType + " -> " + targetType;
                sendErrorResponse(dos, '1', error); // '1' = wrong request [cite: 94, 173]
                return; // Termina l'handler
            }

            // Il protocollo dice: 4 byte (int) LUNGHEZZA FILE [cite: 62, 153]
            int fileLength = dis.readInt();

            // Mettiamo un limite di sicurezza (es. 50MB) per evitare che un
            // client malevolo ci faccia allocare troppa memoria
            if(fileLength > 50 * 1024 * 1024) { // 50 MB
                sendErrorResponse(dos, '1', "File troppo grande.");
                return;
            }
            if (fileLength < 0) { // Lunghezza non valida
                sendErrorResponse(dos, '1', "Lunghezza file non valida.");
                return;
            }

            // Il protocollo dice: LUNGHEZZA FILE byte di DATI FILE
            byte[] fileData = new byte[fileLength];
            dis.readFully(fileData); // Legge *esattamente* fileLength byte

            System.out.println("Ricevuta richiesta da " + s.getRemoteSocketAddress() +
                    ": Converti " + fileLength + " bytes da " + originalType + " a " + targetType);

            // --- FASE 2: CONVERSIONE IMMAGINE ---
            byte[] convertedData = ImageConverter.convert(fileData, targetType);

            // --- FASE 3: INVIO RISPOSTA DI SUCCESSO ---
            // Il protocollo dice: 1 byte '0', 4 byte LUNGHEZZA, DATI CONVERTITI

            dos.writeByte('0'); // '0' = Successo
            dos.writeInt(convertedData.length); // Lunghezza file convertito
            dos.write(convertedData); // Dati file convertito
            dos.flush(); // Assicura che i dati siano inviati subito

            System.out.println("Inviata risposta di successo (" + convertedData.length + " bytes) a " + s.getRemoteSocketAddress());

        } catch (SocketTimeoutException e) {
            // Errore: il client è stato "muto" per troppo tempo
            System.err.println("Timeout per il client: " + clientSocket.getRemoteSocketAddress() + ". " + e.getMessage());
            // Non possiamo inviare una risposta d'errore perché il client è probabilmente morto
            // Il try-with-resources chiuderà il socket.

        } catch (IOException e) {
            // Errore: il client ha chiuso la connessione all'improvviso,
            // o i dati non sono un'immagine valida (ImageConverter ha lanciato IOException)
            // o c'è un errore di rete.
            System.err.println("Errore di I/O o conversione per il client: " + clientSocket.getRemoteSocketAddress() + ". " + e.getMessage());

            // Tentiamo di inviare una risposta d'errore, se il socket è ancora aperto
            if (!clientSocket.isClosed()) {
                try {
                    // '2' = Errore interno del server [cite: 94, 173]
                    sendErrorResponse(new DataOutputStream(clientSocket.getOutputStream()), '2', "Errore interno: " + e.getMessage());
                } catch (IOException ex) {
                    System.err.println("Impossibile inviare risposta d'errore al client: " + ex.getMessage());
                }
            }

        } catch (Exception e) {
            // Altri errori (es. OutOfMemoryError se il file è GIGANTESCO)
            System.err.println("Errore non gestito per il client: " + clientSocket.getRemoteSocketAddress() + ". " + e.getMessage());
            if (!clientSocket.isClosed()) {
                try {
                    sendErrorResponse(new DataOutputStream(clientSocket.getOutputStream()), '2', "Errore server non previsto: " + e.getMessage());
                } catch (IOException ex) {
                    System.err.println("Impossibile inviare risposta d'errore al client: " + ex.getMessage());
                }
            }
        }

        System.out.println("Handler ha terminato per il client: " + clientSocket.getRemoteSocketAddress());
    }

    /**
     * Metodo di utilità per inviare una risposta d'errore standardizzata al client.
     * Protocollo errore: 1 byte (CODICE), 4 byte (LUNGHEZZA), DATI (stringa errore)
     *
     * @param dos Lo stream di output del client
     * @param errorCode Il codice d'errore ('1' o '2')
     * @param errorMessage Il messaggio di testo da inviare
     * @throws IOException Se c'è un errore durante la scrittura sul socket
     */
    private void sendErrorResponse(DataOutputStream dos, char errorCode, String errorMessage) throws IOException {
        byte[] errorBytes = errorMessage.getBytes(StandardCharsets.US_ASCII);

        dos.writeByte(errorCode);       // 1 byte: Codice errore [cite: 94, 173]
        dos.writeInt(errorBytes.length); // 4 byte: Lunghezza messaggio [cite: 95, 174]
        dos.write(errorBytes);          // Dati: Messaggio [cite: 96, 175]
        dos.flush();
    }
}