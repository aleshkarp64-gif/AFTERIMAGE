package ui;

import game.*;
import data.Database;
import static game.Game.*;
import static game.Level.WIDTH;

/** Вид комнаты и экранов меню. Состояние игры здесь только читается. */
public class Screen extends Pixels {
    private static final int MINT=0x5bffb0, AMBER=0xff9c32, PINK=0xff477e, PEACH=0xffce78;
    private int clock;

    public static String two(int n) { return n < 10 ? "0" + n : "" + n; }
    private String time(int ticks) { return two(ticks/3600) + ":" + two(ticks/60%60); }
    private int x(int cell) { return 6 + cell % WIDTH * TILE; }
    private int y(int cell) { return 6 + cell / WIDTH * TILE; }
    private int px(int p) { return 6 + p % STRIDE; }
    private int py(int p) { return 6 + p / STRIDE; }

    public void begin(int frame) {
        clock = frame;
        box(0,0,SIZE,SIZE,BLACK);
    }

    public javafx.scene.image.WritableImage icon() {
        begin(0);
        for (int i=0;i<4;i++) {
            int size=32-i*6;
            box(i*3,i*3,size,size,i%2==0?YELLOW:BLACK);
        }
        box(0,0,4,4,BLACK);
        box(28,0,4,4,BLACK);
        box(0,28,4,4,BLACK);
        box(28,28,4,4,BLACK);
        ring(16,16,WHITE);
        box(0,14,9,4,BLUE);
        return new javafx.scene.image.WritableImage(image().getPixelReader(),0,0,32,32);
    }

    private void ring(int x, int y, int color) {
        box(x-3,y-3,6,6,BLACK);
        sprite(x-4,y-4,color,60,126,195,195,195,195,126,60);
    }

    private void diamond(int x, int y, int color) {
        sprite(x-4,y-4,color,24,60,102,195,195,102,60,24);
    }

    // Полосы с квадратными вырезами повторяют ритм первого референса.
    private void band(int y, int c) {
        box(0,y,192,7,c);
        box(0,y+7,192,2,tint(c,50));
        for (int i=-8; i<192; i+=8) box(i+clock/10%8,y,4,4,BLACK);
    }

    private void title(int y, String label, int c, int size) {
        int left=(192-(label.length()*6-1)*size)/2;
        text(left+size,y+size+1,label,DARK,size);
        for (int i=size-1; i>0; i--) text(left+i,y+i,label,tint(c,55),size);
        text(left,y,label,c,size);
    }

    public void options(int top, int selected, String... lines) {
        for (int i=0; i<lines.length; i++) {
            int y=top+16*i;
            if (i==selected) {
                box(33,y+2,128,14,OLIVE);
                box(31,y,128,14,YELLOW);
                text(36+clock/20%2,y+3,">",BLACK,1);
                text(149-clock/20%2,y+3,"<",BLACK,1);
            }
            center(y+3,lines[i],i==selected?BLACK:WHITE,1);
        }
    }

    public void menu(int selected, String play, boolean sound) {
        // Два кольца идут по одной ломаной с разницей во времени.
        for (int j=0; j<2; j++) {
            for (int i=0; i<6; i++) box(j==0 ? 6+i*6 : 183-i*6,7,3,6,i<3?YELLOW:OLIVE);
        }
        center(6,"ВЫЖИВАНИЕ",WHITE,1);
        band(21,YELLOW);
        title(40,"AFTERIMAGE",YELLOW,3);
        int lead=(clock/2)%212-10;
        for (int i=0; i<=54; i++) {
            int x=lead-i;
            if (x<0) x+=212;
            int y=80-Math.max(0,8-Math.abs(x-96));
            if (i==0) ring(x,y,WHITE);
            else if (i==54) ring(x,y,BLUE);
            else if (i>5 && i%4==0) box(x,y,2,2,BLUE);
        }
        band(91,YELLOW);
        options(108,selected,play,"РЕКОРДЫ","КАК ИГРАТЬ",sound?"ЗВУК  ВКЛ":"ЗВУК  ВЫКЛ");
        center(180,"W S   /   ENTER   /   ESC",GRAY,1);
    }

    public void records(Database.Stats stats) {
        title(9,"РЕКОРДЫ",YELLOW,2);
        band(31,YELLOW);
        text(11,49,"МЕСТО",GRAY,1);
        text(58,49,"ОЧКИ",GRAY,1);
        text(102,49,"ВРЕМЯ",GRAY,1);
        text(149,49,"ВОЛНА",GRAY,1);
        for (int i=0;i<5;i++) {
            int y=63+i*14, c=i==0 ? YELLOW : WHITE;
            text(19,y,two(i+1),c,1);
            if (i>=stats.top().size()) {
                text(58,y,"---     --:--    --",DARK,1);
                continue;
            }
            var r=stats.top().get(i);
            text(52,y,""+r.score(),c,1);
            text(102,y,time(r.ticks()),c,1);
            text(155,y,two(r.wave()),c,1);
        }
        box(10,134,172,1,DARK);
        center(143,"ЛУЧШЕЕ ВРЕМЯ  "+time(stats.longest()),ICE,1);
        center(156,"ЗАБЕГОВ  "+stats.count(),WHITE,1);
        center(178,"ENTER / ESC   НАЗАД",GRAY,1);
    }

    private void bug(int x,int y,int color,boolean flanker) {
        if (flanker) sprite(x-4,y-4,color,129,195,126,255,255,126,195,129);
        else sprite(x-4,y-4,color,66,36,126,255,255,255,90,66);
        box(x-3,y-1,6,2,BLACK);
        box(x-2,y-1,1,1,WHITE);
        box(x+1,y-1,1,1,WHITE);
    }

    public void help() {
        title(7,"КАК ИГРАТЬ",YELLOW,2);
        center(29,"ВЫЖИВАЙ  +1 ЗА СЕКУНДУ",YELLOW,1);
        ring(13,48,WHITE);
        diamond(13,60,YELLOW);
        ring(13,86,ICE);
        sprite(9,106,ICE,0,8,16,62,4,8,16,0);
        text(11,133,"!",AMBER,1);
        bug(13,149,RED,false);
        text(10,157,"+",PINK,1);
        text(25,45,"WASD / СТРЕЛКИ  ДВИЖЕНИЕ",WHITE,1);
        text(25,57,"РОМБ  +10 И ЗАРЯД ЭХА",YELLOW,1);
        text(25,69,"СЕРИЯ ЗА 5 С  ДО X5",YELLOW,1);
        text(25,83,"E  НАЧАТЬ СЛЕД ОТ МЕТКИ",ICE,1);
        text(25,95,"ПРОБЕЛ  К МЕТКЕ ИЛИ НА 3 С",WHITE,1);
        text(25,107,"С ЗАРЯДОМ СЛЕД ЛОВИТ 2 С",ICE,1);
        text(25,119,"КАЖДЫЙ ВРАГ  +25",ICE,1);
        text(25,133,"ОРАНЖЕВЫЙ  ПРЕДУПРЕЖДЕНИЕ",AMBER,1);
        text(25,145,"КРАСНЫЙ  УРОН",RED,1);
        text(25,157,"УЙДИ С ЛИНИЙ ДО ВЫСТРЕЛА",WHITE,1);
        center(178,"ENTER / ESC   НАЗАД",GRAY,1);
    }

    private void wall(Level level, int cell, int c) {
        int x=x(cell), y=y(cell), fill=tint(c,10), ink=tint(c,24);
        box(x,y,12,12,fill);
        switch ((cell + cell/WIDTH*3)%5) {
            case 0,1 -> { for(int k=3; k<9; k+=2) box(x+k,y+4,1,4,ink); }
            case 2 -> { box(x+4,y+4,4,4,ink); box(x+5,y+5,2,2,BLACK); }
            default -> { box(x+2,y+4,7,1,ink); box(x+6,y+5,1,4,ink); }
        }
        // Обводим только края, которые выходят в коридор.
        for (int d=2; d>=1; d--) {
            int edge=d==1?c:tint(c,67);
            for(int a=-1; a<=1; a++) for(int b=-1; b<=1; b++) {
                if ((a==0 && b==0) || (x==6 && a<0) || (x==174 && a>0)) continue;
                if (level.wall(cell+a+b*WIDTH)) continue;
                box(x+(a>0?12-d:0),y+(b>0?12-d:0),a==0?12:d,b==0?12:d,edge);
            }
        }
        if (x==6 || x==174) box(x==6?6:185,y,1,12,c);
        if (y==6 || y==174) box(x,y==6?6:185,12,1,c);
        if ((x==6 || x==174) && (y==6 || y==174)) {
            box(x+3,y+3,6,6,BLACK);
            box(x+4,y+4,4,4,c);
        } else if ((y==6 || y==174) && cell%5==2) {
            box(x,y+3,12,6,BLACK);
            for(int j=0; j<3; j++) box(x+1+j*4,y+4,2,4,j<2?tint(c,70):ink);
        }
    }

    private void corners(int x,int y,int radius,int c) {
        for (int dx:new int[]{-1,1}) for (int dy:new int[]{-1,1}) {
            int a=x+(dx<0 ? -radius : radius-1);
            int b=y+(dy<0 ? -radius : radius-1);
            box(a,b,1,1,c);
            box(a-dx,b,1,1,c);
            box(a,b-dy,1,1,c);
        }
    }

    private void drawTrail(Game g) {
        // Подсветка показывает только те клетки, которые поймают врагов после пробела.
        for (var entry:g.trail.entrySet()) {
            int i=entry.getKey(), left=entry.getValue()-g.ticks;
            int power=Math.min(100,25+left*3);
            box(x(i),y(i),12,12,tint(BLUE,power/2));
            box(x(i)+1,y(i)+1,10,10,tint(BLUE,power));
            sprite(x(i)+2,y(i)+2,tint(ICE,power),0,8,16,62,4,8,16,0);
            if (left>TRAP-10) shade(x(i),y(i),12,12,WHITE,(left-TRAP+10)*5);
        }
        int color=g.charged?ICE:BLUE;
        if (g.anchor>=0) {
            for (int i:g.marked) {
                int a=x(i), b=y(i);
                if (!g.trail.containsKey(i)) box(a+1,b+1,10,10,tint(BLUE,20));
                box(a+5,b+5,2,2,color);
                if (g.marked.contains(i+1)) {
                    box(a+9,b+5,2,2,color);
                    box(a+13,b+5,2,2,color);
                }
                if (g.marked.contains(i+WIDTH)) {
                    box(a+5,b+9,2,2,color);
                    box(a+5,b+13,2,2,color);
                }
            }
        } else {
            int k=0;
            for (int p:g.history) if (k++%5==0) box(px(p)-1,py(p)-1,2,2,color);
        }
    }

    // Полоска вдоль стены. Глубина отсчитывается от основания, в любом из четырёх направлений.
    private void strip(int i,int normal,int depth,int left,int width,int color) {
        int pos=normal>0 ? depth : TILE-1-depth;
        if (Math.abs(normal)==1) box(x(i)+pos,y(i)+left,1,width,color);
        else box(x(i)+left,y(i)+pos,width,1,color);
    }

    private void drawSpikes(Hazards.Spikes s) {
        int n=s.normal, length=s.length();
        boolean warning=s.age<Hazards.Spikes.RISE;
        int edge=s.active()?RED:warning?AMBER:0x925063;
        int light=s.active()?0xffb6ad:warning?PEACH:0xe67a76;
        for (int k=0;k<s.size;k++) {
            int i=s.at(k);
            if (warning) {
                shade(x(i),y(i),12,12,AMBER,9);
                // Световые риски сходятся к основанию по мере приближения удара.
                int left=1+s.age*4/Hazards.Spikes.RISE;
                strip(i,n,10,left,12-left*2,AMBER);
                if (length<4) {
                    strip(i,n,6,4,4,edge);
                    strip(i,n,7,5,2,light);
                }
            }
            if (s.active()) shade(x(i),y(i),12,12,WINE,55);
            strip(i,n,-1,0,12,edge);
            strip(i,n,0,0,12,0x511426);
            for (int d=0;d<length;d++) {
                int width=10-2*((d+1)/2);
                strip(i,n,d,6-width/2,width,edge);
                strip(i,n,d,6-width/2,1,light);
                if (width>=6) strip(i,n,d,5,2,s.active()?0xab0d2d:0x963e23);
            }
            if (length>2) strip(i,n,length-1,5,2,s.active()?WHITE:light);
            strip(i,n,0,1,1,light);
            strip(i,n,0,10,1,light);
        }
    }

    private void hotTile(Hazards.HotTile t) {
        int a=x(t.cell), b=y(t.cell);
        if (t.active()) {
            shade(a,b,12,12,WINE,85);
            corners(a+6,b+6,6,RED);
            for (int y=2;y<10;y++) for(int x=2;x<10;x++)
                if ((x+y+t.age/5)%5<2) box(a+x,b+y,1,1,RED);
            box(a+4,b+4,4,4,WINE);
            box(a+5,b+5,2,2,0xff9386);
        } else {
            corners(a+6,b+6,6,AMBER);
            box(a,b+10,t.age*12/Hazards.WARNING,2,AMBER);
            text(a+4,b+2,"!",AMBER,1);
        }
    }

    // Оба луча проходят через центр прицела. Диагональ строится пиксель за пикселем.
    private void ray(int a,int b,boolean diagonal,boolean second,int width,int c,int dash) {
        for (int i=0;i<12;i++) {
            if (dash>=0 && (i+dash)%6>=3) continue;
            int u=diagonal ? i : second ? 6 : i;
            int v=diagonal ? (second?11-i:i) : second ? i : 6;
            if (!diagonal && second) box(a+u-width/2,b+v,width,1,c);
            else {
                int top=Math.max(0,v-width/2);
                box(a+u,b+top,1,Math.min(12,v+width/2+1)-top,c);
            }
        }
    }

    private void drawLaser(Hazards.Laser l) {
        boolean warning=l.age<l.warning;
        int remaining=l.warning-l.age;
        int glow=warning && remaining<36 && remaining/4%2==0 ? PEACH : AMBER;
        for (int i:l.cells) {
            int a=x(i), b=y(i);
            if (warning) shade(a,b,12,12,0xff7520,16);
            else if (l.active()) shade(a,b,12,12,WINE,73);
            for (int side=0;side<2;side++) {
                boolean second=side==1;
                boolean along=l.diagonal ? (i%WIDTH-l.origin%WIDTH)==(i/WIDTH-l.origin/WIDTH)*(second?-1:1)
                        : second ? i%WIDTH==l.origin%WIDTH : i/WIDTH==l.origin/WIDTH;
                if (!along) continue;
                if (warning) {
                    ray(a,b,l.diagonal,second,3,0x743519,-1);
                    ray(a,b,l.diagonal,second,l.diagonal?3:1,glow,l.age/3);
                } else if (l.active()) {
                    ray(a,b,l.diagonal,second,remaining>-5?9:7,0xb8082c,-1);
                    ray(a,b,l.diagonal,second,5,RED,-1);
                    ray(a,b,l.diagonal,second,remaining>-6?3:1,WHITE,-1);
                } else {
                    int fade=100*(l.warning+Hazards.Laser.FIRE+Hazards.Laser.FADE-l.age)/Hazards.Laser.FADE;
                    ray(a,b,l.diagonal,second,1,tint(PINK,fade),l.age/2);
                }
            }
        }
        int a=x(l.origin)+6,b=y(l.origin)+6;
        if (warning) {
            corners(a,b,6+6*remaining/l.warning,glow);
            corners(a,b,5,AMBER);
        } else if (l.active()) {
            corners(a,b,6,WHITE);
            box(a-1,b-1,3,3,WHITE);
        }
    }

    private void hunter(Game g,Hazards.Hunter h) {
        if (h.wait>Hazards.WARNING) return;
        int p=h.pixel(g.hazards.period(g.wave())), a=px(p), b=py(p);
        if (h.wait>0) corners(a,b,6,AMBER);
        else box(a-4,b-4,8,8,BLACK);
        boolean dim=h.wait>0 && g.ticks/12%2==0;
        if (!h.sprinter) {
            bug(a,b,dim?WINE:h.flanker?0xff6344:RED,h.flanker);
            return;
        }
        int dx=h.dashStep%WIDTH,dy=h.dashStep/WIDTH;
        if (h.aim>0) {
            // Стрелки на пути рывка не двигаются за игроком.
            for (int k=1;k<=h.stepsLeft;k++) {
                int x=a+dx*k*TILE,y=b+dy*k*TILE;
                for (int j=-2;j<=2;j++)
                    box(x-Math.abs(j)*dx+j*dy,y-Math.abs(j)*dy+j*dx,1,1,h.aim<15?WHITE:PINK);
            }
            corners(a,b,6+h.aim/18,PINK);
        } else if (h.running()) {
            for (int k=5;k<10;k++) box(a-dx*k-1,b-dy*k-1,2,2,tint(PINK,110-10*k));
        }
        sprite(a-4,b-4,dim?WINE:PINK,24,60,126,255,255,126,60,102);
        box(a-3,b-1,6,2,BLACK);
        box(a-1,b-1,2,2,h.aim>0?AMBER:WHITE);
    }

    private void drawArena(Game g) {
        int sweep=g.wave()>1 ? (g.ticks%WAVE)*3 : -100;
        for (int i=0;i<g.level.map.length();i++) {
            int distance=Math.max(Math.abs(x(i)+6-96),Math.abs(y(i)+6-96));
            int age=sweep-distance;
            boolean pulse=age>=0 && age<30;
            if (g.level.wall(i)) wall(g.level,i,pulse?(age<10?WHITE:ICE):YELLOW);
            else {
                if (pulse) box(x(i),y(i),12,12,tint(BLUE,18-age/2));
                box(x(i)+5,y(i)+5,1,1,pulse?ICE:0x252336);
            }
        }
        drawTrail(g);
        if (g.anchor>=0) {
            int a=x(g.anchor)+6,b=y(g.anchor)+6;
            ring(a,b,ICE);
            box(a-5,b+4,10,2,BLUE);
            box(a-1,b-1,2,2,ICE);
        } else if (g.echo>=0) {
            int back=Game.center(cell(g.echo));
            ring(px(back),py(back),BLUE);
        }
        // При совпадении клетки возврата и опасности видны и ободок, и источник урона.
        for (var t:g.hazards.tiles) hotTile(t);
        if (g.hazards.spikes!=null) drawSpikes(g.hazards.spikes);
        if (g.hazards.laser!=null) drawLaser(g.hazards.laser);
        int back=g.anchor>=0?g.anchor:g.echo>=0?cell(g.echo):-1;
        if (back>=0 && g.hazards.dangerous(back)) corners(x(back)+6,y(back)+6,6,ICE);
        for (int i:g.gold) {
            int a=x(i)+6, b=y(i)+6;
            diamond(a,b,YELLOW);
            box(a-1,b-1,2,2,OLIVE);
            if ((clock/8+i)%5==0) box(a-1,b-1,2,2,WHITE);
        }
        for (var h:g.hazards.hunters) hunter(g,h);
    }

    private void drawPlayer(Game g) {
        int a=px(g.player()), b=py(g.player());
        if (g.shield>0) corners(a,b,6,g.shield<30 && g.ticks/4%2==0?BLUE:ICE);
        int here=cell(g.player());
        var spikes=g.hazards.spikes;
        boolean warning=spikes!=null && spikes.age<Hazards.Spikes.RISE && spikes.contains(here);
        for (var t:g.hazards.tiles) if (t.cell==here && !t.active()) warning=true;
        if (warning) {
            corners(a,b,7,AMBER);
            int top=b<32 ? b+8 : b-15;
            box(a-4,top-1,8,9,BLACK);
            text(a-2,top,"!",AMBER,1);
        }
        ring(a,b,g.hurt>29 ? 0xff8989 : WHITE);
        if (g.charged) box(a-1,b-1,2,2,ICE);
        if (g.rewardTime>0 && g.hurt<20) {
            int left=Math.clamp(x(g.rewardCell)-2,7,166);
            int top=Math.max(18,y(g.rewardCell)-6-(42-g.rewardTime)/5);
            if (Math.abs(top-b)<9 && a>left-5 && a<left+23) top=b>154 ? b-16 : b+7;
            for (var h:g.hazards.hunters) {
                int p=h.pixel(g.hazards.period(g.wave()));
                if (px(p)>left-5 && px(p)<left+23 && Math.abs(py(p)-top-3)<9) return;
            }
            for (int dx=-1;dx<=1;dx++) for (int dy=-1;dy<=1;dy++)
                text(left+dx,top+dy,"+"+g.reward,BLACK,1);
            text(left,top,"+"+g.reward,g.reward==25?ICE:YELLOW,1);
        }
    }

    private void impact(Game g,int age) {
        int x=px(g.hitPixel), y=py(g.hitPixel);
        // Частицы расходятся от места попадания, пока кольцо уже может уходить.
        if (age<10) shade(6,16,180,160,RED,22-age*2);
        int glow=tint(RED,100-age*2);
        for(int k=0;k<3;k++) {
            int opacity=(36-age)*(3-k)/2;
            shade(6+k*2,16,2,160,RED,opacity);
            shade(184-k*2,16,2,160,RED,opacity);
            shade(6,16+k*2,180,2,RED,opacity);
            shade(6,174-k*2,180,2,RED,opacity);
        }
        if (age<18) corners(x,y,5+age,age<5?WHITE:glow);
        for (int i=0;i<12;i++) {
            double angle=i*Math.PI/6.0;
            int r=5+age*(i%3+2)/3;
            int px=x+(int)Math.round(Math.cos(angle)*r);
            int py=y+(int)Math.round(Math.sin(angle)*r)+age*age/130;
            int size=age<12?2:1;
            box(px,py,size,size,i%3==0 && age<10?WHITE:glow);
        }
    }

    private void waveBanner(Game g) {
        int t=g.ticks%WAVE;
        if (g.wave()==1 || t>=84) return;
        int y=g.bannerTop ? 34 : 133;
        if (Math.abs(py(g.player())-y-11)<22) return;
        int width=Math.min(54,Math.min(t+1,84-t)*5);
        int color=g.heal>0?MINT:ICE;
        box(96-width,y,2*width,23,BLACK);
        box(96-width,y,2*width,1,color);
        box(96-width,y+22,2*width,1,color);
        if (width<54) return;
        for (int k=0;k<3;k++) {
            box(45+k*3,y+4,2,5,k<=t/12%3?color:BLUE);
            box(145-k*3,y+4,2,5,k<=t/12%3?color:BLUE);
        }
        center(y+3,"ВОЛНА "+two(g.wave()),WHITE,1);
        String label=switch(g.wave()) {
            case 2 -> "ЛАЗЕРЫ  + / X";
            case 3 -> "ГОРЯЧИЕ КЛЕТКИ";
            case 4 -> "РЫВОК ПО ПРЯМОЙ";
            default -> g.heal>0 ? "+1 ЖИЗНЬ" : "ВРАГОВ  "+g.hazards.hunters.size();
        };
        center(y+12,label,color,1);
    }

    private void hud(Game g) {
        box(0,0,192,16,BLACK);
        box(0,176,192,16,BLACK);
        for (int i=0;i<3;i++) {
            int color=i>=g.lives?DARK:g.heal>0?MINT:g.hurt>30?PEACH:YELLOW;
            if (g.hurt>0 && i==g.lives) {
                sprite(6+i*11,4,tint(RED,25+2*g.hurt),102,239,223,239,110,44,8);
            } else sprite(6+i*11,4,color,102,255,255,255,126,60,24);
        }
        if (g.shield>0 && !g.lost()) box(6,13,30*g.shield/PROTECTION,1,ICE);
        diamond(46,8,YELLOW);
        text(54,4,""+g.score(),YELLOW,1);
        if (g.combo>0) {
            text(103,4,"X"+g.combo,YELLOW,1);
            box(100,13,18*g.comboLeft/COMBO,1,YELLOW);
        }
        text(129,4,time(g.ticks),WHITE,1);
        box(177,3,3,9,WHITE);
        box(183,3,3,9,WHITE);
        int edge=g.hurt>0 ? RED : OLIVE;
        if (g.wave()>1 && g.ticks%WAVE<90 && g.hurt==0) edge=ICE;
        box(6,15,180,1,edge);
        box(6,176,180,1,DARK);
        box(6,175,180*(g.ticks%WAVE)/WAVE,2,edge);
        text(6,181,"ВОЛНА "+two(g.wave()),WHITE,1);
        var l=g.hazards.laser;
        if (l!=null && l.age<l.warning) {
            int tenths=(l.warning-l.age+5)/6;
            String type=l.diagonal?"X":"+";
            text(68,181,"ЛАЗЕР "+type+"  "+tenths/10+"."+tenths%10+" С",AMBER,1);
            box(158,182,27,5,DARK);
            box(158,182,27*(l.warning-l.age)/l.warning,5,AMBER);
        } else if (l!=null && l.active()) text(70,181,"ЛАЗЕР  УДАР",RED,1);
        else if (g.heal>0) text(80,181,"+1 ЖИЗНЬ",MINT,1);
        else if (g.hurt>0) {
            int tenths=(g.shield+5)/6;
            text(70,181,"-1 ЖИЗНЬ",RED,1);
            if (!g.lost()) text(130,181,"ЩИТ "+tenths/10+"."+tenths%10+" С",ICE,1);
        }
        else if (g.ticks==0 && g.anchor<0) text(74,181,"WASD / СТРЕЛКИ",YELLOW,1);
        else if (g.anchor>=0 && !g.canRewind()) text(69,181,"МЕТКА  СДЕЛАЙ ШАГ",ICE,1);
        else if (g.anchor>=0) text(68,181,g.charged?"ПРОБЕЛ  МЕТКА + СЛЕД":"ПРОБЕЛ  К МЕТКЕ",ICE,1);
        else if (g.canRewind()) text(70,181,g.charged?"ПРОБЕЛ  ЛОВУШКА":"ПРОБЕЛ  ВОЗВРАТ",g.charged?ICE:GRAY,1);
        else {
            text(70,181,"ЭХО",ICE,1);
            box(96,182,88,5,DARK);
            box(96,182,88*g.history.size()/DELAY,5,g.charged?ICE:BLUE);
        }
    }

    public void play(Game g) {
        drawArena(g);
        if (g.hurt>0) impact(g,36-g.hurt);
        drawPlayer(g);
        waveBanner(g);
        hud(g);
        if (g.ticks==0) {
            box(24,29,144,28,BLACK);
            box(24,29,144,1,OLIVE);
            center(35,"ВЫЖИВАЙ",YELLOW,2);
            box(24,56,144,1,OLIVE);
            box(19,141,154,31,BLACK);
            bug(35,150,RED,false);
            text(46,147,"БЕГИ ОТ КРАСНЫХ",WHITE,1);
            diamond(35,163,YELLOW);
            text(46,160,"РОМБЫ ДАЮТ ОЧКИ",WHITE,1);
        }
    }

    public void defeat(Game g,int age) {
        drawArena(g);
        impact(g,age);
        hud(g);
        if (age>12) shade(0,0,SIZE,SIZE,BLACK,(age-12)*8);
    }

    public void paused(int selected,boolean sound,boolean saved) {
        box(16,28,160,137,DARK);
        box(18,30,156,133,BLACK);
        title(41,"ПАУЗА",YELLOW,2);
        options(72,selected,"ПРОДОЛЖИТЬ","ЗАНОВО",sound?"ЗВУК  ВКЛ":"ЗВУК  ВЫКЛ","ГЛАВНОЕ МЕНЮ");
        center(146,saved?"ИГРА СОХРАНЕНА":"ОШИБКА ЗАПИСИ",saved?GRAY:RED,1);
    }

    public void result(Game g,Database.Stats stats,boolean newScore,boolean newTime) {
        center(8,"ВОЛНА "+two(g.wave()),WHITE,1);
        band(22,RED);
        title(40,"GAME OVER",RED,3);
        band(72,RED);
        center(91,"ОЧКИ  "+g.score(),YELLOW,2);
        center(115,"ВРЕМЯ "+time(g.ticks)+"   РОМБЫ "+g.gems,WHITE,1);
        center(130,"РЕКОРД "+stats.bestScore()+"   "+time(stats.longest()),GRAY,1);
        if (newScore || newTime)
            center(144,newScore?"НОВЫЙ РЕКОРД ОЧКОВ!":"РЕКОРД ВЫЖИВАНИЯ!",ICE,1);
        center(163,"ENTER / R   ЕЩЁ РАЗ",YELLOW,1);
        center(178,"ESC   ГЛАВНОЕ МЕНЮ",GRAY,1);
    }
}
