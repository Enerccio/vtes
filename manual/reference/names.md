---
label: Names
order: 69
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Names

The names that the language knows, and what each kind of value is. They are written without quotes: `v.clan == Toreador`, `this.title == prince`,
`e.card_type == Equipment`. A name of two words has a line between them.

## Kinds of value

What stands behind the colon in `amount: int`, and behind `target`, `choose` and `for each`.

| Kind | What it is | Can be chosen |
|---|---|---|
| `int` | a number | yes |
| `bool` | true or false |  |
| `string` | text in quotes |  |
| `card` | a card | yes |
| `minion` | a minion; it fits where a card is asked for | yes |
| `vampire` | a vampire; it fits where a minion is asked for | yes |
| `methuselah` | a player | yes |
| `action` | an action |  |
| `referendum` | a referendum |  |
| `combat` | a combat |  |
| `strike` | a strike |  |
| `damage` | damage |  |
| `clan` | a clan | yes |
| `sect` | a sect | yes |
| `title` | a title | yes |
| `discipline` | a Discipline, as [aus] or [AUS] |  |
| `tag` | a tag, as #gun |  |
| `action_kind` | a kind of action |  |
| `minion_kind` | a kind of minion |  |
| `range` | a range |  |
| `card_type` | a card type |  |
| `zone` | a place for cards, as hand(you) |  |
| `allocation` | points given to players |  |

## Clans and creeds

`Abomination`, `Ahrimane`, `Akunanse`, `Assamite`, `Avenger`, `Baali`, `Banu_Haqim`, `Blood_Brother`, `Brujah`, `Brujah_antitribu`, `Caitiff`, `Daughter_of_Cacophony`, `Defender`, `Follower_of_Set`, `Gangrel`, `Gangrel_antitribu`, `Gargoyle`, `Giovanni`, `Guruhi`, `Harbinger_of_Skulls`, `Hecata`, `Innocent`, `Ishtarri`, `Judge`, `Kiasyd`, `Lasombra`, `Malkavian`, `Malkavian_antitribu`, `Martyr`, `Ministry`, `Nagaraja`, `Nosferatu`, `Nosferatu_antitribu`, `Osebo`, `Pander`, `Ravnos`, `Redeemer`, `Salubri`, `Salubri_antitribu`, `Samedi`, `Toreador`, `Toreador_antitribu`, `Tremere`, `Tremere_antitribu`, `True_Brujah`, `Tzimisce`, `Ventrue`, `Ventrue_antitribu`, `Visionary`

## Sects

`Anarch`, `Camarilla`, `Independent`, `Laibon`, `Sabbat`

## Titles

`archbishop`, `baron`, `bishop`, `cardinal`, `guiding_wisdom`, `imperator`, `inner_circle`, `justicar`, `kholo`, `liaison`, `magaji`, `one_vote`, `primogen`, `prince`, `priscus`, `regent`, `three_votes`, `two_votes`

## Card types

`Action`, `Action_Modifier`, `Ally`, `Combat`, `Conviction`, `Equipment`, `Event`, `Imbued`, `Master`, `Political_Action`, `Power`, `Reaction`, `Retainer`, `Vampire`

## Kinds of action

| Word | Means |
|---|---|
| `bleed` | bleed |
| `hunt` | hunt |
| `political` | a political action |
| `equip` | equip |
| `recruit` | recruiting an ally |
| `employ` | employing a retainer |
| `burn` | an action that burns a card in play, as its text gives it |
| `other` | every action that has no name of its own |
| `leave_torpor` | a vampire in torpor leaves it |
| `rescue` | rescuing a vampire from torpor |
| `diablerise` | diablerie of a vampire in torpor |

## Kinds of minion

For the words that take one: `cannot_be_blocked(this, by: allies)`, `intercept(self, +1, against: vampires)`.

| Word | Means |
|---|---|
| `vampires` | vampires |
| `allies` | allies |
| `titled_vampires` | vampires with a title |
| `untitled` | minions without a title, allies too |
| `infernal` | infernal minions |
| `monsters` | vampires, and allies that are neither mortal nor animal |
| `non_mortal_allies` | allies that are not mortal |
| `non_zombie_allies` | allies that are not zombies |
| `small_monsters` | vampires with capacity 6 or less, and monsters among the allies that cost 3 pool or less |
| `small_noninfernal` | vampires with capacity 5 or less that are not infernal |

## Ranges

| Word | Means |
|---|---|
| `close_range` | close range |
| `long_range` | long range |
