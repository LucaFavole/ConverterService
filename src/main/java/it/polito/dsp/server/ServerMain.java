package it.polito.dsp.server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Classe principale per il ConverterService.
 * Questo server è concorrente e ascolta sulla porta 2001.
 * Utilizza un ExecutorService per gestire ogni client in un thread separato.
 */
public class ServerMain {

    // Porta TCP su cui il server si mette in ascolto
    private static final int PORT = 2001;

    public static void main(String[] args) {

        // Creiamo un pool di thread.
        // "newCachedThreadPool" crea thread al bisogno e li riutilizza.
        // È l'ideale per gestire molte connessioni client brevi.
        // Come suggerito dalle specifiche del lab
        ExecutorService executor = Executors.newCachedThreadPool();

        // Usiamo un try-with-resources per creare il ServerSocket.
        // In questo modo, siamo sicuri che il socket venga chiuso automaticamente
        // anche in caso di errore (es. se la porta 2001 è già occupata).
        try (ServerSocket serverSocket = new ServerSocket(PORT)) {

            System.out.println("Server 'ConverterService' avviato e in ascolto sulla porta " + PORT);

            // Ciclo infinito per accettare connessioni
            while (true) {
                System.out.println("In attesa di una nuova connessione client...");

                // Il metodo accept() è bloccante: aspetta finché un client
                // non si connette. Quando succede, restituisce un Socket
                // che rappresenta la connessione con *quel* client.
                Socket clientSocket = serverSocket.accept();

                System.out.println("Client connesso da: " + clientSocket.getRemoteSocketAddress());

                // Per gestire il client in modo concorrente, non lavoriamo
                // direttamente su questo thread. Affidiamo il 'clientSocket'
                // a un nuovo task (un 'ClientHandler') e lo sottomettiamo
                // al nostro pool di thread (l'Executor).
                // In questo modo, il ciclo 'while' può tornare subito
                // a mettersi in attesa di *altri* client.
                // Il server deve gestire ogni richiesta con un thread diverso [cite: 13]
                executor.submit(new ClientHandler(clientSocket));
            }

        } catch (IOException e) {
            // Questo blocco viene eseguito se c'è un errore grave,
            // ad esempio se non riusciamo ad aprire la porta 2001.
            System.err.println("Errore durante l'avvio del server o nell'accettare connessioni: " + e.getMessage());
            // In un server reale, qui potresti voler terminare il programma
            // o tentare di riavviare il server.
        }
    }
}