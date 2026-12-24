package com.github.enerccio.vtes.app.players;

import com.github.enerccio.llm.commons.domain.service.CleanupService;
import com.github.enerccio.llm.commons.domain.service.TrashService;
import com.github.enerccio.llm.commons.domain.service.impl.OwnedServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.replay.SavedGame;
import com.github.enerccio.vtes.bots.llm.PlayerMind;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;

public class PlayerServiceImpl extends OwnedServiceImpl<ComputerPlayer, PlayerRepository> implements PlayerService {

    private static final Comparator<ComputerPlayer> BY_NAME = Comparator.comparing(ComputerPlayer::getName, String.CASE_INSENSITIVE_ORDER).thenComparing(ComputerPlayer::getId);

    @Autowired
    private TrashService trash;

    @Override
    @CommonTxReadOnly
    public List<ComputerPlayer> own() throws Exception {
        return getRepository().findAll(currentUser).stream().sorted(BY_NAME).toList();
    }

    @Override
    @CommonTxReadOnly
    public List<ComputerPlayer> shared() throws Exception {
        return getRepository().findShared(currentUser.getId()).stream().sorted(BY_NAME).toList();
    }

    @Override
    @CommonTxReadOnly
    public ComputerPlayer visible(String uuid) throws Exception {
        return uuid == null ? null : getRepository().findVisible(uuid, currentUser.getId());
    }

    @Override
    public boolean mine(ComputerPlayer player) {
        return player.getOwner() != null && Objects.equals(player.getOwner().getId(), currentUser.getId());
    }

    @Override
    @CommonTx
    public ComputerPlayer create(Sheet sheet) throws Exception {
        return save(filled(new ComputerPlayer(), sheet));
    }

    @Override
    @CommonTx
    public ComputerPlayer change(String uuid, Sheet sheet) throws Exception {
        ComputerPlayer p = findForUser(uuid);
        if (p == null) {
            throw new IllegalArgumentException("The player is not there any more, or it is not yours.");
        }
        return save(filled(p, sheet));
    }

    private ComputerPlayer filled(ComputerPlayer p, Sheet s) throws Exception {
        String name = name(s.name());
        for (ComputerPlayer other : getRepository().findAll(currentUser)) {
            if (!other.getId().equals(p.getId()) && other.getName().equalsIgnoreCase(name)) {
                throw new IllegalArgumentException("You have another player named " + other.getName() + ".");
            }
        }
        if (s.bot() == null) {
            throw new IllegalArgumentException("Choose who plays it.");
        }
        if (s.bot() == Bot.LOCAL && (s.ai() == null || s.ai().isBlank())) {
            throw new IllegalArgumentException("Choose the AI that plays it.");
        }
        String manner = s.manner() == null ? "" : PlayerMind.plain(s.manner()).replaceAll("\\s+", " ");
        if (manner.length() > MANNER) {
            throw new IllegalArgumentException("How it likes to play is too long: " + manner.length() + " characters, at most " + MANNER + ".");
        }
        p.setName(name);
        p.setBot(s.bot());
        p.setAi(s.bot() == Bot.LOCAL ? s.ai() : null);
        p.setManner(manner.isEmpty() ? null : manner);
        p.setShared(s.shared());
        return p;
    }

    /** A name that can stand in a prompt, a log and a list, and is nobody else's there. */
    private static String name(String wanted) {
        String name = wanted == null ? "" : wanted.replaceAll("\\s+", " ").strip();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("Give the player a name.");
        }
        if (name.length() > NAME) {
            throw new IllegalArgumentException("The name is too long: at most " + NAME + " characters.");
        }
        if (!name.matches("[\\p{L}\\p{M}\\p{N} .,'\u2019&_-]+") || !name.matches(".*[\\p{L}\\p{N}].*")) {
            throw new IllegalArgumentException("A name has letters, digits, spaces and . , ' & _ - only.");
        }
        if (Stream.concat(Arrays.stream(Bot.values()).map(Bot::label), Stream.of("You", "A person", "Person")).anyMatch(n -> n.equalsIgnoreCase(name))) {
            throw new IllegalArgumentException("\"" + name + "\" would be taken for somebody else: choose another name.");
        }
        return name;
    }

    @Override
    @CommonTx
    public void trash(String uuid, boolean trashed) throws Exception {
        ComputerPlayer p = find(find(uuid));
        if (p == null || !mine(p)) {
            throw new IllegalArgumentException("The player is not there any more.");
        }
        if (trashed) {
            delete(p, false);
            return;
        }
        String name = p.getName().toLowerCase(Locale.ROOT);
        if (getRepository().findAll(currentUser).stream().anyMatch(o -> !o.getId().equals(p.getId()) && o.getName().toLowerCase(Locale.ROOT).equals(name))) {
            throw new IllegalArgumentException("You have another player named " + p.getName() + " now: rename that one first.");
        }
        p.setDeleted(false);
        save(p);
    }

    @Override
    @CommonTxReadOnly
    public List<ComputerPlayer> thrown() throws Exception {
        return getRepository().findDeleted(currentUser);
    }

    @Override
    @CommonTx
    public void remove(String uuid) throws Exception {
        ComputerPlayer p = find(find(uuid));
        if (p == null || !mine(p) || !p.isDeleted()) {
            throw new IllegalArgumentException("The player is not in your trash any more.");
        }
        TrashService.DeleteResult r = trash.deletePermanently(List.of(new CleanupService.EntityKey(ComputerPlayer.class, p.getId())));
        if (r.isBlocked()) {
            throw new IllegalStateException("something still needs it: " + String.join(", ", r.getBlocked().values().iterator().next()));
        }
    }

    // ---- what they remember --------------------------------------------------------------------------------------

    private ComputerPlayer playable(String uuid) throws Exception {
        ComputerPlayer p = uuid == null ? null : getRepository().findVisible(uuid, currentUser.getId());
        if (p == null) {
            throw new IllegalArgumentException("The player is not there any more, or it is not shared with you.");
        }
        return p;
    }

    private PlayerMemory row(ComputerPlayer p) throws Exception {
        PlayerMemory m = getRepository().memory(p, currentUser.getId());
        if (m == null) {
            m = new PlayerMemory();
            m.setPlayer(p);
            m.setOwner(userService.find(currentUser.getId()));
            m.memory(Memory.EMPTY);
            m = getRepository().saveMemory(m);
        }
        return m;
    }

    @Override
    @CommonTxReadOnly
    public Remembered memory(String player) throws Exception {
        PlayerMemory m = getRepository().memory(playable(player), currentUser.getId());
        return m == null ? new Remembered(true, Memory.EMPTY) : new Remembered(m.isLearning(), m.memory());
    }

    @Override
    @CommonTx
    public void learning(String player, boolean on) throws Exception {
        PlayerMemory m = row(playable(player));
        m.setLearning(on);
        getRepository().saveMemory(m);
    }

    @Override
    @CommonTx
    public Memory write(String player, int base, String text) throws Exception {
        PlayerMemory m = row(playable(player));
        Memory now = m.memory();
        String t = text == null ? "" : PlayerMind.plain(text);
        if (t.length() > PlayerMind.BUDGET) {
            throw new IllegalArgumentException("The memory is too long: " + t.length() + " characters, at most " + PlayerMind.BUDGET + ".");
        }
        if (now.last() != base) {
            throw new IllegalStateException("The memory has changed meanwhile: look at the new one first.");
        }
        if (t.equals(now.text())) {
            return now;
        }
        Memory next = now.next(t.isEmpty() ? Memory.By.CLEARED : Memory.By.PERSON, null, null, t);
        m.memory(next);
        getRepository().saveMemory(m);
        return next;
    }

    @Override
    @CommonTx
    public void forget(String player) throws Exception {
        PlayerMemory m = row(playable(player));
        // the row stays, and the numbers go on: a game under way must not take its old memory for this one
        m.memory(new Memory(m.memory().last() + 1, List.of()));
        getRepository().saveMemory(m);
    }

    @Override
    @CommonTx
    public Seated seat(String player) throws Exception {
        ComputerPlayer p = playable(player);
        if (!p.getBot().model()) {
            return Seated.named(p.getUuid(), p.getName());
        }
        PlayerMemory m = row(p);
        return new Seated(p.getUuid(), p.getName(), p.getManner(), currentUser.getId(), m.getUuid(), m.memory().last(), m.memory().text());
    }

    @Override
    @CommonTxReadOnly
    public Seated seat(SavedGame.Player saved) throws Exception {
        ComputerPlayer p = getRepository().findVisible(saved.id(), currentUser.getId());
        PlayerMemory m = p == null || saved.memory() == null ? null : getRepository().memory(p, currentUser.getId());
        if (m == null || !m.getUuid().equals(saved.memory())) {
            return new Seated(saved.id(), saved.name(), null, null, saved.memory(), saved.version(), "");
        }
        String then = m.memory().text(saved.version());
        return new Seated(saved.id(), saved.name(), p.getManner(), currentUser.getId(), m.getUuid(), saved.version(), then == null ? "" : then);
    }

    /** The memory a player writes to after a game, null when it is not to. */
    private PlayerMemory learner(Seated s) throws Exception {
        ComputerPlayer p = s.user() == null ? null : getRepository().findVisible(s.player(), s.user());
        PlayerMemory m = p == null || !p.getBot().model() ? null : getRepository().memory(p, s.user());
        return m == null || !m.isLearning() || !m.getUuid().equals(s.memory()) ? null : m;
    }

    @Override
    @CommonTxReadOnly
    public Memory toLearn(Seated player, String game) throws Exception {
        PlayerMemory m = learner(player);
        return m == null || m.memory().has(game) ? null : m.memory();
    }

    @Override
    @CommonTx
    public boolean learned(Seated player, int base, String game, String about, String text) throws Exception {
        PlayerMemory m = learner(player);
        if (m == null || m.memory().last() != base || m.memory().has(game)) {
            return false;
        }
        m.memory(m.memory().next(Memory.By.GAME, game, about, text));
        getRepository().saveMemory(m);
        return true;
    }
}
