package com.github.enerccio.vtes.app.replay;

import com.github.enerccio.vtes.cards.CardType;
import com.github.enerccio.vtes.dsl.ir.Ir;
import com.github.enerccio.vtes.engine.ActionState;
import com.github.enerccio.vtes.engine.CardInstance;
import com.github.enerccio.vtes.engine.Game;
import com.github.enerccio.vtes.engine.PlayerState;
import com.github.enerccio.vtes.engine.Zone;

import java.util.List;

/**
 * The whole table at one moment of a replay, as plain values: everything a viewer of a finished game may see, hidden
 * zones included (hands and the uncontrolled region by name, library and crypt by count). {@link #toJson()} is what the
 * table canvas draws.
 */
public record TableSnapshot(int turn, String phase, int turnPlayer, int edge, String action, boolean over,
                            List<Seat> seats, Stack stack) {

    /**
     * The action in progress as drawn next to its acting minion: the cards played in it, in order, and what it is
     * aimed at ({@code kind} seat, card, or region for a hidden card: a Methuselah's uncontrolled region or hand).
     */
    public record Stack(int actor, boolean directed, List<Entry> entries, List<Aim> aims, Combat combat) {
    }

    /** The combat in progress: its two minions, the round, the range and the step. */
    public record Combat(int acting, int opposing, int round, String range, String step) {
    }

    public record Entry(Card card, int seat, int minion, String role) {
    }

    public record Aim(String kind, int seat, int iid, String region) {
    }

    public record Seat(int seat, String name, int pool, String vp, boolean ousted, int library, int crypt,
                       int ashHeap, List<Card> hand, List<Card> uncontrolled, List<Card> ready, List<Card> torpor,
                       List<Card> inPlay, List<Card> ash) {
    }

    /**
     * A card: {@code cardId} its VEKN id (its image is {@code card-image/<id>.jpg}), {@code kind} is its first card type (vampire, action, master...), {@code capacity} a vampire's capacity
     * or an ally's life (0 for other cards), {@code attached} the cards on it.
     */
    public record Card(int iid, int cardId, String name, String kind, int capacity, int counters, boolean locked,
                       List<Card> attached, boolean back) {

        public Card(int iid, int cardId, String name, String kind, int capacity, int counters, boolean locked, List<Card> attached) {
            this(iid, cardId, name, kind, capacity, counters, locked, attached, false);
        }

        /** A card face down: the viewer can't see it (iid -1, nothing about it). */
        static Card faceDown() {
            return new Card(-1, 0, "?", "card", 0, 0, false, List.of(), true);
        }
    }

    /** The table as everything may see it, hidden zones included (a finished game's replay). */
    public static TableSnapshot of(Game g) {
        return of(g, -1);
    }

    /**
     * The table as the Methuselah in {@code viewer} sees it: the other Methuselahs' hands and uncontrolled regions are
     * cards face down (only their number is known), but a hand somebody plays with open. {@code viewer} -1 sees everything.
     */
    public static TableSnapshot of(Game g, int viewer) {
        Stack stack = stack(g, viewer);
        java.util.Set<Integer> shown = new java.util.HashSet<>();
        if (stack != null) {
            stack.entries().forEach(e -> shown.add(e.card().iid()));
        }
        List<Seat> seats = g.players().stream().map(p -> seat(g, p, viewer < 0 || viewer == p.seat(), viewer >= 0 && g.view(viewer).openHand(p.seat()), shown)).toList();
        return new TableSnapshot(g.turnNumber(), g.phase().name().toLowerCase(), g.turnPlayer(), g.edge(),
                action(g), g.over(), seats, stack);
    }

    /** The action's stack and aims as the viewer sees them: a card in another Methuselah's hidden zone is only a region. */
    private static Stack stack(Game g, int viewer) {
        ActionState a = g.action();
        var cb = g.combat();
        if (a == null && cb == null || a != null && a.stack().isEmpty() && a.aims().isEmpty() && cb == null) {
            return null;
        }
        List<Entry> entries = new java.util.ArrayList<>();
        List<Aim> aims = new java.util.ArrayList<>();
        if (a != null) {
            a.stack().forEach(p -> entries.add(new Entry(card(g, p.card()), p.seat(), p.minion(), p.role())));
            for (ActionState.Aim x : a.aims()) {
                if (x.kind().equals("seat")) {
                    aims.add(new Aim("seat", x.seat(), -1, null));
                    continue;
                }
                Zone z = g.card(x.card()).zone();
                int owner = g.controller(x.card());
                // face down to the others (a hand, an uncontrolled region, a library or crypt, a stored or contested
                // card): only the region it is in, never its id
                boolean faceDown = z == Zone.UNCONTROLLED || z == Zone.HAND || z == Zone.LIBRARY || z == Zone.CRYPT
                        || z == Zone.STORED || z == Zone.CONTESTED;
                boolean hidden = faceDown && viewer >= 0 && viewer != owner;
                aims.add(hidden ? new Aim("region", owner, -1, z == Zone.HAND ? "hand" : z == Zone.UNCONTROLLED
                        ? "uncontrolled" : z.name().toLowerCase())
                        : new Aim("card", owner, x.card(), null));
            }
        }
        Combat combat = null;
        if (cb != null) {
            // the strike cards of the round, set aside until it ends, are played face up
            for (int c : cb.strikeCards()) {
                entries.add(new Entry(card(g, c), g.card(c).owner(), -1, "strike"));
            }
            combat = new Combat(cb.acting(), cb.opposing(), cb.round(), cb.longRange() ? "long" : "close", cb.step());
        }
        int actor = a != null ? a.acting() : cb.acting();
        return new Stack(actor, a != null && a.directed(), List.copyOf(entries), List.copyOf(aims), combat);
    }

    private static Seat seat(Game g, PlayerState p, boolean sees, boolean open, java.util.Set<Integer> shown) {
        return new Seat(p.seat(), p.name(), p.pool(), p.vp().toString(), p.ousted(), p.cards(Zone.LIBRARY).size(),
                p.cards(Zone.CRYPT).size(), p.cards(Zone.ASH_HEAP).size(),
                sees || open ? cards(g, p.cards(Zone.HAND)) : faceDown(p.cards(Zone.HAND).size()),
                sees ? cards(g, p.cards(Zone.UNCONTROLLED)) : faceDown(p.cards(Zone.UNCONTROLLED).size()),
                // an incapacitated imbued lies in the torpor area, the region it stands for (the imbued appendix)
                cards(g, p.cards(Zone.READY)), cards(g, concat(p.cards(Zone.TORPOR), p.cards(Zone.INCAPACITATED))),
                // a card set aside for the action is drawn in its stack, not among the cards in play
                cards(g, concat(p.cards(Zone.IN_PLAY), p.cards(Zone.SET_ASIDE).stream().filter(i -> !shown.contains(i)).toList())),
                cards(g, p.cards(Zone.ASH_HEAP)));
    }

    private static List<Card> faceDown(int n) {
        return java.util.Collections.nCopies(n, Card.faceDown());
    }

    /** The iids of every card drawn in the snapshot, those on other cards included (the cards a viewer can point at). */
    public java.util.Set<Integer> iids() {
        java.util.Set<Integer> out = new java.util.HashSet<>();
        for (Seat s : seats) {
            for (List<Card> list : List.of(s.hand(), s.uncontrolled(), s.ready(), s.torpor(), s.inPlay(), s.ash())) {
                collect(list, out);
            }
        }
        return out;
    }

    /** The numbers of every card that lies there face up, those on other cards and in the action's stack included. */
    public java.util.Set<Integer> cards() {
        java.util.Set<Integer> out = new java.util.HashSet<>();
        for (Seat s : seats) {
            for (List<Card> list : List.of(s.hand(), s.uncontrolled(), s.ready(), s.torpor(), s.inPlay(), s.ash())) {
                numbers(list, out);
            }
        }
        if (stack != null) {
            stack.entries().forEach(e -> numbers(List.of(e.card()), out));
        }
        return out;
    }

    private static void numbers(List<Card> list, java.util.Set<Integer> out) {
        for (Card c : list) {
            if (c.iid() >= 0) {
                out.add(c.cardId());
            }
            numbers(c.attached(), out);
        }
    }

    private static void collect(List<Card> list, java.util.Set<Integer> out) {
        for (Card c : list) {
            if (c.iid() >= 0) {
                out.add(c.iid());
            }
            collect(c.attached(), out);
        }
    }

    private static List<Integer> concat(List<Integer> a, List<Integer> b) {
        return java.util.stream.Stream.concat(a.stream(), b.stream()).toList();
    }

    private static List<Card> cards(Game g, List<Integer> iids) {
        return iids.stream().map(i -> card(g, i)).toList();
    }

    private static Card card(Game g, int iid) {
        CardInstance c = g.card(iid);
        Ir.CardProgram p = g.registry().get(c.cardId());
        List<CardType> types = p.traits().types();
        String kind = types.isEmpty() ? "card" : types.getFirst().name().toLowerCase();
        Integer cap = p.traits().capacity() != null ? p.traits().capacity() : p.traits().life();
        return new Card(iid, c.cardId(), p.name(), kind, cap == null ? 0 : cap, c.counters(), c.locked(), cards(g, c.attached()));
    }

    private static String action(Game g) {
        ActionState a = g.action();
        if (a == null) {
            return null;
        }
        StringBuilder b = new StringBuilder(g.name(a.acting())).append(": ").append(a.kind().replace('_', ' '));
        if (a.target() >= 0) {
            b.append(" at ").append(g.seatName(a.target()));
        }
        if (a.victim() >= 0) {
            b.append(" (").append(g.name(a.victim())).append(')');
        }
        return b.toString();
    }

    // ---- JSON for the canvas (no library: the values are plain) ------------------------------------------------

    public String toJson() {
        StringBuilder b = new StringBuilder("{");
        b.append("\"turn\":").append(turn).append(",\"phase\":");
        str(b, phase);
        b.append(",\"turnPlayer\":").append(turnPlayer).append(",\"edge\":").append(edge).append(",\"action\":");
        str(b, action);
        b.append(",\"over\":").append(over);
        if (stack != null) {
            b.append(",\"stack\":{\"actor\":").append(stack.actor()).append(",\"directed\":").append(stack.directed())
                    .append(",\"entries\":[");
            for (int i = 0; i < stack.entries().size(); i++) {
                Entry e = stack.entries().get(i);
                b.append(i == 0 ? "" : ",").append("{\"card\":");
                card(b, e.card());
                b.append(",\"seat\":").append(e.seat()).append(",\"minion\":").append(e.minion()).append(",\"role\":");
                str(b, e.role());
                b.append('}');
            }
            b.append("],\"aims\":[");
            for (int i = 0; i < stack.aims().size(); i++) {
                Aim x = stack.aims().get(i);
                b.append(i == 0 ? "" : ",").append("{\"kind\":");
                str(b, x.kind());
                b.append(",\"seat\":").append(x.seat()).append(",\"iid\":").append(x.iid()).append(",\"region\":");
                str(b, x.region());
                b.append('}');
            }
            b.append(']');
            if (stack.combat() != null) {
                Combat c = stack.combat();
                b.append(",\"combat\":{\"acting\":").append(c.acting()).append(",\"opposing\":").append(c.opposing())
                        .append(",\"round\":").append(c.round()).append(",\"range\":");
                str(b, c.range());
                b.append(",\"step\":");
                str(b, c.step());
                b.append('}');
            }
            b.append('}');
        }
        b.append(",\"seats\":[");
        for (int i = 0; i < seats.size(); i++) {
            Seat s = seats.get(i);
            b.append(i == 0 ? "" : ",").append("{\"seat\":").append(s.seat()).append(",\"name\":");
            str(b, s.name());
            b.append(",\"pool\":").append(s.pool()).append(",\"vp\":");
            str(b, s.vp());
            b.append(",\"ousted\":").append(s.ousted()).append(",\"library\":").append(s.library())
                    .append(",\"crypt\":").append(s.crypt()).append(",\"ashHeap\":").append(s.ashHeap());
            list(b, "hand", s.hand());
            list(b, "uncontrolled", s.uncontrolled());
            list(b, "ready", s.ready());
            list(b, "torpor", s.torpor());
            list(b, "inPlay", s.inPlay());
            list(b, "ash", s.ash());
            b.append('}');
        }
        return b.append("]}").toString();
    }

    private static void list(StringBuilder b, String key, List<Card> cards) {
        b.append(",\"").append(key).append("\":[");
        for (int i = 0; i < cards.size(); i++) {
            card(b.append(i == 0 ? "" : ","), cards.get(i));
        }
        b.append(']');
    }

    private static void card(StringBuilder b, Card c) {
        b.append("{\"iid\":").append(c.iid()).append(",\"id\":").append(c.cardId()).append(",\"name\":");
        str(b, c.name());
        b.append(",\"kind\":");
        str(b, c.kind());
        if (c.back()) {
            b.append(",\"back\":true");
        }
        b.append(",\"capacity\":").append(c.capacity()).append(",\"counters\":").append(c.counters()).append(",\"locked\":").append(c.locked());
        list(b, "attached", c.attached());
        b.append('}');
    }

    public static void str(StringBuilder b, String s) {
        if (s == null) {
            b.append("null");
            return;
        }
        b.append('"');
        for (char ch : s.toCharArray()) {
            switch (ch) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        b.append(String.format("\\u%04x", (int) ch));
                    } else {
                        b.append(ch);
                    }
                }
            }
        }
        b.append('"');
    }
}
