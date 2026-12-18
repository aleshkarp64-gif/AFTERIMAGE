package game;

import java.util.*;
import static game.Level.WIDTH;

/** Один забег. Секунда равна 60 тактам, шаг по клетке занимает 12 тактов. */
public class Game {
    public static final int TILE=12, STRIDE=WIDTH*TILE, DELAY=180;
    public static final int WAVE=25*60, COMBO=5*60, TRAP=2*60, PROTECTION=150;
    public final Level level;
    public final int seed;
    public final LinkedList<Integer> history=new LinkedList<>();
    public final Set<Integer> gold=new LinkedHashSet<>(), marked=new LinkedHashSet<>();
    // Номер клетки → такт выключения. Две быстрые перемотки не гасят друг друга.
    public final Map<Integer,Integer> trail=new LinkedHashMap<>();
    public final Hazards hazards=new Hazards();

    public int ticks, lives=3, bonus, gems, catches, combo, comboLeft;
    public int echo=-1, anchor=-1, shield;
    public boolean charged, bannerTop;
    // Координаты и таймеры коротких эффектов.
    public int reward, rewardCell, rewardTime, hurt, heal, hitPixel;
    int position, direction;

    public Game(Level level) {
        this(level,new Random().nextInt());
    }

    public Game(Level level,int seed) {
        this.level=level;
        this.seed=seed;
        position=center(level.start);
        gold.addAll(level.gold);
        hazards.begin(this);
    }

    public static int center(int cell) {
        return (cell/WIDTH*TILE+6)*STRIDE + cell%WIDTH*TILE+6;
    }
    public static int cell(int pixel) {
        return pixel/STRIDE/TILE*WIDTH + pixel%STRIDE/TILE;
    }
    public int player() { return position; }
    public boolean ready() { return position==center(cell(position)); }
    public boolean lost() { return lives==0; }
    public int score() { return ticks/60+bonus; }
    public int wave() { return 1+ticks/WAVE; }
    public boolean canMove(int step) {
        return step!=0 && !level.wall(cell(position)+step);
    }
    public boolean pin() {
        if (!ready() || lost()) return false;
        int here=cell(position);
        anchor=anchor==here ? -1 : here;
        marked.clear();
        if (anchor>=0) marked.add(here);
        return true;
    }

    public boolean canRewind() {
        return !lost() && (anchor>=0 ? marked.size()>1 : echo>=0);
    }

    /** С меткой записан весь путь от E. Без неё доступны только последние три секунды. */
    public boolean rewind() {
        if (!canRewind()) return false;
        int back=anchor>=0 ? anchor : cell(echo);
        if (charged) {
            if (anchor>=0) {
                for (int i:marked) trail.put(i,ticks+TRAP);
            } else {
                for (int p:history) trail.put(cell(p),ticks+TRAP);
            }
            trail.put(back,ticks+TRAP);
            trail.put(cell(position),ticks+TRAP);
            shield=Math.max(shield,48);
        }
        position=center(back);
        direction=0;
        if (charged) hazards.catchOnTrail(this);
        charged=false;
        anchor=echo=-1;
        history.clear();
        marked.clear();
        return true;
    }

    private void addPoints(int amount,int here) {
        bonus+=amount;
        reward=amount;
        rewardCell=here;
        rewardTime=42;
    }

    void catchHunter(int here) {
        catches++;
        addPoints(25,here);
    }

    // У ромба всегда есть замена. Новое место определяется номером подбора и случайным числом в начале забега.
    private void collect(int here) {
        gems++;
        charged=true;
        combo=Math.min(5,combo+1);
        comboLeft=COMBO;
        addPoints(10*combo,here);
        var candidates=new ArrayList<Integer>();
        for (int i : level.floor) {
            if (Level.distance(here,i)<5 || hazards.blocked(i)) continue;
            boolean near=false;
            for (int other : gold) if (Level.distance(other,i)<3) near=true;
            if (!near) candidates.add(i);
        }
        var random=new Random(seed+7919L*gems);
        gold.add(candidates.get(random.nextInt(candidates.size())));
    }

    void damage() {
        if (shield>0 || lost()) return;
        lives--;
        hitPixel=position;
        hurt=36;
        heal=0;
        shield=PROTECTION;
        combo=comboLeft=0;
    }

    private void updateTimers() {
        if (shield>0) shield--;
        if (hurt>0) hurt--;
        if (heal>0) heal--;
        if (rewardTime>0) rewardTime--;
        if (comboLeft>0 && --comboLeft==0) combo=0;
        if (!trail.isEmpty()) trail.values().removeIf(end -> end<=ticks);
    }

    public void tick(int step) {
        if (lost() || (ticks==0 && step==0)) return;
        ticks++;
        updateTimers();
        // Запоминаем и начальную точку. Ровно на 180-м такте полоса уже полна.
        history.addLast(position);
        if (history.size()>DELAY) history.removeFirst();
        if (history.size()==DELAY) echo=history.getFirst();
        if (ready()) direction=canMove(step) ? step : 0;
        if (Math.abs(direction)==WIDTH) position+=direction/WIDTH*STRIDE;
        else position+=direction;

        if (anchor>=0) marked.add(cell(position));
        if (ticks%WAVE==0) {
            bannerTop=position/STRIDE>=Level.HEIGHT*TILE/2;
            if (ticks/WAVE%3==0 && lives<3) {
                lives++;
                heal=100;
            }
            hazards.begin(this);
        }
        int here=cell(position);
        if (ready() && gold.remove(here)) collect(here);
        hazards.advance(this);
    }
}
