package kwee.getmailconfig.gui;

import java.io.File;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.Separator;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import kwee.getmailconfig.gui.GenerationService.PerRowOptions;
import kwee.getmailconfig.library.CancelledException;
import kwee.getmailconfig.library.GenerationListener;
import kwee.getmailconfig.main.UserSetting;
import kwee.logger.MyLogger;

public class ContextTab {
  private static final Logger LOGGER = MyLogger.getLogger();

  public static UserSetting m_param = new UserSetting();
  private File m_templateFile = null;
  private File m_excelFile = null;
  private File m_outputFile = null;
  private File m_OutputFolder = null;

  private final Stage owner;
  private final ListView<ConfigEntry> templateList;

  private Label statusLabel;
  private CheckBox checkIn1BestandBox;
  private Label outputLabel;

  private Task<String> currentTask = null;
  private Button generateButton;
  private Button generateAllButton;
  private Button outputButton;
  private Button cancelButton;
  private ProgressBar progressBar;

  public ContextTab(AppState state, Stage owner,
      Runnable onTemplatesMapChanged) {
    this.owner = owner;
    this.templateList = new ListView<>(state.getRegels());
  }

  public ContextTab(Stage owner) {
    this.owner = owner;
    this.templateList = new ListView<>();
  }

  public Node bouwInhoud() {
    m_param = UserSetting.getInstance();

    m_templateFile = new File(m_param.get_TemplateFile());
    m_excelFile = new File(m_param.get_ExcelFile());
    m_outputFile = new File(m_param.get_OutputFile());
    m_OutputFolder = new File(m_param.get_OutputFolder());

    if (m_outputFile == null) {
      m_outputFile = new File(System.getProperty("user.dir"));
    }
    if (m_OutputFolder == null) {
      m_OutputFolder = m_outputFile.getParentFile();
    }

    checkIn1BestandBox = new CheckBox("In één bestand?");
    checkIn1BestandBox.setSelected(true);

    Label templateLabel = new Label("Template bestand:");
    Button templateButton = new Button("Kies template (.vm/.txt)");
    Label templatePath = new Label("Geen bestand gekozen");

    Label excelLabel = new Label("Excel databron:");
    Button excelButton = new Button("Kies Excel bestand (.xlsx/.xls)");
    Label excelPath = new Label("Geen bestand gekozen");

    outputLabel = new Label(
        "Output bestand: " + m_outputFile.getAbsolutePath());
    outputButton = new Button("Output bestand");
    outputButton.setDisable(true);

    generateButton = new Button("Genereren");
    generateButton.setDisable(true);

    generateAllButton = new Button("Alles genereren");
    generateAllButton.setDisable(true);

    cancelButton = new Button("Annuleer");
    cancelButton.setDisable(true);
    cancelButton.setOnAction(e -> {
      if (currentTask != null) {
        currentTask.cancel();
      }
    });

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
        generateAllButton.setDisable(m_excelFile == null);
        generateButton
            .setDisable(!(m_templateFile != null && m_excelFile != null));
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
        generateAllButton.setDisable(m_excelFile == null);
        generateButton
            .setDisable(!(m_templateFile != null && m_excelFile != null));
        outputButton
            .setDisable(!(m_templateFile != null && m_excelFile != null));
      }
    });

    ListViewMenuButton<ConfigEntry> dropDown = new ListViewMenuButton<ConfigEntry>(
        templateList, ConfigEntry::getName);

    dropDown.selectedItemProperty().addListener((obs, oud, nieuw) -> {
      if (nieuw != null) {
        m_templateFile = new File(nieuw.getTemplate());
        templatePath.setText(m_templateFile.getAbsolutePath());
        m_param.set_TemplateFile(nieuw.getTemplate());
        m_param.save();

        generateAllButton.setDisable(m_excelFile == null);
        generateButton
            .setDisable(!(m_templateFile != null && m_excelFile != null));
        outputButton
            .setDisable(!(m_templateFile != null && m_excelFile != null));

        m_outputFile = new File(nieuw.getOutput());
        m_OutputFolder = m_outputFile.getParentFile();
        outputLabel
            .setText("Output bestand: " + m_outputFile.getAbsolutePath());

        checkIn1BestandBox.setSelected(nieuw.isEenBestand());
      }
    });

    generateAllButton.setOnAction(e -> onGenerateAllClicked(owner));
    generateButton.setOnAction(e -> onGenerateClicked(owner));
    outputButton.setOnAction(e -> onOutputClicked(owner));

    // @formatter:off
    VBox content =
      new VBox(15, excelLabel, excelButton, excelPath, templateLabel,
        new HBox(15, templateButton, dropDown),
        templatePath,
        new Separator(),
        new HBox(15, outputButton, outputLabel),
        new HBox(15, generateAllButton, generateButton, checkIn1BestandBox,
            cancelButton),
        statusRow);
    content.setPadding(new Insets(15));
    // @formatter:on

    if (m_excelFile != null && m_excelFile.exists()) {
      excelPath.setText(m_excelFile.getAbsolutePath());
    }
    if (m_templateFile != null && m_templateFile.exists()) {
      templatePath.setText(m_templateFile.getAbsolutePath());
    }
    generateAllButton.setDisable(m_excelFile == null);
    generateButton.setDisable(!(m_templateFile != null && m_excelFile != null));
    return content;
  }

  private void onOutputClicked(Stage primaryStage) {
    FileChooser saver = new FileChooser();
    if (m_outputFile != null && m_outputFile.getParentFile() != null) {
      saver.setInitialDirectory(m_outputFile.getParentFile());
      m_OutputFolder = m_outputFile.getParentFile();
    } else if (m_templateFile != null
        && m_templateFile.getParentFile() != null) {
      saver.setInitialDirectory(m_templateFile.getParentFile());
      m_OutputFolder = m_templateFile.getParentFile();
    }
    outputLabel.setText("Output bestand: " + m_outputFile.getAbsolutePath());
    saver.getExtensionFilters()
        .add(new FileChooser.ExtensionFilter("Tekstbestand", "*.txt", "*.*"));
    saver.setInitialFileName(m_outputFile.getName());
    File outputFile = saver.showSaveDialog(primaryStage);
    if (outputFile == null) {
      return;
    }
    m_outputFile = outputFile;
    m_OutputFolder = outputFile.getParentFile();
    m_param.set_OutputFolder(outputFile.getParentFile());
    m_param.set_OutputFile(outputFile.getAbsolutePath());
    m_param.save();
    outputLabel.setText("Output bestand: " + outputFile.getAbsolutePath());
  }

  // ------------------------------------------------------------------
  // Generatie
  // ------------------------------------------------------------------

  private void onGenerateClicked(Stage primaryStage) {
    if (m_templateFile == null || m_excelFile == null) {
      LOGGER.log(Level.WARNING, "Eerst template én Excel bestand kiezen!");
      return;
    }
    startTask(createGenerateTask(m_outputFile));
  }

  private void onGenerateAllClicked(Stage primaryStage) {
    if (m_excelFile == null) {
      LOGGER.log(Level.WARNING, "Eerst Excel bestand kiezen!");
      return;
    }
    startTask(createGenerateAllTask(m_OutputFolder));
  }

  /**
   * Koppelt de Task aan de UI en start hem op een daemon-thread.
   */
  private void startTask(Task<String> task) {
    currentTask = task;
    statusLabel.textProperty().bind(task.messageProperty());
    progressBar.progressProperty().bind(task.progressProperty());

    task.setOnSucceeded(ev -> {
      progressBar.progressProperty().unbind();
      progressBar.setProgress(1.0);
      statusLabel.textProperty().unbind();
      statusLabel.setText("✅ Klaar.");
      String result = task.getValue();
      LOGGER.log(Level.INFO,
          "Klaar. " + (result != null ? result.length() : 0) + " tekens");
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

    generateAllButton.setDisable(true);
    generateButton.setDisable(true);
    cancelButton.setDisable(false);

    Thread t = new Thread(task, "velocity-generate");
    t.setDaemon(true);
    t.start();
  }

  private void finishTask() {
    generateAllButton
        .setDisable(!(m_templateFile != null && m_excelFile != null));
    generateButton.setDisable(!(m_templateFile != null && m_excelFile != null));
    cancelButton.setDisable(true);
    currentTask = null;
  }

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

        if (checkIn1BestandBox.isSelected()) {
          return GenerationService.generate(m_templateFile, m_excelFile,
              outputFile, listener);
        }
        PerRowOptions opts = bouwPerRowOptions(m_OutputFolder);
        return GenerationService
            .generatePerRow(m_templateFile, m_excelFile, opts, listener)
            .toString();
      }
    };
  }

  private Task<String> createGenerateAllTask(File outputFile) {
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

        int totaal = templateList.getItems().size();
        int klaar = 0;
        StringBuilder samenvatting = new StringBuilder();

        for (ConfigEntry entry : templateList.getItems()) {
          if (isCancelled()) {
            break;
          }
          File templateFile = new File(entry.getTemplate());
          try {
            if (entry.isEenBestand()) {
              File l_outputFile = new File(outputFile, entry.getOutput());
              String result = GenerationService.generate(templateFile,
                  m_excelFile, l_outputFile, listener);
              samenvatting.append(entry.getOutput()).append(": ")
                  .append(result.length()).append(" tekens\n");
            } else {
              PerRowOptions opts = bouwPerRowOptions(outputFile);
              int files = GenerationService
                  .generatePerRow(templateFile, m_excelFile, opts, listener)
                  .size();
              samenvatting.append(entry.getOutput()).append(": ").append(files)
                  .append(" bestand(en)\n");
            }
          } catch (CancelledException e) {
            break;
          } catch (Exception e) {
            samenvatting.append(entry.getOutput()).append(": FOUT — ")
                .append(e.getMessage()).append("\n");
            LOGGER.log(Level.WARNING,
                "Fout bij " + entry.getTemplate() + ": " + e.getMessage(), e);
          }
          klaar++;
          updateProgress(klaar, totaal);
        }
        return samenvatting.toString();
      }
    };
  }

  private PerRowOptions bouwPerRowOptions(File outputRoot) {
    PerRowOptions opts = new PerRowOptions(outputRoot);
    opts.subdirColumn = "Subdir";
    opts.prefixColumn = "Prefix";
    opts.extColumn = "NoExtensie";
    opts.defaultExt = "html";
    opts.allowEmptyExtension = true;
    opts.exposeRowNumber = false;
    return opts;
  }

  private void showAlert(String title, String content) {
    Alert alert = new Alert(Alert.AlertType.ERROR);
    alert.setTitle(title);
    alert.setHeaderText(null);
    alert.setContentText(content);
    alert.showAndWait();
  }
}