package kwee.getmailconfig.library;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

/**
 * Leest Excel-workbooks. Ondersteunt .xls en .xlsx, meerdere sheets, en
 * optionele voortgang/annulering via een {@link GenerationListener}.
 */
public class ExcelLezer {

  private final Map<String, List<Map<String, String>>> excelWkbData;
  private final String firstSheet;

  public ExcelLezer(String excelPad) throws IOException {
    this(new File(excelPad), GenerationListener.NONE);
  }

  public ExcelLezer(File excelFile) throws IOException {
    this(excelFile, GenerationListener.NONE);
  }

  public ExcelLezer(File excelFile, GenerationListener listener)
      throws IOException {
    if (listener == null) {
      listener = GenerationListener.NONE;
    }
    try {
      this.excelWkbData = leesExcelBestand(excelFile, listener);
    } catch (CancelledException e) {
      throw new IOException(e);
    }
    this.firstSheet = excelWkbData.isEmpty() ? ""
        : excelWkbData.keySet().iterator().next();
  }

  public List<Map<String, String>> getExcelData() {
    return excelWkbData.get(firstSheet);
  }

  public List<Map<String, String>> getExcelData(String a_Sheet) {
    return excelWkbData.get(a_Sheet);
  }

  public Map<String, List<Map<String, String>>> getExcelWkbData() {
    return excelWkbData;
  }

  public String getFirstSheetName() {
    return firstSheet;
  }

  private Map<String, List<Map<String, String>>> leesExcelBestand(
      File excelFile, GenerationListener listener)
      throws IOException, CancelledException {

    Map<String, List<Map<String, String>>> wkb = new LinkedHashMap<>();
    try (Workbook workbook = WorkbookFactory.create(excelFile)) {
      int aantalBladen = workbook.getNumberOfSheets();
      for (int ib = 0; ib < aantalBladen; ib++) {
        if (listener.isCancelled()) {
          throw new CancelledException();
        }
        Sheet sheet = workbook.getSheetAt(ib);
        wkb.put(sheet.getSheetName(), leesSheet(sheet, listener));
      }
    }
    return wkb;
  }

  private List<Map<String, String>> leesSheet(Sheet sheet,
      GenerationListener listener) throws CancelledException {

    List<Map<String, String>> resultaat = new ArrayList<>();
    Row headerRow = sheet.getRow(0);
    if (headerRow == null) {
      throw new IllegalArgumentException(
          "Excel sheet '" + sheet.getSheetName() + "' heeft geen headers");
    }

    List<String> headers = new ArrayList<>();
    for (Cell cell : headerRow) {
      headers.add(getCellWaardeAlsString(cell));
    }

    long total = Math.max(1, sheet.getLastRowNum());
    long done = 0;
    for (int i = 1; i <= sheet.getLastRowNum(); i++) {
      if (listener.isCancelled()) {
        throw new CancelledException();
      }
      Row rij = sheet.getRow(i);
      if (rij == null) {
        continue;
      }
      Map<String, String> rijData = new LinkedHashMap<>();
      for (int j = 0; j < headers.size(); j++) {
        Cell cel = rij.getCell(j, Row.MissingCellPolicy.CREATE_NULL_AS_BLANK);
        rijData.put(headers.get(j), getCellWaardeAlsString(cel));
      }
      resultaat.add(rijData);

      done++;
      listener.progress(done, total);
      if (done % 50 == 0) {
        listener.status("📊 " + done + " / " + total + " rijen gelezen...");
      }
    }
    return resultaat;
  }

  private String getCellWaardeAlsString(Cell cel) {
    if (cel == null) {
      return "";
    }
    return switch (cel.getCellType()) {
    case STRING -> cel.getStringCellValue();
    case NUMERIC -> {
      if (DateUtil.isCellDateFormatted(cel)) {
        yield cel.getDateCellValue().toString();
      }
      double getal = cel.getNumericCellValue();
      if (getal == (long) getal) {
        yield String.valueOf((long) getal);
      }
      yield String.valueOf(getal);
    }
    case BOOLEAN -> String.valueOf(cel.getBooleanCellValue());
    case FORMULA -> {
      try {
        yield String.valueOf(cel.getNumericCellValue());
      } catch (Exception e) {
        yield cel.getCellFormula();
      }
    }
    default -> "";
    };
  }
}