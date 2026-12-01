package com.siga.web.controller;

import com.siga.web.service.Access;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/matriculas")
public class MatriculaController {
    private final JdbcTemplate db;
    private final Access access;

    public MatriculaController(JdbcTemplate db, Access access) {
        this.db = db;
        this.access = access;
    }

    private void authorize(Authentication authentication) {
        if (!access.has(authentication, "ADMINISTRADOR", "SECRETARIA")) {
            throw new AccessDeniedException("No autorizado para registrar matrículas");
        }
    }

    @GetMapping("/nueva")
    public String nueva(Model model, Authentication authentication) {
        authorize(authentication);
        loadForm(model, null);
        return "matricula-form";
    }

    @GetMapping("/{id}/editar")
    public String editar(@PathVariable long id, Model model, Authentication authentication) {
        authorize(authentication);
        loadForm(model, id);
        return "matricula-form";
    }

    private void loadForm(Model model, Long id) {
        model.addAttribute("fechaHoy", LocalDate.now().toString());
        model.addAttribute("anios", db.queryForList(
            "SELECT AnioAcademicoId, Nombre FROM dbo.AniosAcademicos ORDER BY FechaInicio DESC"));
        model.addAttribute("estudiantes", db.queryForList(
            "SELECT EstudianteId, CodigoEstudiante, Nombres, Apellidos FROM dbo.Estudiantes ORDER BY Apellidos, Nombres"));
        if (id == null) {
            model.addAttribute("registro", Map.of());
            model.addAttribute("anioInicial", "");
            model.addAttribute("cursoInicial", "");
        } else {
            var rows = db.queryForList("""
                SELECT m.*, s.AnioAcademicoId, s.CursoId
                FROM dbo.Matriculas m
                JOIN dbo.Secciones s ON s.SeccionId = m.SeccionId
                WHERE m.MatriculaId = ?
                """, id);
            if (rows.isEmpty()) throw new IllegalArgumentException("La matrícula solicitada no existe");
            var row = rows.get(0);
            model.addAttribute("registro", row);
            model.addAttribute("anioInicial", row.get("AnioAcademicoId").toString());
            model.addAttribute("cursoInicial", row.get("CursoId").toString());
        }
    }

    @GetMapping("/cursos")
    @ResponseBody
    public List<Map<String, Object>> cursos(@RequestParam int anioId, Authentication authentication) {
        authorize(authentication);
        return db.queryForList("""
            SELECT DISTINCT c.CursoId, c.Nombre
            FROM dbo.Secciones s
            JOIN dbo.Cursos c ON c.CursoId = s.CursoId
            WHERE s.AnioAcademicoId = ?
            ORDER BY c.Nombre
            """, anioId);
    }

    @GetMapping("/secciones")
    @ResponseBody
    public List<Map<String, Object>> secciones(@RequestParam int anioId,
                                                 @RequestParam int cursoId,
                                                 Authentication authentication) {
        authorize(authentication);
        return db.queryForList("""
            SELECT SeccionId, Nombre, Jornada, Capacidad
            FROM dbo.Secciones
            WHERE AnioAcademicoId = ? AND CursoId = ?
            ORDER BY Nombre, Jornada
            """, anioId, cursoId);
    }

    @PostMapping("/guardar")
    public String guardar(@RequestParam(required = false) Long id,
                          @RequestParam int estudianteId,
                          @RequestParam int anioId,
                          @RequestParam int cursoId,
                          @RequestParam int seccionId,
                          @RequestParam String fechaMatricula,
                          @RequestParam String estado,
                          @RequestParam(required = false) String observaciones,
                          Authentication authentication,
                          RedirectAttributes flash) {
        authorize(authentication);
        try {
            if (!List.of("ACTIVA", "RETIRADA", "FINALIZADA").contains(estado)) {
                throw new IllegalArgumentException("Estado de matrícula no válido");
            }
            LocalDate fecha = LocalDate.parse(fechaMatricula);
            Integer estudianteExiste = db.queryForObject(
                "SELECT COUNT(*) FROM dbo.Estudiantes WHERE EstudianteId = ?", Integer.class, estudianteId);
            if (estudianteExiste == null || estudianteExiste != 1) {
                throw new IllegalArgumentException("El estudiante seleccionado no existe");
            }
            Integer seccionValida = db.queryForObject("""
                SELECT COUNT(*) FROM dbo.Secciones
                WHERE SeccionId = ? AND CursoId = ? AND AnioAcademicoId = ?
                """, Integer.class, seccionId, cursoId, anioId);
            if (seccionValida == null || seccionValida != 1) {
                throw new IllegalArgumentException("La sección no corresponde al año y curso elegidos");
            }
            // Una matrícula por estudiante y año. Permite editar su matrícula existente.
            Integer duplicados = db.queryForObject("""
                SELECT COUNT(*) FROM dbo.Matriculas m
                JOIN dbo.Secciones s ON s.SeccionId = m.SeccionId
                WHERE m.EstudianteId = ? AND s.AnioAcademicoId = ?
                  AND (? IS NULL OR m.MatriculaId <> ?)
                """, Integer.class, estudianteId, anioId, id, id);
            if (duplicados != null && duplicados > 0) {
                throw new IllegalArgumentException("Este estudiante ya tiene una matrícula en el año elegido");
            }
            if (id == null) {
                db.update("""
                    INSERT INTO dbo.Matriculas(EstudianteId, SeccionId, FechaMatricula, Estado, Observaciones)
                    VALUES(?,?,?,?,?)
                    """, estudianteId, seccionId, Date.valueOf(fecha), estado, observaciones);
            } else {
                int updated = db.update("""
                    UPDATE dbo.Matriculas
                    SET EstudianteId=?, SeccionId=?, FechaMatricula=?, Estado=?, Observaciones=?
                    WHERE MatriculaId=?
                    """, estudianteId, seccionId, Date.valueOf(fecha), estado, observaciones, id);
                if (updated == 0) throw new IllegalArgumentException("La matrícula ya no existe");
            }
            flash.addFlashAttribute("ok", "Matrícula guardada correctamente");
        } catch (Exception e) {
            flash.addFlashAttribute("error", "No se guardó la matrícula: " + e.getMessage());
        }
        return "redirect:/modulo/Matriculas";
    }
}
