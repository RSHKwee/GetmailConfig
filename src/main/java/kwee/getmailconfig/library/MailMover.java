package kwee.getmailconfig.library;

import java.io.File;
import java.io.IOException;
import java.util.List;

import jakarta.mail.Flags;
import jakarta.mail.Folder;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Store;

/**
 * Verplaatst berichten uit foutief geneste folders (zoals {@code INBOX.INBOX})
 * naar een tijdelijke folder, zodat de gebruiker ze handmatig kan herstellen.
 */
public class MailMover {

  private static final String TEMP_FOLDER = "Tijdelijk";
  private static final String[] WRONG_FOLDERS = { "INBOX.INBOX",
      "INBOX/INBOX" };

  private final List<Account> accounts;
  private final boolean move;

  public MailMover(String excelPad, boolean move) throws IOException {
    this(new File(excelPad), move, GenerationListener.NONE);
  }

  public MailMover(File excelFile, boolean move, GenerationListener listener)
      throws IOException {
    this.accounts = new Accounts(excelFile, listener).readAccountsFromExcel();
    this.move = move;
  }

  /**
   * Verwerkt alle accounts. Fouten per account worden aan de listener gemeld;
   * de verwerking gaat door met het volgende account.
   */
  public void checkPorviders(GenerationListener listener) {
    if (listener == null) {
      listener = GenerationListener.NONE;
    }
    long total = Math.max(1, accounts.size());
    long done = 0;
    for (Account account : accounts) {
      if (listener.isCancelled()) {
        listener.status("⏹️ Geannuleerd.");
        return;
      }
      listener.status("\nCheck: " + account.getEmail());
      try {
        moveMessages(account, listener);
      } catch (MessagingException | IOException e) {
        listener.log("Fout bij " + account.getEmail() + ": " + e.getMessage());
      }
      done++;
      listener.progress(done, total);
    }
  }

  /** Backwards-compatible overload. */
  public void checkPorviders() {
    checkPorviders(GenerationListener.NONE);
  }

  /**
   * Verplaatst berichten voor één account.
   *
   * @throws MessagingException bij IMAP-problemen
   * @throws IOException        als de listener annuleert
   */
  public void moveMessages(Account account, GenerationListener listener)
      throws MessagingException, IOException {
    if (listener == null) {
      listener = GenerationListener.NONE;
    }

    Store store = null;
    try {
      store = MailStore.getMailStore(account);
      store.connect(account.getImapHost(), account.getEmail(),
          account.getPassword());

      Folder defaultFolder = store.getDefaultFolder();
      listener.log("Standaardmap: " + defaultFolder.getName());

      Folder tempFolder = ensureTempFolderExists(store, listener);

      int totalMoved = 0;
      for (String wrongFolder : WRONG_FOLDERS) {
        totalMoved += moveMessagesToTemp(store, wrongFolder, tempFolder,
            listener);
      }

      listener.status("\n=== Overzicht " + account.getEmail() + " ===");
      listener.status("Totaal verplaatste berichten: " + totalMoved);

      if (totalMoved > 0) {
        listener.status("\nBerichten staan nu in folder: " + TEMP_FOLDER);
        listener.status("Controleer of alles correct is overgekomen.");
        listener.status("Daarna kun je:");
        listener.status("  1. Berichten handmatig naar INBOX verplaatsen");
        listener.status("  2. De foute folders verwijderen");
        listener.status("  3. De Tijdelijk folder legen of verwijderen");
      } else {
        try {
          tempFolder.delete(true);
          listener.log("Tijdelijke folder verwijderd.");
        } catch (MessagingException e) {
          listener
              .log("Kon tijdelijke folder niet verwijderen: " + e.getMessage());
        }
      }
    } finally {
      if (store != null) {
        try {
          store.close();
        } catch (MessagingException e) {
          listener.log("Waarschuwing: kon store niet sluiten voor "
              + account.getEmail() + ": " + e.getMessage());
        }
      }
    }
  }

  /** Backwards-compatible overload. */
  public void moveMessages(Account account) {
    try {
      moveMessages(account, GenerationListener.NONE);
    } catch (MessagingException | IOException e) {
      // Oude signatuur gooide niets; log via stderr om gedrag te behouden
      System.err
          .println("Fout bij " + account.getEmail() + ": " + e.getMessage());
    }
  }

  private static Folder ensureTempFolderExists(Store store,
      GenerationListener listener) throws MessagingException {
    Folder tempFolder = store.getFolder(TEMP_FOLDER);
    if (!tempFolder.exists()) {
      listener.log("Aanmaken van tijdelijke folder: " + TEMP_FOLDER);
      tempFolder.create(Folder.HOLDS_MESSAGES);
    }
    return tempFolder;
  }

  private int moveMessagesToTemp(Store store, String sourceName,
      Folder tempFolder, GenerationListener listener) {
    Folder sourceFolder = null;
    boolean tempOpened = false;
    try {
      sourceFolder = store.getFolder(sourceName);
      if (sourceFolder == null || !sourceFolder.exists()) {
        return 0;
      }

      sourceFolder.open(Folder.READ_WRITE);
      Message[] messages = sourceFolder.getMessages();

      if (messages.length == 0) {
        listener.log("Geen berichten in: " + sourceName);
        return 0;
      }

      listener.status(
          "\n" + messages.length + " berichten gevonden in: " + sourceName);
      if (!move) {
        listener.status("Nog geen berichten verplaatst (move=false).");
        return 0;
      }

      tempFolder.open(Folder.READ_WRITE);
      tempOpened = true;

      tempFolder.appendMessages(messages);
      listener.log("  -> Gekopieerd naar: " + TEMP_FOLDER);

      sourceFolder.setFlags(messages, new Flags(Flags.Flag.DELETED), true);
      sourceFolder.expunge();
      listener.log("  -> Origineel verwijderd uit: " + sourceName);

      return messages.length;

    } catch (MessagingException e) {
      listener
          .log("Fout bij verwerken van " + sourceName + ": " + e.getMessage());
      return 0;
    } finally {
      closeQuietly(sourceFolder, true, listener);
      if (tempOpened) {
        closeQuietly(tempFolder, false, listener);
      }
    }
  }

  private static void closeQuietly(Folder folder, boolean expunge,
      GenerationListener listener) {
    if (folder != null && folder.isOpen()) {
      try {
        folder.close(expunge);
      } catch (MessagingException e) {
        listener
            .log("Waarschuwing: kon folder niet sluiten: " + e.getMessage());
      }
    }
  }
}