package com.github.enerccio.vtes.dsl.parse;

import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.ast.Ast;
import com.github.enerccio.vtes.dsl.grammar.VtesLexer;
import com.github.enerccio.vtes.dsl.grammar.VtesParser;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;

import java.util.ArrayList;
import java.util.List;

/** Source text → AST, with syntax errors as diagnostics (never exceptions). */
public final class ScriptParser {

    public record Result(List<Ast.CardDecl> cards, List<Diagnostic> diagnostics) {
    }

    private ScriptParser() {
    }

    private static final class TooLong extends RuntimeException {
        TooLong() {
            super(null, null, false, false);
        }
    }

    /** Looks at the clock as the parser looks ahead. */
    private static final class Limited extends CommonTokenStream {
        private final long deadline;
        private int looks;

        Limited(VtesLexer lexer, long deadline) {
            super(lexer);
            this.deadline = deadline;
        }

        @Override
        public int LA(int i) {
            if ((++looks & 1023) == 0 && System.nanoTime() - deadline > 0) {
                throw new TooLong();
            }
            return super.LA(i);
        }
    }

    /** Syntax errors reported of one script at most: one mistake can be reported at every token after it. */
    private static final int MOST = 50;
    private static final int MESSAGE = 200;

    public static Result parse(String file, String source) {
        return parse(file, source, 0);
    }

    /** @param deadline by {@link System#nanoTime} when to give up, with a diagnostic; 0 for never */
    public static Result parse(String file, String source, long deadline) {
        List<Diagnostic> diagnostics = new ArrayList<>();
        BaseErrorListener listener = new BaseErrorListener() {
            @Override
            public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line, int column, String msg,
                                    RecognitionException e) {
                if (diagnostics.size() < MOST) {
                    diagnostics.add(Diagnostic.error(new Ast.Pos(file, line, column + 1), "syntax: "
                            + (msg.length() > MESSAGE ? msg.substring(0, MESSAGE) + "..." : msg)));
                }
            }
        };
        VtesLexer lexer = new VtesLexer(CharStreams.fromString(source, file));
        lexer.removeErrorListeners();
        lexer.addErrorListener(listener);
        VtesParser parser = new VtesParser(deadline == 0 ? new CommonTokenStream(lexer) : new Limited(lexer, deadline));
        parser.removeErrorListeners();
        parser.addErrorListener(listener);
        VtesParser.FileContext tree;
        try {
            tree = parser.file();
        } catch (TooLong e) {
            return new Result(List.of(), List.of(Diagnostic.error(new Ast.Pos(file, 1, 1), "the script takes too long to read: make its expressions simpler")));
        }
        if (!diagnostics.isEmpty()) {
            return new Result(List.of(), diagnostics);
        }
        return new Result(new AstBuilder(file, source, diagnostics).file(tree), diagnostics);
    }
}
