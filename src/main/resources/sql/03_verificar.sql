SELECT DB_NAME() BaseActual;
SELECT COUNT(*) Tablas FROM sys.tables WHERE schema_id=SCHEMA_ID('dbo');
SELECT name Vista FROM sys.views WHERE schema_id=SCHEMA_ID('dbo') ORDER BY name;
SELECT name Procedimiento FROM sys.procedures WHERE schema_id=SCHEMA_ID('dbo');
SELECT name Rol FROM dbo.Roles ORDER BY name;
SELECT name FROM sys.triggers WHERE parent_class=1;
