package com.siga.web.controller;
import com.siga.web.service.*;
import java.util.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
@Controller
@RequestMapping("/modulo")
public class CrudController {
 private final CrudService crud; private final Access access; private final com.siga.web.service.FormOptionsService options;
 public CrudController(CrudService c,Access a,com.siga.web.service.FormOptionsService options){crud=c;access=a;this.options=options;}
 private boolean canEdit(String table,Authentication a){if(!crud.module(table).editable())return false; if(Set.of("ConceptosCobro","CuentasPorCobrar").contains(table))return access.has(a,"ADMINISTRADOR","TESORERIA");return access.has(a,"ADMINISTRADOR","SECRETARIA");}
 private void check(String table,Authentication a){if(!crud.module(table).permits(access.roles(a)))throw new AccessDeniedException("No autorizado");}
 @GetMapping("/{table}") public String list(@PathVariable String table,Model model,Authentication auth){check(table,auth);model.addAttribute("module",crud.module(table));model.addAttribute("table",table);model.addAttribute("rows",crud.list(table));model.addAttribute("displayRows",options.displayRows(table,crud.list(table)));model.addAttribute("fields",crud.fields(table));model.addAttribute("canEdit",canEdit(table,auth));return "list";}
 @GetMapping("/{table}/nuevo")
 public String create(@PathVariable String table, Model model, Authentication auth) {
     // Administrador y Tesorería comparten el formulario especializado.
     if ("CuentasPorCobrar".equals(table)) {
         check(table, auth);
         if (!canEdit(table, auth)) throw new AccessDeniedException("Solo consulta");
         return "redirect:/tesoreria/cuentas/nueva";
     }
     return form(table, null, model, auth);
 }
 @GetMapping("/{table}/{id}/editar") public String edit(@PathVariable String table,@PathVariable Long id,Model model,Authentication auth){return form(table,id,model,auth);}
 private String form(String table,Long id,Model model,Authentication auth){check(table,auth);if(!canEdit(table,auth))throw new AccessDeniedException("Solo consulta");model.addAttribute("module",crud.module(table));model.addAttribute("table",table);model.addAttribute("id",id);model.addAttribute("fields",crud.fields(table));model.addAttribute("record",id==null?Map.of():crud.get(table,id));model.addAttribute("options",options.forTable(table));model.addAttribute("requiredFields",options.requiredFields(table));return "form";}
 @PostMapping("/{table}/guardar") public String save(@PathVariable String table,@RequestParam Map<String,String> values,Authentication auth,RedirectAttributes flash){check(table,auth);if(!canEdit(table,auth))throw new AccessDeniedException("Solo consulta");Long id=values.containsKey("_id")&&!values.get("_id").isBlank()?Long.valueOf(values.remove("_id")):null;try{options.validate(table,values);crud.save(table,id,values);flash.addFlashAttribute("ok","Registro guardado");}catch(Exception ex){flash.addFlashAttribute("error","No se guardó: "+(ex.getCause()!=null?ex.getCause().getMessage():ex.getMessage()));}return "redirect:/modulo/"+table;}
}
