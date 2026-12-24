---
label: Of a strike
order: 95
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Of a strike

A strike that was chosen: `combat.strike_of(this)`.

## declared_aggravated

The strike as declared inflicts aggravated damage (before any change).

```kotlin
strike.declared_aggravated -> true or false
```

As in [Rötschreck](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101654-rotschreck.vtes):

```kotlin
and combat.strike_of(combat.opponent_of(v)).declared_aggravated
```

## dodge

The strike declared is a dodge (Creep Show).

```kotlin
strike.dodge -> true or false
```

As in [Creep Show](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100442-creep-show.vtes):

```kotlin
tags archetype, trifle
holding_limit 1 tag archetype
target v: vampire where v.controller == you and v.sect == Sabbat
effect { put_on(self, v) }
on round_ends if combat.involves(bearer) and (combat.strike_of(combat.opponent_of(bearer)).dodge or combat.strike_of(combat.opponent_of(bearer)).ends_combat) and self.counters_of("creep") == 0 {
  add_counters(self, 1, kind: "creep")
  gain_blood(bearer, 1)
}
on turn_ends if self.counters_of("creep") >= 1 { remove_counters(self, self.counters_of("creep"), kind: "creep") }
```

## effective_at_range

The strike's damage is effective at the current range.

```kotlin
strike.effective_at_range -> true or false
```

As in [Rötschreck](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101654-rotschreck.vtes):

```kotlin
and combat.strike_of(combat.opponent_of(v)).effective_at_range
```

## ends_combat

The strike declared is a combat-ends strike (Creep Show).

```kotlin
strike.ends_combat -> true or false
```

As in [Creep Show](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100442-creep-show.vtes) and [Gianna di Canneto](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100823-gianna-di-canneto.vtes):

```kotlin
tags archetype, trifle
holding_limit 1 tag archetype
target v: vampire where v.controller == you and v.sect == Sabbat
effect { put_on(self, v) }
on round_ends if combat.involves(bearer) and (combat.strike_of(combat.opponent_of(bearer)).dodge or combat.strike_of(combat.opponent_of(bearer)).ends_combat) and self.counters_of("creep") == 0 {
  add_counters(self, 1, kind: "creep")
  gain_blood(bearer, 1)
}
on turn_ends if self.counters_of("creep") >= 1 { remove_counters(self, self.counters_of("creep"), kind: "creep") }
```

## hand

A hand strike (Rulebook p. 30), the default strike or a card's: Violet Tremain's "with a hand strike".

```kotlin
strike.hand -> true or false
```

As in [Twisting the Knife](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102051-twisting-the-knife.vtes) and [Blood Shield](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100209-blood-shield.vtes):

```kotlin
when strike_damage if combat.inflicting(this) >= 3 and (combat.strike_of(this).hand or combat.strike_of(this).melee)
limit 1 per round per minion
mode [pot] { effect { damage(opponent, 1) } }
mode [POT] {
  effect {
    damage(opponent, 1)
    grant_optional_press(this, 1)
  }
}
```

## melee

The strike is made with a melee weapon (Twisting the Knife).

```kotlin
strike.melee -> true or false
```

As in [Twisting the Knife](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/102051-twisting-the-knife.vtes) and [King of the Mountain](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101057-king-of-the-mountain.vtes):

```kotlin
when strike_damage if combat.inflicting(this) >= 3 and (combat.strike_of(this).hand or combat.strike_of(this).melee)
limit 1 per round per minion
mode [pot] { effect { damage(opponent, 1) } }
mode [POT] {
  effect {
    damage(opponent, 1)
    grant_optional_press(this, 1)
  }
}
```

## ranged

The strike declared is a ranged strike (Abyssal Hunter).

```kotlin
strike.ranged -> true or false
```

As in [Abyssal Hunter](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100014-abyssal-hunter.vtes) and [Drink the Blood of Ahriman](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100589-drink-the-blood-of-ahriman.vtes):

```kotlin
tags demon
ability "damage" {
  act other directed at m: methuselah where m != you
  requires this == self
  target t: minion where t.in_play and t.ready and t.controller == m
  effect { damage(t, 1) }
}
on unlock_phase(you) { choose v: vampire where v.ready and v.controller == you { damage(v, 1) } }
on damage_dealt if minion == self and aggravated and combat.strike_of(combat.opponent_of(self)).ranged { burn(self) }
```

## requires_discipline

The strike declared comes from a card requiring the Discipline (Valerius Maior: "a strike that requires Thaumaturgy").

```kotlin
strike.requires_discipline(discipline: discipline) -> true or false
```

- `discipline`: a Discipline, as \[aus\] or \[AUS\]

As in [Valerius Maior, Hell's Fool](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201421-valerius-maior-hell-s-fool.vtes) and [Gualtiero Ghiberti](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200542-gualtiero-ghiberti.vtes):

```kotlin
tags infernal, red_list, limited
static during combat if combat.involves(self) and combat.strike_of(self).requires_discipline([tha]) {
  optional_additional_strike(self, 1, limited: true, discipline: [tha])
}
```

## weapon

The weapon the strike is made with (none for a hand strike or a strike card): ammo is usable only on a gun's strike (`combat.strike_of(this).weapon.has_tag(#gun)`).

```kotlin
strike.weapon -> a card
```

As in [Armor of Vitality](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100089-armor-of-vitality.vtes) and [Scattershot](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101689-scattershot.vtes):

```kotlin
when damage_prevention if damage.target == this
mode [for] {
  effect { prevent(damage, 3) }
}
mode [FOR] {
  effect {
    if damage.from_strike and damage.weapon_has(#melee) { burn(combat.strike_of(opponent).weapon) }
    prevent(damage, 3)
  }
}
```
