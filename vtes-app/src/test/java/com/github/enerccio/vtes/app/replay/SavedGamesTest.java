package com.github.enerccio.vtes.app.replay;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** The files of the saved games. */
class SavedGamesTest {

    /** Games begun in the same second are saved apart, though nothing of them is on the disk until they are saved. */
    @Test
    void everyGameHasAnIdOfItsOwn(@TempDir Path folder) throws Exception {
        SavedGames saves = new SavedGames(folder.toString(), null);
        List<String> ids = IntStream.range(0, 200).parallel().mapToObj(_ -> saves.newId()).toList();
        assertEquals(200, new HashSet<>(ids).size());
        for (String id : ids) {
            Files.createFile(folder.resolve(id + ".vtes-game"));
        }
        assertFalse(Set.copyOf(ids).contains(new SavedGames(folder.toString(), null).newId()), "after a restart in the same second too");
    }
}
