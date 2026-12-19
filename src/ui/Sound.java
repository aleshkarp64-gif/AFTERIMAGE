package ui;

import game.Level.Theme;
import javax.sound.sampled.*;
import java.io.*;
import java.nio.*;
import java.util.*;

/** Музыка, сигналы и повороты используют один выход. Смешиваем их порциями по 10 мс. */
public class Sound implements AutoCloseable {
    enum Channel {
        MASTER("ОБЩАЯ", "MASTER"), MENU("МЕНЮ", "MENU SFX"), EFFECTS("ЭФФЕКТЫ", "EFFECTS"), MUSIC("МУЗЫКА", "MUSIC");

        final String label, english;
        Channel(String label, String english) { this.label = label; this.english = english; }
    }

    enum Tone {
        MOVE(370), BACK(494, 330), START(440, 660), RETRY(392, 523, 784),
        MAPS(440, 554), SELECT_MAP(523, 784), RECORDS(523, 659, 880), PAGE(587, 740),
        HELP(587, 784), SETTINGS(392, 494), UNMUTE(640, 960), PAUSE(494, 392), FULLSCREEN(440, 880),
        ASK_QUIT(330, 262), CANCEL(330, 494), EXIT(220),
        THREE(392), TWO(494), ONE(587), GO(784, 1047),
        LEFT(294), RIGHT(330), UP(392), DOWN(247), LASER, SPIKES, DASH,
        REWIND(940, 620, 420), WAIT(196), REWARD(659, 831, 988, 1319),
        TIME_POINTS(523), GEM_POINTS(659), TRAP_POINTS(784),
        TOTAL(659, 784), RECORD(784, 988, 1175, 1568);

        final int[] notes;
        Tone(int... notes) { this.notes = notes; }

        boolean shortTap() { return this == LEFT || this == RIGHT || this == UP || this == DOWN; }

        Channel channel() {
            return switch (this) {
                case THREE, TWO, ONE, GO, LEFT, RIGHT, UP, DOWN, REWIND, WAIT, REWARD, LASER, SPIKES, DASH,
                        TIME_POINTS, GEM_POINTS, TRAP_POINTS, TOTAL, RECORD -> Channel.EFFECTS;
                default -> Channel.MENU;
            };
        }
    }

    static final AudioFormat FORMAT = new AudioFormat(22050, 16, 1, true, false);
    // Уровни до ползунков. Даже вместе мелодия, сигнал и поворот помещаются в 16 бит.
    private static final int MUSIC_GAIN = 4;
    private static final double TURN_GAIN = 12 * .80;
    private static final int MENU_PEAK = 4400, EFFECT_PEAK = 8000;
    private static final Map<Theme, short[]> TRACKS = new EnumMap<>(Theme.class);
    private static final Map<Theme, short[]> MENUS = new EnumMap<>(Theme.class);
    private static final Map<Tone, short[]> HAZARDS = new EnumMap<>(Tone.class);

    // Читаем файлы один раз, до первого игрового кадра.
    static {
        for (Theme theme : Theme.values()) {
            String name = theme.name().toLowerCase(Locale.ROOT);
            TRACKS.put(theme, load(name));
            MENUS.put(theme, load("menu-" + name));
        }
        for (Tone tone : List.of(Tone.LASER, Tone.SPIKES, Tone.DASH))
            HAZARDS.put(tone, load(tone.name().toLowerCase(Locale.ROOT)));
    }

    private static short[] load(String name) {
        try (var file = Sound.class.getResourceAsStream("/music/" + name + ".wav")) {
            if (file == null) return null;
            try (var in = AudioSystem.getAudioInputStream(new BufferedInputStream(file))) {
                if (!in.getFormat().matches(FORMAT)) return null;
                var data = ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                if (!data.hasRemaining()) return null;
                short[] samples = new short[data.remaining()];
                data.get(samples);
                return samples;
            }
        } catch (IOException | UnsupportedAudioFileException ex) {
            System.err.println(name + " " + ex.getMessage());
            return null;
        }
    }

    private static final class Cue {
        final Channel channel;
        final short[] data;
        int at;

        Cue(Channel channel, short[] data) {
            this.channel = channel;
            this.data = data;
        }
    }

    private final int[] levels = new int[Channel.values().length];
    private final int[] positions = new int[Theme.values().length];
    private final int[] menuPositions = new int[Theme.values().length];
    private final List<Cue> hazards = new ArrayList<>(3);
    private final Thread worker;
    private volatile boolean closed;
    private boolean enabled = true;
    private Cue cue, pending, tap;
    private Theme music;
    private boolean menu;
    private short[] outgoing;
    private int outgoingAt, outgoingGain;
    private int fade;
    private int previewAt = -1;

    public Sound() { this(null, true); }

    // В автономной записи и тестах render вызывается вручную с теми же данными.
    Sound(SourceDataLine device, boolean live) {
        Arrays.fill(levels, 100);
        worker = new Thread(() -> listen(device), "pixel-sound");
        worker.setDaemon(true);
        if (live) worker.start();
    }

    public synchronized boolean enabled() { return enabled; }

    public synchronized void setEnabled(boolean on) {
        enabled = on;
        if (!on) silence();
        notifyAll();
    }

    synchronized int volume(Channel channel) { return levels[channel.ordinal()]; }

    synchronized void volume(Channel channel, int percent) {
        levels[channel.ordinal()] = Math.clamp(percent, 0, 100);
        if (percent <= 0) {
            if (channel == Channel.MASTER) silence();
            if (channel == Channel.EFFECTS) {
                tap = null;
                hazards.clear();
            }
            if (pending != null && pending.channel == channel) pending = null;
            if (cue != null && cue.channel == channel) cue = null;
            if (channel == Channel.MUSIC) {
                fade = 0;
                outgoing = null;
            }
        }
        notifyAll();
    }

    synchronized void music(Theme theme, boolean restart) {
        switchTrack(theme, false, restart);
    }

    synchronized void menuMusic(Theme theme) { switchTrack(theme, true, false); }

    // Для меню и забега на одной карте храним разные позиции. Плавный переход длится 0,2 с.
    private void switchTrack(Theme theme, boolean inMenu, boolean restart) {
        if (theme == music && menu == inMenu && previewAt < 0 && !restart) return;
        outgoing = theme != null && fade > 0 ? track() : null;
        if (outgoing != null) {
            outgoingAt = previewAt >= 0 ? previewAt : (menu ? menuPositions : positions)[music.ordinal()];
            outgoingGain = fade;
        }
        menu = inMenu;
        fade = 0;
        previewAt = -1;
        music = theme;
        if (theme != null && restart) positions[theme.ordinal()] = 0;
        notifyAll();
    }

    // Прослушивание в настройках не меняет позицию мелодии на паузе.
    synchronized void preview(Theme theme) {
        if (!audible(Channel.MUSIC)) return;
        if (previewAt < 0) {
            music(theme, false);
            previewAt = 0;
        }
    }

    public synchronized void silence() {
        cue = pending = tap = null;
        hazards.clear();
        outgoing = null;
        if (previewAt >= 0) music(null, false);
        fade = 0;
    }

    private boolean audible(Channel channel) {
        return enabled && !closed && levels[Channel.MASTER.ordinal()] > 0 && levels[channel.ordinal()] > 0;
    }

    synchronized void play(Tone tone) {
        if (!audible(tone.channel())) return;
        if (tone == Tone.MOVE && pending != null) return;
        if (HAZARDS.containsKey(tone)) {
            short[] data = HAZARDS.get(tone);
            if (data == null) return;
            hazards.removeIf(effect -> effect.data == data);
            hazards.add(new Cue(Channel.EFFECTS, data));
        } else if (tone.shortTap()) tap = new Cue(Channel.EFFECTS, turnSamples(tone.notes[0]));
        else pending = new Cue(tone.channel(), samples(tone.notes, tone.channel()));
        notifyAll();
    }

    public synchronized void play(int... hz) {
        if (!audible(Channel.EFFECTS) || hz.length == 0) return;
        pending = new Cue(Channel.EFFECTS, samples(hz, Channel.EFFECTS));
        notifyAll();
    }

    // Щелчок 2.3.1. Сохраняем 20 мс прямоугольной волны и усиливаем готовый сигнал.
    static short[] turnSamples(int hz) {
        int frames = 440;
        short[] data = new short[frames + 100];
        for (int i = 0; i < frames; i++) {
            int volume = Math.min(i * 45, (frames - i) * 2) / 2;
            int halfPeriod = i * hz * 2 / (int) FORMAT.getSampleRate();
            int value = halfPeriod % 2 == 0 ? volume : -volume;
            data[i] = (short) Math.round(TURN_GAIN * value);
        }
        return data;
    }

    // У меню и остальных эффектов остаётся мягкое начало и плавное затухание.
    static short[] samples(int[] notes, Channel channel) {
        int frames = 1500;
        int peak = channel == Channel.MENU ? MENU_PEAK : EFFECT_PEAK;
        short[] data = new short[notes.length * (frames + 100)];
        for (int n = 0; n < notes.length; n++) {
            for (int i = 0; i < frames; i++) {
                double t = (double) i / frames;
                double envelope = Math.min(1, i / 85.0) * (1 - t);
                double phase = 2 * Math.PI * notes[n] * i / FORMAT.getSampleRate();
                double wave = .82 * Math.sin(phase) + .18 * Math.sin(2 * phase);
                data[n * (frames + 100) + i] = (short) (peak * envelope * wave);
            }
        }
        return data;
    }

    private short[] track() { return audible(Channel.MUSIC) ? (menu ? MENUS : TRACKS).get(music) : null; }

    private int next(Cue sound) {
        return sound.data[sound.at++] * levels[sound.channel.ordinal()] / 100;
    }

    /** Заполняем буфер без ожидания устройства. Когда все звуки закончились, возвращаем ноль. */
    synchronized int render(byte[] out) {
        short[] track = track();
        int offset = 0;
        while (offset + 1 < out.length) {
            if (cue == null && pending != null) {
                cue = pending;
                pending = null;
            }
            if (track == null && cue == null && tap == null && hazards.isEmpty()) break;
            int sample = 0;
            if (track != null) {
                int slot = music.ordinal();
                if (fade < 4410) fade++;
                int[] cursors = menu ? menuPositions : positions;
                int position = previewAt >= 0 ? previewAt++ : cursors[slot]++;
                sample = track[position] * MUSIC_GAIN * levels[Channel.MUSIC.ordinal()] / 100 * fade / 4410;
                if (outgoing != null) {
                    sample += outgoing[outgoingAt++] * MUSIC_GAIN * levels[Channel.MUSIC.ordinal()] / 100
                            * (4410 - fade) / 4410 * outgoingGain / 4410;
                    if (outgoingAt == outgoing.length) outgoingAt = 0;
                    if (fade == 4410) outgoing = null;
                }
                if (cursors[slot] == track.length) cursors[slot] = 0;
                if (previewAt == track.length) previewAt = 0;
            }
            if (cue != null) {
                sample += next(cue);
                if (cue.at == cue.data.length) cue = null;
            }
            if (tap != null) {
                sample += next(tap);
                if (tap.at == tap.data.length) tap = null;
            }
            for (int k = hazards.size() - 1; k >= 0; k--) {
                Cue effect = hazards.get(k);
                sample += next(effect);
                if (effect.at == effect.data.length) hazards.remove(k);
            }
            sample = Math.clamp(sample * levels[Channel.MASTER.ordinal()] / 100, -32768, 32767);
            out[offset++] = (byte) sample;
            out[offset++] = (byte) (sample >> 8);
        }
        return offset;
    }

    private synchronized void awaitAudio() throws InterruptedException {
        while (!closed && pending == null && tap == null && hazards.isEmpty() && track() == null) wait();
    }

    private void listen(SourceDataLine device) {
        try (SourceDataLine line = device != null ? device : AudioSystem.getSourceDataLine(FORMAT)) {
            line.open(FORMAT, 2048);
            byte[] block = new byte[440], silence = new byte[line.getBufferSize()];
            while (!closed) {
                awaitAudio();
                if (closed) return;
                line.start();
                try {
                    int length;
                    while (!closed && (length = render(block)) > 0) {
                        for (int at = 0; at < length;) {
                            int written = line.write(block, at, length - at);
                            if (written <= 0) return;
                            at += written;
                        }
                    }
                    // В конце буфер устройства содержит тишину, последняя нота не зацикливается.
                    if (!closed) line.write(silence, 0, silence.length);
                } finally {
                    line.stop();
                    line.flush();
                }
            }
        } catch (LineUnavailableException | IllegalArgumentException | InterruptedException ex) {
            // Без аудиоустройства игра продолжает работать.
        }
    }

    @Override
    public synchronized void close() {
        closed = true;
        silence();
        worker.interrupt();
    }
}
