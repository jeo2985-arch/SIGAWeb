-- SIGAWeb | Azure SQL Database
-- Procedimiento seguro para registrar un pago en UNA cuenta por cobrar.
-- Ejecutar conectado a SIGA_DB. No elimina ni modifica tablas existentes.
-- Requiere que usuarios de cobro tengan rol ADMINISTRADOR o TESORERIA.
-- Para consistencia, el backend debe registrar pagos SOLO mediante este procedimiento.

CREATE OR ALTER PROCEDURE dbo.sp_RegistrarPagoColegiatura
    @CuentaId BIGINT,
    @Monto DECIMAL(12,2),
    @MetodoPago NVARCHAR(30),
    @RegistradoPorUsuarioId INT,
    @NumeroRecibo NVARCHAR(40) = NULL,
    @Referencia NVARCHAR(100) = NULL,
    @Observaciones NVARCHAR(250) = NULL
AS
BEGIN
    SET NOCOUNT ON;
    SET XACT_ABORT ON;

    IF @CuentaId IS NULL OR @Monto IS NULL OR @Monto <= 0
        THROW 51001, N'Cuenta y monto positivo son obligatorios.', 1;

    IF @MetodoPago IS NULL OR @MetodoPago NOT IN
       (N'EFECTIVO', N'TRANSFERENCIA', N'TARJETA', N'DEPOSITO', N'OTRO')
        THROW 51002, N'Metodo de pago no permitido.', 1;

    IF @RegistradoPorUsuarioId IS NULL
        THROW 51003, N'Debe identificar al usuario que registra el pago.', 1;

    IF @NumeroRecibo IS NOT NULL AND LEN(LTRIM(RTRIM(@NumeroRecibo))) = 0
        THROW 51004, N'El numero de recibo no puede estar vacio.', 1;

    DECLARE @MatriculaId BIGINT,
            @MontoCargo DECIMAL(12,2),
            @Abonado DECIMAL(12,2),
            @SaldoAntes DECIMAL(12,2),
            @PagoId BIGINT,
            @Recibo NVARCHAR(40);

    BEGIN TRY
        BEGIN TRANSACTION;

        -- Serializa operaciones del mismo cargo, incluso con varias sesiones.
        SELECT @MatriculaId = c.MatriculaId,
               @MontoCargo = c.Monto
        FROM dbo.CuentasPorCobrar AS c WITH (UPDLOCK, HOLDLOCK)
        INNER JOIN dbo.ConceptosCobro AS cc ON cc.ConceptoId = c.ConceptoId
        WHERE c.CuentaId = @CuentaId
          AND c.Anulada = 0
          AND cc.EsMensualidad = 1;

        IF @MatriculaId IS NULL
            THROW 51005, N'La colegiatura no existe, esta anulada o no es mensual.', 1;

        IF NOT EXISTS (
            SELECT 1
            FROM dbo.Usuarios AS u
            INNER JOIN dbo.UsuarioRoles AS ur ON ur.UsuarioId = u.UsuarioId
            INNER JOIN dbo.Roles AS r ON r.RolId = ur.RolId
            WHERE u.UsuarioId = @RegistradoPorUsuarioId
              AND u.Activo = 1
              AND r.Nombre IN (N'ADMINISTRADOR', N'TESORERIA')
        )
            THROW 51006, N'Usuario inactivo o sin permiso de Tesoreria/Administrador.', 1;

        SELECT @Abonado = COALESCE(SUM(d.MontoAplicado), CONVERT(DECIMAL(12,2),0))
        FROM dbo.DetallePagos AS d
        INNER JOIN dbo.Pagos AS p ON p.PagoId = d.PagoId
        WHERE d.CuentaId = @CuentaId
          AND d.MatriculaId = @MatriculaId
          AND p.Anulado = 0;

        SET @SaldoAntes = @MontoCargo - @Abonado;

        IF @SaldoAntes <= 0 OR @Monto > @SaldoAntes
            THROW 51007, N'El monto excede el saldo disponible de la colegiatura.', 1;

        -- Recibo unico generado automaticamente si no se proporciona.
        SET @Recibo = COALESCE(@NumeroRecibo, N'R-' + CONVERT(NVARCHAR(36), NEWID()));

        IF EXISTS (SELECT 1 FROM dbo.Pagos WHERE NumeroRecibo = @Recibo)
            THROW 51008, N'El numero de recibo ya existe.', 1;

        INSERT INTO dbo.Pagos
        (
            MatriculaId, NumeroRecibo, MontoTotal, MetodoPago,
            Referencia, RegistradoPorUsuarioId, Observaciones
        )
        VALUES
        (
            @MatriculaId, @Recibo, @Monto, @MetodoPago,
            @Referencia, @RegistradoPorUsuarioId, @Observaciones
        );

        SET @PagoId = CONVERT(BIGINT, SCOPE_IDENTITY());

        INSERT INTO dbo.DetallePagos
            (PagoId, CuentaId, MatriculaId, MontoAplicado)
        VALUES
            (@PagoId, @CuentaId, @MatriculaId, @Monto);

        COMMIT TRANSACTION;

        SELECT @PagoId AS PagoId,
               @Recibo AS NumeroRecibo,
               @MatriculaId AS MatriculaId,
               @CuentaId AS CuentaId,
               @Monto AS MontoAplicado,
               @SaldoAntes - @Monto AS SaldoRestante;
    END TRY
    BEGIN CATCH
        IF XACT_STATE() <> 0 ROLLBACK TRANSACTION;
        THROW;
    END CATCH;
END;
GO

-- Verificacion (no registra pagos):
SELECT SCHEMA_NAME(schema_id) AS Esquema, name AS Procedimiento
FROM sys.procedures
WHERE name = N'sp_RegistrarPagoColegiatura';
GO

-- Prueba orientativa SOLO cuando existan registros reales/de prueba:
-- EXEC dbo.sp_RegistrarPagoColegiatura
--     @CuentaId = 1,
--     @Monto = 500.00,
--     @MetodoPago = N'EFECTIVO',
--     @RegistradoPorUsuarioId = 1;
-- SELECT * FROM dbo.vw_EstadoCuenta WHERE CuentaId = 1;
