package com.github.enerccio.vtes.app.ui.home;

import com.github.enerccio.llm.commons.domain.security.AdminGuard;
import com.github.enerccio.vtes.app.cards.draw.CardAssets;
import com.github.enerccio.vtes.app.images.CardImages;
import com.github.enerccio.vtes.app.images.CardImages.Progress;
import com.github.enerccio.vtes.app.suggestions.WinningDeckArchive;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.HasText;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.AnchorTarget;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.progressbar.ProgressBar;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Administration (administrators only). Card images: how many of the scripted cards' images are on disk, and a
 * download of the missing ones from KRCG, in the background with its progress pushed to the page. The archive of winning decks,
 * which the suggestions for a deck come from, likewise. The frames and fonts of custom cards are copied from a folder of the server. The update of the app comes first ({@link UpdateTile}), then
 * the accounts ({@link UsersTile}).
 */
@Configurable(preConstruction = true)
public class AdminPanel extends VerticalLayout {

    @Autowired
    private CardImages images;

    private final List<Integer> cardIds;
    private final Span count = new Span();
    private final ProgressBar bar = new ProgressBar();
    private final Span status = new Span();
    private final Button download = new Button("Download missing images", VaadinIcon.DOWNLOAD.create(), e -> start());
    private Runnable unlisten;

    @Autowired
    private WinningDeckArchive archive;

    private final Span archiveCount = new Span();
    private final ProgressBar archiveBar = new ProgressBar();
    private final Span archiveStatus = new Span();
    private final Button archiveDownload = new Button("Download the archive", VaadinIcon.DOWNLOAD.create(), e -> {
        if (admin(archiveStatus)) {
            archive.download();
            show(archive.progress());
        }
    });
    private Runnable unlistenArchive;

    private static final Logger log = LoggerFactory.getLogger(AdminPanel.class);

    @Autowired
    private CardAssets assets;

    @Autowired
    private AdminGuard guard;

    private final Div assetsCount = new Div();
    private final TextField maker = new TextField("Folder of the card maker on the server");
    private final Div assetsStatus = new Div();
    private final Button importAssets = new Button("Import frames and fonts", VaadinIcon.COPY_O.create(), e -> importAssets());

    public AdminPanel(List<Integer> cardIds) {
        this.cardIds = List.copyOf(cardIds);
        setPadding(false);
        setWidthFull();
        download.addThemeVariants(ButtonVariant.PRIMARY);
        bar.setWidth("24em");
        Div section = new Div(new H3("Card images"),
                new Paragraph("The images of the cards, from KRCG (static.krcg.org), kept in "
                        + images.folder() + ". The art is copyrighted: for local use only, shown only to logged-in users."),
                count, bar, status, new Div(download));
        section.addClassName("vtes-tile");
        section.setWidthFull();
        archiveDownload.addThemeVariants(ButtonVariant.PRIMARY);
        archiveBar.setWidth("24em");
        Div decks = new Div(new H3("Winning decks"),
                new Paragraph("The decks that won tournaments, from which the Suggestions of a deck come: the winning deck archive of the VEKN as KRCG publishes "
                        + "it (static.krcg.org), about 30 MB, kept in " + archive.file() + ". It grows with every tournament: download it again now and then."),
                credit(), archiveCount, archiveBar, archiveStatus, new Div(archiveDownload));
        decks.addClassName("vtes-tile");
        decks.setWidthFull();
        importAssets.addThemeVariants(ButtonVariant.PRIMARY);
        maker.setWidth("30em");
        maker.setMaxWidth("100%");
        assetsStatus.getStyle().set("white-space", "pre-line");
        Div custom = new Div(new H3("Frames of custom cards"),
                new Paragraph("The frames, icons and fonts that custom cards are drawn with, copied from a folder of the card maker pyvtesmaker to " + assets.folder()
                        + ". They are copyrighted: for local use only, and never sent to anyone but as part of a card's picture. Without them cards are drawn plainly."),
                assetsCount, maker, assetsStatus, new Div(importAssets));
        custom.addClassName("vtes-tile");
        custom.setWidthFull();
        add(new H2("Administration"), new UpdateTile(), new UsersTile(), section, decks, custom);
        showAssets();
        show(images.progress());
        show(archive.progress());
    }

    /** What the site asks of those who use its data. */
    public static Div credit() {
        Anchor krcg = new Anchor("https://static.krcg.org", "KRCG", AnchorTarget.BLANK);
        Anchor pack = new Anchor("https://www.worldofdarkness.com/dark-pack", "Dark Pack agreement", AnchorTarget.BLANK);
        Div d = new Div(new Span("Winning decks: the VEKN's tournament archive, published by "), krcg, new Span(" under the "), pack,
                new Span(". Portions of the materials are copyrights and trademarks of Paradox Interactive AB. All rights reserved."));
        d.addClassName("vtes-credit");
        return d;
    }

    private void show(WinningDeckArchive.Progress p) {
        WinningDeckArchive.Held held = archive.held();
        archiveCount.setText(held.decks() == 0 ? "Not downloaded yet. " : held.decks() + " decks" + (held.downloaded() == null ? ". " : ", downloaded on "
                + DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault()).format(held.downloaded()) + ". "));
        archiveBar.setVisible(p.running());
        archiveBar.setIndeterminate(p.total() == 0);
        archiveBar.setValue(p.total() == 0 ? 0 : Math.min(1, (double) p.done() / p.total()));
        archiveStatus.setText(p.message() == null ? "" : p.message() + (p.done() > 0 ? " (" + p.done() / 1_000_000 + (p.total() > 0 ? " of " + p.total() / 1_000_000 : "") + " MB)" : ""));
        archiveDownload.setEnabled(!p.running());
    }

    private void showAssets() {
        int all = CardAssets.files().size();
        int missing = assets.missing().size();
        assetsCount.setText(missing == all ? "Not imported yet." : (all - missing) + " of " + all + " files are there.");
    }

    private void importAssets() {
        if (!admin(assetsStatus)) {
            return;
        }
        String folder = maker.getValue();
        UI ui = UI.getCurrent();
        importAssets.setEnabled(false);
        assetsStatus.setText("Copying the files...");
        Thread t = new Thread(() -> {
            String result;
            try {
                CardAssets.Imported r = assets.importFrom(folder);
                result = r.copied() + " files copied." + listed("Not in that folder", r.missing()) + listed("Not taken", r.refused());
            } catch (IllegalArgumentException e) {
                result = e.getMessage();
            } catch (Exception e) {
                log.error("The card assets could not be imported", e);
                result = "The files could not be copied: " + e.getMessage();
            }
            String text = result;
            ui.access(() -> {
                assetsStatus.setText(text);
                importAssets.setEnabled(true);
                showAssets();
            });
        }, "card-assets");
        t.setDaemon(true);
        t.start();
    }

    private static String listed(String what, List<String> files) {
        return files.isEmpty() ? "" : "\n" + what + " (" + files.size() + "): " + String.join(", ", files.subList(0, Math.min(files.size(), 20)))
                + (files.size() > 20 ? " and " + (files.size() - 20) + " more" : "");
    }

    /** Whether the user is still an administrator, which can end while the page is open; else says so. */
    private boolean admin(HasText said) {
        try {
            guard.requireAdmin();
            return true;
        } catch (Exception e) {
            said.setText("Only administrators can do this.");
            return false;
        }
    }

    private void start() {
        if (!admin(status)) {
            return;
        }
        if (!images.download(cardIds)) {
            status.setText("A download is already running.");
        }
        show(images.progress());
    }

    private void show(Progress p) {
        int missing = images.missing(cardIds).size();
        count.setText((cardIds.size() - missing) + " of " + cardIds.size() + " images on disk" + (missing == 0
                ? "." : ", " + missing + " missing."));
        bar.setVisible(p.running());
        if (p.running()) {
            bar.setIndeterminate(p.total() == 0 || p.done() == 0);
            bar.setValue(p.total() == 0 ? 0 : (double) p.done() / p.total());
        }
        status.setText(p.message() == null ? "" : p.message() + (p.running() && p.total() > 0
                ? " (" + p.done() + " / " + p.total() + ")" : ""));
        download.setEnabled(!p.running() && missing > 0);
    }

    @Override
    protected void onAttach(AttachEvent attachEvent) {
        super.onAttach(attachEvent);
        UI ui = attachEvent.getUI();
        unlisten = images.listen(p -> ui.access(() -> show(p)));
        show(images.progress());
        unlistenArchive = archive.listen(p -> ui.access(() -> show(p)));
        show(archive.progress());
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        if (unlisten != null) {
            unlisten.run();
            unlisten = null;
        }
        if (unlistenArchive != null) {
            unlistenArchive.run();
            unlistenArchive = null;
        }
        super.onDetach(detachEvent);
    }
}
