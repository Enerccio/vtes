package com.github.enerccio.vtes.app.ui.cards;

import com.github.enerccio.vtes.app.cards.CardFile;
import com.github.enerccio.vtes.app.cards.CustomCardImages;
import com.github.enerccio.vtes.app.cards.CustomCardService.Own;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.UploadHandler;

/** Makes a new card of the file that "Export" gave ({@link CardFile}). */
class CardImportDialog extends Dialog {

    private final Div problem = new Div();

    CardImportDialog(CustomCardImages images) {
        setHeaderTitle("Import a card");
        setWidth("min(36em, 95vw)");
        problem.addClassName("deck-problem");
        Upload upload = new Upload();
        upload.setUploadHandler(UploadHandler.inMemory((metadata, bytes) -> {
            read(images, bytes);
            upload.clearFileList(); // one that was refused doesn't stand in the way of the next
        }));
        upload.setMaxFiles(1);
        upload.setMaxFileSize(CardFile.BYTES);
        upload.setAcceptedFileTypes(".zip");
        upload.setWidthFull();
        upload.addFileRejectedListener(e -> problem.setText(e.getErrorMessage()));
        add(new Div("The file that \u201cExport\u201d on a card's page gives. It becomes a new card of yours, not published yet, whatever number it had."), upload, problem);
        getFooter().add(new Button("Cancel", e -> close()));
    }

    private void read(CustomCardImages images, byte[] bytes) {
        problem.setText("");
        CardEditView.run("imported", () -> {
            Own made;
            try {
                made = images.read(bytes);
            } catch (IllegalArgumentException e) {
                problem.setText(e.getMessage());
                return;
            }
            close();
            getUI().ifPresent(ui -> ui.navigate("cards/" + made.card().getUuid()));
        });
    }
}
