import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Serveur Mastermind multi-clients (monothread) avec Selector.
 * - Chaque client a sa combinaison, un compteur de tentatives, etc.
 * - Quand un client trouve la bonne combinaison, on lui demande son nom.
 * - On maintient un tableau des meilleurs scores (moyenne des tentatives).
 * - "/SCORE" renvoie le classement.
 */
public class Server {
    private static final int PORT = 1234;

    // Tableau de scores global : Map<NomJoueur, ScoreData>
    // ScoreData stocke totalTentatives, nbPartiesGagnees => on calcule une moyenne
    private static final Map<String, ScoreData> SCOREBOARD = new HashMap<>();

    public static void main(String[] args) {
        try {
            Selector selector = Selector.open();
            ServerSocketChannel ssc = ServerSocketChannel.open();
            ssc.bind(new InetSocketAddress("localhost", PORT));
            ssc.configureBlocking(false);

            // On s'inscrit pour accepter des connexions
            ssc.register(selector, SelectionKey.OP_ACCEPT);

            System.out.println("Serveur Mastermind monothread sur le port " + PORT + " ...");

            while (true) {
                selector.select(); // Bloque jusqu'à événement (connexion, lecture...)

                // Parcourt des clés sélectionnées
                Iterator<SelectionKey> it = selector.selectedKeys().iterator();
                while (it.hasNext()) {
                    SelectionKey key = it.next();
                    it.remove(); // Retrait obligatoire

                    if (key.isAcceptable()) {
                        handleAccept(key);
                    } else if (key.isReadable()) {
                        handleRead(key);
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("Erreur serveur: " + e.getMessage());
        }
    }

    /**
     * Accepte une connexion et initialise le contexte du client (combinaison, compteur,...).
     */
    private static void handleAccept(SelectionKey key) {
        try {
            ServerSocketChannel ssc = (ServerSocketChannel) key.channel();
            SocketChannel sc = ssc.accept(); // peut être null en non-bloquant
            if (sc == null) return;

            sc.configureBlocking(false);

            // On crée un contexte pour ce client
            ClientContext ctx = new ClientContext();
            // On enregistre le channel pour lire
            sc.register(key.selector(), SelectionKey.OP_READ, ctx);

            System.out.println("Nouveau client connecté : " + sc.getRemoteAddress()
                    + " | Combinaison = " + ctx.secretCode);

            // Message de bienvenue
            writeMessage(sc, "Bienvenue sur le serveur Mastermind !\n"
                    + "Envoyez une combinaison (4 lettres dans B,G,O,R,W,Y), ou 'quit',\n"
                    + "ou '/SCORE' pour voir le classement.\n");
        } catch (IOException e) {
            System.err.println("Erreur lors de l'accept: " + e.getMessage());
        }
    }

    /**
     * Lit les données du client, découpe en lignes, et traite chaque requête.
     */
    private static void handleRead(SelectionKey key) {
        SocketChannel sc = (SocketChannel) key.channel();
        ClientContext ctx = (ClientContext) key.attachment();
        ByteBuffer buffer = ctx.readBuffer;

        try {
            int bytesRead = sc.read(buffer);
            if (bytesRead < 0) {
                // Client fermé
                sc.close();
                key.cancel();
                System.out.println("Client déconnecté (fermeture socket).");
                return;
            }

            // Passe en mode lecture
            buffer.flip();
            if (bytesRead > 0) {
                // Décodage en caractères
                CharBuffer charBuf = StandardCharsets.UTF_8.decode(buffer);
                ctx.sb.append(charBuf);
            }
            buffer.clear();

            // Séparer en lignes (\n)
            String data = ctx.sb.toString();
            String[] lines = data.split("\r?\n");
            int nbLines = lines.length;
            StringBuilder newRemaining = new StringBuilder();
            if (!data.endsWith("\n")) {
                // La dernière ligne est incomplète
                nbLines--;
                if (nbLines < 0) nbLines = 0;
                if (lines.length > 0) {
                    newRemaining.append(lines[lines.length - 1]);
                }
            }
            for (int i = 0; i < nbLines; i++) {
                String line = lines[i].trim();
                if (!line.isEmpty()) {
                    processLine(sc, ctx, line);
                }
            }
            // Stocker la partie incomplète
            ctx.sb.setLength(0);
            ctx.sb.append(newRemaining);

        } catch (IOException e) {
            System.err.println("Erreur lecture client: " + e.getMessage());
            try {
                sc.close();
            } catch (IOException ex) { /* Ignoré */ }
            key.cancel();
        }
    }

    /**
     * Traite une ligne complète reçue d'un client.
     * - Si on est en phase "demande du nom", on lit la ligne comme le nom.
     * - Sinon, c'est soit /SCORE, soit 'quit', soit une combinaison.
     */
    private static void processLine(SocketChannel sc, ClientContext ctx, String line) throws IOException {
        // Si on attend le nom du joueur
        if (ctx.waitingForName) {
            ctx.waitingForName = false;
            String playerName = line.trim();
            if (playerName.isEmpty()) {
                writeMessage(sc, "Nom vide, score non enregistré.\n");
            } else {
                // Mise à jour scoreboard
                ScoreData sd = SCOREBOARD.getOrDefault(playerName, new ScoreData());
                sd.totalTentatives += ctx.nbEssais;
                sd.nbPartiesGagnees++;
                SCOREBOARD.put(playerName, sd);

                writeMessage(sc, "Merci " + playerName
                        + "! Ton score est enregistré.\n"
                        + "Tu peux envoyer /SCORE pour voir le classement.\n");
            }
            return;
        }

        // sinon, on est en phase de jeu
        if ("/SCORE".equalsIgnoreCase(line)) {
            sendScoreboard(sc);
            return;
        }

        if ("quit".equalsIgnoreCase(line)) {
            writeMessage(sc, "Déconnexion acceptée. Au revoir !\n");
            sc.close();
            return;
        }

        // Sinon c'est une tentative
        String guess = line.toUpperCase();
        if (!isValidGuess(guess)) {
            writeMessage(sc, "Erreur : Combinaison invalide (4 lettres B,G,O,R,W,Y).\n");
            return;
        }

        // Incrémente le compteur
        ctx.nbEssais++;

        // Compare au code secret
        Code guessCode = new Code(guess);
        int correctPos = ctx.secretCode.numberOfColorsWithCorrectPosition(guessCode);
        int incorrectPos = ctx.secretCode.numberOfColorsWithIncorrectPosition(guessCode);

        // Répond le score + le nombre de tentatives
        String msg = "---> Tentative n°" + ctx.nbEssais
                + ": score = " + correctPos + " " + incorrectPos + "\n";
        writeMessage(sc, msg);

        // Si la combinaison est correcte
        if (correctPos == 4 && incorrectPos == 0) {
            writeMessage(sc, "Bravo ! Vous avez trouvé la bonne combinaison en " + ctx.nbEssais
                    + " tentatives.\nVeuillez indiquer votre nom pour le classement :\n");
            ctx.waitingForName = true; // la prochaine ligne reçue sera le nom
        }
    }

    /**
     * Renvoie le classement actuel au client.
     */
    private static void sendScoreboard(SocketChannel sc) throws IOException {
        if (SCOREBOARD.isEmpty()) {
            writeMessage(sc, "Aucun score enregistré pour l'instant.\n");
            return;
        }
        // Tri par score moyen croissant
        // scoreMoyen = totalTentatives / nbPartiesGagnees
        List<Map.Entry<String, ScoreData>> list = new ArrayList<>(SCOREBOARD.entrySet());
        list.sort((a,b)-> {
            double scoreA = a.getValue().average();
            double scoreB = b.getValue().average();
            return Double.compare(scoreA, scoreB);
        });

        StringBuilder sb = new StringBuilder("===== CLASSEMENT =====\n");
        int rank = 1;
        for (Map.Entry<String, ScoreData> e : list) {
            ScoreData sd = e.getValue();
            sb.append(rank++)
                    .append(") ")
                    .append(e.getKey())
                    .append(" => ")
                    .append(String.format("moy=%.2f (total=%d, parties=%d)",
                            sd.average(), sd.totalTentatives, sd.nbPartiesGagnees))
                    .append("\n");
        }
        sb.append("======================\n");
        writeMessage(sc, sb.toString());
    }

    /**
     * Vérifie si la combinaison est 4 lettres dans B,G,O,R,W,Y.
     */
    private static boolean isValidGuess(String guess) {
        if (guess.length() != 4) return false;
        String valid = "BGORWY";
        for (char c : guess.toCharArray()) {
            if (valid.indexOf(c) == -1) return false;
        }
        return true;
    }

    /**
     * Envoi simplifié d'une chaîne à un client (SocketChannel).
     */
    private static void writeMessage(SocketChannel sc, String msg) throws IOException {
        sc.write(ByteBuffer.wrap(msg.getBytes(StandardCharsets.UTF_8)));
    }

    /**
     * Stocke l'état (contexte) propre à chaque client.
     */
    private static class ClientContext {
        // Code secret
        Code secretCode;
        // Nombre d'essais
        int nbEssais;
        // Buffer brut pour lecture
        ByteBuffer readBuffer;
        // Accumulation de caractères pour découper en lignes
        StringBuilder sb;
        // True si on attend le nom du joueur
        boolean waitingForName;

        ClientContext() {
            secretCode = new Code(new Random());
            nbEssais = 0;
            readBuffer = ByteBuffer.allocate(1024);
            sb = new StringBuilder();
            waitingForName = false;
        }
    }

    /**
     * Stocke l'info de score global d'un joueur (nombre de tentatives total, parties gagnées).
     */
    private static class ScoreData {
        long totalTentatives;
        long nbPartiesGagnees;

        double average() {
            if (nbPartiesGagnees == 0) return 0.0;
            return (double) totalTentatives / nbPartiesGagnees;
        }
    }
}

