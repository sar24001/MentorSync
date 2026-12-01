# MentorSync

Aplicación de escritorio para gestionar tutorías académicas entre pares. Proyecto de Programación de Escritorio G3 de la Universidad Americana (UAM).

## Funciones

| Rol | Funciones principales |
| --- | --- |
| Coordinador | Consulta la ficha académica por CIF para habilitar tutores, agenda sesiones, valida horas y exporta reportes. |
| Tutor | Consulta sus sesiones y marca las tutorías que impartió. |
| Estudiante | Consulta sus tutorías, confirma su participación y puede dejar una reseña. |

## Requisitos

- JDK 26, según la configuración de `pom.xml` en la rama `lenin`.
- JDK 26, según la configuración de `pom.xml`.
- PostgreSQL y acceso a una base de desarrollo. pgAdmin es opcional.
- IntelliJ IDEA o la terminal. El proyecto incluye Maven Wrapper.

## Ejecutar en Windows

1. Cloná el repositorio y cambiá a la rama `lenin`.
1. Cloná el repositorio y abrí la carpeta del proyecto.

   ```powershell
   git clone https://github.com/sar24001/MentorSync.git
   cd MentorSync
   git switch lenin
   ```

2. Para una instalación nueva, ejecutá primero `CREATE DATABASE mentorsync_db;` conectado a la base `postgres`. Después abrí una conexión a `mentorsync_db` y ejecutá el resto del [script inicial](src/main/java/uam/edu/ni/mentorsync/bd/mentorsync_script.sql) para crear los esquemas, las tablas y los datos de prueba. Si ya tenés una instalación, revisá el [script de actualizaciones](src/main/resources/db/mentorsync-actualizaciones.sql).
3. En IntelliJ, abrí la carpeta como proyecto Maven, seleccioná el JDK 26 y ejecutá `Launcher.java`. Si preferís PowerShell, usá `.\mvnw.cmd javafx:run` desde la raíz del proyecto.
4. Si al arrancar se solicita una contraseña, ingresá la del usuario de PostgreSQL. En la pantalla de inicio de sesión ingresá el CIF y la contraseña de una cuenta de prueba cargada en MentorSync.

## Conexiones

| Variable | Uso |
| --- | --- |
| `MENTORSYNC_DB_URL` | Conexión de la aplicación. Por defecto usa `jdbc:postgresql://localhost:5432/mentorsync_db`. |
| `MENTORSYNC_DB_USER` | Usuario de PostgreSQL. Por defecto usa `postgres`. |
| `MENTORSYNC_DB_PASSWORD` | Contraseña de PostgreSQL. Si falta, la aplicación la solicita al arrancar. |
| `MENTORSYNC_SUPABASE_URL` y `MENTORSYNC_SUPABASE_PUBLISHABLE_KEY` | Configuran la consulta REST del catálogo académico de prueba. |
| `SMTP_HOST` y `SMTP_PORT` | Servidor de recordatorios. Por defecto usa `smtp.gmail.com` y `587` con STARTTLS. El puerto `465` utiliza TLS directo. |
| `SMTP_USER` y `SMTP_PASS` | Correo remitente y credencial SMTP. Para Gmail, usá una contraseña de aplicación. Si faltan, se omite el envío automático. |
| `MENTORSYNC_CATALOGO_PRIVADO_JDBC`, `MENTORSYNC_CATALOGO_PRIVADO_USUARIO` y `MENTORSYNC_CATALOGO_PRIVADO_PASSWORD` | Configuran la consulta JDBC del catálogo privado con un usuario lector autorizado. |

Guardá las contraseñas en la configuración local de ejecución. El catálogo académico que consulta **Registro de Tutor** y la base de cuentas que usa el inicio de sesión se configuran por separado.

Al abrir Sesiones y Horas se procesan las tutorías programadas que todavía no comenzaron, desde hoy hasta los próximos dos días. Coordinación puede enviar o reenviar un recordatorio con **Enviar Recordatorio**. Cada envío incluye un correo para el tutor y otro para el estudiante; la sesión se marca como notificada cuando ambos son aceptados por SMTP. Al cambiar su fecha u horario, queda pendiente un nuevo recordatorio. El procesamiento automático requiere que la aplicación esté abierta y se cargue la vista de sesiones.

## Estructura del proyecto

- `controller` y archivos FXML para las pantallas de JavaFX.
- `service` para reglas de negocio, consultas académicas y generación de reportes.
- `dao`, `model` y `util` para el acceso a PostgreSQL, las entidades y la configuración de Hibernate.

## Equipo

- Josué David Espinoza Ramírez
- Maria Alejandra Sarante Salinas
- Luis Lenin Aguirre Vilchez
