package uam.edu.ni.mentorsync.util;

import javafx.css.PseudoClass;
import javafx.scene.Parent;
import javafx.scene.control.ToggleButton;

public final class TemaVisual {
    private static final PseudoClass MODO_OSCURO = PseudoClass.getPseudoClass("modo-oscuro");
    private static boolean oscuro;

    private TemaVisual() {
    }

    public static void configurar(Parent vista, ToggleButton boton) {
        boton.setSelected(oscuro);
        aplicar(vista, boton);
        boton.selectedProperty().addListener((observable, anterior, seleccionado) -> {
            oscuro = seleccionado;
            aplicar(vista, boton);
        });
    }

    private static void aplicar(Parent vista, ToggleButton boton) {
        vista.pseudoClassStateChanged(MODO_OSCURO, oscuro);
        boton.setText(oscuro ? "Modo claro" : "Modo oscuro");
    }
}
