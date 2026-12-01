-- Ejecutar UNA vez en SIGA_DB. No modifica las contraseñas actuales.
IF OBJECT_ID('dbo.RecuperacionesContrasena','U') IS NULL
BEGIN
    CREATE TABLE dbo.RecuperacionesContrasena (
        RecuperacionId BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
        UsuarioId INT NOT NULL,
        TokenHash CHAR(64) NOT NULL,
        CreadoEn DATETIME2 NOT NULL DEFAULT SYSUTCDATETIME(),
        ExpiraEn DATETIME2 NOT NULL,
        UsadoEn DATETIME2 NULL,
        CONSTRAINT FK_RecuperacionesContrasena_Usuarios FOREIGN KEY (UsuarioId)
            REFERENCES dbo.Usuarios(UsuarioId),
        CONSTRAINT UQ_RecuperacionesContrasena_Token UNIQUE (TokenHash)
    );
    CREATE INDEX IX_Recuperaciones_Usuario_Fecha
        ON dbo.RecuperacionesContrasena(UsuarioId, CreadoEn DESC);
END;
GO
