package com.siga.web.controller;

import com.siga.web.service.Access;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/ampliacion/horarios")
public class AmpliacionHorariosController {
 private final JdbcTemplate db;private final Access access;
 public AmpliacionHorariosController(JdbcTemplate db,Access access){this.db=db;this.access=access;}
 @GetMapping public String ver(Authentication a,Model m){access.require(a,"ADMINISTRADOR","DIRECTOR","SECRETARIA");
  m.addAttribute("clases",db.queryForList("SELECT ad.AsignacionId,d.Nombres+' '+d.Apellidos Docente,asi.Nombre Asignatura,c.Nombre Curso,s.Nombre Seccion FROM dbo.AsignacionesDocentes ad JOIN dbo.Docentes d ON d.DocenteId=ad.DocenteId JOIN dbo.Asignaturas asi ON asi.AsignaturaId=ad.AsignaturaId JOIN dbo.Secciones s ON s.SeccionId=ad.SeccionId JOIN dbo.Cursos c ON c.CursoId=s.CursoId ORDER BY c.Nombre,s.Nombre"));
  m.addAttribute("horarios",db.queryForList("SELECT h.HorarioId,h.Dia,h.Inicio,h.Fin,d.Nombres+' '+d.Apellidos Docente,asi.Nombre Asignatura,c.Nombre Curso,s.Nombre Seccion FROM dbo.HorariosDocentes h JOIN dbo.AsignacionesDocentes ad ON ad.AsignacionId=h.AsignacionId JOIN dbo.Docentes d ON d.DocenteId=ad.DocenteId JOIN dbo.Asignaturas asi ON asi.AsignaturaId=ad.AsignaturaId JOIN dbo.Secciones s ON s.SeccionId=ad.SeccionId JOIN dbo.Cursos c ON c.CursoId=s.CursoId ORDER BY h.Dia,h.Inicio"));return "ampliacion-horarios";}
 @PostMapping public String agregar(Authentication a,@RequestParam long asignacionId,@RequestParam int dia,@RequestParam String inicio,@RequestParam String fin,RedirectAttributes flash){access.require(a,"ADMINISTRADOR","DIRECTOR");
  if(dia<1||dia>7)throw new IllegalArgumentException("Día inválido");java.time.LocalTime i=java.time.LocalTime.parse(inicio),f=java.time.LocalTime.parse(fin);if(!f.isAfter(i))throw new IllegalArgumentException("Horario inválido");
  // Bloquear conflictos de docente o sección. Para alta concurrencia añadir bloqueo serializable.
  int conflictos=db.queryForObject("SELECT COUNT(*) FROM dbo.HorariosDocentes h JOIN dbo.AsignacionesDocentes a1 ON a1.AsignacionId=h.AsignacionId JOIN dbo.AsignacionesDocentes a2 ON a2.AsignacionId=? WHERE h.Dia=? AND h.Inicio<? AND h.Fin>? AND (a1.DocenteId=a2.DocenteId OR a1.SeccionId=a2.SeccionId)",Integer.class,asignacionId,dia,java.sql.Time.valueOf(f),java.sql.Time.valueOf(i));
  if(conflictos>0)throw new IllegalArgumentException("Conflicto de docente o sección");db.update("INSERT INTO dbo.HorariosDocentes(AsignacionId,Dia,Inicio,Fin) VALUES(?,?,?,?)",asignacionId,dia,java.sql.Time.valueOf(i),java.sql.Time.valueOf(f));flash.addFlashAttribute("ok","Horario agregado");return "redirect:/ampliacion/horarios";
 }
}
