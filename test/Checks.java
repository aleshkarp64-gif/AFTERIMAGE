import game.*;
import data.Database;
import java.io.IOException;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import static game.Game.*;
import static game.Level.WIDTH;

public class Checks {
    static void check(boolean ok,String test) {
        if (!ok) throw new AssertionError(test);
    }
    static void walk(Game g,int direction,int frames) {
        for(int i=0;i<frames;i++) g.tick(i==0 ? direction : 0);
    }

    static void basic(Level level) throws Exception {
        Game g=new Game(level,0);
        walk(g,0,600);
        check(g.ticks==0 && g.score()==0,"waiting before start");
        walk(g,1,36);
        check(g.gems==1 && g.charged && g.score()==10 && g.combo==1,"single press to first gold");
        check(!g.rewind() && g.charged,"no early return");
        walk(g,-1,72);
        check(g.combo==2 && g.bonus==30,"combo");
        walk(g,0,71);
        check(g.ticks==179 && !g.canRewind(),"history filling");
        g.tick(0);
        check(g.rewind() && cell(g.player())==level.start && g.trail.size()==10,"three second echo");
        check(!g.charged && !g.canRewind() && g.shield==48,"charge consumed");
        walk(g,0,301);
        check(g.combo==0 && g.gems==2 && g.trail.isEmpty(),"timeout");
        Game idle=new Game(level,15);
        walk(idle,1,12);
        int firstHit=0;
        for (int i=0;i<6000 && !idle.lost();i++) {
            int lives=idle.lives;
            idle.tick(0);
            if (lives!=idle.lives) {
                check(idle.ticks-firstHit>=PROTECTION,"shield");
                firstHit=idle.ticks;
            }
        }
        check(idle.lost() && idle.score()==idle.ticks/60+10,"survival score and loss");
        int end=idle.ticks;
        idle.tick(1);
        check(idle.ticks==end && !idle.rewind(),"result frozen");

        // В тесте урона враги далеко, а красная клетка под неподвижным игроком.
        Game t=new Game(level,1);
        walk(t,1,72);
        var hot=new Hazards.HotTile(cell(t.player()));
        t.hazards.tiles.add(hot);
        walk(t,0,Hazards.WARNING-1);
        check(t.lives==3,"full warning");
        t.tick(0);
        check(t.lives==2 && t.shield==PROTECTION,"first hit");
        walk(t,0,PROTECTION-1);
        check(t.lives==2,"no second hit during protection");
        t.tick(0);
        check(t.lives==1,"damage after protection");
        for (int completed=1;completed<=15;completed++) {
            Game run=new Game(level,42);
            run.lives=1;
            run.ticks=completed*WAVE-1;
            run.tick(0);
            boolean heal=completed%5==0;
            check(run.wave()==completed+1 && run.lives==(heal ? 2 : 1),"wave "+completed);
            check((run.heal>0)==heal,"healing signal");
            check(run.charged == heal && (run.echoFlash > 0) == heal, "charge after wave " + completed);
            check(!run.canRewind() && run.history.size() == 1, "no invented history");
            run=roundTrip(run);
            run.tick(0);
            check(run.lives==(heal ? 2 : 1),"no duplicate reward after load");
            check(run.echoFlash == (heal ? REWARD_FLASH - 1 : 0), "resume charge animation");
            check(run.gems == 0 && run.bonus == 0 && run.combo == 0, "free charge gives no points");
        }
        Game full=new Game(level,13);
        full.ticks=5*WAVE-1;
        full.tick(0);
        check(full.lives==3 && full.heal==0,"no overheal or false reward");
        check(full.charged && full.echoFlash > 0, "charge even at full HP");
        for (int hp : List.of(2, 3)) {
            Game ready = new Game(level, 13);
            ready.charged = true;
            ready.lives = hp;
            ready.ticks = 10 * WAVE - 1;
            for (int i = 0; i < DELAY; i++) ready.history.add(ready.player());
            ready.tick(0);
            check(ready.lives == 3 && (ready.heal > 0) == (hp == 2), "heal while charged");
            check(ready.charged && ready.echoFlash == 0, "no duplicate echo");
            check(ready.rewind() && !ready.charged && !ready.trail.isEmpty(), "single charge");
            ready.tick(0);
            check(!ready.charged, "cannot refill twice during one wave");
        }
        check(t.hazards.period(999)>TILE && t.hazards.count(999)==5,"difficulty cap");
        try {
            Snapshot.read(level,new byte[128]);
            throw new AssertionError("bad save accepted");
        } catch (IOException expected) { }
    }

    // Ромб собирается касанием: квадраты 8 × 8 кольца и ромба перекрываются, центр клетки не нужен.
    static void touch(Level level) throws Exception {
        Game g=new Game(level,0);
        walk(g,1,28);
        check(g.gems==0,"no pickup before contact");
        g.tick(0);
        check(g.gems==1 && g.ticks==29 && g.player()==center(level.start+3)-7,"pickup on first touch");
        System.out.println("Touch pickup: diamond taken 7 px before the cell centre");
    }

    static void boosts(Level level) throws Exception {
        int start=level.start;
        var places=new HashSet<Integer>();
        for (int seed=0;seed<64;seed++) {
            Game g=new Game(level,seed*7919);
            g.ticks=BOOST_EVERY-1;
            g.hazards.begin(g);
            g.tick(0);
            check(g.boostCell>=0 && g.boostKind==SHIELD && g.boostLeft==BOOST_LIFE,"shield appears at 45 s");
            check(Level.distance(g.boostCell,cell(g.player()))>=4 && !g.gold.contains(g.boostCell),"boost away from player and gems");
            places.add(g.boostCell);
        }
        check(places.size()>10,"varied boost places");

        Game g=new Game(level,11);
        g.ticks=BOOST_EVERY-1;
        g.hazards.begin(g);
        g.shield=100_000;
        g.tick(0);
        g=roundTrip(g);
        walk(g,0,BOOST_LIFE-1);
        check(g.boostCell>=0,"boost waits 10 s");
        g.tick(0);
        check(g.boostCell==-1 && g.boostLeft==0,"unused boost disappears");
        g.ticks=2*BOOST_EVERY-1;
        g.hazards.begin(g);
        g.tick(0);
        check(g.boostCell>=0 && g.boostKind==SPEED,"speed comes next");

        // Щит подбирается касанием, принимает один удар, враг отлетает.
        g=new Game(level,12);
        g.boostCell=start+2; g.boostKind=SHIELD; g.boostLeft=BOOST_LIFE;
        walk(g,1,16);
        check(!g.armor,"shield not yet touched");
        g.tick(0);
        check(g.armor && g.boostCell==-1 && g.boostFlash==FLASH,"shield picked on touch");
        g=roundTrip(g);
        var h=g.hazards.hunters.getFirst();
        h.wait=0; h.from=h.to=cell(g.player()); h.elapsed=0;
        g.tick(0);
        check(g.lives==3 && !g.armor && g.guardHit==36 && g.shield==PROTECTION,"shield takes the hit");
        check(h.wait==180 && g.hurt==0,"enemy bounces away, no damage effect");
        g.shield=0;
        h.wait=0; h.from=h.to=cell(g.player()); h.elapsed=0;
        g.tick(0);
        check(g.lives==2 && g.hurt==36,"next hit after shield is real");
        g=new Game(level,12);
        g.armor=true;
        walk(g,1,72);
        var hot=new Hazards.HotTile(cell(g.player()));
        hot.age=Hazards.WARNING-1;
        g.hazards.tiles.add(hot);
        g.tick(0);
        check(g.lives==3 && !g.armor && g.shield==PROTECTION,"shield also stops a red cell");

        // Ускорение ×1,5 на 5 секунд, повороты по-прежнему в центрах клеток.
        g=new Game(level,13);
        g.boostCell=start+1; g.boostKind=SPEED; g.boostLeft=BOOST_LIFE;
        walk(g,1,5);
        check(g.speedBoost==SPEED_TIME && g.boostCell==-1,"speed picked on touch");
        g=roundTrip(g);
        int before=g.player();
        walk(g,0,12);
        check(g.player()-before==18,"x1.5 speed");
        g=new Game(level,14);
        g.shield=100_000;
        g.speedBoost=SPEED_TIME;
        walk(g,1,3);
        walk(g,-WIDTH,8);
        check(g.player()==center(start+1)-4*STRIDE,"turn at the next centre while fast");
        walk(g,0,SPEED_TIME);
        check(g.speedBoost==0 && g.player()==center(start+1-4*WIDTH),"speed ends at the wall");
        walk(g,WIDTH,12);
        check(g.player()==center(start+1-3*WIDTH),"normal speed again");
        System.out.println("Boosts: "+places.size()+" places, 10 s on the field, one-hit shield, x1.5 speed for 5 s");
    }

    static Game roundTrip(Game game) throws Exception {
        var bytes=Snapshot.write(game);
        var copy=Snapshot.read(game.level,bytes);
        check(Arrays.equals(bytes,Snapshot.write(copy)),"snapshot at "+game.ticks);
        return copy;
    }

    static void movement(Level level) throws Exception {
        Game g=new Game(level,3);
        int start=level.start;
        walk(g,1,5);
        g.tick(-WIDTH);
        g=roundTrip(g);
        walk(g,0,18);
        check(g.player()==center(start+1-WIDTH),"saved tap turns at next center");
        walk(g,0,60);
        check(g.player()==center(start+1-4*WIDTH),"stopped against wall");
        walk(g,1,12);
        check(g.player()==center(start+2-4*WIDTH),"turn away from wall");
        walk(g,1,12);
        check(g.player()==center(start+2-4*WIDTH),"no wall crossing");

        g=new Game(level,4);
        walk(g,1,24);
        walk(g,-WIDTH,12);
        check(g.player()==center(start+3),"blocked turn continues straight");
        g=roundTrip(g);
        walk(g,0,12);
        check(g.player()==center(start+3-WIDTH),"tap turns one opening later");
        g=new Game(level,4);
        walk(g,1,90);
        check(g.player()==center(start+6),"one tap to edge");
        walk(g,-1,24);
        check(g.player()==center(start+4),"one tap reverses");
        walk(g,-1,4);
        int pixel=g.player();
        g.tick(1);
        check(g.player()==pixel+1,"reverse on the next tick, no extra step");
        g=new Game(level,5);
        walk(g,1,6);
        g.steer(-WIDTH);
        g.steer(-1);
        g=roundTrip(g);
        walk(g,0,30);
        check(g.player()==center(start-WIDTH),"two queued turns survive save");
        g=new Game(level,6);
        walk(g,1,20);
        walk(g,-WIDTH,1);
        walk(g,0,5);
        walk(g,-1,2);
        check(g.player()==center(start+2),"new command cancels blocked turn");
        for (int late=1;late<=3;late++) {
            g=new Game(level,7);
            walk(g,1,TILE+late);
            walk(g,-WIDTH,late+TILE);
            check(g.player()==center(start+1-WIDTH),"late turn "+late);
        }
        g=new Game(level,8);
        walk(g,1,TILE+4);
        walk(g,-WIDTH,8);
        check(g.player()==center(start+2),"no late correction past window");
        g=new Game(level,9);
        walk(g,1,3);
        walk(g,-WIDTH,21);
        check(g.player()==center(start+1-WIDTH),"quick start not cancelled");
        System.out.println("Motion, turns, walls, save mid-step and healing every 5 waves OK");
    }

    static void echo(Level level) throws Exception {
        int start=level.start;
        Game g=new Game(level,42);
        walk(g,1,72);
        walk(g,-WIDTH,72);
        walk(g,-1,36);
        check(g.ticks==180 && g.returnCell()==start,"echo at exactly three seconds");
        walk(g,0,36);
        g=roundTrip(g);
        check(g.returnCell()==start+3 && g.rewind(),"sliding return point");
        check(g.player()==center(start+3) && g.trail.size()==16,"three seconds including both ends");
        check(!g.trail.containsKey(start+2) && g.trail.containsKey(start-6*WIDTH),"old cells excluded");
        for (int i:g.trail.keySet()) check(g.trail.get(i)==g.ticks+TRAP,"trap duration");
        g=roundTrip(g);
        walk(g,0,TRAP-1);
        check(g.player()==center(start+3) && !g.trail.isEmpty(),"stopped after rewind");
        g.tick(0);
        check(g.trail.isEmpty() && !g.rewind(),"trap expires before recharge");

        g=new Game(level,10);
        walk(g,1,180);
        var h=g.hazards.hunters.getFirst();
        h.from=start+3; h.to=start+3+WIDTH; h.elapsed=14; h.wait=0;
        check(g.rewind() && g.catches==1 && g.bonus==35 && h.wait==180,"catch before next move");
        g.tick(0);
        check(g.catches==1 && g.lives==3,"same hunter only once");
        h.from=start+3+WIDTH; h.to=start+3; h.elapsed=17; h.wait=0;
        g.tick(0);
        check(g.catches==2 && g.lives==3,"enter a live trap");
        g=new Game(level,0);
        walk(g,1,12);
        walk(g,-WIDTH,168);
        check(g.rewind() && g.trail.isEmpty() && g.shield==0,"uncharged rewind");
        System.out.println("Echo: bounded 3s, old cells excluded, both ends, expiry, charged and uncharged OK");
    }

    static void dangers(Level level) throws Exception {
        Game g=new Game(level,23);
        walk(g,-WIDTH,72);
        var s=new Hazards.Spikes(WIDTH+6,WIDTH,3);
        check(s.attached(level) && s.contains(cell(g.player())),"wall mount");
        check(!new Hazards.Spikes(level.start,1,2).attached(level),"no floating spikes");
        g.hazards.spikes=s;
        walk(g,0,Hazards.Spikes.RISE-1);
        check(!s.active() && g.lives==3,"safe extension");
        g.tick(0);
        check(g.lives==2 && s.active() && s.length()==9,"spike hit");
        g=roundTrip(g);
        walk(g,0,Hazards.Spikes.RETRACT-Hazards.Spikes.RISE);
        check(g.lives==2 && !g.hazards.spikes.active(),"safe retraction");
        walk(g,0,Hazards.Spikes.END-Hazards.Spikes.RETRACT);
        check(g.hazards.spikes==null,"wall cleared");
        var walls=new HashSet<Integer>();
        var sizes=new HashSet<Integer>();
        var starts=new HashSet<Integer>();
        for (int seed=0;seed<128;seed++) {
            g=new Game(level,seed*8453);
            g.ticks=359;
            g.tick(0);
            s=g.hazards.spikes;
            check(s!=null && s.attached(level),"group on a wall");
            walls.add(s.normal); sizes.add(s.size); starts.add(s.first);
        }
        check(walls.size()==4 && sizes.equals(Set.of(2,3)) && starts.size()>10,"varied wall placement");

        for (boolean diagonal:new boolean[]{false,true}) {
            g=new Game(level,7);
            g.ticks=WAVE+(diagonal?959:299);
            g.hazards.begin(g);
            g.tick(0);
            var l=g.hazards.laser;
            check(l!=null && l.diagonal==diagonal && l.origin==level.start && l.warning>=96,"fixed laser pattern");
            check(l.cells.contains(level.start+1)!=diagonal && l.cells.contains(level.start+1+WIDTH)==diagonal,"laser axes");
            for (int i:l.cells) check(!level.wall(i),"laser in wall");
            Game dodge=roundTrip(g);
            walk(dodge,1,12);
            if (!diagonal) walk(dodge,WIDTH,12);
            check(dodge.hazards.laser.origin==level.start && !l.cells.contains(cell(dodge.player())),"aim fixed");
            walk(dodge,0,l.warning-12-(diagonal?0:12));
            check(dodge.lives==3 && dodge.hazards.laser.active(),"dodge");
            walk(g,0,l.warning-1);
            check(g.lives==3 && !l.active(),"no early beam damage");
            g.tick(0);
            check(g.lives==2 && l.active(),"laser fires");
            roundTrip(g);
            walk(g,0,Hazards.Laser.FIRE);
            check(l.active() && l.remaining() == Hazards.Laser.FADE, "fade still hits");
            for (int i = Hazards.Laser.FADE - 1; i > 0; i--) {
                g.tick(0);
                check(l.remaining() == i && g.hazards.dangerous(level.start), "visible beam is dangerous");
            }
            // Убираем защиту перед последним видимым тактом, как при входе в луч со стороны.
            Game last = roundTrip(g);
            last.hazards.laser.age--;
            last.shield = 0;
            last.tick(0);
            check(last.lives == 1 && last.hazards.laser.remaining() == 1, "last frame hit");
            g.shield = 0;
            g.tick(0);
            check(g.hazards.laser == null && !l.active() && g.lives == 2, "first invisible frame safe");
        }
        var beam=new Hazards.Laser(level,WIDTH*2+5,false,120);
        check(!beam.cells.contains(WIDTH*2+7),"wall stops laser");
        g=new Game(level,17);
        g.ticks=3*WAVE;
        g.hazards.begin(g);
        var h=g.hazards.hunters.get(2);
        h.wait=0; h.from=h.to=level.start-4;
        g.tick(0);
        check(h.sprinter && h.aim==Hazards.WINDUP && h.stepsLeft==10,"dash warning to far wall");
        roundTrip(g);
        walk(g,WIDTH,12); walk(g,0,Hazards.WINDUP-12);
        check(h.running() && h.from==level.start-4,"fixed dash target");
        walk(g,0,4);
        Game copy=roundTrip(g);
        walk(g,0,56); walk(copy,0,56);
        check(Arrays.equals(Snapshot.write(g),Snapshot.write(copy)),"dash replay");
        check(h.from==level.start+6 && !h.running() && g.lives==3 && h.cooldown>0,"dash dodged");

        // На расстоянии двух клеток атака всё равно продолжается за игроком.
        for (int d:new int[]{1,-1,WIDTH,-WIDTH}) {
            g=new Game(level,1);
            g.ticks=3*WAVE;
            g.hazards.begin(g);
            h=g.hazards.hunters.get(2);
            h.wait=0;
            h.from=h.to=level.start-2*d;
            g.tick(0);
            check(h.dashStep==d && h.stepsLeft==8,"straight line "+d);
            walk(g,0,Hazards.WINDUP+8*Hazards.DASH_SPEED);
            check(g.lives==2 && h.from==level.start+6*d && h.cooldown==180,"through player to wall "+d);
        }
        g=new Game(level,17);
        walk(g,-WIDTH,72);
        g.ticks=3*WAVE;
        g.hazards.begin(g);
        h=g.hazards.hunters.get(2);
        h.wait=0; h.from=h.to=WIDTH+1;
        g.tick(0);
        check(h.stepsLeft==12,"full width warning");
        walk(g,WIDTH,Hazards.WINDUP+2);
        g=roundTrip(g);
        g.trail.put(WIDTH+9,g.ticks+Game.TRAP);
        walk(g,0,50);
        check(g.catches==1 && g.hazards.hunters.get(2).wait>0,"trap catches dash past old target");
        g=new Game(level,17);
        walk(g,1,12);
        walk(g,-WIDTH,24);
        g.ticks=3*WAVE;
        g.hazards.begin(g);
        h=g.hazards.hunters.get(2);
        h.wait=0; h.from=h.to=WIDTH*5+6;
        g.tick(0);
        check(h.stepsLeft==7 && level.wall(h.from+h.dashStep*8),"edge of arena");
        h.aim=h.stepsLeft=h.dashStep=0;
        h.from=h.to=WIDTH*3+8;
        g.tick(0);
        check(h.stepsLeft==8 && h.dashStep==WIDTH,"stop before interior wall");
        h.aim=h.stepsLeft=h.dashStep=0;
        h.from=h.to=WIDTH+8;
        g.tick(0);
        check(h.stepsLeft==0 && h.aim==0,"cannot see through a wall");
        System.out.println("Spikes: "+starts.size()+" starts, all 4 sides, pairs and triples. Lasers and dash OK");
    }

    // Короткие забеги с разными начальными волнами и вводом прямо во время шага.
    static void arrivals(Level level) throws Exception {
        for (int index = 0; index < 3; index++) {
            Game g = new Game(level, 51);
            g.ticks = 3 * WAVE + 150;
            g.hazards.begin(g);
            var h = g.hazards.hunters.get(index);
            h.from = h.to = level.start;
            h.wait = 1;
            check(h.visible(g.ticks), "last warning visible");
            g.tick(0);
            check(h.wait == 0 && h.grace == Hazards.ARRIVAL && h.from == level.start, "never teleport");
            g = roundTrip(g);
            h = g.hazards.hunters.get(index);
            walk(g, 0, Hazards.ARRIVAL);
            check(h.from == level.start && h.grace == 0 && g.lives == MAX_LIVES, "full second to escape");
            g.tick(0);
            check(g.lives == MAX_LIVES - 1, "no permanent safe camping");
            h.wait = Hazards.WARNING;
            check(!h.visible(WAVE - Hazards.WARNING), "no warning cut short by wave");
            check(h.visible(WAVE - Hazards.WARNING - 1), "complete warning fits");
        }
        System.out.println(level.theme + " hunter, flanker & jelly: stable entry, grace, reload, wave cutoff OK");
    }

    static void mixedRuns(Level level) throws Exception {
        int frames=0, saves=0;
        int[] directions={0,1,-1,WIDTH,-WIDTH};
        for (int seed=0;seed<120;seed++) {
            var buttons=new Random(seed);
            Game g=new Game(level,seed*32771);
            g.ticks=seed%12*WAVE;
            g.hazards.begin(g);
            for (int t=0;t<WAVE*2 && !g.lost();t++) {
                int step=t==0 ? 1 : buttons.nextInt(12)==0 ? directions[buttons.nextInt(directions.length)] : 0;
                if (buttons.nextInt(53)==0) g.rewind();
                int lives=g.lives;
                g.tick(step);
                frames++;
                check(Math.abs(lives-g.lives)<=1 && g.lives>=0 && g.lives<=3,"simultaneous hits");
                check(g.gold.size()==4 && !level.wall(cell(g.player())),"arena invariant");
                // За 3 секунды с ускорением кольцо проходит до 270 пикселей, это не больше 24 клеток.
                check(g.history.size()<=DELAY && g.trail.size()<=24,"bounded history and trap");
                check(g.boostCell==-1 ? g.boostLeft==0 : !level.wall(g.boostCell) && g.boostLeft<=BOOST_LIFE,"boost on floor");
                check(g.speedBoost>=0 && g.speedBoost<=SPEED_TIME,"speed timer");
                for (int end:g.trail.values()) check(end>g.ticks && end<=g.ticks+TRAP,"trap expiry");
                for (var h:g.hazards.hunters) {
                    int p=h.pixel(g.hazards.period(g.wave()));
                    check(!level.wall(cell(p)) && !level.wall(h.to),"enemy stays on floor");
                }
                if (!g.lost() && t%211==0) {
                    g=roundTrip(g);
                    saves++;
                }
            }
        }
        System.out.println(level.theme+" 120 mixed runs, "+frames+" ticks, "+saves+" snapshot checks OK");
    }

    static void migration(Level level,int version) throws Exception {
        Path folder=Files.createDirectories(Path.of("build/survival-2.3.2/профиль "+System.nanoTime()));
        String profile = switch (version) {
            case 9 -> "survival-2.3.1";
            case 8 -> "survival-2.3";
            case 7 -> "survival-2.2";
            case 6 -> "survival-2.1.1";
            case 5 -> "survival-2.1";
            default -> "survival";
        };
        String fixture=version==4 ? "previous-save.bin" : profile+"-save.bin";
        Path old=Files.createDirectories(folder.resolve(profile)).resolve("game.db");
        try (var connection=DriverManager.getConnection("jdbc:sqlite:"+old);
             var stmt=connection.createStatement()) {
            if (version>=7) {
                // В 2.2 у каждой арены своя строка progress и столбец arena в runs.
                stmt.execute("CREATE TABLE progress(arena TEXT PRIMARY KEY,state BLOB,played INTEGER NOT NULL)");
                stmt.execute("CREATE TABLE runs(id INTEGER PRIMARY KEY,arena TEXT NOT NULL DEFAULT 'CLASSIC',score INTEGER NOT NULL,ticks INTEGER NOT NULL,wave INTEGER NOT NULL,gems INTEGER NOT NULL,catches INTEGER NOT NULL)");
                stmt.execute("INSERT INTO runs(arena,score,ticks,wave,gems,catches) VALUES('CLASSIC',10,600,1,0,0)");
            } else {
                stmt.execute("CREATE TABLE progress(slot INTEGER PRIMARY KEY CHECK(slot=1),state BLOB)");
                stmt.execute("CREATE TABLE runs(id INTEGER PRIMARY KEY,score INTEGER,ticks INTEGER,wave INTEGER,gems INTEGER,catches INTEGER)");
                stmt.execute("INSERT INTO runs VALUES(1,10,600,1,0,0)");
            }
        }
        String sql=version>=7 ? "INSERT INTO progress VALUES('CLASSIC',?,1)"
                : "INSERT INTO progress VALUES(1,?) ON CONFLICT(slot) DO UPDATE SET state=excluded.state";
        try (var connection=DriverManager.getConnection("jdbc:sqlite:"+old);
             var insert=connection.prepareStatement(sql)) {
            insert.setBytes(1,Files.readAllBytes(Path.of("test",fixture)));
            insert.executeUpdate();
        }
        byte[] before=Files.readAllBytes(old);
        try (var db=Database.openProfile(folder)) {
            Game g=db.load(level);
            check(db.stats(level).bestScore()==10 && g.charged,"records and charge v"+version);
            check(db.setting("MUSIC",100)==100,"default volume");
            db.saveSetting("MUSIC",35);
            db.saveSetting("MENU",0);
            db.saveSetting("MUSIC",55);
            if (version==4) {
                check(g.ticks==48 && !g.canRewind() && !g.rewind(),"old mark cannot skip 3s");
                walk(g,0,132);
                check(g.canRewind(),"v4 history preserved");
            } else if (version==5) {
                check(g.ticks==252 && g.returnCell()==118,"v5 old mark ignored");
                check(g.rewind() && g.trail.keySet().equals(Set.of(118)),"v5 long path cannot return");
            } else {
                check(g.ticks==41 && g.gems==1 && g.boostCell==-1 && !g.armor,profile+" state");
                walk(g,0,19);
                check(g.player()==center(level.start+4-WIDTH),profile+" saved turn");
            }
            db.save(g);
        }
        try (var db=Database.openProfile(folder)) {
            check(db.load(level).ticks==(version==4?180:version==5?252:60),"one-time import");
            check(db.setting("MUSIC",100)==55 && db.setting("MENU",100)==0,"persistent volume");
            check(Arrays.equals(before,Files.readAllBytes(old)),"old profile untouched");
        }
        System.out.println("Profile v"+version+": previous save and records copied once, old DB unchanged");
    }

    static Game replay(Level level,String file) throws Exception {
        var data=Files.readAllLines(Path.of("test/route-"+level.theme.name().toLowerCase(Locale.ROOT)+".txt"));
        Game g=new Game(level,Integer.parseInt(data.get(0)));
        Game copy=Snapshot.read(level,Snapshot.write(g));
        int saves=0, groups=0, crosses=0, diagonals=0, dashes=0, shields=0, speeds=0, blocks=0;
        for(char ch:data.get(1).toCharArray()) {
            if (ch=='P') {
                check(g.rewind() && copy.rewind(),"rewind");
                continue;
            }
            int step=switch(ch) {
                case 'U' -> -WIDTH;
                case 'D' -> WIDTH;
                case 'R' -> 1;
                case 'L' -> -1;
                default -> 0;
            };
            for(int i=0;i<TILE;i++) {
                boolean armor=g.armor;
                g.tick(i==0 ? step : 0);
                copy.tick(i==0 ? step : 0);
                if (g.boostFlash==FLASH) { if (g.boostKind==SHIELD) shields++; else speeds++; }
                if (armor && !g.armor) blocks++;
                if (g.ticks%601==37) {
                    try (var db=new Database(file)) { db.save(copy); }
                    try (var db=new Database(file)) { copy=db.load(level); }
                    saves++;
                }
                check(!level.wall(cell(g.player())) && !g.lost(),"valid motion");
                check(g.gold.size()==4 && g.hazards.count(g.wave())==g.hazards.hunters.size(),"population");
                if (g.hazards.spikes!=null) {
                    var s=g.hazards.spikes;
                    check(s.attached(level),"unattached spike on route");
                    if (s.age==0) groups++;
                }
                var l=g.hazards.laser;
                if (l!=null && l.age==0) {
                    check(l.origin==cell(g.player()),"locks onto current cell");
                    if (l.diagonal) diagonals++; else crosses++;
                }
                for (var h:g.hazards.hunters) {
                    if (h.aim==Hazards.WINDUP) dashes++;
                    check(!level.wall(h.from) && !level.wall(h.to),"spawn");
                    check(!level.wall(cell(h.pixel(g.hazards.period(g.wave())))),"hunter path");
                }
            }
            check(Arrays.equals(Snapshot.write(g),Snapshot.write(copy)),"save drift "+g.ticks);
        }
        check(g.wave()>=13 && g.catches>0 && g.score()>g.ticks/60,"endless");
        check(groups>0 && crosses>0 && diagonals>0 && dashes>0,"all threats present");
        check(shields>0 && speeds>0 && blocks>0,"boosts picked and shield used");
        System.out.println("Route: "+groups+" groups, "+crosses+" crosses, "+diagonals+" diagonals, "+dashes+" dashes, "
                +shields+" shields ("+blocks+" hits blocked), "+speeds+" speed boosts");
        System.out.println(level.theme+" replay: "+g.ticks/60+"s, wave "+g.wave()+", score "+g.score()
                +", "+g.catches+" trapped, "+saves+" SQLite reloads");
        return g;
    }

    public static void main(String[] args) throws Exception {
        var arenas=Level.loadAll();
        Level level=arenas.getFirst();
        basic(level);
        movement(level);
        echo(level);
        touch(level);
        boosts(level);
        dangers(level);
        migration(level,4);
        migration(level,5);
        migration(level,6);
        migration(level,7);
        migration(level,8);
        migration(level,9);
        String file="build/survival-2.3.2/records-"+System.nanoTime()+".db";
        var games=new ArrayList<Game>();
        for (Level arena:arenas) {
            for (int cell:arena.floor) {
                int ways=0;
                for (int d:new int[]{1,-1,WIDTH,-WIDTH}) if (!arena.wall(cell+d)) ways++;
                check(ways>=2 && (cell!=arena.start || ways==4),"dead end or obstructed start");
            }
            arrivals(arena);
            mixedRuns(arena);
            Game run=replay(arena,file);
            games.add(run);
            try (var db=new Database(file)) { db.save(run); }
        }
        Game g=games.getFirst();
        try (var db=new Database(file)) {
            check(db.lastArena()==Level.Theme.ORBIT,"last map");
            for (Game run:games) check(Arrays.equals(Snapshot.write(run),Snapshot.write(db.load(run.level))),"separate maps");
            db.finish(g);
            check(db.load(level)==null,"finished run cannot resume");
            // Отдельная попытка с большим временем и меньшим счётом.
            Game other=new Game(level);
            other.ticks=g.ticks+60;
            db.finish(other);
            for(int n=1;n<7;n++) {
                other.ticks=60*n;
                db.finish(other);
            }
        }
        try (var db=new Database(file)) {
            var stats=db.stats(level);
            check(db.stats(arenas.get(1)).count()==0 && db.load(arenas.get(1))!=null,"independent records and saves");
            check(stats.count()==8 && stats.top().size()==5,"top 5");
            check(stats.bestScore()==g.score() && stats.longest()==g.ticks+60,"independent records");
        }
        System.out.println("Logic and database OK");
    }
}
