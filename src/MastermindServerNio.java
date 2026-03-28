import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.channels.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Random;
import java.util.Set;

public class MastermindServerNio {
    // Port d'écoute par défaut
    public static final int PORT = 1234;

    public static void main(String[] args) {
        try {
            // Ouvrir un Selector (attente sur plusieurs canaux en non-bloquant)
            Selector selector = Selector.open();
            System.out.println("[INFO] Selector ouvert.");

            // Créer un ServerSocketChannel (pour accepter des connexions)
            ServerSocketChannel ssc = ServerSocketChannel.open();
            System.out.println("[INFO] ServerSocketChannel créé.");

            // Lier au port et passer en non-bloquant
            ssc.bind(new InetSocketAddress("localhost", PORT));
            System.out.println("[INFO] Serveur lié sur le port " + PORT);
            ssc.configureBlocking(false);

            // Enregistrer (register) le channel auprès du Selector pour ACCEPT
            ssc.register(selector, SelectionKey.OP_ACCEPT);
            System.out.println("[INFO] Serveur Mastermind NIO monothread démarré.");

            // Boucle principale : select() puis traiter les événements (accept/read)
            while (true) {
                // Bloque jusqu'à qu'un canal soit "prêt"
                int nbReady = selector.select();
                // nbReady = nombre de canaux prêts (pas forcément utile ici)
                if (nbReady == 0) {
                    continue;
                }

                // Parcours des clés sélectionnées
                Set<SelectionKey> selectedKeys = selector.selectedKeys();
                Iterator<SelectionKey> it = selectedKeys.iterator();

                while (it.hasNext()) {
                    SelectionKey key = it.next();
                    // On retire toujours la clé du set pour éviter de la traiter plusieurs fois
                    it.remove();

                    // Si on a une demande de connexion entrante
                    if (key.isAcceptable()) {
                        handleAccept(key);
                    }
                    // Si on a des données à lire
                    else if (key.isReadable()) {
                        handleRead(key);
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("[ERREUR] Problème dans main : " + e.getMessage());
        }
    }

    /**
     * handleAccept : Accepte une nouvelle connexion et l'enregistre en OP_READ.
     */
    private static void handleAccept(SelectionKey key) {
        try {
            ServerSocketChannel ssc = (ServerSocketChannel) key.channel();
            // accept() en non-bloquant peut renvoyer null si pas de connexion dispo
            SocketChannel sc = ssc.accept();
            if (sc == null) {
                return;
            }

            sc.configureBlocking(false);

            // Préparer l'état pour ce client (code secret, buffers, etc.)
            ClientContext ctx = new ClientContext();

            // Enregistrer le nouveau canal pour la lecture
            sc.register(key.selector(), SelectionKey.OP_READ, ctx);

            System.out.println("[CONNEXION] Nouveau client : "
                    + sc.getRemoteAddress()
                    + " | Code secret = " + ctx.secretCode);

            // Envoyer un message de bienvenue
            writeMessage(sc,
                    "Bienvenue sur le serveur Mastermind !\n"
                            + "Entrez une tentative (4 lettres dans B,G,O,R,W,Y) ou quit.\n");

        } catch (IOException e) {
            System.err.println("[ERREUR] handleAccept : " + e.getMessage());
        }
    }

    /**
     * handleRead : lit les données du client, sépare en lignes, et traite chacune.
     */
    private static void handleRead(SelectionKey key) {
        SocketChannel sc = (SocketChannel) key.channel();
        ClientContext ctx = (ClientContext) key.attachment();

        // Buffer brut pour lecture
        ByteBuffer buffer = ctx.readBuffer;

        try {
            int bytesRead = sc.read(buffer);

            // Si bytesRead < 0 => le client a fermé la connexion
            if (bytesRead == -1) {
                System.out.println("[INFO] Client déconnecté : " + sc.getRemoteAddress());
                sc.close();
                key.cancel();
                return;
            }

            if (bytesRead > 0) {
                System.out.println("[LECTURE] Reçus " + bytesRead + " octets du client.");
            }

            // On passe le buffer en mode lecture
            buffer.flip();

            // Décoder en UTF-8 et accumuler dans le StringBuilder
            Charset utf8 = StandardCharsets.UTF_8;
            CharBuffer charBuf = utf8.decode(buffer);
            ctx.sb.append(charBuf);

            // Remettre le buffer en mode écriture
            buffer.clear();

            // Traiter les lignes complètes
            String restant = processLines(sc, ctx);

            // On met de côté ce qui n'a pas été traité (ligne incomplète)
            ctx.sb.setLength(0);
            ctx.sb.append(restant);

        } catch (IOException e) {
            System.err.println("[ERREUR] Lecture client : " + e.getMessage());
            // Fermeture de la connexion côté serveur
            try {
                sc.close();
            } catch (IOException ex) {
                System.err.println("[ERREUR] Fermeture socket : " + ex.getMessage());
            }
            key.cancel();
        }
    }

    /**
     * processLines : découpe ctx.sb en lignes (\n),
     * en traite chacune, et renvoie la portion incomplète.
     */
    private static String processLines(SocketChannel sc, ClientContext ctx) throws IOException {
        String data = ctx.sb.toString();
        // On sépare sur les retours-ligne (\n ou \r\n)
        String[] lines = data.split("\r?\n");

        // Pour reconstituer la portion incomplète
        StringBuilder remaining = new StringBuilder();

        // Compter le nombre de lignes complètes
        int nbLinesToProcess = lines.length;
        if (!data.endsWith("\n")) {
            nbLinesToProcess = lines.length - 1;
            if (nbLinesToProcess < 0) nbLinesToProcess = 0;
            if (lines.length > 0) {
                remaining.append(lines[lines.length - 1]);
            }
        }

        // Traiter chaque ligne complète
        for (int i = 0; i < nbLinesToProcess; i++) {
            String line = lines[i].trim();
            if (!line.isEmpty()) {
                System.out.println("[DEBUG] Ligne complète reçue : " + line);
                handleOneRequest(sc, ctx, line);
            }
        }
        return remaining.toString();
    }

    /**
     * handleOneRequest : gère une ligne de commande (tentative ou 'quit').
     */
    private static void handleOneRequest(SocketChannel sc, ClientContext ctx, String line) throws IOException {
        // Commande de déconnexion ?
        if ("quit".equalsIgnoreCase(line)) {
            writeMessage(sc, "Déconnexion acceptée. Au revoir !\n");
            System.out.println("[INFO] Le client a demandé 'quit'. Fermeture...");
            sc.close();
            return;
        }

        // Vérifier validité
        String guess = line.toUpperCase();
        if (!isValidGuess(guess)) {
            writeMessage(sc, "Erreur : La combinaison doit être 4 lettres dans {B,G,O,R,W,Y}.\n");
            System.out.println("[INFO] Combinaison invalide : " + guess);
            return;
        }

        ctx.nbEssais++;
        Code guessCode = new Code(guess);

        // Calcul du score
        int correctPos = ctx.secretCode.numberOfColorsWithCorrectPosition(guessCode);
        int incorrectPos = ctx.secretCode.numberOfColorsWithIncorrectPosition(guessCode);

        // Log
        System.out.println("[SCORE] Tentative = " + guess + ", correctPos=" + correctPos
                + ", incorrectPos=" + incorrectPos + ", nbEssais=" + ctx.nbEssais);

        // Retour au client
        String response = "---> Le score de ta combinaison est : "
                + correctPos + " " + incorrectPos + "\n";
        writeMessage(sc, response);

        // Si la combinaison est correcte
        if (correctPos == 4 && incorrectPos == 0) {
            String victoryMsg = "Félicitations ! Vous avez trouvé la bonne combinaison en "
                    + ctx.nbEssais + " essais.\n";
            writeMessage(sc, victoryMsg);
            System.out.println("[VICTOIRE] Le client a trouvé la bonne combinaison. Fermeture...");
            sc.close();
        }
    }

    /**
     * Vérifie si la tentative est 4 caractères parmi B,G,O,R,W,Y.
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
     * Envoi simplifié d'une chaîne de caractères vers le client.
     */
    private static void writeMessage(SocketChannel sc, String msg) throws IOException {
        ByteBuffer outBuf = ByteBuffer.wrap(msg.getBytes(StandardCharsets.UTF_8));
        sc.write(outBuf);
    }

    /**
     * Stocke les infos propres à chaque client : code secret, nombre d'essais, buffers.
     */
    private static class ClientContext {
        Code secretCode;             // Combinaison secrète du client
        int nbEssais;                // Compteur d'essais
        StringBuilder sb;            // Accumulation des caractères reçus
        ByteBuffer readBuffer;       // Buffer pour la lecture brute

        public ClientContext() {
            // Générer un code secret aléatoire
            this.secretCode = new Code(new Random());
            this.nbEssais = 0;
            this.sb = new StringBuilder();
            this.readBuffer = ByteBuffer.allocate(1024);
        }
    }
}
