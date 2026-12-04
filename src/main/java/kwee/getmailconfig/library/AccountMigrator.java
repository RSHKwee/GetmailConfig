package kwee.getmailconfig.library;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.apache.velocity.Template;
import org.apache.velocity.VelocityContext;
import org.apache.velocity.app.VelocityEngine;

import jakarta.mail.Folder;
import jakarta.mail.MessagingException;
import jakarta.mail.Store;
import kwee.logger.MyLogger;

/**
 * Leest accounts uit Excel, haalt per account de IMAP-folderstructuur op en
 * genereert op basis van een Velocity-template één samengevoegd bestand (en
 * optioneel per account een {@code .tree}-bestand).
 *
 * <p>
 * De folderstructuur wordt hiërarchisch aangeboden: elke {@link FolderInfo}
 * heeft een {@code subfolders}-lijst. Templates kunnen daarmee recursief werken
 * via een Velocity-macro.
 * </p>
 */
public class AccountMigrator {
  private static final Logger LOGGER = MyLogger.getLogger();

  private final List<Account> accounts;

  public AccountMigrator(String excelPad) throws IOException {
    this(new File(excelPad), GenerationListener.NONE);
  }

  public AccountMigrator(File excelFile, GenerationListener listener)
      throws IOException {
    Accounts acc = new Accounts(excelFile, listener);
    this.accounts = acc.readAccountsFromExcel();
  }

  /**
   * Genereert één samengevoegd bestand door de template per account te mergen.
   *
   * @param templatePath    map met de template
   * @param templateName    bestandsnaam van de template
   * @param outputDirectory map waarin output wordt geschreven
   * @param outputFileName  naam van het samengevoegde output-bestand
   * @param summaryOnly     als {@code true}: alleen het samengevoegde bestand,
   *                        geen per-account {@code .tree}-bestanden
   * @param listener        voortgangs-callback (mag {@code null} zijn)
   */
  public void generateAccountFile(String templatePath, String templateName,
      String outputDirectory, String outputFileName, boolean summaryOnly,
      GenerationListener listener) throws IOException {

    if (listener == null) {
      listener = GenerationListener.NONE;
    }

    File outDir = new File(outputDirectory);
    if (!outDir.exists() && !outDir.mkdirs()) {
      throw new IOException("Kon output-map niet aanmaken: " + outDir);
    }

    VelocityEngine ve = buildVelocityEngine(templatePath);
    Template template = ve.getTemplate(templateName, "UTF-8");
    LOGGER.log(Level.INFO, "Template geladen: " + templateName);

    File combinedOutput = new File(outDir, outputFileName);
    LOGGER.log(Level.INFO,
        "💾 Schrijven naar " + combinedOutput.getAbsolutePath());

    try (Writer writer = new OutputStreamWriter(
        new FileOutputStream(combinedOutput), StandardCharsets.UTF_8)) {

      long total = Math.max(1, accounts.size());
      long done = 0;
      for (Account account : accounts) {
        if (listener.isCancelled()) {
          throw new IOException(new CancelledException());
        }
        listener.status("⚙️ Account " + (done + 1) + " / " + accounts.size()
            + ": " + account.getEmail());

        try {
          VelocityContext context = buildContextForAccount(account, template,
              outDir, summaryOnly, listener);
          template.merge(context, writer);
        } catch (IOException e) {
          // Eén account faalt: log, ga door met de volgende
          listener.log("⚠️ Overgeslagen: " + account.getEmail() + " — "
              + e.getMessage());
        }

        done++;
        listener.progress(done, total);
      }
    }
    LOGGER.log(Level.INFO, "✅ Klaar: " + combinedOutput.getAbsolutePath());
  }

  /** Backwards-compatible overload zonder listener. */
  public void generateAccountFile(String templatePath, String templateName,
      String outputDirectory, String outputFileName, boolean summaryOnly)
      throws IOException {
    generateAccountFile(templatePath, templateName, outputDirectory,
        outputFileName, summaryOnly, GenerationListener.NONE);
  }

  private VelocityEngine buildVelocityEngine(String templatePath) {
    Properties props = new Properties();
    props.setProperty("resource.loaders", "file");
    props.setProperty("resource.loader.file.path", templatePath);
    VelocityEngine ve = new VelocityEngine(props);
    ve.init();
    return ve;
  }

  private VelocityContext buildContextForAccount(Account account,
      Template template, File outDir, boolean summaryOnly,
      GenerationListener listener) throws IOException {

    LOGGER.log(Level.INFO, "Verwerken: " + account.getEmail());
    VelocityContext context = new VelocityContext();

    Store store = null;
    try {
      store = MailStore.getMailStore(account);
      store.connect(account.getImapHost(), account.getEmail(),
          account.getPassword());

      List<FolderInfo> folders = new ArrayList<>();
      Folder rootFolder = store.getDefaultFolder();
      for (Folder folder : rootFolder.list()) {
        FolderInfo info = collectFolderInfo(folder);
        if (info != null) {
          folders.add(info);
        }
      }

      context.put("account", account);
      context.put("folders", folders);
      context.put("timestamp", new Date());

      if (!summaryOnly) {
        String treeName = account.getImapHost() + " " + account.getEmail()
            + ".tree";
        File treeFile = new File(outDir, treeName);
        LOGGER.log(Level.INFO,
            "  -> " + treeFile.getAbsolutePath() + " genereren");
        try (Writer writer = new OutputStreamWriter(
            new FileOutputStream(treeFile), StandardCharsets.UTF_8)) {
          template.merge(context, writer);
        }
      }
    } catch (MessagingException e) {
      throw new IOException("IMAP-fout voor " + account.getEmail(), e);
    } finally {
      if (store != null) {
        try {
          store.close();
        } catch (MessagingException e) {
          LOGGER.log(Level.INFO, "Waarschuwing: kon store niet sluiten voor "
              + account.getEmail() + ": " + e.getMessage());
        }
      }
    }
    return context;
  }

  /**
   * Verzamelt folderinformatie recursief. Geeft {@code null} als de folder geen
   * berichten kan bevatten én geen submappen heeft (dan is er niets
   * interessants om te tonen).
   */
  private FolderInfo collectFolderInfo(Folder folder)
      throws MessagingException {

    boolean wasOpen = false;
    boolean holdsMessages = (folder.getType() & Folder.HOLDS_MESSAGES) != 0;

    FolderInfo info = new FolderInfo();
    info.setFullName(folder.getFullName());

    try {
      if (holdsMessages) {
        wasOpen = folder.isOpen();
        if (!wasOpen) {
          folder.open(Folder.READ_ONLY);
        }
        info.setTotalMessages(folder.getMessageCount());
        info.setUnreadMessages(folder.getUnreadMessageCount());
      }

      // Submappen recursief
      List<FolderInfo> subs = new ArrayList<>();
      for (Folder sub : folder.list()) {
        FolderInfo subInfo = collectFolderInfo(sub);
        if (subInfo != null) {
          subs.add(subInfo);
        }
      }
      info.setSubfolders(subs);
      info.setHasSubfolders(!subs.isEmpty());

    } finally {
      if (!wasOpen && folder.isOpen()) {
        folder.close(false);
      }
    }

    // Folder zonder berichten en zonder submappen: overslaan
    if (!holdsMessages && info.getSubfolders().isEmpty()) {
      return null;
    }
    return info;
  }

  // ------------------------------------------------------------------
  // FolderInfo (uitgebreid met subfolders)
  // ------------------------------------------------------------------

  public static class FolderInfo {
    private String fullName;
    private int totalMessages;
    private int unreadMessages;
    private boolean hasSubfolders;
    private List<FolderInfo> subfolders = new ArrayList<>();

    public String getFullName() {
      return fullName;
    }

    public int getTotalMessages() {
      return totalMessages;
    }

    public int getUnreadMessages() {
      return unreadMessages;
    }

    public boolean isHasSubfolders() {
      return hasSubfolders;
    }

    public List<FolderInfo> getSubfolders() {
      return subfolders;
    }

    public void setFullName(String fullName) {
      this.fullName = fullName;
    }

    public void setTotalMessages(int totalMessages) {
      this.totalMessages = totalMessages;
    }

    public void setUnreadMessages(int unreadMessages) {
      this.unreadMessages = unreadMessages;
    }

    public void setHasSubfolders(boolean hasSubfolders) {
      this.hasSubfolders = hasSubfolders;
    }

    public void setSubfolders(List<FolderInfo> subfolders) {
      this.subfolders = subfolders != null ? subfolders : new ArrayList<>();
    }
  }
}