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

    public static Result parse(String file, String source) {
        List<Diagnostic> diagnostics = new ArrayList<>();
        BaseErrorListener listener = new BaseErrorListener() {
            @Override
            public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol, int line, int column, String msg,
                                    RecognitionException e) {
                diagnostics.add(Diagnostic.error(new Ast.Pos(file, line, column + 1), "syntax: " + msg));
            }
        };
        VtesLexer lexer = new VtesLexer(CharStreams.fromString(source, file));
        lexer.removeErrorListeners();
        lexer.addErrorListener(listener);
        VtesParser parser = new VtesParser(new CommonTokenStream(lexer));
        parser.removeErrorListeners();
        parser.addErrorListener(listener);
        VtesParser.FileContext tree = parser.file();
        if (!diagnostics.isEmpty()) {
            return new Result(List.of(), diagnostics);
        }
        return new Result(new AstBuilder(file, source).file(tree), diagnostics);
    }
}
