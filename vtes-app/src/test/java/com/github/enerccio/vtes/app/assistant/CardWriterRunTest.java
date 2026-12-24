package com.github.enerccio.vtes.app.assistant;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.assistant.Assistant.Choice;
import com.github.enerccio.vtes.app.cards.CustomCardService;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.play.Models;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Has the real model write official cards from their texts, which it can't find among its examples, to compare what it writes with the real scripts. By
 * hand only: it uses the allowance of the login of {@code claude}.
 * <pre>
 * mvn test -pl vtes-app -Dtest=CardWriterRunTest "-Dwriter=Govern the Unaligned||Haven Uncovered" [-Dwriter.out=folder] [-Dwriter.log=debug]
 * </pre>
 * {@code -Dwriter=prompt} only writes the fixed prompt; {@code idea: ...} in the place of a name asks for a new card of that idea.
 */
@EnabledIfSystemProperty(named = "writer", matches = ".+")
class CardWriterRunTest {

    static final String ASK = "Write the script of this card from its text.";

    @TempDir
    static Path data;

    @Test
    void write() throws Exception {
        if (System.getProperty("writer.log") != null) {
            ((ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(Assistant.class.getPackageName())).setLevel(ch.qos.logback.classic.Level.toLevel(System.getProperty("writer.log")));
        }
        Path out = Files.createDirectories(Path.of(System.getProperty("writer.out", "target/card-writer")));
        try (AppContext context = new AppContext(data)) {
            User u = new User();
            u.setLogin("admin");
            u.setAdmin(true);
            User me = context.bean(UserService.class).create(u, "a-Test-password-1");
            context.as(me);
            context.bean(Assistant.class).with(Models.CLAUDE, null, () -> () -> {
                context.as(me);
                return () -> { };
            });
            CardWriter writer = context.bean(CardWriter.class);
            Files.writeString(out.resolve("prompt.md"), writer.prompt());
            if (System.getProperty("writer").equals("prompt")) {
                return;
            }
            CustomCardService service = context.bean(CustomCardService.class);
            CardRegistry registry = context.bean(CardLibrary.class).registry();
            int n = 0;
            for (String name : System.getProperty("writer").split("\\|\\|")) {
                boolean idea = name.startsWith("idea:");
                Ir.CardProgram card = idea ? null : registry.byName(name.strip());
                writer.hide(idea ? Set.of() : Set.of(card.id()));
                CustomCardService.Own own = service.create("Measured " + ++n, !idea && card.traits().crypt());
                if (!idea) {
                    service.draft(own.card().getUuid(), bare(card, own.card().getNumber(), own.card().getName()), null);
                }
                long began = System.nanoTime();
                CardWriter.Written w = writer.ask(own.card().getUuid(), Choice.CLAUDE, idea ? name.substring(5).strip() : ASK).over().get(30, TimeUnit.MINUTES);
                StringBuilder b = new StringBuilder("==== " + name + " (" + (System.nanoTime() - began) / 1_000_000_000L + " s, " + w.tokens() + " tokens)\n");
                w.steps().forEach(s -> b.append("  . ").append(s).append('\n'));
                b.append(w.failure() == null ? "" : "FAILED: " + w.failure() + "\n").append(w.answer()).append("\nMISSING ").append(w.missing()).append("\nWARNINGS ").append(w.warnings()).append('\n')
                        .append(w.script()).append(w.report() == null ? "" : CardWriterTools.table(w.report(), !idea && card.traits().crypt())).append('\n');
                System.out.println(b);
                Files.writeString(out.resolve((idea ? "idea-" + n : card.id()) + ".txt"), b);
            }
        }
    }

    /** The card with its traits alone, its own name out of its text. */
    private static String bare(Ir.CardProgram card, int number, String name) throws Exception {
        String script;
        try (var in = CardWriterRunTest.class.getClassLoader().getResourceAsStream("cards/" + card.file())) {
            script = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        int from = script.indexOf("traits {");
        int text = script.indexOf("\"\"\"", from);
        int to = script.indexOf('}', script.indexOf("\"\"\"", text + 3)) + 1;
        return "card " + number + " \"" + name + "\" {\n  " + script.substring(from, to).replace(card.name(), name) + "\n}\n";
    }
}
