package com.github.enerccio.vtes.dsl;

import com.github.enerccio.vtes.cards.Card;
import com.github.enerccio.vtes.cards.CardDatabase;
import com.github.enerccio.vtes.cards.Rulings;
import com.github.enerccio.vtes.dsl.ast.Ast;
import com.github.enerccio.vtes.dsl.compile.CardDataCheck;
import com.github.enerccio.vtes.dsl.compile.Compiler;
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

/** The entry point: card script sources → checked {@link Ir.ScriptSet} plus diagnostics. */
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

    /** Every {@code *.vtes} file under the directory, in path order. */
    public static Result compileDirectory(Path dir, CardDatabase cards, Rulings rulings) {
        Map<String, String> sources = new LinkedHashMap<>();
        try (Stream<Path> files = Files.walk(dir)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".vtes")).sorted(Comparator.naturalOrder()).toList()) {
                sources.put(dir.relativize(f).toString(), Files.readString(f, StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return compile(sources, cards, rulings);
    }

    /**
     * @param sources file name → script text
     * @param rulings may be null to skip the ruling-reference check
     */
    public static Result compile(Map<String, String> sources, CardDatabase cards, Rulings rulings) {
        List<Diagnostic> diagnostics = new ArrayList<>();
        List<Ir.CardProgram> programs = new ArrayList<>();
        Map<Integer, Ast.Pos> seen = new HashMap<>();
        for (Map.Entry<String, String> src : sources.entrySet()) {
            ScriptParser.Result parsed = ScriptParser.parse(src.getKey(), src.getValue());
            diagnostics.addAll(parsed.diagnostics());
            for (Ast.CardDecl decl : parsed.cards()) {
                Ast.Pos first = seen.putIfAbsent(decl.id(), decl.pos());
                if (first != null) {
                    diagnostics.add(Diagnostic.error(decl.pos(), "card " + decl.id() + " is already scripted at " + first));
                    continue;
                }
                Card card = cards.find(decl.id()).orElse(null);
                if (card == null) {
                    diagnostics.add(Diagnostic.error(decl.pos(), "no card with id " + decl.id() + " in the CSVs"));
                    continue;
                }
                CardDataCheck.check(decl, card, rulings, diagnostics);
                programs.add(Compiler.compile(decl, card, diagnostics));
            }
        }
        programs.sort(Comparator.comparingInt(Ir.CardProgram::id));
        return new Result(new Ir.ScriptSet(List.copyOf(programs), setVersion(programs)), List.copyOf(diagnostics));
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
