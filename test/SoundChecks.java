package ui;

import javax.sound.sampled.*;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.io.BufferedInputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.zip.CRC32;
import java.util.concurrent.*;
import game.Level.Theme;
import static ui.Sound.Channel.*;
import static ui.Sound.Tone.*;

/** Проверяем выходные байты и состояние линии независимо от громкости на ПК. */
public class SoundChecks {
    static void check(boolean ok,String name) {
        if (!ok) throw new AssertionError(name);
    }

    static class Output {
        final BlockingQueue<byte[]> played=new LinkedBlockingQueue<>();
        final BlockingQueue<String> events=new LinkedBlockingQueue<>();
        final ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        volatile boolean running, closed;
        final SourceDataLine line=(SourceDataLine)Proxy.newProxyInstance(
                getClass().getClassLoader(),new Class<?>[]{SourceDataLine.class},(object,method,args) -> {
                    switch (method.getName()) {
                        case "open": return null;
                        case "getBufferSize": return 2048;
                        case "start": running=true; bytes.reset(); events.offer("start"); return null;
                        case "write":
                            check(running,"writing stopped line");
                            int count=(Integer)args[2];
                            bytes.write((byte[])args[0],(Integer)args[1],count);
                            Thread.sleep(2);
                            return count;
                        case "stop": running=false; return null;
                        case "flush":
                            check(!running,"must stop before flushing");
                            played.offer(bytes.toByteArray());
                            return null;
                        case "close": closed=true; events.offer("close"); return null;
                        default: throw new AssertionError(method.getName());
                    }
                });
    }

    static void simulated() throws Exception {
        Output output=new Output();
        try (Sound sound=new Sound(output.line, true)) {
            sound.play(523,659,784);
            check("start".equals(output.events.poll(2,TimeUnit.SECONDS)),"starts");
            byte[] pcm=output.played.poll(2,TimeUnit.SECONDS);
            check(pcm!=null && pcm.length==3*3200+2048 && !output.running,"short whole cue");
            check(!Arrays.equals(pcm,new byte[pcm.length]),"sound present");
            for (int i=pcm.length-2048;i<pcm.length;i++) check(pcm[i]==0,"silent tail");
            check(output.events.poll(120,TimeUnit.MILLISECONDS)==null,"no restart on idle");
            sound.play(240,155,92);
            check("start".equals(output.events.poll(2,TimeUnit.SECONDS)),"damage starts");
            for (int i=0;i<30;i++) sound.play(370);
            sound.setEnabled(false);
            check(output.played.poll(2,TimeUnit.SECONDS)!=null && !output.running,"mute stops playback");
            sound.play(640);
            check(output.events.poll(120,TimeUnit.MILLISECONDS)==null,"nothing after mute");
            sound.setEnabled(true);
            sound.play(940,620,420);
            check("start".equals(output.events.poll(2,TimeUnit.SECONDS)),"unmute");
            sound.play(570,780);
            sound.silence();
            check(output.played.poll(2,TimeUnit.SECONDS)!=null && !output.running,"pause");
            check(output.events.poll(120,TimeUnit.MILLISECONDS)==null,"no stale notes");
        }
        check("close".equals(output.events.poll(2,TimeUnit.SECONDS)) && output.closed,"device closed");
        System.out.println("Sound: silent tail, bounded queue, stop, mute, pause, close OK");
    }

    static int sample(byte[] data, int index) {
        return (data[index * 2] & 255) | (data[index * 2 + 1] << 8);
    }

    static byte[] read(Sound sound, int frames) {
        byte[] out = new byte[frames * 2];
        check(sound.render(out) == out.length, "incomplete mix");
        return out;
    }

    static void musicLoops() throws Exception {
        var fingerprints = new HashSet<Integer>();
        for (Theme theme : Theme.values()) {
            String file = "/music/" + theme.name().toLowerCase(Locale.ROOT) + ".wav";
            try (var raw = SoundChecks.class.getResourceAsStream(file);
                    var stream = AudioSystem.getAudioInputStream(new BufferedInputStream(raw));
                    Sound sound = new Sound(null, false)) {
                check(stream.getFormat().matches(Sound.FORMAT), file);
                int frames = (int)stream.getFrameLength();
                check(frames > 22050 * 50, "short track");
                byte[] expected = stream.readAllBytes();
                check(fingerprints.add(Arrays.hashCode(expected)), "identical map music");
                sound.music(theme, true);
                byte[] played = read(sound, frames + 22050);
                int peak = 0;
                long sum = 0;
                for (int i = 4410; i < frames + 22050; i++) {
                    int v = sample(played, i);
                    if (v != 4 * sample(expected, i % frames)) throw new AssertionError("loop " + i);
                    peak = Math.max(peak, Math.abs(v));
                    sum += v * v;
                }
                double rms = Math.sqrt((double) sum / (frames + 22050 - 4410));
                check(peak <= 7400 && rms > 1000 && rms < 1460, "music level at 100%");
                check(Math.abs(sample(played, frames - 1) - sample(played, frames)) < 80, "loop seam");
                sound.music(null, false);
                check(sound.render(new byte[440]) == 0, "no music outside arena");
                sound.preview(theme);
                read(sound, 16384);
                sound.music(null, false);
                sound.music(theme, false);
                byte[] resumed = read(sound, 8192);
                check(Arrays.equals(resumed, 8820, 16384, played, 44100 + 8820, 44100 + 16384),
                        "preview changed paused song position");
                System.out.printf(Locale.ROOT, "%s: %.2fs, peak %d, RMS %.1f, full loop & resume OK%n",
                        theme, frames / 22050.0, peak, rms);
            }
        }
    }

    // Контрольные суммы взяты из JAR 2.3.1 без паузы звуковой карты.
    static void turnSounds() {
        var turns = new Sound.Tone[]{LEFT, RIGHT, UP, DOWN};
        long[] original = {0x54a29ee0L, 0xb20f5ec7L, 0x565ef422L, 0xeea1dcdeL};
        try (var sound = new Sound(null, false)) {
            for (int n = 0; n < turns.length; n++) {
                sound.play(turns[n]);
                byte[] clip = read(sound, 540);
                check(sound.render(new byte[2]) == 0, "turn too long");
                CRC32 hash = new CRC32();
                for (int i = 0; i < 540; i++) {
                    int v = sample(clip, i);
                    int old = (int)Math.round(v / 9.6);
                    check(v == Math.round(old * 12 * .80), "20% quieter turns");
                    hash.update(old);
                    hash.update(old >> 8);
                }
                check(hash.getValue() == original[n], "2.3.1 sound " + turns[n]);
            }
        }
        System.out.println("All four turn sounds match 2.3.1 after gain adjustment");
    }

    static void levels() {
        try (var sound = new Sound(null, false); var ref = new Sound(null, false)) {
            sound.play(MOVE);
            byte[] menu = read(sound, 1600);
            sound.volume(MENU, 50);
            sound.volume(MASTER, 50);
            sound.play(MOVE);
            byte[] quarter = read(sound, 1600);
            int peak = 0;
            for (int i = 0; i < 1600; i++) {
                peak = Math.max(peak, Math.abs(sample(menu, i)));
                check(sample(menu, i) / 4 == sample(quarter, i), "master x menu");
            }
            check(peak > 3300 && peak < 4400, "menu level at 100%");
            sound.volume(MASTER, 110);
            sound.volume(MENU, -1);
            sound.play(SETTINGS);
            check(sound.volume(MASTER) == 100 && sound.volume(MENU) == 0, "clamp");
            check(sound.render(new byte[440]) == 0, "mute menu");
            sound.music(Theme.REEF, true);
            ref.music(Theme.REEF, true);
            sound.volume(EFFECTS, 0);
            sound.play(RIGHT);
            sound.play(440);
            sound.play(UNMUTE);
            check(Arrays.equals(read(sound, 8192), read(ref, 8192)), "music alone");
            sound.volume(EFFECTS, 100);
            sound.volume(MUSIC, 50);
            sound.play(440);
            sound.play(LEFT);
            byte[] mixed = read(sound, 2205);
            byte[] track = read(ref, 2205);
            short[] cue = Sound.samples(new int[]{440}, EFFECTS);
            short[] tap = Sound.turnSamples(LEFT.notes[0]);
            for (int i = 0; i < 2205; i++) {
                int v = sample(track, i) / 2;
                if (i < cue.length) v += cue[i];
                if (i < tap.length) v += tap[i];
                check(sample(mixed, i) == v, "mix preserves turn and event");
            }
            sound.volume(MUSIC, 0);
            check(sound.render(mixed) == 0, "music off");
            sound.play(440);
            byte[] effect = read(sound, 1600);
            int effectPeak = 0;
            for (int i = 0; i < 1600; i++) effectPeak = Math.max(effectPeak, Math.abs(sample(effect, i)));
            check(effectPeak > 6000 && effectPeak < 8000, "effect level at 100%");
            sound.volume(MUSIC, 80);
            read(sound, 440);
            sound.setEnabled(false);
            check(sound.render(mixed) == 0, "mute all");
            sound.setEnabled(true);
            read(sound, 440);
            sound.volume(MASTER, 0);
            sound.play(LEFT);
            check(sound.render(mixed) == 0, "master off");
            System.out.println("Menu peak " + peak + ", effect peak " + effectPeak + ", volume limits, mixer, individual mutes and M OK");
        }
    }

    static void newTracks() throws Exception {
        var ids = new HashSet<Integer>();
        for (Theme theme : Theme.values()) {
            String name = "/music/menu-" + theme.name().toLowerCase(Locale.ROOT) + ".wav";
            try (var stream = AudioSystem.getAudioInputStream(new BufferedInputStream(
                         SoundChecks.class.getResourceAsStream(name)));
                    var sound = new Sound(null, false)) {
                byte[] source = stream.readAllBytes();
                int frames = source.length / 2;
                check(frames > 20 * 22050 && ids.add(Arrays.hashCode(source)), "unique menu track");
                sound.menuMusic(theme);
                byte[] played = read(sound, frames + 1024);
                for (int i = 4410; i < frames + 1024; i++)
                    if (sample(played, i) != 4 * sample(source, i % frames)) throw new AssertionError(name);
                check(Math.abs(sample(played, frames - 1) - sample(played, frames)) < 160, "menu loop seam");
                sound.music(theme, true);
                read(sound, 8000);
                sound.menuMusic(theme);
                byte[] tail = read(sound, 6000);
                for (int i = 4410; i < 6000; i++) check(sample(tail, i) == 4 * sample(source, i + 1024),
                        "separate menu clock");
            }
        }
        try (var sound = new Sound(null, false)) {
            int[] sum = new int[15000];
            for (var tone : new Sound.Tone[]{LASER, SPIKES, DASH}) {
                sound.play(tone);
                byte[] clip = new byte[30000];
                int len = sound.render(clip) / 2;
                check(len > 5000 && len < sum.length && ids.add(Arrays.hashCode(clip)), "unique SFX " + tone);
                int peak = 0;
                for (int i = 0; i < len; i++) {
                    int v = sample(clip, i);
                    peak = Math.max(peak, Math.abs(v));
                    sum[i] += v;
                }
                check(peak > 6000 && peak < 7500 && sample(clip, len - 1) == 0, "hazard envelope");
            }
            sound.play(LASER);
            sound.play(SPIKES);
            sound.play(DASH);
            sound.play(LEFT);
            sound.play(440);
            short[] turn = Sound.turnSamples(LEFT.notes[0]);
            short[] hit = Sound.samples(new int[]{440}, EFFECTS);
            byte[] mix = new byte[30000];
            sound.render(mix);
            for (int i = 0; i < sum.length; i++) {
                if (i < turn.length) sum[i] += turn[i];
                if (i < hit.length) sum[i] += hit[i];
                check(sample(mix, i) == sum[i], "hazards are independent of turn and injury");
            }
            sound.play(DASH);
            sound.volume(EFFECTS, 0);
            sound.play(SPIKES);
            check(sound.render(mix) == 0, "effect slider silences hazards");
        }
        System.out.println("4 unique menu loops, crossfades, independent positions, 3 hazard sounds & mixer OK");
    }

    // Дополнительная локальная проверка. По умолчанию тесты проходят без звука.
    static void device() throws Exception {
        SourceDataLine line=AudioSystem.getSourceDataLine(Sound.FORMAT);
        try (Sound sound=new Sound(line, true)) {
            sound.volume(MASTER, 5);
            for (int i=0;i<3;i++) {
                long before=line.getLongFramePosition();
                sound.play(523,659,784);
                long end=System.nanoTime()+2_000_000_000L;
                while (System.nanoTime()<end && (!line.isOpen() || line.getLongFramePosition()<=before || line.isRunning()))
                    Thread.sleep(10);
                long after=line.getLongFramePosition();
                check(after>before && !line.isRunning() && !line.isActive(),"device stopped");
                Thread.sleep(180);
                check(line.getLongFramePosition()==after && !line.isActive(),"no loop on real output");
                System.out.println("Device: "+(after-before)+" frames, idle after signal");
            }
            sound.play(940,620,420);
            Thread.sleep(60);
            sound.setEnabled(false);
            Thread.sleep(130);
            check(!line.isRunning() && !line.isActive(),"hardware mute");
            sound.music(Theme.REEF, true);
            long start = line.getLongFramePosition();
            sound.setEnabled(true);
            Thread.sleep(260);
            check(line.isRunning() && line.getLongFramePosition() > start, "device plays music");
            sound.play(LEFT);
            sound.play(523, 659);
            Thread.sleep(190);
            check(line.isRunning(), "mix keeps music playing");
            sound.music(null, false);
            Thread.sleep(180);
            check(!line.isRunning() && !line.isActive(), "music pause");
            System.out.println("Device: music, effects, turn and stop OK");
        }
    }

    public static void main(String[] args) throws Exception {
        turnSounds();
        check(!Arrays.equals(Sound.Tone.MAPS.notes, Sound.Tone.RECORDS.notes), "two different buttons");
        levels();
        musicLoops();
        newTracks();
        simulated();
        if (args.length>0 && args[0].equals("device")) device();
    }
}
