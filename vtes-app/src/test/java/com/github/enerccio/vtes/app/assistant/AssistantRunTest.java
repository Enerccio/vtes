package com.github.enerccio.vtes.app.assistant;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.vtes.app.assistant.Assistant.Choice;
import com.github.enerccio.vtes.app.decks.AppContext;
import com.github.enerccio.vtes.app.decks.Cards;
import com.github.enerccio.vtes.app.decks.CollectionService;
import com.github.enerccio.vtes.app.decks.DeckService;
import com.github.enerccio.vtes.app.decks.DeckShelf;
import com.github.enerccio.vtes.app.play.Models;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * Questions to the real model, to read what it answers and what it looked up. By hand only: it uses the allowance of the login of {@code claude}.
 * <pre>
 * mvn test -pl vtes-app -Dtest=AssistantRunTest "-Dassistant=What should I cut?" -Dassistant.deck=v5-toreador [-Dassistant.owned=v5-ventrue] [-Dassistant.log=debug]
 * </pre>
 * Several questions of one conversation are separated by {@code ||}; {@code review} asks for the full review.
 */
@EnabledIfSystemProperty(named = "assistant", matches = ".+")
class AssistantRunTest {

    @TempDir
    static Path data;

    @Test
    void ask() throws Exception {
        if (System.getProperty("assistant.log") != null) {
            ((ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(Assistant.class.getPackageName())).setLevel(ch.qos.logback.classic.Level.toLevel(System.getProperty("assistant.log")));
        }
        try (AppContext context = new AppContext(data)) {
            User u = new User();
            u.setLogin("admin");
            u.setAdmin(true);
            User me = context.bean(UserService.class).create(u, "a-Test-password-1");
            context.as(me);
            Assistant assistant = context.bean(Assistant.class);
            assistant.with(Models.CLAUDE, null, () -> () -> {
                context.as(me);
                return () -> { };
            });
            DeckShelf shelf = context.bean(DeckShelf.class);
            String deck = shelf.copy("bundled:" + System.getProperty("assistant.deck", "v5-toreador")).deck().getUuid();
            String owned = System.getProperty("assistant.owned");
            if (owned != null) {
                Cards all = context.bean(DeckService.class).visible(deck).cards();
                context.bean(CollectionService.class).set(all.plus(Cards.of(shelf.bundled("bundled:" + owned).deck(), java.util.List.of())));
            }
            String talk = null;
            for (String q : System.getProperty("assistant").split("\\|\\|")) {
                long began = System.nanoTime();
                Assistant.Work w = q.equals("review") ? assistant.review(deck, null, Choice.CLAUDE) : assistant.ask(deck, null, talk, Choice.CLAUDE, q);
                StoredTalk t = w.over().get(100, TimeUnit.MINUTES);
                System.out.println("==== " + q + " (" + (System.nanoTime() - began) / 1_000_000_000L + " s)");
                w.steps().forEach(s -> System.out.println("  . " + s));
                System.out.println(w.failure() == null ? "" : "FAILED: " + w.failure());
                if (t == null) {
                    continue;
                }
                if (q.equals("review")) {
                    System.out.println(t.getReport());
                    continue;
                }
                talk = t.getUuid();
                System.out.println(t.talk().turns().getLast().answer());
                int turn = t.talk().turns().size() - 1;
                t.talk().proposals().stream().filter(p -> p.turn() == turn).forEach(p -> System.out.println("PROPOSED " + p));
                System.out.println("tokens " + t.talk().turns().getLast().tokens() + ", games " + t.talk().played());
            }
        }
    }
}
