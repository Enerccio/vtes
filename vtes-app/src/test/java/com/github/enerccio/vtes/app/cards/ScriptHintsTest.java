package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.vtes.app.replay.CardLibrary;
import com.github.enerccio.vtes.dsl.assist.ScriptPlace;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the editor is told while one types. A bar stands for the caret. */
class ScriptHintsTest {

    private static final ScriptHelp HELP = new ScriptHelp(new CardLibrary(null));

    private static JsonNode at(String script) {
        int at = script.indexOf('|');
        return JsonMapper.shared().readTree(ScriptHints.json(HELP.at(script.replace("|", ""), at)));
    }

    private static List<String> fits(JsonNode of) {
        return StreamSupport.stream(of.get("fits").spliterator(), false).map(f -> f.get("text").asString()).toList();
    }

    @Test
    void theCallAndItsParameter() {
        String before = "card 1000000 \"\u017d\" { static if in_phase(";
        JsonNode n = at(before + "\"ma|\") { } }");
        assertEquals("ARGUMENT", n.get("kind").asString());
        assertEquals(before.length(), n.get("from").asInt(), "with its quotes, in the characters of the browser");
        assertEquals(before.length() + 4, n.get("to").asInt(), "both of them");
        assertTrue(fits(n).contains("\"master\""));
        JsonNode call = n.get("call");
        assertEquals("in_phase", call.get("word").asString());
        assertEquals("phase", call.get("params").get(call.get("at").asInt()).get("name").asString());

        call = at("card 1 \"X\" { static { cannot_be_blocked(self, by: |) } }").get("call");
        assertEquals("by", call.get("params").get(call.get("at").asInt()).get("name").asString());
        assertTrue(call.get("params").get(call.get("at").asInt()).get("optional").asBoolean());
        assertTrue(StreamSupport.stream(call.get("params").spliterator(), false).anyMatch(p -> p.get("name").asString().equals("except") && p.get("unused").asBoolean()));

        call = at("card 1 \"X\" { static if in_phase(\"master\", you, |").get("call");
        assertEquals(-1, call.get("at").asInt(), "one more than there are");
    }

    @Test
    void whatFitsElsewhere() {
        JsonNode moment = at("card 1 \"X\" { ability \"a\" { when | } }");
        assertEquals("MOMENT", moment.get("kind").asString());
        assertTrue(fits(moment).contains("during_action"));
        assertTrue(moment.get("call") == null);
        assertTrue(fits(at("card 1 \"X\" { static if this.| } }")).contains("titled"));
        assertTrue(fits(at("card 1 \"X\" { static if this.clan == | } }")).contains("Toreador"));
        assertEquals("TEXT", at("card 1 \"X\" { traits { text: \"\"\"a |b\"\"\" } }").get("kind").asString());
    }

    /** Asked at any key, also in the longest script. */
    @Test
    void itIsQuick() {
        StringBuilder s = new StringBuilder("card 1000000 \"X\" {\n");
        while (s.length() < 20_000) {
            s.append("  on unlock_phase(you) { if in_phase(\"master\", you) { gain_pool(you, 1) } }\n");
        }
        String script = s + "  static if in_phase(";
        ScriptPlace p = null;
        for (int i = 0; i < 300; i++) {
            p = HELP.at(script, script.length());
        }
        long begun = System.nanoTime();
        for (int i = 0; i < 100; i++) {
            p = HELP.at(script, script.length());
        }
        double each = (System.nanoTime() - begun) / 100 / 1e6;
        System.out.printf("ScriptPlace.at in %d characters: %.2f ms%n", script.length(), each);
        assertEquals("in_phase", p.call().word());
        assertTrue(each < 50, each + " ms");
    }
}
