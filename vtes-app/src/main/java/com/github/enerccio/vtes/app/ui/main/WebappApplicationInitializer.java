package com.github.enerccio.vtes.app.ui.main;

import com.github.enerccio.llm.commons.bound.SessionCookie;
import com.github.enerccio.llm.commons.bound.SessionTrackingListener;
import com.github.enerccio.llm.commons.ui.main.HealthServlet;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import org.jspecify.annotations.NonNull;
import org.springframework.web.WebApplicationInitializer;
import org.springframework.web.context.ContextLoaderListener;
import org.springframework.web.context.request.RequestContextListener;
import org.springframework.web.context.support.XmlWebApplicationContext;

/**
 * Starts the Spring context of the app (META-INF/spring/application-config.xml), as the platform's applications do, and the servlets
 * of the health check, the card images, the editor's hints and the decks shown by a link beside Vaadin's.
 */
public class WebappApplicationInitializer implements WebApplicationInitializer {

    @Override
    public void onStartup(@NonNull ServletContext servletContext) throws ServletException {
        System.setProperty("vaadin.copilot.enable", "false");
        // JSESSIONID unless VTES_SESSION_COOKIE (vtes.session-cookie) names another one (two applications on one host)
        SessionCookie.configure(servletContext, null);
        XmlWebApplicationContext rootContext = new XmlWebApplicationContext();
        rootContext.setConfigLocations("classpath:META-INF/spring/application-config.xml");
        servletContext.addListener(new ContextLoaderListener(rootContext));
        servletContext.addListener(new RequestContextListener());
        servletContext.addListener(new SessionTrackingListener(rootContext));
        // /health for Docker's health check and monitoring: no login, and nothing told but whether the app and its database answer
        servletContext.addServlet("HealthServlet", new HealthServlet()).addMapping(HealthServlet.PATH);
        servletContext.addServlet("CardImageServlet", new CardImageServlet()).addMapping(CardImageServlet.PATH);
        servletContext.addServlet("ScriptHintServlet", new ScriptHintServlet()).addMapping(ScriptHintServlet.PATH);
        servletContext.addServlet("LinkedDeckServlet", new LinkedDeckServlet()).addMapping(LinkedDeckServlet.PATH);
    }
}
