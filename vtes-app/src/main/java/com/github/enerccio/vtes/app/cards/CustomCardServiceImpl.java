package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.service.CleanupService;
import com.github.enerccio.llm.commons.domain.service.TrashService;
import com.github.enerccio.llm.commons.domain.service.impl.OwnedServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.vtes.app.cards.draw.CardPainter;
import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.dsl.CardScripts;
import com.github.enerccio.vtes.dsl.Diagnostic;
import com.github.enerccio.vtes.dsl.compile.CustomChecks;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.CardNames;
import com.github.enerccio.vtes.engine.CardRegistry;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

public class CustomCardServiceImpl extends OwnedServiceImpl<CustomCard, CustomCardRepository> implements CustomCardService {

    /** The longest script kept; one that may be published is shorter ({@link CustomChecks}). */
    private static final int SCRIPT = 40_000;
    private static final int NOTES = 20_000;
    private static final int LABEL = 255;
    private static final int UNFINISHED = 1_000;

    @Autowired
    private TrashService trash;

    @Autowired
    private CardLibrary library;

    @Autowired
    private CardPainter painter;

    // ---- reading ------------------------------------------------------------------------------------------------

    @Override
    @CommonTxReadOnly
    public List<Own> own() throws Exception {
        return own(getRepository().findAll(currentUser)).stream()
                .sorted(Comparator.comparing((Own o) -> o.card().getName(), String.CASE_INSENSITIVE_ORDER).thenComparing(o -> o.card().getNumber())).toList();
    }

    @Override
    @CommonTxReadOnly
    public Own own(String uuid) throws Exception {
        CustomCard card = findForUser(uuid);
        return card == null ? null : own(card, last(card));
    }

    @Override
    @CommonTxReadOnly
    public List<Own> own(List<CustomCard> cards) throws Exception {
        Map<Integer, CustomCardVersion> last = getRepository().usable(currentUser, cards.stream().map(CustomCard::getNumber).toList()).stream()
                .collect(Collectors.toMap(v -> v.getCard().getNumber(), Function.identity()));
        Map<Long, Map<Long, Integer>> orders = new HashMap<>();
        List<Own> out = new ArrayList<>();
        for (CustomCard c : cards) {
            out.add(own(c, last.get(c.getNumber()), place(c, orders)));
        }
        return List.copyOf(out);
    }

    private Own own(CustomCard card, CustomCardVersion last) throws Exception {
        return own(card, last, place(card, new HashMap<>()));
    }

    private static Own own(CustomCard card, CustomCardVersion last, Place place) {
        return new Own(card, last, last == null || !same(card, last), place, Printed.of(card.look(), place));
    }

    /**
     * Where a card is in its set, null for none.
     *
     * @param orders of the sets that were asked for already: the number of each card by its row id
     */
    private Place place(CustomCard card, Map<Long, Map<Long, Integer>> orders) throws Exception {
        CustomSet s = card.getSet();
        if (s == null || s.isDeleted()) {
            return null;
        }
        Map<Long, Integer> order = orders.get(s.getId());
        if (order == null) {
            order = new HashMap<>();
            for (Long id : getRepository().order(s.getId())) {
                order.put(id, order.size() + 1);
            }
            orders.put(s.getId(), order);
        }
        Integer number = order.get(card.getId());
        return number == null ? null : new Place(s.getUuid(), s.getName(), number, order.size(), s.number(number, order.size()), s.getSymbol());
    }

    private static boolean same(CustomCard card, CustomCardVersion v) {
        return card.getDraft().equals(v.getScript()) && card.look().equals(v.look()) && Objects.equals(card.getDraftArt(), v.getArt());
    }

    private CustomCardVersion last(CustomCard card) throws Exception {
        return getRepository().versions(card).stream().findFirst().orElse(null);
    }

    @Override
    @CommonTxReadOnly
    public List<Published> shared() throws Exception {
        return published(getRepository().usable(currentUser), currentUser).stream().filter(p -> !p.mine()).toList();
    }

    @Override
    @CommonTxReadOnly
    public Published visible(String uuid) throws Exception {
        return uuid == null ? null : published(getRepository().usable(currentUser), currentUser).stream().filter(p -> p.uuid().equals(uuid)).findFirst().orElse(null);
    }

    @Override
    @CommonTxReadOnly
    public List<Published> usable(User user) throws Exception {
        return published(getRepository().usable(user), user);
    }

    @Override
    @CommonTxReadOnly
    public List<Published> usable(User user, Collection<Integer> numbers) throws Exception {
        return numbers.isEmpty() ? List.of() : published(getRepository().usable(user, numbers), user);
    }

    private static List<Published> published(List<CustomCardVersion> versions, User user) {
        return versions.stream().map(v -> {
            CustomCard c = v.getCard();
            return new Published(c.getUuid(), c.getNumber(), c.getOwner().getLogin(), c.getOwner().getId().equals(user.getId()), c.isShared(), c.isCrypt(), v);
        }).sorted(Comparator.comparing(Published::name, String.CASE_INSENSITIVE_ORDER).thenComparing(Published::number)).toList();
    }

    @Override
    @CommonTxReadOnly
    public String why(User user, int number) throws Exception {
        CustomCardNumber n = getRepository().number(number);
        if (n == null) {
            return "There is no custom card " + number + ".";
        }
        if (!getRepository().usable(user, List.of(number)).isEmpty()) {
            return null;
        }
        boolean mine = Objects.equals(n.getMadeBy(), user.getId());
        String name = mine || n.isSeen() ? n.getName() : "The custom card " + number;
        CustomCard card = getRepository().findAll(user).stream().filter(c -> c.getNumber() == number).findFirst().orElse(null);
        if (card != null) {
            return name + " is not published yet.";
        }
        if (mine) {
            return getRepository().findDeleted(user).stream().anyMatch(c -> c.getNumber() == number) ? name + " is in the trash." : name + " was deleted.";
        }
        // whether a card that is not shared is there at all is its maker's own business
        return name + (n.isSeen() ? " is not shared any more, or it was deleted." : " is not shared.");
    }

    @Override
    @CommonTxReadOnly
    public String name(User user, int number) throws Exception {
        CustomCardNumber n = getRepository().number(number);
        return n != null && (n.isSeen() || Objects.equals(n.getMadeBy(), user.getId())) ? n.getName() : null;
    }

    @Override
    @CommonTxReadOnly
    public List<CustomCardVersion> versions(String uuid) throws Exception {
        CustomCard card = findForUser(uuid);
        return card == null ? List.of() : getRepository().versions(card);
    }

    @Override
    @CommonTxReadOnly
    public List<Integer> playedDifferently(Collection<Integer> numbers, Date time) throws Exception {
        return getRepository().playedDifferently(numbers, time);
    }

    @Override
    @CommonTxReadOnly
    public List<Integer> allNumbers() throws Exception {
        return getRepository().allNumbers(currentUser);
    }

    // ---- making -------------------------------------------------------------------------------------------------

    @Override
    @CommonTx
    public Own create(String name, boolean crypt) throws Exception {
        return begun(name, crypt ? Skeleton.BLANK_VAMPIRE : Skeleton.BLANK);
    }

    @Override
    @CommonTx
    public Own create(String name, Skeleton as) throws Exception {
        return begun(name, as);
    }

    private Own begun(String name, Skeleton as) throws Exception {
        String n = name == null || name.isBlank() ? "New card" : name.replaceAll("\\s+", " ").strip();
        CustomChecks.nameProblem(n).ifPresent(p -> {
            throw new IllegalArgumentException(sentence(p));
        });
        return made(n, as.crypt(), number -> as.script(number, n), Look.DEFAULT, null);
    }

    @Override
    @CommonTx
    public Own copy(int number) throws Exception {
        if (!CardRegistry.custom(number)) {
            Ir.CardProgram card = library.registry().find(number).orElseThrow(() -> new IllegalArgumentException("There is no such card."));
            String name = ScriptText.copyName(card.name());
            return made(name, card.traits().crypt(), n -> ScriptText.copied(ScriptText.official(card), n, name), Look.DEFAULT, number);
        }
        List<Published> found = published(getRepository().usable(currentUser, List.of(number)), currentUser);
        if (!found.isEmpty()) {
            CustomCardVersion v = found.getFirst().version();
            String name = ScriptText.copyName(v.getName());
            return made(name, found.getFirst().crypt(), n -> ScriptText.copied(v.getScript(), n, name), v.look(), number);
        }
        CustomCard card = getRepository().findAll(currentUser).stream().filter(c -> c.getNumber() == number).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("The card is not there any more, or it is not shared."));
        String name = ScriptText.copyName(card.getName());
        return made(name, card.isCrypt(), n -> ScriptText.copied(card.getDraft(), n, name), card.look(), number);
    }

    @Override
    @CommonTx
    public Own read(String script, Look look) throws Exception {
        if (script.length() > SCRIPT) {
            throw new IllegalArgumentException("The script is too long.");
        }
        String said = ScriptText.name(script);
        String name = said == null ? "Imported card" : said;
        List<Ir.CardProgram> cards = CardScripts.compileCustom(CustomChecks.FIRST_ID, ScriptText.copied(script, CustomChecks.FIRST_ID, name), null).scripts().cards();
        return made(name, !cards.isEmpty() && cards.getFirst().traits().crypt(), n -> ScriptText.copied(script, n, name), look, null);
    }

    @Override
    @CommonTx
    public Own arrive(String uuid, String script, Look look, Origin origin) throws Exception {
        String name = Objects.requireNonNullElse(ScriptText.name(script), "Imported card");
        CustomCard card;
        if (uuid == null) {
            card = mine(read(script, look).card().getUuid());
        } else {
            card = mine(uuid);
            kept(card, ScriptText.copied(script, card.getNumber(), name), look);
            card = mine(uuid);
        }
        card.setSource(origin.source());
        card.setSourceHash(origin.hash());
        card.setRarity(card.getRarity() == null ? origin.rarity() : card.getRarity());
        card.setUnfinished(origin.unfinished());
        return own(save(card), last(card));
    }

    @Override
    @CommonTx
    public void arrived(String uuid) throws Exception {
        CustomCard card = mine(uuid);
        card.setSourceState(own(card, null).state());
        getRepository().saveWithoutModification(card);
    }

    @Override
    @CommonTx
    public void unfinished(String uuid, String what) throws Exception {
        CustomCard card = mine(uuid);
        card.setUnfinished(what == null || what.isBlank() ? null : what.strip().substring(0, Math.min(UNFINISHED, what.strip().length())));
        save(card);
    }

    private Own made(String name, boolean crypt, Function<Integer, String> script, Look look, Integer copiedFrom) throws Exception {
        CustomCardNumber n = new CustomCardNumber();
        Integer last = getRepository().lastNumber();
        n.setNumber(last == null ? CustomChecks.FIRST_ID : last + 1);
        if (n.getNumber() > CustomChecks.LAST_ID) {
            throw new IllegalStateException("There are no numbers left for custom cards.");
        }
        n.setName(name);
        n.setCrypt(crypt);
        n.setMadeBy(currentUser.getId());
        getRepository().saveNumber(n);
        CustomCard card = new CustomCard();
        card.setNumber(n.getNumber());
        card.setName(name);
        card.setCrypt(crypt);
        card.setDraft(script.apply(n.getNumber()));
        card.look(look);
        card.setCopiedFrom(copiedFrom);
        return own(save(card), null);
    }

    @Override
    @CommonTx
    public Own draft(String uuid, String script, Look look) throws Exception {
        return kept(mine(uuid), script, look);
    }

    @Override
    @CommonTx
    public Own draft(String uuid, String script, Look look, String seen) throws Exception {
        CustomCard card = mine(uuid);
        if (!own(card, null).state().equals(seen)) {
            throw new Stale();
        }
        return kept(card, script, look);
    }

    @Override
    @CommonTx
    public Own restore(String uuid, int version) throws Exception {
        CustomCard card = mine(uuid);
        CustomCardVersion v = getRepository().versions(card).stream().filter(x -> x.getNumber() == version).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("There is no version " + version + "."));
        card.setDraftArt(v.getArt());
        return kept(card, v.getScript(), v.look());
    }

    private Own kept(CustomCard card, String script, Look look) throws Exception {
        if (script == null || script.length() > SCRIPT) {
            throw new IllegalArgumentException("The script is too long.");
        }
        CustomCardVersion last = last(card);
        card.setDraft(script);
        if (look != null) {
            card.look(look);
        }
        String name = ScriptText.name(script);
        boolean crypt = card.isCrypt();
        if (last == null) {
            List<Ir.CardProgram> read = CardScripts.compileCustom(card.getNumber(), script, null).scripts().cards();
            crypt = read.isEmpty() || read.getFirst().traits().types().isEmpty() ? crypt : read.getFirst().traits().crypt();
        }
        if (name != null && !name.equals(card.getName()) || crypt != card.isCrypt()) {
            card.setName(name == null ? card.getName() : name);
            card.setCrypt(crypt);
            if (last == null) {
                named(card, card.getName());
            }
        }
        return own(save(card), last);
    }

    /** What decks call the card when it is gone: others go on knowing it by the name it had while it was shared. */
    private void named(CustomCard card, String name) throws Exception {
        CustomCardNumber n = getRepository().number(card.getNumber());
        if (card.isShared() || !n.isSeen()) {
            n.setName(name);
        }
        n.setCrypt(card.isCrypt());
        n.setSeen(n.isSeen() || card.isShared() && last(card) != null);
        getRepository().saveNumber(n);
    }

    @Override
    @CommonTx
    public void art(String uuid, String art) throws Exception {
        CustomCard card = mine(uuid);
        card.setDraftArt(art);
        save(card);
    }

    @Override
    @CommonTx
    public void notes(String uuid, String notes, String seen) throws Exception {
        if (notes != null && notes.length() > NOTES) {
            throw new IllegalArgumentException("The notes are too long: at most " + NOTES + " characters.");
        }
        CustomCard card = mine(uuid);
        if (!Objects.requireNonNullElse(card.getNotes(), "").equals(Objects.requireNonNullElse(seen, ""))) {
            throw new Stale();
        }
        card.setNotes(notes == null || notes.isBlank() ? null : notes);
        save(card);
    }

    @Override
    @CommonTxReadOnly
    public List<String> obstacles(String uuid) throws Exception {
        CustomCard card = mine(uuid);
        return obstacles(card, compiled(card, last(card)));
    }

    private static CardScripts.Result compiled(CustomCard card, CustomCardVersion last) {
        return CardScripts.compileCustom(card.getNumber(), card.getDraft(), last == null ? null : card.isCrypt());
    }

    private List<String> obstacles(CustomCard card, CardScripts.Result r) throws Exception {
        if (!r.ok()) {
            return r.errors().stream().map(CustomCardServiceImpl::line).toList();
        }
        List<String> out = new ArrayList<>();
        if (card.getUnfinished() != null) {
            out.add("It is marked as not finished: " + card.getUnfinished());
        }
        Ir.CardProgram p = r.scripts().cards().getFirst();
        String taken = CustomNames.problem(p.name(), p.traits());
        if (taken != null) {
            out.add(taken);
        }
        String other = namesake(card, p.name());
        if (other != null) {
            out.add("You have another card named " + other + ": give this one another name.");
        }
        out.addAll(painter.draw(new CardPainter.Face(p.name(), p.traits(), card.look(), null)).problems());
        return out;
    }

    /** The name of another published card of the user's which can't be told apart from this one, null when there is none. */
    private String namesake(CustomCard card, String name) throws Exception {
        String key = CardNames.key(name);
        return getRepository().publishedNames(currentUser).entrySet().stream().filter(e -> e.getKey() != card.getNumber() && CardNames.key(e.getValue()).equals(key))
                .map(Map.Entry::getValue).findFirst().orElse(null);
    }

    private static String line(Diagnostic d) {
        return "Line " + d.pos().line() + ": " + d.message();
    }

    @Override
    @CommonTx
    public CustomCardVersion publish(String uuid, String label) throws Exception {
        CustomCard card = mine(uuid);
        CustomCardVersion last = last(card);
        Printed printed = own(card, last).printed();
        if (last != null && same(card, last) && last.printed().equals(printed)) {
            return last;
        }
        CardScripts.Result r = compiled(card, last);
        List<String> obstacles = obstacles(card, r);
        if (!obstacles.isEmpty()) {
            throw new IllegalArgumentException(obstacles.getFirst() + (obstacles.size() > 1 ? " (and " + (obstacles.size() - 1) + " more)" : ""));
        }
        Ir.CardProgram p = r.scripts().cards().getFirst();
        CustomCardVersion v = new CustomCardVersion();
        v.setCard(card);
        v.setNumber(last == null ? 1 : last.getNumber() + 1);
        v.setName(p.name());
        v.setScript(card.getDraft());
        v.setHash(p.version());
        v.look(card.look());
        v.setArt(card.getDraftArt());
        v.printed(printed);
        v.setLabel(cut(label));
        v = getRepository().saveVersion(v);
        card.setName(p.name());
        card.setCrypt(p.traits().crypt());
        named(save(card), p.name());
        return v;
    }

    @Override
    @CommonTx
    public void label(String uuid, int version, String label) throws Exception {
        for (CustomCardVersion v : getRepository().versions(mine(uuid))) {
            if (v.getNumber() == version) {
                v.setLabel(cut(label));
                getRepository().saveVersion(v);
            }
        }
    }

    @Override
    @CommonTx
    public void share(String uuid, boolean shared) throws Exception {
        CustomCard card = mine(uuid);
        card.setShared(shared);
        card = save(card);
        CustomCardVersion last = last(card);
        if (last != null) {
            named(card, last.getName());
        }
    }

    // ---- the trash ----------------------------------------------------------------------------------------------

    @Override
    @CommonTx
    public void trash(String uuid, boolean trashed) throws Exception {
        CustomCard card = find(find(uuid));
        if (card == null || !isMine(card)) {
            throw new IllegalArgumentException("The card is not there any more.");
        }
        if (trashed) {
            delete(card, false);
        } else {
            CustomCardVersion last = last(card);
            String other = last == null ? null : namesake(card, last.getName());
            if (other != null) {
                throw new IllegalArgumentException("You have another card named " + other + " now. Give that one another name and publish it, or delete it, then restore this one.");
            }
            card.setDeleted(false);
            save(card);
        }
    }

    @Override
    @CommonTxReadOnly
    public List<CustomCard> thrown() throws Exception {
        return getRepository().findDeleted(currentUser);
    }

    @Override
    @CommonTx
    public void remove(String uuid) throws Exception {
        CustomCard card = find(find(uuid));
        if (card == null || !isMine(card) || !card.isDeleted()) {
            throw new IllegalArgumentException("The card is not in your trash any more.");
        }
        TrashService.DeleteResult r = trash.deletePermanently(List.of(new CleanupService.EntityKey(CustomCard.class, card.getId())));
        if (r.isBlocked()) {
            throw new IllegalStateException("something still needs it: " + String.join(", ", r.getBlocked().values().iterator().next()));
        }
    }

    private boolean isMine(CustomCard card) {
        return card.getOwner() != null && Objects.equals(card.getOwner().getId(), currentUser.getId());
    }

    private CustomCard mine(String uuid) throws Exception {
        CustomCard card = findForUser(uuid);
        if (card == null) {
            throw new IllegalArgumentException("The card is not there any more, or it is not yours.");
        }
        return card;
    }

    private static String cut(String s) {
        return s == null || s.isBlank() ? null : s.strip().substring(0, Math.min(s.strip().length(), LABEL));
    }

    private static String sentence(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1) + ".";
    }
}
