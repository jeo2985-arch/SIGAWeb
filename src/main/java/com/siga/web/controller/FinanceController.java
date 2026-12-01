package com.siga.web.controller;

import com.siga.web.service.Access;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.text.Normalizer;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/pagos")
public class FinanceController {

    private final JdbcTemplate db;
    private final Access access;

    public FinanceController(JdbcTemplate db, Access access) {
        this.db = db;
        this.access = access;
    }

    @GetMapping
    public String index(Model model, Authentication auth,
                        @RequestParam(name = "buscar", required = false, defaultValue = "") String buscar,
                        @RequestParam(name = "cuentaId", required = false) Long cuentaId,
                        @RequestParam(name = "filtroEstado", required = false, defaultValue = "") String filtroEstado,
                        @RequestParam(name = "filtroHistorial", required = false, defaultValue = "") String filtroHistorial) {
        access.require(auth, "ADMINISTRADOR", "TESORERIA");
        model.addAttribute("navRoles", access.roles(auth));

        List<Map<String, Object>> abiertas = db.queryForList("""
            SELECT c.CuentaId, c.MatriculaId, c.PeriodoMes,
                   c.FechaVencimiento, c.Monto,
                   ec.SaldoPendiente,
                   cc.Nombre AS Concepto,
                   CONCAT(e.Nombres, ' ', e.Apellidos) AS Estudiante,
                   e.CodigoEstudiante, e.Identidad
            FROM dbo.CuentasPorCobrar c
            INNER JOIN dbo.vw_EstadoCuenta ec ON ec.CuentaId = c.CuentaId
            INNER JOIN dbo.ConceptosCobro cc ON cc.ConceptoId = c.ConceptoId
            INNER JOIN dbo.Matriculas m ON m.MatriculaId = c.MatriculaId
            INNER JOIN dbo.Estudiantes e ON e.EstudianteId = m.EstudianteId
            WHERE c.Anulada = 0
              AND ec.SaldoPendiente > 0
            ORDER BY e.Apellidos, e.Nombres, c.FechaVencimiento
            """);
        // El ID de la cuenta seleccionada es la única fuente de verdad.
        // Se busca entre las cuentas abiertas y, si llega de "Abonar",
        // se establece automáticamente el estudiante de esa cuenta.
        Map<String, Object> cuentaElegida = null;
        if (cuentaId != null) {
            for (Map<String, Object> c : abiertas) {
                if (((Number) c.get("CuentaId")).longValue() == cuentaId.longValue()) {
                    cuentaElegida = c;
                    break;
                }
            }
            if (cuentaElegida != null) {
                buscar = String.valueOf(cuentaElegida.get("CodigoEstudiante"));
            }
        }

        String textoBusqueda = normalizar(buscar);
        List<Map<String, Object>> filtradas = textoBusqueda.isBlank()
            ? List.of()
            : abiertas.stream().filter(c -> {
                String campos = String.join(" ",
                    String.valueOf(c.getOrDefault("Estudiante", "")),
                    String.valueOf(c.getOrDefault("CodigoEstudiante", "")),
                    String.valueOf(c.getOrDefault("Identidad", "")),
                    String.valueOf(c.getOrDefault("CuentaId", "")),
                    String.valueOf(c.getOrDefault("Concepto", "")),
                    String.valueOf(c.getOrDefault("PeriodoMes", "")));
                return normalizar(campos).contains(textoBusqueda);
            }).toList();

        // Selección inicial coherente, también cuando se usa "Abonar".
        if (cuentaElegida == null && !filtradas.isEmpty()) {
            cuentaElegida = filtradas.get(0);
        }
        model.addAttribute("cuentasAbiertas", filtradas);
        model.addAttribute("cuentaInicial", cuentaElegida);
        model.addAttribute("busqueda", buscar);
        model.addAttribute("filtroEstado", filtroEstado);
        model.addAttribute("filtroHistorial", filtroHistorial);

        model.addAttribute("cuentas", db.queryForList("""
            SELECT TOP (250) c.CuentaId, c.MatriculaId, c.PeriodoMes,
                   c.FechaVencimiento, c.Monto, ec.SaldoPendiente,
                   cc.Nombre AS Concepto,
                   CONCAT(e.Nombres, ' ', e.Apellidos) AS Estudiante,
                   e.CodigoEstudiante, e.Identidad
            FROM dbo.CuentasPorCobrar c
            INNER JOIN dbo.vw_EstadoCuenta ec ON ec.CuentaId = c.CuentaId
            INNER JOIN dbo.ConceptosCobro cc ON cc.ConceptoId = c.ConceptoId
            INNER JOIN dbo.Matriculas m ON m.MatriculaId = c.MatriculaId
            INNER JOIN dbo.Estudiantes e ON e.EstudianteId = m.EstudianteId
            WHERE c.Anulada = 0
              AND (? = '' OR CHARINDEX(LOWER(?), LOWER(CONCAT(
                    c.CuentaId, ' ', e.Nombres, ' ', e.Apellidos, ' ',
                    e.CodigoEstudiante, ' ', e.Identidad, ' ', cc.Nombre, ' ',
                    CONVERT(VARCHAR(30), c.PeriodoMes, 23), ' ',
                    CONVERT(VARCHAR(30), c.FechaVencimiento, 23)
                  ))) > 0)
            ORDER BY c.CuentaId DESC
            """, filtroEstado.strip(), filtroEstado.strip()));

        model.addAttribute("pagos", db.queryForList("""
            SELECT TOP (100) p.PagoId, p.NumeroRecibo, p.MatriculaId,
                   p.MontoTotal, p.MetodoPago, p.FechaPago, p.Anulado,
                   CONCAT(e.Nombres, ' ', e.Apellidos) AS Estudiante,
                   e.CodigoEstudiante, e.Identidad
            FROM dbo.Pagos p
            INNER JOIN dbo.Matriculas m ON m.MatriculaId = p.MatriculaId
            INNER JOIN dbo.Estudiantes e ON e.EstudianteId = m.EstudianteId
            WHERE (? = '' OR CHARINDEX(LOWER(?), LOWER(CONCAT(
                    p.NumeroRecibo, ' ', p.PagoId, ' ', e.Nombres, ' ', e.Apellidos, ' ',
                    e.CodigoEstudiante, ' ', e.Identidad, ' ', p.MetodoPago, ' ',
                    CONVERT(VARCHAR(30), p.FechaPago, 23)
                  ))) > 0)
            ORDER BY p.PagoId DESC
            """, filtroHistorial.strip(), filtroHistorial.strip()));

        model.addAttribute("totalPendiente", db.queryForObject("""
            SELECT COALESCE(SUM(ec.SaldoPendiente), 0)
            FROM dbo.CuentasPorCobrar c
            INNER JOIN dbo.vw_EstadoCuenta ec ON ec.CuentaId = c.CuentaId
            INNER JOIN dbo.ConceptosCobro cc ON cc.ConceptoId = c.ConceptoId
            WHERE c.Anulada = 0
              AND ec.SaldoPendiente > 0
            """, BigDecimal.class));
        model.addAttribute("cuentasPendientes", abiertas.size());
        return "pagos";
    }

    // VISTAS INDEPENDIENTES DE TESORERÍA
    @GetMapping("/estado")
    public String estado(Model model, Authentication auth,
                         @RequestParam(name = "filtroEstado", defaultValue = "") String filtroEstado) {
        index(model, auth, "", null, filtroEstado, "");
        return "pagos-estado";
    }

    @GetMapping("/historial")
    public String historial(Model model, Authentication auth,
                            @RequestParam(name = "filtroHistorial", defaultValue = "") String filtroHistorial) {
        index(model, auth, "", null, "", filtroHistorial);
        return "pagos-historial";
    }

    @GetMapping("/resumen")
    public String resumen(Model model, Authentication auth) {
        index(model, auth, "", null, "", "");
        model.addAttribute("fechaInforme", java.time.LocalDateTime.now());
        model.addAttribute("totalCobrado", db.queryForObject("""
            SELECT COALESCE(SUM(MontoTotal), 0)
            FROM dbo.Pagos WHERE Anulado = 0
            """, BigDecimal.class));
        model.addAttribute("totalMes", db.queryForObject("""
            SELECT COALESCE(SUM(MontoTotal), 0)
            FROM dbo.Pagos
            WHERE Anulado = 0
              AND FechaPago >= DATEFROMPARTS(YEAR(GETDATE()), MONTH(GETDATE()), 1)
              AND FechaPago < DATEADD(MONTH, 1, DATEFROMPARTS(YEAR(GETDATE()), MONTH(GETDATE()), 1))
            """, BigDecimal.class));
        model.addAttribute("pagosHoy", db.queryForObject("""
            SELECT COUNT(*) FROM dbo.Pagos
            WHERE Anulado = 0 AND FechaPago >= CAST(GETDATE() AS DATE)
              AND FechaPago < DATEADD(DAY, 1, CAST(GETDATE() AS DATE))
            """, Integer.class));
        model.addAttribute("cobradoHoy", db.queryForObject("""
            SELECT COALESCE(SUM(MontoTotal), 0) FROM dbo.Pagos
            WHERE Anulado = 0 AND FechaPago >= CAST(GETDATE() AS DATE)
              AND FechaPago < DATEADD(DAY, 1, CAST(GETDATE() AS DATE))
            """, BigDecimal.class));
        model.addAttribute("totalRecibos", db.queryForObject(
            "SELECT COUNT(*) FROM dbo.Pagos WHERE Anulado = 0", Integer.class));
        model.addAttribute("porMetodo", db.queryForList("""
            SELECT MetodoPago, COUNT(*) AS Cantidad,
                   COALESCE(SUM(MontoTotal), 0) AS Total
            FROM dbo.Pagos WHERE Anulado = 0
            GROUP BY MetodoPago ORDER BY Total DESC
            """));
        model.addAttribute("porConcepto", db.queryForList("""
            SELECT cc.Nombre AS Concepto, COUNT(*) AS Cuentas,
                   COALESCE(SUM(ec.SaldoPendiente), 0) AS Pendiente
            FROM dbo.CuentasPorCobrar c
            JOIN dbo.vw_EstadoCuenta ec ON ec.CuentaId = c.CuentaId
            JOIN dbo.ConceptosCobro cc ON cc.ConceptoId = c.ConceptoId
            WHERE c.Anulada = 0 AND ec.SaldoPendiente > 0
            GROUP BY cc.Nombre ORDER BY Pendiente DESC
            """));
        return "pagos-resumen";
    }

    @PostMapping("/registrar")
    public String pay(@RequestParam long cuentaId,
                      @RequestParam BigDecimal monto,
                      @RequestParam String metodo,
                      @RequestParam(required = false) String referencia,
                      @RequestParam(required = false) String observaciones,
                      Authentication auth,
                      RedirectAttributes flash) {
        access.require(auth, "ADMINISTRADOR", "TESORERIA");
        try {
            if (cuentaId <= 0 || monto == null || monto.signum() <= 0 || monto.scale() > 2) {
                throw new IllegalArgumentException("Indique una cuenta y un monto positivo, con máximo 2 decimales.");
            }
            if (!List.of("EFECTIVO", "TRANSFERENCIA", "TARJETA", "DEPOSITO", "OTRO").contains(metodo)) {
                throw new IllegalArgumentException("Forma de pago no permitida.");
            }
            referencia = referencia == null ? "" : referencia.trim();
            observaciones = observaciones == null ? "" : observaciones.trim();
            if (referencia.length() > 100 || observaciones.length() > 250) {
                throw new IllegalArgumentException("Referencia u observaciones demasiado largas.");
            }
            if ((metodo.equals("TRANSFERENCIA") || metodo.equals("DEPOSITO")) && referencia.isBlank()) {
                throw new IllegalArgumentException("La referencia es obligatoria para transferencia y depósito.");
            }
            // La verificación definitiva del saldo y el registro atómico los hace el procedimiento SQL.
            List<Map<String, Object>> respuesta = db.queryForList("""
                EXEC dbo.sp_RegistrarPagoCuenta
                    @CuentaId = ?,
                    @Monto = ?,
                    @MetodoPago = ?,
                    @RegistradoPorUsuarioId = ?,
                    @Referencia = ?,
                    @Observaciones = ?
                """, cuentaId, monto, metodo, access.userId(auth),
                referencia.isEmpty() ? null : referencia,
                observaciones.isEmpty() ? null : observaciones);
            if (respuesta.isEmpty() || respuesta.get(0).get("PagoId") == null) {
                throw new IllegalStateException("No se recibió un identificador de pago.");
            }
            long pagoId = ((Number) respuesta.get(0).get("PagoId")).longValue();
            return "redirect:/pagos/recibo/" + pagoId;
        } catch (Exception e) {
            flash.addFlashAttribute("error", "No se registró el pago: " + mensajeSeguro(e));
            return "redirect:/pagos";
        }
    }

    @GetMapping("/recibo/{pagoId}")
    public String receipt(@PathVariable long pagoId, Model model, Authentication auth) {
        access.require(auth, "ADMINISTRADOR", "TESORERIA");
        model.addAttribute("navRoles", access.roles(auth));
        List<Map<String, Object>> pagos = db.queryForList("""
            SELECT p.PagoId, p.NumeroRecibo, p.MontoTotal,
                   p.MetodoPago, p.FechaPago, p.Referencia, p.Observaciones,
                   p.Anulado, p.MatriculaId,
                   CONCAT(e.Nombres, ' ', e.Apellidos) AS Estudiante,
                   e.CodigoEstudiante, e.Identidad
            FROM dbo.Pagos p
            INNER JOIN dbo.Matriculas m ON m.MatriculaId = p.MatriculaId
            INNER JOIN dbo.Estudiantes e ON e.EstudianteId = m.EstudianteId
            WHERE p.PagoId = ?
            """, pagoId);
        if (pagos.isEmpty()) {
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND, "Recibo no encontrado");
        }
        model.addAttribute("pago", pagos.get(0));
        model.addAttribute("detalle", db.queryForList("""
            SELECT d.CuentaId, d.MontoAplicado,
                   cc.Nombre AS Concepto, c.PeriodoMes
            FROM dbo.DetallePagos d
            INNER JOIN dbo.CuentasPorCobrar c ON c.CuentaId = d.CuentaId
            INNER JOIN dbo.ConceptosCobro cc ON cc.ConceptoId = c.ConceptoId
            WHERE d.PagoId = ?
            ORDER BY d.CuentaId
            """, pagoId));
        return "pagos-recibo";
    }

    private static String normalizar(String texto) {
        String original = Normalizer.normalize(
            texto == null ? "" : texto.strip(), Normalizer.Form.NFD);
        return original.replaceAll("\\p{M}+", "")
            .toLowerCase(Locale.ROOT);
    }

    private static String mensajeSeguro(Exception e) {
        Throwable c = e;
        while (c.getCause() != null) c = c.getCause();
        String message = c.getMessage();
        if (message == null || message.isBlank()) return "Verifique los datos y vuelva a intentarlo.";
        // No revelar cadenas de conexión o trazas SQL al operador.
        if (message.length() > 350) return "No fue posible completar la operación. Verifique el saldo o contacte a soporte.";
        return message;
    }
}
