---
label: Event
order: 50
---

# Event

An event is played in your discard phase and stays in play. It works for all, so look at whom it speaks of: `you` is only its controller.

```kotlin
card 1000000 "Thin Ice" {
  traits {
    type: [EVENT]
    text: """Gehenna. Do not replace as long as this card is in play.
During each Methuselah's discard phase, that Methuselah burns 1 pool for each vampire in torpor they control."""
  }
  tags gehenna
  replace until leaves_play
  on discard_phase(any: true) {
    burn_pool(turn_player, turn_player.torpor_vampires)
  }
}
```

- `any: true` in the brackets of a phase means everybody's. `turn_player` is the one whose phase it is.
- Its first word is a tag: `gehenna`, `inconnu`, `government`, `transient` and so on.
- `replace until leaves_play` is "Do not replace as long as this card is in play".
