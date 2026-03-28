import java.io.IOException;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Random;

public class Stress1 {
    public static final String HOST = "localhost";
    public static final int PORT = 1234;

    public static void main(String[] args) {
        // Vérifie qu'on a au moins un argument : le nombre de clients
        if (args.length < 1) {
            System.err.println("Usage: java Stress1 <n>");
            System.exit(1);
        }

        int n = Integer.parseInt(args[0]);
        System.out.println("[Stress1] Lancement de " + n + " clients IdleClient...");

        // On lance n threads, chacun se comporte comme un IdleClient
        for (int i = 0; i < n; i++) {
            Thread t = new Thread(() -> {
                try {
                    // Connexion au serveur
                    Socket socket = new Socket(HOST, PORT);
                    PrintWriter out = new PrintWriter(socket.getOutputStream(), true);

                    // Génération et envoi du code
                    Code randomCode = new Code(new Random());
                    out.println(randomCode.toString());

                    // Log côté console
                    System.out.println("[Stress1] Client "
                            + Thread.currentThread().getName()
                            + " connecté, code envoyé : " + randomCode);

                    // Rester inactif pour garder la connexion ouverte
                    while (true) {
                        Thread.sleep(10_000);
                    }
                } catch (IOException e) {
                    System.err.println("[Stress1] Erreur I/O (client) : " + e.getMessage());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }, "IdleClient-" + i);

            t.start();
        }

        // Le thread principal se contente de dormir ou de terminer
        // (dans ce cas, seuls les threads clients continueront).
        // On peut laisser le programme en vie pour superviser les threads
        System.out.println("[Stress1] Tous les clients sont lancés. Le main se termine, "
                + "mais les threads continuent...");
    }
}
