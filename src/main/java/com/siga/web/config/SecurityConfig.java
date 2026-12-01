
package com.siga.web.config;

import java.util.List;
import java.util.Locale;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;

@Configuration
public class SecurityConfig {

    // CIFRADO DE CONTRASEÑAS
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    // USUARIOS Y ROLES DESDE AZURE SQL
    @Bean
    public UserDetailsService users(JdbcTemplate jdbc) {

        return email -> {

            var usuarios = jdbc.queryForList(
                """
                SELECT UsuarioId, Correo, PasswordHash, Activo
                FROM dbo.Usuarios
                WHERE LOWER(Correo) = LOWER(?)
                """,
                email
            );

            if (usuarios.isEmpty()) {
                throw new UsernameNotFoundException(
                    "Usuario no encontrado"
                );
            }

            var usuario = usuarios.get(0);

            List<SimpleGrantedAuthority> roles = jdbc.query(
                """
                SELECT r.Nombre
                FROM dbo.UsuarioRoles ur
                INNER JOIN dbo.Roles r
                    ON r.RolId = ur.RolId
                WHERE ur.UsuarioId = ?
                """,
                (rs, numero) -> new SimpleGrantedAuthority(
                    "ROLE_" + rs.getString("Nombre")
                        .trim()
                        .toUpperCase(Locale.ROOT)
                ),
                usuario.get("UsuarioId")
            );

            return new User(
                (String) usuario.get("Correo"),
                (String) usuario.get("PasswordHash"),
                Boolean.TRUE.equals(usuario.get("Activo")),
                true,
                true,
                true,
                roles
            );
        };
    }

    // CONFIGURACIÓN DE SEGURIDAD
    @Bean
    public SecurityFilterChain security(HttpSecurity http)
            throws Exception {

        return http
            .authorizeHttpRequests(auth -> auth

                // RECURSOS PÚBLICOS
                .requestMatchers(
                    "/css/**",
                    "/js/**",
                    "/images/**",
                    "/favicon.ico",
                    "/login",
                    "/error",
                    "/recuperar-contrasena",
                    "/recuperar-contrasena/**",
                    "/restablecer-contrasena",
                    "/restablecer-contrasena/**"
                ).permitAll()

                // DIRECCIÓN
                .requestMatchers(
                    "/direccion",
                    "/direccion/**"
                ).hasAnyRole(
                    "DIRECTOR", "ADMINISTRADOR"
                )

                // SECRETARÍA Y REGISTRO DE NOTAS
                .requestMatchers(
                    "/secretaria",
                    "/secretaria/**"
                ).hasAnyRole(
                    "SECRETARIA",
                    "DIRECTOR",
                    "ADMINISTRADOR"
                )

                // TESORERÍA
                .requestMatchers(
                    "/tesoreria",
                    "/tesoreria/**"
                ).hasAnyRole(
                    "TESORERIA",
                    "ADMINISTRADOR"
                )

                // CONFIGURACIÓN INSTITUCIONAL
                .requestMatchers(
                    "/ampliacion/admin",
                    "/ampliacion/admin/**"
                ).hasRole("ADMINISTRADOR")

                // ACTAS E HISTORIAL
                .requestMatchers(
                    "/ampliacion/secretaria",
                    "/ampliacion/secretaria/**"
                ).hasAnyRole(
                    "SECRETARIA",
                    "DIRECTOR",
                    "ADMINISTRADOR"
                )

                // ACUMULATIVOS
                .requestMatchers(
                    "/ampliacion/acumulativos",
                    "/ampliacion/acumulativos/**"
                ).hasAnyRole(
                    "DOCENTE",
                    "DIRECTOR",
                    "ADMINISTRADOR"
                )

                // HORARIOS
                .requestMatchers(
                    "/ampliacion/horarios",
                    "/ampliacion/horarios/**"
                ).hasAnyRole(
                    "SECRETARIA",
                    "DIRECTOR",
                    "ADMINISTRADOR"
                )

                // FAMILIAS
                .requestMatchers(
                    "/ampliacion/familias",
                    "/ampliacion/familias/**"
                ).hasAnyRole(
                    "SECRETARIA",
                    "ADMINISTRADOR"
                )

                // REPORTES AMPLIADOS
                .requestMatchers(
                    "/ampliacion/reportes",
                    "/ampliacion/reportes/**"
                ).hasAnyRole(
                    "DOCENTE",
                    "SECRETARIA",
                    "DIRECTOR",
                    "ADMINISTRADOR"
                )

                // DOCENCIA
                .requestMatchers(
                    "/docencia",
                    "/docencia/**"
                ).hasAnyRole(
                    "DOCENTE",
                    "DIRECTOR",
                    "ADMINISTRADOR"
                )

                // REPORTES ACADÉMICOS
                .requestMatchers(
                    "/reportes",
                    "/reportes/**"
                ).hasAnyRole(
                    "DOCENTE",
                    "SECRETARIA",
                    "DIRECTOR",
                    "ADMINISTRADOR"
                )

                // ADMINISTRACIÓN
                .requestMatchers(
                    "/admin",
                    "/admin/**",
                    "/usuarios",
                    "/usuarios/**"
                ).hasRole("ADMINISTRADOR")

                // PAGOS Y COLEGIATURAS
                .requestMatchers(
                    "/pagos",
                    "/pagos/**",
                    "/cobros",
                    "/cobros/**",
                    "/colegiaturas",
                    "/colegiaturas/**"
                ).hasAnyRole(
                    "TESORERIA",
                    "ADMINISTRADOR"
                )

                // ESTUDIANTES
                .requestMatchers(
                    "/portal",
                    "/portal/**"
                ).hasRole("ESTUDIANTE")

                // CRUD GENERAL
                .requestMatchers(
                    "/modulo",
                    "/modulo/**"
                ).hasAnyRole(
                    "ADMINISTRADOR",
                    "DIRECTOR",
                    "DOCENTE",
                    "SECRETARIA",
                    "TESORERIA"
                )

                .anyRequest().authenticated()
            )

            // LOGIN
            .formLogin(form -> form
                .loginPage("/login")
                .successHandler(
                    (request, response, authentication) -> {

                        String destino =
                            destinoPorRol(authentication);

                        response.sendRedirect(
                            request.getContextPath() + destino
                        );
                    }
                )
                .permitAll()
            )

            // CERRAR SESIÓN
            .logout(logout -> logout
                .logoutUrl("/logout")
                .logoutSuccessUrl("/login?logout")
                .invalidateHttpSession(true)
                .clearAuthentication(true)
                .deleteCookies("JSESSIONID")
                .permitAll()
            )

            // SEGURIDAD DE SESIÓN
            .sessionManagement(session -> session
                .sessionFixation(fixation ->
                    fixation.migrateSession()
                )
            )

            .build();
    }

    // VERIFICAR ROLES
    private static boolean tieneRol(
            Authentication usuario,
            String rol) {

        return usuario != null
            && usuario.getAuthorities()
                .stream()
                .anyMatch(autoridad ->
                    autoridad.getAuthority()
                        .equals("ROLE_" + rol)
                );
    }

    // DESTINO SEGÚN EL ROL
    private static String destinoPorRol(
            Authentication usuario) {

        if (tieneRol(usuario, "ADMINISTRADOR")) {
            return "/";
        }

        if (tieneRol(usuario, "DIRECTOR")) {
            return "/direccion";
        }

        if (tieneRol(usuario, "DOCENTE")) {
            return "/docencia/resumen";
        }

        if (tieneRol(usuario, "SECRETARIA")) {
            return "/secretaria/resumen";
        }

        if (tieneRol(usuario, "TESORERIA")) {
            return "/tesoreria/resumen";
        }

        if (tieneRol(usuario, "ESTUDIANTE")) {
            return "/portal";
        }

        return "/inicio";
    }
}
