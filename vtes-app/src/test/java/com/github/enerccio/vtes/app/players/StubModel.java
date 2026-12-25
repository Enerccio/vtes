package com.github.enerccio.vtes.app.players;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.vtes.app.play.Models;
import com.github.enerccio.vtes.bots.llm.LlmClient;
import com.github.enerccio.vtes.bots.llm.Toolbox;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BinaryOperator;

/** A model that answers every question with its first option, and writes what the test says after a game. */
public final class StubModel implements Models {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** The system prompts of its seats, as they were sent. */
    public final List<String> systems = Collections.synchronizedList(new ArrayList<>());
    /** The messages about finished games. */
    public final List<String> games = Collections.synchronizedList(new ArrayList<>());
    /** Run before every answer. */
    public volatile Runnable before = () -> { };
    private final BinaryOperator<String> writer;

    /** @param writer from the system prompt and the message, the memory; other texts are "- " lines of no matter */
    public StubModel(BinaryOperator<String> writer) {
        this.writer = writer;
    }

    @Override
    public LlmClient client(Seat seat, String system, Toolbox tools) {
        systems.add(system);
        return new LlmClient() {
            @Override
            public void ask(String message) {
                before.run();
                String options = message.substring(message.lastIndexOf("QUESTION "));
                String id = options.lines().filter(l -> l.startsWith("- ")).map(l -> l.substring(2).split(" = ")[0].strip()).findFirst().orElseThrow();
                tools.call("answer", JSON.createObjectNode().put("option_id", id).put("reason", "the first will do"));
            }

            @Override
            public void reset() {
            }

            @Override
            public Usage usage() {
                return Usage.NONE;
            }

            @Override
            public void close() {
            }
        };
    }

    @Override
    public LlmClient strategist(Seat seat, String system, Toolbox tools) {
        throw new LlmClient.LlmException("no strategies here", false, null);
    }

    @Override
    public LlmClient assistant(Seat seat, boolean review, String system, Toolbox tools) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String write(Seat seat, boolean careful, String system, String message) {
        if (!system.contains("You keep a memory")) {
            return "- nothing";
        }
        games.add(message);
        return writer.apply(system, message);
    }

    @Override
    public String notes() {
        return "stub";
    }
}
