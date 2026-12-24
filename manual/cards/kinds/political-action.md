---
label: Political action
order: 55
---

# Political action

`passes` is what happens when the referendum passes. `terms` is what is chosen before the votes. The game calls the referendum and counts the votes, and gives the action its +1 stealth.

```kotlin
card 1000000 "Shared Burden" {
  traits {
    type: [POLITICAL ACTION]
    text: """Successful referendum means each Methuselah burns 1 pool."""
  }
  passes {
    for each p: methuselah { burn_pool(p, 1) }
  }
}
```

## With terms

```kotlin
card 1000000 "Marked for Taxes" {
  traits {
    type: [POLITICAL ACTION]
    text: """Requires a titled vampire.
Choose a Methuselah. Successful referendum means that Methuselah burns 1 pool for each titled vampire in play, up to 3."""
  }
  requires this.titled
  terms {
    choose p: methuselah
  }
  passes {
    if count_vampires(titled: true) >= 3 { burn_pool(p, 3) } else { burn_pool(p, count_vampires(titled: true)) }
  }
}
```

"Allocate 3 points among two or more Methuselahs" is `allocate`, and each one's share is `points.of(p)`:

```kotlin
card 1000000 "Uneven Shares" {
  traits {
    type: [POLITICAL ACTION]
    text: """Allocate 3 points among two or more Methuselahs. Successful referendum means each Methuselah burns 1 pool for each point allocated."""
  }
  terms { let points = allocate(3, min_recipients: 2) }
  passes {
    for each p: methuselah { burn_pool(p, points.of(p)) }
  }
}
```

A name from `terms` can be used in `passes`.

## A title

```kotlin
card 1000000 "Praxis Seizure: Brno" {
  traits {
    type: [POLITICAL ACTION]
    text: """Requires a ready Camarilla vampire. Title.
If this referendum is successful, put this card on the acting vampire to represent the unique Camarilla title of Prince of Brno."""
  }
  tags title
  requires this.sect == Camarilla
  passes { put_on(self, this) }
  static { title(bearer, prince, city: "Brno") }
}
```
