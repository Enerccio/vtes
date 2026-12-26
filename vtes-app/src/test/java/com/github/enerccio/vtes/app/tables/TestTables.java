package com.github.enerccio.vtes.app.tables;

import com.github.enerccio.vtes.app.play.SharedGame;

import java.util.function.Supplier;

/** What tests of other packages set at the tables. */
public final class TestTables {

    private TestTables() {
    }

    /** Where the games are played from now on. */
    public static void stages(Tables tables, Supplier<SharedGame.Stage> stages) {
        tables.stages = stages;
    }

    /** How long the game of something else waits for its people. */
    public static void grace(Tables tables, long millis) {
        tables.grace = millis;
    }
}
