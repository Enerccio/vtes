package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.Look;
import com.github.enerccio.vtes.app.cards.draw.Frames;
import com.vaadin.flow.component.HasValue;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Input;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.notification.Notification;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.server.streams.UploadHandler;

import java.util.List;
import java.util.function.Consumer;

/** What only the picture of a card needs: its art and the part of it that is shown, the flavour text, sizes and colours. */
class LookPanel extends Div {

    private static final int FILE = 20_000_000;

    private final Consumer<Look> changed;
    private final Consumer<byte[]> art;
    private final CropField crop;
    private final Div cropping = new Div();
    private final Button remove = new Button("Remove the picture", VaadinIcon.TRASH.create());
    private final TextArea flavor = new TextArea("Flavour text");
    private final TextField artist = new TextField("Artist");
    private final IntegerField textSize = size("Text size", Look.LEAST_TEXT, Look.MOST_TEXT);
    private final IntegerField nameSize = size("Name size", Look.LEAST_NAME, Look.MOST_NAME);
    private final Select<Look.Align> align = new Select<>();
    private final ComboBox<String> frame = new ComboBox<>("Frame");
    private final TextField copyright = new TextField("Bottom line");
    private final Checkbox coloured = new Checkbox("Coloured border");
    private final Input colour = new Input();

    private Look now = Look.DEFAULT;
    private String shown;
    private boolean filling;

    /**
     * @param changed told the look the user made
     * @param art     told the file the user sent, null to take the art away
     */
    LookPanel(Consumer<Look> changed, Consumer<byte[]> art) {
        this.changed = changed;
        this.art = art;
        addClassName("look-panel");
        crop = new CropField(c -> {
            now = now.crop(c);
            changed.accept(now);
        });
        Button middle = new Button("The middle", e -> {
            crop.crop(null);
            now = now.crop(null);
            changed.accept(now);
        });
        middle.setTooltipText("As large a part of the picture as fits the card, from its middle");
        middle.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        remove.addThemeVariants(ButtonVariant.TERTIARY, ButtonVariant.SMALL);
        remove.addClickListener(e -> art.accept(null));
        Div hint = new Div("Drag the picture to choose what the card shows.");
        hint.addClassName("deck-facts");
        cropping.add(hint, crop, new Div(middle, remove));
        cropping.setVisible(false);
        Upload upload = new Upload(UploadHandler.inMemory((metadata, bytes) -> {
            getUI().ifPresent(ui -> ui.access(() -> art.accept(bytes)));
        }));
        upload.setMaxFiles(1);
        upload.setMaxFileSize(FILE);
        upload.setAcceptedFileTypes("image/jpeg", "image/png", ".jpg", ".jpeg", ".png");
        upload.setUploadButton(new Button("Choose a picture", VaadinIcon.PICTURE.create()));
        upload.setDropAllowed(true);
        upload.setWidthFull();
        upload.addAllFinishedListener(e -> upload.clearFileList());
        upload.addFileRejectedListener(e -> Notification.show(e.getErrorMessage()));

        flavor.setMaxLength(500);
        flavor.setValueChangeMode(ValueChangeMode.EAGER);
        artist.setMaxLength(80);
        artist.setValueChangeMode(ValueChangeMode.EAGER);
        copyright.setMaxLength(80);
        copyright.setValueChangeMode(ValueChangeMode.EAGER);
        copyright.setPlaceholder(Look.COPYRIGHT + ", by you");
        align.setLabel("Text stands");
        align.setItems(Look.Align.values());
        align.setEmptySelectionAllowed(true);
        align.setEmptySelectionCaption("as on official cards");
        align.setItemLabelGenerator(a -> a == null ? "as on official cards" : a == Look.Align.LEFT ? "to the left" : "in the middle");
        frame.setItems(Frames.known());
        frame.setPlaceholder("the card's own");
        frame.setClearButtonVisible(true);
        colour.setType("color");
        colour.getElement().setAttribute("aria-label", "Colour of the border");
        for (HasValue<?, ?> f : List.<HasValue<?, ?>>of(flavor, artist, textSize, nameSize, align, frame, copyright, coloured, colour)) {
            f.addValueChangeListener(e -> {
                if (!filling && e.isFromClient()) {
                    colour.setVisible(coloured.getValue());
                    look();
                }
            });
        }
        flavor.addClassName("wide");
        copyright.addClassName("wide");
        Div often = new Div(flavor, artist);
        often.addClassName("trait-fields");
        Div border = new Div(coloured, colour);
        border.addClassName("look-border");
        Div seldom = new Div(textSize, nameSize, align, frame, copyright, border);
        seldom.addClassName("trait-fields");
        Details more = new Details("Sizes, frame and border", seldom);
        more.setWidthFull();
        add(cropping, upload, often, more);
    }

    private void look() {
        try {
            now = new Look(frame.getValue(), now.crop(), flavor.getValue(), artist.getValue(), copyright.getValue(),
                    coloured.getValue() ? colour.getValue() == null || colour.getValue().isEmpty() ? "#8a0303" : colour.getValue() : null,
                    textSize.getValue() == null ? null : textSize.getValue().doubleValue(), align.getValue(), nameSize.getValue());
        } catch (IllegalArgumentException e) {
            Notification.show(e.getMessage());
            return;
        }
        changed.accept(now);
    }

    void show(Look l) {
        filling = true;
        now = l;
        flavor.setValue(text(l.flavor()));
        artist.setValue(text(l.artist()));
        copyright.setValue(text(l.copyright()));
        textSize.setValue(l.textSize() == null ? null : (int) Math.round(l.textSize()));
        nameSize.setValue(l.nameSize());
        align.setValue(l.align());
        frame.setValue(l.frame());
        coloured.setValue(l.border() != null);
        colour.setValue(l.border() == null ? "#8a0303" : l.border());
        colour.setVisible(l.border() != null);
        crop.crop(l.crop());
        filling = false;
    }

    /** @param address of the whole art, null when there is none */
    void art(String address, double ratio) {
        String now = address + " " + ratio;
        if (now.equals(shown)) {
            return;
        }
        shown = now;
        cropping.setVisible(address != null);
        if (address != null) {
            crop.show(address, ratio, this.now.crop());
        }
    }

    private static String text(String s) {
        return s == null ? "" : s;
    }

    private static IntegerField size(String label, int least, int most) {
        IntegerField f = new IntegerField(label);
        f.setMin(least);
        f.setMax(most);
        f.setStepButtonsVisible(true);
        f.setPlaceholder("largest that fits");
        f.setClearButtonVisible(true);
        f.setValueChangeMode(ValueChangeMode.EAGER);
        return f;
    }
}
