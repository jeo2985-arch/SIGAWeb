package com.siga.web.controller;
import com.siga.web.service.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
@Controller
public class MainController {
 private final Modules modules;private final CrudService crud;private final Access access;
 public MainController(Modules m,CrudService c,Access a){modules=m;crud=c;access=a;}
 @GetMapping("/login") public String login(){return "login";}
 @GetMapping("/") public String index(Model model,Authentication auth){if(!access.has(auth,"ADMINISTRADOR")) return "redirect:/inicio";model.addAttribute("modules",modules.all().stream().filter(m->m.permits(access.roles(auth))).toList());model.addAttribute("roles",access.roles(auth));model.addAttribute("stats",access.has(auth,"ADMINISTRADOR","DIRECTOR","SECRETARIA","TESORERIA") ? crud.summary() : java.util.Map.of());return "home";}
}
