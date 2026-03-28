import java.io.IOException;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Random;

public class IdleClient {
    public static final String HOST = "localhost";
    public static final int PORT = 1234;

    public static void main(String[] args) {
        try {
            // Se connecte au serveur
            Socket socket = new Socket(HOST, PORT);
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);

            // Génère une combinaison aléatoire
            Code randomCode = new Code(new Random());

            // Envoie la combinaison au serveur
            out.println(randomCode.toString());
            System.out.println("[IdleClient] Connecté au serveur, code envoyé : " + randomCode);

            // Boucle infinie : on ne ferme pas, on ne lit pas la réponse,
            // on garde la connexion ouverte
            while (true) {
                Thread.sleep(10_000);
            }

        } catch (IOException e) {
            System.err.println("[IdleClient] Erreur I/O : " + e.getMessage());
        } catch (InterruptedException e) {
            // si on vous stoppe, vous sortez
            Thread.currentThread().interrupt();
        }
    }
}
