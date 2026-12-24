---
label: Of damage
order: 94
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Of damage

Damage that is about to be inflicted, while it can be prevented: `damage`.

## aggravated

How much of the damage is aggravated.

```kotlin
damage.aggravated -> a number
```

As in [O Encourado](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201810-o-encourado.vtes) and [Merrill Molitor](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200979-merrill-molitor.vtes):

```kotlin
ability "prevent" {
  when damage_prevention if damage.target == self and damage.aggravated >= 1
  limit 1 per round
  effect { prevent(damage, 1) }
}
```

## amount

How much damage it is.

```kotlin
damage.amount -> a number
```

As in [Resilience](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101608-resilience.vtes) and [King of the Mountain](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101057-king-of-the-mountain.vtes):

```kotlin
when damage_prevention if damage.target == this
mode [for] { effect { prevent(damage, 1) } }
mode [FOR] {
  effect {
    if damage.amount - damage.aggravated >= 3 { prevent(damage, 3) } else { prevent(damage, damage.amount - damage.aggravated) }
  }
}
```

## from_strike

Provenance: inflicted as a strike.

```kotlin
damage.from_strike -> true or false
```

As in [Glancing Blow](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100834-glancing-blow.vtes) and [Lodin (Olaf Holte)](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200848-lodin-olaf-holte.vtes):

```kotlin
replace until unlock_phase(you)
when damage_prevention if damage.target == this and damage.from_strike
effect { prevent(damage, 1) }
```

## initial

Inflicted by the round's initial strike, not an additional one (Superior Mettle \[FOR\]).

```kotlin
damage.initial -> true or false
```

As in [Superior Mettle](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101905-superior-mettle.vtes):

```kotlin
when damage_prevention if damage.target == this and damage.initial
```

## target

The minion that takes the damage.

```kotlin
damage.target -> a minion
```

As in [Omaya](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/201079-omaya.vtes) and [Flak Jacket](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100739-flak-jacket.vtes):

```kotlin
ability "prevent" {
  when damage_prevention if damage.target == self
  limit 1 per combat
  effect { prevent(damage, 1) }
}
```

## weapon_has

The strike was made with a weapon carrying the tag.

```kotlin
damage.weapon_has(tag: tag) -> true or false
```

- `tag`: a tag, as #gun

As in [Armor of Vitality](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100089-armor-of-vitality.vtes) and [Bundi](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100267-bundi.vtes):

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
