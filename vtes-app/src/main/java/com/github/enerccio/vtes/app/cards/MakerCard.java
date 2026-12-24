package com.github.enerccio.vtes.app.cards;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.cards.Clans;
import com.github.enerccio.vtes.cards.Discipline;
import com.github.enerccio.vtes.cards.DisciplineLevel;
import com.github.enerccio.vtes.dsl.CardMarkup;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.compile.CustomChecks;
import com.github.enerccio.vtes.dsl.compile.ScriptTraits;
import com.github.enerccio.vtes.dsl.ir.Ir;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A card as the card maker saves it, one object of its JSON files, turned into a script and a look. The maker knows no rules: without a script beside
 * it a card gets one that has only what is printed on it.
 */
final class MakerCard {

    /** A number for compiling a script that has none yet. */
    private static final int NUMBER = CustomChecks.FIRST_ID;
    private static final int FLAVOR = 500;
    private static final int LINE = 80;

    private static final Pattern MARK = Pattern.compile("\\[([^\\[\\]\\n]{1,20})]");
    private static final Map<String, String> TYPES = Map.of("act", "ACTION", "mod", "ACTION MODIFIER", "rea", "REACTION", "com", "COMBAT", "ref", "REFLEX", "all", "ALLY",
            "ret", "RETAINER", "merged", "MERGED");
    /** The maker's icons of clans that aren't the first letters of a name, or of more than one. */
    private static final Map<String, String> CLANS = Map.of("Ban", "Banu Haqim", "Min", "Ministry", "Dau", "Daughter of Cacophony", "Cac", "Daughter of Cacophony",
            "Blo", "Blood Brother", "Sal", "Salubri", "Ven", "Ventrue", "Tre", "Tremere", "Sam", "Samedi");
    private static final Map<String, String> SPELLED = Map.of("banu haquim", "Banu Haqim", "followers of set", "Ministry", "setite", "Ministry", "daimonion", "Daimoinon",
            "melopomine", "Melpominee");
    private static final Pattern SECT = Pattern.compile("^(?:Advanced,\\s*)?(Camarilla|Sabbat|Anarch|Independent|Laibon)\\b([^:.]*)");
    private static final Pattern CITY = Pattern.compile("\\b(?:Prince|Baron|Archbishop) of ([^:.,(]+)", Pattern.CASE_INSENSITIVE);
    private static final Map<String, String> TITLES = new java.util.LinkedHashMap<>();

    static {
        for (String t : List.of("inner circle", "primogen", "prince", "justicar", "baron", "archbishop", "bishop", "priscus", "cardinal", "regent", "magaji", "kholo")) {
            TITLES.put(t, t.replace(' ', '_'));
        }
        TITLES.put("1 vote", "one_vote");
        TITLES.put("2 votes", "two_votes");
        TITLES.put("3 votes", "three_votes");
    }

    final String id;
    final String name;
    final String script;
    final Look look;
    /** In its set, from the maker, which counts from 0; the largest when there is none. */
    final int position;
    /** What is worth saying of the card, for people. */
    final List<String> remarks = new ArrayList<>();
    /** Whether a script came with it. */
    final boolean scripted;

    /** @param given the card's script, null when none came with it */
    MakerCard(JsonNode j, String given) {
        id = text(j, "uuid");
        boolean crypt = !text(j, "card_type").equals("Minion");
        String n = Normalizer.normalize(text(j, "name").replaceAll("\\s+", " ").strip(), Normalizer.Form.NFC);
        String effect = effect(text(j, "effect"));
        boolean middle = crypt && middle(text(j, "effect"));
        int at;
        try {
            at = Integer.parseInt(text(j, "set_number").strip());
        } catch (NumberFormatException e) {
            at = Integer.MAX_VALUE;
        }
        position = at;
        scripted = given != null;
        if (given != null) {
            String own = ScriptText.name(given);
            name = own == null ? named(n) : own;
            script = marked(given, name, effect, crypt ? group(j) : null);
            compare(j, crypt, effect);
        } else {
            name = named(n);
            script = ScriptTraits.write("card " + NUMBER + " " + ScriptText.quoted(name) + " {\n  traits {\n    type: [ACTION]\n    text: \"\"\"\"\"\"\n  }\n}\n", name,
                    traits(j, crypt, effect));
        }
        look = look(j, middle);
    }

    private String named(String n) {
        Optional<String> wrong = CustomChecks.nameProblem(n);
        if (wrong.isEmpty()) {
            return n;
        }
        remarks.add("It gets another name, as " + (n.isBlank() ? "it has none." : wrong.get() + "."));
        return n.isBlank() || CustomChecks.nameProblem(cut(n, 60)).isPresent() ? "Card without a name" : cut(n, 60);
    }

    /** A field as text, empty when it is missing or null. */
    static String text(JsonNode j, String field) {
        JsonNode v = j.get(field);
        return v == null || !v.isValueNode() || v.isNull() ? "" : v.asText();
    }

    private static boolean yes(JsonNode j, String field) {
        return text(j, field).equalsIgnoreCase("true");
    }

    // ---- the text -----------------------------------------------------------------------------------------------

    /** The maker ends a line with a backslash too, and its marks at the end of a line. */
    private static List<String> lines(String effect) {
        return List.of(effect.replace("\r", "").replace('\\', '\n').split("\n"));
    }

    /** Whether every line is set in the middle, which is how the maker's library cards are anyway. */
    private static boolean middle(String effect) {
        List<String> lines = lines(effect).stream().filter(l -> !l.isBlank()).toList();
        return !lines.isEmpty() && lines.stream().allMatch(l -> l.contains("[C]"));
    }

    /** The maker's text with the marks of this app. */
    static String effect(String effect) {
        List<String> out = new ArrayList<>();
        for (String line : lines(effect)) {
            StringBuilder b = new StringBuilder();
            Matcher m = MARK.matcher(line);
            boolean[] open = new boolean[3];
            while (m.find()) {
                m.appendReplacement(b, Matcher.quoteReplacement(mark(m.group(1), open)));
            }
            m.appendTail(b);
            for (int i = 2; i >= 0; i--) {
                b.append(open[i] ? "[" + "bin".charAt(i) + "]" : "");
            }
            out.add(b.toString().replaceAll("[ \\t]+", " ").strip());
        }
        return String.join("\n", out).strip().replace("\"\"\"", "\"\"");
    }

    private static String mark(String m, boolean[] open) {
        int style = m.length() == 1 ? "BINbin".indexOf(m) : -1;
        if (style >= 0) { // what is opened twice or closed without being open is left out
            boolean opens = style < 3;
            if (open[style % 3] == opens) {
                return "";
            }
            open[style % 3] = opens;
            return "[" + m + "]";
        }
        if (m.equals("C") || m.equals("c")) {
            return "";
        }
        if (TYPES.containsKey(m.toLowerCase(Locale.ROOT)) && !m.equals(m.toLowerCase(Locale.ROOT))) {
            return "[" + TYPES.get(m.toLowerCase(Locale.ROOT)) + "]";
        }
        if (m.equals("Flight") || m.equals("fli")) {
            return "[FLIGHT]";
        }
        if (m.equals("blo") || m.equals("BLO")) {
            return m.equals("blo") ? "[tha]" : "[THA]";
        }
        if (m.equals("D") || Discipline.find(m).isPresent() && m.length() == 3 && (m.equals(m.toLowerCase(Locale.ROOT)) || m.equals(m.toUpperCase(Locale.ROOT)))) {
            return "[" + m + "]";
        }
        boolean anti = m.length() == 4 && (m.charAt(0) == '!' || m.charAt(0) == 'A');
        String clan = anti ? m.substring(1) : m;
        if (CLANS.containsKey(clan)) {
            return CLANS.get(clan) + (anti ? " antitribu" : "");
        }
        List<String> all = clan.length() == 3 ? Clans.ALL.stream().filter(c -> c.startsWith(clan) && !c.endsWith("antitribu")).toList() : List.of();
        return all.size() == 1 ? all.getFirst() + (anti ? " antitribu" : "") : m.equals("H") || m.equals("Blood") || m.equals("Pool") ? m.equals("H") ? "" : m.toLowerCase(Locale.ROOT) : "[" + m + "]";
    }

    /**
     * The script with the styles of the maker's text in its own. When both say the same the maker's text is taken as it is, else its styles are carried over
     * to the words that both have.
     */
    private String marked(String script, String name, String effect, String group) {
        Ir.Traits t = ScriptTraits.read(script).traits();
        if (t == null || t.text() == null) {
            return script;
        }
        String own = icons(t.written());
        String now = same(CardMarkup.plain(effect), CardMarkup.plain(own)) ? effect : carried(effect, own);
        String in = group != null && "ANY".equals(t.group()) ? group : t.group(); // the scripts leave open what the card says
        if (now.equals(t.written()) && java.util.Objects.equals(in, t.group())) {
            return script;
        }
        try {
            String out = ScriptTraits.write(script, name, with(t, now, in));
            return errors(out, name) > errors(script, name) ? script : out;
        } catch (IllegalArgumentException e) {
            return script;
        }
    }

    /** The maker's icons of card types in a script's text as this app writes them. */
    private static String icons(String text) {
        return MARK.matcher(text).replaceAll(m -> {
            String key = m.group(1).toLowerCase(Locale.ROOT);
            return Matcher.quoteReplacement(TYPES.containsKey(key) && !m.group(1).equals(key) && !m.group(1).equals(TYPES.get(key)) ? "[" + TYPES.get(key) + "]" : m.group());
        });
    }

    private static int errors(String script, String name) {
        return CardScripts.compileCustom(NUMBER, ScriptText.copied(script, NUMBER, name), null).errors().size();
    }

    private static boolean same(String a, String b) {
        return a.replaceAll("\\s+", "").equals(b.replaceAll("\\s+", ""));
    }

    private static Ir.Traits with(Ir.Traits t, String text, String group) {
        return new Ir.Traits(t.types(), text, t.poolCost(), t.bloodCost(), t.convictionCost(), t.burnOption(), t.clans(), t.disciplines(), t.requirement(), t.capacity(), t.sect(),
                t.title(), t.city(), group, t.advanced(), t.life(), t.strength(), t.bleed(), t.playsAsCapacity(), t.path());
    }

    private record Word(String word, int from, int to, int styles) {
    }

    private static final Pattern WORDS = Pattern.compile("\\[(?![BbIiNn]])[^\\[\\]\\n]*]|[\\p{L}\\p{N}+\\-']+");

    private static List<Word> words(String text) {
        CardMarkup.Marked m = CardMarkup.read(text);
        List<Word> out = new ArrayList<>();
        Matcher w = WORDS.matcher(text);
        while (w.find()) {
            int styles = 0;
            for (CardMarkup.Mark mark : CardMarkup.Mark.values()) {
                styles |= m.covers(mark, w.start()) ? 1 << mark.ordinal() : 0;
            }
            out.add(new Word(w.group().toLowerCase(Locale.ROOT), w.start(), w.end(), styles));
        }
        return out;
    }

    /** A text with the styles that its words have in another version of it. */
    static String carried(String styled, String text) {
        if (!styled.contains("[") || !text.equals(CardMarkup.plain(text)) && text.matches("(?s).*\\[[BIN]].*")) {
            return text;
        }
        List<Word> a = words(styled);
        List<Word> b = words(text);
        if (a.stream().noneMatch(w -> w.styles != 0) || (long) a.size() * b.size() > 4_000_000) {
            return text;
        }
        int[][] common = new int[a.size() + 1][b.size() + 1];
        for (int i = a.size() - 1; i >= 0; i--) {
            for (int k = b.size() - 1; k >= 0; k--) {
                common[i][k] = a.get(i).word.equals(b.get(k).word) ? common[i + 1][k + 1] + 1 : Math.max(common[i + 1][k], common[i][k + 1]);
            }
        }
        int[] styles = new int[b.size()];
        java.util.Arrays.fill(styles, -1);
        for (int i = 0, k = 0; i < a.size() && k < b.size(); ) {
            if (a.get(i).word.equals(b.get(k).word)) {
                styles[k++] = a.get(i++).styles;
            } else if (common[i + 1][k] >= common[i][k + 1]) {
                i++;
            } else {
                k++;
            }
        }
        for (int k = 0; k < styles.length; k++) { // a new word is as the words on both sides of it
            if (styles[k] < 0) {
                int next = k + 1;
                while (next < styles.length && styles[next] < 0) {
                    next++;
                }
                int before = k == 0 ? 0 : styles[k - 1];
                styles[k] = next < styles.length ? before & styles[next] : 0;
            }
        }
        StringBuilder out = new StringBuilder();
        int at = 0;
        for (int k = 0; k < styles.length; ) { // words in a row of one line that look the same
            int last = k;
            while (last + 1 < styles.length && styles[last + 1] == styles[k] && text.substring(b.get(last).to, b.get(last + 1).from).indexOf('\n') < 0) {
                last++;
            }
            if (styles[k] != 0) {
                int end = b.get(last).to;
                while (end < text.length() && ".,:;".indexOf(text.charAt(end)) >= 0) {
                    end++;
                }
                out.append(text, at, b.get(k).from);
                for (CardMarkup.Mark m : CardMarkup.Mark.values()) {
                    out.append((styles[k] & 1 << m.ordinal()) != 0 ? m.open() : "");
                }
                out.append(text, b.get(k).from, end);
                for (CardMarkup.Mark m : List.of(CardMarkup.Mark.values()).reversed()) {
                    out.append((styles[k] & 1 << m.ordinal()) != 0 ? m.close() : "");
                }
                at = end;
            }
            k = last + 1;
        }
        out.append(text.substring(at));
        String done = out.toString();
        return CardMarkup.plain(done).equals(CardMarkup.plain(text)) && CardMarkup.problems(done).isEmpty() ? done : text;
    }

    // ---- a card without a script --------------------------------------------------------------------------------

    private Ir.Traits traits(JsonNode j, boolean crypt, String effect) {
        List<CardType> types = crypt ? List.of(CardType.VAMPIRE) : types(text(j, "minion_type"));
        List<DisciplineLevel> levels = new ArrayList<>();
        boolean flight = false;
        boolean burn = false;
        if (j.get("discipline_icons") != null) {
            for (JsonNode icon : j.get("discipline_icons")) {
                String i = icon.asText();
                String[] p = i.split(" ", 2);
                Optional<Discipline> d = p.length < 2 ? Optional.empty() : discipline(p[1]);
                if (d.isPresent()) {
                    levels.add(new DisciplineLevel(d.get(), crypt && p[0].equals("Superior")));
                } else if (i.equals("Burn")) {
                    burn = true;
                } else if (i.equals("Flight")) {
                    flight = true;
                } else {
                    remarks.add("The app does not know the icon \u201c" + cut(i, 40) + "\u201d.");
                }
            }
        }
        if (flight) {
            levels.add(new DisciplineLevel(Discipline.FLIGHT, crypt));
        }
        List<String> clans = new ArrayList<>();
        for (String c : text(j, "clan").split("/")) {
            clan(c.strip()).ifPresentOrElse(clans::add, () -> {
                if (!c.isBlank() && !c.strip().equalsIgnoreCase("None")) {
                    remarks.add("The app does not know the clan \u201c" + cut(c.strip(), 40) + "\u201d.");
                }
            });
        }
        String plain = CardMarkup.plain(effect);
        String sect = null;
        String title = null;
        String city = null;
        Matcher m = SECT.matcher(plain);
        if (crypt && m.find()) {
            sect = m.group(1);
            String rest = m.group(2).toLowerCase(Locale.ROOT);
            title = TITLES.entrySet().stream().filter(e -> rest.contains(e.getKey())).map(Map.Entry::getValue).findFirst().orElse(null);
            Matcher c = CITY.matcher(m.group(2));
            city = title != null && c.find() ? c.group(1).strip() : null;
        }
        boolean life = types.contains(CardType.ALLY) || types.contains(CardType.RETAINER);
        Integer size = whole(text(j, "capacity"));
        if (!crypt && !life && !text(j, "capacity").isBlank()) {
            remarks.add("The number at the bottom (" + cut(text(j, "capacity"), 10) + ") has no place in the app and is left out.");
        }
        return new Ir.Traits(types, effect, crypt ? null : cost(j, "pool"), crypt ? null : cost(j, "blood"), null, burn && !crypt, crypt && clans.size() > 1 ? clans.subList(0, 1) : clans,
                levels.isEmpty() ? List.of() : crypt ? List.of(levels) : levels.stream().map(List::of).toList(), null, crypt ? size == null ? 1 : size : null, sect, title, city,
                crypt ? group(j) : null, crypt && yes(j, "advanced"), life ? size == null ? 1 : size : null, null, null, null, null);
    }

    /** The group that is printed, null for none. */
    private String group(JsonNode j) {
        String group = text(j, "block_number").strip();
        if (!group.isEmpty() && !group.matches("\\d{1,2}|ANY")) {
            remarks.add("The group \u201c" + cut(group, 20) + "\u201d is none that the app knows: ANY is taken.");
            return "ANY";
        }
        return group.isEmpty() ? null : group;
    }

    /** Says what the script has otherwise than the maker's card: the script is what counts. */
    private void compare(JsonNode j, boolean crypt, String effect) {
        Ir.Traits s = ScriptTraits.read(script).traits();
        if (s == null) {
            return;
        }
        List<String> before = List.copyOf(remarks);
        Ir.Traits m = traits(j, crypt, effect);
        remarks.clear();
        remarks.addAll(before);
        List<String> other = new ArrayList<>();
        differs(other, "type", Set.copyOf(s.types()), Set.copyOf(m.types()));
        differs(other, "clan", s.clans(), m.clans());
        differs(other, "Disciplines", levels(s), levels(m));
        differs(other, "pool cost", s.poolCost(), m.poolCost());
        differs(other, "blood cost", s.bloodCost(), m.bloodCost());
        differs(other, "capacity", s.capacity(), m.capacity());
        if (!other.isEmpty()) {
            remarks.add("The script has another " + String.join(", ", other) + " than the card maker's file.");
        }
    }

    private static void differs(List<String> other, String what, Object script, Object maker) {
        if (!java.util.Objects.equals(script, maker)) {
            other.add(what);
        }
    }

    private static Set<DisciplineLevel> levels(Ir.Traits t) {
        return t.disciplines().stream().flatMap(List::stream).collect(java.util.stream.Collectors.toSet());
    }

    private List<CardType> types(String type) {
        List<CardType> out = new ArrayList<>();
        Matcher m = Pattern.compile("[A-Z][a-z]+").matcher(type);
        while (m.find()) {
            switch (m.group()) {
                case "Modifier" -> out.add(CardType.ACTION_MODIFIER);
                case "Political" -> out.add(CardType.POLITICAL_ACTION);
                default -> {
                    for (CardType t : CardType.values()) {
                        if (t.csvName().equals(m.group()) && !t.crypt()) {
                            out.add(t);
                        }
                    }
                }
            }
        }
        if (out.isEmpty()) {
            remarks.add("The maker has no type for it that the app knows: it comes as an action.");
        }
        return out.isEmpty() ? List.of(CardType.ACTION) : List.copyOf(out);
    }

    private static Optional<Discipline> discipline(String name) {
        return Discipline.find(SPELLED.getOrDefault(name.toLowerCase(Locale.ROOT), name));
    }

    private static Optional<String> clan(String name) {
        return Clans.canonical(SPELLED.getOrDefault(name.toLowerCase(Locale.ROOT), name));
    }

    private String cost(JsonNode j, String field) {
        String c = text(j, field).strip();
        if (c.isEmpty() || c.equals("0")) {
            return null;
        }
        if (c.matches("\\d{1,2}|X")) {
            return c;
        }
        remarks.add("The cost \u201c" + cut(c, 10) + "\u201d is none that the app knows.");
        return null;
    }

    private static Integer whole(String s) {
        return s.strip().matches("\\d{1,2}") ? Integer.valueOf(s.strip()) : null;
    }

    // ---- the look -----------------------------------------------------------------------------------------------

    private Look look(JsonNode j, boolean middle) {
        String border = null;
        JsonNode c = j.get("border_color");
        if (c != null && c.size() == 4) {
            int[] rgb = {Math.clamp(c.get(0).asInt(), 0, 255), Math.clamp(c.get(1).asInt(), 0, 255), Math.clamp(c.get(2).asInt(), 0, 255)};
            border = rgb[0] + rgb[1] + rgb[2] == 0 ? null : "#%02x%02x%02x".formatted(rgb[0], rgb[1], rgb[2]); // black is how cards are anyway
        }
        return new Look(null, null, line(j, "flavour", FLAVOR), line(j, "artist", LINE), line(j, "copyright", LINE), border, null, middle ? Look.Align.CENTER : null, null,
                new Look.Print(yes(j, "set_info"), !text(j, "set_image").isBlank(), yes(j, "illust_prefix_ignore"), yes(j, "legalmark"), false, null));
    }

    private String line(JsonNode j, String field, int most) {
        String s = text(j, field).replace("\r", "").replaceAll("[\\p{Cc}\\p{Cf}\\p{Co}\\p{Cs}\\u2028\\u2029&&[^\\n]]", "").strip();
        if (!field.equals("flavour")) {
            s = s.replace('\n', ' ');
        }
        if (s.length() > most) {
            remarks.add("Its " + field + " is too long and is cut.");
        }
        return s.isEmpty() ? null : cut(s, most);
    }

    static String cut(String s, int most) {
        return s.length() <= most ? s : s.substring(0, Character.isHighSurrogate(s.charAt(most - 1)) ? most - 1 : most).strip();
    }
}
