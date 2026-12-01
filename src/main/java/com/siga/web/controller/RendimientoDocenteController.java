package com.siga.web.controller;

import com.siga.web.service.Access;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequestMapping("/docencia/rendimiento")
public class RendimientoDocenteController {
    private final JdbcTemplate db;
    private final Access access;

    public RendimientoDocenteController(JdbcTemplate db, Access access) {
        this.db = db;
        this.access = access;
    }

    private List<Map<String, Object>> clases(Authentication auth) {
        access.require(auth, "DOCENTE", "DIRECTOR", "ADMINISTRADOR");
        StringBuilder sql = new StringBuilder("""
            SELECT a.AsignacionId, s.SeccionId, y.AnioAcademicoId,
                   y.Nombre AS Anio, c.Nombre AS Curso, s.Nombre AS Seccion,
                   s.Jornada, asi.Nombre AS Asignatura
            FROM dbo.AsignacionesDocentes a
            JOIN dbo.Secciones s ON s.SeccionId = a.SeccionId
            JOIN dbo.AniosAcademicos y ON y.AnioAcademicoId = s.AnioAcademicoId
            JOIN dbo.Cursos c ON c.CursoId = s.CursoId
            JOIN dbo.Asignaturas asi ON asi.AsignaturaId = a.AsignaturaId
            JOIN dbo.Docentes d ON d.DocenteId = a.DocenteId
            WHERE 1=1
            """);
        List<Object> args = new ArrayList<>();
        if (access.has(auth, "DOCENTE") && !access.has(auth, "DIRECTOR", "ADMINISTRADOR")) {
            sql.append(" AND d.UsuarioId = ?");
            args.add(access.userId(auth));
        }
        sql.append(" ORDER BY y.Nombre DESC, c.Nombre, s.Nombre, asi.Nombre");
        return db.queryForList(sql.toString(), args.toArray());
    }

    private Map<String, Object> obtenerClase(Authentication auth, Long asignacionId,
                                               List<Map<String, Object>> clases) {
        if (asignacionId == null) return null;
        for (Map<String, Object> clase : clases) {
            if (((Number) clase.get("AsignacionId")).longValue() == asignacionId) return clase;
        }
        throw new AccessDeniedException("Asignación no encontrada o no autorizada para este usuario");
    }

    private List<Map<String, Object>> parciales(int anioId) {
        return db.queryForList("""
            SELECT ParcialId, Numero, Nombre FROM dbo.Parciales
            WHERE AnioAcademicoId = ? ORDER BY Numero
            """, anioId);
    }

    private List<Map<String, Object>> alumnos(long asignacionId, Integer parcialId) {
        StringBuilder sql = new StringBuilder("""
            SELECT e.CodigoEstudiante, e.Nombres + ' ' + e.Apellidos AS Estudiante,
                   notas.Promedio, notas.ParcialesConNota
            FROM dbo.AsignacionesDocentes a
            JOIN dbo.Matriculas m ON m.SeccionId = a.SeccionId AND m.Estado = N'ACTIVA'
            JOIN dbo.Estudiantes e ON e.EstudianteId = m.EstudianteId
            OUTER APPLY (
                SELECT CAST(AVG(CAST(n.Nota AS DECIMAL(10,2))) AS DECIMAL(10,2)) AS Promedio,
                       COUNT(DISTINCT n.ParcialId) AS ParcialesConNota
                FROM dbo.Calificaciones n
                WHERE n.AsignacionId = a.AsignacionId AND n.MatriculaId = m.MatriculaId
            """);
        List<Object> args = new ArrayList<>();
        if (parcialId != null) {
            sql.append(" AND n.ParcialId = ? ");
            args.add(parcialId);
        }
        sql.append("""
            ) notas
            WHERE a.AsignacionId = ?
            ORDER BY e.Apellidos, e.Nombres, e.CodigoEstudiante
            """);
        args.add(asignacionId);
        return db.queryForList(sql.toString(), args.toArray());
    }

    private Informe preparar(Authentication auth, Long asignacionId, Integer parcialId) {
        List<Map<String, Object>> opciones = clases(auth);
        Map<String, Object> clase = obtenerClase(auth, asignacionId, opciones);
        if (clase == null) return new Informe(opciones, null, List.of(), null, List.of(), 0, 0, 0, 0, 0, null);
        int anio = ((Number) clase.get("AnioAcademicoId")).intValue();
        List<Map<String, Object>> periodos = parciales(anio);
        if (parcialId != null && periodos.stream().noneMatch(p -> ((Number)p.get("ParcialId")).intValue() == parcialId)) {
            throw new IllegalArgumentException("El parcial no pertenece al año académico elegido");
        }
        List<Map<String, Object>> filas = alumnos(asignacionId, parcialId);
        int total = filas.size(), sinNotas = 0, aprobados = 0, reprobados = 0, enProceso = 0;
        BigDecimal suma = BigDecimal.ZERO;
        int conNotas = 0;
        for (Map<String, Object> fila : filas) {
            BigDecimal nota = (BigDecimal) fila.get("Promedio");
            int cantidad = ((Number) fila.get("ParcialesConNota")).intValue();
            String estado;
            if (cantidad == 0 || nota == null) {
                estado = "SIN NOTAS";
                sinNotas++;
            } else {
                conNotas++;
                suma = suma.add(nota);
                boolean finalizado = parcialId != null || (!periodos.isEmpty() && cantidad >= periodos.size());
                if (!finalizado) {
                    estado = "EN PROCESO";
                    enProceso++;
                } else if (nota.compareTo(BigDecimal.valueOf(70)) >= 0) {
                    estado = parcialId != null ? "APROBADO (PARCIAL)" : "APROBADO";
                    aprobados++;
                } else {
                    estado = parcialId != null ? "REPROBADO (PARCIAL)" : "REPROBADO";
                    reprobados++;
                }
            }
            fila.put("EstadoCalculado", estado);
        }
        BigDecimal media = conNotas == 0 ? null : suma.divide(BigDecimal.valueOf(conNotas), 2, RoundingMode.HALF_UP);
        return new Informe(opciones, clase, periodos, parcialId, filas, total, sinNotas, aprobados, reprobados, enProceso, media);
    }

    @GetMapping
    public String ver(@RequestParam(required = false) Long asignacionId,
                      @RequestParam(required = false) Integer parcialId,
                      Authentication auth, Model model) {
        Informe in = preparar(auth, asignacionId, parcialId);
        model.addAttribute("clases", in.clases());
        model.addAttribute("clase", in.clase());
        model.addAttribute("parciales", in.parciales());
        model.addAttribute("asignacionId", asignacionId);
        model.addAttribute("parcialId", parcialId);
        model.addAttribute("filas", in.filas());
        model.addAttribute("total", in.total());
        model.addAttribute("aprobados", in.aprobados());
        model.addAttribute("reprobados", in.reprobados());
        model.addAttribute("sinNotas", in.sinNotas());
        model.addAttribute("enProceso", in.enProceso());
        model.addAttribute("media", in.media());
        return "rendimiento-docente";
    }

    @GetMapping("/exportar")
    public ResponseEntity<byte[]> exportar(@RequestParam Long asignacionId,
                                          @RequestParam(required = false) Integer parcialId,
                                          Authentication auth) {
        Informe in = preparar(auth, asignacionId, parcialId);
        StringBuilder contenido = new StringBuilder("Código;Estudiante;Promedio;Estado\r\n");
        for (Map<String, Object> fila : in.filas()) {
            contenido.append(csv(fila.get("CodigoEstudiante"))).append(';')
                     .append(csv(fila.get("Estudiante"))).append(';')
                     .append(csv(fila.get("Promedio"))).append(';')
                     .append(csv(fila.get("EstadoCalculado"))).append("\r\n");
        }
        byte[] bytes = ("\uFEFF" + contenido).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=SIGAWeb_Rendimiento_" + asignacionId + ".csv")
            .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
            .body(bytes);
    }

    private static String csv(Object dato) {
        String valor = dato == null ? "" : dato.toString();
        // Evitar que Excel interprete datos textuales como fórmulas.
        if (!valor.isEmpty() && "=+-@".indexOf(valor.charAt(0)) >= 0) valor = "'" + valor;
        return "\"" + valor.replace("\"", "\"\"") + "\"";
    }

    private record Informe(List<Map<String,Object>> clases, Map<String,Object> clase,
                           List<Map<String,Object>> parciales, Integer parcialId,
                           List<Map<String,Object>> filas, int total, int sinNotas,
                           int aprobados, int reprobados, int enProceso, BigDecimal media) {}
}
