package game;

import java.util.*;
import static game.Level.WIDTH;

/** Один забег. Секунда равна 60 тактам, шаг по клетке занимает 12 тактов. */
public class Game {
    public static final int TILE = 12, STRIDE = WIDTH * TILE, DELAY = 180;
    public static final int WAVE = 25 * 60, COMBO = 5 * 60, TRAP = 2 * 60, PROTECTION = 150;
    public static final int MAX_LIVES = 3, REWARD_EVERY = 5, REWARD_FLASH = 100;
    public static final int CATCH_POINTS = 25;
    // Бусты появляются раз в 45 с и лежат на поле 10 с. Ускорение ×1,5 действует 5 с, щит держится до первого удара.
    public static final int BOOST_EVERY = 45 * 60, BOOST_LIFE = 10 * 60, SPEED_TIME = 5 * 60, FLASH = 90;
    public static final int SHIELD = 0, SPEED = 1;
    // Предмет собирается при касании: квадраты 8 × 8 кольца и предмета перекрываются.
    static final int TOUCH = 8;
    public final Level level;
    public final int seed;
    public final LinkedList<Integer> history = new LinkedList<>();
    public final Set<Integer> gold = new LinkedHashSet<>();
    // Номер клетки → такт выключения ловушки.
    public final Map<Integer, Integer> trail = new LinkedHashMap<>();
    public final Hazards hazards = new Hazards();

    public int ticks, lives = MAX_LIVES, bonus, gems, catches, combo, comboLeft, shield;
    public boolean charged, bannerTop;
    // Координаты и таймеры коротких эффектов.
    public int reward, rewardCell, rewardTime, hurt, heal, echoFlash, hitPixel;
    // Буст на поле: клетка (-1 — нет), вид и сколько тактов он ещё лежит.
    public int boostCell = -1, boostKind, boostLeft;
    // Действие бустов: щит до первого удара и такты ускорения. Ещё два коротких эффекта для экрана.
    public boolean armor;
    public int speedBoost, boostFlash, guardHit;
    int position, direction, turn, nextTurn;
    // Событие текущего такта для звука. В сохранение не входит.
    private int turned;
    boolean triedTurn;

    public Game(Level level) { this(level, new Random().nextInt()); }

    public Game(Level level, int seed) {
        this.level = level;
        this.seed = seed;
        position = center(level.start);
        gold.addAll(level.gold);
        hazards.begin(this);
    }

    public static int center(int cell) {
        return (cell / WIDTH * TILE + 6) * STRIDE + cell % WIDTH * TILE + 6;
    }

    public static int cell(int pixel) { return pixel / STRIDE / TILE * WIDTH + pixel % STRIDE / TILE; }

    public int player() { return position; }

    public int queuedTurn() { return turn; }

    public int turnedThisTick() { return turned; }

    public boolean ready() { return position == center(cell(position)); }

    public boolean lost() { return lives == 0; }

    public int survivalPoints() { return ticks / 60; }

    public int trapPoints() { return catches * CATCH_POINTS; }

    public int gemPoints() { return bonus - trapPoints(); }

    public int score() { return survivalPoints() + bonus; }

    public int wave() { return 1 + ticks / WAVE; }

    public boolean canMove(int step) { return step != 0 && !level.wall(cell(position) + step); }

    public boolean canRewind() { return !lost() && history.size() == DELAY; }

    /** Кольцо касается ромба или буста в этой клетке. Ждать центра клетки не нужно. */
    public boolean touches(int cell) {
        int c = center(cell);
        return Math.abs(c % STRIDE - position % STRIDE) < TOUCH
                && Math.abs(c / STRIDE - position / STRIDE) < TOUCH;
    }

    public int returnCell() { return canRewind() ? cell(history.getFirst()) : -1; }

    /** И точка возврата, и ловушка берутся из одних и тех же трёх секунд. */
    public boolean rewind() {
        if (!canRewind()) return false;
        int back = returnCell();
        if (charged) {
            for (int p : history) trail.put(cell(p), ticks + TRAP);
            trail.put(cell(position), ticks + TRAP);
            shield = Math.max(shield, 48);
        }
        position = center(back);
        direction = turn = nextTurn = 0;
        triedTurn = false;
        if (charged) hazards.catchOnTrail(this);
        charged = false;
        echoFlash = 0;
        history.clear();
        return true;
    }

    private void addPoints(int amount, int here) {
        bonus += amount;
        reward = amount;
        rewardCell = here;
        rewardTime = 42;
    }

    void catchHunter(int here) {
        catches++;
        addPoints(CATCH_POINTS, here);
    }

    // У ромба всегда есть замена. Новое место определяется номером подбора и случайным числом в начале забега.
    private void collect(int here) {
        gems++;
        charged = true;
        combo = Math.min(5, combo + 1);
        comboLeft = COMBO;
        addPoints(10 * combo, here);
        var candidates = new ArrayList<Integer>();
        for (int i : level.floor) {
            if (Level.distance(here, i) < 5 || hazards.blocked(i) || i == boostCell) continue;
            boolean near = false;
            for (int other : gold) if (Level.distance(other, i) < 3) near = true;
            if (!near) candidates.add(i);
        }
        var random = new Random(seed + 7919L * gems);
        gold.add(candidates.get(random.nextInt(candidates.size())));
    }

    void damage() {
        if (shield > 0 || lost()) return;
        hitPixel = position;
        shield = PROTECTION;
        if (armor) {
            // Щит из буста принимает удар на себя. Жизнь и серия остаются, дальше обычная защита.
            armor = false;
            guardHit = 36;
            return;
        }
        lives--;
        hurt = 36;
        heal = 0;
        combo = comboLeft = 0;
    }

    // Новый буст появляется не ближе 4 клеток от игрока и не на занятой или опасной клетке.
    // Виды идут по очереди: сначала щит, потом ускорение.
    private void spawnBoost() {
        var places = new ArrayList<Integer>();
        for (int i : level.floor) {
            if (Level.distance(i, cell(position)) < 4 || gold.contains(i) || hazards.blocked(i)
                    || hazards.dangerous(i))
                continue;
            places.add(i);
        }
        if (places.isEmpty()) return;
        var random = new Random(seed + 104729L * ticks);
        boostCell = places.get(random.nextInt(places.size()));
        boostKind = ticks / BOOST_EVERY % 2 == 1 ? SHIELD : SPEED;
        boostLeft = BOOST_LIFE;
    }

    private void pickBoost() {
        if (boostKind == SHIELD) armor = true;
        else speedBoost = SPEED_TIME;
        boostFlash = FLASH;
        boostCell = -1;
        boostLeft = 0;
    }

    private void updateTimers() {
        if (shield > 0) shield--;
        if (hurt > 0) hurt--;
        if (heal > 0) heal--;
        if (echoFlash > 0) echoFlash--;
        if (rewardTime > 0) rewardTime--;
        if (speedBoost > 0) speedBoost--;
        if (boostFlash > 0) boostFlash--;
        if (guardHit > 0) guardHit--;
        if (boostLeft > 0 && --boostLeft == 0) boostCell = -1;
        if (comboLeft > 0 && --comboLeft == 0) combo = 0;
        if (!trail.isEmpty()) trail.values().removeIf(end -> end <= ticks);
    }

    // События клавиатуры могут прийти в один кадр. Храним два разных поворота.
    public void steer(int step) {
        if (step == 0 || lost()) return;
        if (turn == 0 && step == direction) return;
        if (turn == 0 || triedTurn || step == -turn || step == turn) {
            turn = step;
            nextTurn = 0;
            triedTurn = false;
        } else {
            nextTurn = step;
        }
    }

    private void takeTurn() {
        // Старт с места и служебный возврат к пропущенному углу не считаются поворотами.
        if (direction != 0 && direction != turn) turned = turn;
        direction = turn;
        turn = nextTurn;
        nextTurn = 0;
        triedTurn = false;
    }

    private int pixelStep() { return Math.abs(direction) == WIDTH ? direction / WIDTH * STRIDE : direction; }

    // До 3 пикселей после развилки можно вернуться к ней, если следующий поворот закрыт.
    // Проверяем прямой участок, чтобы не отменить только что выполненную команду.
    private boolean justPassedOpening() {
        if (direction == 0 || !canMove(turn) || Math.abs(turn) == Math.abs(direction)) return false;
        int here = cell(position), step = pixelStep();
        int past = (position - center(here)) / step;
        if (past <= 0 || past > 3 || !level.wall(here + direction + turn) || history.size() < 5) return false;
        // Последние 4 такта кольцо шло прямо: 4 пикселя, с ускорением до 9.
        int back = history.get(history.size() - 5), moved = (position - back) / step;
        return moved >= 4 && moved <= 9 && back == position - moved * step;
    }

    private void move(int held) {
        if (ready()) {
            // Если первая команда упёрлась в стену, следующая важнее.
            if (!canMove(turn) && nextTurn != 0) {
                turn = nextTurn;
                nextTurn = 0;
                triedTurn = false;
            }
            if (canMove(turn)) takeTurn();
            else if (!canMove(direction)) {
                direction = turn = 0;
                triedTurn = false;
            } else if (turn != 0) {
                // Короткое нажатие ждёт ещё один центр, удержание — первый проход.
                if (triedTurn && held != turn) {
                    turn = 0;
                    triedTurn = false;
                } else triedTurn = true;
            }
        } else if (turn == -direction) {
            // Разворот на том же отрезке безопасен даже между центрами.
            takeTurn();
        } else if (justPassedOpening()) {
            direction = -direction;
        }
        position += pixelStep();
    }

    /** Каждая пятая завершённая волна пополняет пустые запасы независимо друг от друга. */
    private void beginNextWave() {
        bannerTop = position / STRIDE >= Level.HEIGHT * TILE / 2;
        int completed = ticks / WAVE;
        if (completed % REWARD_EVERY == 0) {
            if (lives < MAX_LIVES) {
                lives++;
                heal = REWARD_FLASH;
            }
            if (!charged) {
                charged = true;
                echoFlash = REWARD_FLASH;
            }
        }
        hazards.begin(this);
    }

    private void collectItems() {
        for (int cell : List.copyOf(gold)) {
            if (touches(cell)) {
                gold.remove(cell);
                collect(cell);
            }
        }
        if (boostCell >= 0 && touches(boostCell)) pickBoost();
    }

    public void tick(int step) { tick(step, 0); }

    public void tick(int step, int held) {
        turned = 0;
        steer(step);
        if (lost() || (ticks == 0 && !canMove(turn) && !canMove(nextTurn))) return;
        ticks++;
        updateTimers();
        // Запоминаем и начальную точку. Ровно на 180-м такте полоса уже полна.
        history.addLast(position);
        if (history.size() > DELAY) history.removeFirst();
        move(held);
        // Ускорение ×1,5: в каждый второй такт кольцо делает ещё один шаг.
        if (speedBoost > 0 && ticks % 2 == 0) move(held);

        if (ticks % WAVE == 0) beginNextWave();
        if (ticks % BOOST_EVERY == 0) spawnBoost();
        collectItems();
        hazards.advance(this);
    }
}
