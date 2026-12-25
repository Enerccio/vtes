package com.github.enerccio.vtes.app.tournaments;

import com.github.enerccio.llm.commons.domain.service.OwnedService;

import java.util.Collection;
import java.util.List;

/** What is kept of the tournaments. A user changes their own only and sees those that others share. {@link Tournaments} plays them. */
public interface TournamentService extends OwnedService<StoredTournament, TournamentRepository> {

    int NAME = 80;

    /** The current user's, the last one first. */
    List<StoredTournament> own() throws Exception;

    /** Those other users share, the last one first. */
    List<StoredTournament> shared() throws Exception;

    /** The current user's tournament with that uuid, null when it is not theirs or not there. */
    StoredTournament own(String uuid) throws Exception;

    /** The user's own or a shared one, null for any other. */
    StoredTournament visible(String uuid) throws Exception;

    /** @throws IllegalArgumentException when the name is not right, for people */
    StoredTournament create(String name, Sheet sheet) throws Exception;

    StoredTournament share(String uuid, boolean shared) throws Exception;

    /** Removes a tournament of the current user for good. */
    void remove(String uuid) throws Exception;

    // ---- for its games, whoever is at the page, on any thread ----------------------------------------------------------

    /** Keeps how far it is; false when it is not there any more. */
    boolean keep(String uuid, StoredTournament.State state, Progress progress) throws Exception;

    /** The running ones of all users, the oldest first. */
    List<StoredTournament> running() throws Exception;

    /** The finished ones of a user that still have games, but for the last {@code kept} of them. */
    List<StoredTournament> old(Long user, int kept) throws Exception;

    /** One of these is finished, whoever's it is. */
    boolean finished(Collection<String> uuids) throws Exception;

    /** The uuids of all there are. */
    List<String> uuids() throws Exception;
}
