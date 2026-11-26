package com.github.enerccio.vtes.app.ui.main;

import com.vaadin.flow.server.VaadinServlet;
import jakarta.servlet.annotation.WebInitParam;
import jakarta.servlet.annotation.WebServlet;
import org.springframework.beans.factory.annotation.Configurable;

@WebServlet(urlPatterns = "/*", name = "VtesServlet", asyncSupported = true, loadOnStartup = 1,
        initParams = {@WebInitParam(name = "com.vaadin.safeUrlSchemes", value = "*")})
@Configurable
public class VtesServlet extends VaadinServlet {
}
