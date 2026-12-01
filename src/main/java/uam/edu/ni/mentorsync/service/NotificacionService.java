package uam.edu.ni.mentorsync.service;

import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import uam.edu.ni.mentorsync.dao.TutoriaDAO;
import uam.edu.ni.mentorsync.dao.TutoriaDAO.DatosNotificacion;
import uam.edu.ni.mentorsync.util.SesionActual;

import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;

public class NotificacionService {
    private static final System.Logger REGISTRO = System.getLogger(NotificacionService.class.getName());
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private final TutoriaDAO dao;
    private final Map<String, String> entorno;

    public record Resultado(int enviadas, int fallidas, String mensaje) {
        public boolean exito() { return enviadas > 0 && fallidas == 0; }
    }

    private record Configuracion(String servidor, int puerto, String usuario, String clave) {
    }

    public NotificacionService() {
        this(new TutoriaDAO(), System.getenv());
    }

    public NotificacionService(TutoriaDAO dao, Map<String, String> entorno) {
        this.dao = Objects.requireNonNull(dao);
        this.entorno = Map.copyOf(entorno);
    }

    public Resultado procesarRecordatoriosProximos() {
        Configuracion configuracion;
        try {
            configuracion = leerConfiguracion();
        } catch (IllegalStateException error) {
            return new Resultado(0, 0, error.getMessage());
        }
        int enviadas = 0;
        int fallidas = 0;
        for (DatosNotificacion tutoria : dao.listarTutoriasProximas()) {
            try {
                if (dao.procesarRecordatorio(tutoria.id(), false, datos -> enviar(datos, configuracion))) enviadas++;
            } catch (RuntimeException error) {
                fallidas++;
                REGISTRO.log(System.Logger.Level.WARNING, "No se pudo enviar el recordatorio de la tutoría {0}.", tutoria.id());
            }
        }
        String mensaje = "Recordatorios enviados para " + enviadas + " tutoría(s), a tutores y estudiantes."
                + (fallidas == 0 ? "" : " Pendientes por error: " + fallidas + ".");
        return new Resultado(enviadas, fallidas, mensaje);
    }

    public Resultado enviarRecordatorioPorId(long tutoriaId) {
        var actor = SesionActual.getUsuario();
        if (actor == null || !"COORDINADOR".equals(actor.getRol())) {
            throw new IllegalStateException("Solo coordinación puede enviar recordatorios manuales.");
        }
        try {
            Configuracion configuracion = leerConfiguracion();
            if (dao.buscarDatosNotificacion(tutoriaId).isEmpty()) {
                return new Resultado(0, 1, "Selecciona una tutoría que continúe en estado PROGRAMADA.");
            }
            boolean enviada = dao.procesarRecordatorio(tutoriaId, true, datos -> enviar(datos, configuracion));
            return enviada ? new Resultado(1, 0, "Recordatorio enviado al tutor y al estudiante.")
                    : new Resultado(0, 1, "La tutoría cambió de estado o su recordatorio se está enviando. Inténtalo nuevamente.");
        } catch (IllegalStateException error) {
            return new Resultado(0, 1, error.getMessage());
        }
    }

    private Configuracion leerConfiguracion() {
        String usuario = entorno.get("SMTP_USER");
        String clave = entorno.get("SMTP_PASS");
        if (usuario == null || usuario.isBlank() || clave == null || clave.isBlank()) {
            throw new IllegalStateException("El envío de recordatorios no está configurado. Configura SMTP_USER y SMTP_PASS.");
        }
        String servidor = entorno.getOrDefault("SMTP_HOST", "smtp.gmail.com").strip();
        int puerto;
        try {
            puerto = Integer.parseInt(entorno.getOrDefault("SMTP_PORT", "587").strip());
        } catch (NumberFormatException error) {
            throw new IllegalStateException("SMTP_PORT debe ser un número entre 1 y 65535.");
        }
        if (servidor.isBlank() || puerto < 1 || puerto > 65535) {
            throw new IllegalStateException("Revisa SMTP_HOST y SMTP_PORT para enviar recordatorios.");
        }
        return new Configuracion(servidor, puerto, usuario.strip(), clave);
    }

    private void enviar(DatosNotificacion datos, Configuracion configuracion) {
        Properties propiedades = new Properties();
        propiedades.setProperty("mail.smtp.auth", "true");
        propiedades.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        propiedades.setProperty("mail.smtp.ssl.enable", Boolean.toString(configuracion.puerto() == 465));
        propiedades.setProperty("mail.smtp.starttls.enable", Boolean.toString(configuracion.puerto() != 465));
        propiedades.setProperty("mail.smtp.starttls.required", Boolean.toString(configuracion.puerto() != 465));
        propiedades.setProperty("mail.smtp.connectiontimeout", "5000");
        propiedades.setProperty("mail.smtp.timeout", "8000");
        propiedades.setProperty("mail.smtp.writetimeout", "8000");
        propiedades.setProperty("mail.smtp.quitwait", "false");
        Session sesion = Session.getInstance(propiedades);
        Transport transporte = null;
        try {
            InternetAddress remitente = direccion(configuracion.usuario(), "remitente");
            InternetAddress tutor = direccion(datos.correoTutor(), "tutor");
            InternetAddress estudiante = direccion(datos.correoEstudiante(), "estudiante");
            MimeMessage correoTutor = crearMensaje(sesion, remitente, tutor, datos.nombreTutor(),
                    "Estudiante: " + datos.nombreEstudiante(), datos);
            MimeMessage correoEstudiante = crearMensaje(sesion, remitente, estudiante, datos.nombreEstudiante(),
                    "Tutor: " + datos.nombreTutor(), datos);
            transporte = sesion.getTransport("smtp");
            transporte.connect(configuracion.servidor(), configuracion.puerto(), configuracion.usuario(), configuracion.clave());
            transporte.sendMessage(correoTutor, correoTutor.getAllRecipients());
            transporte.sendMessage(correoEstudiante, correoEstudiante.getAllRecipients());
        } catch (AuthenticationFailedException error) {
            throw new IllegalStateException("No se pudo autenticar el correo remitente. Revisa SMTP_USER y SMTP_PASS.");
        } catch (MessagingException error) {
            throw new IllegalStateException("No se pudieron enviar ambos correos. Revisa la conexión y la configuración SMTP.");
        } finally {
            if (transporte != null) {
                try {
                    transporte.close();
                } catch (MessagingException error) {
                    REGISTRO.log(System.Logger.Level.DEBUG, "No se pudo cerrar la conexión SMTP.");
                }
            }
        }
    }

    private InternetAddress direccion(String correo, String participante) throws MessagingException {
        if (correo == null || correo.isBlank() || correo.indexOf('\r') >= 0 || correo.indexOf('\n') >= 0) {
            throw new IllegalStateException("El " + participante + " no tiene un correo válido registrado.");
        }
        InternetAddress direccion = new InternetAddress(correo.strip(), true);
        direccion.validate();
        if (direccion.getPersonal() != null || !direccion.getAddress().contains("@")) {
            throw new IllegalStateException("El " + participante + " no tiene un correo válido registrado.");
        }
        return direccion;
    }

    private MimeMessage crearMensaje(Session sesion, InternetAddress remitente, InternetAddress destinatario,
                                     String nombre, String contraparte, DatosNotificacion datos) throws MessagingException {
        MimeMessage mensaje = new MimeMessage(sesion);
        mensaje.setFrom(remitente);
        mensaje.setRecipient(Message.RecipientType.TO, destinatario);
        mensaje.setSubject("Recordatorio de tutoría: " + datos.asignatura(), "UTF-8");
        mensaje.setSentDate(new Date());
        mensaje.setText("Hola, " + nombre + ":\n\nTe recordamos tu próxima sesión de tutoría en MentorSync.\n\n"
                + "Asignatura: " + datos.asignatura() + "\nFecha: " + datos.fecha().format(FECHA)
                + "\nHorario: " + datos.horaInicio().format(HORA) + " a " + datos.horaFin().format(HORA)
                + "\n" + contraparte + "\n\nPor favor, asiste puntualmente.\n\nMentorSync", "UTF-8");
        mensaje.saveChanges();
        return mensaje;
    }
}
