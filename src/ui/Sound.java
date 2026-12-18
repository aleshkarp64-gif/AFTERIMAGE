package ui;

import javax.sound.sampled.*;
import java.util.concurrent.*;

/** Один сигнал звучит целиком, в очереди ждёт только самое свежее событие. */
public class Sound implements AutoCloseable {
    static final AudioFormat FORMAT=new AudioFormat(22050,16,1,true,false);
    private record Cue(int generation,int[] notes) {}
    private final BlockingQueue<Cue> pending=new ArrayBlockingQueue<>(1);
    private final Thread worker;
    private volatile int generation;
    private volatile boolean enabled=true, closed;

    public Sound() { this(null); }

    Sound(SourceDataLine device) {
        worker=new Thread(() -> listen(device),"pixel-sound");
        worker.setDaemon(true);
        worker.start();
    }

    public boolean enabled() { return enabled; }

    public void setEnabled(boolean on) {
        enabled=on;
        if (!on) silence();
    }

    public void silence() {
        generation++;
        pending.clear();
    }

    public void play(int... hz) {
        if (!enabled || closed || hz.length==0) return;
        pending.clear();
        pending.offer(new Cue(generation,hz));
    }

    // Плавная атака и спад. В конце оставляем целый буфер тишины для звуковой карты.
    static byte[] samples(int[] notes,int tailBytes) {
        byte[] pcm=new byte[notes.length*3200+tailBytes];
        for (int n=0;n<notes.length;n++) {
            for (int i=0;i<1500;i++) {
                int volume=Math.min(i*45,(1500-i)*2);
                int value=i*notes[n]*2/22050%2==0 ? volume : -volume;
                int index=n*3200+2*i;
                pcm[index]=(byte)value;
                pcm[index+1]=(byte)(value>>8);
            }
        }
        return pcm;
    }

    private void listen(SourceDataLine device) {
        try (SourceDataLine line=device!=null ? device : AudioSystem.getSourceDataLine(FORMAT)) {
            line.open(FORMAT,2048);
            while (!closed) {
                Cue cue=pending.take();
                byte[] pcm=samples(cue.notes,line.getBufferSize());
                if (cue.generation!=generation || !enabled) continue;
                line.start();
                try {
                    // Порции по 10 мс позволяют прервать даже длинный сигнал при паузе.
                    int offset=0;
                    while (offset<pcm.length && cue.generation==generation && !closed) {
                        int written=line.write(pcm,offset,Math.min(440,pcm.length-offset));
                        if (written<=0) break;
                        offset+=written;
                    }
                } finally {
                    // К этому моменту в буфере только нули либо сигнал отменён.
                    line.stop();
                    line.flush();
                }
            }
        } catch (LineUnavailableException | IllegalArgumentException | InterruptedException ex) {
            // Без аудиоустройства игра продолжает работать.
        }
    }

    @Override public void close() {
        closed=true;
        silence();
        worker.interrupt();
    }
}
