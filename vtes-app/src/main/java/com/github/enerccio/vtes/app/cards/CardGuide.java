package com.github.enerccio.vtes.app.cards;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** The page of the language for people who design cards ({@code help/card-guide.md}), in the order it is read. */
public final class CardGuide {

    /** @param script the text is an example, a whole card */
    public record Part(String text, boolean script) {
    }

    private CardGuide() {
    }

    public static List<Part> parts() {
        String all;
        try (InputStream in = CardGuide.class.getResourceAsStream("/help/card-guide.md")) {
            if (in == null) {
                throw new IllegalStateException("The guide is missing");
            }
            all = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        List<Part> out = new ArrayList<>();
        StringBuilder now = new StringBuilder();
        boolean script = false;
        for (String line : all.lines().toList()) {
            if (line.equals(script ? "```" : "```vtes")) {
                add(out, now, script);
                script = !script;
            } else {
                now.append(line).append('\n');
            }
        }
        add(out, now, script);
        return List.copyOf(out);
    }

    private static void add(List<Part> to, StringBuilder text, boolean script) {
        if (!text.toString().isBlank()) {
            to.add(new Part(text.toString(), script));
        }
        text.setLength(0);
    }
}
