package com.github.enerccio.vtes.app.decks;

import com.github.enerccio.llm.commons.domain.security.model.User;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.context.support.GenericXmlApplicationContext;
import org.springframework.context.support.SimpleThreadScope;

import java.nio.file.Path;
import java.util.List;

/** The app's own Spring context on a data folder of a test, with one session: the test's thread. */
public final class AppContext implements AutoCloseable {

    final GenericXmlApplicationContext spring = new GenericXmlApplicationContext();

    public AppContext(Path data) {
        System.setProperty("vtes.data", data.toString());
        spring.load("classpath:META-INF/spring/application-config.xml");
        // the last of the post processors: the app's own scope of the session needs a servlet container
        spring.registerBeanDefinition("testScopes", BeanDefinitionBuilder.genericBeanDefinition(BeanFactoryPostProcessor.class,
                () -> factory -> List.of("session", "request").forEach(s -> factory.registerScope(s, new SimpleThreadScope()))).getBeanDefinition());
        spring.refresh();
    }

    public <T> T bean(Class<T> type) {
        return spring.getBean(type);
    }

    public <T> T named(String name, Class<T> type) {
        return spring.getBean(name, type);
    }

    /** The session is this user's from here on. */
    public void as(User u) {
        User session = spring.getBean("user", User.class);
        session.setId(u.getId());
        session.setLogin(u.getLogin());
    }

    @Override
    public void close() {
        System.clearProperty("vtes.data");
        spring.close();
    }
}
