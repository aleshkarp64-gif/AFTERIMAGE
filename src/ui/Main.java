package ui;

import data.Database;
import game.*;
import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.util.Duration;
import javafx.application.*;
import javafx.scene.*;
import javafx.scene.canvas.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import java.io.IOException;
import java.nio.file.*;
import java.sql.SQLException;
import java.util.*;
import static ui.Sound.Tone.*;
import static ui.Screen.CHANNELS;

/** Запускает JavaFX, принимает команды и передаёт арене один такт каждые 1/60 секунды. */
public class Main extends Application {
    static final int COUNTDOWN = 3 * 60, DEFEAT_FRAMES = 24;
    private static final int NONE = -1, BACK_BUTTON = -2, PREVIOUS = -3, NEXT = -4, PAUSE_BUTTON = -5;
    private int hovered = NONE;
    private int dragging = NONE, previewUntil;
    private String settingsParent;
    private final Set<Sound.Channel> changedVolumes = EnumSet.noneOf(Sound.Channel.class);
    final Screen screen = new Screen();
    final Sound sound;
    private final Canvas background = new Canvas();
    final Canvas canvas = new Canvas();
    final StackPane view = new StackPane(background, canvas);
    final Set<KeyCode> held = EnumSet.noneOf(KeyCode.class);
    final Map<Level, Game> checkpoints = new HashMap<>();
    List<Level> levels;
    Level level;
    private KeyCode steeringKey;
    Database.Stats stats = new Database.Stats();
    private Database.Stats previousBests = stats;
    // Экран рекордов листает карты сам по себе и не меняет карту для игры.
    int recordsAt;
    Database.Stats recordStats = new Database.Stats();
    boolean newScore, newTime;
    int selected, frame, pageAt;
    // Окно «Выйти из игры?» лежит поверх текущего экрана. Выбор: 0 — НЕТ, 1 — ДА.
    boolean quitting;
    int quitChoice, quitAt;
    // Короткая надпись сверху экрана, например про полный экран.
    String toast = "";
    int toastAt = -1000;
    final ArrayDeque<Integer> countdownTurns = new ArrayDeque<>();
    private long last, elapsed;
    private Database db;
    Stage stage;
    Game game;
    String page = "MENU";
    boolean saveError;

    public Main() { this(new Sound()); }

    Main(Sound sound) { this.sound = sound; }

    public static void main(String[] args) { launch(args); }

    @Override
    public void start(Stage stage) throws Exception {
        this.stage = stage;
        loadProfile();
        Scene scene = createWindow();
        bindControls(scene);
        refreshMenuMusic();
        stage.show();
        startClock(scene);
    }

    private void loadProfile() throws IOException {
        levels = Level.loadAll();
        level = levels.getFirst();
        try {
            db = Database.openProfile(Path.of(System.getProperty("user.home"), ".afterimage"));
            for (var channel : CHANNELS) sound.volume(channel, db.setting(channel.name(), 100));
            sound.setEnabled(db.setting("SOUND_ON", 1) != 0);
            screen.english = db.setting("LANGUAGE", 0) == 1;
            int index = db.setting("MAP", db.lastArena().ordinal());
            if (index >= 0 && index < levels.size()) level = levels.get(index);
            stats = db.stats(level);
            for (Level arena : levels) {
                try {
                    Game saved = db.load(arena);
                    if (saved != null) checkpoints.put(arena, saved);
                } catch (IOException ex) {
                    failed(ex);
                }
            }
        } catch (SQLException | IOException ex) {
            failed(ex);
        }
    }

    private Scene createWindow() {
        double height = javafx.stage.Screen.getPrimary().getVisualBounds().getHeight();
        int side = height >= 840 ? 768 : height >= 640 ? 576 : 480;
        background.setMouseTransparent(true);
        Scene scene = new Scene(view, side, side, Color.BLACK);
        stage.setTitle("AFTERIMAGE / SURVIVAL 2.3.2");
        stage.setMinWidth(400);
        stage.setMinHeight(430);
        stage.setScene(scene);
        stage.getIcons().add(screen.icon());
        // Полный экран включает и выключает только F11. Esc в нём по-прежнему ставит паузу.
        stage.setFullScreenExitKeyCombination(KeyCombination.NO_MATCH);
        stage.setFullScreenExitHint("");
        // Крестик окна и Alt+F4 сначала спрашивают, точно ли выйти.
        stage.setOnCloseRequest(e -> {
            e.consume();
            askQuit();
        });

        return scene;
    }

    private void bindControls(Scene scene) {
        scene.setOnKeyPressed(e -> press(e.getCode()));
        scene.setOnKeyReleased(e -> held.remove(e.getCode()));
        canvas.setOnMouseMoved(e -> hover(e.getX(), e.getY()));
        canvas.setOnMouseExited(e -> hovered = NONE);
        canvas.setOnMousePressed(e -> beginDrag(e.getX(), e.getY()));
        canvas.setOnMouseDragged(e -> drag(e.getX()));
        canvas.setOnMouseReleased(e -> endDrag());
        canvas.setOnMouseClicked(e -> {
            if (e.isStillSincePress()) click(e.getX(), e.getY());
        });
        stage.focusedProperty().addListener((obs, old, focused) -> {
            if (!focused) focusLost();
            else refreshMenuMusic();
        });
    }

    // Оба слоя по центру и с одинаковым целым масштабом. Лишняя часть крайнего пикселя уйдёт за окно.
    void fitWindow(double width, double height) {
        int scale = Math.max(1, (int) (Math.min(width, height) / Pixels.SIZE));
        int side = scale * Pixels.SIZE;
        canvas.setWidth(side);
        canvas.setHeight(side);
        int extraX = Math.max(0, (int) Math.ceil((width - side) / (2 * scale)));
        int extraY = Math.max(0, (int) Math.ceil((height - side) / (2 * scale)));
        screen.fitMenu(Pixels.SIZE + 2 * extraX, Pixels.SIZE + 2 * extraY);
    }

    private void startClock(Scene scene) {
        new AnimationTimer() {
            @Override
            public void handle(long now) {
                // Одинаковая скорость при 60 Гц и 144 Гц.
                elapsed += Math.min(100_000_000L, now - last);
                last = now;
                if (elapsed < 16_666_667L) return;
                while (elapsed >= 16_666_667L) {
                    elapsed -= 16_666_667L;
                    update();
                }
                fitWindow(scene.getWidth(), scene.getHeight());
                draw();
            }
        }.start();
    }

    private void failed(Exception ex) {
        saveError = true;
        ex.printStackTrace();
    }

    private void save(Game state) {
        checkpoints.put(state.level, state);
        if (db == null) return;
        try {
            db.save(state);
            saveError = false;
        } catch (SQLException | IOException ex) {
            failed(ex);
        }
    }

    private Database.Stats statsOf(Level arena) {
        if (db == null) return new Database.Stats();
        try {
            return db.stats(arena);
        } catch (SQLException ex) {
            failed(ex);
            return new Database.Stats();
        }
    }

    // В рекордах и при наведении на карту показываем её тему без смены активного забега.
    Level displayedLevel() {
        return switch (page) {
            case "RECORDS" -> levels.get(recordsAt);
            case "MAPS" -> levels.get(selected);
            case "PLAY", "PAUSE", "COUNTDOWN", "RESULT" -> game.level;
            default -> level;
        };
    }

    private boolean menuPage() {
        return switch (page) {
            case "MENU", "MAPS", "RECORDS", "HELP" -> true;
            case "SETTINGS", "SOUNDS", "LANGUAGE" -> "MENU".equals(settingsParent);
            default -> false;
        };
    }

    private void refreshMenuMusic() {
        if (menuPage() && previewUntil == 0) sound.menuMusic(displayedLevel().theme);
    }

    private void show(String next) {
        endDrag();
        stopPreview();
        boolean resume = page.equals("COUNTDOWN") && next.equals("PLAY");
        if (!resume) {
            countdownTurns.clear();
            steeringKey = null;
        }
        page = next;
        hovered = NONE;
        pageAt = frame;
        selected = next.equals("MAPS") ? levels.indexOf(level) : 0;
        if (next.equals("PLAY")) sound.music(level.theme, !resume && game.ticks == 0);
        else if (menuPage()) refreshMenuMusic();
        else sound.music(null, false);
        if (next.equals("COUNTDOWN")) sound.play(THREE);
    }

    private void enterArena(Level arena) {
        level = arena;
        stats = statsOf(level);
        game = checkpoints.get(level);
        if (game == null) startRun(START);
        else {
            save(game);
            if (game.ticks == 0) sound.play(START);
            show(game.ticks > 0 ? "COUNTDOWN" : "PLAY");
        }
    }

    // Выбор карты только запоминает арену и возвращает в меню. Забег начинается пунктом «Играть».
    private void chooseMap(Level arena) {
        level = arena;
        saveChoice("MAP", levels.indexOf(arena));
        stats = statsOf(level);
        sound.play(SELECT_MAP);
        show("MENU");
    }

    void showRecords(int index) {
        recordsAt = Math.floorMod(index, levels.size());
        recordStats = statsOf(levels.get(recordsAt));
        if (page.equals("RECORDS")) refreshMenuMusic();
    }

    private void startRun(Sound.Tone tone) {
        sound.silence();
        game = new Game(level);
        save(game);
        show("PLAY");
        sound.play(tone);
    }

    private void retry() {
        if (!page.equals("RESULT") && game.ticks > 0) finish();
        startRun(RETRY);
    }

    private void pause() {
        sound.silence();
        save(game);
        show("PAUSE");
    }

    private void pressPause() {
        pause();
        sound.play(PAUSE);
    }

    void focusLost() {
        held.clear();
        endDrag();
        stopPreview();
        if (page.equals("PLAY") || page.equals("COUNTDOWN")) pause();
        else {
            sound.silence();
            sound.music(null, false);
        }
    }

    /** Открывает окно выхода. Идущий забег сначала встаёт на паузу и сохраняется. */
    void askQuit() {
        if (quitting) {
            // Повторный щелчок по крестику при открытом окне закрывает игру сразу.
            Platform.exit();
            return;
        }
        if (page.equals("PLAY") || page.equals("COUNTDOWN")) pause();
        held.clear();
        endDrag();
        stopPreview();
        quitting = true;
        hovered = NONE;
        quitChoice = 0;
        quitAt = frame;
        sound.play(ASK_QUIT);
    }

    private void closeQuit() {
        quitting = false;
        hovered = NONE;
        sound.play(CANCEL);
    }

    private void toggleFullScreen() {
        if (stage == null) return;
        boolean full = !stage.isFullScreen();
        stage.setFullScreen(full);
        sound.play(FULLSCREEN);
        // Подсказка видна 2,5 секунды и только в полноэкранном режиме.
        toast = screen.say("F11 - ОКОННЫЙ РЕЖИМ", "F11 - WINDOWED MODE");
        toastAt = full ? frame : -1000;
    }

    private void finish() {
        previousBests = stats;
        newScore = game.score() > stats.bestScore();
        newTime = game.ticks > stats.longest();
        checkpoints.remove(level);
        if (db != null) {
            try {
                db.finish(game);
                stats = db.stats(level);
                saveError = false;
            } catch (SQLException ex) {
                failed(ex);
            }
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
        frame++;
        if (quitting) {
            // Диалог выхода останавливает и счётчик очков на экране поражения.
            if (page.equals("RESULT")) pageAt++;
            return;
        }
        int age = frame - pageAt;
        switch (page) {
            case "COUNTDOWN" -> countDown(age);
            case "RESULT" -> resultSounds(age - DEFEAT_FRAMES);
            case "PLAY" -> playTick();
            case "SOUNDS" -> {
                if (frame >= previewUntil) stopPreview();
            }
        }
    }

    private void countDown(int age) {
        // Первая нота звучит в show при появлении тройки.
        if (age == 60) sound.play(TWO);
        else if (age == 120) sound.play(ONE);
        else if (age >= COUNTDOWN) {
            show("PLAY");
            sound.play(GO);
        }
    }

    private void resultSounds(int age) {
        int elapsed = age - Screen.Tally.START;
        if (elapsed == 0 && game.survivalPoints() > 0) sound.play(TIME_POINTS);
        if (elapsed == Screen.Tally.STEP && game.gemPoints() > 0) sound.play(GEM_POINTS);
        if (elapsed == 2 * Screen.Tally.STEP && game.trapPoints() > 0) sound.play(TRAP_POINTS);
        if (age == Screen.Tally.END) sound.play(newScore || newTime ? RECORD : TOTAL);
    }

    private void playTick() {
        int lives = game.lives, wave = game.wave(), gems = game.gems, catches = game.catches,
                boost = game.boostCell;
        // Только последняя нажатая клавиша может продлить ожидание прохода.
        // Удерживаемое старое направление не перехватывает уже выполненный поворот.
        while (!countdownTurns.isEmpty()) game.steer(countdownTurns.remove());
        boolean launching = false;
        for (var hunter : game.hazards.hunters) if (hunter.aim == 1) launching = true;
        game.tick(0, held.contains(steeringKey) ? direction(steeringKey) : 0);
        var threats = game.hazards;
        if (threats.laser != null && threats.laser.age == threats.laser.warning) sound.play(LASER);
        if (threats.spikes != null && threats.spikes.age == Hazards.Spikes.RISE) sound.play(SPIKES);
        if (launching) for (var hunter : threats.hunters) if (hunter.running()) sound.play(DASH);
        switch (game.turnedThisTick()) {
            case -1 -> sound.play(LEFT);
            case 1 -> sound.play(RIGHT);
            case -Level.WIDTH -> sound.play(UP);
            case Level.WIDTH -> sound.play(DOWN);
        }
        playEvent(lives, wave, gems, catches, boost);
        if (game.lost()) finish();
        else if (game.lives != lives || game.wave() != wave) save(game);
    }

    // Одно важное событие за такт. Урон имеет приоритет над предметом в той же клетке.
    private void playEvent(int lives, int wave, int gems, int catches, int boost) {
        if (game.lives < lives) {
            sound.play(240, 155, 92);
        } else if (game.guardHit == 36) sound.play(784, 523, 330);
        else if (game.wave() != wave) {
            if (game.heal > 0 || game.echoFlash > 0) sound.play(REWARD);
            else sound.play(523, 659, 784);
        } else if (game.catches > catches) sound.play(1047, 1568);
        else if (game.gems > gems) sound.play(660 + 110 * game.combo, 990 + 110 * game.combo);
        else if (game.boostFlash == Game.FLASH) {
            if (game.boostKind == Game.SHIELD) sound.play(523, 784, 1047);
            else sound.play(659, 988, 1319);
        } else if (game.boostCell >= 0 && boost < 0) sound.play(880, 1175);
    }

    private void saveChoice(String key, int value) {
        if (db == null) return;
        try {
            db.saveSetting(key, value);
        } catch (SQLException ex) {
            failed(ex);
        }
    }

    private void toggleSound() {
        stopPreview();
        sound.setEnabled(!sound.enabled());
        saveChoice("SOUND_ON", sound.enabled() ? 1 : 0);
        if (sound.enabled()) sound.play(UNMUTE);
        if (!page.equals("SOUNDS")) {
            toast = sound.enabled() ? screen.say("ЗВУК ВКЛ", "SOUND ON") : screen.say("ЗВУК ВЫКЛ", "SOUND OFF");
            toastAt = frame - 75;
        }
    }

    private void openSettings() {
        settingsParent = page;
        show("SETTINGS");
        sound.play(SETTINGS);
    }

    private void saveVolumes() {
        if (db == null || changedVolumes.isEmpty()) return;
        try {
            for (var channel : changedVolumes) db.saveSetting(channel.name(), sound.volume(channel));
            changedVolumes.clear();
        } catch (SQLException ex) {
            failed(ex);
        }
    }

    private void closeSettings() {
        saveVolumes();
        show(settingsParent);
        selected = page.equals("MENU") ? 4 : 2;
        // Панель паузы уже открыта. Не повторяем анимацию её появления.
        if (page.equals("PAUSE")) pageAt -= 24;
        sound.play(BACK);
    }

    private void settingsBack() {
        if (page.equals("SETTINGS")) {
            closeSettings();
            return;
        }
        int row = page.equals("LANGUAGE") ? 1 : 0;
        saveVolumes();
        show("SETTINGS");
        selected = row;
        sound.play(BACK);
    }

    private void chooseSetting() {
        if (selected == 2) {
            settingsBack();
        } else if (page.equals("LANGUAGE")) {
            screen.english = selected == 1;
            saveChoice("LANGUAGE", selected);
            toastAt = -1000;
            show("SETTINGS");
            selected = 1;
            sound.play(SETTINGS);
        } else {
            show(selected == 0 ? "SOUNDS" : "LANGUAGE");
            if (page.equals("LANGUAGE") && screen.english) selected = 1;
            sound.play(SETTINGS);
        }
    }

    private void stopPreview() {
        if (previewUntil == 0) return;
        previewUntil = 0;
        if (menuPage()) refreshMenuMusic();
        else sound.music(null, false);
    }

    private void previewVolume() {
        var channel = CHANNELS[selected];
        if (!sound.enabled() || sound.volume(Sound.Channel.MASTER) == 0 || sound.volume(channel) == 0) {
            stopPreview();
            return;
        }
        if (channel == Sound.Channel.MUSIC) {
            sound.preview(level.theme);
            previewUntil = frame + 8 * 60;
        } else if (channel == Sound.Channel.EFFECTS) sound.play(660, 990);
        else if (channel == Sound.Channel.MASTER && sound.volume(Sound.Channel.MENU) == 0) sound.play(660);
        else sound.play(MOVE);
    }

    private void changeVolume(int value) {
        var channel = CHANNELS[selected];
        int before = sound.volume(channel);
        sound.volume(channel, value);
        if (before == sound.volume(channel)) return;
        changedVolumes.add(channel);
        if (dragging == NONE || channel == Sound.Channel.MUSIC) previewVolume();
    }

    private void adjustVolume(int dir) {
        if (selected < CHANNELS.length) changeVolume(sound.volume(CHANNELS[selected]) + 5 * dir);
        else selectSetting(dir < 0 ? Screen.MUTE_ROW : Screen.BACK_ROW);
    }

    private void selectSetting(int item) {
        if (selected != item) stopPreview();
        selected = item;
    }

    private void activateSetting() {
        if (selected == Screen.MUTE_ROW) toggleSound();
        else if (selected == Screen.BACK_ROW) settingsBack();
        else previewVolume();
    }

    private void mainMenu() {
        show("MENU");
        sound.play(BACK);
    }

    private void recordsPage(int step) {
        showRecords(recordsAt + step);
        sound.play(PAGE);
    }

    private void chooseMenuItem() {
        switch (selected) {
            case 0 -> enterArena(level);
            case 1 -> {
                show("MAPS");
                sound.play(MAPS);
            }
            case 2 -> {
                showRecords(levels.indexOf(level));
                show("RECORDS");
                sound.play(RECORDS);
            }
            case 3 -> {
                show("HELP");
                sound.play(HELP);
            }
            case 4 -> openSettings();
        }
    }

    private void choosePauseItem() {
        switch (selected) {
            case 0 -> show("COUNTDOWN");
            case 1 -> retry();
            case 2 -> openSettings();
            case 3 -> mainMenu();
        }
    }

    private void confirmQuit() {
        if (quitChoice == 0) {
            closeQuit();
            return;
        }
        // Даём короткой последней ноте прозвучать без блокировки потока JavaFX.
        sound.silence();
        sound.music(null, false);
        sound.play(EXIT);
        var delay = new PauseTransition(Duration.millis(100));
        delay.setOnFinished(e -> Platform.exit());
        delay.play();
    }

    /** Единое действие для Enter, пробела и щелчка по кнопке. */
    private void activate() {
        if (quitting) {
            confirmQuit();
            return;
        }
        switch (page) {
            case "MENU" -> chooseMenuItem();
            case "PAUSE" -> choosePauseItem();
            case "SETTINGS", "LANGUAGE" -> chooseSetting();
            case "SOUNDS" -> activateSetting();
            case "MAPS" -> chooseMap(levels.get(selected));
            case "RECORDS" -> mainMenu();
            case "HELP" -> {
                if (selected == 0) navigate(1);
                else mainMenu();
            }
            case "RESULT" -> {
                if (frame - pageAt < DEFEAT_FRAMES) return;
                if (selected == 0) retry();
                else mainMenu();
            }
        }
    }

    private void navigate(int dir) {
        if (quitting) {
            int choice = Math.abs(dir) == 1 ? (dir > 0 ? 1 : 0) : 1 - quitChoice;
            if (choice != quitChoice) sound.play(MOVE);
            quitChoice = choice;
            return;
        }
        if (page.equals("RECORDS")) {
            if (Math.abs(dir) == 1) recordsPage(dir);
            return;
        }
        if (page.equals("HELP")) {
            selected = 1 - selected;
            sound.play(PAGE);
            return;
        }
        if (page.equals("SOUNDS")) {
            if (Math.abs(dir) == 1) adjustVolume(dir);
            else {
                selectSetting(Math.floorMod(selected + Integer.signum(dir), Screen.BACK_ROW + 1));
                sound.play(MOVE);
            }
            return;
        }
        int count = switch (page) {
            case "MENU" -> 5;
            case "PAUSE" -> 4;
            case "SETTINGS", "LANGUAGE" -> 3;
            case "MAPS" -> levels.size();
            case "RESULT" -> frame - pageAt >= DEFEAT_FRAMES ? 2 : 0;
            default -> 0;
        };
        if (count == 0) return;
        int jump = page.equals("MAPS") && Math.abs(dir) > 1 ? 2 : 1;
        selected = Math.floorMod(selected + jump * Integer.signum(dir), count);
        if (page.equals("MAPS")) refreshMenuMusic();
        sound.play(MOVE);
    }

    private void gameKey(KeyCode key, int dir) {
        if (key == KeyCode.ESCAPE) {
            pressPause();
        } else if (dir != 0) {
            steeringKey = key;
            if (page.equals("COUNTDOWN")) {
                if (countdownTurns.size() == 2) countdownTurns.remove();
                countdownTurns.add(dir);
            } else {
                while (!countdownTurns.isEmpty()) game.steer(countdownTurns.remove());
                game.steer(dir);
            }
        } else if (key == KeyCode.SPACE && page.equals("PLAY")) {
            if (game.rewind()) {
                countdownTurns.clear();
                steeringKey = null;
                sound.play(REWIND);
            } else sound.play(WAIT);
        }
    }

    void press(KeyCode key) {
        if (!held.add(key)) {
            if (page.equals("SOUNDS") && !quitting && Math.abs(direction(key)) == 1) adjustVolume(direction(key));
            return;
        }
        endDrag();
        hovered = NONE;
        if (key == KeyCode.F11) {
            toggleFullScreen();
            return;
        }
        int dir = direction(key);
        boolean enter = key == KeyCode.ENTER || key == KeyCode.SPACE;
        if (quitting) {
            if (key == KeyCode.ESCAPE) closeQuit();
            else if (enter) activate();
            else if (dir != 0) navigate(dir);
            return;
        }
        boolean arena = page.equals("PLAY") || page.equals("COUNTDOWN");
        if (key == KeyCode.M) toggleSound();
        else if (key == KeyCode.R && (arena || page.equals("PAUSE") || page.equals("RESULT"))) retry();
        else if (arena) gameKey(key, dir);
        else if (key == KeyCode.ESCAPE) {
            switch (page) {
                case "MENU" -> askQuit();
                case "PAUSE" -> show("COUNTDOWN");
                case "SETTINGS", "SOUNDS", "LANGUAGE" -> settingsBack();
                default -> mainMenu();
            }
        } else if (enter) activate();
        else if (dir != 0) navigate(dir);
    }

    private int gridX(double mx) { return (int) (mx * Pixels.SIZE / canvas.getWidth()); }

    private int gridY(double my) { return (int) (my * Pixels.SIZE / canvas.getHeight()); }

    // Неотрицательные номера совпадают с пунктами клавиатуры.
    private int target(int x, int y) {
        if (quitting) return Screen.quitButton(x, y);
        return switch (page) {
            case "MENU", "PAUSE" -> {
                boolean menu = page.equals("MENU");
                int margin = menu ? 31 : 40;
                int dy = y - (menu ? Screen.MENU_OPTIONS : Screen.PAUSE_OPTIONS);
                boolean inside = x >= margin && x < Pixels.SIZE - margin && dy >= 0 && dy < (menu ? 80 : 64);
                yield inside ? dy / 16 : NONE;
            }
            case "MAPS" -> x < 48 && y < 16 ? BACK_BUTTON : Screen.mapAt(x, y);
            case "RECORDS" -> switch (Screen.recordsArrow(x, y)) {
                case -1 -> PREVIOUS;
                case 1 -> NEXT;
                default -> y >= 172 ? BACK_BUTTON : NONE;
            };
            case "HELP" -> {
                if (y >= 26 && y < 39) yield x < 96 ? PREVIOUS : NEXT;
                if (y < 177) yield NONE;
                yield x < 38 ? PREVIOUS : x > 154 ? NEXT : BACK_BUTTON;
            }
            case "SETTINGS", "LANGUAGE" -> Screen.categoryAt(x, y);
            case "SOUNDS" -> Screen.settingAt(x, y);
            case "RESULT" -> frame - pageAt >= DEFEAT_FRAMES ? Screen.resultButton(x, y) : NONE;
            case "PLAY", "COUNTDOWN" -> x > 170 && y < 22 ? PAUSE_BUTTON : NONE;
            default -> NONE;
        };
    }

    private void pointAt(int item) {
        hovered = item;
        if (item < 0) return;
        if (quitting) quitChoice = item;
        else if (page.equals("SOUNDS")) selectSetting(item);
        else if (selected != item) {
            selected = item;
            if (page.equals("MAPS")) refreshMenuMusic();
        }
    }

    boolean hover(double mx, double my) {
        int item = target(gridX(mx), gridY(my));
        if (item != hovered && item != NONE) sound.play(MOVE);
        pointAt(item);
        return item != NONE;
    }

    void beginDrag(double mx, double my) {
        if (!page.equals("SOUNDS") || quitting) return;
        int x = gridX(mx), y = gridY(my);
        int item = Screen.settingAt(x, y);
        if (item < 0 || item >= CHANNELS.length || !Screen.onTrack(x, y)) return;
        pointAt(item);
        dragging = item;
        drag(mx);
    }

    void drag(double mx) {
        if (dragging == NONE) return;
        selected = dragging;
        changeVolume(Screen.sliderValue(gridX(mx)));
    }

    void endDrag() {
        if (dragging == NONE) return;
        dragging = NONE;
        if (CHANNELS[selected] != Sound.Channel.MUSIC) previewVolume();
    }

    void click(double mx, double my) {
        int x = gridX(mx), y = gridY(my);
        int item = target(x, y);
        pointAt(item);
        if (!quitting && page.equals("SOUNDS") && item >= 0 && item < CHANNELS.length) {
            if (x < Screen.SLIDER_LEFT - 5) adjustVolume(-1);
            else if (x > Screen.SLIDER_RIGHT + 5) adjustVolume(1);
            else if (Screen.onTrack(x, y)) changeVolume(Screen.sliderValue(x));
            else previewVolume();
            return;
        }
        switch (item) {
            case NONE -> {
                if (!quitting && page.equals("RECORDS")) mainMenu();
            }
            case BACK_BUTTON -> mainMenu();
            case PREVIOUS, NEXT -> {
                if (page.equals("HELP")) {
                    int targetPage = y < 39 ? (item == PREVIOUS ? 0 : 1) : 1 - selected;
                    if (targetPage != selected) navigate(1);
                } else recordsPage(item == PREVIOUS ? -1 : 1);
            }
            case PAUSE_BUTTON -> pressPause();
            default -> activate();
        }
    }

    // Весь фон окна, включая поля за пределами холста, соответствует видимой карте.
    private Color backdrop() {
        int rgb = screen.backdrop(displayedLevel());
        return Color.rgb(rgb >> 16, rgb >> 8 & 255, rgb & 255);
    }

    private void drawResult() {
        int age = frame - pageAt;
        if (age < DEFEAT_FRAMES) {
            screen.defeat(game, age);
            return;
        }
        int tallyAge = age - DEFEAT_FRAMES;
        boolean done = tallyAge >= Screen.Tally.END;
        screen.result(game, done ? stats : previousBests, done && newScore, done && newTime, tallyAge,
                selected);
    }

    void draw() {
        screen.begin(frame, displayedLevel());
        switch (page) {
            case "MENU" -> screen.menu(selected, level, checkpoints.get(level));
            case "SETTINGS", "LANGUAGE" -> screen.categories(selected, page.equals("LANGUAGE"));
            case "SOUNDS" -> screen.settings(selected, sound, level, previewUntil > frame);
            case "MAPS" -> screen.maps(selected, levels, checkpoints);
            case "RECORDS" -> screen.records(recordStats, levels, recordsAt);
            case "HELP" -> screen.help(selected);
            case "PLAY" -> screen.play(game);
            case "PAUSE" -> {
                screen.play(game);
                screen.paused(frame - pageAt, selected, db != null && !saveError);
            }
            case "COUNTDOWN" -> {
                screen.play(game);
                screen.countdown(game, frame - pageAt);
            }
            case "RESULT" -> drawResult();
        }
        if (quitting) screen.quit(frame - quitAt, quitChoice, db != null && !saveError);
        if (frame - toastAt < 150) screen.toast(toast);
        if (saveError) {
            screen.box(0, 0, 192, 10, Pixels.WINE);
            screen.center(1, screen.say("ОШИБКА ЗАПИСИ", "SAVE ERROR"), Pixels.WHITE, 1);
        }
        Pixels margins = screen.margins();
        background.setVisible(margins != null);
        if (margins != null) {
            double scale = canvas.getWidth() / Pixels.SIZE;
            background.setWidth(margins.width * scale);
            background.setHeight(margins.height * scale);
            paint(background, margins);
        }
        paint(canvas, screen);
        if (canvas.getScene() != null) canvas.getScene().setFill(backdrop());
    }

    private static void paint(Canvas layer, Pixels pixels) {
        GraphicsContext gc = layer.getGraphicsContext2D();
        gc.setImageSmoothing(false);
        gc.drawImage(pixels.image(), 0, 0, layer.getWidth(), layer.getHeight());
    }

    @Override
    public void stop() throws SQLException {
        sound.close();
        saveVolumes();
        if (page.equals("PLAY") || page.equals("COUNTDOWN")) save(game);
        if (db != null) db.close();
    }
}
