package game;

import java.io.*;
import java.util.*;
import static game.Game.*;

/** Снимок для SQLite. Порядок чтения полей повторяет порядок записи. */
public class Snapshot {
    private static final int VERSION=5;

    public static byte[] write(Game g) throws IOException {
        var bytes=new ByteArrayOutputStream();
        try (var out=new DataOutputStream(bytes)) {
            out.writeInt(VERSION);
            out.writeInt(g.level.map.hashCode());
            for (int n : new int[]{g.seed,g.ticks,g.lives,g.position,g.direction,g.echo,g.anchor,
                    g.bonus,g.gems,g.catches,g.combo,g.comboLeft,g.shield,g.hitPixel,
                    g.reward,g.rewardCell,g.rewardTime,g.hurt,g.heal}) out.writeInt(n);
            out.writeBoolean(g.charged);
            out.writeBoolean(g.bannerTop);
            for (Collection<Integer> group : List.of(g.gold,g.history,g.marked)) {
                out.writeInt(group.size());
                for (int n : group) out.writeInt(n);
            }
            out.writeInt(g.trail.size());
            for (var entry:g.trail.entrySet()) {
                out.writeInt(entry.getKey());
                out.writeInt(entry.getValue());
            }
            out.writeInt(g.hazards.hunters.size());
            for (var h : g.hazards.hunters) {
                out.writeInt(h.from);
                out.writeInt(h.to);
                out.writeInt(h.elapsed);
                out.writeInt(h.wait);
                out.writeBoolean(h.flanker);
                out.writeBoolean(h.sprinter);
                out.writeInt(h.aim);
                out.writeInt(h.dashStep);
                out.writeInt(h.stepsLeft);
                out.writeInt(h.cooldown);
            }
            out.writeInt(g.hazards.tiles.size());
            for (var t : g.hazards.tiles) {
                out.writeInt(t.cell);
                out.writeInt(t.age);
            }
            out.writeInt(g.hazards.lastWall);
            var spikes=g.hazards.spikes;
            out.writeBoolean(spikes!=null);
            if (spikes!=null) {
                out.writeInt(spikes.first);
                out.writeInt(spikes.normal);
                out.writeInt(spikes.size);
                out.writeInt(spikes.age);
            }
            var laser=g.hazards.laser;
            out.writeBoolean(laser!=null);
            if (laser!=null) {
                out.writeInt(laser.origin);
                out.writeBoolean(laser.diagonal);
                out.writeInt(laser.warning);
                out.writeInt(laser.age);
            }
        }
        return bytes.toByteArray();
    }

    private static void check(boolean valid) throws IOException {
        if (!valid) throw new IOException("Invalid survival snapshot");
    }

    public static Game read(Level level,byte[] bytes) throws IOException {
        try (var in=new DataInputStream(new ByteArrayInputStream(bytes))) {
            int version=in.readInt();
            check((version==4 || version==VERSION) && in.readInt()==level.map.hashCode());
            Game g=new Game(level,in.readInt());
            g.ticks=in.readInt();
            g.lives=in.readInt();
            g.position=in.readInt();
            g.direction=in.readInt();
            g.echo=in.readInt();
            g.anchor=in.readInt();
            g.bonus=in.readInt();
            g.gems=in.readInt();
            g.catches=in.readInt();
            g.combo=in.readInt();
            g.comboLeft=in.readInt();
            g.shield=in.readInt();
            int oldDuration=version==4 ? in.readInt() : 0;
            g.hitPixel=version==4 ? g.position : in.readInt();
            g.reward=in.readInt();
            g.rewardCell=in.readInt();
            g.rewardTime=in.readInt();
            g.hurt=in.readInt();
            g.heal=in.readInt();
            g.charged=in.readBoolean();
            g.bannerTop=version==4 ? g.position/STRIDE>=Level.HEIGHT*TILE/2 : in.readBoolean();
            check(g.ticks>=0 && g.lives>0 && g.lives<=3 && !level.wall(cell(g.position)));
            check(List.of(-Level.WIDTH,-1,0,1,Level.WIDTH).contains(g.direction));
            check(g.anchor==-1 || !level.wall(g.anchor));
            check(g.echo==-1 || !level.wall(cell(g.echo)));
            for (Collection<Integer> group : List.of(g.gold,g.history)) {
                int count=in.readInt();
                check(count>=0 && count<=DELAY);
                group.clear();
                for (int i=0;i<count;i++) {
                    int n=in.readInt();
                    check(!level.wall(group==g.history ? cell(n) : n));
                    group.add(n);
                }
            }
            check(g.gold.size()==4);
            if (version==4) {
                // Старая версия хранила только три секунды. Берём известный участок от метки.
                if (g.anchor>=0) {
                    g.marked.add(g.anchor);
                    int start=g.history.lastIndexOf(center(g.anchor));
                    for (int p:g.history.subList(Math.max(0,start),g.history.size())) g.marked.add(cell(p));
                    g.marked.add(cell(g.position));
                }
                if (g.history.size()==DELAY && g.echo<0) g.echo=g.history.getFirst();
            } else {
                int count=in.readInt();
                check(count>=0 && count<=level.floor.size());
                for (int j=0;j<count;j++) {
                    int n=in.readInt();
                    check(!level.wall(n));
                    g.marked.add(n);
                }
                check(g.anchor<0 ? g.marked.isEmpty() : g.marked.contains(g.anchor) && g.marked.contains(cell(g.position)));
            }
            int trailSize=in.readInt();
            check(trailSize>=0 && trailSize<=level.floor.size());
            for (int j=0;j<trailSize;j++) {
                int n=in.readInt(), end=version==4 ? g.ticks+oldDuration : in.readInt();
                check(!level.wall(n) && end>g.ticks && end-g.ticks<=TRAP);
                g.trail.put(n,end);
            }
            g.hazards.hunters.clear();
            int hunters=in.readInt();
            check(hunters==g.hazards.count(g.wave()));
            for (int i=0;i<hunters;i++) {
                int from=in.readInt(), to=in.readInt(), elapsed=in.readInt(), wait=in.readInt();
                check(!level.wall(from) && !level.wall(to) && Level.distance(from,to)<=1);
                check(elapsed>=0 && elapsed<g.hazards.period(g.wave()) && wait>=0 && wait<=180);
                var h=new Hazards.Hunter(from,in.readBoolean(),wait);
                h.to=to;
                h.elapsed=elapsed;
                h.sprinter=version==4 ? i==2 : in.readBoolean();
                if (version>=5) {
                    h.aim=in.readInt();
                    h.dashStep=in.readInt();
                    h.stepsLeft=in.readInt();
                    h.cooldown=in.readInt();
                    check(h.aim>=0 && h.aim<=Hazards.WINDUP && h.stepsLeft>=0 && h.stepsLeft<=6);
                    check(h.cooldown>=0 && h.cooldown<=180);
                    if (h.stepsLeft>0) {
                        check(h.sprinter && (Math.abs(h.dashStep)==1 || Math.abs(h.dashStep)==Level.WIDTH));
                        check(h.elapsed<Hazards.DASH_SPEED);
                        for (int k=1;k<=h.stepsLeft;k++) check(!level.wall(from+k*h.dashStep));
                    } else check(h.aim==0 && h.dashStep==0);
                }
                g.hazards.hunters.add(h);
            }
            int tiles=in.readInt();
            check(tiles>=0 && tiles<=4);
            for (int i=0;i<tiles;i++) {
                var t=new Hazards.HotTile(in.readInt());
                t.age=in.readInt();
                check(!level.wall(t.cell) && t.age>=0 && t.age<=Hazards.WARNING+Hazards.HOT_LIFE);
                g.hazards.tiles.add(t);
            }
            if (version>=5) {
                g.hazards.lastWall=in.readInt();
                check(g.hazards.lastWall==-1 || !level.wall(g.hazards.lastWall));
                if (in.readBoolean()) {
                    var s=new Hazards.Spikes(in.readInt(),in.readInt(),in.readInt());
                    s.age=in.readInt();
                    check(s.attached(level) && s.age>=0 && s.age<Hazards.Spikes.END);
                    g.hazards.spikes=s;
                }
                if (in.readBoolean()) {
                    int origin=in.readInt();
                    check(!level.wall(origin));
                    var laser=new Hazards.Laser(level,origin,in.readBoolean(),in.readInt());
                    laser.age=in.readInt();
                    check(laser.warning>=96 && laser.warning<=WAVE && laser.age>=0 && !laser.ended());
                    g.hazards.laser=laser;
                }
            }
            check(in.available()==0);
            return g;
        }
    }
}
