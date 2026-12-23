package com.github.enerccio.vtes.app.ui;

import com.vaadin.flow.component.html.Div;
import org.commonmark.node.Image;
import org.commonmark.node.Link;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.NodeRenderer;
import org.commonmark.renderer.html.HtmlNodeRendererContext;
import org.commonmark.renderer.html.HtmlRenderer;

import java.util.Set;

/**
 * Markdown somebody else wrote, a model above all, shown so that it can do nothing: HTML in it is shown as text, and a link or an
 * image is its words with the address behind them, so nothing is fetched and nothing can be clicked.
 */
public class SafeMarkdown extends Div {

    private static final Parser PARSER = Parser.builder().build();
    private static final HtmlRenderer RENDERER = HtmlRenderer.builder().escapeHtml(true).sanitizeUrls(true).softbreak("<br>").nodeRendererFactory(Words::new).build();

    public SafeMarkdown() {
        addClassName("markdown-text");
    }

    public SafeMarkdown(String markdown) {
        this();
        setMarkdown(markdown);
    }

    public void setMarkdown(String markdown) {
        getElement().setProperty("innerHTML", html(markdown));
    }

    /** As HTML, in which the only tags are those of Markdown's own paragraphs, lists, headings and marks. */
    static String html(String markdown) {
        return RENDERER.render(PARSER.parse(markdown == null ? "" : markdown));
    }

    /** Links and images in words. */
    private record Words(HtmlNodeRendererContext context) implements NodeRenderer {

        @Override
        public Set<Class<? extends Node>> getNodeTypes() {
            return Set.of(Link.class, Image.class);
        }

        @Override
        public void render(Node node) {
            for (Node child = node.getFirstChild(); child != null; child = child.getNext()) {
                context.render(child);
            }
            String to = node instanceof Link l ? l.getDestination() : ((Image) node).getDestination();
            if (to != null && !to.isBlank()) {
                context.getWriter().text(" (" + to + ")");
            }
        }
    }
}
