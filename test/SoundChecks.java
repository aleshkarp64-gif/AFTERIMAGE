package ui;

import javax.sound.sampled.*;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.concurrent.*;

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
        try (Sound sound=new Sound(output.line)) {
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

    // Дополнительная локальная проверка. По умолчанию тесты проходят без звука.
    static void device() throws Exception {
        SourceDataLine line=AudioSystem.getSourceDataLine(Sound.FORMAT);
        try (Sound sound=new Sound(line)) {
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
        }
    }

    public static void main(String[] args) throws Exception {
        simulated();
        if (args.length>0 && args[0].equals("device")) device();
    }
}
