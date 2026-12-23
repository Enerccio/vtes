package com.github.enerccio.vtes.bots.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * A model played through Claude Code's command line ({@code claude -p}), on the login it already has. One process holds
 * one conversation, fed a message for each question, and is started anew after {@link #reset}. It gets the seat's tools
 * from {@link McpToolServer} and nothing else: no built-in tools, settings, memory or other MCP servers, and an empty
 * folder to run in, so it can only play.
 * <p>
 * The reply to the model's {@code answer} is held back until the next question comes and brings it along, so a
 * question costs one call of the model, not a second one that only ends its message. When no question comes within
 * {@link Config#hold}, the reply says so, the model ends its message, and the next question is a new message.
 */
public final class ClaudeCli implements LlmClient {

    /**
     * @param command the program ("claude")
     * @param model   a model's id, or an alias ("sonnet": the version the installed program takes it for)
     * @param effort  its reasoning effort ("low", "medium", ...), or null for its own
     * @param timeout the longest a question may take
     * @param hold    how long the reply to an answer waits for the next question; clients give up on a tool after a minute
     */
    public record Config(String command, String model, String effort, Duration timeout, Duration hold) {
        public static final Config SONNET = new Config("claude", "claude-sonnet-5-6", "low", Duration.ofMinutes(4), Duration.ofSeconds(45));
        /** For {@link com.github.enerccio.vtes.bots.LlmAgent.Config#STORY}: an answer ends the conversation, nothing is held. */
        public static final Config SONNET_STORY = new Config(SONNET.command(), SONNET.model(), SONNET.effort(), SONNET.timeout(), Duration.ZERO);
        /** For what is written once and read often (a deck's study, the lessons of a game): more thought. */
        public static final Config STUDY = new Config(SONNET.command(), SONNET.model(), "medium", SONNET.timeout(), SONNET.hold());
        /** For a deck's strategy, worked out with tools ({@link DeckStudy}): one long conversation, handed in once. */
        public static final Config STRATEGY = new Config(SONNET.command(), SONNET.model(), "medium", Duration.ofMinutes(10), Duration.ZERO);
        /** For a question about a deck, answered in words; it may have the bots play games on the way. */
        public static final Config ASSISTANT = new Config(SONNET.command(), SONNET.model(), "medium", Duration.ofMinutes(20), Duration.ZERO);
        /** For the full review of a deck. */
        public static final Config REVIEW = new Config(SONNET.command(), SONNET.model(), "medium", Duration.ofMinutes(90), Duration.ZERO);
    }

    private static final ObjectMapper JSON = new ObjectMapper();
    /** Ends the queue of a process's lines. */
    private static final String EOF = "";
    /** Stands in the queue where the model answered: its message goes on, waiting for the next question. */
    private static final String ANSWERED = "answered";

    private final Config config;
    private final String system;
    private final String url;
    private final Path dir;
    private Process process;
    private BufferedWriter in;
    private BlockingQueue<String> lines;
    private Usage usage = Usage.NONE;
    /** The model is still at its last message. */
    private boolean open;
    private String counted = "";
    /** The output of the call under way is not in the usage yet. */
    private boolean uncounted;

    private volatile Listener listener;
    private volatile boolean closed;

    private final Object gate = new Object();
    private boolean holding;
    private String next;

    /** @param system the system prompt */
    public ClaudeCli(Config config, String system, Toolbox tools) {
        this.config = config;
        this.system = system;
        try {
            this.url = McpToolServer.shared().register(tools, this::hold);
            this.dir = Files.createTempDirectory("vtes-llm");
            Files.writeString(dir.resolve("system.md"), system);
            ObjectNode mcp = JSON.createObjectNode();
            mcp.putObject("mcpServers").putObject("vtes").put("type", "http").put("url", url);
            Files.writeString(dir.resolve("mcp.json"), JSON.writeValueAsString(mcp));
            Files.createDirectory(dir.resolve("empty"));
        } catch (IOException e) {
            throw new LlmException("the model's files could not be written: " + e.getMessage(), true, e);
        }
    }

    List<String> command() {
        List<String> c = new ArrayList<>(List.of(config.command(), "-p", "--model", config.model(),
                "--system-prompt-file", dir.resolve("system.md").toString(),
                "--tools", "", "--setting-sources", "", "--strict-mcp-config", "--mcp-config", dir.resolve("mcp.json").toString(),
                "--allowedTools", "mcp__vtes", "--no-session-persistence",
                "--input-format", "stream-json", "--output-format", "stream-json", "--include-partial-messages", "--verbose"));
        if (config.effort() != null) {
            c.addAll(List.of("--effort", config.effort()));
        }
        return c;
    }

    /** One text from the model, with no tools and no game: a {@link DeckNotes.Writer}. */
    public static String write(Config config, String system, String message) {
        return write(config, system, message, u -> { });
    }

    /** @param used told what the call used up */
    public static String write(Config config, String system, String message, java.util.function.Consumer<Usage> used) {
        long begun = System.nanoTime();
        Path dir = null;
        Process p = null;
        try {
            dir = Files.createTempDirectory("vtes-llm");
            Path file = Files.writeString(dir.resolve("system.md"), system);
            Path empty = Files.createDirectory(dir.resolve("empty"));
            Path said = Files.writeString(dir.resolve("message.txt"), message);
            Path out = dir.resolve("out.txt");
            List<String> c = new ArrayList<>(List.of(config.command(), "-p", "--model", config.model(), "--system-prompt-file",
                    file.toString(), "--tools", "", "--setting-sources", "", "--strict-mcp-config", "--no-session-persistence", "--output-format", "json"));
            if (config.effort() != null) {
                c.addAll(List.of("--effort", config.effort()));
            }
            ProcessBuilder b = new ProcessBuilder(c).directory(empty.toFile()).redirectInput(said.toFile())
                    .redirectOutput(out.toFile()).redirectError(dir.resolve("errors.txt").toFile());
            clean(b);
            p = b.start();
            if (!p.waitFor(config.timeout().toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS)) {
                throw new LlmException("no text in time", false, null);
            }
            String written = Files.readString(out).strip();
            JsonNode result = written.startsWith("{") ? JSON.readTree(written) : JSON.createObjectNode().put("result", written);
            String text = result.path("result").asText("").strip();
            JsonNode u = result.path("usage");
            used.accept(new Usage(0, 1, u.path("input_tokens").asLong(0), u.path("cache_creation_input_tokens").asLong(0),
                    u.path("cache_read_input_tokens").asLong(0), u.path("output_tokens").asLong(0), (System.nanoTime() - begun) / 1_000_000));
            if (p.exitValue() != 0 || text.isEmpty() || result.path("is_error").asBoolean(false)) {
                throw new LlmException("no text: " + (text + " " + Files.readString(dir.resolve("errors.txt"))).strip(), false, null);
            }
            return text;
        } catch (IOException e) {
            throw new LlmException("\"" + config.command() + "\" does not run: " + e.getMessage(), true, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new LlmException("interrupted", false, e);
        } finally {
            if (p != null && p.isAlive()) {
                p.destroyForcibly();
            }
            if (dir != null) {
                for (String f : List.of("system.md", "message.txt", "out.txt", "errors.txt", "empty", "")) {
                    try {
                        Files.deleteIfExists(dir.resolve(f));
                    } catch (IOException e) {
                        // a leftover in the temporary folder
                    }
                }
            }
        }
    }

    private static void clean(ProcessBuilder b) {
        b.environment().keySet().removeIf(k -> k.equals("CLAUDECODE")
                || k.startsWith("CLAUDE_CODE_") && !k.equals("CLAUDE_CODE_OAUTH_TOKEN")); // not part of the session it may be started from
    }

    private void start() {
        if (closed) {
            throw new LlmException("stopped", true, null);
        }
        try {
            ProcessBuilder b = new ProcessBuilder(command()).directory(dir.resolve("empty").toFile())
                    .redirectError(dir.resolve("errors.txt").toFile());
            clean(b);
            process = b.start();
        } catch (IOException e) {
            throw new LlmException("\"" + config.command() + "\" does not start: " + e.getMessage(), true, e);
        }
        in = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
        BlockingQueue<String> queue = new LinkedBlockingQueue<>();
        synchronized (gate) {
            lines = queue;
        }
        open = false;
        used = false;
        Process p = process;
        Thread.ofVirtual().name("claude-output").start(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                for (String l = r.readLine(); l != null; l = r.readLine()) {
                    if (!l.isBlank()) {
                        queue.add(l);
                    }
                }
            } catch (IOException e) {
                // the process was ended: its lines end here
            }
            queue.add(EOF);
        });
    }

    /** The reply to an answer: the next question, or {@code done} when none comes in time. */
    private String hold(String done) {
        synchronized (gate) {
            holding = true;
            next = null;
            lines.add(ANSWERED);
            long until = System.nanoTime() + config.hold().toNanos();
            try {
                while (holding && next == null) {
                    long ms = (until - System.nanoTime()) / 1_000_000;
                    if (ms <= 0) {
                        break;
                    }
                    gate.wait(ms);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            holding = false;
            return next == null ? done : next;
        }
    }

    /** Gives the message to the answer that waits for it; false when none does. */
    private boolean pass(String message) {
        synchronized (gate) {
            if (!holding || next != null) {
                return false;
            }
            next = message;
            holding = false;
            gate.notifyAll();
            return true;
        }
    }

    /** The process has been spoken to. */
    private boolean used;

    @Override
    public void ask(String message) {
        long begun = System.nanoTime();
        if (process != null && !process.isAlive()) {
            String why = errors();
            stop();
            throw new LlmException("the model's client stopped: " + why, false, null); // and the conversation with it
        }
        if (process == null) {
            start();
        }
        long deadline = begun + config.timeout().toNanos();
        if (!open || !pass(message)) {
            while (open) { // it was told that no question came: it is ending its message
                read(deadline);
            }
            send(message);
            open = true;
        }
        while (open && !read(deadline)) {
            // until it has answered or ended its message
        }
        long counting = System.nanoTime() + 1_000_000_000L;
        while (open && uncounted && System.nanoTime() < counting) { // the answer may overtake the last line of its call
            try {
                read(counting);
            } catch (LlmException e) {
                break; // it has answered: a count that stays out is no failure
            }
        }
        usage = usage.plus(new Usage(1, 0, 0, 0, 0, 0, (System.nanoTime() - begun) / 1_000_000));
    }

    private void send(String message) {
        used = true;
        ObjectNode m = JSON.createObjectNode().put("type", "user");
        m.putObject("message").put("role", "user").put("content", message);
        try {
            in.write(JSON.writeValueAsString(m));
            in.newLine();
            in.flush();
        } catch (IOException e) {
            String why = errors();
            stop();
            throw new LlmException("the model's client stopped: " + why, false, e);
        }
    }

    /** Takes in the process's next line; true when it is the model's answer. */
    private boolean read(long deadline) {
        String line;
        try {
            line = lines.poll(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (InterruptedException e) {
            stop();
            Thread.currentThread().interrupt();
            throw new LlmException("interrupted", true, e);
        }
        if (line == null) {
            stop();
            throw new LlmException("no answer within " + config.timeout().toSeconds() + " s", false, null);
        }
        if (line.equals(ANSWERED)) {
            return true;
        }
        if (line.equals(EOF)) {
            String why = errors();
            stop();
            throw new LlmException("the model's client stopped: " + why, false, null);
        }
        JsonNode e;
        try {
            e = JSON.readTree(line);
        } catch (IOException x) {
            return false; // not an event
        }
        switch (e.path("type").asText()) {
            case "assistant" -> count(e.path("message"));
            case "stream_event" -> {
                JsonNode event = e.path("event");
                if (event.path("type").asText().equals("message_delta")) { // the end of a call: only here is the count of what it wrote complete
                    usage = usage.plus(new Usage(0, 0, 0, 0, 0, event.path("usage").path("output_tokens").asLong(0), 0));
                    uncounted = false;
                }
                tell(event);
            }
            case "result" -> {
                open = false;
                if (e.path("is_error").asBoolean(false)) {
                    String why = e.path("result").asText(e.path("subtype").asText("an error"));
                    int status = e.path("api_error_status").asInt(0);
                    stop();
                    throw new LlmException(why, lasting(why, status), null);
                }
            }
            default -> { }
        }
        return false;
    }

    private void tell(JsonNode event) {
        Listener to = listener;
        if (to == null) {
            return;
        }
        if (event.path("type").asText().equals("content_block_start") && event.at("/content_block/type").asText().equals("text")) {
            to.begins();
        } else if (event.at("/delta/type").asText().equals("text_delta")) {
            to.writes(event.at("/delta/text").asText());
        }
    }

    @Override
    public void listen(Listener listener) {
        this.listener = listener;
    }

    /** Whether an error stays until a person does something about it, or for hours: no use in asking again. */
    static boolean lasting(String why, int status) {
        String w = why.toLowerCase(java.util.Locale.ROOT);
        return status == 401 || status == 403 || w.contains("limit") && !w.contains("overloaded") || w.contains("log in")
                || w.contains("/login") || w.contains("credit") || w.contains("api key");
    }

    /** Counts a call of the model once: each part of its reply comes as an event of its own, with the same usage. */
    private void count(JsonNode message) {
        String id = message.path("id").asText();
        if (id.equals(counted)) {
            return;
        }
        counted = id;
        uncounted = true;
        JsonNode u = message.path("usage");
        usage = usage.plus(new Usage(0, 1, u.path("input_tokens").asLong(0), u.path("cache_creation_input_tokens").asLong(0),
                u.path("cache_read_input_tokens").asLong(0), 0, 0));
    }

    private String errors() {
        try {
            String s = Files.readString(dir.resolve("errors.txt")).strip();
            return s.isEmpty() ? "no reason given" : s.length() > 500 ? s.substring(s.length() - 500) : s;
        } catch (IOException e) {
            return "no reason given";
        }
    }

    @Override
    public void reset() {
        if (config.hold().isZero() && process != null && process.isAlive() && !used) {
            return; // the next conversation's process, not spoken to yet
        }
        stop();
        if (config.hold().isZero()) { // one question each: the next conversation's process gets ready meanwhile
            start();
        }
    }

    private void stop() {
        synchronized (gate) {
            holding = false;
            gate.notifyAll();
        }
        open = false;
        if (process != null) {
            process.destroy();
            process = null;
        }
    }

    @Override
    public Usage usage() {
        return usage;
    }

    @Override
    public void close() {
        closed = true;
        stop();
        try {
            McpToolServer.shared().unregister(url);
            for (String f : List.of("system.md", "mcp.json", "errors.txt", "empty")) {
                Files.deleteIfExists(dir.resolve(f));
            }
            Files.deleteIfExists(dir);
        } catch (IOException e) {
            // a temporary folder left behind harms nobody
        }
    }
}
