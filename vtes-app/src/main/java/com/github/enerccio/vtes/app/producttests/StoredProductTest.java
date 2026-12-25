package com.github.enerccio.vtes.app.producttests;

import com.github.enerccio.llm.commons.domain.model.OwnedEntity;
import com.github.enerccio.vtes.bots.draft.ProductReport;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.util.Date;

/** A user's test of a product for drafts: only they see it. */
@Entity
@Table(name = "product_tests")
public class StoredProductTest extends OwnedEntity {

    public enum State {
        /** Being played, or waiting for its turn. */
        RUNNING,
        /** Stopped by its user or by an error; it can be carried on. */
        STOPPED,
        FINISHED
    }

    /** The product's id ({@link com.github.enerccio.vtes.app.products.Products}); it may have changed since, or be gone. */
    @Column(nullable = false)
    private String product;

    /** The product's name then. */
    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private State state = State.RUNNING;

    /** When it was finished or stopped last, null before. */
    @Column
    private Date ended;

    /** How many runs were asked for. */
    @Column(nullable = false)
    private int runs;

    /** How many were played when this was last kept. */
    @Column(nullable = false)
    private int done;

    /** Why it was stopped, for people, or null. */
    @Lob
    private String problem;

    @Lob
    @Column(nullable = false)
    private String sheet;

    /** {@link ProductReport} of the runs there are, null before there are any. */
    @Lob
    private String report;

    public String getProduct() {
        return product;
    }

    void setProduct(String product) {
        this.product = product;
    }

    public String getName() {
        return name;
    }

    void setName(String name) {
        this.name = name;
    }

    public State getState() {
        return state;
    }

    void setState(State state) {
        this.state = state;
    }

    public Date getEnded() {
        return ended;
    }

    void setEnded(Date ended) {
        this.ended = ended;
    }

    public int getRuns() {
        return runs;
    }

    void setRuns(int runs) {
        this.runs = runs;
    }

    public int getDone() {
        return done;
    }

    void setDone(int done) {
        this.done = done;
    }

    public String getProblem() {
        return problem;
    }

    void setProblem(String problem) {
        this.problem = problem;
    }

    public TestSheet sheet() {
        return TestSheet.read(sheet, TestSheet.class);
    }

    void sheet(TestSheet of) {
        this.sheet = TestSheet.write(of);
    }

    public ProductReport report() {
        return report == null ? null : TestSheet.read(report, ProductReport.class);
    }

    void report(ProductReport of) {
        this.report = of == null ? null : TestSheet.write(of);
    }
}
