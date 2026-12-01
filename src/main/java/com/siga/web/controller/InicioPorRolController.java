
package com.siga.web.controller;

import com.siga.web.service.Access;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class InicioPorRolController {

    private final Access access;

    public InicioPorRolController(Access access) {
        this.access = access;
    }

    @GetMapping("/inicio")
    public String inicio(Authentication auth) {

        if (auth == null || !auth.isAuthenticated()) {
            return "redirect:/login";
        }

        if (access.has(auth, "ADMINISTRADOR")) {
            return "redirect:/";
        }

        if (access.has(auth, "DIRECTOR")) {
            return "redirect:/direccion";
        }

        if (access.has(auth, "DOCENTE")) {
            return "redirect:/docencia/resumen";
        }

        if (access.has(auth, "SECRETARIA")) {
            return "redirect:/secretaria/resumen";
        }

        if (access.has(auth, "TESORERIA")) {
            return "redirect:/tesoreria/resumen";
        }

        if (access.has(auth, "ESTUDIANTE")) {
            return "redirect:/portal";
        }

        return "redirect:/login";
    }
}
