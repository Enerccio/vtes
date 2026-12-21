package com.github.enerccio.vtes.bots.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.function.UnaryOperator;

/**
 * The seats' tools as MCP servers, for a model's client that runs in another process ({@code claude -p}): JSON-RPC over
 * HTTP on this machine's loopback address, one unguessable path for each seat, so a seat can only call its own tools.
 * Only what a tool-only client needs is there: initialize, tools/list, tools/call and ping, answered as plain JSON.
 */
public final class McpToolServer implements AutoCloseable {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static McpToolServer shared;

    private final HttpServer server;
    private final Map<String, Seat> seats = new ConcurrentHashMap<>();

    /** @param answered makes the reply to an accepted answer from the tool's own text; it may take its time */
    private record Seat(PlayerTools tools, UnaryOperator<String> answered) {
    }

    public McpToolServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/mcp/", this::handle);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        // its thread takes after the one that starts it: a daemon, so that the server never keeps the program running
        Thread t = Thread.ofPlatform().daemon().start(server::start);
        try {
            t.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** The one server of this process, started when it is first needed. */
    public static synchronized McpToolServer shared() throws IOException {
        if (shared == null) {
            shared = new McpToolServer();
        }
        return shared;
    }

    /** Serves a seat's tools; the address to give its client. */
    public String register(PlayerTools tools, UnaryOperator<String> answered) {
        String key = UUID.randomUUID().toString();
        seats.put(key, new Seat(tools, answered));
        return "http://" + InetAddress.getLoopbackAddress().getHostAddress() + ":" + server.getAddress().getPort() + "/mcp/" + key;
    }

    public void unregister(String url) {
        seats.remove(url.substring(url.lastIndexOf('/') + 1));
    }

    private void handle(HttpExchange x) throws IOException {
        try (x) {
            String path = x.getRequestURI().getPath();
            Seat seat = seats.get(path.substring(path.lastIndexOf('/') + 1));
            if (seat == null) {
                x.sendResponseHeaders(404, -1);
                return;
            }
            if (!x.getRequestMethod().equals("POST")) { // no server-sent stream, no session to delete
                x.sendResponseHeaders(405, -1);
                return;
            }
            JsonNode in = JSON.readTree(x.getRequestBody().readAllBytes());
            if (!in.has("id")) { // a notification
                x.sendResponseHeaders(202, -1);
                return;
            }
            byte[] out = JSON.writeValueAsBytes(respond(seat.tools(), seat.answered(), in));
            x.getResponseHeaders().set("Content-Type", "application/json");
            x.sendResponseHeaders(200, out.length);
            x.getResponseBody().write(out);
        }
    }

    static ObjectNode respond(PlayerTools tools, UnaryOperator<String> answered, JsonNode in) {
        ObjectNode out = JSON.createObjectNode().put("jsonrpc", "2.0");
        out.set("id", in.get("id"));
        JsonNode params = in.path("params");
        switch (in.path("method").asText()) {
            case "initialize" -> {
                ObjectNode r = out.putObject("result");
                r.put("protocolVersion", params.path("protocolVersion").asText("2025-06-18"));
                r.putObject("capabilities").putObject("tools");
                r.putObject("serverInfo").put("name", "vtes").put("version", "1");
            }
            case "ping" -> out.putObject("result");
            case "tools/list" -> {
                ArrayNode list = out.putObject("result").putArray("tools");
                for (PlayerTools.Tool t : PlayerTools.TOOLS) {
                    list.addObject().put("name", t.name()).put("description", t.description()).set("inputSchema", t.schema());
                }
            }
            case "tools/call" -> {
                String text;
                boolean failed = false;
                try {
                    text = tools.call(params.path("name").asText(), params.path("arguments"));
                    if (tools.takeFresh()) {
                        text = answered.apply(text);
                    }
                } catch (RuntimeException e) {
                    text = "The tool failed: " + e;
                    failed = true;
                }
                ObjectNode r = out.putObject("result");
                r.putArray("content").addObject().put("type", "text").put("text", text);
                r.put("isError", failed);
            }
            default -> out.putObject("error").put("code", -32601).put("message", "no method " + in.path("method").asText());
        }
        return out;
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
