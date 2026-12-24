package com.github.enerccio.vtes.app.cards;

import com.github.enerccio.vtes.dsl.assist.ScriptPlace;
import com.github.enerccio.vtes.dsl.assist.Signature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** What the editor of a script ({@code vtes-script.js}) is told about a place of it: {@link ScriptPlace} as JSON. */
public final class ScriptHints {

    /** More is not read: no script is so long. */
    public static final int LONGEST = 60_000;

    private ScriptHints() {
    }

    /**
     * {@code {kind, from, to, fits: [{text, from, doc}], call: {word, doc, at, params: [{name, means, optional, doc, unused}]}}}: {@code call} only inside the
     * brackets of one, {@code at} the number of the parameter there, -1 for none.
     */
    public static String json(ScriptPlace p) {
        ObjectNode all = JsonMapper.shared().createObjectNode();
        all.put("kind", p.kind().name()).put("from", p.from()).put("to", p.to());
        ArrayNode fits = all.putArray("fits");
        p.fits().forEach(f -> fits.addObject().put("text", f.text()).put("from", f.from().name()).put("doc", f.doc()));
        Signature s = p.call();
        if (s != null) {
            ObjectNode call = all.putObject("call");
            call.put("word", s.word()).put("doc", s.doc()).put("at", s.params().indexOf(p.param()));
            ArrayNode params = call.putArray("params");
            s.params().forEach(x -> params.addObject().put("name", x.name()).put("means", x.means()).put("optional", x.optional()).put("doc", x.doc()).put("unused", p.unused().contains(x)));
        }
        return all.toString();
    }
}
