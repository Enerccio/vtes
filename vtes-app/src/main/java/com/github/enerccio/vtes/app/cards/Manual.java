package com.github.enerccio.vtes.app.cards;

import org.jspecify.annotations.Nullable;

/** The manual of the card language on the web, made from {@code manual/} (Retype). The app has the short guide ({@link CardGuide}) and needs the manual for nothing. */
public final class Manual {

    private final String address;

    /** @param address where the manual is ({@code vtes.manual}), blank for none: then no page links to it */
    public Manual(String address) {
        this.address = address.strip().replaceFirst("/+$", "");
    }

    /**
     * The address of a page of it.
     *
     * @param page as in {@code cards/wordings}
     * @return null when there is no manual
     */
    public @Nullable String page(String page) {
        return address.matches("https?://.+") ? address + "/" + page + "/" : null;
    }
}
