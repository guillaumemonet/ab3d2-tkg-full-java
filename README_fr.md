# AB3D2 Full Java — la conversion, pas la traduction

*[English version](README.md)*

Troisième lecture d'*Alien Breed 3D II : The Killing Grounds* (Team17, Amiga, 1996), après le
portage fidèle et le remake 3D. Celle-ci convertit l'assembleur d'origine en **vrai Java** :
des classes, des champs nommés, des collections. Pas de mémoire plate, pas de registres.

**Le jeu est complet.** Le menu, les seize niveaux à la suite, les sauvegardes, le rendu et
le son — cinquante images par seconde. Il se construit en application Windows portable et en
**APK Android**.

![Le niveau O, à ciel ouvert](docs/img/full-niveau-o.png)

*Le niveau O. Ciel, dégradé du sol, objets à ramasser, arme en main, tableau de bord — tout cela
est peint par ce dépôt, pixel par pixel, en Java ordinaire.*

---

## Démarrage rapide

### Windows

Télécharger `AlienBreed3D2-TKG-Full-<version>-windows.zip` dans les
[Releases](https://github.com/guillaumemonet/ab3d2-tkg-full-java/releases/latest), le décompresser et lancer
**`AlienBreed3D2-TKG.exe`**. Java est inclus, rien à installer.

### Android

Télécharger `AlienBreed3D2-TKG-Full-<version>-android.apk` dans les
[Releases](https://github.com/guillaumemonet/ab3d2-tkg-full-java/releases/latest) et l'ouvrir sur le téléphone
(Android 8 ou plus récent ; autoriser l'installation depuis cette source). On joue en paysage, sur
un pad tactile habillé en Amiga 1200 autour de l'image : la croix à gauche (un interrupteur en
haut à gauche la change en stick flottant) avec STEP L et JUMP dessous, FIRE, USE, RUN et WEAPON à
droite avec STEP R et ESC dessous, OPTIONS en haut à droite. OPTIONS ouvre les réglages par-dessus
le jeu, mis en attente : le thème du pad (Amiga 1200, Workbench 1.3, CD32, Copper néon, boutons
transparents sur une image plein écran), sa taille et son opacité, le rendu. Retour les referme.
Une manette ou un clavier marchent aussi ; le pad tactile s'efface quand on joue à la manette.

### Depuis les sources (PC)

Prérequis : **Java 21** (JDK) ; le wrapper Gradle est fourni. La bibliothèque commune
[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) est compilée avec le jeu et doit se trouver deux dossiers plus haut, comme
dans le dossier de travail du studio :

```bash
git clone https://github.com/guillaumemonet/amiga-port-kit.git ports/amiga-port-kit
git clone https://github.com/guillaumemonet/ab3d2-tkg-full-java.git ports/ab3d2-tkg-java/ab3d2-tkg-full-java
cd ports/ab3d2-tkg-java/ab3d2-tkg-full-java
./gradlew run          # Windows : gradlew.bat run
```

### Les disquettes

Au lancement, le logo d'Eloane Studio s'affiche pendant la recherche des disquettes (écran de
démarrage commun d'[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit)). S'il en manque, un écran propose :

- **Importer des fichiers…** : choisir vos images de disquettes, ou les déposer sur
  la fenêtre. Ils sont copiés dans `~/.amiga-ports/ab3d2-tkg/adf`, partagé par les trois projets
  AB3D2 ;
- **Ouvrir le dossier**, **Réessayer**, **Quitter**.

Les disquettes sont reconnues par leur contenu (le SHA-256 des disquettes d'origine, voir
`config_adf.json`), quel que soit leur nom. Il faut les disquettes 2, 3 et 5 ; le jeu les lit
**directement**, montées en mémoire, sans rien extraire.

---

## Les trois lectures

| dépôt | ce que c'est |
| --- | --- |
| [**ab3d2-tkg-java**](https://github.com/guillaumemonet/ab3d2-tkg-java) | le **portage littéral** : l'assembleur traduit instruction par instruction, RAM plate de 68000, registres simulés. C'est l'**oracle**. |
| [**ab3d2-tkg-rebirth**](https://github.com/guillaumemonet/ab3d2-tkg-rebirth) | le **remake** full 3D sous jMonkeyEngine, qui s'autorise à s'écarter. Il héberge aussi les extracteurs qui produisent le corpus de référence. |
| **ab3d2-tkg-full-java** *(ici)* | la **conversion objet** : les mécaniques d'origine, exactement, mais écrites comme on les écrirait aujourd'hui. |

Le portage se lit comme de l'assembleur écrit en Java, et chaque champ y est un nombre. Le remake
prend l'autre extrême. Ici, la voie du milieu : un secteur est un objet avec un sol, un plafond
et des arêtes, pas un offset dans un bloc d'octets.

Quand une règle est douteuse, c'est contre le portage qu'on tranche — et au besoin contre
l'assembleur d'origine.

---

## Les règles

1. **Aucune mémoire plate.** Pas de `Mem`, pas d'adresses globales. Chaque fichier d'origine est
   lu par un lecteur d'octets local et devient des objets.
2. **Aucune émulation de registres.** Pas de boucle d'instructions, pas de drapeaux.
3. **De l'arithmétique Java ordinaire.** Là où une trajectoire dépend de l'arrondi à 16 bits
   d'origine, le code le dit avec un simple `short` ou une fonction à virgule fixe nommée (`Fixed`),
   et rien d'autre.
4. **Des noms, pas des nombres.** `zone.floor()`, pas `Mem.l(z + 2)`.
5. **Immuable pour le niveau, mutable pour l'état de jeu.** Le fichier dit ce qui est posé et où,
   une fois pour toutes ; ce qui change vit ailleurs.
6. **Une seule dépendance** : [amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit),
   pour l'affichage, le son, les commandes et les disquettes. Gson ne sert qu'aux outils de validation.

---

## En images

![Le menu](docs/img/full-menu.png)

*Le menu, et son feu. Ce n'est pas un automate cellulaire mais **trois blits du blitter Amiga
par image**, `D = A_décalé | (B & C)`, où `A` est un plan de la **police** : c'est pour cela que
le texte brûle. Vérifié plan par plan contre le portage.*

![Un monstre, et il mord](docs/img/full-monstre.png)

*Les monstres ne sont pas des figurants : celui-ci a marché jusqu'au joueur et l'a touché —
l'énergie est tombée à 185. L'IA, les trajectoires et les dégâts sont ceux de 1996, vérifiés
image par image contre le portage.*

![Une salle du niveau E](docs/img/full-salle.png)
![Un couloir organique](docs/img/full-organique.png)

*Le niveau E : murs à sous-tuiles, sol dégradé, deux caisses de munitions. Puis le niveau I, où
la texture couvre le mur entier d'un seul tenant.*

![De l'acide](docs/img/full-acide.png)
![Un tunnel](docs/img/full-tunnel.png)

*L'eau animée et ses boucles ; et un tunnel du niveau B, deux monstres au fond.*

![La dématérialisation](docs/img/full-teleport.png)

*La sortie du niveau. L'effet ne calcule rien : il **regarde l'image de travers**, à travers une
table de décalages. Huit pas, du presque net à l'illisible.*

---

## Où en est-on

| morceau | état |
| --- | --- |
| lecture des 16 niveaux | **fait** — 0 écart |
| base de liaison (`test.lnk`) | **fait** — 0 écart |
| simulation : joueur, IA, tirs, objets, portes, ascenseurs | **fait** |
| rastériseur logiciel : murs, sols, ciel, eau, sprites, modèles | **fait** |
| éclairage : secteurs, lampes dynamiques, dégradés | **fait** |
| tableau de bord, arme en main, messages | **fait** |
| audio : moteur Paula, bruitages, musique | **fait** |
| boucle de jeu jouable | **fait** — `./gradlew game` |
| menu, feu, police, sous-menus | **fait** — 0 écart |
| enchaînement des seize niveaux | **fait** |
| sauvegardes et réglages | **fait** |
| release Windows portable | **fait** — `./gradlew packageApp` |
| release Android (APK) | **fait** — `./gradlew -p android assembleRelease` |
| intro de 1996 : ses images et sa musique | **fait** — 0 écart |
| texte narratif avant un niveau | **fait** |
| carte du niveau | **fait** |
| mode deux joueurs | à faire |

Environ **37 200 lignes** de Java, réparties ainsi :

| paquet | fichiers | lignes | ce qu'il fait |
| --- | ---: | ---: | --- |
| `level` | 11 | 1 848 | lire un niveau : secteurs, arêtes, textures, palettes, modèles |
| `defs` | 2 | 616 | la base de liaison : armes, monstres, objets |
| `sim` | 36 | 9 643 | la simulation : joueur, IA, tirs, collisions, portes, la partie |
| `render` | 39 | 9 324 | le rastériseur logiciel au complet |
| `sound` | 7 | 1 574 | le moteur audio Paula, le lecteur de musique, le mélangeur |
| `menu` | 9 | 1 413 | le menu : le feu, la police, les pages, les sauvegardes |
| `boot` | 3 | 296 | les disquettes : montées en mémoire depuis les images `.adf` (`AdfVolume`, avec le kit) |
| `intro` | 8 | 862 | l'intro de 1996 : le relief, le halo, les logos |
| `view` | 17 | 3 298 | la boucle sur l'affichage du kit, la fenêtre, la prise d'image |
| `android` | 1 | 237 | l'écran de jeu du kit |
| racine | 39 | 8 134 | les lecteurs de fichiers, l'arithmétique à virgule fixe, et les vérificateurs |

---

## Jouer

```bash
./gradlew game                   # le menu, puis le jeu
./gradlew game -Plevel=c         # tout de suite un niveau, sans passer par le menu
./gradlew game -Pmute            # sans le son
./gradlew game -PnoIntro         # sans l'intro de 1996
```

Au premier lancement, s'il ne trouve pas les données, le jeu demande vos propres
images de disquettes. Il ne les télécharge jamais.

Le jeu s'affiche dans la fenêtre d'[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit)
(OpenGL, LWJGL 3), dans le rendu choisi dans les Options : pixels nets, lissé, lignes de balayage
ou écran cathodique. Il tourne à 50 images par seconde, comme sur un Amiga PAL : sur un écran à un
multiple de 50 Hz il suit l'écran, à 60 Hz il avance 5 fois toutes les 6 images, toujours calé
sur l'écran.

L'écran **Options** du lanceur (cliquer sur « Options » ou appuyer sur O pendant le logo) choisit
fenêtre ou plein écran, l'écran et sa résolution, la taille de la fenêtre, le rendu,
l'agrandissement, pixels carrés ou image 4:3, le rythme et les manettes ; les choix sont gardés
dans `~/.amiga-ports/ab3d2-tkg/display.properties`.

Dans le menu : **haut** et **bas** pour choisir, **ENTRÉE** pour valider, **ÉCHAP** pour
reculer.

Les touches sont celles d'origine et se changent toutes dans le menu (CONTROL OPTIONS). N'importe
quelle touche, clic ou bouton passe l'intro. Les lettres donnent la place des touches sur un clavier QWERTY : en AZERTY, WASD devient ZQSD.

| touche | action |
| --- | --- |
| **W** / **S** | avancer, reculer |
| flèches gauche et droite | tourner |
| **A** / **D** | pas de côté (ou **ALT** + gauche ou droite) |
| **MAJ GAUCHE** | courir |
| **CTRL** | tirer |
| **ESPACE** | sauter |
| **C** | s'accroupir |
| **F** | actionner — ouvre les portes |
| **-** / **=** / **;** | regarder en bas, en haut, droit devant |
| **L** | regarder derrière |
| **1**–**0**, **\** | choisir une arme, arme suivante |
| souris | tourner et lever ou baisser les yeux ; le bouton gauche tire, le droit change d'arme |
| **M**, **J** / **K** | souris (une seconde fois pour l'inverser), retour au clavier |
| **TAB**, **F1** / **F2**, pavé numérique | carte : montrer, zoomer, déplacer |
| **ENTRÉE** et **.** du pavé | vue pleine ou encadrée, viseur |
| **P**, **ÉCHAP** | pause, quitter le niveau |
| **F11** ou **ALT** + **ENTRÉE** | plein écran |
| **F12** | rendu suivant : pixels nets, lissé, lignes de balayage, écran cathodique |

Les manettes marchent dès qu'on les branche (Xbox, PlayStation, 8BitDo…) : stick ou croix pour
marcher et tourner, A pour tirer (et valider dans le menu), B pour actionner, X pour courir, Y
pour l'arme suivante, LB / RB pour les pas de côté, Select pour sauter, Start pour reculer dans le
menu.

Deux réglages d'éclairage, pour voir ce que le dégradé apporte : `-Psimple` éteint celui des
murs, `-Pflatshade` celui des sols.

```bash
./gradlew shot -Plevel=o -Pzone=55 -Pangle=7168 -Pframes=30 -Pout=une_image.png
./gradlew shot -Pshimmer=5       # la même image, en train de se dématérialiser
./gradlew menuShot -Pframes=120  # une image du menu (le texte n'arrive qu'à la 35e)
./gradlew play -Plevel=c         # la simulation seule, vue de dessus (au clavier)
```

---

## Empaqueter

```bash
./gradlew packageApp                    # Windows : build/jpackage/AlienBreed3D2-TKG/
./gradlew -p android assembleRelease    # Android : android/build/outputs/apk/release/
./gradlew -p android installDebug       # … ou une version de debug sur l'appareil branché
```

**Ni l'une ni l'autre ne contient la moindre donnée du jeu.** L'application Windows fait 152 Mo
— c'est le JRE embarqué — et l'APK environ **1,4 Mo**. Au premier lancement, l'écran commun
d'[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) (le logo du studio) cherche
les disquettes et propose de les importer.

La release Android se construit avec le plugin Android Gradle, comme les autres portages du
studio : `android/` compile le jeu commun de `src/` (sans la fenêtre, le son et les captures du
bureau) dans l'écran de jeu du kit, et l'activité de démarrage du kit passe en premier. La release
est signée si `android/keystore.properties` existe.

### Ce qui rend l'Android possible

Rien, dans le jeu, ne connaît sa plateforme. `render`, `sim`, `level` et `menu`
n'importent que `java.*` (`boot` y ajoute la lecture des disquettes du kit, en Java pur), et `view.Shell` prend une intention par image et rend un tampon
d'octets ; `view.KitGame` confie ce tampon à l'affichage
d'[amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit) et fait de sa manette logique l'intention du joueur. Il ne
reste à écrire, par plateforme, que trois choses :

| | Windows | Android |
| --- | --- | --- |
| montrer l'image | `KitWindow` du kit (OpenGL) | `GameScreen` du kit (OpenGL ES) |
| lire les commandes | clavier, manettes | pad tactile, manettes |
| pousser le son | `kit-audio-desktop` du kit | `kit-audio-android` du kit |

Sur Android, le pad tactile est celui du kit, commun à tous les portages du studio : une croix
ou un stick pour marcher et tourner, de gros boutons ronds à droite, habillés en console autour de
l'image.

---

## Vérifier

```bash
./gradlew checkAll               # les 54 tâches, d'un coup
```

Chacune se lance seule. Elles tombent en cinq familles.

**Le fichier et la simulation**

| tâche | ce qu'elle éprouve |
| --- | --- |
| `levelCheck` | les 16 niveaux, champ par champ |
| `defsCheck` | la base de liaison, champ par champ |
| `moveTest` `alienTest` `shotTest` | le déplacement, l'IA, le tir, sur les 16 niveaux |
| `moveCheck` | où `MoveObject` arrête, fait glisser, change de secteur |
| `animsCheck` | les portes et les ascenseurs, image par image |
| `objectLifeCheck` | la vie des objets : les quatre familles |
| `blastCheck` | le souffle d'une explosion : dégâts, reculs, flammes |
| `hitCheck` | le coup au but : qui une balle touche, et ce qu'elle lui laisse |
| `shootCheck` | le tir instantané : le dé de précision et le recul |
| `bitsCheck` | la gerbe de morceaux qu'une entité laisse en mourant |
| `worldTest` `gameTest` | la boucle **entière**, mille images sur chaque niveau |

**La mise en scène**

| tâche | ce qu'elle éprouve |
| --- | --- |
| `xformCheck` | la transformation de vue, point par point |
| `zoneOrderCheck` `zoneGraphCheck` | l'ordre de dessin des secteurs |
| `clipCheck` `edgePvsCheck` `visEdgesCheck` | la fenêtre de dessin, le PVS par arête, les ouvertures visibles |

**Les pixels**

| tâche | ce qu'elle éprouve |
| --- | --- |
| `wallCheck` `flatCheck` | la projection des murs, des sols et des plafonds |
| `wallPaintCheck` `gourWallPaintCheck` | le placage des murs, colonne par colonne |
| `flatPaintCheck` `gourFlatPaintCheck` | le placage des sols, tranche par tranche |
| `waterPaintCheck` `skyCheck` | l'eau animée et le ciel |
| `lightCheck` | l'éclairage, secteur par secteur et point par point |

**Les choses**

| tâche | ce qu'elle éprouve |
| --- | --- |
| `objXformCheck` `spriteOrderCheck` | la rotation et le tri des objets |
| `bitmapCheck` `bitmapPaintCheck` `bitmapLitCheck` | la pose et les pixels d'un sprite |
| `objAnimCheck` `alienAnimCheck` | l'apparence : ce qu'un pas d'animation donne à voir |
| `glareCheck` `brightRingsCheck` | le miroitement, et les anneaux de lumière en seize directions |
| `modelPointsCheck` `modelFacesCheck` `modelEdgesCheck` `modelPixelsCheck` | les modèles en relief, des points aux pixels |

**Le reste**

| tâche | ce qu'elle éprouve |
| --- | --- |
| `hudCheck` `gunHoldCheck` | le tableau de bord, et où l'arme se pose à chaque image |
| `paulaCheck` `musicCheck` | le moteur audio et le lecteur de musique, registre par registre |
| `shimmerCheck` | la dématérialisation, pixel par pixel — 1 966 080 pixels |
| `menuCheck` | le menu : bruit, fond, police, feu et palette — 274 688 octets |
| `introCheck` | l'intro de 1996 : ses 1 396 images et sa musique |
| `controlsCheck` | le jeu entier conduit par ses touches, sa souris et ses menus, de l'intro au retour au menu |
| `campaignTest` | la partie : la sortie, la mort, et ce qu'on emporte |

Les harnais de simulation acceptent `-Plevel=a` (ou `all`).

---

## Comment on vérifie

C'est la pièce maîtresse du projet, et elle mérite un mot.

Une conversion ne se prouve pas en la relisant. Elle se prouve **différentiellement**, en trois
temps :

1. une **sonde** est posée dans le portage littéral — quelques lignes qui relèvent ce que le code
   d'origine calcule vraiment, à l'endroit exact où il le calcule ;
2. un **extracteur**, dans le remake, fait tourner le portage et écrit le relevé en JSON ;
3. un **vérificateur**, ici, rejoue chaque cas sans mémoire plate et compare.

La comparaison n'est pas statistique : elle est **exacte**, champ par champ et pixel par pixel.
Un seul écart fait échouer la tâche.

Le corpus est construit pour mordre. On n'y met pas des valeurs commodes mais des **cas aux
bornes** : la distance où le tir bascule, l'angle où un mur disparaît, la graine qui donne
exactement la valeur limite. Plusieurs familles ont été soumises à une **campagne de mutation** —
on abîme volontairement le code converti, et toute mutation qui survit signale un trou du corpus,
qu'on bouche.

C'est ce procédé qui a mis au jour, dans le code d'origine, des choses qu'on ne trouve pas en
lisant : une multiplication de mots qui déborde dans le filtre de visée verticale, un point
représentatif de modèle qui désigne un rang hors du modèle et lit ce que l'objet précédent a
laissé dans la table de travail, un drapeau de vue inversé. Aucune n'est corrigée : **on porte ce
que le jeu fait, pas ce qu'il aurait dû faire.**

---

## Les données

Rien n'est inventé, et rien d'exécutable n'est fourni. Tout vient des disquettes du joueur.

- les disquettes — les niveaux et `Includes/test.lnk` viennent des images `.adf`, **lues
  directement** : les disquettes 3, 2 et 5 sont montées en mémoire dans cet ordre, les fichiers
  `=SB=` dépaquetés au passage, les noms insensibles à la casse comme sous AmigaDOS. Rien n'est
  extrait sur le disque. Elles sont cherchées dans `-Dab3d2.adf=…`,
  `~/.amiga-ports/ab3d2-tkg/adf`, `adf/` et `../adf`.
- les tables que l'assembleur incorporait à l'exécutable sont lues dans le programme `TKG` de la
  disquette 3, dépaqueté en mémoire (`boot/ProgramTables`). La table de sinus en fait partie, et
  on la **lit** plutôt que de la recalculer : les trajectoires dépendent de ses arrondis. Le dépôt
  ne note que leurs positions (`data/ab3d2/full/tkg-exe.properties`, et
  `intro-exe.properties` pour l'intro, qui est un programme à part), sans aucun de leurs octets.

Le corpus de référence est celui qu'extrait le remake (`../ab3d2-tkg-rebirth/assets`, ou
`-Pref=<dossier>`). Si la lecture **sans mémoire plate**
retrouve les mêmes valeurs, c'est que la conversion est juste.

---

## Construire

JDK 21, Gradle, et `amiga-port-kit` cloné à côté du dossier du projet — Gson ne sert qu'aux vérificateurs.

```bash
./gradlew build
./gradlew game
```

Pour l'APK, il faut en plus un SDK Android (trouvé par `ANDROID_HOME`, ou à son emplacement
habituel) avec des *build-tools* et une plateforme installés. Le code vise l'**API 26**
(Android 8) : la lecture des données passe par `java.nio.file`, que le système n'expose qu'à
partir de là.

---

## Mentions légales et données du jeu

### Implémentation indépendante du moteur

Ce projet est une réimplémentation indépendante du moteur d'*Alien Breed 3D II : The Killing Grounds*, conçue pour reproduire le comportement du jeu d'origine sur les plateformes modernes.

Le moteur a été développé à partir du code source d'origine (assembleur 68000 et C), tel qu'il est publié dans [mheyer32/alienbreed3d2](https://github.com/mheyer32/alienbreed3d2), par analyse technique et tests de compatibilité. Ce code source n'est pas inclus dans ce dépôt : il est converti en Java.

### Fichiers du jeu d'origine

Ce projet nécessite des fichiers du jeu d'origine, les images de disquettes Amiga (ADF) du jeu, pour fonctionner.

**Les fichiers du jeu d'origine ne sont pas inclus dans ce projet.**

Chaque utilisateur doit se procurer et fournir ses propres fichiers de jeu auprès d'une source légalement autorisée. Avant de télécharger ou d'utiliser ce moteur, l'utilisateur doit confirmer qu'il possède une copie du jeu d'origine obtenue légalement.

Au premier lancement, le jeu demande à l'utilisateur ses propres images de disquettes ; il ne les télécharge jamais. Ni le dépôt, ni le paquet Windows, ni l'APK ne contiennent de données du jeu. Les captures d'écran de ce README servent seulement à illustrer le projet. Les tables que l'assembleur incorporait à l'exécutable sont lues sur la disquette du joueur ; le dépôt ne note que leurs positions.

Eloane Studio n'héberge, ne distribue ni ne fournit de copies non autorisées de données de jeu protégées par le droit d'auteur.

### Droits d'auteur et marques

Les noms, marques, graphismes, musiques et autres éléments propriétaires d'*Alien Breed 3D II : The Killing Grounds* restent la propriété de leurs titulaires respectifs (Team17).

Ce projet est une implémentation indépendante et non officielle ; il n'est ni affilié, ni approuvé, ni soutenu par les développeurs ou les éditeurs du jeu d'origine.

Ce projet est strictement non commercial. Si un ayant droit souhaite son retrait, il suffit d'ouvrir une *issue* ou de contacter l'auteur.

### Préservation

Ce projet a pour but de préserver le comportement technique et l'expérience de jeu des jeux vidéo classiques, tout en les rendant accessibles sur les systèmes modernes.

Le moteur est fourni à des fins de compatibilité, de préservation et d'éducation.

### Crédits

Jeu d'origine : **Team17** (1996), moteur d'Andy Clitheroe et al. Sources ASM/C de référence : [mheyer32/alienbreed3d2](https://github.com/mheyer32/alienbreed3d2). Conversion Java : **Guillaume Monet**, [Eloane Studio](https://studio.eloane.fr/). Écran de démarrage, lecture et téléchargement des disquettes : [amiga-port-kit](https://github.com/guillaumemonet/amiga-port-kit).
