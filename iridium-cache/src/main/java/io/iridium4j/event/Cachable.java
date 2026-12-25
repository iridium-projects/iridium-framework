package io.iridium4j.event;

public @interface Cachable {

  int ttl() default -1;

  String key();

  String cache();

}
