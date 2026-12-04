package kwee.getmailconfig.gui;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.velocity.Template;
import org.apache.velocity.VelocityContext;
import org.apache.velocity.app.VelocityEngine;
import org.apache.velocity.runtime.RuntimeConstants;

import kwee.getmailconfig.library.CancelledException;
import kwee.getmailconfig.library.ExcelLezer;
import kwee.getmailconfig.library.GenerationListener;
import kwee.logger.MyLogger;

/**
 * Gedeelde generatie-logica voor CLI en GUI.
 */
public final class GenerationService {
  private static final Logger LOGGER = MyLogger.getLogger();

  private GenerationService() {
  }

  // ------------------------------------------------------------------
  // Enkele output
  // ------------------------------------------------------------------

  public static String generate(File templateFile, File excelFile,
      File outputFile, GenerationListener listener)
      throws IOException, CancelledException {

    if (listener == null) {
      listener = GenerationListener.NONE;
    }

    LOGGER.log(Level.INFO, "🔄 Start generatie...");
    listener.status("🔄 Start generatie...");
    listener.progress(0, 1);
    checkCancelled(listener);

    listener.status("📊 Excel inlezen...");
    listener.progress(-1, 0);
    List<Map<String, String>> excelData = readExcel(excelFile, listener);
    listener.status("📊 " + excelData.size() + " rijen gelezen");
    LOGGER.log(Level.INFO, excelData.size() + " rijen gelezen");

    File templateBaseDir = resolveTemplateDir(templateFile);
    listener
        .log("Template basis directory: " + templateBaseDir.getAbsolutePath());

    VelocityContext context = new VelocityContext();
    context.put("rows", excelData);
    context.put("rowCount", excelData.size());
    context.put("timestamp", new Date());
    if (!excelData.isEmpty()) {
      context.put("headers", excelData.get(0).keySet());
    }

    checkCancelled(listener);
    VelocityEngine ve = buildVelocityEngine(templateBaseDir);
    Template template = ve.getTemplate(templateFile.getName(), "UTF-8");
    LOGGER.log(Level.INFO, "Template geladen: " + templateFile.getName());
    checkCancelled(listener);

    listener.status("⚙️ Template samenvoegen...");
    StringWriter writer = new StringWriter();
    template.merge(context, writer);
    String finalOutput = writer.toString();
    checkCancelled(listener);

    listener.status("💾 Opslaan...");
    File parent = outputFile.getParentFile();
    if (parent != null && !parent.exists() && !parent.mkdirs()) {
      throw new IOException("Kon output-map niet aanmaken: " + parent);
    }
    try (FileOutputStream fos = new FileOutputStream(outputFile)) {
      fos.write(finalOutput.getBytes(StandardCharsets.UTF_8));
    }

    listener.status("✅ Klaar.");
    listener.progress(1, 1);
    return finalOutput;
  }

  // ------------------------------------------------------------------
  // Per-row generatie
  // ------------------------------------------------------------------

  public static final class PerRowOptions {
    public String subdirColumn = "Subdir";
    public String prefixColumn = "Prefix";
    public String extColumn = "Ext";
    public String defaultExt = "txt";
    public File outputRoot;
    public String rowVarName = "row";
    public boolean exposeRowNumber = true;
    public boolean sanitizeFilenames = true;
    public boolean allowEmptyExtension = true;
    public boolean allInOneFile = false;
    public boolean exposeColumnsAsVariables = false;
    public boolean legacyVariableNames = false;

    public PerRowOptions(File outputRoot) {
      this.outputRoot = outputRoot;
    }
  }

  public enum CombinedMode {
    ROWS_LIST, PER_ROW_MERGE
  }

  public static String generateOneOrPerRow(File templateFile, File excelFile,
      File outputFile, PerRowOptions opts, GenerationListener listener)
      throws IOException, CancelledException {
    return generateOneOrPerRow(templateFile, excelFile, outputFile, opts,
        CombinedMode.ROWS_LIST, listener);
  }

  public static String generateOneOrPerRow(File templateFile, File excelFile,
      File outputFile, PerRowOptions opts, CombinedMode mode,
      GenerationListener listener) throws IOException, CancelledException {
    if (opts != null && opts.allInOneFile) {
      return (mode == CombinedMode.PER_ROW_MERGE)
          ? generateCombinedPerRow(templateFile, excelFile, outputFile, opts,
              listener)
          : generate(templateFile, excelFile, outputFile, listener);
    }
    return generatePerRow(templateFile, excelFile, opts, listener).toString();
  }

  public static List<File> generatePerRow(File templateFile, File excelFile,
      PerRowOptions opts, GenerationListener listener)
      throws IOException, CancelledException {

    if (listener == null) {
      listener = GenerationListener.NONE;
    }
    if (opts == null || opts.outputRoot == null) {
      throw new IllegalArgumentException(
          "PerRowOptions.outputRoot is verplicht");
    }

    listener.status("🔄 Start per-rij generatie...");
    listener.progress(0, 1);
    checkCancelled(listener);

    listener.status("📊 Excel inlezen...");
    listener.progress(-1, 0);
    List<Map<String, String>> rows = readExcel(excelFile, listener);
    listener.status("📊 " + rows.size() + " rijen gelezen");
    LOGGER.log(Level.INFO, rows.size() + " rijen gelezen");

    File templateBaseDir = resolveTemplateDir(templateFile);
    VelocityEngine ve = buildVelocityEngine(templateBaseDir);
    Template template = ve.getTemplate(templateFile.getName(), "UTF-8");
    LOGGER.log(Level.INFO, "Template geladen: " + templateFile.getName());

    if (!opts.outputRoot.exists() && !opts.outputRoot.mkdirs()) {
      throw new IOException("Kon output-map niet aanmaken: " + opts.outputRoot);
    }

    List<File> written = new ArrayList<>();
    long total = Math.max(1, rows.size());
    long done = 0;

    for (Map<String, String> row : rows) {
      checkCancelled(listener);
      int rownr = (int) done + 1;

      String subdir = value(row, opts.subdirColumn);
      String prefix = value(row, opts.prefixColumn);
      String ext = value(row, opts.extColumn);

      if (opts.allowEmptyExtension) {
        if (ext == null) {
          ext = opts.defaultExt;
        }
      } else if (ext == null || ext.isEmpty()) {
        ext = opts.defaultExt;
      }
      ext = ext.replaceFirst("^\\.", "");

      String baseName = opts.exposeRowNumber
          ? (prefix.isBlank() ? "row" : prefix) + "_" + rownr
          : (prefix.isBlank() ? "row" : prefix);

      if (opts.sanitizeFilenames) {
        baseName = sanitizeFilename(baseName);
        if (!opts.allowEmptyExtension) {
          ext = sanitizeFilename(ext);
        }
        subdir = subdir == null ? "" : subdir;
      }

      File targetDir = opts.outputRoot;
      if (subdir != null && !subdir.isBlank()) {
        for (String segment : subdir.replace('\\', '/').split("/")) {
          if (segment.isBlank()) {
            continue;
          }
          targetDir = new File(targetDir,
              opts.sanitizeFilenames ? sanitizeFilename(segment) : segment);
        }
      }
      if (!targetDir.exists() && !targetDir.mkdirs()) {
        throw new IOException("Kon submap niet aanmaken: " + targetDir);
      }

      File outputFile = new File(targetDir, baseName + "." + ext);
      if (outputFile.exists()) {
        baseName = baseName + "_" + rownr;
        outputFile = new File(targetDir, baseName + "." + ext);
      }

      VelocityContext context = buildRowContext(row, rows, rownr, opts);

      listener
          .status("⚙️ Rij " + rownr + " / " + rows.size() + " samenvoegen...");
      StringWriter writer = new StringWriter();
      template.merge(context, writer);
      String finalOutput = writer.toString();
      checkCancelled(listener);

      try (FileOutputStream fos = new FileOutputStream(outputFile)) {
        fos.write(finalOutput.getBytes(StandardCharsets.UTF_8));
      }
      written.add(outputFile);
      LOGGER.log(Level.INFO, "Geschreven: " + outputFile.getAbsolutePath());

      done++;
      listener.progress(done, total);
    }

    listener.status("✅ Klaar: " + written.size() + " bestand(en) geschreven.");
    listener.progress(1, 1);
    return written;
  }

  // ------------------------------------------------------------------
  // Alles-in-één met per-rij merge
  // ------------------------------------------------------------------

  public static String generateCombinedPerRow(File templateFile, File excelFile,
      File outputFile, PerRowOptions opts, GenerationListener listener)
      throws IOException, CancelledException {

    if (listener == null) {
      listener = GenerationListener.NONE;
    }
    if (opts == null) {
      opts = new PerRowOptions(null);
    }

    listener.status("🔄 Start gecombineerde generatie...");
    listener.progress(0, 1);
    checkCancelled(listener);

    listener.status("📊 Excel inlezen...");
    listener.progress(-1, 0);
    List<Map<String, String>> rows = readExcel(excelFile, listener);
    listener.status("📊 " + rows.size() + " rijen gelezen");

    File templateBaseDir = resolveTemplateDir(templateFile);
    VelocityEngine ve = buildVelocityEngine(templateBaseDir);
    Template template = ve.getTemplate(templateFile.getName(), "UTF-8");

    File parent = outputFile.getParentFile();
    if (parent != null && !parent.exists() && !parent.mkdirs()) {
      throw new IOException("Kon output-map niet aanmaken: " + parent);
    }

    long total = Math.max(1, rows.size());
    long done = 0;

    try (
        Writer writer = new OutputStreamWriter(new FileOutputStream(outputFile),
            StandardCharsets.UTF_8)) {

      for (Map<String, String> row : rows) {
        checkCancelled(listener);
        int rownr = (int) done + 1;
        VelocityContext context = buildRowContext(row, rows, rownr, opts);
        listener.status(
            "⚙️ Rij " + rownr + " / " + rows.size() + " samenvoegen...");
        template.merge(context, writer);
        done++;
        listener.progress(done, total);
      }
    }

    listener.status("✅ Klaar: " + done + " blok(ken) in één bestand.");
    listener.progress(1, 1);
    return outputFile.getAbsolutePath();
  }

  // ------------------------------------------------------------------
  // Excel lezen
  // ------------------------------------------------------------------

  public static List<Map<String, String>> readExcel(File excelFile,
      GenerationListener listener) throws IOException, CancelledException {
    try {
      return new ExcelLezer(excelFile, listener).getExcelData();
    } catch (IOException e) {
      if (e.getCause() instanceof CancelledException) {
        throw (CancelledException) e.getCause();
      }
      throw e;
    }
  }

  public static List<Map<String, String>> readExcel(File excelFile)
      throws IOException {
    try {
      return readExcel(excelFile, GenerationListener.NONE);
    } catch (CancelledException e) {
      throw new IOException(e);
    }
  }

  public static Map<String, List<Map<String, String>>> readExcelAllSheets(
      File excelFile, GenerationListener listener)
      throws IOException, CancelledException {
    try {
      return new ExcelLezer(excelFile, listener).getExcelWkbData();
    } catch (IOException e) {
      if (e.getCause() instanceof CancelledException) {
        throw (CancelledException) e.getCause();
      }
      throw e;
    }
  }

  /** Publieke utility; spiegelt ExcelLezer-conversie. */
  public static String getCellStringValue(Cell cell) {
    if (cell == null) {
      return "";
    }
    return switch (cell.getCellType()) {
    case STRING -> cell.getStringCellValue();
    case NUMERIC -> {
      if (DateUtil.isCellDateFormatted(cell)) {
        yield cell.getDateCellValue().toString();
      }
      double getal = cell.getNumericCellValue();
      if (getal == (long) getal) {
        yield String.valueOf((long) getal);
      }
      yield String.valueOf(getal);
    }
    case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
    case FORMULA -> {
      try {
        yield String.valueOf(cell.getNumericCellValue());
      } catch (Exception e) {
        yield cell.getCellFormula();
      }
    }
    default -> "";
    };
  }

  // ------------------------------------------------------------------
  // Helpers
  // ------------------------------------------------------------------

  private static VelocityEngine buildVelocityEngine(File templateBaseDir) {
    VelocityEngine ve = new VelocityEngine();
    ve.setProperty(RuntimeConstants.RESOURCE_LOADERS, "file");
    ve.setProperty("resource.loader.file.path",
        templateBaseDir.getAbsolutePath());
    ve.setProperty("resource.loader.file.cache", "false");
    ve.setProperty(RuntimeConstants.INPUT_ENCODING, "UTF-8");
    ve.init();
    return ve;
  }

  private static VelocityContext buildRowContext(Map<String, String> row,
      List<Map<String, String>> rows, int rownr, PerRowOptions opts) {
    VelocityContext context = new VelocityContext();
    context.put(opts.rowVarName, row);
    context.put("rows", rows);
    context.put("rowCount", rows.size());
    context.put("timestamp", new Date());
    if (opts.exposeRowNumber) {
      context.put("rownr", rownr);
    }
    if (!rows.isEmpty()) {
      context.put("headers", rows.get(0).keySet());
    }
    if (opts.exposeColumnsAsVariables) {
      for (Map.Entry<String, String> e : row.entrySet()) {
        context.put(e.getKey(), e.getValue());
      }
    }
    if (opts.legacyVariableNames) {
      context.put("rijNummer", String.valueOf(rownr));
      context.put("huidigeDatum", new Date());
    }
    return context;
  }

  static File resolveTemplateDir(File templateFile) {
    File dir = templateFile.getParentFile();
    if (dir != null && dir.isDirectory()) {
      return dir;
    }
    String[] alternatieven = { "./templates", "./src/templates",
        "./src/main/resources/templates" };
    for (String alt : alternatieven) {
      File f = new File(alt);
      if (f.isDirectory()) {
        LOGGER.log(Level.INFO,
            "Template directory gevonden: " + f.getAbsolutePath());
        return f;
      }
    }
    return new File(".");
  }

  private static String value(Map<String, String> row, String column) {
    if (column == null || column.isBlank()) {
      return "";
    }
    String v = row.get(column);
    return v == null ? "" : v.trim();
  }

  public static String sanitizeFilename(String name) {
    if (name == null) {
      return "";
    }
    String cleaned = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
    cleaned = cleaned.replaceAll("[. ]+$", "");
    return cleaned.isEmpty() ? "unnamed" : cleaned;
  }

  private static void checkCancelled(GenerationListener listener)
      throws CancelledException {
    if (listener.isCancelled()) {
      throw new CancelledException();
    }
  }
}