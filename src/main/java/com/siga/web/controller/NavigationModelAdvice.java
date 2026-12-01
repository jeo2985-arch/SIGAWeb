package com.siga.web.controller;

import com.siga.web.service.Access;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.ui.Model;

/** Datos de navegación disponibles en todas las páginas Thymeleaf. */
@ControllerAdvice(annotations = Controller.class)
public class NavigationModelAdvice {
    private final Access access;
    public NavigationModelAdvice(Access access) { this.access = access; }
    @ModelAttribute
    public void navigation(Model model, Authentication auth) {
        model.addAttribute("navRoles", access.roles(auth));
    }
}
