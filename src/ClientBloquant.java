import java.io.*;
import java.net.Socket;

public class ClientBloquant {
    public static void main(String[] args) {
        final String HOST = "localhost";
        final int PORT = 1234;

        try (
                Socket socket = new Socket(HOST, PORT);
                BufferedReader in = new BufferedReader(
                        new InputStreamReader(socket.getInputStream()));
                PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
                BufferedReader consoleIn = new BufferedReader(
                        new InputStreamReader(System.in))
        ) {
            System.out.println("Connecté au serveur " + HOST + ":" + PORT);

            // 1) Lire tout ce que le serveur aurait envoyé au démarrage
            readAllServerLines(in);

            // 2) Boucle de jeu
            while (true) {
                // Saisie utilisateur
                System.out.print("Entrez une combinaison (4 lettres B,G,O,R,W,Y) ou 'quit': ");
                String userInput = consoleIn.readLine();
                if (userInput == null) {
                    System.out.println("Fin de saisie (Ctrl+D). On quitte le client.");
                    break;
                }
                userInput = userInput.trim();
                if (userInput.isEmpty()) {
                    continue;
                }

                // Envoi au serveur
                out.println(userInput);

                // Lire toutes les réponses du serveur
                // jusqu'à ce qu'il n'en reste plus immédiatement disponible
                if (!readAllServerLines(in)) {
                    // Si le serveur a fermé la connexion, on arrête
                    System.out.println("Le serveur a fermé la connexion.");
                    break;
                }

                if ("quit".equalsIgnoreCase(userInput)) {
                    System.out.println("Commande 'quit' envoyée. Fermeture côté client.");
                    break;
                }
            }

        } catch (IOException e) {
            System.err.println("Erreur de connexion ou I/O côté client : " + e.getMessage());
        }
    }

    /**
     * readAllServerLines lit toutes les lignes envoyées par le serveur
     * tant qu'il y en a, sans blocage illimité :
     * - On fait un readLine() bloquant
     *   mais on s'arrête si 'in.ready()' devient faux.
     * - On vérifie si readLine() renvoie null => déconnexion du serveur.
     *
     * Retourne 'true' si on peut encore continuer (serveur pas fermé),
     * ou 'false' si le serveur a fermé la connexion.
     */
    private static boolean readAllServerLines(BufferedReader in) throws IOException {
        while (true) {
            if (!in.ready()) {
            }
            String line = in.readLine(); // bloquant
            if (line == null) {
                // Serveur fermé
                return false;
            }
            System.out.println("Serveur> " + line);
            if (!in.ready()) {
                break;
            }
        }
        return true;
    }
}
