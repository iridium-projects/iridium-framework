package cc.asylum.iridium.event;

public @interface Cachable {

  int ttl() default -1;

  String key();

  String cache();

}
