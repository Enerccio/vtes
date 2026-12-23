package com.github.enerccio.vtes.app.play;

import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.InferenceService;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.domain.service.InferenceSession;
import com.github.enerccio.llm.commons.domain.service.function.FunctionDefinition;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.service.inference.LLMToolCall;
import com.github.enerccio.vtes.bots.llm.LlmClient;
import com.github.enerccio.vtes.bots.llm.LlmClient.LlmException;
import com.github.enerccio.vtes.bots.llm.LlmClient.Usage;
import com.github.enerccio.vtes.bots.llm.Toolbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.context.request.RequestAttributes;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

/**
 * The seats' models from an AI set up in the app: any OpenAI-compatible server, a local one above all. The requests go through
 * the platform, with its connections, limits, usage counts and GPU locks.
 * <p>
 * Every request is started in an {@link InferenceSession} whose scope is the game, the seat, its deck and the AI. The platform
 * sends an opaque hash of it (and of the user) as the header {@value InferenceSession#HEADER}, and a server that keeps a prompt
 * cache for each value (a proxy in front of llama.cpp saving and restoring its slot) has each seat's prompt ready when the
 * seats take turns on one GPU. The summaries have caches of their own ({@link #WRITING}), so they don't drive out a seat's.
 */
public final class PlatformModels implements Models {

    /** Where the local models' notes are kept ({@link Models#notes}). */
    public static final String NOTES = "local";

    /** The kinds of work ({@link InferenceSession#open(String, String)}): the questions of a seat, and what it writes for itself. */
    static final String PLAYING = "vtes-seat";
    static final String WRITING = "vtes-notes";
    /** Questions about a deck, answered in words. */
    static final String TALKING = "vtes-talk";

    private static final ObjectMapper JSON = new ObjectMapper();
    /** A server may have to load the model first. */
    private static final Duration TIMEOUT = Duration.ofMinutes(10);
    /** What a conversation keeps of the tools' results, in characters: about half of a large context, less for an AI with a small one. */
    private static final int MOST_ROOM = 240_000;
    private static final int LEAST_ROOM = 12_000;
    /** The latest results are never dropped: the model has just asked for them. */
    private static final int LATEST = 2;
    private static final String DROPPED = "(This result was dropped to save room. Call the tool again if you need it.)";

    private final InferenceServices services;
    private final AI ai;
    private final RequestAttributes user;

    /**
     * Made on the thread of the page that starts the game: the requests are made for its user.
     *
     * @param ai the AI to play with
     */
    public PlatformModels(InferenceServices services, AI ai) {
        this(services, ai, ThreadCopyRequestAttributes.create());
    }

    PlatformModels(InferenceServices services, AI ai, RequestAttributes user) {
        this.services = services;
        this.ai = ai;
        this.user = user;
    }

    /** The tools as the platform sends them: only their definitions, the calls are run here. */
    private FunctionSet functions(Toolbox tools) {
        return FunctionSet.bind(tools.tools().stream().map(t -> FunctionDefinition.dynamic(t.name(), t.description(),
                t.schema(), (c, args) -> c.fail("not run here"))).toList(), this);
    }

    private String scope(Seat seat) {
        return seat.key() + "/model:" + ai.getUuid();
    }

    /** What the model said in one round. */
    record Round(String text, List<LLMToolCall> calls, InferenceService.RoundUsage usage) {
        Usage counted(long begun) {
            long cached = usage == null ? 0 : Math.max(0, usage.stats().cachedTokens());
            return usage == null ? new Usage(0, 1, 0, 0, 0, 0, millis(begun))
                    : new Usage(0, 1, Math.max(0, usage.promptTokens() - cached), 0, cached, usage.completionTokens(), millis(begun));
        }
    }

    private static long millis(long begun) {
        return (System.nanoTime() - begun) / 1_000_000;
    }

    private Round round(String kind, Seat seat, List<LLMChatMessage> messages, FunctionSet offered) {
        return round(kind, seat, messages, offered, false, null, stop -> { });
    }

    /**
     * @param noCalls  the model has to answer in words
     * @param listener told the text as it comes, or null
     * @param stopping given what ends the round at once
     */
    private Round round(String kind, Seat seat, List<LLMChatMessage> messages, FunctionSet offered, boolean noCalls,
                        LlmClient.Listener listener, Consumer<Runnable> stopping) {
        CompletableFuture<Round> done = new CompletableFuture<>();
        CancellationToken token;
        try (var _ = user == null ? null : new ThreadCopyRequestAttributes.InRequestScope(user);
             var _ = InferenceSession.open(kind, scope(seat))) {
            InferenceService.InferenceRoundCallback callback = new InferenceService.InferenceRoundCallback() {
                private boolean begun;

                @Override
                public void onRound(String text, List<LLMToolCall> calls, InferenceService.RoundUsage usage) {
                    if (!begun && text != null && !text.isBlank()) { // a service that doesn't stream
                        onChunk(InferenceService.ChunkType.RESPONSE, text);
                    }
                    done.complete(new Round(text == null ? "" : text, calls == null ? List.of() : calls, usage));
                }

                @Override
                public void onChunk(InferenceService.ChunkType type, String text) {
                    if (listener == null || type != InferenceService.ChunkType.RESPONSE || text == null || text.isEmpty()) {
                        return;
                    }
                    if (!begun) {
                        begun = true;
                        listener.begins();
                    }
                    listener.writes(text);
                }

                @Override
                public void onCancel() {
                    done.completeExceptionally(new IOException("cancelled"));
                }

                @Override
                public void onError(Throwable e) {
                    done.completeExceptionally(e);
                }

                @Override
                public boolean isDead() {
                    return done.isDone();
                }
            };
            InferenceService service = services.forAIOrThrow(ai);
            token = noCalls ? service.round(messages, null, offered, true, callback) : service.round(messages, null, offered, callback);
        } catch (Exception e) {
            throw failed(e);
        }
        stopping.accept(() -> {
            token.cancel();
            done.completeExceptionally(new IOException("cancelled"));
        });
        try {
            return done.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            token.cancel();
            throw new LlmException("no answer within " + TIMEOUT.toMinutes() + " min", false, e);
        } catch (InterruptedException e) {
            token.cancel();
            Thread.currentThread().interrupt();
            throw new LlmException("interrupted", true, e);
        } catch (ExecutionException e) {
            throw failed(e.getCause());
        }
    }

    private static LlmException failed(Throwable e) {
        String why = String.valueOf(e.getMessage());
        return new LlmException(why, why.contains("401") || why.contains("403"), e); // a wrong key stays wrong
    }

    @Override
    public String write(Seat seat, boolean careful, String system, String message) {
        Round r = round(WRITING, seat, List.of(LLMChatMessage.of(LLMRole.SYSTEM, system), LLMChatMessage.of(LLMRole.USER, message)),
                FunctionSet.empty());
        boolean cut = r.usage() != null && "length".equalsIgnoreCase(r.usage().stats().finishReason());
        if (cut || r.text().isBlank()) { // half a plan would be kept as if it were whole
            throw new LlmException(cut ? "the answer did not fit the AI's max response tokens (" + r.usage().completionTokens()
                    + "), give it more or turn its thinking off" : "no text", false, null);
        }
        return r.text().strip();
    }

    @Override
    public String notes() {
        return NOTES;
    }

    @Override
    public LlmClient client(Seat seat, String system, Toolbox tools) {
        return new Client(PLAYING, seat, system, tools, Integer.MAX_VALUE);
    }

    @Override
    public LlmClient strategist(Seat seat, String system, Toolbox tools) {
        return new Client(WRITING, seat, system, tools, Integer.MAX_VALUE);
    }

    @Override
    public LlmClient assistant(Seat seat, boolean review, String system, Toolbox tools) {
        // about three characters a token; the rest of the context is for the prompt, the conversation and the answer
        int room = ai.getMaxContext() == null ? MOST_ROOM : (int) Math.clamp(ai.getMaxContext() * 3L / 2, LEAST_ROOM, MOST_ROOM);
        return new Client(TALKING, seat, system, tools, room);
    }

    /** One seat's conversations, or the one about a deck. */
    private final class Client implements LlmClient {
        private final String kind;
        private final Seat seat;
        private final Toolbox tools;
        private final FunctionSet functions;
        private final LLMChatMessage system;
        private final List<LLMChatMessage> said = new ArrayList<>();
        private final int room;
        private Usage usage = Usage.NONE;
        private volatile Listener listener;
        private volatile Runnable stop = () -> { };
        private volatile boolean closed;

        /** @param room how many characters of the tools' results are kept */
        private Client(String kind, Seat seat, String system, Toolbox tools, int room) {
            this.room = room;
            this.kind = kind;
            this.seat = seat;
            this.tools = tools;
            this.functions = functions(tools);
            this.system = LLMChatMessage.of(LLMRole.SYSTEM, system);
        }

        @Override
        public void ask(String message) {
            said.add(LLMChatMessage.of(LLMRole.USER, message));
            usage = usage.plus(new Usage(1, 0, 0, 0, 0, 0, 0));
            int rounds = tools.rounds();
            for (int i = 0; i < rounds; i++) {
                if (closed) {
                    throw new LlmException("stopped", true, null);
                }
                makeRoom();
                List<LLMChatMessage> messages = new ArrayList<>(said.size() + 1);
                messages.add(system);
                messages.addAll(said);
                long begun = System.nanoTime();
                boolean last = tools.words() && i == rounds - 1;
                Round r = round(kind, seat, messages, functions, last, listener, this::stopWith);
                usage = usage.plus(r.counted(begun));
                if (r.calls().isEmpty()) {
                    if (r.usage() != null && tools.words() && "length".equalsIgnoreCase(r.usage().stats().finishReason())) {
                        throw new LlmException("the answer did not fit the AI's max response tokens (" + r.usage().completionTokens() + ")", false, null);
                    }
                    said.add(LLMChatMessage.of(LLMRole.ASSISTANT, r.text()));
                    return; // it wrote instead of answering: it is asked again
                }
                said.add(LLMChatMessage.ofToolCalls(r.text(), r.calls()));
                for (LLMToolCall c : r.calls()) {
                    said.add(LLMChatMessage.ofToolResult(c.getId(), call(c)));
                }
                if (tools.answered()) {
                    return;
                }
            }
        }

        private void stopWith(Runnable stop) {
            this.stop = stop;
            if (closed) {
                stop.run();
            }
        }

        /** Drops the oldest results of the tools when they take too much room, half of it at once: the rest stays in the server's cache. */
        private void makeRoom() {
            List<Integer> results = java.util.stream.IntStream.range(0, said.size()).filter(i -> said.get(i).getToolCallId() != null).boxed().toList();
            long size = results.stream().mapToLong(i -> said.get(i).getContent().length()).sum();
            if (size <= room) {
                return;
            }
            for (int i : results.subList(0, Math.max(0, results.size() - LATEST))) {
                LLMChatMessage m = said.get(i);
                if (size <= room / 2) {
                    break;
                }
                if (m.getContent().length() > DROPPED.length()) {
                    size -= m.getContent().length() - DROPPED.length();
                    said.set(i, LLMChatMessage.ofToolResult(m.getToolCallId(), DROPPED));
                }
            }
        }

        @Override
        public void listen(Listener listener) {
            this.listener = listener;
        }

        private String call(LLMToolCall c) {
            JsonNode in;
            try {
                in = JSON.readTree(c.getArguments());
            } catch (IOException e) {
                return "The arguments are not valid JSON: " + e.getMessage();
            }
            return tools.call(c.getName(), in == null ? JSON.createObjectNode() : in);
        }

        @Override
        public void reset() {
            said.clear();
        }

        @Override
        public Usage usage() {
            return usage;
        }

        @Override
        public void close() {
            closed = true;
            stop.run();
        }
    }
}
