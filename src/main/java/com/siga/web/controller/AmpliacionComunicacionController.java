package com.siga.web.controller;

import com.siga.web.service.Access;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/ampliacion/comunicacion")
public class AmpliacionComunicacionController {
 private final JdbcTemplate db; private final Access access;
 public AmpliacionComunicacionController(JdbcTemplate db,Access access){this.db=db;this.access=access;}
 @GetMapping
 public String ver(Authentication a,Model m){
  access.require(a,"ADMINISTRADOR","DIRECTOR","SECRETARIA","DOCENTE","ESTUDIANTE","ENCARGADO");
  m.addAttribute("esEstudiante",access.has(a,"ESTUDIANTE"));
  String dest=access.has(a,"ESTUDIANTE")?"ESTUDIANTE":access.has(a,"DOCENTE")?"DOCENTE":access.has(a,"ENCARGADO")?"ENCARGADO":"TODOS";
  m.addAttribute("avisos",db.queryForList("SELECT Titulo,Mensaje,PublicadoEn FROM dbo.AvisosInstitucionales WHERE Activo=1 AND (Destino=N'TODOS' OR Destino=?) ORDER BY AvisoId DESC",dest));
  if(access.has(a,"ESTUDIANTE"))m.addAttribute("solicitudes",db.queryForList("SELECT s.* FROM dbo.SolicitudesDocumentos s JOIN dbo.Estudiantes e ON e.EstudianteId=s.EstudianteId WHERE e.UsuarioId=? ORDER BY s.SolicitudId DESC",access.userId(a)));
  else if(access.has(a,"ADMINISTRADOR","SECRETARIA","DIRECTOR"))m.addAttribute("solicitudes",db.queryForList("SELECT TOP 80 s.*,e.Nombres,e.Apellidos FROM dbo.SolicitudesDocumentos s JOIN dbo.Estudiantes e ON e.EstudianteId=s.EstudianteId ORDER BY s.SolicitudId DESC"));
  return "ampliacion-comunicacion";
 }
 @PostMapping("/solicitar")
 public String solicitar(Authentication a,@RequestParam String tipo,RedirectAttributes flash){access.require(a,"ESTUDIANTE");if(!java.util.Set.of("CONSTANCIA_ESTUDIOS","CONSTANCIA_MATRICULA","CERTIFICACION").contains(tipo))throw new IllegalArgumentException("Documento inválido");
  var ids=db.queryForList("SELECT EstudianteId FROM dbo.Estudiantes WHERE UsuarioId=?",Integer.class,access.userId(a));if(ids.size()!=1)throw new IllegalArgumentException("Estudiante no vinculado");
  db.update("INSERT INTO dbo.SolicitudesDocumentos(EstudianteId,Tipo) VALUES(?,?)",ids.get(0),tipo);flash.addFlashAttribute("ok","Solicitud creada");return "redirect:/ampliacion/comunicacion";
 }
 @PostMapping("/solicitud/{id}")
 public String estado(Authentication a,@PathVariable long id,@RequestParam String estado,RedirectAttributes flash){access.require(a,"ADMINISTRADOR","SECRETARIA","DIRECTOR");if(!java.util.Set.of("PENDIENTE","EN_PROCESO","ENTREGADO","RECHAZADO").contains(estado))throw new IllegalArgumentException("Estado inválido");db.update("UPDATE dbo.SolicitudesDocumentos SET Estado=? WHERE SolicitudId=?",estado,id);flash.addFlashAttribute("ok","Solicitud actualizada");return "redirect:/ampliacion/comunicacion";}
}
