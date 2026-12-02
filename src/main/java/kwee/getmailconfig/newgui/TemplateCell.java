package kwee.getmailconfig.newgui;

import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.TableCell;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.nio.file.Path;
import java.util.function.Supplier;

public class TemplateCell extends TableCell<ConfigEntry, String> {

  private final TextField textField = new TextField();
  private final Button browseBtn = new Button("...");
  private final HBox box = new HBox(5, textField, browseBtn);

  private final Supplier<String> templatesMapSupplier;

  public TemplateCell(Supplier<String> templatesMapSupplier) {
    this.templatesMapSupplier = templatesMapSupplier;
    HBox.setHgrow(textField, Priority.ALWAYS);
    box.setAlignment(Pos.CENTER_LEFT);
    textField.setEditable(true);

    textField.setOnAction(e -> commitEditModel(textField.getText()));
    textField.focusedProperty().addListener((obs, oud, nieuw) -> {
      if (!nieuw) {
        commitEditModel(textField.getText());
      }
    });

    browseBtn.setOnAction(e -> kiesBestand());
  }

  /**
   * Schrijft direct naar het model (werkt ook buiten edit-modus).
   */
  private void commitEditModel(String waarde) {
    ConfigEntry rij = getTableRow() == null ? null : getTableRow().getItem();
    if (rij != null) {
      rij.setTemplate(waarde == null ? "" : waarde);
    } else {
      commitEdit(waarde);
    }
  }

  private void kiesBestand() {
    FileChooser fc = new FileChooser();
    fc.setTitle("Kies Velocity template");
    fc.getExtensionFilters().addAll(
        new FileChooser.ExtensionFilter("Velocity templates", "*.vm"),
        new FileChooser.ExtensionFilter("Alle bestanden", "*.*"));

    String huidig = getItem();
    File startDir = null;
    if (huidig != null && !huidig.isBlank()) {
      File f = new File(huidig);
      if (f.isAbsolute() && f.getParentFile() != null
          && f.getParentFile().isDirectory()) {
        startDir = f.getParentFile();
        fc.setInitialFileName(f.getName());
      }
    }
    if (startDir == null) {
      String map = templatesMapSupplier.get();
      if (map != null && !map.isBlank()) {
        File dir = new File(map);
        if (dir.isDirectory()) {
          startDir = dir;
        }
      }
    }
    if (startDir != null) {
      fc.setInitialDirectory(startDir);
    }

    Window venster = getScene() == null ? null : getScene().getWindow();
    File gekozen = fc.showOpenDialog(venster);
    if (gekozen == null) {
      return;
    }

    // Waarschuwing als buiten de templates-map gekozen
    String map = templatesMapSupplier.get();
    if (map != null && !map.isBlank()) {
      File mapDir = new File(map);
      if (mapDir.isDirectory() && !gekozen.getParentFile().equals(mapDir)) {
        Alert a = new Alert(Alert.AlertType.WARNING,
            "Het gekozen bestand ligt buiten de templates-map:\n"
                + mapDir.getAbsolutePath() + "\n\nToch gebruiken?",
            ButtonType.YES, ButtonType.NO);
        a.setHeaderText(null);
        if (a.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) {
          return;
        }
      }
    }

    commitEditModel(gekozen.getAbsolutePath());
  }

  @Override
  protected void updateItem(String item, boolean empty) {
    super.updateItem(item, empty);
    if (empty) {
      setGraphic(null);
      setText(null);
      setTooltip(null);
      return;
    }

    // Toon relatief pad t.o.v. templates-map; volledig pad als tooltip
    String weergave = item == null ? "" : item;
    String map = templatesMapSupplier.get();
    if (map != null && !map.isBlank() && item != null && !item.isBlank()) {
      try {
        Path root = Path.of(map).toAbsolutePath().normalize();
        Path vol = Path.of(item).toAbsolutePath().normalize();
        if (vol.startsWith(root)) {
          weergave = root.relativize(vol).toString();
        }
      } catch (Exception ignored) {
      }
    }
    textField.setText(weergave);
    setGraphic(box);
    setText(null);
    setTooltip(item == null || item.isBlank() ? null : new Tooltip(item));
  }

  @Override
  public void startEdit() {
    super.startEdit();
    textField.setText(getItem() == null ? "" : getItem());
    textField.requestFocus();
    textField.selectAll();
  }

  @Override
  public void cancelEdit() {
    super.cancelEdit();
    textField.setText(getItem() == null ? "" : getItem());
  }
}