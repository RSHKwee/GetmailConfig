package kwee.getmailconfig.newgui;

import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import java.io.File;
import java.util.function.IntConsumer;

public class VerwerkingTab {

  private final AppState state;
  private final Stage owner;
  private final IntConsumer onVerwerking;
  private final Runnable onTemplatesMapChanged;

  private final ListView<ConfigEntry> templateList;
  private final TextField gekozenOutputField = new TextField();
  private final Label gekozenTemplateLabel = new Label("(geen selectie)");

  /** Voorkomt feedback-loop tussen veld en model. */
  private boolean updatingFromModel = false;

  public VerwerkingTab(AppState state, Stage owner, IntConsumer onVerwerking,
      Runnable onTemplatesMapChanged) {
    this.state = state;
    this.owner = owner;
    this.onVerwerking = onVerwerking;
    this.onTemplatesMapChanged = onTemplatesMapChanged;
    this.templateList = new ListView<>(state.getRegels());
  }

  public Node bouwInhoud() {
    // Cell factory: toon bestandsnaam + output + richting
    templateList.setCellFactory(lv -> new ListCell<>() {
      @Override
      protected void updateItem(ConfigEntry ce, boolean empty) {
        super.updateItem(ce, empty);
        if (empty || ce == null) {
          setText(null);
          setTooltip(null);
        } else {
          String naam = ce.getTemplate() == null || ce.getTemplate().isBlank()
              ? "(geen template)"
              : new File(ce.getTemplate()).getName();
          String richting = ce.isEenBestand() ? "één bestand" : "per rij";
          setText(naam + "  →  " + ce.getOutput() + "  (" + richting + ")");
          setTooltip(new Tooltip(ce.getTemplate()));
        }
      }
    });

    // Selectie → velden vullen
    templateList.getSelectionModel().selectedItemProperty()
        .addListener((obs, oud, nieuw) -> toonGekozenTemplate(nieuw));

    // Ververs de lijst-cellen als regels wijzigen in de andere tab
    state.getRegels().forEach(this::koppelModelListeners);
    state.getRegels()
        .addListener((javafx.collections.ListChangeListener<ConfigEntry>) c -> {
          while (c.next()) {
            if (c.wasAdded()) {
              for (ConfigEntry ce : c.getAddedSubList()) {
                koppelModelListeners(ce);
              }
            }
          }
          templateList.refresh();
        });

    // Output-veld → schrijf terug naar geselecteerde regel
    gekozenOutputField.textProperty().addListener((obs, oud, nieuw) -> {
      if (updatingFromModel) {
        return;
      }
      ConfigEntry ce = templateList.getSelectionModel().getSelectedItem();
      if (ce != null) {
        ce.setOutput(nieuw == null ? "" : nieuw);
      }
    });

    VBox templateBox = new VBox(5,
        new Label("Kies een template uit de configuratie:"), templateList,
        new Label("Gekozen template:"), gekozenTemplateLabel,
        new Label("Output bestand (aanpasbaar):"), gekozenOutputField);
    VBox.setVgrow(templateList, Priority.ALWAYS);

    // 10 verwerkingsknoppen
    GridPane buttonGrid = new GridPane();
    buttonGrid.setHgap(10);
    buttonGrid.setVgap(10);
    buttonGrid.setPadding(new Insets(10, 0, 0, 0));

    for (int i = 1; i <= 10; i++) {
      final int nr = i;
      Button b = new Button("Verwerking " + nr);
      b.setMaxWidth(Double.MAX_VALUE);
      b.setPrefHeight(40);
      b.setOnAction(e -> onVerwerking.accept(nr));
      buttonGrid.add(b, (i - 1) % 5, (i - 1) / 5);
    }
    for (int c = 0; c < 5; c++) {
      ColumnConstraints cc = new ColumnConstraints();
      cc.setHgrow(Priority.ALWAYS);
      cc.setFillWidth(true);
      buttonGrid.getColumnConstraints().add(cc);
    }

    VBox root = new VBox(10, templateBox, buttonGrid);
    root.setPadding(new Insets(10));
    VBox.setVgrow(templateBox, Priority.ALWAYS);
    return root;
  }

  private void toonGekozenTemplate(ConfigEntry ce) {
    updatingFromModel = true;
    try {
      if (ce == null) {
        gekozenTemplateLabel.setText("(geen selectie)");
        gekozenOutputField.clear();
        return;
      }
      gekozenTemplateLabel
          .setText(ce.getTemplate() == null || ce.getTemplate().isBlank()
              ? "(geen template)"
              : ce.getTemplate());

      String output = ce.getOutput();
      if (output == null || output.isBlank()) {
        output = ConfigEntry.defaultOutputVoor(ce.getTemplate());
        // Meteen in het model vastleggen zodat het ook in config.json komt
        ce.setOutput(output);
      }
      gekozenOutputField.setText(output);
    } finally {
      updatingFromModel = false;
    }
  }

  /**
   * Zorg dat de lijst-cel ververst als de properties van een regel wijzigen.
   */
  private void koppelModelListeners(ConfigEntry ce) {
    ce.templateProperty().addListener((o, a, b) -> templateList.refresh());
    ce.outputProperty().addListener((o, a, b) -> {
      templateList.refresh();
      // Als dit de geselecteerde regel is: veld bijwerken
      if (ce == templateList.getSelectionModel().getSelectedItem()) {
        updatingFromModel = true;
        try {
          if (!gekozenOutputField.getText().equals(b == null ? "" : b)) {
            gekozenOutputField.setText(b == null ? "" : b);
          }
        } finally {
          updatingFromModel = false;
        }
      }
    });
    ce.eenBestandProperty().addListener((o, a, b) -> templateList.refresh());
  }

  public void ververs() {
    templateList.refresh();
  }

  public ConfigEntry getGekozenTemplate() {
    return templateList.getSelectionModel().getSelectedItem();
  }

  public String getGekozenOutput() {
    return gekozenOutputField.getText();
  }
}