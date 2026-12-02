package kwee.getmailconfig.newgui;

/**
 * @formatter:off
 * 
 * ExcelVelocityApp   (bedrading + save/load + verwerking)
 * ├── AppState       (gedeelde properties: paden + ObservableList<ConfigEntry>)
 * ├── ConfigTab      (tab "Configuratie": paden + tabel + save/load-knoppen)
 * └── VerwerkingTab  (tab "Verwerking": template-lijst + output-veld + 10 knoppen)
 * 
 * @formatter:on
 */
import javafx.application.Application;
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
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

public class ExcelVelocityApp extends Application {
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

  private File m_templateFile = null;
  private File m_excelFile = null;
  private File m_outputFile = null;

  private static final Path STANDAARD_CONFIG = Path
      .of(System.getProperty("user.home"), ".excel-velocity", "config.json");

  private final AppState state = new AppState();
  private final Label statusLabel = new Label("Gereed");
  // UI-elementen
  private TextArea logArea;

  private VerwerkingTab verwerkingTab;
  private File laatsteConfigBestand;

  @Override
  public void start(Stage stage) {
    // === Callbacks ===
    Runnable onSave = () -> opslaanConfiguratie(stage);
    Runnable onLoad = () -> ladenConfiguratie(stage);
    Runnable onTemplatesMapChanged = this::laadTemplatesUitMap;

    m_Logdir = m_param.get_LogDir();
    m_toDisk = m_param.is_toDisk();

    // Eén TextArea voor zowel logger-output als eigen log(...)-berichten.
    logArea = new TextArea();
    logArea.setEditable(false);
    logArea.setPrefHeight(350);
    VBox.setVgrow(logArea, Priority.ALWAYS);

    // Logger setup + JavaFX handler op dezelfde TextArea
    try {
      MyLogger.setup(m_Level, m_Logdir, m_toDisk);
      JavaFXLogHandler fxLogHandler = new JavaFXLogHandler(logArea);
      fxLogHandler.setLevel(Level.ALL);
      LOGGER.addHandler(fxLogHandler);
    } catch (Exception e1) {
      e1.printStackTrace();
      log("⚠️ Logger setup mislukt: " + e1.getMessage());
    }

    // === Tabs ===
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

    // --- Root ---
    BorderPane root = new BorderPane();
    root.setTop(menubar);
    root.setCenter(boxroot);
    root.setBottom(logArea);

    Scene scene = new Scene(root, 1050, 800);
    stage.setTitle("Excel → Velocity verwerking");
    stage.setScene(scene);

    // === Automatisch laden ===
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

    // === Automatisch opslaan bij sluiten ===
    stage.setOnCloseRequest(ev -> {
      try {
        Files.createDirectories(STANDAARD_CONFIG.getParent());
        ConfigService.save(state.naarConfig(), STANDAARD_CONFIG.toFile());
      } catch (IOException ignored) {
        // stil falen; gebruiker sluit de app
      }
    });

    stage.show();
  }

  // =========================================================
  // Statusbalk
  // =========================================================
  private HBox bouwStatusBar() {
    HBox statusBar = new HBox(statusLabel);
    statusBar.setPadding(new Insets(5, 10, 5, 10));
    statusBar.setStyle("-fx-background-color: #e0e0e0;");
    statusBar.setAlignment(Pos.CENTER_LEFT);
    return statusBar;
  }

  // =========================================================
  // Templates-map inlezen
  // =========================================================
  /**
   * Leest de templates-map en voegt nieuwe .vm-bestanden toe aan de regels.
   * Bestaande regels worden niet verwijderd. Vergelijking gebeurt op canoniek
   * pad.
   */
  private void laadTemplatesUitMap() {
    String dir = state.getTemplatesMap();
    if (dir == null || dir.isBlank()) {
      return;
    }
    File map = new File(dir);
    if (!map.isDirectory()) {
      return;
    }

    File[] bestanden = map
        .listFiles((d, naam) -> naam.toLowerCase().endsWith(".vm"));
    if (bestanden == null) {
      return;
    }

    Set<String> bestaand = new HashSet<>();
    for (ConfigEntry ce : state.getRegels()) {
      String t = ce.getTemplate();
      if (t == null || t.isBlank()) {
        continue;
      }
      File f = new File(t);
      if (!f.isAbsolute()) {
        f = new File(map, t);
      }
      try {
        bestaand.add(f.getCanonicalPath());
      } catch (IOException ex) {
        bestaand.add(f.getAbsolutePath());
      }
    }

    for (File f : bestanden) {
      String canoniek;
      try {
        canoniek = f.getCanonicalPath();
      } catch (IOException ex) {
        canoniek = f.getAbsolutePath();
      }
      if (!bestaand.contains(canoniek)) {
        state.getRegels().add(new ConfigEntry(f.getAbsolutePath(),
            ConfigEntry.defaultOutputVoor(f.getName()), true));
      }
    }
    if (verwerkingTab != null) {
      verwerkingTab.ververs();
    }
  }

  // =========================================================
  // Verwerking
  // =========================================================
  private void startVerwerking(int nummer) {
    // Validatie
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

    ConfigEntry gekozen = verwerkingTab.getGekozenTemplate();

    statusLabel.setText("Verwerking " + nummer + " gestart...");
    LOGGER.log(Level.INFO, "=== Verwerking " + nummer + " ===");
    LOGGER.log(Level.INFO, "Excel:     " + state.getExcelBestand());
    LOGGER.log(Level.INFO, "Templates: " + state.getTemplatesMap());
    LOGGER.log(Level.INFO, "Output:    " + state.getOutputMap());
    if (gekozen != null) {
      LOGGER.log(Level.INFO,
          "Gefocust: " + gekozen.getTemplate() + " → " + gekozen.getOutput());
    }
    for (ConfigEntry ce : state.getRegels()) {
      File templateFile = new File(ce.getTemplate());
      if (!templateFile.isAbsolute()) {
        templateFile = new File(state.getTemplatesMap(), ce.getTemplate());
      }
      LOGGER.log(Level.INFO,
          "  %s → %s (%s)%n" + templateFile.getAbsolutePath() + ce.getOutput(),
          ce.isEenBestand() ? "één bestand" : "per rij");
    }

    // TODO: roep hier je bestaande verwerkingsservice aan met:
    // state.getExcelBestand(), state.getTemplatesMap(),
    // state.getOutputMap(), state.getRegels()

    statusLabel.setText("Verwerking " + nummer + " gereed.");
  }

  private void toonFout(String msg) {
    Alert a = new Alert(Alert.AlertType.WARNING, msg, ButtonType.OK);
    a.setHeaderText(null);
    a.showAndWait();
  }

  // =========================================================
  // Configuratie opslaan / laden (volledige config)
  // =========================================================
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

  /**
   * Log naar het logboek. Gaat via de Logger, dus de JavaFXLogHandler schrijft
   * thread-safe naar de logArea. Ook op de FX-thread veilig.
   */
  private void log(String msg) {
    LOGGER.log(Level.INFO, msg);
  }

  // Menubar
  private int il = 0;

  /**
   * Opbouwen menu balk
   * 
   * @param primaryStage
   * @return Menubalk
   */
  private MenuBar doTheMenuBar(Stage primaryStage) {
    MenuBar menuBar = new MenuBar();

    // Settings Menu
    Menu mnSettings = new Menu(bundle.getMessage(MessageConstants.C_Settings));
    mnSettings.setDisable(false);

    // Loglevel:
    Menu mntmLoglevel = new Menu(
        bundle.getMessage(MessageConstants.C_Loglevel));
    ToggleGroup toggleGroup = new ToggleGroup();
    RadioMenuItem[] loglevelitems = new RadioMenuItem[c_levels.length];

    ArrayList<String> ca_Levels = new ArrayList<String>();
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

    // Language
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

    // Logfiles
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

    // Stored preferences
    MenuItem menuPreferences = new MenuItem("Preferences");
    menuPreferences.setOnAction(_ -> {
      ShowPreferences showPref = new ShowPreferences(UserSetting.NodePrefName);
      showPref.showAllPreferences(true);
    });
    mnSettings.getItems().add(menuPreferences);

    // Menu "?" and Help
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

    // About
    MenuItem menuAbout = new MenuItem(
        bundle.getMessage(MessageConstants.C_About));
    menuAbout.setOnAction(_ -> {
      @SuppressWarnings("unused")
      AboutWindow about = new AboutWindow(c_reponame, m_creationtime,
          c_CopyrightYear);
    });
    questMenu.getItems().add(menuAbout);

    // MenuBar build up
    menuBar.getMenus().addAll(mnSettings, questMenu);
    return menuBar;
  }

  /**
   * Restart GUI for Language change purpose...
   *
   * @param primaryStage Stage
   */
  private void restartGUI(Stage primaryStage) {
    primaryStage.close();
    start(new Stage());
  }

  public static void main(String[] args) {
    launch(args);
  }
}