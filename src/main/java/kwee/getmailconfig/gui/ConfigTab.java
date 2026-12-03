package kwee.getmailconfig.gui;

import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;

import java.io.File;

public class ConfigTab {

  private final AppState state;
  private final Stage owner;
  private final Runnable onSave;
  private final Runnable onLoad;
  private final Runnable onTemplatesMapChanged;

  public ConfigTab(AppState state, Stage owner, Runnable onSave,
      Runnable onLoad, Runnable onTemplatesMapChanged) {
    this.state = state;
    this.owner = owner;
    this.onSave = onSave;
    this.onLoad = onLoad;
    this.onTemplatesMapChanged = onTemplatesMapChanged;
  }

  public Node bouwInhoud() {
    GridPane inputGrid = new GridPane();
    inputGrid.setHgap(10);
    inputGrid.setVgap(10);
    inputGrid.setPadding(new Insets(10));

    TextField templateDirField = new TextField();
    templateDirField.textProperty()
        .bindBidirectional(state.templatesMapProperty());
    Button templateBtn = new Button("...");
    templateBtn.setOnAction(e -> {
      DirectoryChooser dc = new DirectoryChooser();
      dc.setTitle("Kies templates map");
      File f = dc.showDialog(owner);
      if (f != null) {
        state.setTemplatesMap(f.getAbsolutePath());
        if (onTemplatesMapChanged != null) {
          onTemplatesMapChanged.run();
        }
      }
    });
    HBox templateBox = new HBox(5, templateDirField, templateBtn);
    HBox.setHgrow(templateDirField, Priority.ALWAYS);

    inputGrid.add(new Label("Templates map:"), 0, 1);
    inputGrid.add(templateBox, 1, 1);

    ColumnConstraints cc0 = new ColumnConstraints();
    ColumnConstraints cc1 = new ColumnConstraints();
    cc1.setHgrow(Priority.ALWAYS);
    inputGrid.getColumnConstraints().addAll(cc0, cc1);

    // === Tabel ===
    TableView<ConfigEntry> table = new TableView<>(state.getRegels());
    table.setEditable(true);
    table.setColumnResizePolicy(
        TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

    TableColumn<ConfigEntry, String> templateCol = new TableColumn<>(
        "Velocity template");
    templateCol.setCellValueFactory(c -> c.getValue().templateProperty());
    templateCol.setCellFactory(col -> new TemplateCell(state::getTemplatesMap));
    templateCol
        .setOnEditCommit(ev -> ev.getRowValue().setTemplate(ev.getNewValue()));
    templateCol.setPrefWidth(400);

    TableColumn<ConfigEntry, String> outputCol = new TableColumn<>(
        "Output bestand");
    outputCol.setCellValueFactory(c -> c.getValue().outputProperty());
    outputCol.setCellFactory(TextFieldTableCell.forTableColumn());
    outputCol
        .setOnEditCommit(ev -> ev.getRowValue().setOutput(ev.getNewValue()));
    outputCol.setPrefWidth(250);

    TableColumn<ConfigEntry, Boolean> singleCol = new TableColumn<>(
        "Eén bestand");
    singleCol.setCellValueFactory(c -> c.getValue().eenBestandProperty());
    singleCol.setCellFactory(CheckBoxTableCell.forTableColumn(singleCol));
    singleCol.setEditable(true);
    singleCol.setPrefWidth(120);

    table.getColumns().addAll(templateCol, outputCol, singleCol);

    // Auto-output
    state.getRegels().forEach(this::koppelAutoOutput);
    state.getRegels()
        .addListener((javafx.collections.ListChangeListener<ConfigEntry>) c -> {
          while (c.next()) {
            if (c.wasAdded()) {
              for (ConfigEntry ce : c.getAddedSubList()) {
                koppelAutoOutput(ce);
              }
            }
          }
        });

    // === Knoppen ===
    Button addBtn = new Button("+ Rij toevoegen");
    addBtn
        .setOnAction(e -> state.getRegels().add(new ConfigEntry("", "", true)));

    Button removeBtn = new Button("- Rij verwijderen");
    removeBtn.setOnAction(e -> {
      ConfigEntry sel = table.getSelectionModel().getSelectedItem();
      if (sel != null) {
        state.getRegels().remove(sel);
      }
    });

    Button defaultOutputBtn = new Button("Output automatisch invullen");
    defaultOutputBtn.setOnAction(e -> {
      for (ConfigEntry ce : state.getRegels()) {
        if (ce.getOutput() == null || ce.getOutput().isBlank()) {
          ce.setOutput(ConfigEntry.defaultOutputVoor(ce.getTemplate()));
        }
      }
    });

    // Templates herladen
    Button herlaadBtn = new Button("Templates herladen");
    herlaadBtn.setTooltip(new Tooltip(
        "Leest de templates-map opnieuw in (incl. submappen) en voegt nieuwe templates toe."));
    herlaadBtn.setOnAction(e -> {
      if (onTemplatesMapChanged != null) {
        onTemplatesMapChanged.run();
      }
    });

    // *** NIEUW: optie om ontbrekende bestanden op te ruimen ***
    CheckBox verwijderOntbrekendBox = new CheckBox(
        "Verwijder regels met ontbrekende bestanden");
    verwijderOntbrekendBox.setTooltip(new Tooltip(
        "Bij 'Templates herladen': regels verwijderen waarvan het template-bestand niet meer bestaat."));
    verwijderOntbrekendBox.selectedProperty()
        .bindBidirectional(state.verwijderOntbrekendeTemplatesProperty());

    Button saveBtn = new Button("Configuratie opslaan...");
    saveBtn.setOnAction(e -> {
      if (onSave != null) {
        onSave.run();
      }
    });

    Button loadBtn = new Button("Configuratie laden...");
    loadBtn.setOnAction(e -> {
      if (onLoad != null) {
        onLoad.run();
      }
    });

    HBox tabelKnoppen = new HBox(10, addBtn, removeBtn, defaultOutputBtn,
        herlaadBtn, verwijderOntbrekendBox, saveBtn, loadBtn);
    tabelKnoppen.setPadding(new Insets(5, 0, 5, 0));

    VBox root = new VBox(10, new Label("Instellingen en configuratie:"),
        inputGrid, new Separator(),
        new Label("Configuratie (template → output):"), tabelKnoppen, table);
    root.setPadding(new Insets(10));
    VBox.setVgrow(table, Priority.ALWAYS);
    return root;
  }

  private void koppelAutoOutput(ConfigEntry ce) {
    ce.templateProperty().addListener((obs, oud, nieuw) -> {
      if ((ce.getOutput() == null || ce.getOutput().isBlank()) && nieuw != null
          && !nieuw.isBlank()) {
        ce.setOutput(ConfigEntry.defaultOutputVoor(nieuw));
      }
    });
  }
}