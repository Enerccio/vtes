package com.github.enerccio.vtes.app.cards;

/** What a new card can begin as: a small card of each type that works, to be changed into another one. */
public enum Skeleton {

    ACTION("Action", "A bleed with +1 bleed", """
            type: [ACTION]
            text: \"""(D) Bleed with +1 bleed.\"""
            """, """
            // a bleed of your prey; another action begins with
            // act other undirected { stealth(+1) }
            // and has an effect { ... }
            act bleed directed { bleed(+1) }
            """),
    ACTION_WITH_DISCIPLINE("Action that needs a Discipline", "Blood for a vampire of yours, more at superior", """
            type: [ACTION]
            disciplines: [aus]
            text: \"""+1 stealth action.
            [aus] A ready vampire you control gains 1 blood.
            [AUS] As above, but the vampire gains 2 blood.\"""
            """, """
            // one mode for each level of the Discipline: [aus] is the basic one, [AUS] superior
            mode [aus] {
              act other undirected { stealth(+1) }
              target v: vampire where v.ready and v.controller == you
              effect { gain_blood(v, 1) }
            }
            mode [AUS] {
              act other undirected { stealth(+1) }
              target v: vampire where v.ready and v.controller == you
              effect { gain_blood(v, 2) }
            }
            """),
    ACTION_MODIFIER("Action modifier", "Stealth, more at superior", """
            type: [ACTION MODIFIER]
            disciplines: [obf]
            text: \"""[obf] +1 stealth.
            [OBF] +2 stealth.\"""
            """, """
            mode [obf] { effect { stealth(+1) } }
            mode [OBF] { effect { stealth(+2) } }
            """),
    REACTION("Reaction", "Intercept, more at superior", """
            type: [REACTION]
            disciplines: [aus]
            text: \"""[aus] +1 intercept.
            [AUS] +2 intercept.\"""
            """, """
            when during_action
            mode [aus] { effect { intercept(+1) } }
            mode [AUS] { effect { intercept(+2) } }
            """),
    COMBAT("Combat card: a strike", "A ranged strike, more damage at superior", """
            type: [COMBAT]
            disciplines: [tha]
            text: \"""[tha] Strike: 1R damage.
            [THA] Strike: 2R damage.\"""
            """, """
            mode [tha] { strike { range ranged effect { damage(opponent, 1) } } }
            mode [THA] { strike { range ranged effect { damage(opponent, 2) } } }
            """),
    COMBAT_MANEUVER("Combat card: a maneuver", "A maneuver, or a press", """
            type: [COMBAT]
            text: \"""Maneuver. Alternatively, press.\"""
            """, """
            // two ways to play it, told apart by their names
            mode "maneuver" {
              when maneuver
              effect { maneuver() }
            }
            mode "press" {
              when press
              effect { press() }
            }
            """),
    MASTER("Master", "Gain pool", """
            type: [MASTER]
            text: \"""Gain 2 pool.\"""
            """, """
            effect { gain_pool(you, 2) }
            """),
    LOCATION("Master: a location", "Blood for a vampire in each of your unlock phases", """
            type: [MASTER]
            pool_cost: 1
            text: \"""Unique location.
            During your unlock phase, a ready vampire you control can gain 1 blood.\"""
            """, """
            tags unique, location
            ability "blood" {
              when unlock_phase(you)
              target v: vampire where v.ready and v.controller == you
              limit 1 per turn
              effect { gain_blood(v, 1) }
            }
            """),
    EQUIPMENT("Equipment", "A gun", """
            type: [EQUIPMENT]
            pool_cost: 1
            text: \"""Weapon: gun.
            Strike: 1R damage, with 1 optional maneuver each combat.\"""
            """, """
            tags weapon, gun
            strike "1R damage" {
              range ranged
              effect { damage(opponent, 1) }
              ability "optional maneuver" {
                when maneuver
                limit 1 per combat
                effect { maneuver() }
              }
            }
            """),
    RETAINER("Retainer", "An animal that gives intercept", """
            type: [RETAINER]
            blood_cost: 1
            text: \"""Animal with 1 life.
            The employer gets +1 intercept.\"""
            """, """
            static { intercept(bearer, +1) }
            """),
    ALLY("Ally", "A mortal that can shoot", """
            type: [ALLY]
            pool_cost: 2
            life: 2
            strength: 1
            bleed: 1
            text: \"""Mortal with 2 life. 1 strength, 1 bleed.
            Strike: 1R damage.\"""
            """, """
            strike "1R damage" {
              range ranged
              effect { damage(opponent, 1) }
            }
            """),
    POLITICAL_ACTION("Political action", "Pool burned by those you choose", """
            type: [POLITICAL ACTION]
            text: \"""Allocate 3 points among two or more Methuselahs. Successful referendum means each Methuselah burns 1 pool for each point allocated.\"""
            """, """
            // the terms are chosen before the vote, "passes" is what happens when it passes
            terms { let points = allocate(3, min_recipients: 2) }
            passes {
              for each m: methuselah { burn_pool(m, points.of(m)) }
            }
            """),
    VAMPIRE("Vampire", "With stealth to buy and a stronger bleed", """
            type: [VAMPIRE]
            clan: Caitiff
            capacity: 5
            disciplines: [aus] [OBF]
            sect: Camarilla
            group: ANY
            text: \"""Camarilla: This vampire can burn 1 blood to get +1 stealth, once each action. +1 bleed.\"""
            """, """
            static { bleed(self, +1) }
            ability "stealth" {
              when during_action if action.acting == self
              limit 1 per action
              cost { burn_blood(self, 1) }
              effect { stealth(self, +1) }
            }
            """),
    BLANK("An empty library card", "Only what every script needs", """
            type: [MASTER]
            text: \"""\"""
            """, ""),
    BLANK_VAMPIRE("An empty vampire", "Only what every script needs", """
            type: [VAMPIRE]
            clan: Caitiff
            capacity: 1
            disciplines: none
            sect: Camarilla
            group: ANY
            text: \"""Camarilla.\"""
            """, "");

    private final String title;
    private final String about;
    private final String traits;
    private final String rules;

    Skeleton(String title, String about, String traits, String rules) {
        this.title = title;
        this.about = about;
        this.traits = traits;
        this.rules = rules;
    }

    /** For people: what kind of card it is. */
    public String title() {
        return title;
    }

    /** For people: what the card does as it is. */
    public String about() {
        return about;
    }

    public boolean crypt() {
        return this == VAMPIRE || this == BLANK_VAMPIRE;
    }

    /** It does nothing yet. */
    public boolean blank() {
        return rules.isEmpty();
    }

    String script(int number, String name) {
        // the lines of a text stand at the margin, as what is before them would be part of it
        StringBuilder t = new StringBuilder();
        boolean text = false;
        for (String line : traits.lines().toList()) {
            t.append(text ? "" : "    ").append(line).append('\n');
            text |= line.startsWith("text:");
        }
        return "card " + number + " " + ScriptText.quoted(name) + " {\n  traits {\n" + t + "  }\n" + rules.indent(rules.isEmpty() ? 0 : 2) + "}\n";
    }
}
