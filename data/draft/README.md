# Draft effects

`draft-effects.tsv`: the effects printed for limited play ("draft text") on library cards of Third Edition (`3E`), Sword of Caine (`SoC`), Lords of the Night (`LotN`), Twilight Rebellion (`TR`),
Keepers of Tradition (`KoT`), Ebony Kingdom (`EK`) and Heirs to the Blood (`HttB`). The VEKN CSVs don't have them. They were collected by hand in a Google Sheet, which the owner of this
repository gave for it (December 2026).

- `id`, `name`: the card, as `vteslib.csv` has it. Six names of the sheet were spelled differently: Command the Beast (Command of the Beast), Mantle of Bestial Majesty (Mantle of the Bestial
  Majesty), Khazar's Diary (Khazar's Diary (Endless Night)), Therbolt Realty (Therbold Realty), Trophy: No Question (Trophy: No Questions), An Anarch Manifesto (Anarch Manifesto, An).
- `text`: as the sheet has it, slips included (`interpect`); `\n` is a line break. Its `[vis]`, which
  is Vicissitude there, is `[vic]` as everywhere here (`[vis]` is Visceratika).
- `kind`: `mode` ("[cel] As [aus] above."), `above` ("As above."), `modes` (it repeats either of two), then "as above, but": `requirement` (another requirement, cost or number), `time`,
  `target`, `changed` (a part of the effect is another), `added` (something more); `own`: an effect of its own.

The `draft` block of a card's script has the text again, and `DraftEffectsTest` compares them. A card with a row and no block is still to be written.
