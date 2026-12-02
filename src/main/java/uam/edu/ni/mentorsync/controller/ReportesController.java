package uam.edu.ni.mentorsync.controller;

import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import uam.edu.ni.mentorsync.model.Tutoria;
import uam.edu.ni.mentorsync.model.Usuario;
import uam.edu.ni.mentorsync.service.ReporteService;
import uam.edu.ni.mentorsync.util.SesionActual;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

public class ReportesController {

    private static final String TODAS = "Todas";
    private static final DateTimeFormatter FMT_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML private ComboBox<Tutoria> cmbTutoriaEvaluar;
    @FXML private TextField txtNotaInicial;
    @FXML private TextField txtNotaFinal;
    @FXML private TextField txtObservaciones;
    @FXML private Button btnGuardarNotas;

    @FXML private ComboBox<Usuario> cmbTutorReporte;
    @FXML private Button btnReporteHoras;
    @FXML private Button btnReporteRendimiento;

    @FXML private ComboBox<String> cmbFiltroAsignatura;
    @FXML private ComboBox<String> cmbFiltroCarrera;
    @FXML private DatePicker dpFiltroDesde;
    @FXML private DatePicker dpFiltroHasta;
    @FXML private Button btnLimpiarFiltros;

    @FXML private TableView<Tutoria> tblRendimiento;
    @FXML private TableColumn<Tutoria, String> colEstudiante;
    @FXML private TableColumn<Tutoria, String> colAsignatura;
    @FXML private TableColumn<Tutoria, String> colTutor;
    @FXML private TableColumn<Tutoria, Double> colNotaInicial;
    @FXML private TableColumn<Tutoria, Double> colNotaFinal;
    @FXML private TableColumn<Tutoria, String> colObservaciones;

    private final ReporteService reporteService = new ReporteService();
    private final ObservableList<Tutoria> listaCompletaTutorias = FXCollections.observableArrayList();
    private final FilteredList<Tutoria> listaFiltrada = new FilteredList<>(listaCompletaTutorias, t -> true);

    @FXML
    public void initialize() {
        configurarTabla();
        configurarListeners();

        // La pestaña se carga vía fx:include antes de que PrincipalController la oculte,
        // así que solo se consulta la BD si el usuario es coordinador.
        Usuario usuario = SesionActual.getUsuario();
        if (usuario == null || !"COORDINADOR".equalsIgnoreCase(usuario.getRol())) {
            return;
        }
        cargarDatos();
    }

    private void configurarTabla() {
        colEstudiante.setCellValueFactory(cell ->
                new SimpleStringProperty(cell.getValue().getEstudiante().getNombre()));
        colAsignatura.setCellValueFactory(cell ->
                new SimpleStringProperty(cell.getValue().getAsignatura().toString()));
        colTutor.setCellValueFactory(cell ->
                new SimpleStringProperty(cell.getValue().getTutor().getNombre()));
        colNotaInicial.setCellValueFactory(cell ->
                new SimpleObjectProperty<>(cell.getValue().getNotaInicial()));
        colNotaFinal.setCellValueFactory(cell ->
                new SimpleObjectProperty<>(cell.getValue().getNotaFinal()));
        colObservaciones.setCellValueFactory(cell ->
                new SimpleStringProperty(cell.getValue().getObservaciones() != null ? cell.getValue().getObservaciones() : ""));

        // SortedList permite ordenar por columnas sin modificar la lista filtrada
        SortedList<Tutoria> listaOrdenada = new SortedList<>(listaFiltrada);
        listaOrdenada.comparatorProperty().bind(tblRendimiento.comparatorProperty());
        tblRendimiento.setItems(listaOrdenada);
    }

    private void configurarListeners() {
        // Habilita guardar notas al seleccionar una sesión y rellena campos existentes
        cmbTutoriaEvaluar.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, nueva) -> {
            btnGuardarNotas.setDisable(nueva == null);
            if (nueva != null) {
                txtNotaInicial.setText(nueva.getNotaInicial() != null ? String.valueOf(nueva.getNotaInicial()) : "");
                txtNotaFinal.setText(nueva.getNotaFinal() != null ? String.valueOf(nueva.getNotaFinal()) : "");
                txtObservaciones.setText(nueva.getObservaciones() != null ? nueva.getObservaciones() : "");
            }
        });

        // Formato legible del tutor en el ComboBox
        cmbTutorReporte.setCellFactory(param -> new ListCell<>() {
            @Override
            protected void updateItem(Usuario item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getCif() + " - " + item.getNombre());
            }
        });
        cmbTutorReporte.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Usuario item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.getCif() + " - " + item.getNombre());
            }
        });

        // Habilita descargar constancia al elegir un tutor
        cmbTutorReporte.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, tutor) ->
                btnReporteHoras.setDisable(tutor == null)
        );

        // Cualquier cambio en los filtros vuelve a aplicar el predicado
        cmbFiltroAsignatura.valueProperty().addListener((obs, oldVal, nuevo) -> aplicarFiltros());
        cmbFiltroCarrera.valueProperty().addListener((obs, oldVal, nuevo) -> aplicarFiltros());
        dpFiltroDesde.valueProperty().addListener((obs, oldVal, nuevo) -> aplicarFiltros());
        dpFiltroHasta.valueProperty().addListener((obs, oldVal, nuevo) -> aplicarFiltros());
    }

    private void cargarDatos() {
        try {
            List<Tutoria> tutorias = reporteService.obtenerTutoriasEvaluables();
            listaCompletaTutorias.setAll(tutorias);
            cmbTutoriaEvaluar.setItems(FXCollections.observableArrayList(tutorias));
            btnReporteRendimiento.setDisable(tutorias.isEmpty());
            poblarFiltros();

            List<Usuario> tutores = reporteService.obtenerTutoresActivos();
            cmbTutorReporte.setItems(FXCollections.observableArrayList(tutores));
        } catch (Exception e) {
            mostrarAlerta(Alert.AlertType.ERROR, "Error de Base de Datos",
                    "No se pudieron cargar los datos de reportes: " + e.getMessage());
        }
    }

    // =========================================================================
    // FILTROS
    // =========================================================================

    private void poblarFiltros() {
        actualizarOpciones(cmbFiltroAsignatura,
                t -> t.getAsignatura() != null ? t.getAsignatura().toString() : null);
        actualizarOpciones(cmbFiltroCarrera,
                t -> t.getEstudiante() != null ? t.getEstudiante().getCarrera() : null);
    }

    /** Rellena el combo con "Todas" + los valores distintos no vacíos, conservando la selección si sigue existiendo. */
    private void actualizarOpciones(ComboBox<String> combo, Function<Tutoria, String> extractor) {
        String seleccionado = combo.getValue();
        List<String> opciones = new ArrayList<>();
        opciones.add(TODAS);
        listaCompletaTutorias.stream()
                .map(extractor)
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(valor -> !valor.isEmpty())
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .forEach(opciones::add);
        combo.setItems(FXCollections.observableArrayList(opciones));
        combo.setValue(opciones.contains(seleccionado) ? seleccionado : null);
    }

    private void aplicarFiltros() {
        String asignatura = valorFiltro(cmbFiltroAsignatura);
        String carrera = valorFiltro(cmbFiltroCarrera);
        LocalDate desde = dpFiltroDesde.getValue();
        LocalDate hasta = dpFiltroHasta.getValue();

        listaFiltrada.setPredicate(t -> {
            if (asignatura != null
                    && (t.getAsignatura() == null || !asignatura.equals(t.getAsignatura().toString().trim()))) {
                return false;
            }
            if (carrera != null) {
                String carreraEst = t.getEstudiante() != null ? t.getEstudiante().getCarrera() : null;
                if (carreraEst == null || !carrera.equals(carreraEst.trim())) {
                    return false;
                }
            }
            if (desde != null && (t.getFecha() == null || t.getFecha().isBefore(desde))) {
                return false;
            }
            if (hasta != null && (t.getFecha() == null || t.getFecha().isAfter(hasta))) {
                return false;
            }
            return true;
        });
    }

    /** Devuelve el valor seleccionado del combo, o null si es "Todas" o no hay selección. */
    private String valorFiltro(ComboBox<String> combo) {
        String valor = combo.getValue();
        return valor == null || TODAS.equals(valor) ? null : valor;
    }

    private String construirResumenFiltros() {
        String asignatura = Optional.ofNullable(valorFiltro(cmbFiltroAsignatura)).orElse(TODAS);
        String carrera = Optional.ofNullable(valorFiltro(cmbFiltroCarrera)).orElse(TODAS);
        LocalDate desde = dpFiltroDesde.getValue();
        LocalDate hasta = dpFiltroHasta.getValue();

        String periodo;
        if (desde == null && hasta == null) {
            periodo = "Todos";
        } else if (hasta == null) {
            periodo = "Desde " + desde.format(FMT_FECHA);
        } else if (desde == null) {
            periodo = "Hasta " + hasta.format(FMT_FECHA);
        } else {
            periodo = desde.format(FMT_FECHA) + " - " + hasta.format(FMT_FECHA);
        }
        return "Asignatura: " + asignatura + " | Carrera: " + carrera + " | Periodo: " + periodo;
    }

    @FXML
    private void handleLimpiarFiltros(ActionEvent event) {
        cmbFiltroAsignatura.setValue(null);
        cmbFiltroCarrera.setValue(null);
        dpFiltroDesde.setValue(null);
        dpFiltroHasta.setValue(null);
        aplicarFiltros();
    }

    // =========================================================================
    // ACCIONES
    // =========================================================================

    @FXML
    private void handleGuardarNotas(ActionEvent event) {
        Tutoria seleccionada = cmbTutoriaEvaluar.getValue();
        if (seleccionada == null) return;

        try {
            Double notaIni = txtNotaInicial.getText().isBlank() ? null : Double.parseDouble(txtNotaInicial.getText().trim());
            Double notaFin = txtNotaFinal.getText().isBlank() ? null : Double.parseDouble(txtNotaFinal.getText().trim());
            String obs = txtObservaciones.getText().trim();

            if ((notaIni != null && (!Double.isFinite(notaIni) || notaIni < 0 || notaIni > 100)) ||
                    (notaFin != null && (!Double.isFinite(notaFin) || notaFin < 0 || notaFin > 100))) {
                mostrarAlerta(Alert.AlertType.WARNING, "Validación", "Las notas deben estar entre 0 y 100.");
                return;
            }

            reporteService.guardarEvaluacion(seleccionada.getId(), notaIni, notaFin, obs);
            cargarDatos();
            mostrarAlerta(Alert.AlertType.INFORMATION, "Éxito", "Calificaciones actualizadas correctamente.");
        } catch (NumberFormatException e) {
            mostrarAlerta(Alert.AlertType.WARNING, "Formato inválido", "Ingrese valores numéricos válidos para las notas.");
        } catch (Exception e) {
            mostrarAlerta(Alert.AlertType.ERROR, "Error", "No se pudieron guardar las notas: " + e.getMessage());
        }
    }

    @FXML
    private void handleGenerarReporteHoras(ActionEvent event) {
        Usuario tutor = cmbTutorReporte.getValue();
        if (tutor == null) return;

        Optional<String> formatoOpt = elegirFormato("Constancia de Horas - " + tutor.getNombre());
        if (formatoOpt.isEmpty()) return;

        String formato = formatoOpt.get();
        boolean esPdf = formato.startsWith("PDF");
        String nombreBase = "Constancia_Horas_" + tutor.getCif();

        Window owner = ((Node) event.getSource()).getScene().getWindow();
        if (esPdf) {
            previsualizarYGuardarPdf(owner, nombreBase, archivo -> reporteService.exportarConstanciaHorasPDF(tutor, archivo));
            return;
        }

        File destino = mostrarSaveDialog(owner, nombreBase, false);
        if (destino == null) return;

        try {
            reporteService.exportarConstanciaHorasExcel(tutor, destino);
            mostrarAlerta(Alert.AlertType.INFORMATION, "Reporte Generado",
                    "Archivo guardado exitosamente en:\n" + destino.getAbsolutePath());
        } catch (Exception e) {
            mostrarAlerta(Alert.AlertType.ERROR, "Error al exportar", e.getMessage());
        }
    }

    @FXML
    private void handleGenerarReporteRendimiento(ActionEvent event) {
        // Se exporta exactamente lo visible en la tabla (filtrado y en el orden mostrado)
        List<Tutoria> visibles = new ArrayList<>(tblRendimiento.getItems());
        if (visibles.isEmpty()) {
            mostrarAlerta(Alert.AlertType.INFORMATION, "Sin datos para exportar",
                    "No hay sesiones que coincidan con los filtros seleccionados.");
            return;
        }

        Optional<String> formatoOpt = elegirFormato("Reporte de Rendimiento Académico");
        if (formatoOpt.isEmpty()) return;

        String formato = formatoOpt.get();
        boolean esPdf = formato.startsWith("PDF");
        String resumenFiltros = construirResumenFiltros();

        Window owner = ((Node) event.getSource()).getScene().getWindow();
        if (esPdf) {
            previsualizarYGuardarPdf(owner, "Reporte_Rendimiento_MentorSync",
                    archivo -> reporteService.exportarRendimientoPDF(visibles, archivo, resumenFiltros));
            return;
        }

        File destino = mostrarSaveDialog(owner, "Reporte_Rendimiento_MentorSync", false);
        if (destino == null) return;

        try {
            reporteService.exportarRendimientoExcel(visibles, destino, resumenFiltros);
            mostrarAlerta(Alert.AlertType.INFORMATION, "Reporte Generado",
                    "Archivo guardado exitosamente en:\n" + destino.getAbsolutePath());
        } catch (Exception e) {
            mostrarAlerta(Alert.AlertType.ERROR, "Error al exportar", e.getMessage());
        }
    }

    private Optional<String> elegirFormato(String tituloReporte) {
        ChoiceDialog<String> dialog = new ChoiceDialog<>("PDF (.pdf)", "PDF (.pdf)", "Excel (.xlsx)");
        dialog.setTitle("Formato de Exportación");
        dialog.setHeaderText(tituloReporte);
        dialog.setContentText("Seleccione el formato de salida:");
        return dialog.showAndWait();
    }

    @FunctionalInterface
    private interface GeneradorPdf {
        void generar(File archivo) throws Exception;
    }

    private void previsualizarYGuardarPdf(Window owner, String nombre, GeneradorPdf generador) {
        Path temporal = null;
        try {
            temporal = Files.createTempFile("mentorsync-reporte-", ".pdf");
            generador.generar(temporal.toFile());
            if (!confirmarVistaPreviaPdf(owner, temporal.toFile())) return;

            File destino = mostrarSaveDialog(owner, nombre, true);
            if (destino == null) return;

            Files.copy(temporal, destino.toPath(), StandardCopyOption.REPLACE_EXISTING);
            mostrarAlerta(Alert.AlertType.INFORMATION, "Reporte Generado",
                    "Archivo guardado exitosamente en:\n" + destino.getAbsolutePath());
        } catch (Exception error) {
            mostrarAlerta(Alert.AlertType.ERROR, "Error al preparar o guardar el PDF", error.getMessage());
        } finally {
            if (temporal != null) {
                try {
                    Files.deleteIfExists(temporal);
                } catch (IOException error) {
                    temporal.toFile().deleteOnExit();
                }
            }
        }
    }

    private boolean confirmarVistaPreviaPdf(Window owner, File archivo) throws IOException {
        try (var documento = Loader.loadPDF(archivo)) {
            var renderer = new PDFRenderer(documento);
            renderer.setSubsamplingAllowed(true);
            Dialog<ButtonType> dialogo = new Dialog<>();
            dialogo.initOwner(owner);
            dialogo.setTitle("Vista previa del PDF");
            dialogo.setResizable(true);
            ButtonType guardar = new ButtonType("Guardar PDF…", ButtonBar.ButtonData.OK_DONE);
            dialogo.getDialogPane().getButtonTypes().addAll(guardar, ButtonType.CANCEL);

            Pagination paginas = new Pagination(documento.getNumberOfPages());
            paginas.setMaxPageIndicatorCount(7);
            paginas.setPrefSize(730, 480);
            paginas.setPageFactory(indice -> {
                try {
                    var bytes = new ByteArrayOutputStream();
                    ImageIO.write(renderer.renderImageWithDPI(indice, 120), "png", bytes);
                    ImageView imagen = new ImageView(new Image(new ByteArrayInputStream(bytes.toByteArray())));
                    imagen.setPreserveRatio(true);
                    ScrollPane pagina = new ScrollPane(new StackPane(imagen));
                    pagina.setFitToWidth(true);
                    imagen.fitWidthProperty().bind(pagina.viewportBoundsProperty().map(limites -> limites.getWidth()));
                    dialogo.getDialogPane().lookupButton(guardar).setDisable(false);
                    return pagina;
                } catch (IOException error) {
                    dialogo.getDialogPane().lookupButton(guardar).setDisable(true);
                    return new Label("No se pudo mostrar esta página del PDF.");
                }
            });
            dialogo.getDialogPane().setContent(paginas);
            return dialogo.showAndWait().filter(guardar::equals).isPresent();
        }
    }

    private File mostrarSaveDialog(Window owner, String nombreSugerido, boolean esPdf) {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Guardar Reporte");
        if (esPdf) {
            fileChooser.setInitialFileName(nombreSugerido + ".pdf");
            fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Documento PDF (*.pdf)", "*.pdf"));
        } else {
            fileChooser.setInitialFileName(nombreSugerido + ".xlsx");
            fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Libro de Excel (*.xlsx)", "*.xlsx"));
        }
        return fileChooser.showSaveDialog(owner);
    }

    private void mostrarAlerta(Alert.AlertType tipo, String titulo, String mensaje) {
        Alert alert = new Alert(tipo);
        alert.setTitle(titulo);
        alert.setHeaderText(null);
        alert.setContentText(mensaje);
        alert.showAndWait();
    }
}
