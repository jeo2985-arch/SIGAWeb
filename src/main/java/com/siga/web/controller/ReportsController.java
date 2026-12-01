package com.siga.web.controller;
import com.siga.web.service.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
@Controller
@RequestMapping("/reportes")
public class ReportsController {
 private final CrudService crud;private final Access access;
 private final List<String> names=List.of("vw_EstadoCuenta","vw_AlertasExamenHoy","vw_EstudiantesMatriculados","vw_ReporteCalificaciones","vw_ResumenPagos");
 public ReportsController(CrudService crud,Access access){this.crud=crud;this.access=access;}
 private void permit(Authentication a,String name){if(!names.contains(name))throw new IllegalArgumentException("Vista no autorizada");if(name.equals("vw_ResumenPagos")||name.equals("vw_EstadoCuenta"))access.require(a,"ADMINISTRADOR","TESORERIA","DIRECTOR");else access.require(a,"ADMINISTRADOR","DIRECTOR","SECRETARIA","TESORERIA");}
 @GetMapping public String home(Model model,Authentication auth){access.require(auth,"ADMINISTRADOR","DIRECTOR","SECRETARIA","TESORERIA");model.addAttribute("views",names);model.addAttribute("roles",access.roles(auth));return "reports";}
 @GetMapping("/{view}") public String report(@PathVariable String view,Authentication auth,Model model){permit(auth,view);model.addAttribute("view",view);model.addAttribute("rows",crud.report(view));return "report";}
 @GetMapping(value="/{view}/csv",produces="text/csv") public ResponseEntity<byte[]> csv(@PathVariable String view,Authentication auth){permit(auth,view);var rows=crud.report(view);var s=new StringBuilder("\uFEFF");if(!rows.isEmpty()) {s.append(String.join(",",rows.get(0).keySet())).append("\n");for(var row:rows){boolean first=true;for(var v:row.values()){if(!first)s.append(',');first=false;String x=v==null?"":v.toString();s.append('"').append(x.replace("\"","\"\"")).append('"');}s.append("\n");}}
  return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+view+".csv\"").body(s.toString().getBytes(StandardCharsets.UTF_8));}
}
