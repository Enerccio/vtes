package com.github.enerccio.vtes.app.products;

import com.github.enerccio.llm.commons.domain.service.OwnedService;

import java.util.List;

/**
 * The users' products for drafts. Only its owner changes one; a shared one can be seen and copied by all. What a user can't do is refused with an
 * {@link IllegalArgumentException} whose text is for people.
 */
public interface ProductService extends OwnedService<StoredProduct, ProductRepository> {

    /** The products of the current user, by name. */
    List<StoredProduct> own() throws Exception;

    /** The products other users share, by name; with their owners. */
    List<StoredProduct> shared() throws Exception;

    /** A product of the current user, null for any other. */
    StoredProduct own(String uuid) throws Exception;

    /** The product behind a link: the current user's own, or a shared one; null for any other. */
    StoredProduct visible(String uuid) throws Exception;

    StoredProduct create(String name, String description, Contents contents) throws Exception;

    StoredProduct describe(String uuid, String name, String description) throws Exception;

    /** Changes what is in it. */
    StoredProduct fill(String uuid, Contents contents) throws Exception;

    /** Lets every user see it, or no longer. */
    StoredProduct share(String uuid, boolean shared) throws Exception;

    /** Puts a product of the current user in the trash, or takes it out again. */
    void trash(String uuid, boolean trashed) throws Exception;

    /** The products of the current user that are in the trash, the last deleted first. */
    List<StoredProduct> thrown() throws Exception;

    /** Removes a product of the current user that is in the trash for good. */
    void remove(String uuid) throws Exception;
}
