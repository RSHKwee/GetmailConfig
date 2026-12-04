package kwee.getmailconfig.library;

/** Wordt gegooid als de listener aangeeft dat er geannuleerd is. */
public class CancelledException extends Exception {
  private static final long serialVersionUID = -4534508091637013336L;

  public CancelledException() {
    super("Generatie geannuleerd");
  }

  public CancelledException(String message) {
    super(message);
  }
}