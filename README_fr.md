# Alien Breed 3D II : The Killing Grounds, en Java moderne

*[English version](README.md)*

Le jeu Amiga **Alien Breed 3D II : The Killing Grounds** (Team17 / Ocean, 1996) en Java, pour PC et Android, lancé **à
partir des disquettes du jeu d'origine**. Le dépôt ne contient aucune donnée du jeu.

Le moteur est écrit en Java ordinaire, avec des classes, des champs nommés et des collections : aucune émulation du
processeur, aucune copie de la mémoire de l'Amiga. Les règles et l'image sont celles du programme de 1996, vérifiées
nombre par nombre et pixel par pixel. L'image est calculée par le moteur lui-même ; la fenêtre
d'[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) (OpenGL) l'affiche à 50 images par seconde et lit
le clavier, la souris et les manettes.

## Captures d'écran

| | |
|---|---|
| ![Le menu](docs/img/menu.png) | ![Le niveau D](docs/img/level_d.png) |
| ![Le niveau N](docs/img/level_n.png) | ![Le niveau O](docs/img/level_o.png) |
| ![Le niveau B](docs/img/level_b.png) | ![Un message en bas de l'image](docs/img/message.png) |
| ![Le menu sur Android](docs/img/android_menu.png) | ![Le niveau A sur Android, avec le pad tactile](docs/img/android_message.png) |

*Ces images sont tirées de ce portage en fonctionnement. Le nom, le titre, les graphismes et tous les éléments
d'origine d'Alien Breed 3D II restent la propriété de leurs auteurs et ayants droit respectifs (Team17).*

## Jouer

Téléchargez la dernière version depuis la page [Releases](../../releases) :

- **PC (Windows)** : `AlienBreed3D2-TKG-Full-<version>-windows.zip`, à décompresser, puis lancer
  `AlienBreed3D2-TKG.exe` ; Java est inclus.
- **Android** : `AlienBreed3D2-TKG-Full-<version>-android.apk` (Android 8.0 ou plus récent).

Les disquettes ne sont pas fournies : au premier lancement, le programme propose de les importer (voir
[Les données du jeu](#les-données-du-jeu)).

## Acheter le jeu

*Alien Breed 3D II* est de nouveau vendu par Team17 dans l'**Alien Breed 35th Anniversary Collection** (2026) :
[page Steam](https://store.steampowered.com/app/4870460/Alien_Breed_35th_Anniversary_Collection/).

**Compatibilité avec ce portage non vérifiée.** Le portage a besoin des images des disquettes Amiga d'origine
(SPS 0280, voir ci-dessous). On ne sait pas si la collection les fournit sous une forme utilisable. Acheter la
collection soutient les ayants droit, mais ne garantit pas de pouvoir lancer ce portage. Les disquettes d'origine
d'occasion conviennent aussi.

## Les données du jeu

Le portage a besoin des **disquettes de la version d'origine**, que vous devez posséder. Il lit les images **IPF** des
disquettes d'origine non modifiées (le format de préservation de la Software Preservation Society) ; des images ADF
tirées des mêmes disquettes conviennent aussi. Les versions modifiées ou crackées ne sont pas prises en charge.

| Disquette | Numéro SPS | Fichier IPF | Nécessaire |
|---|---|---|---|
| Programme, 4 Mo (volume `TKG1`) | SPS 0280 | `AlienBreed3DII_ProgramDisk4Mb.ipf` | **oui** |
| Niveaux (volume `TKG2`) | SPS 0280 | `AlienBreed3DII_LevelsDisk.ipf` | **oui** |
| Sons (volume `SFX`) | SPS 0280 | `AlienBreed3DII_SoundFXDisk.ipf` | **oui** |
| Programme, 2 Mo (volume `TKG1`) | SPS 0280 | `AlienBreed3DII_ProgramDisk2Mb.ipf` | non |
| Éditeurs (volume `Edit`) | SPS 0280 | `AlienBreed3DII_GameEditors.ipf` | non |

Les cinq viennent de l'édition AGA de 1996, Team17 / Ocean. Le portage suit la version 4 Mo, la plus riche des deux.

Les images peuvent être fournies en `.ipf`, `.adf`, `.adz` ou `.zip` : elles sont reconnues à leur contenu, quel que
soit leur nom. Au lancement, le lanceur d'[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) les
cherche dans `-Dab3d2.adf=<dossier>`, `~/.amiga-ports/ab3d2-tkg/adf`, `./adf` et `../adf` ; s'il ne les trouve pas,
il propose de les **importer**. Le portage ne télécharge jamais le jeu.

Rien n'est extrait sur le disque : les disquettes sont montées en mémoire et leurs fichiers compressés (format
`=SB=`, c'est-à-dire du LHA `-lh6-`) sont décompressés à la volée. Les tables, polices, images du menu et musique de
fin de niveau que le programme d'origine intégrait sont lues dans le programme de la disquette 4 Mo, aux places
notées dans `src/main/resources/fr/eloane/ab3d2/full/tkg-exe.properties`.

## Construire et lancer

La bibliothèque [amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) est compilée avec le jeu et doit se
trouver deux dossiers plus haut :

```
git clone https://github.com/guillaumemonet/amiga-port-kit.git ports/amiga-port-kit
git clone https://github.com/guillaumemonet/ab3d2-tkg-full-java.git ports/ab3d2-tkg-java/ab3d2-tkg-full
cd ports/ab3d2-tkg-java/ab3d2-tkg-full
./gradlew run                           # le jeu
./gradlew game -PnoIntro                # sans l'introduction
./gradlew game -Plevel=c                # directement au niveau C
./gradlew packageApp                    # application Windows dans build/jpackage/
./gradlew -p android assembleRelease    # paquet Android dans android/build/outputs/apk/release/
```

Java 21, OpenGL.

## Manuel

### Le but

Traverser seize niveaux, de A à P. Chacun s'ouvre sur un texte de l'histoire et se termine quand vous atteignez la
sortie. Le menu principal lance le niveau le plus avancé déjà atteint ; les parties se sauvegardent et se rechargent.

### Les commandes sur PC

Elles se changent dans le menu (Control options), qui est celui de 1996. Pour quitter le jeu, fermer la fenêtre. Les touches sont repérées par leur **position** sur un clavier
QWERTY.

| Touche | Action |
|---|---|
| `W` / `S` | avancer / reculer |
| Flèches ← → | tourner |
| `A` / `D` | pas de côté (ou Alt + gauche / droite) |
| Maj gauche | courir |
| Ctrl | tirer |
| `F` | actionner une porte ou un interrupteur |
| `C` / Espace | s'accroupir / sauter |
| `=` / `-` / `;` | regarder en haut / en bas / recentrer |
| `L` | regarder derrière soi |
| `1` à `9`, `0`, `\` | choisir l'arme, arme suivante |
| Tab, F1 / F2, pavé numérique | carte : afficher, zoomer, déplacer |
| Entrée du pavé, `.` du pavé | vue 3D plein cadre, viseur |
| F5 | revoir le message précédent |
| `M`, `J` / `K` | souris (appuyer encore pour l'inverser), retour au clavier |
| `P` / Échap | pause / quitter le niveau |
| F11 (ou Alt+Entrée) / F12 | plein écran / changer de rendu |

**Souris** : la bouger fait tourner et viser, le bouton gauche tire, le droit prend l'arme suivante.

**Manette** : stick ou croix pour avancer et tourner, `A` tirer, `B` actionner, `X` courir, `Y` arme suivante,
`LB` / `RB` pas de côté, `Select` sauter, `Start` retour au menu.

### Les commandes sur Android

Le jeu se joue à l'horizontale, sur un pad tactile : croix à gauche (un interrupteur la change en stick) avec STEP L
et JUMP ; FIRE, USE, RUN et WEAPON à droite avec STEP R et ESC. OPTIONS change l'aspect du pad, sa taille, son opacité
et le rendu. Une manette ou un clavier conviennent aussi.

### Les messages

Comme en 1996, les messages s'écrivent sur une seule ligne, tout en bas de l'image : l'arme ou l'objet ramassé, et les
textes du niveau. **F5** remonte dans les précédents.

### À deux

Le réseau local remplace le câble série. Le premier joueur choisit le mode, sur la troisième ligne de la page :

- `DEATHMATCH`, le duel de 1996 : un joueur contre l'autre, sans monstres ;
- `CO-OP`, un ajout : les deux joueurs contre les monstres, sur n'importe lequel des seize niveaux. Chaque monstre
  s'en prend au joueur le plus proche, et l'on ne peut pas se tirer dessus. Le premier à la sortie finit le niveau
  pour les deux ; il est perdu quand les deux sont morts.

Chacun commence avec les dix armes, et les deux joueurs côte à côte en `CO-OP`.

1. Dans le menu principal, choisir la ligne `1 PLAYER` : la page `2 PLAYER MASTER` s'ouvre. Le premier joueur y choisit
   le niveau et le mode, puis `PLAY GAME`.
2. Le second va une page plus loin, en choisissant la ligne de titre : `2 PLAYER SLAVE`, puis `PLAY GAME`.
   Il n'a pas de mode à choisir.

Les deux jeux se trouvent tout seuls ; Échap interrompt l'attente. `P` met en pause pour les deux, et chacun doit
appuyer à nouveau pour reprendre. Échap termine la partie des deux côtés. Si le réseau empêche la recherche, donner
l'adresse du premier joueur : `./gradlew game -PnetHost=<adresse>`.

### Les portes

- **les portes automatiques** s'ouvrent quand on s'en approche : toutes celles des niveaux D, H, L, O et P ;
- **les autres** s'ouvrent avec **`F`** : toutes celles des niveaux A et C.

Une porte à **carte** reste verrouillée tant que sa carte n'est pas ramassée. Dans certains niveaux, c'est un monstre
qui porte la carte, et la porte se déverrouille quand on le tue.

## Organisation du code

| Paquet (`fr.eloane.ab3d2.full`, dans `src/main/java`) | Contenu |
|---|---|
| `boot` | les disquettes, montées en mémoire ; les tables lues dans le programme d'origine |
| `level`, `defs` | les niveaux, textures, palettes et modèles ; les armes, monstres et objets |
| `sim` | la simulation : joueurs, ennemis, tirs, portes, ascenseurs, la partie |
| `render` | le dessin logiciel : murs, sols, eau, ciel, images, modèles 3D |
| `sound` | le mélange des sons et la musique, joués par le kit |
| `menu`, `intro` | le menu, son feu et les sauvegardes ; l'introduction de 1996 |
| `view` | la boucle du jeu, le bandeau, les messages, le lien avec l'affichage du kit |
| `src/desktop/java`, `android/` | ce qui est propre à chaque plateforme : la fenêtre, le pad tactile |

[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) fournit la lecture des disquettes (IPF et ADF),
l'écran de démarrage, l'affichage, les entrées, le son, les sauvegardes et la liaison entre deux joueurs.

## Origine des sources

Le code source d'Alien Breed 3D II a été publié en **mars 1997** sur le CD de couverture du magazine **Amiga Format**
(AFCD11, numéro 95). Le texte qui accompagnait le CD le présentait ainsi : *« the code's freeware […] the only thing
you can't do with it is release your own commercial game based on this code »*.

Cette version a été convertie, classe par classe, à partir du [portage littéral](https://github.com/guillaumemonet/ab3d2-tkg-java).
Ce portage a d'abord été traduit de [mheyer32/alienbreed3d2](https://github.com/mheyer32/alienbreed3d2) (« TKG
Rebuilt »), une version communautaire de ces sources qui ne déclare pas de licence, puis ramené au comportement du
programme de 1996. Le code source d'origine n'est pas inclus dans ce dépôt.

## Ce qui manque

Les versions Linux et macOS n'ont pas été essayées, ni la partie à deux sur un vrai appareil Android.

## Mentions légales et données du jeu

### Implémentation indépendante du moteur

Ce projet est une version Java indépendante et non officielle du moteur d'*Alien Breed 3D II*, conçue pour reproduire
le comportement du jeu d'origine sur les plateformes modernes. Elle a été écrite à partir du code source publié (voir
[Origine des sources](#origine-des-sources)) ; elle n'inclut ni ne redistribue ce code source, ni les exécutables du
jeu d'origine.

### Ayants droit

Une recherche des titulaires des droits a été menée en décembre 2026 (ce n'est pas un avis juridique) :

- *Alien Breed 3D II* a été développé par **Team17** et édité en 1996 par **Ocean Software** ; les termes du contrat
  d'édition ne sont pas publics.
- La société Team17 s'appelle aujourd'hui **Team 17 Digital Limited** (Companies House n° 02621976), filiale
  d'**everplay group plc**. Elle est titulaire de la marque *Alien Breed* et republie le jeu en 2026 dans l'*Alien
  Breed 35th Anniversary Collection* : c'est le titulaire probable des droits sur le jeu.
- Aucune trace d'un droit conservé par Ocean ou par ses successeurs (Infogrames, Atari) n'a été trouvée.
- Les ajouts de TKG Rebuilt appartiennent à leurs contributeurs.
- Le texte d'Amiga Format de 1997 autorise l'usage non commercial du code, mais c'est un texte de la rédaction du
  magazine ; ce projet ne s'en contente pas.

Une demande d'autorisation pour ce portage non commercial doit être adressée à Team 17 Digital Limited ; ce README
sera mis à jour avec sa réponse. D'ici là, toute demande de retrait sera suivie sans discussion.

### Fichiers du jeu d'origine

Ce projet nécessite des fichiers du jeu d'origine pour fonctionner. **Les disquettes du jeu ne sont pas incluses.**

Chaque utilisateur doit se procurer et fournir ses propres fichiers de jeu auprès d'une source légalement autorisée.
Avant de télécharger ou d'utiliser ce moteur, l'utilisateur doit confirmer qu'il possède une copie du jeu d'origine
obtenue légalement. Le projet ne repose sur aucune version crackée ou modifiée du jeu, et ne les prend pas en charge.

Ni le dépôt ni les paquets PC et Android ne contiennent de données du jeu, et le portage ne les télécharge jamais. Les tables que
le programme d'origine contenait sont lues sur la disquette du joueur ; le dépôt ne note que leur position
(`tkg-exe.properties`), sans aucun de leurs octets.

Eloane Studio n'héberge, ne distribue ni ne fournit d'images des disquettes du jeu.

### Captures d'écran

Les captures d'écran de ce README sont tirées de ce portage en fonctionnement, seulement pour illustrer le projet. Le
nom, le titre, les graphismes et tous les éléments d'origine du jeu qui y figurent restent la propriété de leurs
auteurs et ayants droit respectifs.

### Droits d'auteur et marques

Les noms, marques, graphismes, musiques et autres éléments propriétaires d'*Alien Breed 3D II : The Killing Grounds*
restent la propriété de leurs titulaires respectifs (Team17). Ce projet n'est ni affilié, ni approuvé, ni soutenu par
les développeurs ou les éditeurs du jeu d'origine.

Ce projet est strictement non commercial. Si un ayant droit souhaite son retrait, il suffit d'ouvrir une *issue* ou de
contacter l'auteur.

### Préservation

Ce projet a pour but de préserver le comportement technique et l'expérience de jeu des jeux vidéo classiques, tout en
les rendant accessibles sur les systèmes modernes. Le moteur est fourni à des fins de compatibilité, de préservation
et d'éducation.

### Licence

Le code de ce dépôt est sous licence [PolyForm Noncommercial 1.0.0](LICENSE.md) : on peut l'utiliser, le modifier et
le partager, mais pas à des fins commerciales. Cela suit les conditions de publication des sources d'origine (*« the
only thing you can't do with it is release your own commercial game based on this code »*). Elle ne couvre que ce
qu'Eloane Studio a écrit. Elle ne couvre ni les données du jeu, que ce dépôt ne contient pas, ni le code source
d'origine et les ajouts de TKG Rebuilt dont le portage est tiré, qui restent à leurs ayants droit (voir
[Ayants droit](#ayants-droit)), ni le nom et le logo d'Eloane Studio. Les bibliothèques utilisées (amiga-port-kit, LWJGL)
gardent leurs propres licences.

## Crédits

Jeu d'origine : **Team17** (1996), Andy Clitheroe et al. Sources de référence :
[mheyer32/alienbreed3d2](https://github.com/mheyer32/alienbreed3d2). Version Java :
**[Guillaume Monet](https://github.com/guillaumemonet)**, [Eloane Studio](https://studio.eloane.fr/).
Écran de démarrage et lecture des données :
[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit).
