package uam.edu.ni.mentorsync.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "asignaturas", schema = "mentorsync_academico")
public class Asignatura {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 20)
    private String codigo;
    @Column(nullable = false, unique = true, length = 100)
    private String nombre;
    @Column(nullable = false)
    private boolean activa = true;

    public Asignatura() {
    }

    public Asignatura(String codigo, String nombre, boolean activa) {
        this.codigo = codigo;
        this.nombre = nombre;
        this.activa = activa;
    }

    public Long getId() {
        return id;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getNombre() {
        return nombre;
    }

    public boolean isActiva() {
        return activa;
    }

    @Override
    public String toString() {
        return codigo + " - " + nombre;
    }
}
