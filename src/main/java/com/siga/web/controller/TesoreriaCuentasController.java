package com.siga.web.controller;

import com.siga.web.service.Access;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/tesoreria/cuentas/nueva")
public class TesoreriaCuentasController {
    private final JdbcTemplate jdbc;
    private final Access access;
    private final TransactionTemplate transaction;

    public TesoreriaCuentasController(JdbcTemplate jdbc, Access access,
                                     PlatformTransactionManager manager) {
        this.jdbc = jdbc;
        this.access = access;
        this.transaction = new TransactionTemplate(manager);
    }

    @GetMapping
    public String formulario(Authentication auth, Model model,
            @RequestParam(defaultValue = "") String buscar,
            @RequestParam(required = false) Long matriculaId) {
        access.require(auth, "TESORERIA", "ADMINISTRADOR");
        model.addAttribute("navRoles", access.roles(auth));
        String texto = buscar.strip();
        model.addAttribute("buscar", texto);

        List<Map<String, Object>> matriculas = List.of();
        if (!texto.isEmpty()) {
            String patron = "%" + texto.replace("[", "[[]").replace("%", "[%]")
                    .replace("_", "[_]") + "%";
            matriculas = jdbc.queryForList("""
                SELECT TOP (80) m.MatriculaId, e.CodigoEstudiante,
                       CONCAT(e.Nombres, ' ', e.Apellidos) AS Estudiante,
                       e.Identidad, m.Estado AS EstadoMatricula,
                       s.Nombre AS Seccion
                FROM dbo.Matriculas m
                INNER JOIN dbo.Estudiantes e ON e.EstudianteId=m.EstudianteId
                INNER JOIN dbo.Secciones s ON s.SeccionId=m.SeccionId
                WHERE LOWER(CONCAT(e.Nombres, ' ', e.Apellidos)) LIKE LOWER(?)
                   OR LOWER(e.CodigoEstudiante) LIKE LOWER(?)
                   OR LOWER(COALESCE(e.Identidad,'')) LIKE LOWER(?)
                   OR CONVERT(VARCHAR(30),m.MatriculaId) = ?
                ORDER BY e.Apellidos, e.Nombres, m.MatriculaId DESC
                """, patron, patron, patron, texto);
        }
        model.addAttribute("matriculas", matriculas);
        Map<String, Object> seleccion = null;
        if (matriculaId != null) {
            // Nunca confiar solamente en el identificador recibido desde el navegador.
            List<Map<String, Object>> filas = jdbc.queryForList("""
                SELECT m.MatriculaId, e.CodigoEstudiante,
                       CONCAT(e.Nombres, ' ', e.Apellidos) AS Estudiante,
                       m.Estado AS EstadoMatricula, s.Nombre AS Seccion
                FROM dbo.Matriculas m
                JOIN dbo.Estudiantes e ON e.EstudianteId=m.EstudianteId
                JOIN dbo.Secciones s ON s.SeccionId=m.SeccionId
                WHERE m.MatriculaId=?
                """, matriculaId);
            if (!filas.isEmpty()) seleccion = filas.get(0);
        }
        model.addAttribute("seleccion", seleccion);
        model.addAttribute("conceptos", jdbc.queryForList("""
            SELECT ConceptoId, Nombre, EsMensualidad
            FROM dbo.ConceptosCobro WHERE Activo=1 ORDER BY Nombre
            """));
        model.addAttribute("hoy", LocalDate.now().toString());
        return "tesoreria-cuenta-nueva";
    }

    @PostMapping
    public String guardar(Authentication auth, RedirectAttributes flash,
            @RequestParam long matriculaId,
            @RequestParam int conceptoId,
            @RequestParam(required = false) String periodoMes,
            @RequestParam(required = false, defaultValue = "") String descripcion,
            @RequestParam String fechaEmision,
            @RequestParam String fechaVencimiento,
            @RequestParam BigDecimal monto) {
        access.require(auth, "TESORERIA", "ADMINISTRADOR");
        String volver = "redirect:/tesoreria/cuentas/nueva?matriculaId=" + matriculaId;
        try {
            if (monto == null || monto.compareTo(BigDecimal.ZERO) <= 0
                    || monto.scale() > 2 || monto.compareTo(new BigDecimal("9999999999.99")) > 0) {
                throw new IllegalArgumentException("El monto debe ser mayor que cero y tener máximo dos decimales.");
            }
            LocalDate emision = LocalDate.parse(fechaEmision);
            LocalDate vencimiento = LocalDate.parse(fechaVencimiento);
            if (vencimiento.isBefore(emision)) {
                throw new IllegalArgumentException("El vencimiento no puede ser anterior a la emisión.");
            }
            if (descripcion.length() > 200) {
                throw new IllegalArgumentException("La descripción supera los 200 caracteres.");
            }
            final String desc = descripcion.strip();
            final LocalDate fechaE = emision;
            final LocalDate fechaV = vencimiento;
            transaction.executeWithoutResult(status -> {
                Integer matriculaValida = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM dbo.Matriculas WHERE MatriculaId=? AND Estado='ACTIVA'
                    """, Integer.class, matriculaId);
                if (matriculaValida == null || matriculaValida != 1) {
                    throw new IllegalArgumentException("La matrícula no existe o no está activa.");
                }
                List<Map<String, Object>> conceptos = jdbc.queryForList("""
                    SELECT ConceptoId, EsMensualidad FROM dbo.ConceptosCobro
                    WHERE ConceptoId=? AND Activo=1
                    """, conceptoId);
                if (conceptos.isEmpty()) {
                    throw new IllegalArgumentException("Seleccione un concepto válido y activo.");
                }
                boolean mensual = Boolean.TRUE.equals(conceptos.get(0).get("EsMensualidad"));
                LocalDate periodo = null;
                if (mensual) {
                    if (periodoMes == null || periodoMes.isBlank()) {
                        throw new IllegalArgumentException("Seleccione el mes del concepto mensual.");
                    }
                    periodo = LocalDate.parse(periodoMes);
                    periodo = periodo.withDayOfMonth(1);
                    Integer duplicados = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM dbo.CuentasPorCobrar WITH (UPDLOCK, HOLDLOCK)
                        WHERE MatriculaId=? AND ConceptoId=? AND PeriodoMes=? AND Anulada=0
                        """, Integer.class, matriculaId, conceptoId, java.sql.Date.valueOf(periodo));
                    if (duplicados != null && duplicados > 0) {
                        throw new IllegalArgumentException("Ya existe una cuenta no anulada para ese concepto y mes.");
                    }
                } else if (periodoMes != null && !periodoMes.isBlank()) {
                    throw new IllegalArgumentException("El período mensual solo aplica a conceptos de mensualidad.");
                }
                jdbc.update("""
                    INSERT INTO dbo.CuentasPorCobrar
                       (MatriculaId, ConceptoId, PeriodoMes, Descripcion,
                        FechaEmision, FechaVencimiento, Monto, Anulada)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 0)
                    """, matriculaId, conceptoId,
                    periodo == null ? null : java.sql.Date.valueOf(periodo),
                    desc.isEmpty() ? null : desc,
                    java.sql.Date.valueOf(fechaE), java.sql.Date.valueOf(fechaV), monto);
            });
            flash.addFlashAttribute("ok", "Cuenta por cobrar creada correctamente. Ya aparece en los cobros pendientes.");
        } catch (IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex.getMessage());
        } catch (DataAccessException ex) {
            flash.addFlashAttribute("error", "No se creó la cuenta. Revise si existe un cargo duplicado y la conexión con Azure SQL.");
        }
        return volver;
    }
}
