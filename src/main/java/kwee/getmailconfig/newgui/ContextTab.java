package kwee.getmailconfig.newgui;

import java.io.File;

import java.util.function.IntConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.collections.ListChangeListener;
import javafx.concurrent.Task;
import javafx.geometry.Insets;

import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Separator;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import javafx.stage.FileChooser;
import javafx.stage.Stage;

import kwee.getmailconfig.gui.GenerationListener;
import kwee.getmailconfig.gui.GenerationService;
import kwee.getmailconfig.main.UserSetting;
import kwee.logger.MyLogger;

public class ContextTab {

  public static UserSetting m_param = new UserSetting();

  private static final Logger LOGGER = MyLogger.getLogger();

  private AppState state;
  private Stage owner;
  private IntConsumer onVerwerking;
  private Runnable onTemplatesMapChanged;
  private ListView templateList;

  private File m_templateFile = null;
  private File m_excelFile = null;
  private File m_outputFile = null;

  // UI-elementen
  private TextArea logArea;
  private Label statusLabel;

  // Task-state
  private Task<String> currentTask = null;
  private Button outputButton;
  private Button cancelButton;
  private ProgressBar progressBar;

  public ContextTab(AppState state, Stage owner,
      Runnable onTemplatesMapChanged) {
    this.state = state;
    this.owner = owner;
    this.onTemplatesMapChanged = onTemplatesMapChanged;
    this.templateList = new ListView<>(state.getRegels());
  }

  public ContextTab(Stage owner) {
    this.owner = owner;
  }

  public Node bouwInhoud() {
    m_param = UserSetting.getInstance();

    m_templateFile = new File(m_param.get_TemplateFile());
    m_excelFile = new File(m_param.get_ExcelFile());
    m_outputFile = new File(m_param.get_OutputFile());

    // Buttons & Labels
    Label templateLabel = new Label("Template bestand:");
    Button templateButton = new Button("Kies template (.vm/.txt)");
    Label templatePath = new Label("Geen bestand gekozen");

    Label excelLabel = new Label("Excel databron:");
    Button excelButton = new Button("Kies Excel bestand (.xlsx/.xls)");
    Label excelPath = new Label("Geen bestand gekozen");

    Label outputLabel = new Label("Output bestand:");
    outputButton = new Button("Genereer en opslaan als...");
    outputButton.setDisable(true);

    cancelButton = new Button("Annuleer");
    cancelButton.setDisable(true);
    cancelButton.setOnAction(e -> {
      if (currentTask != null) {
        currentTask.cancel();
      }
    });

    // Status + voortgang
    statusLabel = new Label("Gereed.");
    statusLabel.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(statusLabel, Priority.ALWAYS);

    progressBar = new ProgressBar(0);
    progressBar.setPrefWidth(200);

    HBox statusRow = new HBox(10, statusLabel, progressBar);
    statusRow.setPadding(new Insets(0));

    excelButton.setOnAction(e -> {
      FileChooser fileChooser = new FileChooser();
      if (m_excelFile != null && m_excelFile.getParentFile() != null) {
        fileChooser.setInitialDirectory(m_excelFile.getParentFile());
      } else if (m_templateFile != null
          && m_templateFile.getParentFile() != null) {
        fileChooser.setInitialDirectory(m_templateFile.getParentFile());
      }

      fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
          "Excel bestanden", "*.xlsx", "*.xls"));
      File selected = fileChooser.showOpenDialog(owner);
      if (selected != null) {
        m_excelFile = selected;
        excelPath.setText(selected.getAbsolutePath());
        m_param.set_ExcelFile(selected.getAbsolutePath());
        m_param.save();
        outputButton
            .setDisable(!(m_templateFile != null && m_excelFile != null));
      }
    });

    templateButton.setOnAction(e -> {
      FileChooser fileChooser = new FileChooser();
      if (m_templateFile != null && m_templateFile.getParentFile() != null) {
        fileChooser.setInitialDirectory(m_templateFile.getParentFile());
      } else if (m_excelFile != null && m_excelFile.getParentFile() != null) {
        fileChooser.setInitialDirectory(m_excelFile.getParentFile());
      }

      fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
          "Velocity templates", "*.vm", "*.txt", "*.*"));
      File selected = fileChooser.showOpenDialog(owner);
      if (selected != null) {
        m_templateFile = selected;
        templatePath.setText(selected.getAbsolutePath());
        m_param.set_TemplateFile(selected.getAbsolutePath());
        m_param.save();
        outputButton
            .setDisable(!(m_templateFile != null && m_excelFile != null));
      }
    });

    ListViewMenuButton<ConfigEntry> dropDown = new ListViewMenuButton<ConfigEntry>(
        templateList, ConfigEntry::getName);
    this.templateList.getItems()
        .addListener((ListChangeListener<ConfigEntry>) change -> {
          rebuildMenu(dropDown, templateList);
        });

    dropDown.selectedItemProperty().addListener((obs, oud, nieuw) -> {
      if (nieuw != null) {
        m_templateFile = new File(nieuw.getTemplate());
        templatePath.setText(m_templateFile.getAbsolutePath());
        m_param.set_TemplateFile(nieuw.getTemplate());
        m_param.save();
        outputButton
            .setDisable(!(m_templateFile != null && m_excelFile != null));
        boolean bestand = nieuw.isEenBestand();
        if (bestand) {

        } else {

        }
      }
    });

    outputButton.setOnAction(e -> onGenerateClicked(owner));

    VBox content = new VBox(15, excelLabel, excelButton, excelPath,
        templateLabel, new HBox(15, templateButton, dropDown), templatePath,
        new Separator(), outputLabel, new HBox(15, outputButton, cancelButton),
        statusRow);
    content.setPadding(new Insets(15));

//    VBox.setVgrow(logArea, Priority.ALWAYS);

    // Initiele waarden tonen indien reeds bekend.
    if (m_excelFile != null && m_excelFile.exists()) {
      excelPath.setText(m_excelFile.getAbsolutePath());
    }
    if (m_templateFile != null && m_templateFile.exists()) {
      templatePath.setText(m_templateFile.getAbsolutePath());
    }
    outputButton.setDisable(!(m_templateFile != null && m_excelFile != null));
    return content;
  }

  /**
   * Start de generatie-Task. De file chooser en UI-koppelingen blijven op de
   * FX-thread; het zware werk gebeurt in de Task.
   */
  private void onGenerateClicked(Stage primaryStage) {
    if (m_templateFile == null || m_excelFile == null) {
      LOGGER.log(Level.WARNING, "Eerst template én Excel bestand kiezen!");
      return;
    }

    FileChooser saver = new FileChooser();
    if (m_outputFile != null && m_outputFile.getParentFile() != null) {
      saver.setInitialDirectory(m_outputFile.getParentFile());
    } else if (m_templateFile.getParentFile() != null) {
      saver.setInitialDirectory(m_templateFile.getParentFile());
    }
    saver.getExtensionFilters()
        .add(new FileChooser.ExtensionFilter("Tekstbestand", "*.txt", "*.*"));
    saver.setInitialFileName(m_outputFile.getName());

    File outputFile = saver.showSaveDialog(primaryStage);
    if (outputFile == null) {
      return;
    }

    m_param.set_OutputFile(outputFile.getAbsolutePath());
    m_param.save();

    final Task<String> task = createGenerateTask(outputFile);
    currentTask = task;

    // ---- Optie A: updateMessage -> statusLabel (geen logboek) ----
    statusLabel.textProperty().bind(task.messageProperty());

    // Voortgang: indeterminate tijdens Excel-lezen, daarna echt
    progressBar.progressProperty().bind(task.progressProperty());

    task.setOnSucceeded(ev -> {
      progressBar.progressProperty().unbind();
      progressBar.setProgress(1.0);
      statusLabel.textProperty().unbind();
      statusLabel.setText("✅ Klaar.");
      String result = task.getValue();
      LOGGER.log(Level.INFO, "Klaar. Grootte: "
          + (result != null ? result.length() : 0) + " tekens");
      finishTask();
    });

    task.setOnFailed(ev -> {
      progressBar.progressProperty().unbind();
      progressBar.setProgress(0);
      statusLabel.textProperty().unbind();
      statusLabel.setText("❌ Fout.");
      Throwable ex = task.getException();
      String msg = (ex != null) ? ex.getMessage() : "onbekend";
      LOGGER.log(Level.SEVERE, "Fout bij genereren: " + msg, ex);
      showAlert("Fout bij genereren", msg);
      finishTask();
    });

    task.setOnCancelled(ev -> {
      progressBar.progressProperty().unbind();
      progressBar.setProgress(0);
      statusLabel.textProperty().unbind();
      statusLabel.setText("⏹️ Geannuleerd.");
      LOGGER.log(Level.INFO, "Generatie geannuleerd");
      finishTask();
    });

    outputButton.setDisable(true);
    cancelButton.setDisable(false);

    Thread t = new Thread(task, "velocity-generate");
    t.setDaemon(true);
    t.start();
  }

  private void finishTask() {
    outputButton.setDisable(!(m_templateFile != null && m_excelFile != null));
    cancelButton.setDisable(true);
    currentTask = null;
  }

  /**
   * Bouwt de Task die het zware werk doet.
   *
   * <p>
   * Belangrijk onderscheid:
   * </p>
   * <ul>
   * <li>{@code updateMessage(...)} → korte statusregel (statusLabel).</li>
   * <li>{@code LOGGER.log(...)} → logboek (logArea via JavaFXLogHandler).</li>
   * </ul>
   */
  private Task<String> createGenerateTask(File outputFile) {
    return new Task<>() {
      @Override
      protected String call() throws Exception {
        GenerationListener listener = new GenerationListener() {
          @Override
          public void status(String message) {
            updateMessage(message);
          }

          @Override
          public void progress(long done, long total) {
            if (total <= 0) {
              updateProgress(ProgressBar.INDETERMINATE_PROGRESS, 1);
            } else {
              updateProgress(done, total);
            }
          }

          @Override
          public boolean isCancelled() {
            return ContextTab.this.currentTask != null
                && ContextTab.this.currentTask.isCancelled();
          }

          @Override
          public void log(String message) {
            LOGGER.log(Level.INFO, message);
          }
        };

        return GenerationService.generate(m_templateFile, m_excelFile,
            outputFile, listener);
      }
    };
  }

  private void showAlert(String title, String content) {
    Alert alert = new Alert(Alert.AlertType.ERROR);
    alert.setTitle(title);
    alert.setHeaderText(null);
    alert.setContentText(content);
    alert.showAndWait();
  }

  private void rebuildMenu(MenuButton button, ListView<ConfigEntry> listView) {
    button.getItems().clear();
    for (ConfigEntry entry : listView.getItems()) {
      System.out.println("MenuItem gekozen: " + entry);
      MenuItem mi = new MenuItem(entry.toString());
      mi.setOnAction(e -> {
        listView.getSelectionModel().select(entry);
        listView.scrollTo(entry);
      });
      button.getItems().add(mi);
    }
  }
}
