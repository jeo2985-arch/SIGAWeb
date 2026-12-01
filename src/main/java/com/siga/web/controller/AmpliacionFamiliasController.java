package com.siga.web.controller;

import com.siga.web.service.Access;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/ampliacion/familias")
public class AmpliacionFamiliasController {
 private final JdbcTemplate db;private final Access access;
 public AmpliacionFamiliasController(JdbcTemplate db,Access access){this.db=db;this.access=access;}
 @GetMapping public String ver(Authentication a,Model m){access.require(a,"ADMINISTRADOR","SECRETARIA","ENCARGADO");
  if(access.has(a,"ENCARGADO")&&!access.has(a,"ADMINISTRADOR","SECRETARIA")){
   m.addAttribute("familia",db.queryForList("SELECT e.EstudianteId,e.CodigoEstudiante,e.Nombres,e.Apellidos FROM dbo.EncargadosEstudiantes ee JOIN dbo.Estudiantes e ON e.EstudianteId=ee.EstudianteId WHERE ee.UsuarioId=?",access.userId(a)));
  }else{
   m.addAttribute("familia",db.queryForList("SELECT TOP 100 ee.UsuarioId,e.EstudianteId,e.CodigoEstudiante,e.Nombres,e.Apellidos FROM dbo.EncargadosEstudiantes ee JOIN dbo.Estudiantes e ON e.EstudianteId=ee.EstudianteId ORDER BY e.Apellidos"));
  }
  return "ampliacion-familias";
 }
 @PostMapping("/vincular")public String vincular(Authentication a,@RequestParam int usuarioId,@RequestParam int estudianteId,RedirectAttributes flash){access.require(a,"ADMINISTRADOR","SECRETARIA");
  int rol=db.queryForObject("SELECT COUNT(*) FROM dbo.UsuarioRoles ur JOIN dbo.Roles r ON r.RolId=ur.RolId WHERE ur.UsuarioId=? AND r.Nombre=N'ENCARGADO'",Integer.class,usuarioId);
  if(rol==0)throw new IllegalArgumentException("El usuario no tiene el rol ENCARGADO");
  db.update("INSERT INTO dbo.EncargadosEstudiantes(UsuarioId,EstudianteId,AutorizadoPor) SELECT ?,?,? WHERE NOT EXISTS(SELECT 1 FROM dbo.EncargadosEstudiantes WHERE UsuarioId=? AND EstudianteId=?)",usuarioId,estudianteId,access.userId(a),usuarioId,estudianteId);
  flash.addFlashAttribute("ok","Vínculo guardado");return "redirect:/ampliacion/familias";}
}
