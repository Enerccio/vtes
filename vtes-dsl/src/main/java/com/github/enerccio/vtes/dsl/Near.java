package com.github.enerccio.vtes.dsl;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** What somebody may have meant by a word that doesn't exist: the names nearest to it. */
public final class Near {

    private static final int MOST = 3;

    private Near() {
    }

    /** The names like this one, the nearest first, at most three; empty when nothing is like it. */
    public static List<String> of(String asked, Collection<String> names) {
        String a = plain(asked);
        if (a.isEmpty() || a.length() > 60) {
            return List.of();
        }
        record Found(String name, int far) {
        }
        List<Found> found = names.stream().distinct().map(n -> new Found(n, far(a, plain(n)))).filter(f -> f.far() < Integer.MAX_VALUE)
                .sorted(Comparator.comparingInt(Found::far).thenComparingInt(f -> f.name().length()).thenComparing(Found::name)).toList();
        // one that is a slip of a letter away leaves no doubt: what only shares a word with it is not named beside it
        int most = found.isEmpty() || found.getFirst().far() > 10 ? Integer.MAX_VALUE : 10;
        return found.stream().filter(f -> f.far() <= most).limit(MOST).map(Found::name).toList();
    }

    /** ": did you mean 'x' or 'y'?", or nothing. */
    public static String question(String asked, Collection<String> names) {
        return question(of(asked, names));
    }

    static String question(List<String> near) {
        return near.isEmpty() ? "" : ": did you mean " + or(near.stream().map(n -> "'" + n + "'").toList()) + "?";
    }

    /** "a", "a or b", "a, b or c". */
    public static String or(List<String> of) {
        return of.size() < 2 ? String.join("", of) : String.join(", ", of.subList(0, of.size() - 1)) + " or " + of.getLast();
    }

    /** Whether a word is only mistyped, or another form of the name ("zombies" for "zombie"). */
    public static boolean isSlip(String asked, String name) {
        return far(plain(asked), plain(name)) <= 10;
    }

    private static String plain(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "_").replaceAll("^_+|_+$", "");
    }

    /** 0 for the same but for capitals, ten at most for a slip, more for one that has its words. */
    private static int far(String a, String b) {
        if (a.equals(b)) {
            return 0;
        }
        int slips = a.length() < 3 ? 0 : a.length() < 6 ? 1 : a.length() < 12 ? 2 : 3;
        if (Math.abs(a.length() - b.length()) <= slips) {
            int d = distance(a, b);
            if (d <= slips) {
                return d;
            }
        }
        if (a.length() > 3 && a.length() < 6 && b.startsWith(a.substring(0, 2)) && Math.abs(a.length() - b.length()) <= 2 && distance(a, b) == 2) {
            return 11; // two slips in a short word that begins right
        }
        List<String> mine = List.of(a.split("_"));
        List<String> its = List.of(b.split("_"));
        if (mine.size() > 1 && its.size() == mine.size() && its.containsAll(mine)) {
            return 5; // the same words in another order
        }
        if (a.length() >= 4 && b.length() >= 4 && (b.startsWith(a) || a.startsWith(b))) {
            return 11 + Math.abs(a.length() - b.length());
        }
        long shared = mine.stream().filter(w -> w.length() > 2 && its.contains(w)).count();
        return shared == 0 || shared * 2 < mine.size() ? Integer.MAX_VALUE : (int) (40 - 10 * shared + Math.abs(its.size() - mine.size()));
    }

    /** Letters added, left out, taken for another or swapped with their neighbour. */
    static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) {
            for (int j = 0; j <= b.length(); j++) {
                if (i == 0 || j == 0) {
                    d[i][j] = i + j;
                    continue;
                }
                d[i][j] = Math.min(Math.min(d[i - 1][j], d[i][j - 1]) + 1, d[i - 1][j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }
}
