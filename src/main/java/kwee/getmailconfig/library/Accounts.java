package kwee.getmailconfig.library;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Leest accounts uit een Excel-bestand en zet ze om naar
 * {@link Account}-objecten.
 */
public class Accounts {

  private final List<Map<String, String>> excelData;

  public Accounts(String excelPad) throws IOException {
    this(new File(excelPad), GenerationListener.NONE);
  }

  public Accounts(File excelFile, GenerationListener listener)
      throws IOException {
    this.excelData = new ExcelLezer(excelFile, listener).getExcelData();
  }

  public List<Map<String, String>> getExceldata() {
    return excelData;
  }

  public List<Account> readAccountsFromExcel() {
    List<Account> accounts = new ArrayList<>();
    for (Map<String, String> rijData : excelData) {
      String email = "";
      String password = "";
      String imapHost = "";
      String destination = "";
      String provider = "";
      boolean ssl = true;

      for (Map.Entry<String, String> entry : rijData.entrySet()) {
        String key = entry.getKey().toUpperCase();
        String value = entry.getValue();
        if (key.contains("RETRIEVERSERVER")) {
          imapHost = value;
        }
        if (key.contains("RETRIEVERPASSWORD")) {
          password = value;
        }
        if (key.contains("RETRIEVERUSER")) {
          email = value;
        }
        if (key.contains("RETRIEVERTYPE")) {
          ssl = value.contains("SSL");
        }
        if (key.contains("DESTINATIONADRESS")) {
          destination = value;
        }
        if (key.contains("PREFIX")) {
          provider = value;
        }
      }

      Account account = new Account();
      account.setEmail(email);
      account.setImapHost(imapHost);
      account.setPassword(password);
      account.setSsl(ssl);
      account.setDestination(destination);
      account.setProvider(provider);
      accounts.add(account);
    }
    return accounts;
  }
}