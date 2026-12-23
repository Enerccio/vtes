package com.github.enerccio.vtes.bots;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

/**
 * Stands in for {@code claude -p} in a process of its own: takes the same messages, calls the tool {@code answer} over the
 * address it is given with the last option of each question, and goes on for as long as the result is another question.
 */
final class FakeClaude {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static int calls;

    public static void main(String[] args) throws Exception {
        String config = args[List.of(args).indexOf("--mcp-config") + 1];
        String url = JSON.readTree(Path.of(config).toFile()).at("/mcpServers/vtes/url").asText();
        try (HttpClient http = HttpClient.newHttpClient();
             BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            for (String line = in.readLine(); line != null; line = in.readLine()) {
                String text = JSON.readTree(line).at("/message/content").asText();
                while (text.contains("QUESTION ")) {
                    List<String> ids = text.substring(text.lastIndexOf("QUESTION ")).lines().filter(l -> l.startsWith("- "))
                            .map(l -> l.substring(2, l.indexOf(" = "))).toList();
                    call();
                    text = answer(http, url, ids.getLast());
                }
                if (text.startsWith("SAY ")) { // two texts, each in two pieces
                    for (String part : text.substring(4).split("/")) {
                        event("{\"type\":\"content_block_start\",\"content_block\":{\"type\":\"text\",\"text\":\"\"}}");
                        event("{\"type\":\"content_block_delta\",\"delta\":{\"type\":\"text_delta\",\"text\":\"" + part.charAt(0) + "\"}}");
                        event("{\"type\":\"content_block_delta\",\"delta\":{\"type\":\"thinking_delta\",\"thinking\":\"hm\"}}");
                        event("{\"type\":\"content_block_delta\",\"delta\":{\"type\":\"text_delta\",\"text\":\"" + part.substring(1) + "\"}}");
                    }
                }
                call(); // the end of its message
                System.out.println("{\"type\":\"result\",\"is_error\":false,\"result\":\"done\"}");
            }
        }
    }

    private static void event(String event) {
        System.out.println("{\"type\":\"stream_event\",\"event\":" + event + "}");
    }

    /** What the program writes for a call of the model: an event for each part of the reply. */
    private static void call() {
        calls++;
        for (int part = 0; part < 2; part++) {
            System.out.println("{\"type\":\"assistant\",\"message\":{\"id\":\"m" + calls + "\",\"usage\":{\"input_tokens\":10}}}");
        }
    }

    private static String answer(HttpClient http, String url, String id) throws IOException, InterruptedException {
        ObjectNode m = JSON.createObjectNode().put("jsonrpc", "2.0").put("id", calls).put("method", "tools/call");
        m.putObject("params").put("name", "answer").putObject("arguments").put("option_id", id).put("reason", "the last one");
        JsonNode r = JSON.readTree(http.send(HttpRequest.newBuilder(URI.create(url))
                .POST(HttpRequest.BodyPublishers.ofString(m.toString())).build(), HttpResponse.BodyHandlers.ofString()).body());
        return r.at("/result/content/0/text").asText();
    }
}
