package cc.asylum.iridium;

/**
 * Default command-line entry point that boots the Iridium application.
 */
public final class Main {

  private Main() {
  }

  /**
   * Starts the Iridium application with the given command-line arguments.
   *
   * @param args the command-line arguments
   */
  static void main(final String[] args) {
    //noinspection resource
    new Iridium(args).run();
  }
}
