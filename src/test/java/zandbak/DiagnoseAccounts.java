package zandbak;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import kwee.getmailconfig.library.Account;
import kwee.getmailconfig.library.Accounts;
import kwee.getmailconfig.library.ExcelLezer;
import kwee.getmailconfig.library.GenerationListener;

/**
 * Zelfstandig diagnose-tool voor het "13 van de 27 accounts"-probleem.
 *
 * <p>
 * Gebruik: {@code java kwee.getmailconfig.main.DiagnoseAccounts <excel-pad>}
 * </p>
 *
 * <p>
 * Print:
 * </p>
 * <ul>
 * <li>Aantal sheets en hun namen</li>
 * <li>Aantal rijen per sheet volgens ExcelLezer</li>
 * <li>Ruwe POI-bounds (LastRowNum, PhysicalNumberOfRows)</li>
 * <li>Per rij: RetrieverUser, OK-kolom, en of de rij "compleet" is</li>
 * <li>Aantal accounts dat Accounts.readAccountsFromExcel() levert</li>
 * <li>Hoeveel daarvan een lege RetrieverUser hebben</li>
 * <li>Hoeveel daarvan OK="ok" hebben (voor het mbsync-filter)</li>
 * </ul>
 */
public final class DiagnoseAccounts {

  private DiagnoseAccounts() {
  }

  public static void main(String[] args) {
    if (args.length < 1) {
      System.err.println("Gebruik: DiagnoseAccounts <excel-pad>");
      System.exit(1);
    }
    File excel = new File(args[0]);
    if (!excel.exists()) {
      System.err.println("Bestand niet gevonden: " + excel.getAbsolutePath());
      System.exit(1);
    }

    System.out.println("=== Diagnose: " + excel.getAbsolutePath() + " ===");
    System.out.println();

    // ---- 1. Ruwe POI-bounds per sheet ----
    System.out.println("--- POI sheet-info ---");
    try (Workbook wb = WorkbookFactory.create(excel)) {
      int n = wb.getNumberOfSheets();
      System.out.println("Aantal sheets: " + n);
      for (int i = 0; i < n; i++) {
        Sheet s = wb.getSheetAt(i);
        System.out.println("  Sheet " + i + " '" + s.getSheetName() + "':");
        System.out.println("    FirstRowNum        = " + s.getFirstRowNum());
        System.out.println("    LastRowNum         = " + s.getLastRowNum()
            + "  (=> " + (s.getLastRowNum() - s.getFirstRowNum()) + " rijen)");
        System.out.println(
            "    PhysicalNumberOfRows = " + s.getPhysicalNumberOfRows());
      }
    } catch (IOException e) {
      System.err.println("Fout bij openen workbook: " + e.getMessage());
      e.printStackTrace();
      return;
    }
    System.out.println();

    // ---- 2. Wat levert ExcelLezer? ----
    System.out.println("--- ExcelLezer ---");
    try {
      ExcelLezer lezer = new ExcelLezer(excel);
      System.out.println("Eerste sheet: " + lezer.getFirstSheetName());
      Map<String, List<Map<String, String>>> wkb = lezer.getExcelWkbData();
      for (var entry : wkb.entrySet()) {
        System.out.println("  Sheet '" + entry.getKey() + "': "
            + entry.getValue().size() + " rijen");
      }
      List<Map<String, String>> rijen = lezer.getExcelData();
      System.out
          .println("getExcelData() (eerste sheet): " + rijen.size() + " rijen");
      System.out.println();

      // ---- 3. Per rij: RetrieverUser + OK ----
      System.out.println("--- Per rij ---");
      int metEmail = 0;
      int metOk = 0;
      int zonderEmail = 0;
      int zonderOk = 0;

      for (int i = 0; i < rijen.size(); i++) {
        Map<String, String> r = rijen.get(i);
        String email = lookup(r, "RETRIEVERUSER");
        String ok = lookup(r, "OK");
        boolean heeftEmail = email != null && !email.isBlank();
        boolean heeftOk = "ok".equalsIgnoreCase(ok);

        if (heeftEmail) {
          metEmail++;
        } else {
          zonderEmail++;
        }
        if (heeftOk) {
          metOk++;
        } else {
          zonderOk++;
        }

        System.out.printf("  Rij %2d: email='%s'%s  OK='%s'%s%n", i + 1, email,
            heeftEmail ? "" : "  <-- LEGE EMAIL", ok,
            heeftOk ? "" : "  <-- GEEN 'ok'");
      }
      System.out.println();
      System.out.println("Samenvatting rijen:");
      System.out.println("  Totaal           : " + rijen.size());
      System.out.println("  Met RetrieverUser: " + metEmail);
      System.out.println("  Zonder email     : " + zonderEmail);
      System.out.println("  Met OK='ok'      : " + metOk);
      System.out.println("  Zonder OK='ok'   : " + zonderOk);
      System.out.println();

    } catch (IOException e) {
      System.err.println("Fout bij ExcelLezer: " + e.getMessage());
      e.printStackTrace();
      return;
    }

    // ---- 4. Wat levert Accounts? ----
    System.out.println("--- Accounts.readAccountsFromExcel() ---");
    try {
      Accounts acc = new Accounts(excel, GenerationListener.NONE);
      List<Account> accounts = acc.readAccountsFromExcel();
      System.out.println("Aantal accounts: " + accounts.size());
      int leeg = 0;
      for (Account a : accounts) {
        if (a.getEmail() == null || a.getEmail().isBlank()) {
          leeg++;
        }
      }
      System.out.println("Accounts met lege email: " + leeg);
      System.out.println();
      System.out.println("--- Eerste 5 accounts ---");
      for (int i = 0; i < Math.min(5, accounts.size()); i++) {
        Account a = accounts.get(i);
        System.out.println("  " + (i + 1) + ": email='" + a.getEmail()
            + "' host='" + a.getImapHost() + "' ssl=" + a.isSsl());
      }
    } catch (IOException e) {
      System.err.println("Fout bij Accounts: " + e.getMessage());
      e.printStackTrace();
    }

    System.out.println();
    System.out.println("=== Einde diagnose ===");
  }

  /**
   * Zoekt een kolomwaarde op basis van een case-insensitive substring.
   * Retourneert de eerste match (of null).
   */
  private static String lookup(Map<String, String> rij, String keyFragment) {
    for (var e : rij.entrySet()) {
      if (e.getKey().toUpperCase().contains(keyFragment)) {
        return e.getValue();
      }
    }
    return null;
  }
}