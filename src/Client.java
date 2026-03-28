import java.io.*;
import java.net.Socket;

public class Client {
    public static void main(String[] args) {
        Socket socket = null;
        PrintWriter out = null;
        BufferedReader in = null;
        BufferedReader consoleIn = null;

        try {
            // Connexion au serveur sur localhost, port 1234
            socket = new Socket("localhost", 1234);
            System.out.println("Connecté au serveur.");

            // Flux pour envoyer et recevoir des données
            out = new PrintWriter(socket.getOutputStream(), true);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            consoleIn = new BufferedReader(new InputStreamReader(System.in));

            String response = "";
            String response_valide = "---> Le score de ta combinaison est : 4 0";

            // Boucle principale
            do {
                System.out.print("Entrez une chaîne de caractères (4 lettres parmi B, G, O, R, W, Y) : ");
                String message = consoleIn.readLine();

                // Envoi de la combinaison au serveur
                out.println(message);
                System.out.println("Message envoyé au serveur.");

                // Si l'utilisateur entre "quit", quitter la boucle
                if ("quit".equals(message)) {
                    System.out.println("Déconnexion demandée par l'utilisateur.");
                    break;
                }

                // Réception et affichage de la réponse du serveur
                try {
                    response = in.readLine();
                    if (response == null) {
                        System.out.println("Le serveur s'est déconnecté de manière inattendue pendant le jeu.");
                        break;
                    }
                    System.out.println(response);
                } catch (IOException e) {
                    System.out.println("Le serveur s'est déconnecté brusquement : " + e.getMessage());
                    break;
                }

            } while (!response_valide.equals(response)); // Continuer tant que le score n'est pas 4 0

            // Si la bonne combinaison a été trouvée, lire le message final du serveur
            if (response_valide.equals(response)) {
                try {
                    String finalMessage = in.readLine(); // Lire le message de félicitations
                    if (finalMessage != null) {
                        System.out.println(finalMessage); // Afficher le message
                    } else {
                        System.out.println("Le serveur s'est déconnecté avant d'envoyer le message final.");
                    }
                } catch (IOException e) {
                    System.out.println("Erreur : Le serveur s'est déconnecté soudainement après la victoire. (" + e.getMessage() + ")");
                }
            }

        } catch (IOException e) {
            System.err.println("Erreur de connexion au serveur ou lors de l'exécution : " + e.getMessage());
        } finally {
            // Fermeture des ressources dans un bloc finally
            try {
                if (socket != null) socket.close();
                if (out != null) out.close();
                if (in != null) in.close();
                if (consoleIn != null) consoleIn.close();
            } catch (IOException e) {
                System.err.println("Erreur lors de la fermeture des ressources : " + e.getMessage());
            }
            System.out.println("Programme terminé.");
        }
    }
}