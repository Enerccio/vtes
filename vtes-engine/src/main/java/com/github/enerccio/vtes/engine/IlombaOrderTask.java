package com.github.enerccio.vtes.engine;

import java.util.List;

/**
 * Damage done at once to Ilomba and its bearer: the controller chooses the order (LSJ 20090617-2). Ilomba's loss, a blood
 * or life of the bearer, comes now or after the bearer's damage resolution.
 */
final class IlombaOrderTask extends Task {
    private final int seat;
    private final int retainer;
    private final int points;
    private boolean asked;

    IlombaOrderTask(int seat, int retainer, int points) {
        this.seat = seat;
        this.retainer = retainer;
        this.points = points;
    }

    @Override
    protected Step step(Game g) {
        if (asked) {
            return DONE;
        }
        asked = true;
        int bearer = g.card(retainer).host;
        return ask(new Question(seat, "damage.order", "damage to " + g.name(retainer) + " and " + g.name(bearer) + " at once",
                List.of(Question.Option.of("first", g.name(retainer) + "'s first"),
                        Question.Option.of("after", g.name(bearer) + "'s damage first")), false));
    }

    @Override
    protected void answer(Game g, Question q, Question.Option chosen) {
        if (chosen.id().equals("after") && g.combat != null) {
            g.combat.lifeAfterDamage.add(new int[]{retainer, points});
        } else {
            g.lifeFromBearer(retainer, points);
        }
    }
}
