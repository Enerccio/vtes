package com.github.enerccio.vtes.app.ui;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SafeMarkdownTest {

    @Test
    void markdownIsShown() {
        assertEquals("<p><strong>Cut</strong> two:</p>\n<ul>\n<li>one</li>\n<li>two</li>\n</ul>\n", SafeMarkdown.html("**Cut** two:\n\n- one\n- two"));
        assertEquals("", SafeMarkdown.html(null));
    }

    /** Whatever is written, the browser gets no tag but Markdown's own, no attribute that acts, and no address to fetch. */
    @Test
    void nothingInItActs() {
        for (String s : List.of("<script>alert(1)</script>", "a <img src=x onerror=alert(1)> b", "<div onclick=\"x()\">hi</div>\n", "![x](https://evil.example/?q=deck)",
                "[click](javascript:alert(1))", "[click](https://evil.example \"title\")", "<https://evil.example>", "[x]: https://evil.example\n\n![y][x]", "`<b>`",
                "<!-- a -->", "![\" onerror=\"alert(1)](x)", "```html\"onload=x\n<i>\n```")) {
            String html = SafeMarkdown.html(s);
            String left = html.replaceAll("</?(p|em|strong|ul|ol|li|code|pre|h[1-6]|blockquote|br|hr)>|<(hr|br) />", "").replaceAll("<code class=\"language-[^\"<>]*\">", "");
            assertTrue(!left.contains("<") && !left.contains(">"), s + " -> " + html);
        }
        assertTrue(SafeMarkdown.html("[rules](https://a.example)").contains("rules (https://a.example)"), "where a link goes is said");
    }
}
