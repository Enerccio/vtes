package com.github.enerccio.vtes.engine;

import java.util.HashSet;
import java.util.Set;

/** The action in progress (Rulebook pp. 25-26). */
public final class ActionState {

    final int id;
    /** Not final: Mask of a Thousand Faces gives the action to another vampire. */
    int acting;
    final int actingSeat;
    final String kind;
    /** The Methuselah a directed action is directed at; -1 for an undirected action. */
    int target;
    /** The vampire in torpor a rescue or diablerise action is aimed at (Rulebook p. 23); -1 for none. */
    int victim = -1;
    /** The action card, or the card in play giving the action; -1 for a basic action. */
    int card = -1;
    /** The action card's mode; whether a card in play gives the action (an ability), not an action card. */
    int cardMode;
    boolean fromAbility;
    /**
     * The acting minion's own effects used on this action (Mask of a Thousand Faces, RTR 19980623): the inherent stealth
     * that made a block attempt fail, and the names of the cards on it whose trigger fired (Aching Beauty).
     */
    int inherentStealthUsed;
    java.util.List<String> ownCardsUsed = java.util.List.of();
    int blocker = -1;
    boolean blocked;
    /** The minions whose block succeeded in this action, in order (a continued action may be blocked again). */
    java.util.List<Integer> blocks = java.util.List.of();
    /** Minions this directed action burned outside combat, with their controller then: {minion, seat}. */
    java.util.List<int[]> burned = java.util.List.of();
    /** Vampires this action made Anarch (CrimethInc.). */
    Set<Integer> madeAnarch = new HashSet<>();
    /** After its combat, the blocked action continues as if unblocked (Form of Mist [PRO]). */
    boolean continueUnblocked;
    /** The action is one of "the next X actions" given +1 stealth (Veil the Legions [OBF]). */
    boolean veiled;
    boolean resolved;
    boolean bleedSuccessful;
    /** The pool the bleed's target lost (Alamut): the amount, or what they had. */
    int poolLost;
    /** A hunt that gained the hunter blood (LSJ 20050720-2). */
    boolean huntSuccessful;
    /** The blood the hunt gained (Masquerade Endangered burns it again). */
    int huntGain;
    /** Set by a target change; the action goes back to state A with the block passes cleared (Rulebook p. 26). */
    boolean retargeted;
    /** An effect ended the action (Change of Target, Mirror Walk): no resolution, no block consequences (p. 26). */
    boolean ended;
    /** "The action fails" once the combat it starts is over (Ensconced): it goes on until then. */
    boolean endAfterCombat;
    /** "The action fails" (Alternate Personality, G00157): ended, but it reached resolution, so it is not repeated. */
    boolean failed;
    /**
     * Resolved unblocked with no effect (G00077): a requirement or a target no longer met, or the cost not payable in
     * full. Still a successful action (ENGINE-CONV-025).
     */
    boolean fizzled;
    /**
     * What counts as "the same action" (Rulebook p. 24; Change of Target rulings): the action card or the card in play
     * providing it, else the basic action with its target.
     */
    String key = "";
    /** Minions woken this action: they block and play reactions as though unlocked (Rulebook glossary p. 44). */
    Set<Integer> woken = new HashSet<>();
    /** The block cost the current blocker paid as it attempted the block (a cost made later is asked again, G00088). */
    int blockCostPaid;
    /** Woken minions that may play only reactions requiring this Discipline (Helena: Auspex). */
    java.util.Map<Integer, String> wakeOnly = new java.util.HashMap<>();
    /** Methuselahs who declined to block: final for the action unless the target changes (p. 26). */
    java.util.List<Integer> passed = java.util.List.of();
    /** A card declared a block attempt ({@code attempt_block}: Second Tradition); the action goes to state B. */
    boolean blockDeclared;
    /** All have declined to block (state C), for cards "only usable after blocks are declined" (Ophidian Gaze [PRE][SER]). */
    boolean blocksDeclined;
    /** Extra blood or life for minion cards that reduce the bleed or change its target (Suspension of Disbelief [CHI]). */
    int bleedReduceCost;
    /** Methuselahs whose corruption counters were burned during the action (Rise of the Fallen). */
    java.util.Set<Integer> corruptionBurned = new HashSet<>();
    /** An effect made the current block attempt fail (block_fails: Call of the Hungry Dead, The Kiss of Ra). */
    boolean blockFailed;
    /** "minion:cardId" of every action modifier and reaction played: each minion plays a card once per action (p. 25). */
    Set<String> played = new HashSet<>();

    /**
     * "minion:DISCIPLINE" for every Discipline a minion used to play a card in this action, cancelled cards included
     * (Dabbler: "used three or more different Disciplines", ANK 20220411).
     */
    Set<String> disciplines = new HashSet<>();
    /** The Disciplines required by action modifier cards vampires played in the action (Phased Motion Detector). */
    Set<String> modifierDisciplines = new HashSet<>();
    /** The bleed burns no pool and is unsuccessful, though the action succeeds (bleed_fails: Spying Mission [OBF]). */
    boolean bleedFailed;
    /** The most pool the bleed burns, the excess ignored (bleed_cap: Cat Burglary, Night Moves). */
    int bleedCap = Integer.MAX_VALUE;
    /** Who burns pool for this bleed instead of its target (Major Boon), -1 for the target; the card that did it. */
    int bleedPayer = -1;
    int bleedPayerCard = -1;
    /** A Major Boon was played or burned on this bleed: only "would be successful" cards may follow (LSJ 20090205). */
    boolean boon;
    /** Blocked, no combat: a blocking vampire may diablerise the acting one (torpor_block: Rapid Healing). */
    boolean torporBlock;
    /** The acting minion was in the ready region as the action began (not an action from torpor). */
    /** The acting Methuselah had the Edge or a victory point as the action was announced (The Rising). */
    boolean edgeOrVpAtStart;
    boolean actingReady;
    /** Blocked with no combat, the blocker still locked (block_without_combat: Ghoul Escort). */
    boolean noCombat;
    /** Between a successful block and its resolution (the window where Mental Maze and the slaves are played). */
    boolean beforeBlockResolution;
    /**
     * A combat that replaces the block's (a slave's "cancel the combat ... and enter combat with the blocker"), begun
     * as the block resolves, so an effect ending the action first stops it (Mental Maze, ANK 20171212).
     */
    int[] blockCombat;
    /** Minions whose block attempt failed are locked as the action resolves (lock_failed_blockers: Faceless Night [OBF]). */
    boolean lockFailedBlockers;
    /** The minions whose block attempt failed this action. */
    Set<Integer> failedBlockers = new HashSet<>();
    /** The Methuselahs who gained a victory point during this action (Edge of the World). */
    Set<Integer> vpGained = new HashSet<>();
    /** Pool each Methuselah burned or paid during this action, by any effect (Věnceslava, The Implacable). */
    java.util.Map<Integer, Integer> poolBurned = new java.util.HashMap<>();
    /** The vampires a gain of blood of which was replaced this action (GainWindow): the hunt was successful all the same. */
    java.util.Set<Integer> gainReplaced = java.util.Set.of();
    /** Blood each minion lost to damage in this action's combats (Momentary Delay). */
    java.util.Map<Integer, Integer> bloodLostTo = new java.util.HashMap<>();
    /** The minions that ended a combat of this action with a strike, before the press step (Momentary Delay). */
    java.util.Set<Integer> combatEnders = new HashSet<>();
    /** Every minion that has attempted to block this action, whatever came of it (Blessing of Chaos, LSJ 20080818). */
    Set<Integer> attempted = new HashSet<>();
    /** The conviction cards named as the action was announced, to be burned for its cost (Travis, RTR 20111202). */
    java.util.List<Integer> convictionNamed = new java.util.ArrayList<>();

    /** The cards played in this action, in order (the table shows them next to the acting minion). */
    java.util.List<Played> stack = java.util.List.of();
    /** The strike cards chosen as strikes in the action's combats (shown with the combat, not in the stack). */
    java.util.List<Played> struck = java.util.List.of();
    /** What the action is aimed at, as chosen: Methuselahs and cards (the table draws an arrow to each). */
    java.util.List<Aim> aims = java.util.List.of();
    /** A clan the action named as it was announced (Condemn the Sins of the Father), else null. */
    String namedClan;

    /** A card played in the action: its role is action, ability, modifier, reaction or combat. */
    public record Played(int card, int seat, int minion, String role) {
    }

    /** A target: kind {@code seat} (a Methuselah, bleeds and directed actions) or {@code card} (a minion, a card). */
    public record Aim(String kind, int seat, int card) {
    }

    ActionState(int id, int acting, int actingSeat, String kind, int target) {
        this.id = id;
        this.acting = acting;
        this.actingSeat = actingSeat;
        this.kind = kind;
        this.target = target;
    }

    ActionState copy() {
        ActionState a = new ActionState(id, acting, actingSeat, kind, target);
        a.victim = victim;
        a.namedClan = namedClan;
        a.card = card;
        a.blocker = blocker;
        a.blocked = blocked;
        a.blocks = blocks;
        a.burned = burned;
        a.continueUnblocked = continueUnblocked;
        a.blocksDeclined = blocksDeclined;
        a.bleedReduceCost = bleedReduceCost;
        a.corruptionBurned = new HashSet<>(corruptionBurned);
        a.madeAnarch = new HashSet<>(madeAnarch);
        a.veiled = veiled;
        a.resolved = resolved;
        a.bleedSuccessful = bleedSuccessful;
        a.poolLost = poolLost;
        a.huntSuccessful = huntSuccessful;
        a.huntGain = huntGain;
        a.retargeted = retargeted;
        a.ended = ended;
        a.endAfterCombat = endAfterCombat;
        a.failed = failed;
        a.fizzled = fizzled;
        a.key = key;
        a.woken = new HashSet<>(woken);
        a.blockCostPaid = blockCostPaid;
        a.wakeOnly = new java.util.HashMap<>(wakeOnly);
        a.passed = passed;
        a.blockDeclared = blockDeclared;
        a.blockFailed = blockFailed;
        a.played = new HashSet<>(played);
        a.disciplines = new HashSet<>(disciplines);
        a.modifierDisciplines = new HashSet<>(modifierDisciplines);
        a.bleedFailed = bleedFailed;
        a.bleedCap = bleedCap;
        a.bleedPayer = bleedPayer;
        a.cardMode = cardMode;
        a.fromAbility = fromAbility;
        a.inherentStealthUsed = inherentStealthUsed;
        a.ownCardsUsed = ownCardsUsed;
        a.bleedPayerCard = bleedPayerCard;
        a.boon = boon;
        a.torporBlock = torporBlock;
        a.actingReady = actingReady;
        a.edgeOrVpAtStart = edgeOrVpAtStart;
        a.noCombat = noCombat;
        a.beforeBlockResolution = beforeBlockResolution;
        a.blockCombat = blockCombat;
        a.lockFailedBlockers = lockFailedBlockers;
        a.failedBlockers = new HashSet<>(failedBlockers);
        a.vpGained = new HashSet<>(vpGained);
        a.poolBurned = new java.util.HashMap<>(poolBurned);
        a.gainReplaced = gainReplaced;
        a.bloodLostTo = new java.util.HashMap<>(bloodLostTo);
        a.combatEnders = new HashSet<>(combatEnders);
        a.convictionNamed = new java.util.ArrayList<>(convictionNamed);
        a.attempted = new HashSet<>(attempted);
        a.stack = stack;
        a.struck = struck;
        a.aims = aims;
        return a;
    }

    /** The action's number in the game: a copy keeps it, so a search can tell when the action it began in is over. */
    public int id() {
        return id;
    }

    public boolean directed() {
        return target >= 0;
    }

    public String kind() {
        return kind;
    }

    public int acting() {
        return acting;
    }

    public int target() {
        return target;
    }

    public int victim() {
        return victim;
    }

    public java.util.List<Played> stack() {
        return stack;
    }

    public java.util.List<Aim> aims() {
        return aims;
    }

    void strike(Played p) {
        java.util.List<Played> l = new java.util.ArrayList<>(struck);
        l.add(p);
        struck = java.util.List.copyOf(l);
    }

    void play(Played p) {
        java.util.List<Played> l = new java.util.ArrayList<>(stack);
        l.add(p);
        stack = java.util.List.copyOf(l);
    }

    /** The Disciplines the card's mode requires, used by the minion playing it (a master card: none). */
    void useDisciplines(int minion, com.github.enerccio.vtes.dsl.ir.Ir.CardProgram program, int mode) {
        if (minion < 0 || program.modes().isEmpty()) {
            return;
        }
        var sel = program.modes().get(Math.min(mode, program.modes().size() - 1)).selector().disciplines();
        if (sel.isEmpty() && program.traits().disciplines().size() == 1) {
            sel = program.traits().disciplines().getFirst();
        }
        for (var d : sel) {
            if (d.discipline().kind() == com.github.enerccio.vtes.cards.Discipline.Kind.DISCIPLINE) { // not [mal]
                disciplines.add(minion + ":" + d.discipline().name());
            }
        }
    }

    /** How many different Disciplines the minion used this action. */
    int disciplinesUsedBy(int minion) {
        int n = 0;
        for (String d : disciplines) {
            if (d.startsWith(minion + ":")) {
                n++;
            }
        }
        return n;
    }

    /** A minion the Methuselah controls is among the action's targets, other than {@code except}. */
    boolean targetsMinionOf(Game g, int seat, int except) {
        return targetsMinionOf(g, seat, except, null);
    }

    /** The same, of that sect only (Communal Haven: Temple: "actions directed against Sabbat vampires you control"). */
    boolean targetsMinionOf(Game g, int seat, int except, String sect) {
        return targetsMinionOf(g, seat, except, sect, null);
    }

    /** The same, of that clan only (Yoruba Shrine: "a ready Assamite you control"). */
    boolean targetsMinionOf(Game g, int seat, int except, String sect, String clan) {
        return targetsMinionOf(g, seat, except, sect, clan, false);
    }

    /** The same, an ally only (Ahrimane Protectorate). */
    boolean targetsMinionOf(Game g, int seat, int except, String sect, String clan, boolean ally) {
        for (Aim x : aims) {
            if (x.card() >= 0 && x.card() != except && g.isMinion(x.card()) && g.controller(x.card()) == seat
                    && (!ally || !g.isVampire(x.card()) && CardRegistry.is(g.program(x.card()), com.github.enerccio.vtes.cards.CardType.ALLY))
                    && (sect == null || g.isVampire(x.card()) && sect.equals(g.sect(x.card())))
                    && (clan == null || g.clans(x.card()).contains(clan))) {
                return true;
            }
        }
        return false;
    }

    void aim(Aim a) {
        if (!aims.contains(a)) {
            java.util.List<Aim> l = new java.util.ArrayList<>(aims);
            l.add(a);
            aims = java.util.List.copyOf(l);
        }
    }
}
