package com.github.enerccio.vtes.app.players;

import com.github.enerccio.llm.commons.domain.repository.OwnedRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.util.List;

/** The repository of the computer players and their memories. */
public interface PlayerRepository extends OwnedRepository<ComputerPlayer> {

    /** The players other users share, not deleted. */
    List<ComputerPlayer> findShared(Long except) throws Exception;

    /** A player by its uuid that the user owns or somebody shares, not deleted; null when there is none. */
    ComputerPlayer findVisible(String uuid, Long user) throws Exception;

    /** The players of the user that are in the trash, the last deleted first. */
    List<ComputerPlayer> findDeleted(User user) throws Exception;

    /** What a player remembers of its games with a user, null for nothing yet. */
    PlayerMemory memory(ComputerPlayer player, Long user) throws Exception;

    PlayerMemory saveMemory(PlayerMemory memory) throws Exception;

    void removeMemory(PlayerMemory memory) throws Exception;
}
