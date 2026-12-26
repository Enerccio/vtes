package com.github.enerccio.vtes.app.tournaments;

import com.github.enerccio.llm.commons.domain.repository.OwnedRepository;

import java.util.List;

/** The repository of the users' tournaments. */
public interface TournamentRepository extends OwnedRepository<StoredTournament> {

    /** The tournaments users share, with their owners. */
    List<StoredTournament> findShared() throws Exception;

    /** The running tournaments of all users with their owners, the oldest first. */
    List<StoredTournament> findRunning() throws Exception;

    /** Those a user takes or took part in, the last one first. */
    List<StoredTournament> findSitting(Long user) throws Exception;

    /** The one a link leads to, or null. */
    StoredTournament linked(String token) throws Exception;

    /** Those of several people whose owner was deleted. */
    List<StoredTournament> orphans() throws Exception;

    /** The finished tournaments of a user, the last one first. */
    List<StoredTournament> findFinished(Long user) throws Exception;

    /** The uuids of all there are. */
    List<String> uuids() throws Exception;
}
