package game;

import java.util.*;
import static game.Game.*;
import static game.Level.WIDTH;

/** Предупреждения, зоны урона и враги одной волны. Время измеряется в тактах. */
public class Hazards {
    public static final int WARNING=120, HOT_LIFE=360;
    public static final int WINDUP=54, DASH_SPEED=6;
    private static final int[] STEPS={1,-1,WIDTH,-WIDTH};
    public final List<Hunter> hunters=new ArrayList<>();
    public final List<HotTile> tiles=new ArrayList<>();
    public Spikes spikes;
    public Laser laser;
    int lastWall=-1;

    /** Между центрами клеток враг перемещается плавно. */
    public static class Hunter {
        public int from, to, elapsed, wait;
        public final boolean flanker;
        public boolean sprinter;
        public int aim, dashStep, stepsLeft, cooldown;
        public Hunter(int start,boolean flanker,int delay) {
            from=to=start;
            this.flanker=flanker;
            wait=delay;
        }
        public boolean running() { return stepsLeft>0 && aim==0; }
        public int pixel(int period) {
            if (running()) period=DASH_SPEED;
            int a=center(from), b=center(to);
            if (from==to) return a;
            int step=Math.abs(to-from)==1 ? 1 : STRIDE;
            return a+Integer.signum(b-a)*step*(elapsed*TILE/period);
        }
    }

    public static class HotTile {
        public final int cell;
        public int age;
        public HotTile(int cell) { this.cell=cell; }
        public boolean active() { return age>=WARNING && age<WARNING+HOT_LIFE; }
    }

    /** Один ряд вдоль прямого края стены. normal указывает от стены в проход. */
    public static class Spikes {
        public static final int RISE=96, RETRACT=246, END=270;
        public final int first, normal, size;
        public int age;

        public Spikes(int first,int normal,int size) {
            this.first=first;
            this.normal=normal;
            this.size=size;
        }
        public int at(int k) { return first+k*(Math.abs(normal)==1 ? WIDTH : 1); }
        public boolean contains(int cell) {
            for (int k=0;k<size;k++) if (at(k)==cell) return true;
            return false;
        }
        public boolean attached(Level level) {
            if (size<2 || size>3 || (Math.abs(normal)!=1 && Math.abs(normal)!=WIDTH)) return false;
            for (int k=0;k<size;k++)
                if (level.wall(at(k)) || !level.wall(at(k)-normal)) return false;
            return true;
        }
        public boolean active() { return age>=RISE && age<RETRACT; }
        public int length() {
            if (age<RISE-15) return Math.min(2,age/8);
            if (age<RISE) return 2+(age-RISE+15)*7/15;
            if (active()) return 9;
            return (END-age)*9/(END-RETRACT);
        }
    }

    /** Общий список клеток для прицела, рисунка лучей и проверки урона. */
    public static class Laser {
        public static final int FIRE=30, FADE=15;
        public final int origin;
        public final boolean diagonal;
        public final Set<Integer> cells=new LinkedHashSet<>();
        public int warning, age;

        public Laser(Level level,int origin,boolean diagonal,int warning) {
            this.origin=origin;
            this.diagonal=diagonal;
            this.warning=warning;
            cells.add(origin);
            int[] rays=diagonal ? new int[]{WIDTH+1,WIDTH-1,-WIDTH+1,-WIDTH-1} : STEPS;
            for (int step:rays)
                for (int i=origin+step;!level.wall(i);i+=step) cells.add(i);
        }
        public boolean active() { return age>=warning && age<warning+FIRE; }
        public boolean ended() { return age>=warning+FIRE+FADE; }
    }

    public int count(int wave) {
        if (wave==1) return 1;
        if (wave<=3) return 2;
        if (wave<=5) return 3;
        return wave<=8 ? 4 : 5;
    }

    // Скорость обычного преследования. Рывок быстрее, но его направление видно заранее.
    public int period(int wave) { return Math.max(16,32-2*wave); }
    private int interval(int wave) { return Math.max(180,450-30*wave); }

    public boolean blocked(int i) {
        if (spikes!=null && spikes.contains(i)) return true;
        for (HotTile t : tiles) if (t.cell==i) return true;
        for (Hunter h : hunters) if (h.from==i || h.to==i) return true;
        return false;
    }

    public void begin(Game game) {
        hunters.clear();
        tiles.clear();
        spikes=null;
        laser=null;
        for (int i=0;i<count(game.wave());i++) {
            Hunter h=new Hunter(0,i%2==1,WARNING);
            h.sprinter=i==2;
            spawn(game,h,WARNING);
            hunters.add(h);
        }
    }

    // Выбираем дальнюю точку по краю, распределяя врагов по разным сторонам.
    private void spawn(Game g,Hunter h,int delay) {
        int best=-1;
        var random=new Random(g.seed+137L*g.ticks+hunters.indexOf(h));
        for (int i : g.level.floor) {
            int x=i%WIDTH, y=i/WIDTH;
            if (x!=1 && y!=1 && x!=WIDTH-2 && y!=Level.HEIGHT-2) continue;
            if (g.gold.contains(i) || blocked(i)) continue;
            int distance=Level.distance(i,cell(g.player()));
            if (distance<7) continue;
            int spacing=6;
            for (Hunter other : hunters) if (other!=h)
                spacing=Math.min(spacing,Level.distance(i,other.to));
            int rating=distance+spacing*3+random.nextInt(5);
            if (rating>best) {
                best=rating;
                h.from=h.to=i;
            }
        }
        h.elapsed=0;
        h.wait=delay;
        h.aim=h.stepsLeft=h.dashStep=h.cooldown=0;
    }

    /** Второй тип врага пытается перехватить игрока в нескольких шагах впереди. */
    private int target(Game g,Hunter h) {
        int goal=cell(g.player());
        if (h.flanker && Level.distance(h.from,goal)>3) {
            for (int k=0;k<4;k++) {
                if (g.level.wall(goal+g.direction)) break;
                goal+=g.direction;
            }
        }
        return goal;
    }

    // Поиск в ширину. Враги предпочитают разные пути, если обход короткий.
    private int next(Game g,Hunter h) {
        int goal=target(g,h);
        if (goal==h.from) return goal;
        var queue=new ArrayDeque<Integer>();
        int[] distances=new int[g.level.map.length()];
        distances[goal]=1;
        queue.add(goal);
        while (!queue.isEmpty()) {
            int i=queue.remove();
            for (int d : STEPS) {
                int n=i+d;
                if (!g.level.wall(n) && distances[n]==0) {
                    distances[n]=distances[i]+1;
                    queue.add(n);
                }
            }
        }
        int best=Integer.MAX_VALUE, result=h.from;
        for (int d : STEPS) {
            int n=h.from+d;
            if (g.level.wall(n)) continue;
            int cost=distances[n]*4;
            if (n!=goal) for (Hunter other : hunters)
                if (h!=other && other.to==n) cost+=10;
            if (cost<best) {
                best=cost;
                result=n;
            }
        }
        return result;
    }

    // Бегун останавливается, показывает прямую до игрока и больше не меняет цель.
    private boolean startDash(Game g,Hunter h) {
        if (!h.sprinter || h.cooldown>0 || laser!=null) return false;
        int target=cell(g.player()), distance=Level.distance(h.from,target);
        if (distance<2 || distance>6) return false;
        if (h.from%WIDTH!=target%WIDTH && h.from/WIDTH!=target/WIDTH) return false;
        int step=(target-h.from)/distance;
        for (int k=1;k<distance;k++) if (g.level.wall(h.from+k*step)) return false;
        h.aim=WINDUP;
        h.dashStep=step;
        h.stepsLeft=distance;
        return true;
    }

    private void moveHunter(Game g,Hunter h) {
        if (h.cooldown>0) h.cooldown--;
        if (h.aim>0) { h.aim--; return; }
        if (h.elapsed==0) {
            if (h.running()) h.to=h.from+h.dashStep;
            else if (startDash(g,h)) return;
            else h.to=next(g,h);
        }
        int speed=h.running()?DASH_SPEED:period(g.wave());
        if (++h.elapsed==speed) {
            h.from=h.to;
            h.elapsed=0;
            if (h.running() && --h.stepsLeft==0) {
                h.cooldown=180;
                h.dashStep=0;
            }
        }
    }

    private boolean caught(Game g,Hunter h) {
        if (h.wait>0 || g.trail.isEmpty()) return false;
        int here=cell(h.pixel(period(g.wave())));
        if (!g.trail.containsKey(here)) return false;
        g.catchHunter(here);
        spawn(g,h,180);
        return true;
    }

    // Пробел обрабатывается между тактами. Враг на краю следа ещё не успел уйти.
    void catchOnTrail(Game g) {
        for (Hunter h:hunters) caught(g,h);
    }

    private void chase(Game g,Hunter h) {
        if (h.wait>0) {
            h.wait--;
            // За время предупреждения игрок мог сам подойти к месту появления.
            if (h.wait==0 && Level.distance(h.from,cell(g.player()))<4) spawn(g,h,WARNING);
            return;
        }
        if (caught(g,h)) return;
        moveHunter(g,h);
        if (caught(g,h)) return;
        int p=h.pixel(period(g.wave()));
        int dx=Math.abs(p%STRIDE-g.player()%STRIDE);
        int dy=Math.abs(p/STRIDE-g.player()/STRIDE);
        if (dx<7 && dy<7 && g.shield==0) {
            g.damage();
            spawn(g,h,180);
        }
    }

    private void newSpikes(Game g) {
        Random random=new Random(g.seed+997L*g.ticks);
        int size=random.nextBoolean()?2:3;
        var possible=new ArrayList<Spikes>();
        var nearby=new ArrayList<Spikes>();
        for (int first:g.level.floor) for (int normal:STEPS) {
            Spikes group=new Spikes(first,normal,size);
            if (!group.attached(g.level)) continue;
            int distance=Integer.MAX_VALUE;
            boolean free=true;
            for (int k=0;k<size;k++) {
                int i=group.at(k);
                if (blocked(i) || g.gold.contains(i) || i==g.anchor ||
                        (lastWall>=0 && Level.distance(lastWall,i)<3)) free=false;
                distance=Math.min(distance,Level.distance(cell(g.player()),i));
            }
            if (!free || distance<2) continue;
            possible.add(group);
            if (distance<=6) nearby.add(group);
        }
        if (!nearby.isEmpty()) possible=nearby;
        if (!possible.isEmpty()) {
            spikes=possible.get(random.nextInt(possible.size()));
            lastWall=spikes.first;
        }
    }

    // Обход стены иногда требует нескольких шагов. Не целимся, если выйти некуда.
    private void aimLaser(Game g,boolean diagonal) {
        int origin=cell(g.player());
        Laser beam=new Laser(g.level,origin,diagonal,Math.max(96,132-4*g.wave()));
        var queue=new ArrayDeque<Integer>();
        int[] distance=new int[g.level.map.length()];
        queue.add(origin);
        distance[origin]=1;
        while (!queue.isEmpty()) {
            int i=queue.remove();
            if (!beam.cells.contains(i)) {
                // Один шаг на завершение текущего движения и 0,8 с на реакцию.
                beam.warning=Math.max(beam.warning,distance[i]*TILE+48);
                laser=beam;
                return;
            }
            for (int d:STEPS) {
                int n=i+d;
                if (g.level.wall(n) || distance[n]>0 || blocked(n)) continue;
                distance[n]=distance[i]+1;
                queue.add(n);
            }
        }
    }

    private void advanceArena(Game g,int here) {
        int elapsed=g.ticks%WAVE;
        if (spikes!=null && ++spikes.age>=Spikes.END) spikes=null;
        if (laser!=null) {
            laser.age++;
            if (laser.ended()) laser=null;
        }
        tiles.removeIf(t -> ++t.age>=WARNING+HOT_LIFE);

        int gap=Math.max(300,510-30*g.wave());
        if (elapsed>=360 && (elapsed-360)%gap==0 && elapsed+Spikes.END<=WAVE)
            newSpikes(g);
        if (g.wave()>=3 && elapsed>0 && elapsed%interval(g.wave())==0
                && elapsed+WARNING<WAVE && !blocked(here) && !g.gold.contains(here))
            tiles.add(new HotTile(here));
        if (g.wave()>=2) {
            int start=g.wave()<5?300:240, period=g.wave()<5?660:480;
            if (elapsed>=start && (elapsed-start)%period==0)
                aimLaser(g,((elapsed-start)/period+g.wave())%2!=0);
        }

        if (dangerous(here)) g.damage();
    }

    public boolean dangerous(int cell) {
        if (spikes!=null && spikes.active() && spikes.contains(cell)) return true;
        if (laser!=null && laser.active() && laser.cells.contains(cell)) return true;
        for (HotTile t:tiles) if (t.active() && t.cell==cell) return true;
        return false;
    }

    public void advance(Game g) {
        advanceArena(g,cell(g.player()));
        for (Hunter h:hunters) {
            if (g.lost()) return;
            chase(g,h);
        }
    }
}
