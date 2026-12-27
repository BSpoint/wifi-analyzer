import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.zip.*;

/**
 * Z tabulek registru IEEE (oui.csv, mam.csv, oui36.csv) vytvoří zmenšený seznam výrobců pro aplikaci Wi-Fi analyzer.
 * Použití: java Vyrobci.java <složka s CSV> <výstup.gz>
 * Formát po rozbalení: první řádek "#vyrobci RRRR-MM-DD <počet>", dále "<začátek MAC adresy hex>\t<výrobce>", seřazeno.
 * Když se data proti existujícímu výstupu nezměnila, soubor zůstane beze změny.
 */
public class Vyrobci {
    public static void main(String[] a) throws Exception {
        TreeMap<String, String> out = new TreeMap<>();
        read(Path.of(a[0], "oui.csv"), 6, 30000, out);
        read(Path.of(a[0], "mam.csv"), 7, 3000, out);
        read(Path.of(a[0], "oui36.csv"), 9, 3000, out);
        StringBuilder body = new StringBuilder();
        out.forEach((k, v) -> body.append(k).append('\t').append(v).append('\n'));
        Path target = Path.of(a[1]);
        if (Files.exists(target)) {
            try (InputStream in = new GZIPInputStream(Files.newInputStream(target))) {
                String old = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                if (old.substring(old.indexOf('\n') + 1).contentEquals(body)) {
                    System.out.println("Beze změny.");
                    return;
                }
            }
        }
        String head = "#vyrobci " + LocalDate.now(ZoneOffset.UTC) + " " + out.size() + "\n";
        try (OutputStream o = new GZIPOutputStream(Files.newOutputStream(target)) {{ def.setLevel(9); }}) {
            o.write((head + body).getBytes(StandardCharsets.UTF_8));
        }
        System.out.println(head.trim() + ", " + Files.size(target) + " B");
    }

    private static void read(Path file, int hexLength, int minimum, Map<String, String> out) throws IOException {
        List<List<String>> rows = parse(Files.readString(file, StandardCharsets.UTF_8));
        if (!rows.get(0).subList(0, 3).equals(List.of("Registry", "Assignment", "Organization Name")))
            throw new IOException("Neočekávaná hlavička: " + file);
        int n = 0;
        for (List<String> r : rows.subList(1, rows.size())) {
            if (r.size() < 3) continue;
            String key = r.get(1).trim().toUpperCase(Locale.ROOT);
            String name = r.get(2).replaceAll("\\s+", " ").trim();
            if (!key.matches("[0-9A-F]{" + hexLength + "}")) throw new IOException("Neplatný záznam " + key + " v " + file);
            n++;
            // Bloky rozdělené mezi menší výrobce a neveřejné záznamy jméno výrobce neobsahují
            if (name.isEmpty() || name.equals("IEEE Registration Authority") || name.equals("Private")) continue;
            out.putIfAbsent(key, name);
        }
        if (n < minimum) throw new IOException("Podezřele málo záznamů (" + n + "): " + file);
    }

    private static List<List<String>> parse(String s) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder f = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quoted) {
                if (c != '"') f.append(c);
                else if (i + 1 < s.length() && s.charAt(i + 1) == '"') { f.append('"'); i++; }
                else quoted = false;
            } else if (c == '"') quoted = true;
            else if (c == ',') { row.add(f.toString()); f.setLength(0); }
            else if (c == '\n') { row.add(f.toString()); f.setLength(0); rows.add(row); row = new ArrayList<>(); }
            else if (c != '\r') f.append(c);
        }
        if (f.length() > 0 || !row.isEmpty()) { row.add(f.toString()); rows.add(row); }
        return rows;
    }
}