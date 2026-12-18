package ui;

import data.Database;
import game.*;
import javafx.animation.AnimationTimer;
import javafx.application.*;
import javafx.scene.*;
import javafx.scene.canvas.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import java.io.IOException;
import java.nio.file.*;
import java.sql.SQLException;
import java.util.*;

public class Main extends Application {
    final Screen screen = new Screen();
    final Sound sound = new Sound();
    final Canvas canvas = new Canvas();
    final List<KeyCode> held = new ArrayList<>();
    Level level;
    Database.Stats stats=new Database.Stats();
    boolean newScore, newTime;
    int selected, pending, frame, defeatAt;
    private long last, elapsed;
    private Database db;
    Game game, checkpoint;
    String page = "MENU";
    boolean saveError;
    boolean pendingPin;

    public static void main(String[] args) { launch(args); }

    @Override public void start(Stage stage) throws Exception {
        level=Level.load();
        try {
            db=Database.openProfile(Path.of(System.getProperty("user.home"),".afterimage"));
            stats=db.stats();
            checkpoint=db.load(level);
        } catch (SQLException | IOException ex) { failed(ex); }

        double height=javafx.stage.Screen.getPrimary().getVisualBounds().getHeight();
        int side=height>=840 ? 768 : height>=640 ? 576 : 480;
        Scene scene=new Scene(new StackPane(canvas),side,side,Color.BLACK);
        stage.setTitle("AFTERIMAGE / SURVIVAL 2.1");
        stage.setMinWidth(400);
        stage.setMinHeight(430);
        stage.setScene(scene);
        stage.getIcons().add(screen.icon());

        scene.setOnKeyPressed(e -> press(e.getCode()));
        scene.setOnKeyReleased(e -> held.remove(e.getCode()));
        canvas.setOnMouseMoved(e -> hover(e.getX(),e.getY()));
        canvas.setOnMouseClicked(e -> click(e.getX(),e.getY()));
        stage.focusedProperty().addListener((obs,old,focused) -> {
            if (!focused) {
                held.clear();
                sound.silence();
                if (page.equals("PLAY")) pause();
            }
        });
        stage.show();
        new AnimationTimer() {
            @Override public void handle(long now) {
                double size=Math.min(scene.getWidth(),scene.getHeight());
                int scale=Math.max(1,(int)(size/192));
                if (canvas.getWidth()!=scale*192) {
                    canvas.setWidth(scale*192);
                    canvas.setHeight(scale*192);
                }
                // Одинаковая скорость при 60 Гц и 144 Гц.
                elapsed+=Math.min(100_000_000L,now-last);
                last=now;
                if (elapsed<16_666_667L) return;
                while (elapsed>=16_666_667L) {
                    elapsed-=16_666_667L;
                    frame++;
                    if (page.equals("PLAY")) update();
                }
                draw();
            }
        }.start();
    }

    private void failed(Exception ex) {
        saveError=true;
        ex.printStackTrace();
    }

    private void save(Game state) {
        checkpoint=state;
        if (db==null) return;
        try {
            db.save(state);
            saveError=false;
        } catch (SQLException | IOException ex) { failed(ex); }
    }

    private void show(String next) {
        page=next;
        pending=0;
        pendingPin=false;
        selected=0;
    }

    void startRun() {
        sound.silence();
        game=new Game(level);
        save(game);
        show("PLAY");
        sound.play(440,660);
    }

    private void retry() {
        if (!page.equals("RESULT") && game.ticks>0) finish();
        startRun();
    }

    private void pause() {
        sound.silence();
        save(game);
        show("PAUSE");
    }

    private void finish() {
        defeatAt=frame;
        newScore=game.score()>stats.bestScore();
        newTime=game.ticks>stats.longest();
        checkpoint=null;
        if (db!=null) {
            try {
                db.finish(game);
                stats=db.stats();
                saveError=false;
            } catch (SQLException | IOException ex) { failed(ex); }
        }
        show("RESULT");
    }

    static int direction(KeyCode key) {
        return switch (key) {
            case W, UP -> -Level.WIDTH;
            case S, DOWN -> Level.WIDTH;
            case A, LEFT -> -1;
            case D, RIGHT -> 1;
            default -> 0;
        };
    }

    void update() {
        int step=0;
        if (game.ready()) {
            // Короткое нажатие не теряется между двумя клетками.
            if (game.canMove(pending)) step=pending;
            pending=0;
            for (int i=held.size()-1;i>=0 && step==0;i--) {
                int candidate=direction(held.get(i));
                if (game.canMove(candidate)) step=candidate;
            }
        }
        int lives=game.lives, wave=game.wave(), gems=game.gems, catches=game.catches;
        game.tick(step);
        if (pendingPin && game.ready() && game.lives>=lives) {
            pendingPin=false;
            if (game.pin()) sound.play(570,780);
        }
        if (game.lives<lives) {
            pending=0;
            pendingPin=false;
            sound.play(240,155,92);
        } else if (game.wave()!=wave) sound.play(523,659,784);
        else if (game.catches>catches) sound.play(1047,1568);
        else if (game.gems>gems) sound.play(660+110*game.combo,990+110*game.combo);
        if (game.lost()) finish();
        else if (game.lives!=lives || game.wave()!=wave) save(game);
    }

    private void toggleSound() {
        sound.setEnabled(!sound.enabled());
        sound.play(640);
    }

    void press(KeyCode key) {
        if (held.contains(key)) return;
        held.add(key);
        boolean back=key==KeyCode.ESCAPE, enter=key==KeyCode.ENTER || key==KeyCode.SPACE;
        int dir=direction(key);
        if (key==KeyCode.M) { toggleSound(); return; }
        if (key==KeyCode.R && (page.equals("PLAY") || page.equals("PAUSE") || page.equals("RESULT"))) {
            retry();
            return;
        }
        switch(page) {
            case "PLAY" -> {
                if (back) pause();
                else if (key==KeyCode.E) {
                    if (game.ready()) {
                        if (game.pin()) sound.play(570,780);
                    } else pendingPin=true;
                }
                else if (key==KeyCode.SPACE && !pendingPin && game.rewind()) {
                    pending=0;
                    pendingPin=false;
                    sound.play(940,620,420);
                }
                else if (dir!=0) pending=dir;
            }
            case "MENU", "PAUSE" -> {
                boolean menu=page.equals("MENU");
                if (dir!=0) {
                    selected=Math.floorMod(selected+Integer.signum(dir),4);
                    sound.play(370);
                }
                if (back && menu) Platform.exit();
                else if (back) show("PLAY");
                else if (enter && menu) {
                    switch(selected) {
                        case 0 -> {
                            if (checkpoint==null) startRun();
                            else { game=checkpoint; show("PLAY"); }
                        }
                        case 1 -> show("RECORDS");
                        case 2 -> show("HELP");
                        case 3 -> toggleSound();
                    }
                } else if (enter) {
                    switch(selected) {
                        case 0 -> show("PLAY");
                        case 1 -> retry();
                        case 2 -> toggleSound();
                        case 3 -> show("MENU");
                    }
                }
            }
            case "RECORDS", "HELP" -> { if (back || enter) show("MENU"); }
            case "RESULT" -> {
                if (back) show("MENU");
                else if (enter && frame-defeatAt>=24) startRun();
            }
        }
    }

    private boolean hover(double mx,double my) {
        int x=(int)(mx*192/canvas.getWidth()), y=(int)(my*192/canvas.getHeight());
        if (page.equals("MENU") || page.equals("PAUSE")) {
            int dy=y-(page.equals("MENU")?108:72);
            if (x<31 || x>=161 || dy<0 || dy>=64) return false;
            selected=dy/16;
            return true;
        }
        return page.equals("RESULT") || page.equals("HELP") || page.equals("RECORDS");
    }

    private void click(double mx, double my) {
        if (page.equals("PLAY") && mx>canvas.getWidth()*0.89 && my<canvas.getHeight()*0.11) pause();
        else if (hover(mx,my)) {
            press(KeyCode.ENTER);
            held.remove(KeyCode.ENTER);
        }
    }

    void draw() {
        screen.begin(frame);
        switch(page) {
            case "MENU" -> screen.menu(selected,checkpoint==null || checkpoint.ticks==0 ? "ИГРАТЬ" : "ПРОДОЛЖИТЬ",sound.enabled());
            case "RECORDS" -> screen.records(stats);
            case "HELP" -> screen.help();
            case "PLAY" -> screen.play(game);
            case "PAUSE" -> { screen.play(game); screen.paused(selected,sound.enabled(),!saveError); }
            case "RESULT" -> {
                if (frame-defeatAt<24) screen.defeat(game,frame-defeatAt);
                else screen.result(game,stats,newScore,newTime);
            }
        }
        if (saveError) {
            screen.box(0,0,192,10,Pixels.WINE);
            screen.center(1,"SAVE ERROR",Pixels.WHITE,1);
        }
        GraphicsContext gc=canvas.getGraphicsContext2D();
        gc.setImageSmoothing(false);
        gc.drawImage(screen.image(),0,0,canvas.getWidth(),canvas.getHeight());
    }

    @Override public void stop() throws SQLException {
        sound.close();
        if (page.equals("PLAY")) save(game);
        if (db!=null) db.close();
    }
}
