package kwee.getmailconfig.library;

/**
 * Voortgangs- en annulerings-callback voor langdurige operaties.
 *
 * <p>
 * Implementaties mogen de methodes negeren; gebruik {@link #NONE} als je geen
 * voortgang wilt rapporteren.
 * </p>
 */
public interface GenerationListener {

  /** Korte statusregel voor de gebruiker. */
  void status(String message);

  /**
   * Voortgang: {@code done} van {@code total}. {@code total <= 0} = onbepaald.
   */
  void progress(long done, long total);

  /** Detail-logregel. */
  void log(String message);

  /** {@code true} als de operatie geannuleerd moet worden. */
  boolean isCancelled();

  /** Listener die niets doet en nooit annuleert. */
  GenerationListener NONE = new GenerationListener() {
    @Override
    public void status(String message) {
    }

    @Override
    public void progress(long done, long total) {
    }

    @Override
    public void log(String message) {
    }

    @Override
    public boolean isCancelled() {
      return false;
    }
  };
}