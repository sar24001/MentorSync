package uam.edu.ni.mentorsync.service;

import uam.edu.ni.mentorsync.dao.AsignaturaDAO;
import uam.edu.ni.mentorsync.dao.UsuarioDAO;
import uam.edu.ni.mentorsync.model.*;
import uam.edu.ni.mentorsync.util.TextoAcademico;
import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

public class AsignaturaService {
    private final AsignaturaDAO dao;
    private final UsuarioDAO usuarios;
    private final EstudianteService academico;

    public AsignaturaService() {
        this(new AsignaturaDAO(), new UsuarioDAO(), new EstudianteService());
    }

    public AsignaturaService(AsignaturaDAO dao, UsuarioDAO usuarios, EstudianteService academico) {
        this.dao = Objects.requireNonNull(dao);
        this.usuarios = Objects.requireNonNull(usuarios);
        this.academico = Objects.requireNonNull(academico);
    }

    public record Resultado(boolean exito, String mensaje) {}
    public record MateriasDisponibles(List<MateriaTutor> materias, int sinCatalogo, int inactivas) {}

    public List<MateriaCatalogo> listar(Usuario actor, boolean inactivas) {
        exigirCoordinador(actor);
        return dao.listar(inactivas);
    }

    public Resultado guardar(Usuario actor, Long id, String codigo, String nombre) {
        exigirCoordinador(actor);
        String codigoLimpio = TextoAcademico.limpiarCodigo(codigo);
        String nombreLimpio = TextoAcademico.limpiarNombre(nombre);
        if (nombreLimpio.isEmpty() || nombreLimpio.length() > 100
                || codigoLimpio.isEmpty() || codigoLimpio.length() > 20) {
            return new Resultado(false, "Escribe un código de hasta 20 caracteres y un nombre de hasta 100 caracteres.");
        }
        boolean exito = id == null ? dao.crear(codigoLimpio, nombreLimpio) : dao.actualizar(id, codigoLimpio, nombreLimpio);
        return new Resultado(exito, exito ? "Materia guardada." : "El código o nombre ya existe, o la materia ya no está disponible.");
    }

    public Resultado cambiarEstado(Usuario actor, long id, boolean activa) {
        exigirCoordinador(actor);
        boolean exito = dao.cambiarEstado(id, activa);
        return new Resultado(exito, exito ? (activa ? "Materia reactivada." : "Materia desactivada.") : "La materia ya no existe.");
    }

    public MateriasDisponibles materiasTutor(Usuario actor, String cif) throws IOException, InterruptedException {
        return cruzarMaterias(cif, consultarClases(actor, cif));
    }

    public MateriasDisponibles actualizarMateriasTutor(Usuario actor, String cif) throws IOException, InterruptedException {
        List<ClaseCursadaDTO> clases = consultarClases(actor, cif);
        dao.sincronizar(clases, false);
        return cruzarMaterias(cif, clases);
    }

    public Resultado sincronizarMaterias(Usuario actor) throws IOException, InterruptedException {
        exigirCoordinador(actor);
        List<String> carnets = usuarios.listarCarnetsTutoresActivos();
        if (carnets.isEmpty()) return new Resultado(false, "No hay tutores activos para consultar en la API.");
        Map<String, ClaseCursadaDTO> materias = new LinkedHashMap<>();
        int sinDatos = 0;
        for (String carnet : carnets) {
            Optional<EstudianteApiDTO> estudiante = academico.buscar(carnet);
            if (estudiante.isEmpty()) {
                sinDatos++;
                continue;
            }
            for (ClaseCursadaDTO clase : clasesAprobadas(estudiante.get())) {
                materias.putIfAbsent(TextoAcademico.claveNombre(clase.nombre()), clase);
            }
        }
        if (materias.isEmpty()) return new Resultado(false, "No se encontraron materias aprobadas con nota de 85 o más en los tutores consultados.");
        int sincronizadas = dao.sincronizar(List.copyOf(materias.values()), true);
        return new Resultado(true, "Materias sincronizadas: " + sincronizadas + ". Tutores consultados: " + carnets.size()
                + (sinDatos == 0 ? "." : ". Tutores sin datos en la API: " + sinDatos + "."));
    }

    private List<ClaseCursadaDTO> consultarClases(Usuario actor, String cif) throws IOException, InterruptedException {
        exigirCoordinador(actor);
        usuarios.buscarPorCif(cif).filter(u -> "TUTOR".equals(u.getRol()))
                .orElseThrow(() -> new IllegalArgumentException("El tutor ya no está registrado."));
        EstudianteApiDTO estudiante = academico.buscar(cif)
                .orElseThrow(() -> new IllegalStateException("No se encontró al tutor en la API académica."));
        return clasesAprobadas(estudiante);
    }

    private List<ClaseCursadaDTO> clasesAprobadas(EstudianteApiDTO estudiante) {
        Map<String, ClaseCursadaDTO> aprobadas = new LinkedHashMap<>();
        if (estudiante.clasesCursadas() == null) return List.of();
        for (ClaseCursadaDTO clase : estudiante.clasesCursadas()) {
            if (clase == null || !Double.isFinite(clase.nota()) || clase.nota() < 85 || clase.nota() > 100) continue;
            String codigo = TextoAcademico.limpiarCodigo(clase.codigo());
            String nombre = TextoAcademico.limpiarNombre(clase.nombre());
            if (codigo.isEmpty() || codigo.length() > 20 || nombre.isEmpty() || nombre.length() > 100) {
                throw new IllegalArgumentException("Una materia aprobada de la API no tiene un código o nombre válido.");
            }
            ClaseCursadaDTO normalizada = new ClaseCursadaDTO(codigo, nombre, clase.nota());
            aprobadas.merge(TextoAcademico.claveNombre(nombre), normalizada,
                    (anterior, nueva) -> nueva.nota() > anterior.nota() ? nueva : anterior);
        }
        return List.copyOf(aprobadas.values());
    }

    private MateriasDisponibles cruzarMaterias(String cif, List<ClaseCursadaDTO> clases) {
        List<MateriaCatalogo> catalogo = dao.listar(true);
        Map<String, MateriaCatalogo> porCodigo = catalogo.stream()
                .collect(Collectors.toMap(m -> TextoAcademico.limpiarCodigo(m.codigo()), m -> m));
        Map<String, MateriaCatalogo> porNombre = catalogo.stream()
                .collect(Collectors.toMap(m -> TextoAcademico.claveNombre(m.nombre()), m -> m));
        Set<Long> habilitadas = dao.habilitadas(cif);
        Map<Long, MateriaTutor> aptas = new LinkedHashMap<>();
        int sinCatalogo = 0;
        int inactivas = 0;
        for (ClaseCursadaDTO clase : clases) {
            MateriaCatalogo materia = porCodigo.get(TextoAcademico.limpiarCodigo(clase.codigo()));
            MateriaCatalogo coincidenciaNombre = porNombre.get(TextoAcademico.claveNombre(clase.nombre()));
            if (materia != null && coincidenciaNombre != null && materia.id() != coincidenciaNombre.id()) {
                throw new IllegalArgumentException("El código y nombre de " + clase.nombre()
                        + " corresponden a materias distintas. Revisa el catálogo antes de asignarla.");
            }
            if (materia == null) materia = coincidenciaNombre;
            if (materia == null) {
                sinCatalogo++;
            } else if (!materia.activa()) {
                inactivas++;
            } else {
                aptas.put(materia.id(), new MateriaTutor(materia.id(), materia.codigo(), materia.nombre(),
                        clase.nota(), habilitadas.contains(materia.id())));
            }
        }
        return new MateriasDisponibles(List.copyOf(aptas.values()), sinCatalogo, inactivas);
    }

    public Resultado guardarMaterias(Usuario actor, String cif, Set<Long> seleccionadas) throws IOException, InterruptedException {
        Objects.requireNonNull(seleccionadas, "Selecciona las materias que impartirá el tutor.");
        MateriasDisponibles disponibles = materiasTutor(actor, cif);
        List<MateriaTutor> materias = disponibles.materias().stream()
                .filter(m -> seleccionadas.contains(m.asignaturaId())).toList();
        if (materias.size() != seleccionadas.size()) {
            return new Resultado(false, "Una materia no está aprobada en la API o ya no está activa en el catálogo.");
        }
        boolean exito = dao.guardarMaterias(cif, materias);
        return new Resultado(exito, exito ? "Materias habilitadas actualizadas." : "El tutor ya no está registrado.");
    }

    private void exigirCoordinador(Usuario actor) {
        if (actor == null || !"COORDINADOR".equals(actor.getRol())) {
            throw new IllegalStateException("Solo coordinación puede administrar las materias.");
        }
    }
}
