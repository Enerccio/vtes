package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.domain.service.CleanupService;
import com.github.enerccio.llm.commons.domain.service.run.Runs;
import com.github.enerccio.vtes.app.assistant.TalkService;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.app.trials.StoredTrial;
import com.github.enerccio.vtes.app.trials.TrialService;
import com.github.enerccio.vtes.app.trials.Trials;
import com.github.enerccio.vtes.app.trials.Trials.Field;
import com.github.enerccio.vtes.app.trials.Trials.Job;
import com.github.enerccio.vtes.app.trials.Trials.Request;
import com.github.enerccio.vtes.bots.DeckTrial;
import com.github.enerccio.vtes.bots.TrialReport;
import com.github.enerccio.vtes.engine.CardRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The trials of the users' decks in the app's own Spring context: what is kept, who sees it, and how they are played one after the other. */
class TrialsTest {

    @TempDir
    static Path data;

    private static AppContext context;
    private static DeckService decks;
    private static DeckShelf shelf;
    private static Trials trials;
    private static TrialService kept;
    private static User anna;
    private static User bob;

    @BeforeAll
    static void start() throws Exception {
        context = new AppContext(data);
        decks = context.bean(DeckService.class);
        shelf = context.bean(DeckShelf.class);
        trials = context.bean(Trials.class);
        kept = context.bean(TrialService.class);
        anna = user("anna");
        context.as(anna);
        bob = user("bob");
    }

    @AfterAll
    static void stop() {
        if (context != null) {
            context.close();
        }
    }

    private static User user(String login) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setAdmin(login.equals("anna")); // the first user makes the others
        return context.bean(UserService.class).create(u, "a-Test-password-1");
    }

    private static Request request(String deck, Integer against, int games) {
        return new Request(deck, null, against, Set.of(Field.PRECONS), games, DeckTrial.Bot.RULES);
    }

    private static void end(Job j) throws Exception {
        j.over().get(120, TimeUnit.SECONDS);
    }

    /** What a trial found stays with the version it played, and that version stays as it was played. */
    @Test
    void theResultStaysWithTheVersion() throws Exception {
        context.as(anna);
        String id = shelf.copy("bundled:v5-toreador").deck().getUuid();
        Cards first = decks.visible(id).cards();
        int villein = context.bean(CardLibrary.class).registry().byName("Villein").id();
        DeckService.Edit e = decks.edit(id, null, new Cards(first.crypt(), java.util.Map.of(villein, 40), List.of()));
        assertEquals(2, e.open());
        Job j = trials.start(request(id, 1, 10));
        end(j);
        assertEquals(List.of(), trials.open(id));
        StoredTrial t = kept.ended(id).getFirst();
        assertEquals(StoredTrial.State.FINISHED, t.getState());
        assertEquals(2, t.getVersion());
        assertEquals(1, t.getAgainst());
        assertEquals("Preconstructed decks", t.getField());
        TrialReport r = t.report();
        assertEquals(10, r.games() + r.failed());
        assertEquals(j.report(), r, "as it was found, back from the database");
        assertEquals(12, r.tested().rounds().size());
        assertEquals(1, r.tested().library().size());
        assertTrue(r.other().library().size() > 10);
        assertEquals(t.getCards(), decks.visible(id).cards().fingerprint(context.bean(CardLibrary.class).registry()));

        e = decks.edit(id, e.open(), first);
        assertEquals(3, decks.versions(id).size(), "the edit goes on in a new version");
        assertEquals(3, e.version().getNumber());
        assertNotEquals(t.getCards(), decks.visible(id).cards().fingerprint(context.bean(CardLibrary.class).registry()));
        kept.forget(t.getUuid());
        assertEquals(List.of(), kept.ended(id));
    }

    /** Nobody runs or sees anything of a private deck of another user; of a shared one everybody has their own trials. */
    @Test
    void whoMayTestWhat() throws Exception {
        context.as(anna);
        DeckService.Shelved hers = shelf.copy("bundled:v5-tremere");
        String id = hers.deck().getUuid();
        end(trials.start(request(id, null, 5)));
        String trial = kept.ended(id).getFirst().getUuid();
        context.as(bob);
        assertThrows(IllegalArgumentException.class, () -> trials.start(request(id, null, 5)));
        assertEquals(List.of(), kept.ended(id));
        kept.forget(trial);
        assertNull(kept.findForUser(trial));
        context.as(anna);
        assertEquals(1, kept.ended(id).size());
        decks.describe(id, "Shared", null, null, null, true);
        context.as(bob);
        assertEquals(List.of(), kept.ended(id), "her trials are hers");
        end(trials.start(request(id, null, 5)));
        assertEquals(1, kept.ended(id).size());
        context.as(anna);
        assertEquals(List.of(trial), kept.ended(id).stream().map(StoredTrial::getUuid).toList());
        decks.describe(id, "Shared", null, null, null, false);
        context.as(bob);
        assertEquals(List.of(), kept.ended(id), "not shared any more");
        // a bundled deck is everybody's, the trials of it are not
        end(trials.start(request("bundled:v5-ventrue", null, 5)));
        assertEquals(1, kept.ended("bundled:v5-ventrue").size());
        assertEquals("v5-ventrue", kept.ended("bundled:v5-ventrue").getFirst().getBundled());
        context.as(anna);
        assertEquals(List.of(), kept.ended("bundled:v5-ventrue"));
        assertThrows(IllegalArgumentException.class, () -> trials.start(request("bundled:Nothing", null, 5)));
        assertThrows(IllegalArgumentException.class, () -> trials.start(request("bundled:v5-ventrue", null, Trials.MOST_GAMES + 1)));
    }

    /** A change nobody has saved is played against the version it is of, which stays as it is; only of a deck the user may see. */
    @Test
    void aSwapThatIsNotSaved() throws Exception {
        context.as(anna);
        String id = shelf.copy("bundled:v5-toreador").deck().getUuid();
        Cards cards = decks.visible(id).cards();
        CardRegistry registry = context.bean(CardLibrary.class).registry();
        Cards swapped = cards.with(registry.byName("Telepathic Misdirection"), 2).with(registry.byName("Change of Target"), -2);
        end(trials.start(swap(id, swapped)));
        StoredTrial t = kept.ended(id).getFirst();
        assertEquals("+2 Telepathic Misdirection, \u22122 Change of Target", t.getProposal());
        assertTrue(t.pairs());
        assertNull(t.getAgainst());
        assertEquals(1, t.getVersion());
        assertEquals(cards.fingerprint(context.bean(CardLibrary.class).registry()), t.getCards());
        TrialReport r = t.report();
        assertNotNull(r.difference());
        int in = registry.byName("Telepathic Misdirection").id();
        assertTrue(r.tested().library().stream().anyMatch(c -> c.card() == in), "the first is the one with the swap");
        assertTrue(r.other().library().stream().noneMatch(c -> c.card() == in));
        assertEquals(1, decks.versions(id).size());
        assertEquals(cards, decks.visible(id).cards());
        assertEquals(2, decks.edit(id, null, swapped).version().getNumber());

        assertThrows(IllegalArgumentException.class, () -> trials.start(swap(id, decks.visible(id).cards())), "no change");
        assertThrows(IllegalArgumentException.class, () -> trials.start(swap(id, new Cards(cards.crypt(), java.util.Map.of(), List.of()))), "no library");
        assertThrows(IllegalArgumentException.class, () -> new Request(id, null, 1, swapped, Set.of(Field.PRECONS), 5, DeckTrial.Bot.RULES));
        context.as(bob);
        assertThrows(IllegalArgumentException.class, () -> trials.start(swap(id, cards)), "a private deck of hers");
        end(trials.start(swap("bundled:v5-toreador", swapped)));
        assertEquals(t.getProposal(), kept.ended("bundled:v5-toreador").getFirst().getProposal());
    }

    private static Request swap(String deck, Cards changed) {
        return new Request(deck, null, null, changed, Set.of(Field.PRECONS), 5, DeckTrial.Bot.RULES);
    }

    /** A user's trials go one after the other, another user's beside them; a stopped one keeps what it found. */
    @Test
    void oneAtATimeForAUser() throws Exception {
        context.as(anna);
        String id = shelf.copy("bundled:v5-ventrue").deck().getUuid();
        Job first = trials.start(request(id, null, 5000));
        Job second = trials.start(request(id, null, 5000));
        Job third = trials.start(request(id, null, 5));
        assertTrue(first.playing());
        assertFalse(second.playing());
        assertEquals(List.of(first, second, third), trials.open(id));
        assertEquals(3, Runs.ofUser(anna.getId()).size());
        context.as(bob);
        assertEquals(List.of(), trials.open(id));
        end(trials.start(request("bundled:v5-tremere", null, 5)));
        assertFalse(second.playing());
        second.stop();
        end(second);
        while (first.report().games() < 10) {
            Thread.sleep(20);
        }
        Runs.ofUser(anna.getId()).getFirst().stop(); // as from the corner of any page
        end(first);
        end(third);
        context.as(anna);
        assertEquals(List.of(5, 5000), kept.ended(id).stream().map(StoredTrial::getGames).toList(), "the one that never began left nothing");
        StoredTrial stopped = kept.ended(id).getLast();
        assertEquals(StoredTrial.State.STOPPED, stopped.getState());
        assertTrue(stopped.report().games() >= 5 && stopped.report().games() < 5000);
        assertEquals(List.of(), Runs.ofUser(anna.getId()));
    }

    /** A trial stopped while it begins, as by its deck being deleted at that moment, ends like any other and doesn't stay open. */
    @Test
    void stoppedAsItBegins() throws Exception {
        context.as(anna);
        String id = shelf.copy("bundled:v5-ventrue").deck().getUuid();
        var stopping = Runs.addListener(() -> Runs.ofUser(anna.getId()).forEach(Runs.Run::stop));
        Job j;
        try {
            j = trials.start(request(id, null, 5000));
        } finally {
            stopping.remove();
        }
        end(j);
        assertEquals(List.of(), trials.open(id));
        assertEquals(List.of(), kept.ended(id));
        assertNull(kept.findForUser(j.stored().getUuid()));
        assertEquals(List.of(), Runs.ofUser(anna.getId()));
    }

    /** Deleting a deck stops its trial; its results come back with it from the trash, and are gone when it is gone for good. */
    @Test
    void theTrialsGoWithTheDeck() throws Exception {
        context.as(anna);
        String id = shelf.copy("bundled:v5-malkavian").deck().getUuid();
        end(trials.start(request(id, null, 5)));
        String trial = kept.ended(id).getFirst().getUuid();
        Job j = trials.start(request(id, null, 5000));
        decks.trash(id, true);
        end(j);
        assertEquals(List.of(), kept.ended(id));
        decks.trash(id, false);
        assertTrue(kept.ended(id).stream().anyMatch(t -> t.getUuid().equals(trial)));
        decks.trash(id, true);
        Long row = kept.findForUser(trial).getId();
        assertTrue(context.bean(CleanupService.class).analyze().getPurge().stream().anyMatch(k -> k.toString().contains("StoredTrial") && k.toString().contains(row.toString())),
                "it is purged with the deck");
    }

    /** A deck deleted for good takes its versions and everybody's trials and conversations about it along; only its owner can do that. */
    @Test
    void aDeckIsDeletedForGood() throws Exception {
        TalkService talks = context.bean(TalkService.class);
        context.as(bob);
        String other = decks.create("Bob's", null, null, Cards.NONE).deck().getUuid();
        decks.trash(other, true);
        String id = shelf.copy("bundled:v5-malkavian").deck().getUuid();
        decks.describe(id, "Shared by Bob", null, null, null, true);
        String first = decks.versions(id).getFirst().getUuid();
        decks.addVersion(id, Cards.NONE, null);
        decks.trash(id, true);
        assertEquals(List.of(id, other), decks.thrown().stream().map(t -> t.deck().getUuid()).toList(), "the last one first");
        assertEquals(List.of(2, 1), decks.thrown().stream().map(DeckService.Thrown::versions).toList());
        decks.trash(id, false);
        assertThrows(IllegalArgumentException.class, () -> decks.remove(id), "it is not in the trash");
        context.as(anna);
        end(trials.start(new Request(id, 1, null, Set.of(Field.PRECONS), 5, DeckTrial.Bot.RULES)));
        String trial = kept.ended(id).getFirst().getUuid();
        String talk = talks.begin(id).getUuid();
        assertThrows(Exception.class, () -> decks.remove(id));
        context.as(bob);
        decks.trash(id, true);
        context.as(anna);
        assertThrows(IllegalArgumentException.class, () -> decks.remove(id), "an administrator too has their own trash only");
        assertTrue(decks.thrown().stream().noneMatch(t -> t.deck().getUuid().equals(id)));
        context.as(bob);
        decks.remove(id);
        assertEquals(List.of(other), decks.thrown().stream().map(t -> t.deck().getUuid()).toList());
        assertNull(decks.find(id));
        assertNull(kept.find(trial));
        assertNull(talks.find(talk));
        assertEquals(0L, context.spring.getBean("em", jakarta.persistence.EntityManager.class)
                .createQuery("SELECT COUNT(v) FROM StoredDeckVersion v WHERE v.uuid = :v OR v.deck IS NULL", Long.class).setParameter("v", first).getSingleResult());
        assertThrows(IllegalArgumentException.class, () -> decks.trash(id, false));

        context.as(anna);
        context.bean(CleanupService.class).purge(); // what an administrator's cleanup does with everybody's trash
        context.as(bob);
        assertEquals(List.of(), decks.thrown());
    }

    /** A trial the app was killed in the middle of leaves nothing behind. */
    @Test
    void anOpenTrialOfAnEarlierRunIsDropped() throws Exception {
        context.as(anna);
        StoredTrial t = new StoredTrial();
        t.setBundled("v5-tremere");
        t.setCards("x");
        t.setField("x");
        t.setBot(DeckTrial.Bot.RULES);
        String id = kept.save(t).getUuid();
        assertNotNull(kept.findForUser(id));
        kept.drop(null);
        assertNull(kept.findForUser(id));
    }
}
