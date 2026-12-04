package kwee.getmailconfig.gui;

import javafx.application.Application;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import kwee.getmailconfig.gui.GenerationService.PerRowOptions;
import kwee.getmailconfig.library.CancelledException;
import kwee.getmailconfig.library.GenerationListener;
import kwee.getmailconfig.library.MessageConstants;
import kwee.getmailconfig.main.Main;
import kwee.getmailconfig.main.UserSetting;
import kwee.library.ApplicationMessages;
import kwee.library.FX.AboutWindow;
import kwee.library.FX.JavaFXLogHandler;
import kwee.library.FX.ShowPreferences;
import kwee.logger.MyLogger;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class GuiLayout extends Application {
  private static final Logger LOGGER = MyLogger.getLogger();
  static final String m_HelpFile = "MailConfig.chm";
  private Level m_Level = Level.INFO;
  private final String[] c_levels = { "OFF", "SEVERE", "WARNING", "INFO",
      "CONFIG", "FINE", "FINER", "FINEST", "ALL" };

  static String m_creationtime = Main.m_creationtime;
  static final String c_CopyrightYear = Main.c_CopyrightYear;

  private static final String c_reponame = "GetMailConfig";
  public static UserSetting m_param = new UserSetting();

  private String m_Language = "en";
  private ApplicationMessages bundle = ApplicationMessages.getInstance();

  private String m_Logdir = "c:\\";
  private boolean m_toDisk = false;

  private static final Path STANDAARD_CONFIG = Path
      .of(System.getProperty("user.home"), ".excel-velocity", "config.json");

  private final AppState state = new AppState();
  private final Label statusLabel = new Label("Gereed");
  private TextArea logArea;

  private VerwerkingTab verwerkingTab;
  private File laatsteConfigBestand;

  @Override
  public void start(Stage stage) {
    Runnable onSave = () -> opslaanConfiguratie(stage);
    Runnable onLoad = () -> ladenConfiguratie(stage);
    Runnable onTemplatesMapChanged = this::laadTemplatesUitMap;

    m_Logdir = m_param.get_LogDir();
    m_toDisk = m_param.is_toDisk();

    logArea = new TextArea();
    logArea.setEditable(false);
    logArea.setPrefHeight(350);
    VBox.setVgrow(logArea, Priority.ALWAYS);

    try {
      MyLogger.setup(m_Level, m_Logdir, m_toDisk);
      JavaFXLogHandler fxLogHandler = new JavaFXLogHandler(logArea);
      fxLogHandler.setLevel(Level.ALL);
      LOGGER.addHandler(fxLogHandler);
    } catch (Exception e1) {
      e1.printStackTrace();
      log("⚠️ Logger setup mislukt: " + e1.getMessage());
    }

    verwerkingTab = new VerwerkingTab(state, stage, this::startVerwerking,
        onTemplatesMapChanged);

    ConfigTab configTab = new ConfigTab(state, stage, onSave, onLoad,
        onTemplatesMapChanged);

    ContextTab contextTab = new ContextTab(state, stage, onTemplatesMapChanged);

    TabPane tabs = new TabPane();
    tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
    tabs.getTabs().addAll(new Tab("Context", contextTab.bouwInhoud()),
        new Tab("Verwerking", verwerkingTab.bouwInhoud()),
        new Tab("Configuratie", configTab.bouwInhoud()));

    VBox boxroot = new VBox(tabs, bouwStatusBar());
    VBox.setVgrow(tabs, Priority.ALWAYS);

    MenuBar menubar = doTheMenuBar(stage);

    BorderPane root = new BorderPane();
    root.setTop(menubar);
    root.setCenter(boxroot);
    root.setBottom(logArea);

    Scene scene = new Scene(root, 1050, 800);
    stage.setTitle("Excel → Velocity verwerking");
    stage.setScene(scene);

    if (Files.exists(STANDAARD_CONFIG)) {
      try {
        AppConfig cfg = ConfigService.load(STANDAARD_CONFIG.toFile());
        state.vanuitConfig(cfg);
        laatsteConfigBestand = STANDAARD_CONFIG.toFile();
        statusLabel
            .setText("Automatisch geladen: " + STANDAARD_CONFIG.getFileName());
      } catch (IOException ex) {
        statusLabel.setText(
            "Kon standaardconfiguratie niet laden: " + ex.getMessage());
      }
    }

    stage.setOnCloseRequest(ev -> {
      try {
        Files.createDirectories(STANDAARD_CONFIG.getParent());
        ConfigService.save(state.naarConfig(), STANDAARD_CONFIG.toFile());
      } catch (IOException ignored) {
      }
    });

    stage.show();
  }

  private HBox bouwStatusBar() {
    HBox statusBar = new HBox(statusLabel);
    statusBar.setPadding(new Insets(5, 10, 5, 10));
    statusBar.setStyle("-fx-background-color: #e0e0e0;");
    statusBar.setAlignment(Pos.CENTER_LEFT);
    return statusBar;
  }

  /**
   * Leest de templates-map RECURSIEF (incl. submappen) en voegt nieuwe
   * .vm-bestanden toe aan de regels. Bestaande regels worden niet verwijderd,
   * tenzij de optie "Verwijder regels met ontbrekende bestanden" aan staat.
   */
  private void laadTemplatesUitMap() {
    String dir = state.getTemplatesMap();
    if (dir == null || dir.isBlank()) {
      return;
    }
    Path root = Path.of(dir);
    if (!Files.isDirectory(root)) {
      return;
    }

    Set<String> bestaand = new HashSet<>();
    for (ConfigEntry ce : state.getRegels()) {
      String t = ce.getTemplate();
      if (t == null || t.isBlank()) {
        continue;
      }
      Path p = Path.of(t);
      if (!p.isAbsolute()) {
        p = root.resolve(t);
      }
      try {
        bestaand.add(p.toFile().getCanonicalPath());
      } catch (IOException ex) {
        bestaand.add(p.toAbsolutePath().toString());
      }
    }

    if (state.isVerwijderOntbrekendeTemplates()) {
      List<ConfigEntry> ontbrekend = new ArrayList<>();
      for (ConfigEntry ce : state.getRegels()) {
        String t = ce.getTemplate();
        if (t == null || t.isBlank()) {
          continue;
        }
        Path p = Path.of(t);
        if (!p.isAbsolute()) {
          p = root.resolve(t);
        }
        if (!Files.exists(p)) {
          ontbrekend.add(ce);
        }
      }
      if (!ontbrekend.isEmpty()) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, ontbrekend.size()
            + " regel(s) verwijzen naar niet-bestaande template-bestanden.\n"
            + "Verwijderen?", ButtonType.YES, ButtonType.NO);
        a.setHeaderText(null);
        if (a.showAndWait().orElse(ButtonType.NO) == ButtonType.YES) {
          state.getRegels().removeAll(ontbrekend);
          LOGGER.log(Level.INFO, ontbrekend.size() + " regel(s) verwijderd");
          statusLabel.setText(ontbrekend.size() + " regel(s) verwijderd");
        }
      }
    }

    List<Path> gevonden;
    try (Stream<Path> walk = Files.walk(root)) {
      gevonden = walk.filter(Files::isRegularFile)
          .filter(p -> p.getFileName().toString().toLowerCase().endsWith(".vm"))
          .collect(Collectors.toList());
    } catch (IOException ex) {
      LOGGER.log(Level.SEVERE, "Fout bij inlezen templates: " + ex.getMessage(),
          ex);
      statusLabel.setText("Fout bij inlezen templates: " + ex.getMessage());
      return;
    }

    int toegevoegd = 0;
    for (Path p : gevonden) {
      String canoniek;
      try {
        canoniek = p.toFile().getCanonicalPath();
      } catch (IOException ex) {
        canoniek = p.toAbsolutePath().toString();
      }
      if (bestaand.contains(canoniek)) {
        continue;
      }
      state.getRegels().add(new ConfigEntry(p.toAbsolutePath().toString(),
          ConfigEntry.defaultOutputVoor(p.getFileName().toString()), true));
      toegevoegd++;
    }

    if (verwerkingTab != null) {
      verwerkingTab.ververs();
    }
    if (toegevoegd > 0) {
      statusLabel.setText(
          toegevoegd + " template(s) toegevoegd uit " + root.getFileName());
      LOGGER.log(Level.INFO,
          toegevoegd + " template(s) toegevoegd uit " + root);
    }
  }

  /**
   * Start een verwerking op basis van de huidige configuratie. Het zware werk
   * gebeurt in een Task; de UI blijft responsief.
   */
  private void startVerwerking(int nummer) {
    if (state.getExcelBestand().isBlank()) {
      toonFout("Selecteer eerst een Excel bestand (tab Configuratie).");
      return;
    }
    if (state.getTemplatesMap().isBlank()) {
      toonFout("Selecteer eerst de templates map (tab Configuratie).");
      return;
    }
    if (state.getOutputMap().isBlank()) {
      toonFout("Selecteer eerst de output map (tab Configuratie).");
      return;
    }
    if (state.getRegels().isEmpty()) {
      toonFout("Voeg minimaal één configuratieregel toe (tab Configuratie).");
      return;
    }

    final File excelFile = new File(state.getExcelBestand());
    final File outputRoot = new File(state.getOutputMap());
    final String templatesMap = state.getTemplatesMap();
    final List<ConfigEntry> regels = new ArrayList<>(state.getRegels());

    statusLabel.setText("Verwerking " + nummer + " gestart...");
    LOGGER.log(Level.INFO, "=== Verwerking " + nummer + " ===");
    LOGGER.log(Level.INFO, "Excel:     " + excelFile.getAbsolutePath());
    LOGGER.log(Level.INFO, "Templates: " + templatesMap);
    LOGGER.log(Level.INFO, "Output:    " + outputRoot.getAbsolutePath());

    // Holder zodat de listener de Task kan bereiken zonder Task.this.
    final AtomicReference<Task<String>> taskRef = new AtomicReference<>();

    Task<String> task = new Task<>() {
      @Override
      protected String call() throws Exception {
        GenerationListener listener = new GenerationListener() {
          @Override
          public void status(String message) {
            updateMessage(message);
          }

          @Override
          public void progress(long done, long total) {
            if (total > 0) {
              updateProgress(done, total);
            }
          }

          @Override
          public boolean isCancelled() {
            Task<String> t = taskRef.get();
            return t != null && t.isCancelled();
          }

          @Override
          public void log(String message) {
            LOGGER.log(Level.INFO, message);
          }
        };

        StringBuilder sb = new StringBuilder();
        int totaal = regels.size();
        int klaar = 0;

        for (ConfigEntry ce : regels) {
          if (isCancelled()) {
            break;
          }
          File templateFile = new File(ce.getTemplate());
          if (!templateFile.isAbsolute()) {
            templateFile = new File(templatesMap, ce.getTemplate());
          }

          updateMessage("⚙️ " + templateFile.getName());
          try {
            if (ce.isEenBestand()) {
              File out = new File(outputRoot, ce.getOutput());
              String result = GenerationService.generate(templateFile,
                  excelFile, out, listener);
              sb.append(ce.getOutput()).append(": ").append(result.length())
                  .append(" tekens\n");
            } else {
              PerRowOptions opts = new PerRowOptions(outputRoot);
              opts.subdirColumn = "Subdir";
              opts.prefixColumn = "Prefix";
              opts.extColumn = "NoExtensie";
              opts.defaultExt = "html";
              opts.allowEmptyExtension = true;
              opts.exposeRowNumber = false;
              int files = GenerationService
                  .generatePerRow(templateFile, excelFile, opts, listener)
                  .size();
              sb.append(ce.getOutput()).append(": ").append(files)
                  .append(" bestand(en)\n");
            }
          } catch (CancelledException e) {
            break;
          } catch (IOException e) {
            sb.append(ce.getOutput()).append(": FOUT — ").append(e.getMessage())
                .append("\n");
            LOGGER.log(Level.WARNING,
                "Fout bij " + ce.getTemplate() + ": " + e.getMessage(), e);
          }
          klaar++;
          updateProgress(klaar, totaal);
        }
        return sb.toString();
      }
    };

    taskRef.set(task);

    task.setOnSucceeded(ev -> {
      statusLabel.setText("Verwerking " + nummer + " gereed.");
      LOGGER.log(Level.INFO, task.getValue());
    });
    task.setOnFailed(ev -> {
      statusLabel.setText("Verwerking " + nummer + " mislukt.");
      Throwable ex = task.getException();
      LOGGER.log(Level.SEVERE, "Verwerking mislukt", ex);
    });
    task.setOnCancelled(
        ev -> statusLabel.setText("Verwerking " + nummer + " geannuleerd."));

    Thread t = new Thread(task, "verwerking-" + nummer);
    t.setDaemon(true);
    t.start();
  }

  private void toonFout(String msg) {
    Alert a = new Alert(Alert.AlertType.WARNING, msg, ButtonType.OK);
    a.setHeaderText(null);
    a.showAndWait();
  }

  private void opslaanConfiguratie(Stage stage) {
    FileChooser fc = new FileChooser();
    fc.setTitle("Configuratie opslaan");
    fc.getExtensionFilters()
        .add(new FileChooser.ExtensionFilter("JSON", "*.json"));
    if (laatsteConfigBestand != null
        && laatsteConfigBestand.getParentFile() != null) {
      fc.setInitialDirectory(laatsteConfigBestand.getParentFile());
      fc.setInitialFileName(laatsteConfigBestand.getName());
    } else {
      fc.setInitialFileName("config.json");
    }
    File f = fc.showSaveDialog(stage);
    if (f == null) {
      return;
    }
    if (!f.getName().toLowerCase().endsWith(".json")) {
      f = new File(f.getAbsolutePath() + ".json");
    }
    try {
      ConfigService.save(state.naarConfig(), f);
      laatsteConfigBestand = f;
      statusLabel.setText("Configuratie opgeslagen: " + f.getName());
    } catch (IOException ex) {
      new Alert(Alert.AlertType.ERROR, "Opslaan mislukt: " + ex.getMessage(),
          ButtonType.OK).showAndWait();
    }
  }

  private void ladenConfiguratie(Stage stage) {
    FileChooser fc = new FileChooser();
    fc.setTitle("Configuratie laden");
    fc.getExtensionFilters()
        .add(new FileChooser.ExtensionFilter("JSON", "*.json"));
    if (laatsteConfigBestand != null
        && laatsteConfigBestand.getParentFile() != null) {
      fc.setInitialDirectory(laatsteConfigBestand.getParentFile());
    }
    File f = fc.showOpenDialog(stage);
    if (f == null) {
      return;
    }
    try {
      AppConfig cfg = ConfigService.load(f);
      state.vanuitConfig(cfg);
      laatsteConfigBestand = f;
      statusLabel.setText("Configuratie geladen: " + f.getName());
    } catch (IOException ex) {
      new Alert(Alert.AlertType.ERROR, "Laden mislukt: " + ex.getMessage(),
          ButtonType.OK).showAndWait();
    }
  }

  private void log(String msg) {
    LOGGER.log(Level.INFO, msg);
  }

  private int il = 0;

  private MenuBar doTheMenuBar(Stage primaryStage) {
    MenuBar menuBar = new MenuBar();

    Menu mnSettings = new Menu(bundle.getMessage(MessageConstants.C_Settings));
    mnSettings.setDisable(false);

    Menu mntmLoglevel = new Menu(
        bundle.getMessage(MessageConstants.C_Loglevel));
    ToggleGroup toggleGroup = new ToggleGroup();
    RadioMenuItem[] loglevelitems = new RadioMenuItem[c_levels.length];

    ArrayList<String> ca_Levels = new ArrayList<>();
    for (il = 0; il < c_levels.length; il++) {
      ca_Levels.add(c_levels[il]);
    }

    il = 0;
    ca_Levels.forEach(level -> {
      loglevelitems[il] = new RadioMenuItem(c_levels[il]);
      toggleGroup.getToggles().add(loglevelitems[il]);
      mntmLoglevel.getItems().add(loglevelitems[il]);
      loglevelitems[il].setOnAction(_ -> {
        m_Level = Level.parse(level.toUpperCase());
        m_param.set_Level(m_Level);
        MyLogger.changeLogLevel(m_Level);
        LOGGER.log(Level.INFO, level + " Selected");
      });
      if (c_levels[il].toLowerCase().equals(m_Level.toString().toLowerCase())) {
        toggleGroup.selectToggle(loglevelitems[il]);
      }
      il++;
    });
    mnSettings.getItems().add(mntmLoglevel);

    ToggleGroup toggleLanguagesGroup = new ToggleGroup();
    Set<String> langs = bundle.getTranslations();
    Menu mntmLanguages = new Menu("Languages");
    il = 0;
    RadioMenuItem[] mnLanguages = new RadioMenuItem[langs.size()];
    langs.forEach(language -> {
      mnLanguages[il] = new RadioMenuItem(language);
      toggleLanguagesGroup.getToggles().add(mnLanguages[il]);
      mntmLanguages.getItems().add(mnLanguages[il]);
      mnLanguages[il].setOnAction(_ -> {
        LOGGER.log(Level.INFO, language + " Selected");
        m_Language = language;
        m_param.set_Language(m_Language);
        m_param.save();
        bundle.changeLanguage(language);
        restartGUI(primaryStage);
      });
      if (language.toLowerCase().equals(m_Language.toLowerCase())) {
        toggleLanguagesGroup.selectToggle(mnLanguages[il]);
      }
      il++;
    });
    mnSettings.getItems().add(mntmLanguages);

    CheckMenuItem checkMenuItem = new CheckMenuItem("Logfiles");
    checkMenuItem.setOnAction(_ -> {
      DirectoryChooser directoryChooser = new DirectoryChooser();
      directoryChooser.setTitle("Output Directory");
      File selectedDirectory = directoryChooser.showDialog(primaryStage);

      if (selectedDirectory != null) {
        LOGGER.log(Level.INFO, bundle.getMessage(MessageConstants.C_LogFolder,
            selectedDirectory.getAbsolutePath()));
        m_Logdir = selectedDirectory.getAbsolutePath() + "/";
        m_param.set_LogDir(m_Logdir);
        m_param.set_toDisk(true);
        m_toDisk = checkMenuItem.isSelected();
        try {
          MyLogger.setup(m_Level, m_Logdir, m_toDisk);
        } catch (IOException es) {
          LOGGER.log(Level.SEVERE,
              Class.class.getName() + ": " + es.toString());
        }
      } else {
        LOGGER.log(Level.INFO,
            bundle.getMessage(MessageConstants.C_NoDirectorySelected));
      }
    });
    mnSettings.getItems().add(checkMenuItem);

    MenuItem menuPreferences = new MenuItem("Preferences");
    menuPreferences.setOnAction(_ -> {
      ShowPreferences showPref = new ShowPreferences(UserSetting.NodePrefName);
      showPref.showAllPreferences(true);
    });
    mnSettings.getItems().add(menuPreferences);

    Menu questMenu = new Menu("?");
    MenuItem menuHelp = new MenuItem("Help");
    menuHelp.setOnAction(_ -> {
      File helpFile = new File("help\\" + m_Language + "\\" + m_HelpFile);
      if (helpFile.exists()) {
        try {
          Desktop.getDesktop().open(helpFile);
        } catch (IOException e1) {
          LOGGER.log(Level.INFO, e1.getMessage());
          e1.printStackTrace();
        }
      } else {
        LOGGER.log(Level.INFO, bundle.getMessage(
            MessageConstants.C_HelpFileNotFound, helpFile.getAbsolutePath()));
      }
    });
    questMenu.getItems().add(menuHelp);

    MenuItem menuAbout = new MenuItem(
        bundle.getMessage(MessageConstants.C_About));
    menuAbout.setOnAction(_ -> {
      @SuppressWarnings("unused")
      AboutWindow about = new AboutWindow(c_reponame, m_creationtime,
          c_CopyrightYear);
    });
    questMenu.getItems().add(menuAbout);

    menuBar.getMenus().addAll(mnSettings, questMenu);
    return menuBar;
  }

  private void restartGUI(Stage primaryStage) {
    primaryStage.close();
    start(new Stage());
  }

  public static void main(String[] args) {
    launch(args);
  }
}