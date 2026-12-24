package com.github.enerccio.vtes.dsl;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import com.github.enerccio.vtes.cards.Rulings;
import com.github.enerccio.vtes.dsl.ast.Ast;
import com.github.enerccio.vtes.dsl.compile.Compiler;
import com.github.enerccio.vtes.dsl.compile.CustomChecks;
import com.github.enerccio.vtes.dsl.compile.ScriptChecks;
import com.github.enerccio.vtes.dsl.csv.CsvImport;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.dsl.parse.ScriptParser;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The entry point: card script sources → checked {@link Ir.ScriptSet} plus diagnostics. Scripts are self-contained (the
 * card's data is in its {@code traits}); the CSV is needed only to import and to report {@link #drift drift}.
 */
public final class CardScripts {

    public record Result(Ir.ScriptSet scripts, List<Diagnostic> diagnostics) {
        public boolean ok() {
            return diagnostics.stream().noneMatch(Diagnostic::isError);
        }

        public List<Diagnostic> errors() {
            return diagnostics.stream().filter(Diagnostic::isError).toList();
        }
    }

    private CardScripts() {
    }

    /** Every {@code *.vtes} file under the directory, as card files (see {@link #compileCardFiles}). */
    public static Result compileDirectory(Path dir, Rulings rulings) {
        Map<String, String> sources = new LinkedHashMap<>();
        try (Stream<Path> files = Files.walk(dir)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".vtes")).sorted(Comparator.naturalOrder()).toList()) {
                sources.put(dir.relativize(f).toString().replace('\\', '/'), Files.readString(f, StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return compileCardFiles(sources, rulings);
    }

    /**
     * Card files by their path relative to the scripts root, laid out one card per file:
     * {@code library/<id>-<slug>.vtes} or {@code crypt/<id>-<slug>.vtes}.
     *
     * @param rulings may be null to skip the ruling-reference check
     */
    public static Result compileCardFiles(Map<String, String> files, Rulings rulings) {
        return compile(files, rulings, true);
    }

    /** Sources in any layout (tests, tools). */
    public static Result compile(Map<String, String> sources, Rulings rulings) {
        return compile(sources, rulings, false);
    }

    /** How long a custom card's script may take to compile. */
    private static final long CUSTOM_SECONDS = 3;
    /** The stack of the thread a custom card is compiled in. */
    private static final long CUSTOM_STACK = 16 << 20;

    /**
     * One custom card, written by a user of the server: with {@link CustomChecks} beside the checks of every card, in a thread of its
     * own. Whatever the script, this ends soon and with diagnostics, never an exception. The result has the card when there was one
     * to read, also with errors; it may be played only when {@link Result#ok}.
     *
     * @param id    the card's number
     * @param crypt whether the card was begun as a crypt card, null when that is open
     */
    public static Result compileCustom(int id, String source, Boolean crypt) {
        if (id < CustomChecks.FIRST_ID || id > CustomChecks.LAST_ID) {
            throw new IllegalArgumentException("no custom card's number: " + id);
        }
        String file = id + ".vtes";
        Ast.Pos top = new Ast.Pos(file, 1, 1);
        Result[] result = new Result[1];
        Thread t = new Thread(null, () -> {
            try {
                result[0] = custom(file, id, source, crypt);
            } catch (StackOverflowError e) {
                result[0] = failed(Diagnostic.error(top, "the script is nested too deep"));
            } catch (RuntimeException e) {
                result[0] = failed(Diagnostic.error(top, "the script can't be read (" + e.getClass().getSimpleName() + ")"));
            }
        }, "custom-card", CUSTOM_STACK);
        t.setDaemon(true);
        t.start();
        try {
            t.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return failed(Diagnostic.error(top, "interrupted"));
        }
        return result[0] != null ? result[0] : failed(Diagnostic.error(top, "the script can't be read"));
    }

    private static Result failed(Diagnostic... d) {
        return new Result(new Ir.ScriptSet(List.of(), setVersion(List.of())), List.of(d));
    }

    private static Result custom(String file, int id, String source, Boolean crypt) {
        List<Diagnostic> diagnostics = new ArrayList<>(CustomChecks.before(file, source));
        if (!diagnostics.isEmpty()) {
            return failed(diagnostics.toArray(Diagnostic[]::new));
        }
        ScriptParser.Result parsed = ScriptParser.parse(file, source, System.nanoTime() + CUSTOM_SECONDS * 1_000_000_000);
        diagnostics.addAll(parsed.diagnostics());
        if (parsed.cards().size() != 1) {
            if (diagnostics.isEmpty()) {
                diagnostics.add(Diagnostic.error(new Ast.Pos(file, 1, 1), "the script holds exactly one card, this one has " + parsed.cards().size()));
            }
            return failed(diagnostics.toArray(Diagnostic[]::new));
        }
        Ast.CardDecl decl = parsed.cards().getFirst();
        Ir.CardProgram program = Compiler.compile(decl, diagnostics);
        ScriptChecks.check(decl, program, null, diagnostics);
        CustomChecks.check(decl, program, id, crypt, diagnostics);
        List<Ir.CardProgram> cards = List.of(program);
        return new Result(new Ir.ScriptSet(cards, setVersion(cards)), List.copyOf(diagnostics));
    }

    private static Result compile(Map<String, String> sources, Rulings rulings, boolean checkLayout) {
        List<Diagnostic> diagnostics = new ArrayList<>();
        List<Ir.CardProgram> programs = new ArrayList<>();
        Map<Integer, Ast.Pos> seen = new HashMap<>();
        for (Map.Entry<String, String> src : sources.entrySet()) {
            ScriptParser.Result parsed = ScriptParser.parse(src.getKey(), src.getValue());
            diagnostics.addAll(parsed.diagnostics());
            if (checkLayout && parsed.diagnostics().isEmpty() && parsed.cards().size() != 1) {
                diagnostics.add(Diagnostic.error(new Ast.Pos(src.getKey(), 1, 1),
                        "a card file holds exactly one card, this one has " + parsed.cards().size()));
            }
            for (Ast.CardDecl decl : parsed.cards()) {
                Ast.Pos first = seen.putIfAbsent(decl.id(), decl.pos());
                if (first != null) {
                    diagnostics.add(Diagnostic.error(decl.pos(), "card " + decl.id() + " is already scripted at " + first));
                    continue;
                }
                Ir.CardProgram program = Compiler.compile(decl, diagnostics);
                ScriptChecks.check(decl, program, rulings, diagnostics);
                if (checkLayout) {
                    checkFileName(src.getKey(), decl, program, diagnostics);
                }
                programs.add(program);
            }
        }
        programs.sort(Comparator.comparingInt(Ir.CardProgram::id));
        return new Result(new Ir.ScriptSet(List.copyOf(programs), setVersion(programs)), List.copyOf(diagnostics));
    }

    private static void checkFileName(String file, Ast.CardDecl decl, Ir.CardProgram program, List<Diagnostic> diagnostics) {
        Path path = Path.of(file.replace('\\', '/'));
        String folder = program.traits().crypt() ? "crypt" : "library";
        String name = path.getFileName().toString();
        boolean folderOk = path.getNameCount() == 2 && path.getName(0).toString().equals(folder);
        boolean nameOk = name.equals(decl.id() + ".vtes") || name.startsWith(decl.id() + "-");
        if (!folderOk || !nameOk) {
            diagnostics.add(Diagnostic.error(decl.pos(), "card " + decl.id() + " belongs in " + folder + "/" + decl.id()
                    + "-<name>.vtes"));
        }
    }

    /**
     * Where compiled scripts differ from the CSV they were imported from (a card missing from the CSV, a changed text
     * after errata, other traits). Not part of compiling: the scripts are the source of truth.
     */
    public static List<Diagnostic> drift(Ir.ScriptSet scripts, CardDatabase cards) {
        List<Diagnostic> out = new ArrayList<>();
        for (Ir.CardProgram p : scripts.cards()) {
            Ast.Pos pos = new Ast.Pos(p.file(), 1, 1);
            Card card = cards.find(p.id()).orElse(null);
            if (card == null) {
                out.add(Diagnostic.warning(pos, "card " + p.id() + " is not in the CSV"));
                continue;
            }
            for (String d : CsvImport.drift(p, card)) {
                out.add(Diagnostic.warning(pos, "card " + p.id() + " " + d));
            }
        }
        return out;
    }

    /** One hash over every card's id and version: the "card-script version" a game log records. */
    private static String setVersion(List<Ir.CardProgram> programs) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (Ir.CardProgram p : programs) {
                md.update((p.id() + ":" + p.version() + "\n").getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(md.digest(), 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
