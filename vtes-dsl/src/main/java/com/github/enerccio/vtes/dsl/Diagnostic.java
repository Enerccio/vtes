package com.github.enerccio.vtes.dsl;

import com.github.enerccio.vtes.dsl.ast.Ast;

/** A compiler message tied to a source position. Errors fail the build; warnings are reported only. */
public record Diagnostic(Severity severity, Ast.Pos pos, String message) {

    public enum Severity { ERROR, WARNING }

    public static Diagnostic error(Ast.Pos pos, String message) {
        return new Diagnostic(Severity.ERROR, pos, message);
    }

    public static Diagnostic warning(Ast.Pos pos, String message) {
        return new Diagnostic(Severity.WARNING, pos, message);
    }

    public boolean isError() {
        return severity == Severity.ERROR;
    }

    @Override
    public String toString() {
        return pos + ": " + severity.name().toLowerCase(java.util.Locale.ROOT) + ": " + message;
    }
}
