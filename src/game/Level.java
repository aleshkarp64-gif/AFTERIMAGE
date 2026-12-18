package game;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Единственная арена. Клетка с координатами x, y имеет номер y * WIDTH + x. */
public class Level {
    public static final int WIDTH=15, HEIGHT=15;
    public final List<Integer> floor=new ArrayList<>();
    public final List<Integer> gold=new ArrayList<>();
    public final String map;
    public final int start;

    private Level(String map) throws IOException {
        this.map=map;
        start=map.indexOf('S');
        for (int i=0;i<map.length();i++) {
            if (wall(i)) continue;
            if (i%WIDTH==0 || i%WIDTH==WIDTH-1 || i/WIDTH==0 || i/WIDTH==HEIGHT-1)
                throw new IOException("Arena border must be closed");
            floor.add(i);
            if (map.charAt(i)=='*') gold.add(i);
        }
        if (start<0 || gold.size()!=4) throw new IOException("Bad arena");
    }

    public boolean wall(int cell) {
        return cell<0 || cell>=map.length() || map.charAt(cell)=='#';
    }

    public static int distance(int a,int b) {
        return Math.abs(a%WIDTH-b%WIDTH)+Math.abs(a/WIDTH-b/WIDTH);
    }

    public static Level load() throws IOException {
        StringBuilder map=new StringBuilder();
        try (var input=Level.class.getResourceAsStream("/levels.txt")) {
            if (input==null) throw new IOException("Missing levels.txt");
            var reader=new BufferedReader(new InputStreamReader(input,StandardCharsets.UTF_8));
            for (int y=0;y<HEIGHT;y++) {
                String row=reader.readLine();
                if (row==null || row.length()!=WIDTH) throw new IOException("Bad row "+y);
                map.append(row);
            }
            if (reader.readLine()!=null) throw new IOException("Expected one arena");
        }
        return new Level(map.toString());
    }
}
