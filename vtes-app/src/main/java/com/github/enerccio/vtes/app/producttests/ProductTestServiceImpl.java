package com.github.enerccio.vtes.app.producttests;

import com.github.enerccio.llm.commons.domain.service.impl.OwnedServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.vtes.bots.draft.ProductReport;

import java.util.Comparator;
import java.util.Date;
import java.util.List;

public class ProductTestServiceImpl extends OwnedServiceImpl<StoredProductTest, ProductTestRepository> implements ProductTestService {

    @Override
    @CommonTxReadOnly
    public List<StoredProductTest> own() throws Exception {
        return getRepository().findAll(currentUser).stream().sorted(Comparator.comparing(StoredProductTest::getId).reversed()).toList();
    }

    @Override
    @CommonTxReadOnly
    public StoredProductTest own(String uuid) throws Exception {
        return uuid == null ? null : findForUser(uuid);
    }

    @Override
    @CommonTx
    public StoredProductTest create(String product, String name, int runs, TestSheet sheet) throws Exception {
        StoredProductTest t = new StoredProductTest();
        t.setProduct(product);
        t.setName(name);
        t.setRuns(runs);
        t.sheet(sheet);
        return save(t);
    }

    @Override
    @CommonTx
    public void more(String uuid, int runs) throws Exception {
        StoredProductTest t = mine(uuid);
        t.setRuns(runs);
        save(t);
    }

    @Override
    @CommonTx
    public void remove(String uuid) throws Exception {
        delete(mine(uuid), true);
    }

    private StoredProductTest mine(String uuid) throws Exception {
        StoredProductTest t = own(uuid);
        if (t == null) {
            throw new IllegalArgumentException("The test is not there any more, or it is not yours.");
        }
        return t;
    }

    @Override
    @CommonTx
    public void keep(String uuid, StoredProductTest.State state, int done, ProductReport report, String problem) throws Exception {
        Long id = getRepository().find(uuid);
        StoredProductTest t = id == null ? null : getRepository().find(id);
        if (t == null) {
            return;
        }
        t.setState(state);
        t.setDone(done);
        t.setProblem(problem);
        if (report != null) {
            t.report(report);
        }
        t.setEnded(state == StoredProductTest.State.RUNNING ? null : new Date());
        getRepository().save(t);
    }

    @Override
    @CommonTxReadOnly
    public List<StoredProductTest> running() throws Exception {
        return getRepository().findRunning();
    }

    @Override
    @CommonTxReadOnly
    public List<String> old(Long user, int kept) throws Exception {
        return getRepository().findFinished(user).stream().skip(kept).map(StoredProductTest::getUuid).toList();
    }

    @Override
    @CommonTxReadOnly
    public List<String> uuids() throws Exception {
        return getRepository().uuids();
    }
}
