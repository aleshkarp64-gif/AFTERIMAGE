package ui;

import game.*;
import data.Database;
import javafx.application.Platform;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.File;
import java.nio.file.*;
import java.util.*;
import javafx.stage.Stage;
import static game.Game.*;
import static ui.Sound.Tone.*;

/** Снимки тестовой копии через JavaFX. Не входит в игру. */
public class Preview {
    static void save(Main app,String name) throws Exception {
        save(app.canvas.snapshot(null,null),name);
    }

    static void save(javafx.scene.image.WritableImage picture,String name) throws Exception {
        int w=(int)picture.getWidth(), h=(int)picture.getHeight();
        BufferedImage file=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        var reader=picture.getPixelReader();
        for (int y=0;y<h;y++) for (int x=0;x<w;x++)
            file.setRGB(x,y,reader.getArgb(x,y));
        ImageIO.write(file,"png",new File("build/survival-2.3.2/"+name+".png"));
    }

    static void advance(Main app,int count) {
        for (int i=0;i<count;i++) app.update();
    }

    static void frozen(Main app,byte[] before,String page) throws Exception {
        if (!page.equals(app.page) || !Arrays.equals(before,Snapshot.write(app.game)))
            throw new AssertionError("expected frozen "+page+" at frame "+app.frame);
    }

    static void pauseCheck(Main app) throws Exception {
        byte[] before=Snapshot.write(app.game);
        key(app,KeyCode.ESCAPE);
        advance(app,5);
        app.draw(); save(app,"Tear");
        advance(app,7);
        app.draw(); save(app,"PauseLine");
        advance(app,24);
        app.draw(); save(app,"Pause");
        frozen(app,before,"PAUSE");
        if (app.saveError) throw new AssertionError("pause save");

        key(app,KeyCode.UP);
        key(app,KeyCode.ENTER);
        frozen(app,before,"MENU");
        key(app,KeyCode.ENTER);
        advance(app,90);
        frozen(app,before,"COUNTDOWN");
        app.focusLost();
        frozen(app,before,"PAUSE");
        key(app,KeyCode.ESCAPE);
        advance(app,155);
        frozen(app,before,"COUNTDOWN");
        key(app,KeyCode.ESCAPE);
        advance(app,30);
        frozen(app,before,"PAUSE");
        app.click(288,3*(Screen.PAUSE_OPTIONS+7));
        key(app,KeyCode.SPACE);
        advance(app,10);
        for (int i=3;i>=1;i--) {
            frozen(app,before,"COUNTDOWN");
            app.draw(); save(app,"Count"+i);
            advance(app,i==1 ? 49 : 60);
        }
        frozen(app,before,"COUNTDOWN");
        app.update();
        frozen(app,before,"PLAY");
        app.update();
        if (app.game.ticks!=41+1 || app.game.player()!=Game.center(app.level.start+3)-6*Game.STRIDE)
            throw new AssertionError("auto motion after resume");
        app.click(552,24);
        advance(app,25);
        key(app,KeyCode.ENTER);
        key(app,KeyCode.RIGHT);
        advance(app,180);
        if (!app.page.equals("PLAY") || app.game.ticks!=42) throw new AssertionError("pause icon");
        advance(app,18);
        if (app.game.player()!=Game.center(app.level.start+4-Level.WIDTH))
            throw new AssertionError("turn selected during countdown");
    }

    static void key(Main app, KeyCode code) {
        app.press(code);
        app.held.remove(code);
    }

    static void button(Main app,KeyCode code,boolean down) {
        var event=new KeyEvent(down ? KeyEvent.KEY_PRESSED : KeyEvent.KEY_RELEASED,"","",code,false,false,false,false);
        app.canvas.getScene().getRoot().fireEvent(event);
    }

    static void backToMaps(Main app) {
        key(app,KeyCode.ESCAPE);
        key(app,KeyCode.UP);
        key(app,KeyCode.ENTER);
        key(app,KeyCode.DOWN);
        key(app,KeyCode.ENTER);
        if (!app.page.equals("MAPS")) throw new AssertionError("map selector from pause");
    }

    // Выбор карты Enter или мышью только запоминает арену и возвращает в меню на пункт «Играть».
    static void chosen(Main app,Level.Theme theme) {
        if (!app.page.equals("MENU") || app.selected!=0 || app.level.theme!=theme)
            throw new AssertionError("map choice returns to menu: "+theme);
    }

    static void mapsAndKeys(Main app) throws Exception {
        key(app,KeyCode.DOWN);
        key(app,KeyCode.ENTER);
        key(app,KeyCode.RIGHT);
        app.draw(); save(app,"Maps");
        key(app,KeyCode.ENTER);
        chosen(app,Level.Theme.REEF);
        if (app.game!=null || !app.checkpoints.isEmpty()) throw new AssertionError("choosing a map must not start a run");
        app.draw(); save(app,"MenuReef");
        key(app,KeyCode.ENTER);
        if (!app.page.equals("PLAY") || app.game.level.theme!=Level.Theme.REEF) throw new AssertionError("reef via play");
        key(app,KeyCode.D);
        advance(app,20);
        var reef=Snapshot.write(app.game);
        backToMaps(app);
        app.click(48,21);
        if (!app.page.equals("MENU")) throw new AssertionError("map picker back");
        app.click(240,345);
        if (!app.page.equals("MAPS")) throw new AssertionError("map picker via mouse");
        app.click(150,360);
        chosen(app,Level.Theme.FORGE);
        key(app,KeyCode.ENTER);
        key(app,KeyCode.W);
        advance(app,48);
        button(app,KeyCode.A,true);
        button(app,KeyCode.UP,true);
        advance(app,84);
        button(app,KeyCode.UP,false);
        button(app,KeyCode.A,false);
        if (app.game.player()!=Game.center(2*Level.WIDTH+1)) throw new AssertionError("held across five blocked openings");
        backToMaps(app);
        app.click(420,370);
        chosen(app,Level.Theme.ORBIT);
        key(app,KeyCode.ENTER);
        key(app,KeyCode.S);
        advance(app,37);
        backToMaps(app);
        key(app,KeyCode.W);
        app.draw(); save(app,"MapResume");
        key(app,KeyCode.ENTER);
        chosen(app,Level.Theme.REEF);
        key(app,KeyCode.ENTER);
        frozen(app,reef,"COUNTDOWN");
        key(app,KeyCode.W);
        key(app,KeyCode.A);
        advance(app,180);
        frozen(app,reef,"PLAY");
        advance(app,28);
        if (app.game.player()!=Game.center(app.level.start+1-Level.WIDTH)) throw new AssertionError("countdown pair");
        backToMaps(app);
        key(app,KeyCode.LEFT);
        key(app,KeyCode.ENTER);
        chosen(app,Level.Theme.CLASSIC);
        key(app,KeyCode.ENTER);
        if (!app.page.equals("PLAY")) throw new AssertionError("classic");
        button(app,KeyCode.D,true);
        button(app,KeyCode.W,true);
        button(app,KeyCode.D,true); // Повтор ОС не должен отнять поворот.
        button(app,KeyCode.W,false);
        advance(app,24);
        button(app,KeyCode.D,false);
        if (app.game.player()!=Game.center(app.level.start+1-Level.WIDTH)) throw new AssertionError("D+W within frame");
        app.game=new Game(app.level,42);
        button(app,KeyCode.RIGHT,true);
        advance(app,20);
        button(app,KeyCode.W,true);
        button(app,KeyCode.W,false);
        advance(app,28);
        button(app,KeyCode.RIGHT,false);
        if (app.game.player()!=Game.center(app.level.start+3-Level.WIDTH)) throw new AssertionError("early tap while held");
        app.game=new Game(app.level,42);
        key(app,KeyCode.D);
        advance(app,5);
        key(app,KeyCode.W);
        key(app,KeyCode.LEFT);
        advance(app,31);
        if (app.game.player()!=Game.center(app.level.start-Level.WIDTH)) throw new AssertionError("two quick corners");
        System.out.println("JavaFX: map choice returns to menu, play starts only from the menu, mouse, keys, repeats, early taps OK");
    }

    // Esc в главном меню и крестик окна открывают окно «Выйти из игры?».
    static void quitDialog(Main app) throws Exception {
        key(app,KeyCode.ESCAPE);
        if (!app.quitting || app.quitChoice!=0 || !app.page.equals("MENU")) throw new AssertionError("Esc in menu asks first");
        app.frame+=20;
        app.draw(); save(app,"Quit");
        key(app,KeyCode.RIGHT);
        if (app.quitChoice!=1) throw new AssertionError("choice yes");
        key(app,KeyCode.LEFT);
        if (app.quitChoice!=0) throw new AssertionError("choice no");
        key(app,KeyCode.ENTER);
        if (app.quitting || !app.page.equals("MENU")) throw new AssertionError("no keeps the game open");
        key(app,KeyCode.ESCAPE);
        key(app,KeyCode.ESCAPE);
        if (app.quitting) throw new AssertionError("Esc closes the dialog");
        app.askQuit();
        app.hover(3*130,3*(Screen.QUIT_BUTTONS+6));
        if (app.quitChoice!=1) throw new AssertionError("mouse over yes");
        app.click(3*60,3*(Screen.QUIT_BUTTONS+6));
        if (app.quitting) throw new AssertionError("click on no");
        System.out.println("JavaFX: exit dialog by Esc, keys and mouse OK");
    }

    static void fullScreen(Main app) {
        key(app,KeyCode.F11);
        if (!app.stage.isFullScreen() || !app.toast.startsWith("F11")) throw new AssertionError("F11 full screen");
        key(app,KeyCode.ESCAPE);
        if (!app.stage.isFullScreen()) throw new AssertionError("Esc must not leave full screen");
        key(app,KeyCode.ESCAPE);
        key(app,KeyCode.F11);
        if (app.stage.isFullScreen() || app.quitting) throw new AssertionError("F11 back to window");
        System.out.println("JavaFX: F11 toggles full screen, Esc keeps it OK");
    }

    static void records(Main app) throws Exception {
        if (!app.page.equals("RECORDS") || app.recordsAt!=0 || app.recordStats.count()!=2) throw new AssertionError("records");
        app.draw(); save(app,"Records");
        key(app,KeyCode.RIGHT);
        if (app.recordsAt!=1 || app.recordStats.count()!=0 || app.level.theme!=Level.Theme.CLASSIC)
            throw new AssertionError("records of the next map");
        app.draw(); save(app,"RecordsReef");
        key(app,KeyCode.LEFT);
        app.click(3*70,3*33);
        if (app.recordsAt!=3) throw new AssertionError("left arrow by mouse");
        app.click(3*120,3*33);
        if (app.recordsAt!=0 || app.recordStats.count()!=2) throw new AssertionError("right arrow by mouse");
        System.out.println("JavaFX: records switch maps by keys and mouse OK");
    }

    static void arenas(Main app) throws Exception {
        for(Level level:app.levels) {
            Game run=new Game(level,57);
            for (int i=0;i<216;i++)
                run.tick(switch(i) {case 0,48 -> 1; case 24,180 -> -15; case 84 -> 15; case 120 -> -1; default -> 0;});
            app.screen.begin(216, level);
            app.screen.play(run);
            app.canvas.getGraphicsContext2D().drawImage(app.screen.image(),0,0,576,576);
            save(app,level.theme.name());
        }
    }

    // Снимок первого момента каждого события на длинном маршруте.
    static void moment(Main app,Set<String> done) throws Exception {
        Game g=app.game;
        var l=g.hazards.laser;
        String name=switch (g.ticks) {
            case 216 -> "Arena";
            case 396 -> "SpikesWarning";
            case 444 -> "SpikesRising";
            case 492 -> "Spikes";
            case 624 -> "SpikesFalling";
            case 1524 -> "Wave2";
            case 1860 -> "LaserWarning";
            case 3540 -> "Wave3";
            case 4524 -> "Wave4";
            case 12744 -> "Wave9";
            default -> null;
        };
        boolean aiming=false, sprint=false;
        for (var h:g.hazards.hunters) {
            if (h.aim==20) aiming=true;
            if (h.running() && h.stepsLeft>=8) sprint=true;
        }
        if (name==null) {
            if (l!=null && l.age==l.warning+2) name=l.diagonal ? "Diagonal" : "Laser";
            else if (l != null && l.diagonal && l.remaining() == 1) name="DiagonalLast";
            else if (l!=null && l.diagonal && l.age==l.warning-30) name="DiagonalWarning";
            else if (g.hurt==30) name=done.contains("Damage") ? "Damage2" : "Damage";
            else if (g.heal==76) name=g.wave()==6 ? "Heal5" : "Heal10";
            else if (g.boostCell>=0 && g.boostLeft==BOOST_LIFE-20) name=g.boostKind==SHIELD ? "BoostShield" : "BoostSpeed";
            else if (g.armor && g.boostFlash==FLASH-20) name="Armor";
            else if (g.guardHit==28) name="GuardBreak";
            else if (g.speedBoost==SPEED_TIME-40) name="Speed";
            else if (aiming) name="Dash";
            else if (sprint) name="Sprint";
            else if (g.trail.containsValue(g.ticks+84)) name="Trap";
        }
        if (name!=null && done.add(name)) {
            app.draw();
            save(app,name);
        }
    }

    /** Проверяем, к каким событиям привязаны ноты, без звука на колонках. */
    static class Signals extends Sound {
        final List<Tone> notes = new ArrayList<>();
        Signals() { super(null, false); }

        @Override void play(Tone tone) {
            if (enabled()) notes.add(tone);
        }

        void expect(Tone... expected) {
            if (!notes.equals(List.of(expected))) {
                throw new AssertionError("expected " + List.of(expected) + ", got " + notes);
            }
            notes.clear();
        }
    }

    static void audioInput() throws Exception {
        try (var signals = new Signals()) {
            Main app = new Main(signals);
            app.levels = Level.loadAll();
            app.level = app.levels.getFirst();
            app.canvas.setWidth(192);
            app.canvas.setHeight(192);
            app.hover(80, 100);
            app.hover(86, 100);
            app.hover(117, 101);
            app.hover(80, 118);
            signals.expect(MOVE, MOVE);
            app.click(80, 118);
            app.hover(130, 56);
            app.hover(130, 62);
            app.click(130, 62);
            signals.expect(MAPS, MOVE, SELECT_MAP);
            key(app, KeyCode.DOWN);
            key(app, KeyCode.ENTER);
            key(app, KeyCode.LEFT);
            key(app, KeyCode.ENTER);
            signals.expect(MOVE, MAPS, MOVE, SELECT_MAP);

            app.click(80, 133);
            app.hover(50, 31);
            app.click(50, 31);
            key(app, KeyCode.RIGHT);
            key(app, KeyCode.ESCAPE);
            signals.expect(RECORDS, MOVE, PAGE, PAGE, BACK);
            app.click(80, 150);
            app.click(95, 183);
            signals.expect(HELP, BACK);
            app.click(80, 169);
            signals.expect(SETTINGS);
            app.click(80, 84);
            signals.expect(SETTINGS);
            key(app, KeyCode.M);
            app.hover(80, 120);
            signals.expect();
            app.click(70, 152);
            key(app, KeyCode.ESCAPE);
            key(app, KeyCode.ESCAPE);
            signals.expect(UNMUTE, BACK, BACK);
            key(app, KeyCode.ESCAPE);
            app.hover(120, 118);
            app.hover(125, 118);
            app.click(60, 118);
            signals.expect(ASK_QUIT, MOVE, CANCEL);

            app.click(80, 100);
            app.hover(181, 8);
            app.click(181, 8);
            app.hover(90, 73);
            app.click(90, 73);
            signals.expect(START, MOVE, PAUSE, MOVE, THREE);
            for (var tone : List.of(TWO, ONE, GO)) {
                advance(app, 59);
                signals.expect();
                app.update();
                signals.expect(tone);
            }
            key(app, KeyCode.ESCAPE);
            key(app, KeyCode.ESCAPE);
            signals.expect(PAUSE, THREE);
            advance(app, 37);
            app.focusLost();
            advance(app, 200);
            signals.expect();
            key(app, KeyCode.R);
            signals.expect(RETRY);
            turns(app, signals);
            app.game = new Game(app.level, 42);
            app.canvas.setWidth(576);
            app.canvas.setHeight(576);
            app.game.ticks = 5 * WAVE - 1;
            app.game.lives = 2;
            app.update();
            signals.expect(REWARD);
            if (app.game.heal != REWARD_FLASH || app.game.echoFlash != REWARD_FLASH)
                throw new AssertionError("combined wave reward");
            advance(app, 18);
            app.draw();
            save(app, "HealAndEcho");
            System.out.println("Menu audio: mouse/key actions, one cue per hover, mute, pause, exact countdown, reward OK");
        }
    }

    static void turns(Main app, Signals signals) throws Exception {
        app.game = new Game(app.level, 42);
        app.press(KeyCode.D);
        advance(app, 5);
        app.press(KeyCode.D);
        app.held.remove(KeyCode.D);
        key(app, KeyCode.RIGHT);
        key(app, KeyCode.W);
        advance(app, 7);
        signals.expect();                 // Старт, удержание, повтор и очередь.
        app.update();
        signals.expect(UP);               // Первый шаг за угол.
        key(app, KeyCode.W);
        advance(app, 3);
        signals.expect();
        key(app, KeyCode.S);
        signals.expect();
        app.update();
        signals.expect(DOWN);             // Разворот между клетками.
        app.game = new Game(app.level, 42);
        key(app, KeyCode.D);
        advance(app, 24);
        key(app, KeyCode.W);
        advance(app, 12);
        signals.expect();                 // В первом центре стена.
        app.update();
        signals.expect(UP);               // Во втором проход.
        app.game = new Game(app.level, 42);
        key(app, KeyCode.D);
        advance(app, 13);
        key(app, KeyCode.W);
        app.update();
        signals.expect();                 // Коррекция на один пиксель.
        app.update();
        signals.expect(UP);
        app.game = new Game(app.level, 42);
        key(app, KeyCode.D);
        advance(app, 90);
        key(app, KeyCode.D);
        advance(app, 5);
        signals.expect();                 // Стена и остановка.
        app.game = new Game(app.level, 42);
        app.game.speedBoost = SPEED_TIME;
        key(app, KeyCode.W);
        advance(app, 4);
        key(app, KeyCode.A);
        key(app, KeyCode.S);
        advance(app, 4);
        signals.expect();
        advance(app, 9);
        signals.expect(LEFT, DOWN);        // Два угла с ускорением.
        key(app, KeyCode.ESCAPE);
        key(app, KeyCode.ESCAPE);
        key(app, KeyCode.RIGHT);
        advance(app, Main.COUNTDOWN);
        signals.expect(PAUSE, THREE, TWO, ONE, GO);
        advance(app, 8);
        signals.expect(RIGHT);
        app.game = new Game(app.level, 42);
        key(app, KeyCode.D);
        advance(app, DELAY);
        key(app, KeyCode.SPACE);
        key(app, KeyCode.A);
        advance(app, 3);
        signals.expect(REWIND);
        System.out.println("Turns: only real corners/reversals, buffered turns, wall, late correction, speed, countdown, rewind OK");
    }

    static void testSettings() throws Exception {
        String home = System.getProperty("user.home");
        System.setProperty("user.home", new File("build/survival-2.3.2/vol-" + System.nanoTime()).getAbsolutePath());
        var app = new Main(new Sound(null, false));
        Stage stage = new Stage();
        stage.setOpacity(0);
        app.start(stage);
        app.canvas.setWidth(576);
        app.canvas.setHeight(576);
        key(app, KeyCode.UP);
        app.draw(); save(app, "MenuSettings");
        key(app, KeyCode.ENTER);
        if (!app.page.equals("SETTINGS")) throw new AssertionError("settings from menu");
        app.draw(); save(app, "Categories");
        key(app, KeyCode.ENTER);
        if (!app.page.equals("SOUNDS")) throw new AssertionError("choose sounds");
        app.draw(); save(app, "SettingsDefault");
        key(app, KeyCode.LEFT);
        key(app, KeyCode.S);
        app.click(3 * 21, 3 * 71);
        if (app.sound.volume(Sound.Channel.MENU) != 95) throw new AssertionError("left arrow");
        app.click(3 * 170, 3 * 71);
        if (app.sound.volume(Sound.Channel.MENU) != 100) throw new AssertionError("right arrow");
        app.click(3 * 84, 3 * 76);
        app.beginDrag(3 * 156, 3 * 103);
        app.drag(-12);
        if (app.sound.volume(Sound.Channel.EFFECTS) != 0) throw new AssertionError("drag below zero");
        app.drag(645);
        if (app.sound.volume(Sound.Channel.EFFECTS) != 100) throw new AssertionError("drag above max");
        app.drag(3 * 126);
        app.endDrag();
        key(app, KeyCode.DOWN);
        app.click(3 * 108, 3 * 130);
        byte[] pcm = new byte[22050];
        app.sound.render(pcm);
        if (app.sound.render(pcm) != pcm.length) throw new AssertionError("music preview");
        advance(app, 40);
        app.draw(); save(app, "Settings");
        advance(app, 440);
        if (app.sound.render(pcm) != pcm.length) throw new AssertionError("menu music after preview");
        key(app, KeyCode.ENTER);
        app.focusLost();
        if (app.sound.render(pcm) != 0) throw new AssertionError("preview on focus loss");
        testLevels(app);
        app.click(3 * 144, 3 * 154);
        if (!app.page.equals("SETTINGS")) throw new AssertionError("back from sounds");
        app.click(3 * 88, 3 * 116);
        if (!app.page.equals("MENU") || app.selected != 4) throw new AssertionError("back to menu");
        key(app, KeyCode.DOWN);
        key(app, KeyCode.ENTER);
        key(app, KeyCode.D);
        advance(app, 5);
        byte[] snapshot = Snapshot.write(app.game);
        if (app.sound.render(pcm) != pcm.length) throw new AssertionError("play music");
        key(app, KeyCode.ESCAPE);
        advance(app, 30);
        app.sound.render(pcm);
        if (app.sound.render(pcm) != 0) throw new AssertionError("music on pause");
        app.click(3 * 88, 3 * 106);
        advance(app, 60);
        frozen(app, snapshot, "SETTINGS");
        key(app, KeyCode.DOWN);
        key(app, KeyCode.ENTER);
        frozen(app, snapshot, "LANGUAGE");
        app.draw(); save(app, "Language");
        app.click(3 * 80, 3 * 100);
        frozen(app, snapshot, "SETTINGS");
        if (!app.screen.english || app.selected != 1) throw new AssertionError("English by mouse");
        key(app, KeyCode.UP);
        key(app, KeyCode.ENTER);
        frozen(app, snapshot, "SOUNDS");
        key(app, KeyCode.M);
        app.draw(); save(app, "SettingsMuted");
        key(app, KeyCode.ESCAPE);
        key(app, KeyCode.ESCAPE);
        frozen(app, snapshot, "PAUSE");
        if (app.selected != 2) throw new AssertionError("return to pause");
        stage.close();
        app.stop();
        var second = new Main(new Sound(null, false));
        Stage window = new Stage();
        window.setOpacity(0);
        second.start(window);
        testLevels(second);
        if (!second.screen.english) throw new AssertionError("language retained");
        if (second.sound.enabled()) throw new AssertionError("mute retained");
        key(second, KeyCode.M);
        testLevels(second);
        key(second, KeyCode.ENTER);
        frozen(second, snapshot, "COUNTDOWN");
        advance(second, Main.COUNTDOWN);
        frozen(second, snapshot, "PLAY");
        if (second.sound.render(pcm) != pcm.length) throw new AssertionError("resume music");
        backToMaps(second);
        key(second, KeyCode.RIGHT);
        if (second.displayedLevel().theme != Level.Theme.REEF || second.level.theme != Level.Theme.CLASSIC)
            throw new AssertionError("map preview must be temporary");
        key(second, KeyCode.ENTER);
        chosen(second, Level.Theme.REEF);
        key(second, KeyCode.DOWN);
        key(second, KeyCode.DOWN);
        key(second, KeyCode.ENTER);
        key(second, KeyCode.RIGHT);
        if (second.displayedLevel().theme != Level.Theme.FORGE || second.level.theme != Level.Theme.REEF)
            throw new AssertionError("record preview must be temporary");
        key(second, KeyCode.ESCAPE);
        if (second.displayedLevel().theme != Level.Theme.REEF) throw new AssertionError("selected map restored");
        key(second, KeyCode.UP);
        key(second, KeyCode.ENTER);
        key(second, KeyCode.DOWN);
        key(second, KeyCode.ENTER);
        key(second, KeyCode.UP);
        key(second, KeyCode.ENTER);
        if (second.screen.english) throw new AssertionError("switch back to Russian by keyboard");
        window.close();
        second.stop();
        try (var db = Database.openProfile(Path.of(System.getProperty("user.home"), ".afterimage"))) {
            if (db.setting("LANGUAGE", -1) != 0 || db.setting("MAP", -1) != 1
                    || db.load(second.levels.get(1)) != null
                    || !Arrays.equals(snapshot, Snapshot.write(db.load(second.levels.getFirst()))))
                throw new AssertionError("map & language stored without starting a new run");
        }
        System.setProperty("user.home", home);
        System.out.println("Settings: menu, pause, scaled clicks, dragging, preview, focus and profile restart OK");
    }

    static void testLevels(Main app) {
        int[] expected = { 95, 40, 75, 60 };
        for (var ch : Sound.Channel.values())
            if (app.sound.volume(ch) != expected[ch.ordinal()]) throw new AssertionError("volume " + ch);
    }

    static void pixelChecks(Main app) throws Exception {
        var level = app.levels.getFirst();
        var run = new Game(level, 42);
        app.game = run;
        run.ticks = WAVE + 750;
        run.hazards.begin(run);
        // У новой рамки блик идёт по контуру. Сравниваем каждый кадр с его частью PNG.
        var shield = ImageIO.read(Preview.class.getResource("/textures/shield-frame.png"));
        for (int frame = 0; frame < 4; frame++) {
            run.ticks += 7;
            run.armor = false;
            app.draw();
            var background = app.screen.capture(90, 90, 12, 12);
            run.armor = true;
            app.draw();
            var pixels = app.screen.image().getPixelReader();
            int left = (run.ticks / 7 % 4) * 12;
            for (int y = 0; y < 12; y++) for (int x = 0; x < 12; x++) {
                int rgb = shield.getRGB(left + x, y);
                if ((rgb >>> 24) == 0) rgb = background.argb[y * 12 + x];
                if (pixels.getArgb(90 + x, 90 + y) != rgb)
                    throw new AssertionError("shield frame " + frame + " at " + x + "," + y);
            }
        }
        save(app, "ShieldCenter");
        run.armor = false;
        for (int i = 0; i < 36; i++) run.tick(i == 0 ? 1 : i == 12 ? -Level.WIDTH : 0);
        for (boolean diagonal : new boolean[]{false, true}) {
            var beam = new Hazards.Laser(level, level.start, diagonal, 120);
            run.hazards.laser = beam;
            for (int i = -1; i <= Hazards.Laser.FIRE + Hazards.Laser.FADE; i++) {
                beam.age = beam.warning + i;
                app.draw();
                var pixels = app.screen.image().getPixelReader();
                if (i == 12) save(app, diagonal ? "DiagonalCenter" : "CrossCenter");
                // Сверяем сердцевину по обе стороны каждого стыка, вплоть до последнего кадра.
                for (int x = 98; x < 122; x++) {
                    int color = pixels.getArgb(x, diagonal ? x : 96) & 0xffffff;
                    boolean lit = color == Pixels.WHITE || color == 0xff232e;
                    if (lit != run.hazards.dangerous(level.start))
                        throw new AssertionError("laser mismatch at " + x + ", age " + i);
                }
            }
        }
        System.out.println("Graphics: all four shield frames and transparency, both beams match damage through fade and at cell joins OK");
    }

    static void scoreAnimation(Game game) {
        int last = 0;
        for (int age = 0; age <= Screen.Tally.END + 30; age++) {
            var tally = Screen.Tally.at(game, age);
            if (tally.total() < last || tally.total() > game.score())
                throw new AssertionError("non-monotonic score");
            if (age == Screen.Tally.START && tally.total() != 0) throw new AssertionError("start at zero");
            if (age >= Screen.Tally.END && tally.total() != game.score()) throw new AssertionError("wrong score");
            last = tally.total();
        }
    }

    static void resultCases(Main app) throws Exception {
        // Равенство, улучшение только очков, только времени и обоих рекордов.
        for (int mask = 0; mask < 4; mask++) {
            boolean score = (mask & 1) != 0, time = (mask & 2) != 0;
            var run = new Game(app.level, 42);
            run.ticks = 599;
            run.lives = 1;
            run.gems = 4;
            run.catches = 2;
            run.bonus = 150;
            var tile = new Hazards.HotTile(cell(run.player()));
            tile.age = Hazards.WARNING - 1;
            run.hazards.tiles.add(tile);
            app.game = run;
            app.page = "PLAY";
            app.stats = new Database.Stats(score ? 130 : 160, time ? 540 : 600, 1, List.of());
            app.update();
            if (!app.page.equals("RESULT") || app.newScore != score || app.newTime != time)
                throw new AssertionError("record comparison " + mask);
            int count = app.stats.count();
            scoreAnimation(run);
            app.click(3 * 44, 3 * 165);
            if (!app.page.equals("RESULT")) throw new AssertionError("defeat click too early");
            advance(app, Main.DEFEAT_FRAMES + 16);
            app.askQuit();
            int age = app.frame - app.pageAt;
            advance(app, 30);
            if (age != app.frame - app.pageAt) throw new AssertionError("quit froze tally");
            key(app, KeyCode.ESCAPE);
            if (mask == 0) {
                app.hover(3 * 125, 3 * 166);
                app.click(3 * 125, 3 * 166);
                if (!app.page.equals("MENU")) throw new AssertionError("mouse back to menu");
            } else if (mask == 1) {
                app.click(3 * 40, 3 * 166);
                if (!app.page.equals("PLAY")) throw new AssertionError("mouse retry");
            } else {
                key(app, KeyCode.RIGHT);
                key(app, KeyCode.ENTER);
                if (!app.page.equals("MENU")) throw new AssertionError("keyboard back to menu");
            }
            if (app.stats.count() != count) throw new AssertionError("duplicate result");
        }
        System.out.println("Results: tie, score, time, both records, tally, early retry, mouse and keyboard OK");
    }

    public static void main(String[] args) {
        System.setProperty("user.home",new File("build/survival-2.3.2/profile-"+System.nanoTime()).getAbsolutePath());
        Platform.startup(() -> {
            try {
                audioInput();
                ThemeChecks.events();
                ThemeChecks.drawPages();
                ThemeChecks.menuWindows();
                testSettings();
                Main app=new Main();
                Stage stage=new Stage();
                stage.setOpacity(0);
                app.start(stage);

                app.canvas.setWidth(576); app.canvas.setHeight(576);
                app.frame=200;
                app.draw(); save(app,"Menu");
                app.sound.setEnabled(false);
                quitDialog(app);
                fullScreen(app);
                mapsAndKeys(app);
                arenas(app);
                pixelChecks(app);
                app.game=new Game(app.level,42);
                app.draw(); save(app,"Boot");
                key(app,KeyCode.E);
                advance(app,20);
                if (app.game.ticks!=0 || !app.page.equals("PLAY")) throw new AssertionError("E starts run");
                key(app,KeyCode.D);
                advance(app,36);
                if (app.game.gems!=1 || !app.held.isEmpty()) throw new AssertionError("auto run after tap");
                key(app,KeyCode.W);
                advance(app,5);
                byte[] before=Snapshot.write(app.game);
                key(app,KeyCode.E);
                key(app,KeyCode.SPACE);
                frozen(app,before,"PLAY");
                pauseCheck(app);
                advance(app,119);
                key(app,KeyCode.SPACE);
                if (app.game.ticks!=179 || !app.game.charged || !app.game.trail.isEmpty())
                    throw new AssertionError("early return");
                app.update();
                key(app,KeyCode.SPACE);
                if (app.game.player()!=Game.center(app.level.start) || app.game.charged || app.game.trail.isEmpty())
                    throw new AssertionError("3-second rewind");
                advance(app,10);
                if (app.game.player()!=Game.center(app.level.start)) throw new AssertionError("rewind stop");
                key(app,KeyCode.R);
                if (app.stats.count()!=1 || app.game.ticks!=0) throw new AssertionError("retry");
                key(app,KeyCode.M);
                if (!app.sound.enabled()) throw new AssertionError("unmute");
                key(app,KeyCode.M);
                if (app.sound.enabled()) throw new AssertionError("mute");
                var data=Files.readAllLines(Path.of("test/route-classic.txt"));
                app.game=new Game(app.level,Integer.parseInt(data.get(0)));
                var done=new TreeSet<String>();
                for(char ch:data.get(1).toCharArray()) {
                    KeyCode key=switch(ch) {
                        case 'U' -> KeyCode.UP;
                        case 'D' -> KeyCode.DOWN;
                        case 'R' -> KeyCode.RIGHT;
                        case 'L' -> KeyCode.LEFT;
                        case 'P' -> KeyCode.SPACE;
                        default -> null;
                    };
                    if (key!=null) key(app,key);
                    for (int k=0;k<(ch=='P' ? 0 : 12);k++) {
                        app.update();
                        moment(app,done);
                    }
                    if (app.game.ticks==3372) {
                        before=Snapshot.write(app.game);
                        key(app,KeyCode.ESCAPE);
                        advance(app,40);
                        app.draw(); save(app,"PauseLaser");
                        key(app,KeyCode.ESCAPE);
                        advance(app,85);
                        app.draw(); save(app,"CountLaser");
                        key(app,KeyCode.SPACE);
                        advance(app,95);
                        frozen(app,before,"PLAY");
                    }
                    if (!app.page.equals("PLAY") || app.saveError) throw new AssertionError("play "+app.frame);
                }
                if (app.game.wave()!=13 || app.game.score()!=8470 || app.game.lives!=2)
                    throw new AssertionError("endless "+app.game.wave()+" "+app.game.score()+" "+app.game.lives);
                for (String shot:List.of("Trap","Armor","GuardBreak","Speed","BoostShield","BoostSpeed","Damage"))
                    if (!done.contains(shot)) throw new AssertionError("no moment "+shot);
                System.out.println("JavaFX route: "+done.size()+" moments "+done);
                for(int i=0;i<5000 && app.page.equals("PLAY");i++) app.update();
                if (!app.game.lost() || app.checkpoints.get(app.level)!=null || app.stats.count()!=2)
                    throw new AssertionError("result");
                if (!app.newScore || !app.newTime || app.stats.bestScore() != app.game.score())
                    throw new AssertionError("both records on completed route");
                scoreAnimation(app.game);
                app.frame+=8;
                app.draw(); save(app,"LastHit");
                advance(app, 60);
                app.draw(); save(app, "Counting");
                advance(app, 74);
                app.draw(); save(app, "Result");
                key(app,KeyCode.ESCAPE);
                key(app,KeyCode.DOWN);
                key(app,KeyCode.DOWN);
                key(app,KeyCode.ENTER);
                records(app);
                key(app,KeyCode.ESCAPE);
                key(app,KeyCode.DOWN);
                key(app,KeyCode.DOWN);
                key(app,KeyCode.DOWN);
                key(app,KeyCode.ENTER);
                app.draw(); save(app,"Help");
                key(app,KeyCode.RIGHT);
                app.draw(); save(app,"HelpHazards");
                if (app.selected != 1) throw new AssertionError("second help page");
                app.click(3 * 44, 3 * 33);
                if (app.selected != 0) throw new AssertionError("first help tab");
                key(app,KeyCode.ESCAPE);
                key(app,KeyCode.ENTER);
                key(app,KeyCode.RIGHT);
                advance(app,18);
                // Крестик окна во время забега: сначала пауза с сохранением, потом вопрос.
                before=Snapshot.write(app.game);
                app.askQuit();
                advance(app,30);
                frozen(app,before,"PAUSE");
                if (!app.quitting) throw new AssertionError("window close asks during a run");
                app.draw(); save(app,"QuitPause");
                key(app,KeyCode.ESCAPE);
                if (app.quitting || !app.page.equals("PAUSE")) throw new AssertionError("back to pause");
                key(app,KeyCode.ESCAPE);
                advance(app,65);
                if (!app.page.equals("COUNTDOWN")) throw new AssertionError("exit during countdown");
                before=Snapshot.write(app.game);
                stage.close();
                app.stop();
                if (app.saveError) throw new AssertionError("exit save");
                try (var db=Database.openProfile(Path.of(System.getProperty("user.home"),".afterimage"))) {
                    if (!Arrays.equals(before,Snapshot.write(db.load(app.level))))
                        throw new AssertionError("saved during countdown");
                }
                // Отдельный профиль защищает данные уже проверенного забега.
                System.setProperty("user.home", new File("build/survival-2.3.2/results-" + System.nanoTime()).getAbsolutePath());
                var results = new Main();
                Stage extra = new Stage();
                extra.setOpacity(0);
                results.start(extra);
                results.canvas.setWidth(576);
                results.canvas.setHeight(576);
                results.sound.setEnabled(false);
                resultCases(results);
                extra.close();
                results.stop();
                System.out.println("JavaFX: taps, E disabled, pause, 180 frozen frames, mouse, focus, input buffer, retry, loss, records, exit dialog OK");
                System.exit(0);
            } catch(Throwable ex) { ex.printStackTrace(); System.exit(1); }
        });
    }
}
