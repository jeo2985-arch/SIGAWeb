package com.siga.web.controller;

import com.siga.web.service.Access;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SecretariaResumenController {

    private final JdbcTemplate jdbc;
    private final Access access;

    public SecretariaResumenController(JdbcTemplate jdbc, Access access) {
        this.jdbc = jdbc;
        this.access = access;
    }

    @GetMapping("/secretaria/resumen")
    public String resumen(Authentication usuario, Model model) {
        access.require(usuario, "SECRETARIA", "ADMINISTRADOR", "DIRECTOR");
        model.addAttribute("navRoles", access.roles(usuario));
        model.addAttribute("nombreUsuario", usuario.getName());

        // Indicadores reales, consultados sin modificar registros.
        model.addAttribute("estudiantes", contador("SELECT COUNT(*) FROM dbo.Estudiantes"));
        model.addAttribute("matriculas", contador("SELECT COUNT(*) FROM dbo.Matriculas"));
        model.addAttribute("docentes", contador("SELECT COUNT(*) FROM dbo.Docentes"));
        model.addAttribute("secciones", contador("SELECT COUNT(*) FROM dbo.Secciones"));

        // No se consulta la tabla complementaria de documentos hasta confirmar
        // que el script de ampliacion haya sido ejecutado en esta base de datos.
        return "secretaria-resumen";
    }

    private int contador(String sql) {
        Integer cantidad = jdbc.queryForObject(sql, Integer.class);
        return cantidad == null ? 0 : cantidad;
    }
}
