import java.io.*;
import java.net.Socket;
import java.util.Random;

public class AutoClient {
    // Adresse et port du serveur
    private static final String HOST = "localhost";
    private static final int PORT = 1234;

    // Couleurs autorisées dans les combos Mastermind
    private static final char[] COLORS = {'B','G','O','R','W','Y'};
    private static final Random RNG = new Random();

    public static void main(String[] args) {
        try (
                Socket socket = new Socket(HOST, PORT);
                BufferedReader in = new BufferedReader(
                        new InputStreamReader(socket.getInputStream()));
                PrintWriter out = new PrintWriter(socket.getOutputStream(), true)
        ) {
            System.out.println("[AutoClient] Connecté au serveur " + HOST + ":" + PORT);

            // Lire et afficher tous les messages initiaux du serveur
            readAllAvailable(in);

            // Boucle principale de jeu : on envoie des combos jusqu'à ce qu'on gagne
            // ou que le serveur ferme la connexion
            boolean finished = false;
            while (!finished) {
                // 1) Génère une combinaison aléatoire
                String combo = randomCombo();
                System.out.println("[AutoClient] Joue : " + combo);
                // 2) Envoie la combinaison
                out.println(combo);

                // 3) Lit les réponses du serveur (score, erreurs, message de victoire, etc.)
                //    en attendant au moins une ligne.
                //    On sort de la boucle si le serveur nous coupe ou si on a gagné.
                finished = !readAndProcessServerLines(in, out);
            }

            System.out.println("[AutoClient] Fin du client automatique.");

        } catch (IOException e) {
            System.err.println("[AutoClient] Erreur I/O : " + e.getMessage());
        }
    }

    /**
     * Génère une combinaison Mastermind de 4 lettres choisies aléatoirement
     * parmi {B,G,O,R,W,Y}.
     */
    private static String randomCombo() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            char c = COLORS[RNG.nextInt(COLORS.length)];
            sb.append(c);
        }
        return sb.toString();
    }

    /**
     * Lit toutes les lignes déjà disponibles au démarrage (message de bienvenue, etc.)
     * sans s'arrêter (méthode non-bloquante).
     */
    private static void readAllAvailable(BufferedReader in) throws IOException {
        while (in.ready()) {
            String line = in.readLine();
            if (line == null) {
                break;
            }
            System.out.println("Serveur> " + line);
        }
    }

    /**
     * Lit et traite les lignes du serveur :
     * - Si le serveur demande le nom du joueur, on envoie "AutoBot".
     * - Si on voit un message de fermeture ou que le serveur coupe le flux, on renvoie false.
     * - Sinon, on renvoie true pour continuer.
     *
     * On s'arrête quand il n'y a plus de ligne disponible (mode bloquant sur la première).
     */
    private static boolean readAndProcessServerLines(BufferedReader in, PrintWriter out) throws IOException {
        boolean keepPlaying = true;

        // On veut au moins une ligne (bloquant)
        // S'il n'y a plus de ligne => serveur fermé => on arrête
        String line = in.readLine();
        if (line == null) {
            // Serveur coupé
            return false;
        }
        System.out.println("Serveur> " + line);
        keepPlaying = interpretLine(line, out);

        // Ensuite, on lit tant qu'il y a quelque chose de prêt sans re-bloquer
        while (in.ready()) {
            line = in.readLine();
            if (line == null) {
                return false;
            }
            System.out.println("Serveur> " + line);
            boolean r = interpretLine(line, out);
            keepPlaying = keepPlaying && r;
        }

        return keepPlaying;
    }

    /**
     * Analyse une ligne reçue du serveur et détermine si on continue ou non.
     * - Si le serveur demande un nom ("Veuillez indiquer votre nom"),
     *   on envoie "AutoBot".
     * - Si le message contient "Félicitations" ou "Bravo", on suppose qu'on a gagné,
     *   donc on attend la demande du nom, puis on continue (mais vous pouvez décider de stopper).
     * - Si on voit un message style "Déconnexion", on arrête.
     */
    private static boolean interpretLine(String line, PrintWriter out) {
        line = line.toLowerCase();

        if (line.contains("veuillez indiquer votre nom")
                || line.contains("nom pour le classement")) {
            // Le serveur veut qu'on envoie notre nom
            out.println("AutoBot");
            System.out.println("[AutoClient] => Envoi du nom 'AutoBot'");
            return true;
        }

        if (line.contains("déconnexion") || line.contains("au revoir")) {
            // Serveur indique qu'il ferme la connexion
            return false;
        }

        // Si on voit "Félicitations" ou "Bravo", c'est qu'on a trouvé la bonne combo.
        // Le serveur ne ferme pas forcément la connexion, il attend qu'on envoie le nom.
        // On continue => return true
        // (mais vous pouvez décider de stopper si vous ne voulez pas enchaîner d'autres parties).
        if (line.contains("félicitations") || line.contains("bravo")) {
            // On a gagné !
            // On continue : on attend la demande du nom, etc.
            return true;
        }

        // Pas de raison d'arrêter
        return true;
    }
}
