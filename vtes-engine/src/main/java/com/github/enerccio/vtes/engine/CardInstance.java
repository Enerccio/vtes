package com.github.enerccio.vtes.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * One physical card in a game. The owner is fixed at deck load; the controller is derived on read
 * ({@link Game#controller}). A card keeps its identity when it changes zone (ENGINE-CONV-007), but per-turn records
 * such as {@link #bledTurn} belong to the minion in play and are reset when it enters play anew.
 */
public final class CardInstance {

    final int iid;
    final int cardId;
    final int owner;
    Zone zone;
    /** Whose area the zone is in; for {@link Zone#ON_CARD}, the host's controller is used instead. */
    int zoneSeat;
    int host = -1;
    boolean locked;
    /** Blood on a vampire, life on an ally, other counters on other cards. */
    int counters;
    /** The turn number this minion last took a bleed action, -1 for never (one bleed each turn, Rulebook p. 20). */
    int bledTurn = -1;
    /** The turn its bleed was the one a basic must_bleed forced (Elen Kamjian). */
    int forcedBledTurn = -1;
    /** The turn it last took a political action: one each turn (Rulebook p. 22). */
    int politicalTurn = -1;
    /** The actions taken this turn ({@link ActionState#key}), and the turn they belong to (Rulebook p. 24). */
    List<String> actedKeys = List.of();
    int actedTurn = -1;
    ArrayList<Integer> attached = new ArrayList<>();
    /** Cards stored face down and out of play on this card ({@code store}: Shilmulo Tarot, group G00028). */
    ArrayList<Integer> stored = new ArrayList<>();
    /** Counters of a kind of their own ({@code add_counters(..., kind:)}: Week of Nightmares' nightmare counters). */
    java.util.TreeMap<String, Integer> kinds = new java.util.TreeMap<>();
    /** A card that became a mortal ally ({@code become_ally}: Jake Washington), while in play. */
    MintedAlly mintedAlly;
    /** A card in play as a nameless, textless ally (Absimiliard's Army): its own text doesn't apply. */
    boolean placeholder;
    /** Burned to the ash heap while it was a placeholder (Khazar's Diary's wraith). */
    boolean wasPlaceholder;
    /** Removed from the game whenever it would leave play (Absimiliard's Army's ghoul). */
    boolean removedOnLeaving;
    /** Holds the Independent title of Liaison (Rise of the Nephtali). */
    boolean liaison;
    /** The region a minion stored on a card left (Descent into Darkness), to return to. */
    Zone storedFrom;
    /** The mode it was played in, and its play's bindings (targets): its statics read them (Toreador Grand Ball). */
    int mode;
    java.util.Map<String, Object> bindings = java.util.Map.of();
    /** In a hand, face up for everyone (a card drawn from the prey's library through Agaitas). */
    boolean faceUp;
    /** Played from a card's store (The Erciyes Fragments): not replaced, and removed from the game when burned. */
    boolean fromStore;
    /** Played from an ash heap through Reality Mirror: not replaced, back to the ash heap after. */
    boolean mirrored;
    /** A card stored on a minion that minion may play as if from hand (Echo of Harmonies [MEL]); -1 for none. */
    int playableBy = -1;
    /** Played at no cost by the minion it is stored on (Mikael Birkholm's aim from the library, LSJ 20100511). */
    boolean freePlay;
    /** Playable by any vampire of this Methuselah as if from hand, with this Discipline level (Persistent Echo). */
    int storedForSeat = -1;
    com.github.enerccio.vtes.cards.DisciplineLevel storedAsIf;
    /** Played from this Inscription (its iid): the Inscription burns once the card is through (-1: none). */
    int inscribedBy = -1;
    /** An Inscription: the card stored on it now being used (-1: none). */
    int inscriptionUsed = -1;
    /** Played from Shadow Court Satyr's store: the card goes back onto him instead of the ash heap (-1: none). */
    int keepOn = -1;
    /** The last combat (its id) in which the stored card of this card was used (Shadow Court Satyr: once each combat). */
    int storeUsedCombat = -1;
    /** The combat in which this ally last played a card as a vampire (Ghouled: "once each combat"). */
    int asVampireCombat = -1;
    /** The turn it last played a card as a vampire (Ananasi Vampirephile: once each turn). */
    int asVampireTurn = -1;
    /** Stealth for its next action this turn (Tangle Atropos' Hand [TEM]): the amount, the turn, made after that action, on that action. */
    int nextStealth;
    int nextStealthTurn = -1;
    int nextStealthAfter = -1;
    int nextStealthOn = -1;
    /** The turn an ally was recruited: it cannot act that turn (Rulebook p. 22). */
    int recruitedTurn = -1;
    /** The minion whose recruit action put this ally in play (Hexaped), -1 if none. */
    int recruitedBy = -1;
    /** The X of its cost as it was recruited, -1 when it was not, or costs no X (Khobar Towers, ANK 20170716). */
    int costX = -1;
    /** The turn number of the last unlock phase in which a conviction card was played on this imbued. */
    int convictionTurn = -1;
    /** A sect set by an effect (Anarch Convert), null for the printed one. */
    String sect;
    /** The Sabbat path the vampire took (1 blood in the influence phase), or null: then its printed one, if any. */
    String path;
    /** The turn number this vampire last hunted in its controller's minion phase (Thirst). */
    int huntedTurn = -1;
    /** The turn of the minion's last successful action, of its last successful hunt (Loner, Songs of the Distant Vitae). */
    int successTurn = -1;
    int huntSuccessTurn = -1;
    /** Actions the minion announced in actionsTurn (Loner). */
    int actionsTurn = -1;
    int actionsCount;
    /** The turn it was moved from the uncontrolled region to the ready region by influence, -1 if never (Legendary Vampire). */
    int influencedTurn = -1;
    /** The turn it last entered the ready region from outside play, and whether it was contested since (Toy Chest Test). */
    int enteredTurn = -1;
    /** The card last entered play from an uncontrolled region (Jack Drake, Twilight Camp). */
    boolean fromUncontrolled;
    boolean wasContested;
    /**
     * Counts the times the card came out of an ash heap, a hand, a library, a crypt or the cards removed from the game: a
     * new card for what referred to it before (ENGINE-CONV-007; The Eternal Mask, LSJ 20040726).
     */
    int incarnation;
    /** The incarnation of the marked card when it was marked. */
    int markedIncarnation;
    /** Freed from its slave status (Virstania). */
    boolean freed;
    /** The turn this minion last took a recruit ally action (Marlena). */
    int recruitTurn = -1;
    int recruitSuccessTurn = -1;
    int recruitSuccesses;
    /** The turn this card was discarded as a discard phase action (Rachel Brandywine). */
    int discardedTurn = -1;
    /** The minion the card was last on (Eye of Hazimel's "if this equipment is burned"), -1 if never. */
    int lastHost = -1;
    /** The other version of this advanced or base vampire merged with it (Rulebook p. 36), stored on it; -1 if none. */
    int merged = -1;
    /** A Methuselah this card in play is linked to (Life Boon's "that Methuselah"), -1 for none. */
    int linked = -1;
    /** +1 level of a Discipline until its controller's master phase count reaches {@code until} (Camarilla Vitae Slave). */
    record Raised(com.github.enerccio.vtes.cards.Discipline discipline, int until, boolean byUnlocks) {
        Raised(com.github.enerccio.vtes.cards.Discipline discipline, int until) {
            this(discipline, until, false);
        }
    }

    java.util.List<Raised> raised = java.util.List.of();
    /** The turn number this vampire last committed diablerie; and whether it did since the last Gehenna event. */
    int diablerieTurn = -1;
    /** The vampires this minion has burned, as {former controller, turn, Red List 1 or 0} (Rubicon). */
    java.util.List<int[]> burnedVampires = java.util.List.of();
    /** The clans of the vampires this one diablerised, as "turn|clan" (Community Justice). */
    List<String> diablerizedClans = List.of();
    /** The turn this minion last bled each Methuselah successfully, by seat (The Treatment). */
    java.util.Map<Integer, Integer> bledTurns = java.util.Map.of();
    /** The biggest successful bleed amount, keyed "seat:turn" (Retribution: "for more than 1 pool"). */
    java.util.Map<String, Integer> bledAmounts = java.util.Map.of();
    /** The turn this card was last burned from play, -1 if never (Compel the Spirit). */
    int burnedTurn = -1;
    /** It was Red List as it burned (Rulebook p. 41: trophies for the vampire that burned it). */
    boolean burnedRedList;
    /** The turn it last took the action to enter combat with a marked Red List minion (once each turn, p. 41). */
    int redHuntTurn = -1;
    /** The tags of the cards that were on it as it was last burned (Husamettin: "a vampire with a contract on them"). */
    java.util.Set<String> burnedWithTags = java.util.Set.of();
    /** It does not contest any card in play while it stays in play (Horrid Reality's weapon). */
    boolean noContest;
    boolean diablerieSinceGehenna;
    /**
     * A library card that became a vampire (Childe of the Revolution, group G00054): its base traits, set once by the
     * effect (ENGINE-CONV-013); null for any other card, and again once it leaves play (in the ash heap it is not a
     * vampire, LSJ 20020115).
     */
    Minted minted;
    /**
     * A vampire's capacity as it was burned, the cards on it still in place (ENGINE-CONV-017: Soul Gem of Etrius
     * compares with it); -1 for none. Cleared once the card is in play again.
     */
    int lastCapacity = -1;
    /**
     * Under temporary control "until the end of your turn" (Puppet Master [DOM]): the seat it goes back to as the turn
     * ends; -1 if none.
     */
    int controlReturnsTo = -1;
    /** When temporary control ends: END_OF_TURN, the taker's NEXT_UNLOCK (Malkavian Dementia), or the END_OF_NEXT_ACTION
     *  (Spirit Marionette [OBE]). */
    int controlUntil;
    static final int END_OF_TURN = 0, NEXT_UNLOCK = 1, END_OF_NEXT_ACTION = 2, END_OF_NEXT_TURN = 3,
            UNLOCK_OF = 4, END_OF_MINION_PHASE = 5;
    /** For END_OF_NEXT_ACTION: the id the next action will have at least (ActionState.id). */
    int controlActionFrom;
    /** "That minion must bleed your prey unless they must hunt" (Spirit Marionette [OBE]): while under that control. */
    boolean mustBleedPrey;
    /** The minion the card refers to (The Rack's chosen vampire), -1 if none. */
    int marked = -1;
    /** The Methuselah the card refers to (Major Boon's "that Methuselah"), -1 if none. */
    int markedSeat = -1;
    /** Treated as a mortal ally for the action with this id (The Grandest Trick, ENGINE-CONV-010); -1 when not. */
    int asAllyAction = -1;
    /** The Methuselahs an action was directed at, marked by the card (mark_targets: Marked Path). */
    List<Integer> markedSeats = List.of();
    /** The minion that last played the card, -1 if none (read by "played.played_by" after its "as played" window). */
    int playedBy = -1;
    /** The Methuselah who last played the card, -1 if none (Shadow of Taint: "a card played by another Methuselah"). */
    int playedSeat = -1;
    /**
     * The primitives its statics can give ({@link Statics}), null while not read; what it was merged with and whether it was a
     * placeholder then, which change its program.
     */
    java.util.Set<String> gives;
    int givesMerged;
    boolean givesPlaceholder;
    /** The pool burned for the scarce penalty as the vampire was influenced (The Path of Tears). */
    int scarcePaid;
    /** The clan and sect imprinted on the card as it was played (Derange, LSJ 20070707); null if none. */
    String imprintClan;
    /** A clan chosen and named on the card, not given to its bearer (Trophy: Clan Respect). */
    String chosenClan;
    /** The Discipline chosen for the card (Infernal Pact), an enum name. */
    String chosenDiscipline;
    /** Every Discipline chosen for the card, in order (Call the Great Beast's three). */
    List<String> chosenDisciplines = List.of();
    /** Disciplines copied onto the card, by name, 1 basic or 2 superior (Dual Form [PRO]). */
    java.util.Map<String, Integer> copiedDisciplines = java.util.Map.of();
    /** A Blood Brother circle chosen by an effect (New Blood), over the printed one. */
    String circle;
    /** A city set by an effect (Blood Siege: the archbishop's city, the prince's it was taken from). */
    String city;
    String imprintSect;
    /**
     * The vampire has lost its printed title: it gained a title from a card, or yielded the printed one (Rulebook
     * pp. 18, 39). Cleared once the card is a new minion again.
     */
    boolean printedTitleLost;
    /**
     * The Methuselah who makes the choices of the card's "after it enters play" trigger, when not its controller: the
     * acting vampire's controller for an ally or retainer Set's Call steals (LSJ 20030701-2); -1 otherwise.
     */
    int entryChooser = -1;
    /**
     * The unique title (its key, see {@code Game.uniqueKey}) the vampire won a contest for by the others yielding: it is
     * still treated as having no title until its controller's next unlock phase (Rulebook p. 18); null if none.
     */
    String titleWaits;
    /** A contested card: where it was in play (READY, TORPOR, IN_PLAY or ON_CARD), and its host for ON_CARD. */
    Zone contestFrom;
    int contestHost = -1;
    /** The location this card contests as if it were the same card (Political Seizure), or -1. */
    int seizes = -1;

    /** The traits a card that became a vampire has instead of its printed ones. */
    /**
     * The traits of a card that became a vampire. discipline: a Master: Discipline card standing for a vampire (Shock
     * Troops, G00113), with the basic level of its Discipline and none of the card's own text.
     */
    record Minted(int capacity, String clan, boolean unique, com.github.enerccio.vtes.cards.DisciplineLevel discipline) {
        Minted(int capacity, String clan, boolean unique) {
            this(capacity, clan, unique, null);
        }
    }

    record MintedAlly(int strength, int bleed, boolean unique) {
    }

    CardInstance(int iid, int cardId, int owner, Zone zone, int zoneSeat) {
        this.iid = iid;
        this.cardId = cardId;
        this.owner = owner;
        this.zone = zone;
        this.zoneSeat = zoneSeat;
    }

    CardInstance copy() {
        CardInstance c = new CardInstance(iid, cardId, owner, zone, zoneSeat);
        c.host = host;
        c.locked = locked;
        c.counters = counters;
        c.convictionTurn = convictionTurn;
        c.bledTurn = bledTurn;
        c.forcedBledTurn = forcedBledTurn;
        c.politicalTurn = politicalTurn;
        c.actedKeys = actedKeys;
        c.actedTurn = actedTurn;
        c.attached = new ArrayList<>(attached);
        c.stored = new ArrayList<>(stored);
        c.kinds = new java.util.TreeMap<>(kinds);
        c.mintedAlly = mintedAlly;
        c.placeholder = placeholder;
        c.wasPlaceholder = wasPlaceholder;
        c.removedOnLeaving = removedOnLeaving;
        c.liaison = liaison;
        c.storedFrom = storedFrom;
        c.mode = mode;
        c.bindings = bindings;
        c.faceUp = faceUp;
        c.fromStore = fromStore;
        c.mirrored = mirrored;
        c.playableBy = playableBy;
        c.freePlay = freePlay;
        c.storedForSeat = storedForSeat;
        c.storedAsIf = storedAsIf;
        c.inscribedBy = inscribedBy;
        c.inscriptionUsed = inscriptionUsed;
        c.keepOn = keepOn;
        c.storeUsedCombat = storeUsedCombat;
        c.asVampireCombat = asVampireCombat;
        c.asVampireTurn = asVampireTurn;
        c.nextStealth = nextStealth;
        c.nextStealthTurn = nextStealthTurn;
        c.nextStealthAfter = nextStealthAfter;
        c.nextStealthOn = nextStealthOn;
        c.recruitedTurn = recruitedTurn;
        c.recruitedBy = recruitedBy;
        c.costX = costX;
        c.sect = sect;
        c.path = path;
        c.huntedTurn = huntedTurn;
        c.successTurn = successTurn;
        c.huntSuccessTurn = huntSuccessTurn;
        c.actionsTurn = actionsTurn;
        c.actionsCount = actionsCount;
        c.influencedTurn = influencedTurn;
        c.enteredTurn = enteredTurn;
        c.fromUncontrolled = fromUncontrolled;
        c.incarnation = incarnation;
        c.markedIncarnation = markedIncarnation;
        c.freed = freed;
        c.recruitTurn = recruitTurn;
        c.recruitSuccessTurn = recruitSuccessTurn;
        c.recruitSuccesses = recruitSuccesses;
        c.discardedTurn = discardedTurn;
        c.lastHost = lastHost;
        c.merged = merged;
        c.wasContested = wasContested;
        c.linked = linked;
        c.raised = raised;
        c.diablerieTurn = diablerieTurn;
        c.burnedVampires = burnedVampires;
        c.diablerizedClans = diablerizedClans;
        c.bledTurns = bledTurns;
        c.bledAmounts = bledAmounts;
        c.burnedTurn = burnedTurn;
        c.burnedRedList = burnedRedList;
        c.redHuntTurn = redHuntTurn;
        c.burnedWithTags = burnedWithTags;
        c.noContest = noContest;
        c.diablerieSinceGehenna = diablerieSinceGehenna;
        c.minted = minted;
        c.lastCapacity = lastCapacity;
        c.controlReturnsTo = controlReturnsTo;
        c.controlUntil = controlUntil;
        c.controlActionFrom = controlActionFrom;
        c.mustBleedPrey = mustBleedPrey;
        c.marked = marked;
        c.markedSeat = markedSeat;
        c.asAllyAction = asAllyAction;
        c.markedSeats = markedSeats;
        c.playedBy = playedBy;
        c.gives = gives;
        c.givesMerged = givesMerged;
        c.givesPlaceholder = givesPlaceholder;
        c.playedSeat = playedSeat;
        c.scarcePaid = scarcePaid;
        c.imprintClan = imprintClan;
        c.chosenClan = chosenClan;
        c.chosenDiscipline = chosenDiscipline;
        c.chosenDisciplines = chosenDisciplines;
        c.copiedDisciplines = copiedDisciplines;
        c.circle = circle;
        c.city = city;
        c.imprintSect = imprintSect;
        c.printedTitleLost = printedTitleLost;
        c.entryChooser = entryChooser;
        c.titleWaits = titleWaits;
        c.contestFrom = contestFrom;
        c.contestHost = contestHost;
        c.seizes = seizes;
        return c;
    }

    public int iid() {
        return iid;
    }

    public int cardId() {
        return cardId;
    }

    public int owner() {
        return owner;
    }

    public Zone zone() {
        return zone;
    }

    public boolean locked() {
        return locked;
    }

    /** The Methuselah who last played the card, -1 when nobody did. */
    public int playedSeat() {
        return playedSeat;
    }

    public int counters() {
        return counters;
    }

    public int host() {
        return host;
    }

    public boolean faceUp() {
        return faceUp;
    }

    public List<Integer> attached() {
        return List.copyOf(attached);
    }
}
