package com.siga.web.controller;

import com.siga.web.service.Access;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/asignaciones")
public class AsignacionDocenteController {
    private final JdbcTemplate db;
    private final Access access;

    public AsignacionDocenteController(JdbcTemplate db, Access access) {
        this.db = db;
        this.access = access;
    }

    private void authorize(Authentication auth) {
        if (!access.has(auth, "ADMINISTRADOR", "SECRETARIA")) {
            throw new AccessDeniedException("No autorizado para gestionar asignaciones docentes");
        }
    }

    @GetMapping("/nueva")
    public String nueva(Model model, Authentication auth) {
        authorize(auth);
        llenarFormulario(model, null);
        return "asignacion-form";
    }

    @GetMapping("/{id}/editar")
    public String editar(@PathVariable long id, Model model, Authentication auth) {
        authorize(auth);
        llenarFormulario(model, id);
        return "asignacion-form";
    }

    private void llenarFormulario(Model model, Long id) {
        model.addAttribute("anios", db.queryForList("""
            SELECT AnioAcademicoId, Nombre FROM dbo.AniosAcademicos ORDER BY FechaInicio DESC
            """));
        model.addAttribute("asignaturas", db.queryForList("""
            SELECT AsignaturaId, Codigo, Nombre FROM dbo.Asignaturas
            WHERE Activa = 1 ORDER BY Nombre
            """));
        if (id == null) {
            model.addAttribute("registro", Map.of());
            model.addAttribute("anioInicial", "");
            model.addAttribute("cursoInicial", "");
        } else {
            List<Map<String,Object>> encontrados = db.queryForList("""
                SELECT ad.AsignacionId, ad.DocenteId, ad.AsignaturaId, ad.SeccionId,
                       d.Identidad, s.CursoId, s.AnioAcademicoId
                FROM dbo.AsignacionesDocentes ad
                JOIN dbo.Secciones s ON s.SeccionId = ad.SeccionId
                JOIN dbo.Docentes d ON d.DocenteId = ad.DocenteId
                WHERE ad.AsignacionId = ?
                """, id);
            if (encontrados.isEmpty()) {
                throw new IllegalArgumentException("La asignación no existe");
            }
            Map<String,Object> registro = encontrados.get(0);
            model.addAttribute("registro", registro);
            model.addAttribute("anioInicial", String.valueOf(registro.get("AnioAcademicoId")));
            model.addAttribute("cursoInicial", String.valueOf(registro.get("CursoId")));
        }
    }

    // La identidad es texto, conserva sus ceros iniciales.
    private String normalizarIdentidad(String valor) {
        return valor == null ? "" : valor.replaceAll("[\\s-]", "");
    }

    private List<Map<String,Object>> docentesPorIdentidad(String identidad) {
        return db.queryForList("""
            SELECT DocenteId, Nombres, Apellidos, Activo
            FROM dbo.Docentes
            WHERE REPLACE(REPLACE(Identidad, '-', ''), ' ', '') = ?
            """, identidad);
    }

    @GetMapping("/docente/identidad/{identidad}")
    @ResponseBody
    public Map<String,Object> buscarDocentePorIdentidad(
            @PathVariable String identidad, Authentication auth) {
        authorize(auth);
        String limpia = normalizarIdentidad(identidad);
        if (!limpia.matches("\\d{13}")) {
            return Map.of("encontrado", false,
                    "mensaje", "Ingresa los 13 dígitos del número de identidad.");
        }
        List<Map<String,Object>> docentes = docentesPorIdentidad(limpia);
        if (docentes.isEmpty()) {
            return Map.of("encontrado", false,
                    "mensaje", "No se encontró un docente con ese número de identidad.");
        }
        if (docentes.size() != 1) {
            return Map.of("encontrado", false,
                    "mensaje", "Hay registros duplicados para esta identidad. Contacta al administrador.");
        }
        Map<String,Object> docente = docentes.get(0);
        if (!Boolean.TRUE.equals(docente.get("Activo"))) {
            return Map.of("encontrado", false,
                    "mensaje", "El docente existe, pero está inactivo.");
        }
        return Map.of("encontrado", true,
                "nombre", docente.get("Nombres") + " " + docente.get("Apellidos"));
    }

    @GetMapping("/cursos")
    @ResponseBody
    public List<Map<String,Object>> cursos(@RequestParam int anioId, Authentication auth) {
        authorize(auth);
        return db.queryForList("""
            SELECT DISTINCT c.CursoId, c.Nombre
            FROM dbo.Secciones s
            JOIN dbo.Cursos c ON c.CursoId = s.CursoId
            WHERE s.AnioAcademicoId = ? AND c.Activo = 1
            ORDER BY c.Nombre
            """, anioId);
    }

    @GetMapping("/secciones")
    @ResponseBody
    public List<Map<String,Object>> secciones(@RequestParam int anioId,
                                               @RequestParam int cursoId, Authentication auth) {
        authorize(auth);
        return db.queryForList("""
            SELECT SeccionId, Nombre, Jornada FROM dbo.Secciones
            WHERE AnioAcademicoId = ? AND CursoId = ?
            ORDER BY Nombre, Jornada
            """, anioId, cursoId);
    }

    @PostMapping("/guardar")
    public String guardar(@RequestParam(required = false) Long id,
                          @RequestParam String identidad,
                          @RequestParam int anioId,
                          @RequestParam int cursoId,
                          @RequestParam int seccionId,
                          @RequestParam int asignaturaId,
                          Authentication auth,
                          RedirectAttributes flash) {
        authorize(auth);
        try {
            String identidadLimpia = normalizarIdentidad(identidad);
            if (!identidadLimpia.matches("\\d{13}")) {
                throw new IllegalArgumentException("La identidad debe contener 13 dígitos.");
            }
            List<Map<String,Object>> encontrados = docentesPorIdentidad(identidadLimpia);
            if (encontrados.size() != 1 ||
                    !Boolean.TRUE.equals(encontrados.get(0).get("Activo"))) {
                throw new IllegalArgumentException("Docente no encontrado, duplicado o inactivo.");
            }
            int docenteId = ((Number) encontrados.get(0).get("DocenteId")).intValue();
            Integer seccionValida = db.queryForObject("""
                SELECT COUNT(*) FROM dbo.Secciones s
                JOIN dbo.AniosAcademicos a ON a.AnioAcademicoId = s.AnioAcademicoId
                JOIN dbo.Cursos c ON c.CursoId = s.CursoId
                WHERE s.SeccionId = ? AND s.AnioAcademicoId = ?
                  AND s.CursoId = ? AND c.Activo = 1
                """, Integer.class, seccionId, anioId, cursoId);
            if (seccionValida == null || seccionValida != 1) {
                throw new IllegalArgumentException("La sección no pertenece al curso y año académico seleccionados.");
            }
            Integer asignaturaValida = db.queryForObject("""
                SELECT COUNT(*) FROM dbo.Asignaturas WHERE AsignaturaId = ? AND Activa = 1
                """, Integer.class, asignaturaId);
            if (asignaturaValida == null || asignaturaValida != 1) {
                throw new IllegalArgumentException("La asignatura no existe o está inactiva.");
            }
            Integer duplicados = db.queryForObject("""
                SELECT COUNT(*) FROM dbo.AsignacionesDocentes
                WHERE SeccionId = ? AND AsignaturaId = ?
                  AND (? IS NULL OR AsignacionId <> ?)
                """, Integer.class, seccionId, asignaturaId, id, id);
            if (duplicados != null && duplicados > 0) {
                throw new IllegalArgumentException("Ya existe un docente asignado a esta asignatura y sección.");
            }
            if (id == null) {
                db.update("""
                    INSERT INTO dbo.AsignacionesDocentes (DocenteId, SeccionId, AsignaturaId)
                    VALUES (?, ?, ?)
                    """, docenteId, seccionId, asignaturaId);
            } else {
                int filas = db.update("""
                    UPDATE dbo.AsignacionesDocentes
                    SET DocenteId = ?, SeccionId = ?, AsignaturaId = ?
                    WHERE AsignacionId = ?
                    """, docenteId, seccionId, asignaturaId, id);
                if (filas == 0) throw new IllegalArgumentException("La asignación no existe.");
            }
            flash.addFlashAttribute("ok", "Asignación docente guardada correctamente.");
            return "redirect:/modulo/AsignacionesDocentes";
        } catch (DuplicateKeyException ex) {
            flash.addFlashAttribute("error", "Esa sección ya tiene asignada la asignatura indicada.");
        } catch (Exception ex) {
            flash.addFlashAttribute("error", "No se guardó: " + ex.getMessage());
        }
        return id == null ? "redirect:/asignaciones/nueva" : "redirect:/asignaciones/" + id + "/editar";
    }
}
