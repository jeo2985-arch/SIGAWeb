package com.siga.web.controller;

import com.siga.web.service.PasswordRecoveryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class PasswordRecoveryController {
    private static final Logger log = LoggerFactory.getLogger(PasswordRecoveryController.class);
    private final PasswordRecoveryService recovery;

    public PasswordRecoveryController(PasswordRecoveryService recovery) { this.recovery = recovery; }

    @GetMapping("/recuperar-contrasena")
    public String solicitar() { return "recuperar-contrasena"; }

    @PostMapping("/recuperar-contrasena")
    public String enviar(@RequestParam String correo, Model model) {
        try { recovery.solicitar(correo); }
        catch (Exception ex) { log.error("Fallo de envío de recuperación de contraseña; revisar SMTP", ex); }
        model.addAttribute("enviado", true);
        return "recuperar-contrasena";
    }

    @GetMapping("/restablecer-contrasena")
    public String formulario(@RequestParam(defaultValue="") String token, Model model) {
        model.addAttribute("invalido", !recovery.valido(token));
        model.addAttribute("token", token);
        return "restablecer-contrasena";
    }

    @PostMapping("/restablecer-contrasena")
    public String actualizar(@RequestParam String token, @RequestParam String clave,
                             @RequestParam String confirmar, Model model) {
        model.addAttribute("token", token);
        if (!clave.equals(confirmar)) { model.addAttribute("error", "Las contraseñas no coinciden."); model.addAttribute("invalido", false); return "restablecer-contrasena"; }
        if (!recovery.contrasenaValida(clave)) { model.addAttribute("error", "Usa entre 10 y 128 caracteres, con una letra y un número."); model.addAttribute("invalido", false); return "restablecer-contrasena"; }
        if (recovery.restablecer(token, clave)) return "redirect:/login?reset=1";
        model.addAttribute("invalido", true);
        return "restablecer-contrasena";
    }
}
