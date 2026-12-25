package io.iridium4j.ws;

import io.iridium4j.core.result.Result;

final class TestCodec implements WebSocketCodec {

  @Override
  public String id() {
    return "test";
  }

  @Override
  public Result<String, Exception> encode(final Object message) {
    return Result.ok(message instanceof final String text ? text : String.valueOf(message));
  }

  @Override
  public <T> Result<T, Exception> decode(final String payload, final Class<T> type) {
    if ("null".equals(payload)) {
      return Result.ok(type.cast(new Hello(null)));
    }

    if (type == String.class) {
      return Result.ok(type.cast(payload));
    }

    if (type == Hello.class) {
      return Result.ok(type.cast(new Hello(payload)));
    }

    if (type == Reply.class) {
      return Result.ok(type.cast(new Reply(payload)));
    }

    if (type == WebSocketError.class) {
      return Result.ok(type.cast(new WebSocketError(payload, payload, java.util.List.of())));
    }

    return Result.err(new IllegalArgumentException("Unsupported type " + type.getName()));
  }
}
