<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHPandore

*La Boîte de Pandore, un jeu de coffres par paliers à rejouer chaque jour pour gagner des récompenses ou tout perdre.*

<img src="https://img.shields.io/badge/Paper-26.4-f2a900?style=for-the-badge" alt="Paper 26.4"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale-3aa655?style=for-the-badge" alt="SkyHand Opale">

</div>

---

## Présentation

Une fois par jour, un joueur ouvre la Boîte de Pandore avec `/pandore` : un menu de quatre coffres. Elle se rouvre pour tout le monde à minuit (`jeu.heure-de-reouverture` et `jeu.fuseau`) ; avec `jeu.reouverture: delai`, elle se rouvre pour chacun un nombre d'heures après son premier choix (`jeu.delai-heures`). À chaque palier il en choisit un. Une récompense l'amène au palier suivant et s'ajoute à sa cagnotte ; un coffre piégé lui fait tout perdre. Il peut s'arrêter à tout moment avec le bouton du haut du menu et repart alors avec sa cagnotte. Il y a 60 paliers (`jeu.paliers`) : plus on monte, plus les lots grossissent et plus les chances baissent. Tous les 5 paliers (`jeu.sans-piege`), aucun coffre n'est piégé. Aux autres, le jeu annonce combien des quatre coffres sont piégés : un, deux ou trois, le nombre le plus proche de la vraie chance de gagner du palier. Les chances de gagner (`chances-de-gagner`) et les récompenses de chaque palier (`recompenses`, quantité et poids de tirage par tranche de paliers) se règlent dans `config.yml`.

La partie se joue en plein écran : un temple, quatre coffrets en 3D, et un curseur qui saute d'un coffret à l'autre, ou sur le bouton du bas, dans le sens où le joueur pousse sa souris. Un coup sec fait un seul saut, un long mouvement en fait plusieurs, et un clic ouvre le coffret désigné. Rien ne change au tirage ni aux gains, la scène ne fait que les montrer, et un clic passe chaque attente. Elle n'avance jamais plus vite que la connexion du joueur : les portes restent fermées tant que le temple n'est pas arrivé chez lui, une petite ligne reçoit moins d'effets, et si rien n'est chargé au bout de `plein-ecran.chargement-secondes`, la partie s'ouvre dans le menu. `plein-ecran.actif: false` revient au menu de quatre coffres pour tout le monde ; les joueurs Bedrock et ceux d'avant la 1.21.9 l'ont toujours. La taille des textes, la poussée qui fait sauter le curseur, la durée du suspense à chaque palier et les sons de chaque moment sont dans `plein-ecran` de `config.yml`, les textes dans `plein-ecran` de `messages.yml`. Une récompense peut dire comment elle s'y montre : `cagnotte` (compter plusieurs chèques en un seul total), `fete` (la force de la fête, de 0 à 3), `sombre` (un fond clair derrière une image presque noire).

Les récompenses sont données par des commandes console, une ou plusieurs par récompense, avec `{joueur}` et `{quantite}`. Le menu, les sons et tous les textes se règlent dans `config.yml` et `messages.yml`.

Les récompenses ne sont données qu'une fois. La remise est écrite dans la base avant le départ des commandes ; une partie interrompue (déconnexion, arrêt du serveur, plantage) est réglée à la connexion suivante : la cagnotte est remise, jamais deux fois. Une commande refusée par le serveur marque la remise « ECHEC » : elle ne garde que ce qui n'a pas pu être donné, et `/shpandore resend` donne ce reste.

Si la base ne répond pas quand une partie finit, la cagnotte est gardée en mémoire et son écriture réessayée jusqu'à ce qu'elle réponde (au bout de 30 secondes, puis de moins en moins souvent, toutes les 10 minutes au minimum, et une dernière fois à l'arrêt du serveur). Un joueur encore là, ou revenu entre-temps, la reçoit tout de suite. La console le dit une fois au début, avec le contenu, et une fois à la fin.

Après un coffre piégé, `reprises` permet de payer pour continuer (en argent Vault, en EXP, ou dans une monnaie lue par un placeholder et payée par une commande) : le palier est rejoué sans coffre piégé. Sans entrée dans `reprises`, perdre est définitif.

Utilisé sur : **Opale**.

## Dépendances

- Optionnelles : `Vault` (argent des reprises), `PlaceholderAPI` (placeholders, soldes lus par placeholder), `SHLogs` (journal des parties)

HikariCP et le pilote MariaDB sont chargés par `libraries:` de `plugin.yml` ; les tables vont dans une base MariaDB.

## Commandes

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/pandore` | `/pandora`, `/pandorabox` | Ouvre la Boîte de Pandore, ou rouvre la partie en cours. | `shpandore.use` |
| `/pandore play <joueur> [n]` | — | Lance une partie pour un joueur en ligne, sans délai, avec n paliers gagnants forcés. | `shpandore.admin.play` |
| `/shpandore reload` | — | Recharge `config.yml` et `messages.yml` ; rien ne change si l'un est invalide, et une partie en cours finit avec ses réglages. | `shpandore.admin.reload` |
| `/shpandore play <joueur> [n]` | — | Comme ci-dessus. | `shpandore.admin.play` |
| `/shpandore reset <joueur>` | — | Rend au joueur le droit de rejouer tout de suite. | `shpandore.admin.reset` |
| `/shpandore screen <on\|off> <joueur>` | — | Le plein écran, ou le menu à quatre coffres, pour ce joueur ; gardé d'une connexion à l'autre. Le bouton « Effets visuels » de `/settings` s'en sert, pour un jeu qui rame. | `shpandore.admin.screen` |
| `/shpandore payouts <joueur>` | — | Les dernières remises du joueur : numéro, état, date, récompenses. | `shpandore.admin.payouts` |
| `/shpandore resend <numéro>` | — | Donne une remise à un joueur connecté : le reste d'une remise `ECHEC`, ou toute une remise déjà donnée avec `confirmer` à la fin. | `shpandore.admin.resend` |

Les sous-commandes de `/shpandore` marchent aussi depuis la console.

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shpandore.use` | Jouer. | `true` |
| `shpandore.admin` | Toutes les sous-commandes de `/shpandore`. | `op` |
| `shpandore.admin.reload` | Recharger les fichiers. | `op` |
| `shpandore.admin.play` | Lancer une partie pour un joueur. | `op` |
| `shpandore.admin.reset` | Rendre le droit de rejouer. | `op` |
| `shpandore.admin.screen` | Couper ou remettre le plein écran d'un joueur. | `op` |
| `shpandore.admin.payouts` | Voir les remises d'un joueur. | `op` |
| `shpandore.admin.resend` | Remettre une remise. | `op` |

## Placeholders

Lus depuis la mémoire, sûrs depuis n'importe quel fil.

| Placeholder | Valeur |
|---|---|
| `%shpandore_statut%` | « Cliquez pour ouvrir ! » ou le temps à attendre (textes de `messages.yml`, `placeholder`). |
| `%shpandore_disponible%` | `oui` ou `non`. |
| `%shpandore_restant%` | Le temps à attendre (« 3h12m05s »), vide quand le joueur peut jouer. |
| `%shpandore_restant_secondes%` | Le même temps en secondes (0 quand le joueur peut jouer). |
| `%shpandore_heure%` | L'heure où la boîte se rouvre : « minuit », « 18 h 30 ». Avec `reouverture: delai`, vide quand le joueur peut jouer. |
| `%shpandore_record%` | Le plus haut palier que le joueur a emporté (0 : aucun). |

## Configuration

Fichiers par défaut, avec des valeurs d'exemple. Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHPandore/
├── <a href="src/main/resources/config.yml">config.yml</a>     base de données, jeu, chances, récompenses, reprises, menu, sons
└── <a href="src/main/resources/messages.yml">messages.yml</a>   messages du chat et textes des boutons
</pre>

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

Le pom parent et les classes communes viennent de [SHSocle](https://github.com/CryLegende/SHSocle) : `mvn install` dans son dossier avant la première compilation.

Le jar est généré dans `target/`.

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
