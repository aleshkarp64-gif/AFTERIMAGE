package ui;

import game.*;
import javafx.application.Platform;
import javafx.scene.input.KeyCode;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.File;
import java.nio.file.*;
import javafx.stage.Stage;

/** Снимки тестовой копии через JavaFX. Не входит в игру. */
public class Preview {
    static void save(Main app,String name) throws Exception {
        var picture=app.canvas.snapshot(null,null);
        int w=(int)picture.getWidth();
        BufferedImage file=new BufferedImage(w,w,BufferedImage.TYPE_INT_RGB);
        for (int y=0;y<w;y++) for (int x=0;x<w;x++)
            file.setRGB(x,y,picture.getPixelReader().getArgb(x,y));
        ImageIO.write(file,"png",new File("build/survival-2.1/"+name+".png"));
    }

    static void key(Main app, KeyCode code) {
        app.press(code);
        app.held.remove(code);
    }

    public static void main(String[] args) {
        System.setProperty("user.home",new File("build/survival-2.1/profile-"+System.nanoTime()).getAbsolutePath());
        Platform.startup(() -> {
            try {
                Main app=new Main();
                Stage stage=new Stage();
                app.start(stage);

                app.canvas.setWidth(576); app.canvas.setHeight(576);
                app.frame=200;
                app.draw(); save(app,"Menu");
                app.sound.setEnabled(false);
                key(app,KeyCode.ENTER);
                app.game=new Game(app.level,42);
                app.draw(); save(app,"Boot");
                app.held.add(KeyCode.D);
                for (int i=0;i<36;i++) app.update();
                app.held.clear();
                if (app.game.gems!=1) throw new AssertionError("hold");
                key(app,KeyCode.W);
                app.update();
                key(app,KeyCode.E);
                for(int i=0;i<12;i++) app.update();
                if (app.game.anchor<0) throw new AssertionError("queued pin");
                key(app,KeyCode.ESCAPE);
                app.draw(); save(app,"Pause");
                if (!app.page.equals("PAUSE") || app.saveError) throw new AssertionError("pause");
                key(app,KeyCode.UP);
                key(app,KeyCode.ENTER);
                key(app,KeyCode.ENTER);
                if (!app.page.equals("PLAY") || app.game.ticks!=49) throw new AssertionError("resume");
                key(app,KeyCode.SPACE);
                if (!app.game.charged || app.game.anchor<0) throw new AssertionError("stationary mark");
                key(app,KeyCode.W);
                for(int i=0;i<12;i++) app.update();
                key(app,KeyCode.SPACE);
                if (app.game.trail.size()!=2 || app.game.charged) throw new AssertionError("marked trap");
                key(app,KeyCode.R);
                if (app.stats.count()!=1 || app.game.ticks!=0) throw new AssertionError("retry");

                app.game=new Game(app.level,42);
                key(app,KeyCode.E);
                for (KeyCode step:new KeyCode[]{KeyCode.D,KeyCode.D,KeyCode.D,KeyCode.W,KeyCode.W,
                        KeyCode.A,KeyCode.A,KeyCode.A,KeyCode.A}) {
                    key(app,step);
                    for (int j=0;j<12;j++) app.update();
                }
                app.draw(); save(app,"Mark");
                key(app,KeyCode.SPACE);
                for (int j=0;j<18;j++) app.update();
                app.draw(); save(app,"MarkedTrap");
                if (app.game.trail.size()!=10) throw new AssertionError("full path");
                key(app,KeyCode.M);
                if (!app.sound.enabled()) throw new AssertionError("unmute");
                key(app,KeyCode.M);
                if (app.sound.enabled()) throw new AssertionError("mute");
                var data=Files.readAllLines(Path.of("test/routes-2.1.txt"));
                app.game=new Game(app.level,Integer.parseInt(data.get(0)));
                boolean trap=false;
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
                    if (ch!='P') for(int j=0;j<12;j++) app.update();
                    app.frame=app.game.ticks;
                    if (!trap && app.game.trail.containsValue(app.game.ticks+84)) {
                        app.draw(); save(app,"Trap"); trap=true;
                    }
                    String shot=switch(app.frame) {
                        case 216 -> "Arena";
                        case 396 -> "SpikesWarning";
                        case 444 -> "SpikesRising";
                        case 492 -> "Spikes";
                        case 624 -> "SpikesFalling";
                        case 972 -> "WallPair";
                        case 1524 -> "Wave2";
                        case 1860 -> "LaserWarning";
                        case 1932 -> "Laser";
                        case 3372 -> "DiagonalWarning";
                        case 3432 -> "Diagonal";
                        case 3540 -> "Wave3";
                        case 4524 -> "Wave4";
                        case 5352 -> "Dash";
                        case 6600 -> "Damage";
                        case 12492 -> "Damage2";
                        case 12744 -> "Wave9";
                        default -> null;
                    };
                    if (shot!=null) { app.draw(); save(app,shot); }
                    if (!app.page.equals("PLAY") || app.saveError) throw new AssertionError("play "+app.frame);
                }
                if (app.game.wave()<10 || !trap) throw new AssertionError("endless");
                for(int i=0;i<5000 && app.page.equals("PLAY");i++) { app.frame++; app.update(); }
                if (!app.game.lost() || app.checkpoint!=null || app.stats.count()!=2)
                    throw new AssertionError("result");
                app.frame+=8;
                app.draw(); save(app,"LastHit");
                app.frame+=20;
                app.draw(); save(app,"Result");
                key(app,KeyCode.ESCAPE);
                key(app,KeyCode.DOWN);
                key(app,KeyCode.ENTER);
                if(!app.page.equals("RECORDS")) throw new AssertionError("records");
                app.draw(); save(app,"Records");
                key(app,KeyCode.ESCAPE);
                key(app,KeyCode.DOWN);
                key(app,KeyCode.DOWN);
                key(app,KeyCode.ENTER);
                app.draw(); save(app,"Help");
                app.stop();
                stage.close();
                System.out.println("JavaFX input, pause, retry, loss and records OK");
                System.exit(0);
            } catch(Throwable ex) { ex.printStackTrace(); System.exit(1); }
        });
    }
}
