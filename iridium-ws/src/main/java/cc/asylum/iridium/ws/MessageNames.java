package cc.asylum.iridium.ws;

import cc.asylum.iridium.Message;

/**
 * Resolves the wire name of a message type.
 */
public final class MessageNames {

  private MessageNames() {
  }

  /**
   * Returns the wire name for a message type, honouring {@link Message}.
   *
   * @param type the message class
   * @return the explicit {@link Message} value, or the class's fully qualified
   *     name when none is declared
   */
  public static String of(final Class<?> type) {
    final Message message = type.getAnnotation(Message.class);
    return message == null || message.value().isBlank() ? type.getName() : message.value();
  }
}
