package uam.edu.ni.mentorsync.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import uam.edu.ni.mentorsync.dao.CatalogoPrivadoDAO;
import uam.edu.ni.mentorsync.model.EstudianteApiDTO;
import uam.edu.ni.mentorsync.util.SesionActual;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

public class EstudianteService {
    private static final String URL_API =
            "https://gist.githubusercontent.com/sar24001/55b0fea24d086178d4a268b1550a8814/raw/4b24be81c6003bcb1e36ff045074de1cf8d67f66/estudiantes.json";

    private HttpClient cliente;
    private final ObjectMapper json = new ObjectMapper();

    private synchronized HttpClient cliente() {
        if (cliente == null) {
            cliente = HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();
        }
        return cliente;
    }

    public Optional<EstudianteApiDTO> buscar(String cif) throws IOException, InterruptedException {
        if (cif == null || !cif.trim().matches("[0-9]{8}")) {
            throw new IllegalArgumentException("El CIF debe tener 8 dígitos.");
        }
        String cifBuscado = cif.trim();

        String supabase = System.getenv("MENTORSYNC_SUPABASE_URL");
        String llave = System.getenv("MENTORSYNC_SUPABASE_PUBLISHABLE_KEY");
        if (llave != null) llave = llave.trim();
        boolean usarSupabase = supabase != null && !supabase.isBlank();
        if (usarSupabase && (llave == null || !llave.startsWith("sb_publishable_"))) {
            throw new IOException("Configura la clave publicable del catálogo de Supabase.");
        }
        if (!usarSupabase && llave != null && !llave.isBlank()) {
            throw new IOException("Configura la URL del catálogo de Supabase.");
        }

        URI url = URI.create(URL_API);
        if (usarSupabase) {
            URI proyecto;
            try {
                proyecto = URI.create(supabase.trim());
            } catch (IllegalArgumentException error) {
                throw new IOException("La URL del proyecto Supabase no es válida.", error);
            }
            if (!"https".equalsIgnoreCase(proyecto.getScheme()) || proyecto.getHost() == null
                    || proyecto.getRawUserInfo() != null || proyecto.getRawQuery() != null
                    || proyecto.getRawFragment() != null || (proyecto.getPath() != null
                    && !proyecto.getPath().isEmpty() && !"/".equals(proyecto.getPath()))) {
                throw new IOException("Usa la URL HTTPS del proyecto Supabase, sin ruta adicional.");
            }
            String recurso = "/rest/v1/estudiantes?cif=eq." + cifBuscado
                    + "&select=cif,nombre,correo,carrera,anioCarrera,semestre,activo,"
                    + "clasesCursadas:clases_cursadas(codigo,nombre,nota)";
            url = proyecto.resolve(recurso);
        }

        HttpRequest.Builder solicitud = HttpRequest.newBuilder(url)
                .timeout(Duration.ofSeconds(8))
                .header("Accept", "application/json")
                .GET();

        if (usarSupabase) {
            solicitud.header("apikey", llave);
        }
        HttpResponse<byte[]> respuesta = cliente().send(solicitud.build(), HttpResponse.BodyHandlers.ofByteArray());

        Optional<EstudianteApiDTO> publico = switch (respuesta.statusCode()) {
            case 200 -> {
                EstudianteApiDTO[] estudiantes = json.readValue(respuesta.body(), EstudianteApiDTO[].class);
                if (estudiantes == null || Arrays.stream(estudiantes).anyMatch(Objects::isNull)) {
                    throw new IOException("La API académica devolvió una lista de estudiantes inválida.");
                }
                yield Arrays.stream(estudiantes).filter(estudiante -> cifBuscado.equals(estudiante.cif())).findFirst();
            }
            case 404 -> { if (usarSupabase) throw new IOException("No se encontró el catálogo en Supabase."); yield Optional.empty(); }
            default -> throw errorConsulta(respuesta.statusCode(), usarSupabase);
        };
        var actor = SesionActual.getUsuario();
        if (publico.isEmpty() && actor != null && "COORDINADOR".equals(actor.getRol())) {
            return new CatalogoPrivadoDAO().buscar(cifBuscado);
        }
        return publico;
    }

    private IOException errorConsulta(int estado, boolean supabase) {
        if (supabase) {
            String mensaje = switch (estado) {
                case 400 -> "Supabase rechazó la consulta. Revisa las columnas de estudiantes y la relación con clases_cursadas.";
                case 401 -> "Supabase no autorizó la consulta. Revisa la clave publicable y el acceso al proyecto.";
                case 403 -> "Supabase denegó el acceso al catálogo. Revisa los permisos de lectura y las políticas RLS de estudiantes y clases_cursadas.";
                case 429 -> "Supabase recibió demasiadas consultas. Espera un momento e inténtalo nuevamente.";
                default -> "No se pudo consultar el catálogo de Supabase.";
            };
            return new IOException(mensaje + " (HTTP " + estado + ").");
        }
        return new IOException("Respuesta inesperada de la API académica (HTTP " + estado + ").");
    }
}
