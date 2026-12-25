package com.github.enerccio.vtes.app.products;

import com.github.enerccio.llm.commons.domain.service.CleanupService;
import com.github.enerccio.llm.commons.domain.service.TrashService;
import com.github.enerccio.llm.commons.domain.service.impl.OwnedServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

public class ProductServiceImpl extends OwnedServiceImpl<StoredProduct, ProductRepository> implements ProductService {

    private static final int NAME = 80;
    private static final int DESCRIPTION = 4_000;
    private static final Comparator<StoredProduct> BY_NAME = Comparator.comparing(StoredProduct::getName, String.CASE_INSENSITIVE_ORDER).thenComparing(StoredProduct::getId);

    @Autowired
    private TrashService trash;

    @Override
    @CommonTxReadOnly
    public List<StoredProduct> own() throws Exception {
        return getRepository().findAll(currentUser).stream().sorted(BY_NAME).toList();
    }

    @Override
    @CommonTxReadOnly
    public List<StoredProduct> shared() throws Exception {
        return getRepository().findShared().stream().filter(p -> !isMine(p)).sorted(BY_NAME).toList();
    }

    @Override
    @CommonTxReadOnly
    public StoredProduct own(String uuid) throws Exception {
        return uuid == null ? null : findForUser(uuid);
    }

    @Override
    @CommonTxReadOnly
    public StoredProduct visible(String uuid) throws Exception {
        StoredProduct p = uuid == null ? null : find(find(uuid));
        if (p == null || p.isDeleted() || p.getOwner() == null || p.getOwner().isDeleted() || !isMine(p) && !p.isShared()) {
            return null;
        }
        p.getOwner().getLogin(); // read while there is a session
        return p;
    }

    @Override
    @CommonTx
    public StoredProduct create(String name, String description, Contents contents) throws Exception {
        StoredProduct p = new StoredProduct();
        p.setName(name(name));
        p.setDescription(description(description));
        p.setContent(contents.checked().json());
        return save(p);
    }

    private static String name(String name) {
        String n = name == null ? "" : name.replaceAll("\\s+", " ").strip();
        if (n.isEmpty()) {
            throw new IllegalArgumentException("It needs a name.");
        }
        if (n.length() > NAME) {
            throw new IllegalArgumentException("The name is too long: at most " + NAME + " characters.");
        }
        return n;
    }

    private static String description(String text) {
        String d = text == null ? "" : text.strip();
        if (d.length() > DESCRIPTION) {
            throw new IllegalArgumentException("The description is too long: at most " + DESCRIPTION + " characters.");
        }
        return d.isEmpty() ? null : d;
    }

    @Override
    @CommonTx
    public StoredProduct describe(String uuid, String name, String description) throws Exception {
        StoredProduct p = mine(uuid);
        p.setName(name(name));
        p.setDescription(description(description));
        return save(p);
    }

    @Override
    @CommonTx
    public StoredProduct fill(String uuid, Contents contents) throws Exception {
        StoredProduct p = mine(uuid);
        p.setContent(contents.checked().json());
        return save(p);
    }

    @Override
    @CommonTx
    public StoredProduct share(String uuid, boolean shared) throws Exception {
        StoredProduct p = mine(uuid);
        p.setShared(shared);
        return save(p);
    }

    @Override
    @CommonTx
    public void trash(String uuid, boolean trashed) throws Exception {
        StoredProduct p = find(find(uuid));
        if (p == null || !isMine(p)) {
            throw new IllegalArgumentException("It is not there any more.");
        }
        if (trashed) {
            delete(p, false);
        } else {
            p.setDeleted(false);
            save(p);
        }
    }

    @Override
    @CommonTxReadOnly
    public List<StoredProduct> thrown() throws Exception {
        return getRepository().findDeleted(currentUser);
    }

    @Override
    @CommonTx
    public void remove(String uuid) throws Exception {
        StoredProduct p = find(find(uuid));
        if (p == null || !isMine(p) || !p.isDeleted()) {
            throw new IllegalArgumentException("It is not in your trash any more.");
        }
        TrashService.DeleteResult r = trash.deletePermanently(List.of(new CleanupService.EntityKey(StoredProduct.class, p.getId())));
        if (r.isBlocked()) {
            throw new IllegalStateException("something still needs it: " + String.join(", ", r.getBlocked().values().iterator().next()));
        }
    }

    private boolean isMine(StoredProduct p) {
        return p.getOwner() != null && Objects.equals(p.getOwner().getId(), currentUser.getId());
    }

    private StoredProduct mine(String uuid) throws Exception {
        StoredProduct p = own(uuid);
        if (p == null) {
            throw new IllegalArgumentException("It is not there any more, or it is not yours.");
        }
        return p;
    }
}
