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
        for(int i=0;i<frames;i++) g.tick(direction);
    }
    static void basic(Level level) throws Exception {
        Game g=new Game(level,0);
        walk(g,0,600);
        check(g.ticks==0 && g.score()==0,"waiting before start");
        check(g.pin(),"mark");
        walk(g,1,36);
        check(g.gems==1 && g.charged && g.score()==10 && g.combo==1,"first gold");
        check(g.rewind() && cell(g.player())==level.start && g.trail.size()==4,"pinned return");
        check(!g.charged && !g.canRewind(),"charge consumed");
        walk(g,-1,36);
        check(g.combo==2 && g.bonus==30,"combo");
        walk(g,0,143);
        check(g.trail.isEmpty() && !g.canRewind(),"trap expired / history filling");
        g.tick(0);
        check(g.rewind() && cell(g.player())==level.start,"three second echo");
        walk(g,0,301);
        check(g.combo==0 && g.gems==2,"timeout");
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
        check(idle.lost() && idle.score()==idle.ticks/60,"survival score and loss");
        int end=idle.ticks;
        idle.tick(1);
        check(idle.ticks==end && !idle.rewind(),"result frozen");

        // В тесте урона враги далеко, а красная клетка под неподвижным игроком.
        Game t=new Game(level,1);
        t.tick(1);
        walk(t,0,11);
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
        t.ticks=3*WAVE-1;
        t.tick(0);
        check(t.wave()==4 && t.lives==2 && t.hazards.tiles.isEmpty(),"wave heal");
        check(t.hazards.period(999)>TILE && t.hazards.count(999)==5,"difficulty cap");
        try {
            Snapshot.read(level,new byte[128]);
            throw new AssertionError("bad save accepted");
        } catch (IOException expected) { }
    }

    static Game roundTrip(Game game) throws Exception {
        var bytes=Snapshot.write(game);
        var copy=Snapshot.read(game.level,bytes);
        check(Arrays.equals(bytes,Snapshot.write(copy)),"snapshot at "+game.ticks);
        return copy;
    }

    static void echo(Level level) throws Exception {
        int start=level.start;
        Game g=new Game(level,42);
        walk(g,1,36);
        g.pin();
        check(!g.rewind() && g.charged && g.anchor==start+3,"no charge spent in place");
        walk(g,WIDTH,12);
        g=roundTrip(g);
        check(g.rewind() && g.trail.keySet().equals(Set.of(start+3,start+3+WIDTH)),"no pre-mark path");
        for (int i:g.trail.keySet()) check(g.trail.get(i)==g.ticks+TRAP,"trap duration");
        // Второй возврат с зарядом до истечения первой ловушки.
        g.pin();
        walk(g,-1,72);
        check(g.charged && g.rewind() && g.trail.size()==8,"both traps");
        g=roundTrip(g);
        walk(g,0,48);
        check(!g.trail.containsKey(start+3+WIDTH) && g.trail.size()==7,"independent expiration");

        g=new Game(level,5);
        g.pin();
        walk(g,1,72);
        walk(g,0,182);
        check(g.rewind() && cell(g.player())==start && g.trail.size()==7 && g.trail.containsKey(start),"old mark included");
        g=new Game(level,0);
        walk(g,1,36);
        g.pin();
        walk(g,-1,12);
        g.pin();
        check(g.marked.equals(Set.of(start+2)) && g.pin() && g.anchor==-1 && g.marked.isEmpty(),"replace and unpin");
        walk(g,0,132);
        check(g.ticks==180 && g.echo==center(start),"echo available at exactly three seconds");
        check(g.rewind() && cell(g.player())==start && g.trail.containsKey(start),"normal echo");

        g=new Game(level,10);
        g.pin();
        walk(g,1,36);
        var h=g.hazards.hunters.getFirst();
        h.from=start+3; h.to=start+4; h.elapsed=14; h.wait=0;
        check(g.rewind() && g.catches==1 && g.bonus==35 && h.wait==180,"catch before next move");
        g.tick(0);
        check(g.catches==1 && g.lives==3,"same hunter only once");
        h.from=start+4; h.to=start+3; h.elapsed=17; h.wait=0;
        g.tick(0);
        check(g.catches==2 && g.lives==3,"enter a live trap");
        g=new Game(level,0);
        g.pin();
        walk(g,1,12);
        check(g.rewind() && g.trail.isEmpty() && g.shield==0,"uncharged rewind");
        System.out.println("Echo: pin, replace, cancel, 3s, long path, simultaneous traps and catches OK");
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
            check(!l.active() && g.lives==2,"no damage as beam fades");
            walk(g,0,Hazards.Laser.FADE);
            check(g.hazards.laser==null,"beam cleared");
        }
        var beam=new Hazards.Laser(level,WIDTH*2+5,false,120);
        check(!beam.cells.contains(WIDTH*2+7),"wall stops laser");
        g=new Game(level,17);
        g.ticks=3*WAVE;
        g.hazards.begin(g);
        var h=g.hazards.hunters.get(2);
        h.wait=0; h.from=h.to=level.start-4;
        g.tick(0);
        check(h.sprinter && h.aim==Hazards.WINDUP && h.stepsLeft==4,"dash warning");
        walk(g,WIDTH,12); walk(g,0,Hazards.WINDUP-12);
        check(h.running() && h.from==level.start-4,"fixed dash target");
        walk(g,0,4);
        Game copy=roundTrip(g);
        walk(g,0,20); walk(copy,0,20);
        check(Arrays.equals(Snapshot.write(g),Snapshot.write(copy)),"dash replay");
        check(h.from==level.start && !h.running() && g.lives==3 && h.cooldown>0,"dash dodged");
        System.out.println("Spikes: "+starts.size()+" starts, all 4 sides, pairs and triples. Lasers and dash OK");
    }

    // Короткие забеги с разными начальными волнами и вводом прямо во время шага.
    static void mixedRuns(Level level) throws Exception {
        int frames=0, saves=0;
        int[] directions={0,1,-1,WIDTH,-WIDTH};
        for (int seed=0;seed<120;seed++) {
            var buttons=new Random(seed);
            Game g=new Game(level,seed*32771);
            g.ticks=seed%12*WAVE;
            g.hazards.begin(g);
            int step=1;
            for (int t=0;t<WAVE*2 && !g.lost();t++) {
                if (buttons.nextInt(12)==0) step=directions[buttons.nextInt(directions.length)];
                if (g.ready() && buttons.nextInt(9)==0) g.pin();
                if (buttons.nextInt(53)==0) g.rewind();
                int lives=g.lives;
                g.tick(step);
                frames++;
                check(Math.abs(lives-g.lives)<=1 && g.lives>=0 && g.lives<=3,"simultaneous hits");
                check(g.gold.size()==4 && !level.wall(cell(g.player())),"arena invariant");
                check(g.history.size()<=DELAY && g.marked.size()<=level.floor.size(),"bounded history");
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
        System.out.println("120 mixed runs, "+frames+" ticks, "+saves+" snapshot checks OK");
    }

    static void migration(Level level) throws Exception {
        Path folder=Files.createDirectories(Path.of("build/survival-2.1/профиль "+System.nanoTime()));
        Path old=Files.createDirectories(folder.resolve("survival")).resolve("game.db");
        try (var db=new Database(old.toString())) {
            Game completed=new Game(level,8);
            completed.ticks=600;
            db.finish(completed);
        }
        try (var connection=DriverManager.getConnection("jdbc:sqlite:"+old);
             var insert=connection.prepareStatement("INSERT INTO progress VALUES(1,?) ON CONFLICT(slot) DO UPDATE SET state=excluded.state")) {
            insert.setBytes(1,Files.readAllBytes(Path.of("test/previous-save.bin")));
            insert.executeUpdate();
        }
        byte[] before=Files.readAllBytes(old);
        try (var db=Database.openProfile(folder)) {
            Game g=db.load(level);
            check(db.stats().bestScore()==10 && g.ticks==48 && g.charged && g.anchor==115,"v4 migration");
            check(g.rewind() && g.trail.keySet().equals(Set.of(115,130)),"v4 recent marked path");
            db.save(g);
        }
        try (var db=Database.openProfile(folder)) {
            check(db.load(level).anchor==-1 && Arrays.equals(before,Files.readAllBytes(old)),"old profile untouched");
        }
        System.out.println("Profile: previous EXE save and records copied once, old DB unchanged");
    }

    static Game replay(Level level,String file) throws Exception {
        var data=Files.readAllLines(Path.of("test/routes-2.1.txt"));
        Game g=new Game(level,Integer.parseInt(data.get(0)));
        Game copy=Snapshot.read(level,Snapshot.write(g));
        int saves=0, groups=0, crosses=0, diagonals=0, dashes=0;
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
                g.tick(step);
                copy.tick(step);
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
        System.out.println("Route: "+groups+" groups, "+crosses+" crosses, "+diagonals+" diagonals, "+dashes+" dashes");
        System.out.println("Replay: "+g.ticks/60+"s, wave "+g.wave()+", score "+g.score()
                +", "+g.catches+" trapped, "+saves+" SQLite reloads");
        return g;
    }

    public static void main(String[] args) throws Exception {
        Level level=Level.load();
        basic(level);
        echo(level);
        dangers(level);
        mixedRuns(level);
        migration(level);
        String file="build/survival-2.1/records-"+System.nanoTime()+".db";
        Game g=replay(level,file);
        try (var db=new Database(file)) {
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
            var stats=db.stats();
            check(stats.count()==8 && stats.top().size()==5,"top 5");
            check(stats.bestScore()==g.score() && stats.longest()==g.ticks+60,"independent records");
        }
        System.out.println("Logic and database OK");
    }
}
