package io.iridium4j.web.support;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.web.router.Router;
import io.iridium4j.web.webserver.WebRegistrar;

public final class LoadedWebRegistrar implements WebRegistrar {

  @Override
  public void register(final Router router, final BeanPool pool) {
    router.register("GET", "/loaded", request -> null);
  }
}
