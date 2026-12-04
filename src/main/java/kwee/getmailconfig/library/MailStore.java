package kwee.getmailconfig.library;

import java.util.Properties;

import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Store;

/**
 * Maakt een IMAP/IMAPS {@link Store} op basis van een {@link Account}.
 */
public final class MailStore {

  private MailStore() {
  }

  /**
   * Bouwt een niet-verbonden Store. De aanroeper moet zelf
   * {@code store.connect(...)} doen en de store sluiten.
   */
  public static Store getMailStore(Account account) throws MessagingException {
    Properties props = new Properties();
    props.setProperty("mail.imap.host", account.getImapHost());

    if (account.isSsl()) {
      props.setProperty("mail.store.protocol", "imaps");
      props.setProperty("mail.imap.port", "993");
      props.setProperty("mail.imap.starttls.enable", "true");
      props.setProperty("mail.imap.ssl.enable", "true");
    } else {
      props.setProperty("mail.store.protocol", "imap");
      props.setProperty("mail.imap.port", "143");
      props.setProperty("mail.imap.starttls.enable", "false");
      props.setProperty("mail.imap.ssl.enable", "false");
    }

    Session session = Session.getInstance(props);
    return session.getStore();
  }
}