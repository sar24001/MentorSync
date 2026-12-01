package uam.edu.ni.mentorsync.dao;

import org.hibernate.Session;
import uam.edu.ni.mentorsync.model.ClaseCursadaDTO;
import uam.edu.ni.mentorsync.model.MateriaCatalogo;
import uam.edu.ni.mentorsync.model.MateriaTutor;
import uam.edu.ni.mentorsync.util.HibernateUtil;
import uam.edu.ni.mentorsync.util.TextoAcademico;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public class AsignaturaDAO {
    public List<MateriaCatalogo> listar(boolean incluirInactivas) {
        return cambiar(sesion -> sesion.createNativeQuery("""
                    select id, codigo, nombre, activa from mentorsync_academico.asignaturas
                    where :inactivas = true or activa = true
                    order by nombre, codigo
                    """, Object[].class).setParameter("inactivas", incluirInactivas).getResultList().stream()
                    .map(this::convertir).toList());
    }

    public boolean crear(String codigo, String nombre) {
        String codigoLimpio = TextoAcademico.limpiarCodigo(codigo);
        String nombreLimpio = TextoAcademico.limpiarNombre(nombre);
        validarMateria(codigoLimpio, nombreLimpio);
        return cambiar(sesion -> {
            bloquearCatalogo(sesion);
            if (!buscarCoincidencias(sesion, codigoLimpio, nombreLimpio).isEmpty()) return false;
            return sesion.createNativeMutationQuery("""
                    insert into mentorsync_academico.asignaturas(codigo, nombre, activa)
                    values (:codigo, :nombre, true) on conflict do nothing
                    """).setParameter("codigo", codigoLimpio).setParameter("nombre", nombreLimpio).executeUpdate() == 1;
        });
    }

    public boolean actualizar(long id, String codigo, String nombre) {
        String codigoLimpio = TextoAcademico.limpiarCodigo(codigo);
        String nombreLimpio = TextoAcademico.limpiarNombre(nombre);
        validarMateria(codigoLimpio, nombreLimpio);
        return cambiar(sesion -> {
            bloquearCatalogo(sesion);
            if (buscarCoincidencias(sesion, codigoLimpio, nombreLimpio).stream().anyMatch(m -> m.id() != id)) return false;
            return sesion.createNativeMutationQuery("""
                    update mentorsync_academico.asignaturas set codigo = :codigo, nombre = :nombre where id = :id
                    """).setParameter("id", id).setParameter("codigo", codigoLimpio)
                    .setParameter("nombre", nombreLimpio).executeUpdate() == 1;
        });
    }

    public boolean cambiarEstado(long id, boolean activa) {
        return cambiar(sesion -> {
            bloquearCatalogo(sesion);
            return sesion.createNativeMutationQuery("""
                    update mentorsync_academico.asignaturas set activa = :activa where id = :id
                    """).setParameter("id", id).setParameter("activa", activa).executeUpdate() == 1;
        });
    }

    public MateriaCatalogo guardarOActualizar(String codigo, String nombre, boolean activa) {
        return cambiar(sesion -> {
            bloquearCatalogo(sesion);
            return guardarOActualizar(sesion, codigo, nombre, activa, false);
        });
    }

    public int sincronizar(List<ClaseCursadaDTO> clases, boolean activarExistentes) {
        return cambiar(sesion -> {
            bloquearCatalogo(sesion);
            Set<Long> sincronizadas = new HashSet<>();
            for (ClaseCursadaDTO clase : clases) {
                sincronizadas.add(guardarOActualizar(sesion, clase.codigo(), clase.nombre(), true, !activarExistentes).id());
            }
            return sincronizadas.size();
        });
    }

    private MateriaCatalogo guardarOActualizar(Session sesion, String codigo, String nombre,
                                              boolean activa, boolean conservarEstado) {
        String codigoLimpio = TextoAcademico.limpiarCodigo(codigo);
        String nombreLimpio = TextoAcademico.limpiarNombre(nombre);
        validarMateria(codigoLimpio, nombreLimpio);
        List<MateriaCatalogo> coincidencias = buscarCoincidencias(sesion, codigoLimpio, nombreLimpio);
        MateriaCatalogo porNombre = coincidencias.stream()
                .filter(m -> TextoAcademico.claveNombre(m.nombre()).equals(TextoAcademico.claveNombre(nombreLimpio)))
                .findFirst().orElse(null);
        MateriaCatalogo porCodigo = coincidencias.stream()
                .filter(m -> TextoAcademico.limpiarCodigo(m.codigo()).equals(codigoLimpio)).findFirst().orElse(null);
        if (porNombre != null && porCodigo != null && porNombre.id() != porCodigo.id()) {
            throw new IllegalArgumentException("El código " + codigoLimpio + " y el nombre " + nombreLimpio
                    + " pertenecen a materias distintas. Revisa el catálogo antes de sincronizar.");
        }
        MateriaCatalogo existente = porNombre == null ? porCodigo : porNombre;
        String nombreGuardado = porNombre == null ? nombreLimpio : porNombre.nombre();
        if (porNombre == null && porCodigo != null) {
            sesion.createNativeMutationQuery("update mentorsync_academico.asignaturas set nombre = :nombre where id = :id")
                    .setParameter("nombre", nombreGuardado).setParameter("id", porCodigo.id()).executeUpdate();
        }
        boolean estado = conservarEstado && existente != null ? existente.activa() : activa;
        sesion.createNativeMutationQuery("""
                insert into mentorsync_academico.asignaturas(codigo, nombre, activa)
                values (:codigo, :nombre, :activa)
                on conflict (nombre) do update set codigo = excluded.codigo, activa = excluded.activa
                """).setParameter("codigo", codigoLimpio).setParameter("nombre", nombreGuardado)
                .setParameter("activa", estado).executeUpdate();
        Object[] fila = sesion.createNativeQuery("""
                select id, codigo, nombre, activa from mentorsync_academico.asignaturas where nombre = :nombre
                """, Object[].class).setParameter("nombre", nombreGuardado).getSingleResult();
        return convertir(fila);
    }

    private List<MateriaCatalogo> buscarCoincidencias(Session sesion, String codigo, String nombre) {
        return sesion.createNativeQuery("""
                select id, codigo, nombre, activa from mentorsync_academico.asignaturas
                where upper(btrim(codigo)) = :codigo
                   or lower(regexp_replace(btrim(nombre), '[[:space:]]+', ' ', 'g')) = :nombre
                order by id
                """, Object[].class).setParameter("codigo", codigo)
                .setParameter("nombre", TextoAcademico.claveNombre(nombre)).getResultList().stream()
                .map(this::convertir).toList();
    }

    private MateriaCatalogo convertir(Object[] fila) {
        return new MateriaCatalogo(((Number) fila[0]).longValue(), (String) fila[1], (String) fila[2], (Boolean) fila[3]);
    }

    private void validarMateria(String codigo, String nombre) {
        if (codigo.isEmpty() || codigo.length() > 20 || nombre.isEmpty() || nombre.length() > 100) {
            throw new IllegalArgumentException("La materia debe tener código de hasta 20 caracteres y nombre de hasta 100 caracteres.");
        }
    }

    private void bloquearCatalogo(Session sesion) {
        sesion.createNativeMutationQuery("lock table mentorsync_academico.asignaturas in share row exclusive mode").executeUpdate();
    }

    public Set<Long> habilitadas(String cif) {
        return cambiar(sesion -> sesion.createNativeQuery("""
                    select ta.asignatura_id from mentorsync_academico.tutor_asignaturas ta
                    join mentorsync_seguridad.usuarios u on u.id = ta.tutor_id
                    where u.carnet = :cif and u.rol = 'TUTOR'
                    """, Long.class).setParameter("cif", cif).getResultStream().collect(Collectors.toSet()));
    }

    public boolean guardarMaterias(String cif, List<MateriaTutor> materias) {
        return cambiar(s -> {
            bloquearCatalogo(s);
            Long tutor = s.createNativeQuery("""
                    select id from mentorsync_seguridad.usuarios where carnet = :cif and rol = 'TUTOR' for update
                    """, Long.class).setParameter("cif", cif).getSingleResultOrNull();
            if (tutor == null) {
                return false;
            }
            Set<Long> seleccionadas = materias.stream().map(MateriaTutor::asignaturaId).collect(Collectors.toSet());
            List<Long> actuales = s.createNativeQuery("select asignatura_id from mentorsync_academico.tutor_asignaturas where tutor_id = :tutor", Long.class)
                    .setParameter("tutor", tutor).getResultList();
            for (Long actual : actuales) {
                if (!seleccionadas.contains(actual)) {
                    s.createNativeMutationQuery("delete from mentorsync_academico.tutor_asignaturas where tutor_id = :tutor and asignatura_id = :asignatura")
                            .setParameter("tutor", tutor).setParameter("asignatura", actual).executeUpdate();
                }
            }
            for (MateriaTutor materia : materias) {
                if (!Double.isFinite(materia.nota()) || materia.nota() < 85 || materia.nota() > 100) {
                    throw new IllegalArgumentException("Solo se pueden habilitar materias aprobadas con notas entre 85 y 100.");
                }
                int guardadas = s.createNativeMutationQuery("""
                        insert into mentorsync_academico.tutor_asignaturas(tutor_id, asignatura_id, nota_aprobacion)
                        select :tutor, id, :nota from mentorsync_academico.asignaturas
                        where id = :asignatura and activa = true
                        on conflict (tutor_id, asignatura_id) do update set nota_aprobacion = excluded.nota_aprobacion
                        """).setParameter("tutor", tutor).setParameter("asignatura", materia.asignaturaId())
                        .setParameter("nota", materia.nota()).executeUpdate();
                if (guardadas != 1) {
                    throw new IllegalStateException("Una materia dejó de estar activa. Actualiza el catálogo e inténtalo de nuevo.");
                }
            }
            return true;
        });
    }

    private <T> T cambiar(Function<Session, T> operacion) {
        try (var em = HibernateUtil.getEntityManager()) {
            var tx = em.getTransaction();
            tx.begin();
            try {
                T exito = operacion.apply(em.unwrap(Session.class));
                tx.commit();
                return exito;
            } catch (RuntimeException error) {
                if (tx.isActive()) {
                    tx.rollback();
                }
                throw error;
            }
        }
    }
}
