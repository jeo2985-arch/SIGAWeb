package com.siga.web.controller;

import com.siga.web.service.Access;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/notas/cuadricula")
public class CalificacionesCuadriculaController {
    private final JdbcTemplate db;
    private final Access access;
    private final TransactionTemplate tx;

    public CalificacionesCuadriculaController(JdbcTemplate db, Access access, TransactionTemplate tx) {
        this.db = db;
        this.access = access;
        this.tx = tx;
    }

    private void comprobarAcceso(Authentication auth, long asignacionId, boolean escribir) {
        if (escribir) access.require(auth, "ADMINISTRADOR", "DOCENTE");
        else access.require(auth, "ADMINISTRADOR", "DOCENTE", "DIRECTOR");
        if (!access.has(auth, "ADMINISTRADOR", "DIRECTOR") && !access.assigned(auth, asignacionId)) {
            throw new AccessDeniedException("Esta asignación no pertenece al docente");
        }
        if (escribir && !access.assigned(auth, asignacionId)) {
            throw new AccessDeniedException("No puede registrar notas para esta asignación");
        }
    }

    @GetMapping("/{asignacionId}")
    public String ver(@PathVariable long asignacionId,
                      @RequestParam(required = false) Integer parcialId,
                      Authentication auth, Model model) {
        comprobarAcceso(auth, asignacionId, false);

        List<Map<String, Object>> asignaciones = db.queryForList("""
            SELECT a.AsignacionId, a.SeccionId, asig.Nombre AS Asignatura,
                   c.Nombre AS Curso, s.Nombre AS Seccion, s.Jornada,
                   y.Nombre AS Anio, d.Nombres + ' ' + d.Apellidos AS Docente
            FROM dbo.AsignacionesDocentes a
            JOIN dbo.Asignaturas asig ON asig.AsignaturaId=a.AsignaturaId
            JOIN dbo.Secciones s ON s.SeccionId=a.SeccionId
            JOIN dbo.Cursos c ON c.CursoId=s.CursoId
            JOIN dbo.AniosAcademicos y ON y.AnioAcademicoId=s.AnioAcademicoId
            JOIN dbo.Docentes d ON d.DocenteId=a.DocenteId
            WHERE a.AsignacionId=?
            """, asignacionId);
        if (asignaciones.isEmpty()) throw new IllegalArgumentException("Asignación inexistente");
        Map<String, Object> asignacion = asignaciones.get(0);
        List<Map<String, Object>> parciales = db.queryForList("""
            SELECT p.ParcialId, p.Nombre
            FROM dbo.Parciales p
            JOIN dbo.Secciones s ON s.AnioAcademicoId=p.AnioAcademicoId
            WHERE s.SeccionId=? ORDER BY p.Numero
            """, asignacion.get("SeccionId"));
        Integer seleccionado = parcialId;
        if (seleccionado == null && !parciales.isEmpty()) {
            seleccionado = ((Number) parciales.get(0).get("ParcialId")).intValue();
        }
        if (seleccionado != null && !contieneParcial(parciales, seleccionado)) {
            throw new IllegalArgumentException("El parcial no corresponde al año académico de la sección");
        }

        List<Map<String, Object>> estudiantes = db.queryForList("""
            SELECT m.MatriculaId, e.CodigoEstudiante, e.Nombres, e.Apellidos
            FROM dbo.Matriculas m
            JOIN dbo.Estudiantes e ON e.EstudianteId=m.EstudianteId
            WHERE m.SeccionId=? AND m.Estado=N'ACTIVA'
            ORDER BY e.Apellidos, e.Nombres, e.CodigoEstudiante
            """, asignacion.get("SeccionId"));

        Map<Long, BigDecimal> notas = new HashMap<>();
        if (seleccionado != null) {
            db.query("""
                SELECT MatriculaId, Nota FROM dbo.Calificaciones
                WHERE AsignacionId=? AND ParcialId=?
                """, rs -> {
                notas.put(rs.getLong("MatriculaId"), rs.getBigDecimal("Nota"));
            }, asignacionId, seleccionado);
        }
        List<Map<String, Object>> filas = new ArrayList<>();
        for (Map<String, Object> estudiante : estudiantes) {
            Map<String, Object> fila = new HashMap<>(estudiante);
            fila.put("Nota", notas.get(((Number) estudiante.get("MatriculaId")).longValue()));
            filas.add(fila);
        }
        model.addAttribute("asignacion", asignacion);
        model.addAttribute("parciales", parciales);
        model.addAttribute("parcialSeleccionado", seleccionado);
        model.addAttribute("filas", filas);
        model.addAttribute("puedeEditar", access.has(auth, "ADMINISTRADOR", "DOCENTE"));
        return "calificaciones-cuadricula";
    }

    private boolean contieneParcial(List<Map<String, Object>> parciales, Integer id) {
        for (Map<String, Object> parcial : parciales) {
            if (((Number) parcial.get("ParcialId")).intValue() == id.intValue()) return true;
        }
        return false;
    }

    @PostMapping("/{asignacionId}")
    public String guardar(@PathVariable long asignacionId,
                          @RequestParam int parcialId,
                          @RequestParam(name = "matriculaId") List<Long> matriculaIds,
                          @RequestParam(name = "nota") List<String> valores,
                          Authentication auth, RedirectAttributes flash) {
        comprobarAcceso(auth, asignacionId, true);
        String vuelta = "redirect:/notas/cuadricula/" + asignacionId + "?parcialId=" + parcialId;
        try {
            if (matriculaIds.size() != valores.size()) throw new IllegalArgumentException("La cuadrícula está incompleta");
            Integer valido = db.queryForObject("""
                SELECT COUNT(*) FROM dbo.AsignacionesDocentes a
                JOIN dbo.Secciones s ON s.SeccionId=a.SeccionId
                JOIN dbo.Parciales p ON p.AnioAcademicoId=s.AnioAcademicoId
                WHERE a.AsignacionId=? AND p.ParcialId=?
                """, Integer.class, asignacionId, parcialId);
            if (valido == null || valido != 1) throw new IllegalArgumentException("Parcial incorrecto para esta asignación");
            List<Long> permitidas = db.queryForList("""
                SELECT m.MatriculaId FROM dbo.Matriculas m
                JOIN dbo.AsignacionesDocentes a ON a.SeccionId=m.SeccionId
                WHERE a.AsignacionId=? AND m.Estado=N'ACTIVA'
                """, Long.class, asignacionId);
            Set<Long> idsValidos = new HashSet<>(permitidas);
            Set<Long> repetidos = new HashSet<>();
            List<Long> cambiosIds = new ArrayList<>();
            List<BigDecimal> cambiosNotas = new ArrayList<>();
            for (int i = 0; i < matriculaIds.size(); i++) {
                Long id = matriculaIds.get(i);
                if (!idsValidos.contains(id) || !repetidos.add(id)) {
                    throw new IllegalArgumentException("Hay estudiantes inválidos o duplicados en la solicitud");
                }
                String valor = valores.get(i).trim();
                if (valor.isEmpty()) continue; // Celda vacía: conservar la nota anterior
                BigDecimal nota;
                try { nota = new BigDecimal(valor); }
                catch (NumberFormatException ex) { throw new IllegalArgumentException("Nota inválida en la fila " + (i + 1)); }
                if (nota.scale() > 2 || nota.compareTo(BigDecimal.ZERO) < 0 || nota.compareTo(new BigDecimal("100")) > 0) {
                    throw new IllegalArgumentException("Las notas deben estar entre 0 y 100, con máximo 2 decimales");
                }
                cambiosIds.add(id);
                cambiosNotas.add(nota);
            }
            tx.executeWithoutResult(status -> {
                for (int i = 0; i < cambiosIds.size(); i++) {
                    Long id = cambiosIds.get(i);
                    BigDecimal nota = cambiosNotas.get(i);
                    int actualizadas = db.update("""
                        UPDATE dbo.Calificaciones SET Nota=?, FechaRegistro=SYSUTCDATETIME()
                        WHERE MatriculaId=? AND AsignacionId=? AND ParcialId=?
                        """, nota, id, asignacionId, parcialId);
                    if (actualizadas == 0) {
                        db.update("""
                            INSERT INTO dbo.Calificaciones(MatriculaId,AsignacionId,ParcialId,Nota)
                            VALUES(?,?,?,?)
                            """, id, asignacionId, parcialId, nota);
                    }
                }
            });
            flash.addFlashAttribute("ok", "Calificaciones guardadas: " + cambiosIds.size());
        } catch (Exception ex) {
            flash.addFlashAttribute("error", "No se guardaron las notas: " + ex.getMessage());
        }
        return vuelta;
    }
}
