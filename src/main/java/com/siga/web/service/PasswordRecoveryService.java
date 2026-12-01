package com.siga.web.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PasswordRecoveryService {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final ObjectProvider<JavaMailSender> senderProvider;
    private final SecureRandom random = new SecureRandom();
    private final boolean enabled;
    private final String from;
    private final String baseUrl;

    public PasswordRecoveryService(JdbcTemplate jdbc, PasswordEncoder encoder,
            ObjectProvider<JavaMailSender> senderProvider,
            @Value("${siga.reset.enabled:false}") boolean enabled,
            @Value("${siga.reset.from:}") String from,
            @Value("${siga.public-base-url:http://localhost:8080}") String baseUrl) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.senderProvider = senderProvider;
        this.enabled = enabled;
        this.from = from;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    // La respuesta HTTP no indica si el correo existe.
    public void solicitar(String correo) {
        if (!enabled || from.isBlank() || senderProvider.getIfAvailable() == null || correo == null) return;
        String normalized = correo.trim();
        if (normalized.length() > 254 || !normalized.contains("@")) return;
        List<Map<String,Object>> users = jdbc.queryForList(
            "SELECT UsuarioId, Correo FROM dbo.Usuarios WHERE LOWER(Correo)=LOWER(?) AND Activo=1", normalized);
        if (users.isEmpty()) return;
        int userId = ((Number)users.get(0).get("UsuarioId")).intValue();
        Integer recent = jdbc.queryForObject(
            "SELECT COUNT(*) FROM dbo.RecuperacionesContrasena WHERE UsuarioId=? AND CreadoEn>DATEADD(MINUTE,-2,SYSUTCDATETIME())", Integer.class, userId);
        if (recent != null && recent > 0) return;
        byte[] bytes = new byte[32];random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbc.update("UPDATE dbo.RecuperacionesContrasena SET UsadoEn=SYSUTCDATETIME() WHERE UsuarioId=? AND UsadoEn IS NULL", userId);
        jdbc.update("INSERT INTO dbo.RecuperacionesContrasena (UsuarioId, TokenHash, ExpiraEn) VALUES (?,?,DATEADD(MINUTE,20,SYSUTCDATETIME()))", userId, sha256(token));
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(from);
        mail.setTo((String)users.get(0).get("Correo"));
        mail.setSubject("SIGAWeb: recuperar contraseña");
        mail.setText("Recibimos una solicitud para restablecer tu contraseña.\n\n"+
            "Abre este enlace (válido por 20 minutos y de un solo uso):\n"+
            baseUrl+"/restablecer-contrasena?token="+token+"\n\n"+
            "Si no solicitaste este cambio, ignora el mensaje. Nunca compartas el enlace.");
        senderProvider.getObject().send(mail);
    }

    public boolean valido(String token) {
        if (!formatoToken(token)) return false;
        Integer count = jdbc.queryForObject(
            "SELECT COUNT(*) FROM dbo.RecuperacionesContrasena rc JOIN dbo.Usuarios u ON u.UsuarioId=rc.UsuarioId " +
            "WHERE rc.TokenHash=? AND rc.UsadoEn IS NULL AND rc.ExpiraEn>SYSUTCDATETIME() AND u.Activo=1",
            Integer.class, sha256(token));
        return count != null && count > 0;
    }

    @Transactional
    public boolean restablecer(String token, String password) {
        if (!formatoToken(token) || !contrasenaValida(password)) return false;
        // Bloqueo de la fila para impedir reutilizar el enlace en peticiones concurrentes.
        List<Integer> userIds = jdbc.query(
            "SELECT rc.UsuarioId FROM dbo.RecuperacionesContrasena rc WITH (UPDLOCK, ROWLOCK) " +
            "JOIN dbo.Usuarios u ON u.UsuarioId=rc.UsuarioId " +
            "WHERE rc.TokenHash=? AND rc.UsadoEn IS NULL AND rc.ExpiraEn>SYSUTCDATETIME() AND u.Activo=1",
            (rs, i) -> rs.getInt(1), sha256(token));
        if (userIds.isEmpty()) return false;
        int userId = userIds.get(0);
        int changed = jdbc.update("UPDATE dbo.RecuperacionesContrasena SET UsadoEn=SYSUTCDATETIME() " +
            "WHERE TokenHash=? AND UsadoEn IS NULL AND ExpiraEn>SYSUTCDATETIME()", sha256(token));
        if (changed != 1) return false;
        jdbc.update("UPDATE dbo.Usuarios SET PasswordHash=? WHERE UsuarioId=? AND Activo=1", encoder.encode(password), userId);
        jdbc.update("UPDATE dbo.RecuperacionesContrasena SET UsadoEn=SYSUTCDATETIME() WHERE UsuarioId=? AND UsadoEn IS NULL", userId);
        return true;
    }

    public boolean contrasenaValida(String password) {
        if (password == null || password.length() < 10 || password.length() > 128) return false;
        return password.matches("(?s).*[A-Za-z].*") && password.matches("(?s).*\\d.*");
    }

    private boolean formatoToken(String token) {
        return token != null && token.matches("[A-Za-z0-9_-]{43}");
    }
    private String sha256(String token) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
}
