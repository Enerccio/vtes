package com.github.enerccio.vtes.app.tournaments;

import com.github.enerccio.vtes.app.play.SharedGame.Times;
import com.github.enerccio.vtes.app.replay.Bot;
import com.github.enerccio.vtes.app.tables.TableSheet.Hand;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * A tournament of several people before it begins: what is to be played, and who has sat down.
 *
 * @param places the seats for people, the host's among them
 * @param people who sits on them, the host first
 * @param others the computer players
 * @param away   the ids of those the host has taken off: they can't take part again with this link
 */
record Signup(int rounds, int limit, boolean draft, Times times, int places, List<Guest> people, List<Computer> others, Set<Long> away) {

    /** @param deck null while they have not chosen */
    record Guest(String name, Long user, Hand deck) {
    }

    /**
     * @param name  null for a bot without one
     * @param named the uuid of the computer player with that name, or null
     */
    record Computer(String name, Bot bot, String named, Hand deck) {
    }

    Signup {
        people = List.copyOf(people);
        others = List.copyOf(others);
        away = new TreeSet<>(away);
    }

    /** With everybody there. */
    int most() {
        return places + others.size();
    }

    Guest guest(Long user) {
        return people.stream().filter(p -> p.user.equals(user)).findFirst().orElse(null);
    }

    private Signup with(List<Guest> people, Set<Long> away) {
        return new Signup(rounds, limit, draft, times, places, people, others, away);
    }

    Signup with(Guest guest) {
        List<Guest> all = new ArrayList<>(people);
        int at = guest(guest.user) == null ? -1 : all.indexOf(guest(guest.user));
        if (at < 0) {
            all.add(guest);
        } else {
            all.set(at, guest);
        }
        return with(all, away);
    }

    /** @param off by the host */
    Signup without(Long user, boolean off) {
        Set<Long> gone = new TreeSet<>(away);
        if (off) {
            gone.add(user);
        }
        return with(people.stream().filter(p -> !p.user.equals(user)).toList(), gone);
    }

    /** With a new link everybody can take part who has it. */
    Signup forgiven() {
        return with(people, Set.of());
    }
}
