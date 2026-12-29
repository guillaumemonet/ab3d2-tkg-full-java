package fr.eloane.ab3d2.full.android;

import fr.eloane.ab3d2.full.Data;
import fr.eloane.ab3d2.full.boot.AdfVolume;
import fr.eloane.ab3d2.full.view.KitGame;
import fr.eloane.ab3d2.full.view.Shell;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import fr.eloane.kit.audio.Speaker;
import fr.eloane.kit.audio.android.AndroidAudio;
import fr.eloane.kit.data.DiskSet;
import fr.eloane.kit.display.Button;
import fr.eloane.kit.display.TouchKey;
import fr.eloane.kit.display.android.GameScreen;
import fr.eloane.kit.launcher.android.PortDisks;
import fr.eloane.kit.launcher.android.PortLauncherActivity;
import fr.eloane.kit.net.android.MulticastHold;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * LE JEU SUR UN TELEPHONE : l'ecran du kit, et {@link KitGame} — le meme que sur l'ordinateur.
 *
 * <p>Cette classe ne contient pas une ligne de jeu. Tout le jeu est dans le code commun, celui-la
 * meme qui tourne sur l'ordinateur et qui a ete verifie contre le portage litteral ; l'image, le
 * rythme de cinquante images par seconde, le pad tactile et les manettes sont ceux du kit du
 * studio (amiga-port-kit, {@link GameScreen}), communs a tous ses portages.
 *
 * <p>Le pad tactile est habille en console autour de l'image (Amiga 1200 par defaut, les autres
 * themes dans les Options) : la croix ou le stick a gauche avance, recule et tourne ; a droite
 * FIRE tire, USE actionne, RUN court et WEAPON passe a l'arme suivante ; sous la croix, STEP L
 * et JUMP ; sous les boutons, STEP R et ESC (reculer dans le menu,
 * quitter le niveau). Le bouton OPTIONS ouvre
 * l'ecran des reglages par-dessus le jeu, que RETOUR referme.
 */
public final class GameActivity extends Activity {

    /** Le pad tactile, sur les boutons de la manette logique (voir {@link KitGame}). */
    private static final List<TouchKey> TOUCHES = List.of(
            TouchKey.action(Button.FIRE, "FIRE"),
            TouchKey.action(Button.FIRE2, "USE"),
            TouchKey.action(Button.X, "RUN"),
            TouchKey.action(Button.Y, "WEAPON"),
            TouchKey.top(Button.L, "STEP L", TouchKey.Place.TOP_LEFT),
            TouchKey.top(Button.SELECT, "JUMP", TouchKey.Place.TOP_LEFT),
            TouchKey.top(Button.R, "STEP R", TouchKey.Place.TOP_RIGHT),
            TouchKey.top(Button.START, "ESC", TouchKey.Place.TOP_RIGHT));

    private FrameLayout racine;
    private GameScreen ecran;
    private KitGame jeu;
    private Speaker son;
    private boolean actif;

    @Override
    protected void onCreate(Bundle etat) {
        super.onCreate(etat);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        racine = new FrameLayout(this);
        racine.setBackgroundColor(Color.BLACK);
        setContentView(racine);
        plongee();

        // Les disquettes ont ete trouvees par le lanceur commun (PortLauncherActivity,
        // amiga-port-kit). Processus recree directement sur le jeu, disquettes effacees
        // entre-temps : retour au lanceur.
        DiskSet disques = PortDisks.get(this);
        for (String id : AdfVolume.MOUNT_ORDER) {
            if (disques.disk(id).isEmpty()) {
                startActivity(new Intent(this, PortLauncherActivity.class));
                finish();
                return;
            }
        }

        // Ce que le jeu ECRIT (reglages, sauvegardes), dans l'espace prive de l'application.
        Path dossier = getFilesDir().toPath();
        System.setProperty("ab3d2.save", dossier.resolve("run").toString());

        TextView message = new TextView(this);
        message.setText("Chargement...");
        message.setTextColor(Color.rgb(140, 220, 160));
        message.setTextSize(18);
        message.setGravity(Gravity.CENTER);
        racine.addView(message);
        new Thread(() -> amorcer(disques, message), "amorcage").start();
    }

    /**
     * Les donnees, avant le jeu : les disquettes trouvees par le lanceur commun, montees en
     * memoire (depaquetees, fusionnees dans l'ordre 3, 2, 5). Rien n'est extrait. Le montage
     * prend un instant : il a son propre fil, celui de l'interface doit rester libre.
     */
    private void amorcer(DiskSet disques, TextView message) {
        try {
            Data.useMedia(AdfVolume.mount(disques));
        } catch (IOException e) {
            runOnUiThread(() -> message.setText("Disquettes illisibles : " + e.getMessage()));
            return;
        }
        Speaker sortie = AndroidAudio.open();
        Shell shell = new Shell(() -> sortie);
        shell.radio(() -> new MulticastHold(this));     // sinon la radio jette les appels de l'autre joueur
        shell.music(true);
        shell.openSound();
        shell.playIntro();
        runOnUiThread(() -> jouer(shell, sortie));
    }

    private void jouer(Shell shell, Speaker sortie) {
        if (isFinishing() || isDestroyed()) {
            sortie.close();
            return;
        }
        son = sortie;
        son.pause(!actif);
        jeu = new KitGame(shell, null);
        ecran = new GameScreen(this, jeu, KitGame.GEOMETRY, TOUCHES);
        // Un clavier branche : ESPACE tire, F actionne, CTRL court, ECHAP recule.
        ecran.input().bind(KeyEvent.KEYCODE_SPACE, Button.FIRE)
                .bind(KeyEvent.KEYCODE_ENTER, Button.FIRE)
                .bind(KeyEvent.KEYCODE_F, Button.FIRE2)
                .bind(KeyEvent.KEYCODE_CTRL_LEFT, Button.X)
                .bind(KeyEvent.KEYCODE_ESCAPE, Button.START);
        racine.removeAllViews();
        racine.addView(ecran.view());
        if (!actif) {
            ecran.onPause();
        }
        plongee();
    }

    /**
     * PLEIN ECRAN, pour de bon : sans la barre de NAVIGATION, qui mangerait un bon centimetre
     * sur le cote, precisement la ou le pouce cherche les boutons. Les barres reviennent d'un
     * glissement depuis le bord, puis repartent d'elles-memes.
     */
    @SuppressWarnings("deprecation") // la seule facon commune a Android 8 et aux suivants
    private void plongee() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN);
    }

    /** Les barres reviennent des qu'on quitte et revient : on replonge. */
    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) {
            plongee();
        }
    }

    @Override
    protected void onPause() {
        actif = false;
        if (son != null) {
            son.pause(true);
        }
        if (ecran != null) {
            ecran.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        actif = true;
        if (son != null) {
            son.pause(false);
        }
        if (ecran != null) {
            ecran.onResume();
        }
        plongee();
    }

    @Override
    protected void onDestroy() {
        if (son != null) {
            son.close();
        }
        super.onDestroy();
    }

    /**
     * Le bouton RETOUR referme d'abord l'ecran des Options ; en jeu, il ne fait rien (on ne
     * quitte pas par megarde) ; dans le menu, il quitte.
     */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (ecran != null && ecran.onBack()) {
            return;
        }
        if (jeu != null && jeu.shell().mode() != Shell.Mode.MENU) {
            return;
        }
        super.onBackPressed();
    }

    /** Clavier et manettes : a l'ecran des Options quand il est ouvert, sinon au pad du kit. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (ecran == null) {
            return super.dispatchKeyEvent(e);
        }
        if (ecran.optionsOpen()) {
            return ecran.onKey(e);
        }
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            return super.dispatchKeyEvent(e);
        }
        return ecran.onKey(e) || super.dispatchKeyEvent(e);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        return ecran != null && ecran.onMotion(e) || super.dispatchGenericMotionEvent(e);
    }
}
