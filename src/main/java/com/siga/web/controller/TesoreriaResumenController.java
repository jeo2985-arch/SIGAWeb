package com.siga.web.controller;

import com.siga.web.service.Access;
import java.math.BigDecimal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class TesoreriaResumenController {

    private final JdbcTemplate jdbc;
    private final Access access;

    public TesoreriaResumenController(JdbcTemplate jdbc, Access access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    @GetMapping("/tesoreria/resumen")
    public String resumen(Authentication auth, Model model) {
        access.require(auth, "TESORERIA", "ADMINISTRADOR");
        model.addAttribute("navRoles", access.roles(auth));

        // Incluye únicamente cuentas no anuladas. El saldo procede de la vista
        // que ya utiliza el módulo financiero de SIGAWeb.
        BigDecimal saldoPendiente = jdbc.queryForObject("""
            SELECT COALESCE(SUM(ec.SaldoPendiente), 0)
            FROM dbo.CuentasPorCobrar c
            INNER JOIN dbo.vw_EstadoCuenta ec ON ec.CuentaId = c.CuentaId
            WHERE c.Anulada = 0 AND ec.SaldoPendiente > 0
            """, BigDecimal.class);

        Integer cuentasPendientes = jdbc.queryForObject("""
            SELECT COUNT(*)
            FROM dbo.CuentasPorCobrar c
            INNER JOIN dbo.vw_EstadoCuenta ec ON ec.CuentaId = c.CuentaId
            WHERE c.Anulada = 0 AND ec.SaldoPendiente > 0
            """, Integer.class);

        BigDecimal ingresosMes = jdbc.queryForObject("""
            SELECT COALESCE(SUM(MontoTotal), 0)
            FROM dbo.Pagos
            WHERE Anulado = 0
              AND FechaPago >= DATEFROMPARTS(YEAR(GETDATE()), MONTH(GETDATE()), 1)
              AND FechaPago < DATEADD(MONTH, 1,
                  DATEFROMPARTS(YEAR(GETDATE()), MONTH(GETDATE()), 1))
            """, BigDecimal.class);

        Integer pagosHoy = jdbc.queryForObject("""
            SELECT COUNT(*) FROM dbo.Pagos
            WHERE Anulado = 0
              AND FechaPago >= CAST(GETDATE() AS date)
              AND FechaPago < DATEADD(DAY, 1, CAST(GETDATE() AS date))
            """, Integer.class);

        model.addAttribute("saldoPendiente", saldoPendiente);
        model.addAttribute("cuentasPendientes", cuentasPendientes);
        model.addAttribute("ingresosMes", ingresosMes);
        model.addAttribute("pagosHoy", pagosHoy);

        model.addAttribute("movimientos", jdbc.queryForList("""
            SELECT TOP (15)
                p.NumeroRecibo,
                p.FechaPago,
                p.MontoTotal,
                p.MetodoPago,
                CONCAT(e.Nombres, ' ', e.Apellidos) AS Estudiante
            FROM dbo.Pagos p
            JOIN dbo.Matriculas m ON m.MatriculaId = p.MatriculaId
            JOIN dbo.Estudiantes e ON e.EstudianteId = m.EstudianteId
            WHERE p.Anulado = 0
            ORDER BY p.FechaPago DESC, p.PagoId DESC
            """));

        model.addAttribute("pendientes", jdbc.queryForList("""
            SELECT TOP (15)
                e.CodigoEstudiante,
                CONCAT(e.Nombres, ' ', e.Apellidos) AS Estudiante,
                cc.Nombre AS Concepto,
                c.PeriodoMes,
                c.FechaVencimiento,
                ec.SaldoPendiente
            FROM dbo.CuentasPorCobrar c
            JOIN dbo.vw_EstadoCuenta ec ON ec.CuentaId = c.CuentaId
            JOIN dbo.Matriculas m ON m.MatriculaId = c.MatriculaId
            JOIN dbo.Estudiantes e ON e.EstudianteId = m.EstudianteId
            JOIN dbo.ConceptosCobro cc ON cc.ConceptoId = c.ConceptoId
            WHERE c.Anulada = 0 AND ec.SaldoPendiente > 0
            ORDER BY c.FechaVencimiento, e.Apellidos, e.Nombres
            """));

        return "tesoreria-resumen";
    }
}
