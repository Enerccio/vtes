-- llm-vaadin-commons 1.0.0: resources is an ExtendableEntity (V3 of the platform's test migrations, V33 of Marginalia)
ALTER TABLE resources ADD COLUMN extendedContent blob;
ALTER TABLE resources ADD COLUMN _fulltext clob;
