---
label: Of points given to players
order: 92
---

<!-- Made by ManualReference (vtes-app, tests): change the Catalog or that class, not this page. -->

# Of points given to players

Points that a player gave to others with `allocate`.

## of

Points allocated to the Methuselah.

```kotlin
points.of(player: methuselah) -> a number
```

- `player`: a player

As in [Conservative Agitation](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100414-conservative-agitation.vtes) and [Finding the Path](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/100732-finding-the-path.vtes):

```kotlin
terms { let points = allocate(methuselah_count(), min_recipients: 2) }
passes {
  for each m: methuselah { burn_pool(m, points.of(m)) }
}
```

## of_card

Points allocated to a location or equipment (allocate(..., `locations_equipment`: true): Revolutionary Council).

```kotlin
points.of_card(card: card) -> a number
```

- `card`: a card

As in [Dmitra Ilyanova](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/crypt/200349-dmitra-ilyanova.vtes) and [Public Vilification](https://github.com/Enerccio/vtes/blob/master/vtes-scripts/src/main/resources/cards/library/101514-public-vilification.vtes):

```kotlin
ability "distribute" {
  act political undirected
  requires this == self
  terms { let points = allocate(4, vampires: true) }
  passes { for each v: vampire where v.ready { add_blood(v, points.of_card(v)) } }
}
```
