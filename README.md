# Network Applications (L3)

Projet universitaire Java autour d'un serveur Mastermind multi-clients, avec variantes clientes bloquantes et NIO, scripts de stress et mesure de performances.

## Contenu

- `src/Server.java` : serveur Mastermind monothread basé sur `Selector`
- `src/Client.java` / `src/ClientBloquant.java` : clients TCP
- `src/MastermindServerNio.java` : variante NIO du serveur
- `src/AutoClient.java`, `src/Stress1.java`, `src/lancer_stress.sh` : outils de charge

## Prérequis

- JDK 17+ recommandé

## Compilation

Depuis la racine du dépôt :

```bash
javac src/*.java
```

## Exécution

Lancer le serveur principal :

```bash
java -cp src Server
```

Dans un second terminal, lancer un client :

```bash
java -cp src Client
```

Le serveur écoute sur `localhost:1234`.

## Validation rapide

- compiler toutes les sources avec `javac src/*.java`
- démarrer `Server`
- connecter un client et envoyer une combinaison valide
- tester la commande `/SCORE`

## Notes

- le dépôt contient encore des `.class`, des CSV de mesures et une archive de support (`ClassesPourTP5.zip`)
- `Main.java` n'est qu'un stub ; le point d'entrée utile est `Server.java`
