package com.github.enerccio.vtes.app.ui.home;

import com.github.enerccio.vtes.app.images.CardImages;
import com.github.enerccio.vtes.app.images.CardImages.Progress;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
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

import java.util.List;

/**
 * Administration (administrators only). Card images: how many of the scripted cards' images are on disk, and a
 * download of the missing ones from KRCG, in the background with its progress pushed to the page.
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
        add(new H2("Administration"), section);
        show(images.progress());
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
    }

    @Override
    protected void onDetach(DetachEvent detachEvent) {
        if (unlisten != null) {
            unlisten.run();
            unlisten = null;
        }
        super.onDetach(detachEvent);
    }
}
