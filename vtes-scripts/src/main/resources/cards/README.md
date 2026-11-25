# Card scripts

One file per card: `library/<id>-<slug>.vtes` or `crypt/<id>-<slug>.vtes`, the slug being the card name in lowercase
ASCII with dashes. The language is described in `docs/dsl.md` at the repository root. Deck membership is only in
`data/decks/`. Every card has a file, holding its data (`traits`, imported from the VEKN CSVs by `ImportCards`)
and its rules. A crypt card whose text is only its sect and title has traits and nothing else (a script with no rules
on a card whose text has some is an error).

`CardScriptSources` finds this folder on the classpath by this file, so keep it here.
