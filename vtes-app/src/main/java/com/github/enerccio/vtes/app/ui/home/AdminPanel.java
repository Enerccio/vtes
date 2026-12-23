package com.github.enerccio.vtes.app.ui.home;

import com.github.enerccio.vtes.app.images.CardImages;
import com.github.enerccio.vtes.app.images.CardImages.Progress;
import com.github.enerccio.vtes.app.suggestions.WinningDeckArchive;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Administration (administrators only). Card images: how many of the scripted cards' images are on disk, and a
 * download of the missing ones from KRCG, in the background with its progress pushed to the page. The archive of winning decks,
 * which the suggestions for a deck come from, likewise.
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
        archive.download();
        show(archive.progress());
    });
    private Runnable unlistenArchive;

    public AdminPanel(List<Integer> cardIds) {
        this.cardIds = List.copyOf(cardIds);
        setPadding(false);
        setWidthFull();
        download.addThemeVariants(ButtonVariant.PRIMARY);
        bar.setWidth("24em");
        Div section = new Div(new H3("Card images"),
                new Paragraph("The images of the scripted cards, from KRCG (static.krcg.org), kept in "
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
        add(new H2("Administration"), section, decks);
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

    private void start() {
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
